package com.example.aliwir;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.example.aliwir.FileEntry;
import com.example.aliwir.FileTransport;
import com.example.aliwir.FileTransportException;
import com.example.aliwir.RemoteFileEntry;
import com.example.aliwir.RemoteFsProtocol;
import com.example.aliwir.TrustedNode;
import com.example.aliwir.MealseLogger;
import com.example.aliwir.WifiDirectManager;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Файловый транспорт через бинарный протокол Wi-Fi Direct.
 *
 * Работает поверх WifiDirectManager. Регистрирует слушателя на входящие файловые кадры (FS_RESPONSE / FS_CHUNK / FS_ERROR).
 *
 * Для каждой операции: 1. Генерируем reqId. 2. Шлём FS_REQUEST (JSON). 3. Ждём FS_RESPONSE (JSON, с метаданными) — callback onStart. 4. Если это download — ждём поток FS_CHUNK, пишем в файл, onProgress. 5. FS_ERROR / закрытие — onError.
 *
 * Для upload: 1. Генерируем reqId. 2. Шлём FS_REQUEST (op=upload) с метаданными файла. 3. Сервер отвечает FS_RESPONSE (готов принять). 4. Шлём серию FS_CHUNK. 5. Ждём FS_RESPONSE (финал).
 *
 * Синхронизация: одна карта activeDownloads: reqId → DownloadState. Слушатель WifiDirectManager.onFileFrame(...) ищет по reqId и вызывает нужный колбэк.
 *
 * ВАЖНО: этот класс требует, чтобы WifiDirectManager имел: - public interface FileFrameListener - public void addFileFrameListener(FileFrameListener) - public void removeFileFrameListener(FileFrameListener) - public void sendFileFrame(byte[] frame) - public boolean isFileChannelReady()
 *
 * См. обновлённый WifiDirectManager ниже.
 */
public class WifiDirectFileTransport implements FileTransport {

  private static final String TAG = "WifiDirectFileTransport";

  private final Context appContext;
  private final MealseLogger log;
  private final TrustedNode node;
  private final String sourceId;

  private final WifiDirectManager wdm;
  private final WifiDirectManager.FileFrameListener frameListener;

  private final ExecutorService executor = Executors.newCachedThreadPool();
  private final Handler mainHandler = new Handler(Looper.getMainLooper());
  private final AtomicLong reqIdSeq = new AtomicLong(1);
  private final AtomicInteger chunkSizeHint = new AtomicInteger(WifiDirectFrame.MAX_CHUNK_DATA);

  // ===== Активные операции =====
  // reqId → состояние операции (download или upload)
  private final Map<Integer, DownloadState> activeDownloads = new ConcurrentHashMap<>();
  private final Map<Integer, UploadState> activeUploads = new ConcurrentHashMap<>();

  private volatile boolean closed = false;

  // ============================================================
  // Конструктор
  // ============================================================

  public WifiDirectFileTransport(Context context, TrustedNode node) throws FileTransportException {

    if (node == null) {
      throw new FileTransportException(FileTransportException.CODE_INVALID_REQUEST, "node == null");
    }
    if (node.getMode() != TrustedNode.Mode.WIFI_DIRECT) {
      throw new FileTransportException(FileTransportException.CODE_INVALID_REQUEST,
          "node не в режиме WIFI_DIRECT");
    }

    this.appContext = context.getApplicationContext();
    this.log = MealseLogger.get(appContext, TAG);
    this.node = node;
    this.sourceId = node.getKey();

    this.wdm = ((com.example.aliwir.MealseApp) appContext).getWifiDirectManager();
    if (wdm == null) {
      throw new FileTransportException(FileTransportException.CODE_NOT_CONNECTED,
          "WifiDirectManager == null");
    }
    if (!wdm.isConnected()) {
      throw new FileTransportException(FileTransportException.CODE_NOT_CONNECTED,
          "Wi-Fi Direct не подключён");
    }

    // Регистрируем слушателя на файловые кадры
    this.frameListener = this::onFrame;
    wdm.addFileFrameListener(frameListener);

    log.log(
        "WifiDirectFileTransport создан для " + sourceId + ", isGroupOwner=" + wdm.isGroupOwner());
  }

