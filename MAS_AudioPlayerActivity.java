package com.example.aliwir;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager; // ★
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Аудиоплеер Aliwir — аналог MAS_VideoPlayerActivity.
 *
 * ★ Плейлист (EXTRA_PATHS + EXTRA_START), свайп влево/вправо переключает трек.
 * ★ Короткий тап по обложке — play/pause (GestureDetector).
 * ★ Автопереход на следующий трек; повтор: выкл / весь плейлист / один трек.
 * ★ Обложка и теги (title/artist/album) — MediaMetadataRetriever, в фоне.
 * ★ ФОНОВОЕ ВОСПРОИЗВЕДЕНИЕ: в onPause НЕ паузим; процесс держит MediaPlaybackService
 *   (foreground mediaPlayback + уведомление + MediaSession). Пауза — только по кнопке.
 * ★ Аудиофокус: пауза при потере, ducking при короткой потере.
 */
public class MAS_AudioPlayerActivity extends BaseActivity
    implements MediaPlaybackService.Controller { // ★

  private static final String TAG = "AudioPlayer";

  private static final String EXTRA_PATH = "file_path";
  private static final String EXTRA_PATHS = "audio_paths";
  private static final String EXTRA_START = "audio_start";

  private static final int REQ_OPEN_AUDIO = 4320;
  private static final int REQ_PICK_DIR_FOR_AUDIO = 4321;

  private static final int REPEAT_OFF = 0, REPEAT_ALL = 1, REPEAT_ONE = 2;
  private int repeatMode = REPEAT_OFF;

  // UI
  private View touchArea;
  private ImageView cover;
  private ProgressBar loading;
  private ImageButton btnBack, btnOpen, btnDocs, btnPlayPause, btnPrev, btnNext;
  private Button btnRepeat;
  private SeekBar seekBar;
  private TextView tvCurrent, tvTotal, tvTitle, tvTrackName, tvArtist, emptyView;

  // Media
  private MediaPlayer player;
  private boolean isPrepared = false;
  private boolean isPlaying = false;
  private boolean isPaused = false;
  private boolean isSeeking = false;
  private int pendingSeekMs = 0;

  // ★ Плейлист
  private final ArrayList<String> playlist = new ArrayList<>();
  private int currentIndex = 0;

  private final Handler ui = new Handler(Looper.getMainLooper());
  private Runnable updateProgress;

  private MealseLogger log;
  private GestureDetector gestureDetector;

  // ★ Обложки
  private final ExecutorService coverExec = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "AudioCoverLoad");
    t.setDaemon(true);
    return t;
  });
  private final LruCache<String, Bitmap> coverCache = new LruCache<String, Bitmap>(
      (int) (Runtime.getRuntime().maxMemory() / 8)) {
    @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
  };

  // ★ Аудиофокус
  private AudioManager am;
  private AudioFocusRequest focusRequest; // API 26+
  private boolean ducked = false;
  private boolean pausedByFocusLoss = false;

  private final AudioManager.OnAudioFocusChangeListener focusListener = change -> ui.post(() -> {
    if (isFinishing() || isDestroyed()) return;
    switch (change) {
      case AudioManager.AUDIOFOCUS_LOSS:
        pausedByFocusLoss = false;
        if (isPlaying) pausePlayback();
        break;
      case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
        if (isPlaying) { pausedByFocusLoss = true; pausePlayback(); }
        break;
      case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
        if (player != null && isPlaying) { player.setVolume(0.2f, 0.2f); ducked = true; }
        break;
      case AudioManager.AUDIOFOCUS_GAIN:
        if (ducked && player != null) { player.setVolume(1f, 1f); ducked = false; }
        if (pausedByFocusLoss) { pausedByFocusLoss = false; resumePlayback(); }
        break;
    }
  });

  // ============================================================
  // Запуск (как у видеоплеера)
  // ============================================================

  public static void start(Context context, String path) {
    ArrayList<String> list = new ArrayList<>();
    list.add(path);
    start(context, list, 0);
  }

  public static void start(Context context, ArrayList<String> paths, int startIndex) {
    if (paths == null || paths.isEmpty()) return;
    if (startIndex < 0 || startIndex >= paths.size()) startIndex = 0;
    Intent i = new Intent(context, MAS_AudioPlayerActivity.class);
    i.putStringArrayListExtra(EXTRA_PATHS, paths);
    i.putExtra(EXTRA_START, startIndex);
    i.putExtra(EXTRA_PATH, paths.get(startIndex));
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    context.startActivity(i);
  }

  // ============================================================
  // Lifecycle
  // ============================================================

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    setContentView(R.layout.activity_audio_player);

    log = MealseLogger.get(this, TAG);
    log.log("onCreate");

    ArrayList<String> input = getIntent().getStringArrayListExtra(EXTRA_PATHS);
    if (input != null && !input.isEmpty()) {
      playlist.addAll(input);
      currentIndex = getIntent().getIntExtra(EXTRA_START, 0);
      if (currentIndex < 0 || currentIndex >= playlist.size()) currentIndex = 0;
    } else {
      String single = getIntent().getStringExtra(EXTRA_PATH);
      if (single != null) { playlist.add(single); currentIndex = 0; }
    }

    initViews();
    setupListeners();
    MediaPlaybackService.setController(this, MAS_AudioPlayerActivity.class); // ★
    refreshEmptyState();

    if (!playlist.isEmpty()) playAudio(playlist.get(currentIndex));
  }

  private void initViews() {
    touchArea = findViewById(R.id.ap_touch_area);
    cover = findViewById(R.id.ap_cover);
    loading = findViewById(R.id.ap_loading);
    btnBack = findViewById(R.id.ap_btn_back);
    btnOpen = findViewById(R.id.ap_btn_open);
    btnDocs = findViewById(R.id.ap_btn_docs);
    btnPlayPause = findViewById(R.id.ap_btn_play_pause);
    btnPrev = findViewById(R.id.ap_btn_prev);
    btnNext = findViewById(R.id.ap_btn_next);
    btnRepeat = findViewById(R.id.ap_btn_repeat);
    seekBar = findViewById(R.id.ap_seekbar);
    tvCurrent = findViewById(R.id.ap_time_current);
    tvTotal = findViewById(R.id.ap_time_total);
    tvTitle = findViewById(R.id.ap_title);
    tvTrackName = findViewById(R.id.ap_track_name);
    tvArtist = findViewById(R.id.ap_track_artist);
    emptyView = findViewById(R.id.ap_empty);
  }

  private void setupListeners() {
    btnOpen.setOnClickListener(v -> launchAudioPicker());
    btnDocs.setOnClickListener(v -> launchDirPicker());
    btnBack.setOnClickListener(v -> {
      ui.removeCallbacksAndMessages(null);
      releasePlayer();
      finish();
    });
    btnPlayPause.setOnClickListener(v -> togglePlayPause());
    btnPrev.setOnClickListener(v -> playPrev());
    btnNext.setOnClickListener(v -> playNext());
    btnRepeat.setOnClickListener(v -> cycleRepeat());

    // ★ Тап по обложке: play/pause; свайп влево/вправо — переключение трека
    gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
      @Override public boolean onDown(MotionEvent e) { return true; }
      @Override public boolean onSingleTapConfirmed(MotionEvent e) { togglePlayPause(); return true; }
      @Override
      public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
        if (e1 == null || e2 == null) return false;
        float dx = e2.getX() - e1.getX();
        float dy = e2.getY() - e1.getY();
        if (Math.abs(dy) > Math.abs(dx)) return false;
        if (Math.abs(dx) < 120) return false;
        if (Math.abs(vx) < 200) return false;
        if (dx < 0) playNext(); else playPrev();
        return true;
      }
    });
    touchArea.setOnTouchListener((v, event) -> {
      gestureDetector.onTouchEvent(event);
      return true;
    });

    seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override
      public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
        if (fromUser && player != null && isPrepared) {
          int dur = player.getDuration();
          tvCurrent.setText(formatTime((int) ((progress / 100.0) * dur)));
        }
      }
      @Override public void onStartTrackingTouch(SeekBar sb) { isSeeking = true; }
      @Override
      public void onStopTrackingTouch(SeekBar sb) {
        isSeeking = false;
        if (player != null && isPrepared) {
          int pos = (int) ((sb.getProgress() / 100.0) * player.getDuration());
          player.seekTo(pos);
          pendingSeekMs = pos;
        }
        if (isPlaying) ui.post(updateProgress);
      }
    });

    updateProgress = new Runnable() {
      @Override public void run() {
        updateProgressInternal();
        if (isPlaying && !isSeeking) ui.postDelayed(this, 500);
      }
    };
  }

  // ============================================================
  // MediaPlayer
  // ============================================================

  private void playAudio(String path) {
    releasePlayer();
    loading.setVisibility(View.VISIBLE);

    try {
      player = new MediaPlayer();
      player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK); // ★ CPU не спит при выключенном экране
      player.setAudioStreamType(AudioManager.STREAM_MUSIC);

      Uri uri = resolveUri(path);
      if (uri != null) player.setDataSource(this, uri);
      else player.setDataSource(path);

      final int seekTo = pendingSeekMs;
      pendingSeekMs = 0;

      player.setOnPreparedListener(mp -> {
        isPrepared = true;
        loading.setVisibility(View.GONE);
        onPrepared(seekTo);
      });

      player.setOnCompletionListener(mp -> {
        isPlaying = false;
        isPaused = false;
        updatePlayPauseIcon();
        MediaPlaybackService.notifyState(notifTitle(), notifArtist(), false); // ★
        if (repeatMode == REPEAT_ONE) {
          try {
            mp.seekTo(0);
            mp.start();
            isPlaying = true;
            updatePlayPauseIcon();
            ui.post(updateProgress);
            MediaPlaybackService.notifyState(notifTitle(), notifArtist(), true); // ★
          } catch (Throwable ignored) {}
          return;
        }
        // ★ Автопереход на следующий трек, если есть
        if (currentIndex < playlist.size() - 1) {
          ui.postDelayed(this::playNext, 300);
        } else if (repeatMode == REPEAT_ALL && !playlist.isEmpty()) {
          ui.postDelayed(() -> {
            currentIndex = 0;
            pendingSeekMs = 0;
            playAudio(playlist.get(0));
          }, 300);
        }
      });

      player.setOnErrorListener((mp, what, extra) -> {
        loading.setVisibility(View.GONE);
        log.logError("MediaPlayer error what=" + what + " extra=" + extra, null);
        toast("Ошибка воспроизведения (" + what + ")");
        return true;
      });

      player.setOnInfoListener((mp, what, extra) -> {
        if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) loading.setVisibility(View.VISIBLE);
        else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END) loading.setVisibility(View.GONE);
        return false;
      });

      player.prepareAsync();

      tvTitle.setText(new File(path).getName());
      loadCoverAndMeta(path);
      updatePrevNextButtons();
    } catch (IOException | IllegalArgumentException e) {
      loading.setVisibility(View.GONE);
      log.logError("prepare failed", e);
      toast("Ошибка: " + e.getMessage());
    }
  }

  private Uri resolveUri(String path) {
    if (path == null) return null;
    if (path.startsWith("content://")) return Uri.parse(path);
    if (path.startsWith("file://")) {
      try {
        return FileProvider.getUriForFile(this, getPackageName() + ".fileprovider",
            new File(path.substring(7)));
      } catch (Exception e) { return null; }
    }
    try {
      return FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", new File(path));
    } catch (Exception e) { return null; }
  }

  private void onPrepared(int seekToMs) {
    int dur = player.getDuration();
    tvTotal.setText(formatTime(dur));
    seekBar.setMax(100);
    seekBar.setProgress(0);
    if (seekToMs > 0) {
      try { player.seekTo(seekToMs); } catch (IllegalStateException ignored) {}
      if (dur > 0) seekBar.setProgress((int) ((seekToMs / (float) dur) * 100));
    }
    startPlayback();
  }

  private void startPlayback() {
    if (player == null || !isPrepared) return;
    requestFocus();
    player.start();
    isPlaying = true;
    isPaused = false;
    updatePlayPauseIcon();
    ui.post(updateProgress);
    MediaPlaybackService.start(this, notifTitle(), notifArtist(), true); // ★
  }

  private void pausePlayback() {
    if (player == null || !isPlaying) return;
    player.pause();
    isPlaying = false;
    isPaused = true;
    updatePlayPauseIcon();
    abandonFocus();
    MediaPlaybackService.notifyState(notifTitle(), notifArtist(), false); // ★ уведомление остаётся, кнопка «Пуск»
  }

  private void resumePlayback() {
    if (player == null || !isPrepared || !isPaused) return;
    requestFocus();
    player.start();
    isPlaying = true;
    isPaused = false;
    updatePlayPauseIcon();
    ui.post(updateProgress);
    MediaPlaybackService.start(this, notifTitle(), notifArtist(), true); // ★
  }

  private void togglePlayPause() {
    if (isPlaying) pausePlayback();
    else if (isPaused) resumePlayback();
    else startPlayback();
  }

  private void releasePlayer() {
    if (player != null) {
      try { player.release(); } catch (Throwable ignored) {}
      player = null;
    }
    isPrepared = false;
    isPlaying = false;
    isPaused = false;
    ducked = false;
    ui.removeCallbacks(updateProgress);
    if (loading != null) loading.setVisibility(View.GONE);
  }

  private void updateProgressInternal() {
    if (player == null || !isPrepared || isSeeking) return;
    try {
      int pos = player.getCurrentPosition();
      int dur = player.getDuration();
      if (dur > 0) {
        seekBar.setProgress((int) ((pos / (float) dur) * 100));
        tvCurrent.setText(formatTime(pos));
      }
    } catch (IllegalStateException ignored) {}
  }

  private void updatePlayPauseIcon() {
    int res = isPlaying ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play;
    if (btnPlayPause != null) btnPlayPause.setImageResource(res);
  }

  // ============================================================
  // Плейлист: следующее / предыдущее / повтор
  // ============================================================

  private void playNext() {
    if (playlist.isEmpty()) return;
    if (currentIndex < playlist.size() - 1) currentIndex++;
    else if (repeatMode == REPEAT_ALL) currentIndex = 0;
    else { toast("Последний трек"); return; }
    pendingSeekMs = 0;
    playAudio(playlist.get(currentIndex));
    toast("Следующий трек (" + (currentIndex + 1) + "/" + playlist.size() + ")");
  }

  private void playPrev() {
    if (playlist.isEmpty()) return;
    if (currentIndex > 0) currentIndex--;
    else if (repeatMode == REPEAT_ALL) currentIndex = playlist.size() - 1;
    else { toast("Первый трек"); return; }
    pendingSeekMs = 0;
    playAudio(playlist.get(currentIndex));
    toast("Предыдущий трек (" + (currentIndex + 1) + "/" + playlist.size() + ")");
  }

  private void updatePrevNextButtons() {
    boolean wrap = repeatMode == REPEAT_ALL && playlist.size() > 1;
    if (btnPrev != null) btnPrev.setEnabled(currentIndex > 0 || wrap);
    if (btnNext != null) btnNext.setEnabled(currentIndex < playlist.size() - 1 || wrap);
  }

  private void cycleRepeat() {
    repeatMode = (repeatMode + 1) % 3;
    switch (repeatMode) {
      case REPEAT_ALL:
        btnRepeat.setText("🔁"); btnRepeat.setAlpha(1f); toast("Повтор: весь плейлист"); break;
      case REPEAT_ONE:
        btnRepeat.setText("🔂"); btnRepeat.setAlpha(1f); toast("Повтор: один трек"); break;
      default:
        btnRepeat.setText("🔁"); btnRepeat.setAlpha(0.4f); toast("Повтор: выключен"); break;
    }
    updatePrevNextButtons();
  }

  // ============================================================
  // Обложка и теги
  // ============================================================

  private void loadCoverAndMeta(String path) {
    final String key = path;
    cover.setTag(key);
    Bitmap cached = coverCache.get(key);
    if (cached != null) cover.setImageBitmap(cached);
    else cover.setImageResource(R.drawable.ic_file_audio);

    String name = new File(path).getName();
    int dot = name.lastIndexOf('.');
    tvTrackName.setText(dot > 0 ? name.substring(0, dot) : name);
    tvArtist.setText("");
    tvArtist.setVisibility(View.GONE);

    coverExec.execute(() -> {
      String title = null, artist = null, album = null;
      Bitmap bmp = coverCache.get(key);
      MediaMetadataRetriever r = new MediaMetadataRetriever();
      try {
        r.setDataSource(path);
        title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
        artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
        album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM);
        if (bmp == null) {
          byte[] pic = r.getEmbeddedPicture();
          if (pic != null) bmp = decodeScaled(pic, 512);
          if (bmp != null) coverCache.put(key, bmp);
        }
      } catch (Throwable ignored) {
      } finally {
        try { r.release(); } catch (Throwable ignored) {}
      }

      final Bitmap fb = bmp;
      final String ft = title, fa = artist, fal = album;
      ui.post(() -> {
        if (isFinishing() || isDestroyed() || !key.equals(cover.getTag())) return;
        if (fb != null) cover.setImageBitmap(fb);
        if (ft != null && !ft.trim().isEmpty()) tvTrackName.setText(ft.trim());
        StringBuilder sb = new StringBuilder();
        if (fa != null && !fa.trim().isEmpty()) sb.append(fa.trim());
        if (fal != null && !fal.trim().isEmpty()) {
          if (sb.length() > 0) sb.append(" — ");
          sb.append(fal.trim());
        }
        if (sb.length() > 0) { tvArtist.setText(sb); tvArtist.setVisibility(View.VISIBLE); }
        // ★ Освежаем уведомление реальными теговими данными
        MediaPlaybackService.notifyState(notifTitle(), notifArtist(), isPlaying);
      });
    });
  }

  private static Bitmap decodeScaled(byte[] data, int maxSide) {
    BitmapFactory.Options bounds = new BitmapFactory.Options();
    bounds.inJustDecodeBounds = true;
    BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
    int side = Math.max(bounds.outWidth, bounds.outHeight);
    if (side <= 0) return null;
    int sample = 1;
    while (side / (sample * 2) >= maxSide) sample *= 2;
    BitmapFactory.Options opts = new BitmapFactory.Options();
    opts.inSampleSize = sample;
    return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
  }

  // ============================================================
  // ★ MediaPlaybackService.Controller — кнопки уведомления/локскрина
  // ============================================================

  @Override public void onTogglePlayPause() { togglePlayPause(); }
  @Override public void onNext() { playNext(); }
  @Override public void onPrev() { playPrev(); }
  @Override public boolean isPlayingNow() { return isPlaying; }

  @Override
  public void onStopPlayback() {
    pausePlayback();
    MediaPlaybackService.stop(this);
  }

  private String notifTitle() {
    CharSequence cs = tvTrackName != null ? tvTrackName.getText() : null;
    if (cs != null && cs.length() > 0) return cs.toString();
    if (!playlist.isEmpty()) return new File(playlist.get(currentIndex)).getName();
    return "Аудио";
  }

  private String notifArtist() {
    CharSequence cs = tvArtist != null ? tvArtist.getText() : null;
    return cs != null ? cs.toString() : "";
  }

  // ============================================================
  // Аудиофокус
  // ============================================================

  private void requestFocus() {
    if (am == null) am = (AudioManager) getSystemService(AUDIO_SERVICE);
    if (am == null) return;
    if (Build.VERSION.SDK_INT >= 26) {
      if (focusRequest == null) {
        focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build())
            .setOnAudioFocusChangeListener(focusListener)
            .build();
      }
      am.requestAudioFocus(focusRequest);
    } else {
      am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
    }
  }

  private void abandonFocus() {
    if (am == null) return;
    if (Build.VERSION.SDK_INT >= 26 && focusRequest != null) {
      am.abandonAudioFocusRequest(focusRequest);
    } else {
      am.abandonAudioFocus(focusListener);
    }
  }

  // ============================================================
  // Пустое состояние / выбор файла / выбор папки (как у видео)
  // ============================================================

  private void refreshEmptyState() {
    emptyView.setVisibility(playlist.isEmpty() ? View.VISIBLE : View.GONE);
  }

  private void loadSingleAudio(String path) {
    playlist.clear();
    playlist.add(path);
    currentIndex = 0;
    pendingSeekMs = 0;
    refreshEmptyState();
    playAudio(path);
  }

  private void launchAudioPicker() {
    try {
      Intent i = new Intent(this, FileManagerActivity.class);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
      i.putExtra(FileManagerActivity.EXTRA_PICK_EXTENSIONS, AudioDocuments.EXTENSIONS);
      startActivityForResult(i, REQ_OPEN_AUDIO);
    } catch (Exception e) {
      toast("Не удалось открыть файловый менеджер: " + e.getMessage());
    }
  }

  private void launchDirPicker() {
    try {
      Intent i = new Intent(this, FileManagerActivity.class);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE_FOLDER, true);
      startActivityForResult(i, REQ_PICK_DIR_FOR_AUDIO);
    } catch (Exception e) {
      toast("Не удалось открыть файловый менеджер: " + e.getMessage());
    }
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (resultCode != RESULT_OK || data == null) return;

    if (requestCode == REQ_PICK_DIR_FOR_AUDIO) {
      String dir = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
      if (dir == null || dir.isEmpty()) { toast("Папка не выбрана"); return; }
      File rootDir = new File(dir);
      if (!rootDir.isDirectory()) { toast("Это не папка"); return; }
      Intent i = new Intent(this, AudioDocsListActivity.class);
      i.putExtra(AudioDocsListActivity.EXTRA_ROOT, rootDir.getAbsolutePath());
      startActivity(i);
      return;
    }

    if (requestCode != REQ_OPEN_AUDIO) return;
    String path = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
    if (path == null || path.isEmpty()) {
      ArrayList<String> ps = data.getStringArrayListExtra(FileManagerActivity.EXTRA_PICKED_PATHS);
      if (ps != null && !ps.isEmpty()) path = ps.get(0);
    }
    if (path == null || path.isEmpty()) { toast("Файл не выбран"); return; }
    File f = new File(path);
    if (!f.exists() || !f.isFile()) { toast("Файл недоступен"); return; }
    loadSingleAudio(f.getAbsolutePath());
  }

  // ============================================================
  // ★ Lifecycle — ФОНОВОЕ ВОСПРОИЗВЕДЕНИЕ
  // ============================================================

  @Override
  protected void onPause() {
    super.onPause();
    // ★ НЕ паузим: при блокировке экрана/сворачивании звук продолжается.
    // Процесс держит MediaPlaybackService (foreground, mediaPlayback).
  }

  @Override
  protected void onResume() {
    super.onResume();
    MediaPlaybackService.setController(this, MAS_AudioPlayerActivity.class); // ★ перерегистрация
    // ★ Авто-возобновление убрано: пауза теперь только по кнопке пользователя,
    // возвращение в плеер не должно переопределять её.
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    releasePlayer();
    if (MediaPlaybackService.clearController(this)) MediaPlaybackService.stop(this); // ★
    abandonFocus();
    ui.removeCallbacksAndMessages(null);
    try { coverExec.shutdownNow(); } catch (Throwable ignored) {}
    coverCache.evictAll();
  }

  @Override
  public boolean onKeyDown(int keyCode, KeyEvent event) {
    switch (keyCode) {
      case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
      case KeyEvent.KEYCODE_SPACE:
        togglePlayPause();
        return true;
      case KeyEvent.KEYCODE_DPAD_LEFT:
        if (player != null && isPrepared)
          player.seekTo(Math.max(0, player.getCurrentPosition() - 5000));
        return true;
      case KeyEvent.KEYCODE_DPAD_RIGHT:
        if (player != null && isPrepared)
          player.seekTo(Math.min(player.getDuration(), player.getCurrentPosition() + 5000));
        return true;
    }
    return super.onKeyDown(keyCode, event);
  }

  private String formatTime(int ms) {
    long totalSec = ms / 1000;
    long h = totalSec / 3600;
    long m = (totalSec % 3600) / 60;
    long s = totalSec % 60;
    if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
    return String.format(Locale.US, "%02d:%02d", m, s);
  }

  private void toast(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }
}