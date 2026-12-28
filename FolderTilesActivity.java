package com.example.aliwir;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Menu;
import android.widget.EditText;

import androidx.core.content.FileProvider;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * ★ Плитки всех файлов папки (рекурсивно), 2 в ширину экрана. Фото/видео/аудио — с превью. Клик → внутренние просмотрщики.
 */
public class FolderTilesActivity extends BaseActivity {

  public static final String EXTRA_ROOT = "folder_tiles_root";
  private static final int MAX_DEPTH = 32;

  private File root;
  private GridView grid;
  private TextView empty, subtitle;
  private ProgressBar loading;
  private TileAdapter adapter;
  private MealseLogger log;

  private static final int REQ_PICK_IMAGES = 5401;
  private static final int REQ_PICK_VIDEO = 5402;
  private static final int REQ_CAMERA_IMAGE = 5403;
  private static final int REQ_CAMERA_VIDEO = 5404;
  private static final int REQ_CAMERA_PERM = 5405;

  private String currentCameraPath;
  private boolean pendingCameraVideo;

  private final List<File> files = new ArrayList<>();
  private final ExecutorService scanExec = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "TilesScan");
    t.setDaemon(true);
    return t;
  });
  private final ExecutorService thumbExec = Executors.newFixedThreadPool(2, r -> {
    Thread t = new Thread(r, "TilesThumb");
    t.setDaemon(true);
    return t;
  });
  private final Handler ui = new Handler(Looper.getMainLooper());
  private final LruCache<String, Bitmap> thumbCache = new LruCache<String, Bitmap>(
      (int) (Runtime.getRuntime().maxMemory() / 8)) {
    @Override
    protected int sizeOf(String k, Bitmap v) {
      return v.getByteCount();
    }
  };

  public static void start(Context ctx, File folder) {
    Intent i = new Intent(ctx, FolderTilesActivity.class);
    i.putExtra(EXTRA_ROOT, folder.getAbsolutePath());
    ctx.startActivity(i);
  }

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_folder_tiles);
    log = MealseLogger.get(this, "FolderTiles");

    String path = getIntent().getStringExtra(EXTRA_ROOT);
    root = path != null ? new File(path) : null;

    android.widget.Toolbar toolbar = findViewById(R.id.folder_tiles_toolbar);
    setSupportActionBar(toolbar);
    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle(root != null ? root.getName() : "Файлы");
      getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    grid = findViewById(R.id.folder_tiles_grid);
    empty = findViewById(R.id.folder_tiles_empty);
    subtitle = findViewById(R.id.folder_tiles_subtitle);
    loading = findViewById(R.id.folder_tiles_loading);
    adapter = new TileAdapter();
    grid.setAdapter(adapter);
    grid.setOnItemClickListener((p, v, pos, id) -> openAt(pos));

    scan();
  }

  @Override
  protected void onResume() {
    super.onResume();
    scan();
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    int id = item.getItemId();
    if (id == android.R.id.home) {
      finish();
      return true;
    }
    if (id == R.id.ft_action_new_doc) {
      askNewDocument();
      return true;
    }
    if (id == R.id.ft_action_add_images) {
      addMedia(false);
      return true;
    }
    if (id == R.id.ft_action_add_video) {
      addMedia(true);
      return true;
    }
    if (id == R.id.ft_action_refresh) {
      scan();
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_folder_tiles, menu);
    return true;
  }

  private void scan() {
    if (root == null || !root.isDirectory()) {
      showEmpty("Папка недоступна");
      return;
    }
    loading.setVisibility(View.VISIBLE);
    empty.setVisibility(View.GONE);
    final File vault = VaultManager.vaultDir(this);
    final boolean allowVault = VaultManager.isInsideVault(this, root);
    scanExec.execute(() -> {
      List<File> out = new ArrayList<>();
      collect(root, 0, out, vault, allowVault);
      Collections.sort(out, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
      ui.post(() -> {
        loading.setVisibility(View.GONE);
        files.clear();
        files.addAll(out);
        adapter.notifyDataSetChanged();
        subtitle.setText(root.getAbsolutePath() + " · " + out.size() + " файлов");
        if (out.isEmpty())
          showEmpty("В папке нет файлов");
        else {
          empty.setVisibility(View.GONE);
          grid.setVisibility(View.VISIBLE);
        }
      });
    });
  }

  private void collect(File dir, int depth, List<File> out, File vault, boolean allowVault) {
    if (depth > MAX_DEPTH)
      return;
    File[] kids = dir.listFiles();
    if (kids == null)
      return;
    for (File f : kids) {
      if (f.isHidden())
        continue;
      if (f.isDirectory()) {
        if (!allowVault && f.equals(vault))
          continue;
        collect(f, depth + 1, out, vault, allowVault);
      } else
        out.add(f);
    }
  }

  private void showEmpty(String msg) {
    loading.setVisibility(View.GONE);
    grid.setVisibility(View.GONE);
    empty.setVisibility(View.VISIBLE);
    empty.setText(msg);
    subtitle.setText(root != null ? root.getAbsolutePath() : "");
  }

  // ==================== Открытие внутренними просмотрщиками ====================

  private void openAt(int position) {
    if (position < 0 || position >= files.size())
      return;
    File f = files.get(position);
    String name = f.getName();
    if (ImageDocuments.isImageFile(name)) {
      openPlaylist(ImageDocuments.isImageFile(name), position, 0);
      return;
    }
    if (VideoDocuments.isVideoFile(name)) {
      openPlaylist(null, position, 1);
      return;
    }
    if (AudioDocuments.isAudioFile(name)) {
      openPlaylist(null, position, 2);
      return;
    }
    if (isText(name)) {
      MAS_TextEditor.open(this, f);
      return;
    }
    toast("Нет внутреннего просмотрщика для этого типа");
  }

  /** type: 0=фото, 1=видео, 2=аудио. Собирает плейлист того же типа. */
  private void openPlaylist(Object unused, int position, int type) {
    ArrayList<String> paths = new ArrayList<>();
    int start = 0;
    String target = files.get(position).getAbsolutePath();
    for (File f : files) {
      String n = f.getName();
      boolean match = type == 0 ? ImageDocuments.isImageFile(n)
          : type == 1 ? VideoDocuments.isVideoFile(n) : AudioDocuments.isAudioFile(n);
      if (!match)
        continue;
      if (f.getAbsolutePath().equals(target))
        start = paths.size();
      paths.add(f.getAbsolutePath());
    }
    if (paths.isEmpty())
      return;
    if (type == 0)
      ImagePreviewActivity.start(this, paths, start);
    else if (type == 1)
      MAS_VideoPlayerActivity.start(this, paths, start);
    else
      MAS_AudioPlayerActivity.start(this, paths, start);
  }

  private boolean isText(String name) {
    String lower = name.toLowerCase();
    for (String ext : TextDocuments.EXTENSIONS)
      if (lower.endsWith("." + ext))
        return true;
    return false;
  }

  // ==================== ★ Создание / добавление ====================

  private void askNewDocument() {
    if (root == null || !root.isDirectory()) {
      toast("Папка недоступна");
      return;
    }
    EditText input = new EditText(this);
    input.setText("новый.txt");
    input.setSelection(0, input.getText().length());
    new AlertDialog.Builder(this).setTitle("Новый документ").setView(input)
        .setPositiveButton("Создать", (d, w) -> {
          String name = input.getText().toString().trim();
          if (name.isEmpty()) {
            toast("Введите имя");
            return;
          }
          if (!name.contains("."))
            name += ".txt";
          File f = new File(root, name);
          if (f.exists()) {
            toast("Файл уже существует");
            return;
          }
          try {
            if (!f.createNewFile()) {
              toast("Не удалось создать");
              return;
            }
            MAS_TextEditor.createNew(this, f);
          } catch (Exception e) {
            toast("Ошибка: " + e.getMessage());
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void addMedia(boolean video) {
    if (root == null || !root.isDirectory()) {
      toast("Папка недоступна");
      return;
    }
    new AlertDialog.Builder(this).setTitle(video ? "Добавить видео" : "Добавить изображения")
        .setItems(new String[] { "📂 Файловый менеджер", "📸 Камера" }, (d, w) -> {
          if (w == 0)
            pickMedia(video);
          else
            openCameraWithPermission(video);
        }).setNegativeButton("Отмена", null).show();
  }

  private void pickMedia(boolean video) {
    try {
      Intent i = new Intent(this, FileManagerActivity.class);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
      i.putExtra(FileManagerActivity.EXTRA_PICK_EXTENSIONS,
          video ? VideoDocuments.EXTENSIONS : ImageDocuments.EXTENSIONS);
      startActivityForResult(i, video ? REQ_PICK_VIDEO : REQ_PICK_IMAGES);
    } catch (Exception e) {
      toast("Не удалось открыть менеджер: " + e.getMessage());
    }
  }

  private void openCameraWithPermission(boolean video) {
    if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
      pendingCameraVideo = video;
      requestPermissions(new String[] { Manifest.permission.CAMERA }, REQ_CAMERA_PERM);
      return;
    }
    openCamera(video);
  }

  private void openCamera(boolean video) {
    try {
      File tmp = createTempMedia(video);
      currentCameraPath = tmp.getAbsolutePath();
      Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", tmp);
      Intent i = new Intent(
          video ? MediaStore.ACTION_VIDEO_CAPTURE : MediaStore.ACTION_IMAGE_CAPTURE);
      i.putExtra(MediaStore.EXTRA_OUTPUT, uri);
      i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
      startActivityForResult(i, video ? REQ_CAMERA_VIDEO : REQ_CAMERA_IMAGE);
    } catch (Exception e) {
      currentCameraPath = null;
      toast("Камера недоступна: " + e.getMessage());
    }
  }

  private File createTempMedia(boolean video) throws IOException {
    String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
    File dir = getExternalFilesDir(
        video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES);
    if (dir == null || !dir.exists())
      dir = getCacheDir();
    return File.createTempFile(video ? "VID_" + ts + "_" : "IMG_" + ts + "_",
        video ? ".mp4" : ".jpg", dir);
  }

  /** Копирует файл в текущую папку (если он ещё не там). Имя уникализируется. */
  private boolean copyIntoRoot(File src) {
    if (root == null || !src.exists())
      return false;
    if (src.getParentFile() != null
        && src.getParentFile().getAbsolutePath().equals(root.getAbsolutePath()))
      return false; // уже в папке
    File dst = new File(root, src.getName());
    int i = 1;
    while (dst.exists()) {
      String n = src.getName();
      int dot = n.lastIndexOf('.');
      String base = dot > 0 ? n.substring(0, dot) : n;
      String ext = dot > 0 ? n.substring(dot) : "";
      dst = new File(root, base + "_" + (i++) + ext);
    }
    try (FileInputStream in = new FileInputStream(src);
        FileOutputStream out = new FileOutputStream(dst)) {
      byte[] buf = new byte[64 * 1024];
      int r;
      while ((r = in.read(buf)) != -1)
        out.write(buf, 0, r);
      return true;
    } catch (Exception e) {
      log.logError("copyIntoRoot", e);
      return false;
    }
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);

    // Камера: MIUI/HyperOS может вернуть CANCELED, но файл записан
    if (requestCode == REQ_CAMERA_IMAGE || requestCode == REQ_CAMERA_VIDEO) {
      if (currentCameraPath != null) {
        File tmp = new File(currentCameraPath);
        if (tmp.exists() && tmp.length() > 0) {
          if (copyIntoRoot(tmp))
            toast("✅ Добавлено");
          tmp.delete();
          scan();
        }
        currentCameraPath = null;
      }
      return;
    }

    if (resultCode != RESULT_OK || data == null)
      return;

    if (requestCode == REQ_PICK_IMAGES || requestCode == REQ_PICK_VIDEO) {
      List<String> paths = data.getStringArrayListExtra(FileManagerActivity.EXTRA_PICKED_PATHS);
      if (paths == null || paths.isEmpty()) {
        String single = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
        if (single != null) {
          paths = new ArrayList<>();
          paths.add(single);
        }
      }
      if (paths != null) {
        int n = 0;
        for (String p : paths) {
          File f = new File(p);
          if (f.exists() && f.isFile() && copyIntoRoot(f))
            n++;
        }
        toast(n > 0 ? "✅ Добавлено: " + n : "Файлы уже в папке");
        scan();
      }
    }
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, String[] permissions,
      int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    if (requestCode == REQ_CAMERA_PERM) {
      if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED)
        openCamera(pendingCameraVideo);
      else
        toast("Для камеры нужно разрешение");
    }
  }

  // ==================== Превью ====================

  private int targetPx() {
    return getResources().getDisplayMetrics().widthPixels / 2;
  }

  private void loadThumb(ImageView iv, File f, int px) {
    final String key = f.getAbsolutePath() + "@" + px;
    iv.setTag(key);
    Bitmap cached = thumbCache.get(key);
    if (cached != null) {
      iv.setImageBitmap(cached);
      return;
    }
    iv.setImageResource(iconFor(f.getName()));
    thumbExec.execute(() -> {
      Bitmap bmp = decodeThumb(f, px);
      if (bmp != null)
        thumbCache.put(key, bmp);
      ui.post(() -> {
        if (key.equals(iv.getTag())) {
          if (bmp != null)
            iv.setImageBitmap(bmp);
          else
            iv.setImageResource(iconFor(f.getName()));
        }
      });
    });
  }

  private int iconFor(String name) {
    if (ImageDocuments.isImageFile(name))
      return R.drawable.ic_file_image;
    if (VideoDocuments.isVideoFile(name))
      return R.drawable.ic_file_video;
    if (AudioDocuments.isAudioFile(name))
      return R.drawable.ic_file_audio;
    if (isText(name))
      return R.drawable.ic_file_document;
    return R.drawable.ic_file_generic;
  }

  private Bitmap decodeThumb(File f, int px) {
    String name = f.getName();
    try {
      if (ImageDocuments.isImageFile(name)) {
        BitmapFactory.Options b = new BitmapFactory.Options();
        b.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), b);
        int max = Math.max(b.outWidth, b.outHeight);
        if (max <= 0)
          return null;
        int sample = 1;
        while (max / (sample * 2) >= px)
          sample *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), o);
      }
      if (VideoDocuments.isVideoFile(name)) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
          r.setDataSource(f.getAbsolutePath());
          Bitmap frame = r.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
          if (frame == null)
            frame = r.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
          return scale(frame, px);
        } finally {
          try {
            r.release();
          } catch (Exception ignored) {
          }
        }
      }
      if (AudioDocuments.isAudioFile(name)) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
          r.setDataSource(f.getAbsolutePath());
          byte[] pic = r.getEmbeddedPicture();
          if (pic == null)
            return null;
          BitmapFactory.Options o = new BitmapFactory.Options();
          o.inSampleSize = 2;
          return scale(BitmapFactory.decodeByteArray(pic, 0, pic.length, o), px);
        } finally {
          try {
            r.release();
          } catch (Exception ignored) {
          }
        }
      }
    } catch (Throwable ignored) {
    }
    return null;
  }

  private Bitmap scale(Bitmap src, int px) {
    if (src == null)
      return null;
    int max = Math.max(src.getWidth(), src.getHeight());
    if (max <= px)
      return src;
    float k = (float) px / max;
    Bitmap out = Bitmap.createScaledBitmap(src, Math.max(1, (int) (src.getWidth() * k)),
        Math.max(1, (int) (src.getHeight() * k)), true);
    if (out != src)
      src.recycle();
    return out;
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    scanExec.shutdownNow();
    thumbExec.shutdownNow();
    ui.removeCallbacksAndMessages(null);
    thumbCache.evictAll();
  }

  private void toast(String m) {
    Toast.makeText(this, m, Toast.LENGTH_SHORT).show();
  }

  // ==================== Адаптер плиток ====================

  private class TileAdapter extends BaseAdapter {
    @Override
    public int getCount() {
      return files.size();
    }

    @Override
    public File getItem(int p) {
      return files.get(p);
    }

    @Override
    public long getItemId(int p) {
      return p;
    }

    @Override
    public View getView(int pos, View cv, ViewGroup parent) {
      View v = cv;
      if (v == null)
        v = LayoutInflater.from(FolderTilesActivity.this).inflate(R.layout.item_folder_tile, parent,
            false);
      File f = getItem(pos);
      ImageView thumb = v.findViewById(R.id.tile_thumb);
      TextView name = v.findViewById(R.id.tile_name);
      TextView info = v.findViewById(R.id.tile_info);
      name.setText(f.getName());
      info.setText(AttachmentInfo.formatSize(f.length()));
      loadThumb(thumb, f, targetPx());
      return v;
    }
  }
}