  // ============================================================
  // FileTransport API
  // ============================================================

  @Override
  public void list(String path, ListCallback cb) {
    executor.execute(() -> {
      try {
        JSONObject resp = doRequestJson(RemoteFsProtocol.OP_LIST, path,
            RemoteFsProtocol.paramsList());
        ensureOk(resp);
        List<FileEntry> entries = RemoteFsProtocol.parseEntries(sourceId, resp);
        postList(cb, path, entries);
      } catch (FileTransportException e) {
        postListError(cb, e);
      } catch (Throwable t) {
        postListError(cb,
            new FileTransportException(FileTransportException.CODE_UNKNOWN, t.getMessage(), t));
      }
    });
  }

  @Override
  public void stat(String path, StatCallback cb) {
    executor.execute(() -> {
      try {
        JSONObject resp = doRequestJson(RemoteFsProtocol.OP_STAT, path, null);
        ensureOk(resp);
        FileEntry e = RemoteFsProtocol.parseEntry(sourceId, resp);
        if (e == null) {
          throw new FileTransportException(FileTransportException.CODE_PROTOCOL, "empty stat");
        }
        postStat(cb, e);
      } catch (FileTransportException ex) {
        postStatError(cb, ex);
      } catch (Throwable t) {
        postStatError(cb,
            new FileTransportException(FileTransportException.CODE_UNKNOWN, t.getMessage(), t));
      }
    });
  }

  @Override
  public void info(InfoCallback cb) {
    executor.execute(() -> {
      try {
        JSONObject resp = doRequestJson(RemoteFsProtocol.OP_INFO, null,
            RemoteFsProtocol.paramsInfo());
        ensureOk(resp);
        RemoteFsProtocol.RemoteRootInfo info = RemoteFsProtocol.parseInfo(resp);
        postInfo(cb, info);
      } catch (FileTransportException e) {
        postInfoError(cb, e);
      } catch (Throwable t) {
        postInfoError(cb,
            new FileTransportException(FileTransportException.CODE_UNKNOWN, t.getMessage(), t));
      }
    });
  }

  @Override
  public void download(String remotePath, File dest, TransferCallback cb) {
    executor.execute(() -> {
      int reqId = (int) reqIdSeq.getAndIncrement();
      try {
        // 1. Отправляем FS_REQUEST с op=download
        JSONObject req = RemoteFsProtocol.buildRequest(reqId, RemoteFsProtocol.OP_DOWNLOAD,
            remotePath, null);

        DownloadState state = new DownloadState(reqId, remotePath, dest, cb);
        activeDownloads.put(reqId, state);

        wdm.sendFileFrame(
            WifiDirectFrame.packJson(WifiDirectFrame.TYPE_FS_REQUEST, req.toString()));

        log.log("[dl#" + reqId + "] FS_REQUEST отправлен для " + remotePath);

        // Дальше всё делает onFrame — читает FS_RESPONSE с метаданными,
        // потом FS_CHUNK-и, пишет в файл, дёргает колбэки.

      } catch (Throwable t) {
        activeDownloads.remove(reqId);
        postTransferError(cb,
            new FileTransportException(FileTransportException.CODE_NETWORK, t.getMessage(), t));
      }
    });
  }

  @Override
  public void upload(File src, String remoteDir, String remoteName, ConflictPolicy policy,
      TransferCallback cb) {
    if (src == null || !src.exists() || !src.isFile()) {
      postTransferError(cb,
          new FileTransportException(FileTransportException.CODE_INVALID_REQUEST, "src invalid"));
      return;
    }

    executor.execute(() -> {
      int reqId = (int) reqIdSeq.getAndIncrement();
      try {
        JSONObject params = RemoteFsProtocol.paramsUpload(remoteName, policy);
        String fullPath = joinPath(remoteDir, remoteName);
        JSONObject req = RemoteFsProtocol.buildRequest(reqId, RemoteFsProtocol.OP_UPLOAD, fullPath,
            params);
        // Добавим size в params, чтобы сервер знал ожидаемый размер
        params.put("size", src.length());

        UploadState state = new UploadState(reqId, src, remoteDir, remoteName, cb);
        activeUploads.put(reqId, state);

        wdm.sendFileFrame(
            WifiDirectFrame.packJson(WifiDirectFrame.TYPE_FS_REQUEST, req.toString()));

        log.log("[ul#" + reqId + "] FS_REQUEST отправлен, size=" + src.length());

        // Дальше — ждём FS_RESPONSE (готовность), потом шлём чанки,
        // потом получаем финальный FS_RESPONSE.

      } catch (Throwable t) {
        activeUploads.remove(reqId);
        postTransferError(cb,
            new FileTransportException(FileTransportException.CODE_NETWORK, t.getMessage(), t));
      }
    });
  }

  @Override
  public void mkdir(String parentPath, String folderName, OpCallback cb) {
    executor.execute(() -> {
      try {
        JSONObject params = RemoteFsProtocol.paramsMkdir(folderName);
        String fullPath = joinPath(parentPath, folderName);
        JSONObject resp = doRequestJson(RemoteFsProtocol.OP_MKDIR, fullPath, params);
        ensureOk(resp);
        postOpSuccess(cb);
      } catch (FileTransportException e) {
        postOpError(cb, e);
      } catch (Throwable t) {
        postOpError(cb,
            new FileTransportException(FileTransportException.CODE_UNKNOWN, t.getMessage(), t));
      }
    });
  }

  @Override
  public void rename(String path, String newName, OpCallback cb) {
    executor.execute(() -> {
      try {
        JSONObject params = RemoteFsProtocol.paramsRename(newName);
        JSONObject resp = doRequestJson(RemoteFsProtocol.OP_RENAME, path, params);
        ensureOk(resp);
        postOpSuccess(cb);
      } catch (FileTransportException e) {
        postOpError(cb, e);
      } catch (Throwable t) {
        postOpError(cb,
            new FileTransportException(FileTransportException.CODE_UNKNOWN, t.getMessage(), t));
      }
    });
  }

  @Override
  public void delete(String path, boolean recursive, OpCallback cb) {
    executor.execute(() -> {
      try {
        JSONObject params = RemoteFsProtocol.paramsDelete(recursive);
        JSONObject resp = doRequestJson(RemoteFsProtocol.OP_DELETE, path, params);
        ensureOk(resp);
        postOpSuccess(cb);
      } catch (FileTransportException e) {
        postOpError(cb, e);
      } catch (Throwable t) {
        postOpError(cb,
            new FileTransportException(FileTransportException.CODE_UNKNOWN, t.getMessage(), t));
      }
    });
  }

  @Override
  public void move(String srcPath, String dstDirPath, OpCallback cb) {
    executor.execute(() -> {
      try {
        JSONObject params = RemoteFsProtocol.paramsMoveOrCopy(dstDirPath);
        JSONObject resp = doRequestJson(RemoteFsProtocol.OP_MOVE, srcPath, params);
        ensureOk(resp);
        postOpSuccess(cb);
      } catch (FileTransportException e) {
        postOpError(cb, e);
      } catch (Throwable t) {
        postOpError(cb,
            new FileTransportException(FileTransportException.CODE_UNKNOWN, t.getMessage(), t));
      }
    });
  }

  @Override
  public void copy(String srcPath, String dstDirPath, OpCallback cb) {
    executor.execute(() -> {
      try {
        JSONObject params = RemoteFsProtocol.paramsMoveOrCopy(dstDirPath);
        JSONObject resp = doRequestJson(RemoteFsProtocol.OP_COPY, srcPath, params);
        ensureOk(resp);
        postOpSuccess(cb);
      } catch (FileTransportException e) {
        postOpError(cb, e);
      } catch (Throwable t) {
        postOpError(cb,
            new FileTransportException(FileTransportException.CODE_UNKNOWN, t.getMessage(), t));
      }
    });
  }

  @Override
  public void search(String startPath, String query, ListCallback cb) {
    executor.execute(() -> {
      try {
        JSONObject resp = doRequestJson(RemoteFsProtocol.OP_SEARCH, startPath,
            RemoteFsProtocol.paramsSearch(query));
        ensureOk(resp);
        List<FileEntry> entries = RemoteFsProtocol.parseEntries(sourceId, resp);
        postList(cb, startPath, entries);
      } catch (FileTransportException e) {
        postListError(cb, e);
      } catch (Throwable t) {
        postListError(cb,
            new FileTransportException(FileTransportException.CODE_UNKNOWN, t.getMessage(), t));
      }
    });
  }

  @Override
  public void cancel() {
    // Отменяем все активные download/upload
    for (Map.Entry<Integer, DownloadState> e : activeDownloads.entrySet()) {
      wdm.sendFileFrame(WifiDirectFrame.packCancel(e.getKey()));
      e.getValue().cancelled = true;
    }
    for (Map.Entry<Integer, UploadState> e : activeUploads.entrySet()) {
      wdm.sendFileFrame(WifiDirectFrame.packCancel(e.getKey()));
      e.getValue().cancelled = true;
    }
  }

  @Override
  public void close() {
    if (closed)
      return;
    closed = true;
    try {
      if (wdm != null)
        wdm.removeFileFrameListener(frameListener);
    } catch (Throwable ignored) {
    }
    try {
      executor.shutdownNow();
    } catch (Throwable ignored) {
    }
    activeDownloads.clear();
    activeUploads.clear();
    log.log("WifiDirectFileTransport закрыт для " + sourceId);
  }

  @Override
  public String getSourceId() {
    return sourceId;
  }

  @Override
  public String describe() {
    return "Wi-Fi Direct " + (wdm != null && wdm.isGroupOwner() ? "(GO)" : "(client)");
  }

  // ============================================================
  // Синхронный JSON-запрос (list/stat/mkdir/rename/delete/move/copy/search)
  // ============================================================

  private JSONObject doRequestJson(String op, String path, JSONObject params)
      throws FileTransportException {
    int reqId = (int) reqIdSeq.getAndIncrement();
    try {
      JSONObject req = RemoteFsProtocol.buildRequest(reqId, op, path, params);

      // Регистрируем ожидание ответа
      SimpleRequestState state = new SimpleRequestState();
      activeSimpleRequests.put(reqId, state);

      try {
        wdm.sendFileFrame(
            WifiDirectFrame.packJson(WifiDirectFrame.TYPE_FS_REQUEST, req.toString()));
        log.log("[req#" + reqId + "] " + op + " → " + path);

        JSONObject resp = state.await(30_000);
        if (resp == null) {
          throw new FileTransportException(FileTransportException.CODE_NETWORK,
              "timeout ожидания ответа для " + op);
        }
        return resp;
      } finally {
        activeSimpleRequests.remove(reqId);
      }

    } catch (FileTransportException e) {
      throw e;
    } catch (Throwable t) {
      throw new FileTransportException(FileTransportException.CODE_UNKNOWN, t.getMessage(), t);
    }
  }

  private final Map<Integer, SimpleRequestState> activeSimpleRequests = new ConcurrentHashMap<>();

  /** Состояние простого JSON-запроса (list, stat и т.п.). */
  private static class SimpleRequestState {
    private final Object lock = new Object();
    private JSONObject response;

    void complete(JSONObject resp) {
      synchronized (lock) {
        response = resp;
        lock.notifyAll();
      }
    }

    JSONObject await(long timeoutMs) {
      long deadline = System.currentTimeMillis() + timeoutMs;
      synchronized (lock) {
        while (response == null) {
          long remaining = deadline - System.currentTimeMillis();
          if (remaining <= 0)
            return null;
          try {
            lock.wait(remaining);
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
          }
        }
        return response;
      }
    }
  }

  private void runJsonOp(String op, String path, JSONObject params, OpCallback cb) {
    executor.execute(() -> {
      try {
        JSONObject resp = doRequestJson(op, path, params);
        ensureOk(resp);
        postOpSuccess(cb);
      } catch (FileTransportException e) {
        postOpError(cb, e);
      } catch (Throwable t) {
        postOpError(cb,
            new FileTransportException(FileTransportException.CODE_UNKNOWN, t.getMessage(), t));
      }
    });
  }

  // ============================================================
  // Обработка входящих кадров
  // ============================================================

  private void onFrame(WifiDirectFrame.Frame frame) {
    try {
      switch (frame.type) {
        case WifiDirectFrame.TYPE_FS_RESPONSE:
          handleResponse(WifiDirectFrame.bodyToJson(frame.body));
          break;
        case WifiDirectFrame.TYPE_FS_CHUNK:
          handleChunk(WifiDirectFrame.parseChunk(frame.body));
          break;
        case WifiDirectFrame.TYPE_FS_ERROR:
          handleError(WifiDirectFrame.bodyToJson(frame.body));
          break;
        case WifiDirectFrame.TYPE_FS_CANCEL:
          handleCancel(WifiDirectFrame.parseCancel(frame.body));
          break;
        default:
         // log.warn("onFrame: неизвестный type=0x" + Integer.toHexString(frame.type));
      }
    } catch (Throwable t) {
      log.logError("onFrame: ошибка обработки", t);
    }
  }

  private void handleResponse(String json) {
    try {
      JSONObject resp = new JSONObject(json);
      int reqId = resp.optInt("req_id", 0);

      // 1. Простой запрос?
      SimpleRequestState simple = activeSimpleRequests.get(reqId);
      if (simple != null) {
        simple.complete(resp);
        return;
      }

      // 2. Download?
      DownloadState dl = activeDownloads.get(reqId);
      if (dl != null) {
        handleDownloadResponse(dl, resp);
        return;
      }

      // 3. Upload?
      UploadState ul = activeUploads.get(reqId);
      if (ul != null) {
        handleUploadResponse(ul, resp);
        return;
      }

      log.warn("handleResponse: нет получателя для req_id=" + reqId);

    } catch (JSONException e) {
      log.logError("handleResponse: не JSON", e);
    }
  }

  private void handleDownloadResponse(DownloadState dl, JSONObject resp) {
    // Сервер прислал метаданные + начал стримить чанки.
    if (RemoteFsProtocol.isError(resp)) {
      activeDownloads.remove(dl.reqId);
      closeQuietly(dl.out);
      postTransferError(dl.cb, new FileTransportException(RemoteFsProtocol.errorCode(resp),
          RemoteFsProtocol.errorMessage(resp)));
      return;
    }

    // data: { size, mime, ... }
    try {
      JSONObject data = resp.optJSONObject("data");
      long size = data != null ? data.optLong("size", -1) : -1;

      // Открываем поток для приёма
      File parent = dl.dest.getParentFile();
      if (parent != null && !parent.exists()) {
        // noinspection ResultOfMethodCallIgnored
        parent.mkdirs();
      }
      dl.out = new BufferedOutputStream(new FileOutputStream(dl.dest), 64 * 1024);
      dl.expectedSize = size;
      dl.received = 0;

      postTransferStart(dl.cb, size);

    } catch (IOException e) {
      activeDownloads.remove(dl.reqId);
      postTransferError(dl.cb, new FileTransportException(FileTransportException.CODE_IO,
          "open dest: " + e.getMessage(), e));
    }
  }

  private void handleChunk(WifiDirectFrame.ChunkData chunk) {
    if (chunk == null)
      return;
    DownloadState dl = activeDownloads.get(chunk.reqId);
    if (dl == null) {
      // Чанк без активного download — игнорируем
      return;
    }
    if (dl.cancelled)
      return;

    try {
      if (dl.out == null) {
        log.warn("handleChunk: out == null для req#" + chunk.reqId);
        return;
      }
      // (Простая стратегия: последовательные чанки, offset не проверяем.
      // При желании можно проверять chunk.offset == dl.received)
      dl.out.write(chunk.data);
      dl.received += chunk.data.length;

      postTransferProgress(dl.cb, dl.received, dl.expectedSize);

    } catch (IOException e) {
      activeDownloads.remove(dl.reqId);
      closeQuietly(dl.out);
      postTransferError(dl.cb, new FileTransportException(FileTransportException.CODE_IO,
          "write dest: " + e.getMessage(), e));
    }
  }

  private void handleError(String json) {
    try {
      JSONObject obj = new JSONObject(json);
      int reqId = obj.optInt("req_id", 0);
      int code = obj.optInt("code", FileTransportException.CODE_UNKNOWN);
      String msg = obj.optString("message", "unknown");

      // Простой запрос?
      SimpleRequestState simple = activeSimpleRequests.get(reqId);
      if (simple != null) {
        JSONObject errResp = new JSONObject();
        errResp.put("status", "error");
        errResp.put("code", code);
        errResp.put("message", msg);
        simple.complete(errResp);
        return;
      }

      // Download?
      DownloadState dl = activeDownloads.remove(reqId);
      if (dl != null) {
        closeQuietly(dl.out);
        postTransferError(dl.cb, new FileTransportException(code, msg));
        return;
      }

      // Upload?
      UploadState ul = activeUploads.remove(reqId);
      if (ul != null) {
        postTransferError(ul.cb, new FileTransportException(code, msg));
        return;
      }

    } catch (JSONException e) {
      log.logError("handleError: не JSON", e);
    }
  }

  private void handleCancel(int reqId) {
    DownloadState dl = activeDownloads.remove(reqId);
    if (dl != null) {
      closeQuietly(dl.out);
      postTransferCancelled(dl.cb);
      return;
    }
    UploadState ul = activeUploads.remove(reqId);
    if (ul != null) {
      postTransferCancelled(ul.cb);
    }
  }

  // ============================================================
  // Upload: логика отправки чанков
  // ============================================================

  private void handleUploadResponse(UploadState ul, JSONObject resp) {
    if (RemoteFsProtocol.isError(resp)) {
      activeUploads.remove(ul.reqId);
      postTransferError(ul.cb, new FileTransportException(RemoteFsProtocol.errorCode(resp),
          RemoteFsProtocol.errorMessage(resp)));
      return;
    }

    // Если мы ещё не начали отправку — начинаем.
    // Сервер прислал FS_RESPONSE с "data": {"ready": true}.
    JSONObject data = resp.optJSONObject("data");
    boolean ready = data != null && data.optBoolean("ready", false);
    boolean finished = data != null && data.optBoolean("finished", false);

    if (finished) {
      // Финальный ответ — завершаем.
      activeUploads.remove(ul.reqId);
      postTransferSuccess(ul.cb, null);
      return;
    }

    if (ready && !ul.streamingStarted) {
      ul.streamingStarted = true;
      startUploadStreaming(ul);
    }
  }

  private void startUploadStreaming(UploadState ul) {
    executor.execute(() -> {
      try (InputStream in = new BufferedInputStream(new FileInputStream(ul.src), 64 * 1024)) {

        long total = ul.src.length();
        long offset = 0;
        byte[] buf = new byte[chunkSizeHint.get()];

        postTransferStart(ul.cb, total);

        while (!ul.cancelled && !closed) {
          int r = in.read(buf);
          if (r < 0)
            break;

          byte[] frame = WifiDirectFrame.packChunk(ul.reqId, offset, buf, r);
          wdm.sendFileFrame(frame);

          offset += r;
          postTransferProgress(ul.cb, offset, total);

          // Небольшая пауза, чтобы дать серверу передохнуть
          // (и вообще, чтобы не забить TCP-буфер в 0)
          if (offset % (chunkSizeHint.get() * 16) == 0) {
            Thread.sleep(5);
          }
        }

        if (ul.cancelled) {
          wdm.sendFileFrame(WifiDirectFrame.packCancel(ul.reqId));
          activeUploads.remove(ul.reqId);
          postTransferCancelled(ul.cb);
          return;
        }

        // Сигнал завершения upload — FS_REQUEST с op="upload_end"
        // (или FS_RESPONSE от сервера с finished=true подойдёт,
        // но сервер не знает, когда мы закончили — он ждёт
        // FS_REQUEST upload_end).
        JSONObject endReq = RemoteFsProtocol.buildRequest(ul.reqId, "upload_end", null, null);
        wdm.sendFileFrame(
            WifiDirectFrame.packJson(WifiDirectFrame.TYPE_FS_REQUEST, endReq.toString()));

        log.log("[ul#" + ul.reqId + "] чанки отправлены, offset=" + offset);

        // Дальше ждём финальный FS_RESPONSE (finished=true)
        // в handleUploadResponse.

      } catch (IOException e) {
        activeUploads.remove(ul.reqId);
        postTransferError(ul.cb, new FileTransportException(FileTransportException.CODE_IO,
            "upload: " + e.getMessage(), e));
      } catch (InterruptedException ie) {
        Thread.currentThread().interrupt();
      } catch (Throwable t) {
        activeUploads.remove(ul.reqId);
        postTransferError(ul.cb,
            new FileTransportException(FileTransportException.CODE_UNKNOWN, t.getMessage(), t));
      }
    });
  }

  // ============================================================
  // Структуры состояний
  // ============================================================

  private static class DownloadState {
    final int reqId;
    final String remotePath;
    final File dest;
    final TransferCallback cb;
    volatile boolean cancelled;
    long expectedSize = -1;
    long received = 0;
    OutputStream out;

    DownloadState(int reqId, String remotePath, File dest, TransferCallback cb) {
      this.reqId = reqId;
      this.remotePath = remotePath;
      this.dest = dest;
      this.cb = cb;
    }
  }

  private static class UploadState {
    final int reqId;
    final File src;
    final String remoteDir;
    final String remoteName;
    final TransferCallback cb;
    volatile boolean cancelled;
    volatile boolean streamingStarted = false;

    UploadState(int reqId, File src, String remoteDir, String remoteName, TransferCallback cb) {
      this.reqId = reqId;
      this.src = src;
      this.remoteDir = remoteDir;
      this.remoteName = remoteName;
      this.cb = cb;
    }
  }

  // ============================================================
  // Callback-постинг
  // ============================================================

  private void postList(ListCallback cb, String path, List<FileEntry> list) {
    mainHandler.post(() -> cb.onResult(path, list));
  }

  private void postListError(ListCallback cb, FileTransportException e) {
    mainHandler.post(() -> cb.onError(e));
  }

  private void postStat(StatCallback cb, FileEntry e) {
    mainHandler.post(() -> cb.onResult(e));
  }

  private void postStatError(StatCallback cb, FileTransportException e) {
    mainHandler.post(() -> cb.onError(e));
  }

  private void postOpSuccess(OpCallback cb) {
    mainHandler.post(cb::onSuccess);
  }

  private void postOpError(OpCallback cb, FileTransportException e) {
    mainHandler.post(() -> cb.onError(e));
  }

  private void postTransferStart(TransferCallback cb, long total) {
    mainHandler.post(() -> cb.onStart(total));
  }

  private void postTransferProgress(TransferCallback cb, long done, long total) {
    mainHandler.post(() -> cb.onProgress(done, total));
  }

  private void postTransferSuccess(TransferCallback cb, File dest) {
    mainHandler.post(() -> cb.onSuccess(dest));
  }

  private void postTransferError(TransferCallback cb, FileTransportException e) {
    mainHandler.post(() -> cb.onError(e));
  }

  private void postTransferCancelled(TransferCallback cb) {
    mainHandler.post(cb::onCancelled);
  }

  private void postInfo(InfoCallback cb, RemoteFsProtocol.RemoteRootInfo info) {
    mainHandler.post(() -> cb.onResult(info));
  }

  private void postInfoError(InfoCallback cb, FileTransportException e) {
    mainHandler.post(() -> cb.onError(e));
  }

  // ============================================================
  // Утилиты
  // ============================================================

  private void ensureOk(JSONObject resp) throws FileTransportException {
    if (resp == null) {
      throw new FileTransportException(FileTransportException.CODE_PROTOCOL, "null response");
    }
    if (RemoteFsProtocol.isError(resp)) {
      throw new FileTransportException(RemoteFsProtocol.errorCode(resp),
          RemoteFsProtocol.errorMessage(resp));
    }
    if (!RemoteFsProtocol.isOk(resp)) {
      throw new FileTransportException(FileTransportException.CODE_PROTOCOL,
          "unexpected status: " + resp.optString("status"));
    }
  }

  private static String joinPath(String dir, String name) {
    if (dir == null)
      return name;
    if (name == null)
      return dir;
    if (dir.endsWith("/"))
      return dir + name;
    return dir + "/" + name;
  }

  private static void closeQuietly(java.io.Closeable c) {
    if (c == null)
      return;
    try {
      c.close();
    } catch (Throwable ignored) {
    }
  }
}