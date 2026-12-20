package com.example.aliwir;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;

/**
 * ★ Фоновое воспроизведение медиа (аудио и видео).
 *
 * MediaPlayer остаётся в плеере (MAS_AudioPlayerActivity / MAS_VideoPlayerActivity),
 * а этот foreground-сервис:
 *   1) держит процесс живым при выключенном экране (тип mediaPlayback);
 *   2) показывает медиа-уведомление с кнопками управления;
 *   3) даёт MediaSession для локскрина и гарнитуры.
 *
 * Управление — через статический Controller (тот же процесс, главный поток).
 * Обновления состояния — прямым вызовом instance.update(): startService из фона
 * запрещён на Android 8+/12+, а прямой вызов в своём процессе — нет.
 */
public class MediaPlaybackService extends Service {

  public interface Controller {
    void onTogglePlayPause();
    void onNext();
    void onPrev();
    void onStopPlayback();
    boolean isPlayingNow();
  }

  private static final String CHANNEL_ID = "aliwir_media_playback";
  private static final int NOTIF_ID = 4710;

  private static final String ACTION_START  = "com.example.aliwir.media.START";
  private static final String ACTION_TOGGLE = "com.example.aliwir.media.TOGGLE";
  private static final String ACTION_NEXT   = "com.example.aliwir.media.NEXT";
  private static final String ACTION_PREV   = "com.example.aliwir.media.PREV";
  private static final String ACTION_STOP   = "com.example.aliwir.media.STOP";

  private static final String EXTRA_TITLE   = "title";
  private static final String EXTRA_ARTIST  = "artist";
  private static final String EXTRA_PLAYING = "playing";

  private static volatile MediaPlaybackService instance;
  private static Controller controller;
  private static Class<?> controllerActivity;

  private MediaSession session;
  private String title = "", artist = "";
  private boolean playing = false;

  // ============================================================
  // API для плееров
  // ============================================================

  /** Регистрация плеера. Если играл другой плеер — ставим его на паузу (не смешиваем звук). */
  public static void setController(Controller c, Class<?> activityClass) {
    Controller old = controller;
    if (old != null && old != c && old.isPlayingNow()) {
      try { old.onTogglePlayPause(); } catch (Throwable ignored) {}
    }
    controller = c;
    controllerActivity = activityClass;
  }

  /** @return true, если снят именно текущий контроллер (тогда вызывающий гасит сервис). */
  public static boolean clearController(Controller c) {
    if (controller == c) {
      controller = null;
      controllerActivity = null;
      return true;
    }
    return false;
  }

  /** Запуск/обновление. Если сервис уже жив — прямой вызов (безопасно из фона). */
  public static void start(Context ctx, String title, String artist, boolean playing) {
    MediaPlaybackService s = instance;
    if (s != null) { s.update(title, artist, playing); return; }
    Intent i = new Intent(ctx, MediaPlaybackService.class);
    i.setAction(ACTION_START);
    i.putExtra(EXTRA_TITLE, title);
    i.putExtra(EXTRA_ARTIST, artist);
    i.putExtra(EXTRA_PLAYING, playing);
    try {
      if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
      else ctx.startService(i);
    } catch (Throwable ignored) {
      // Запрет старта FGS из фона — воспроизведение не прерываем, уведомления не будет
    }
  }

  /** Обновить уведомление, если сервис запущен (иначе no-op). */
  public static void notifyState(String title, String artist, boolean playing) {
    MediaPlaybackService s = instance;
    if (s != null) s.update(title, artist, playing);
  }

  public static void stop(Context ctx) {
    try { ctx.stopService(new Intent(ctx, MediaPlaybackService.class)); } catch (Throwable ignored) {}
  }

  // ============================================================
  // Service
  // ============================================================

  @Override
  public void onCreate() {
    super.onCreate();
    instance = this;
    createChannel();
    session = new MediaSession(this, "AliwirMedia");
    session.setCallback(new MediaSession.Callback() {
      @Override public void onPlay()  { Controller c = controller; if (c != null && !c.isPlayingNow()) c.onTogglePlayPause(); }
      @Override public void onPause() { Controller c = controller; if (c != null && c.isPlayingNow())  c.onTogglePlayPause(); }
      @Override public void onSkipToNext()     { Controller c = controller; if (c != null) c.onNext(); }
      @Override public void onSkipToPrevious() { Controller c = controller; if (c != null) c.onPrev(); }
      @Override public void onStop() { Controller c = controller; if (c != null) c.onStopPlayback(); else stopSelf(); }
    });
    session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
        | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
  }

  @Override
  public int onStartCommand(Intent intent, int flags, int startId) {
    if (intent == null) { stopSelf(); return START_NOT_STICKY; }
    String action = intent.getAction() != null ? intent.getAction() : ACTION_START;
    Controller c = controller;
    switch (action) {
      case ACTION_START:
        title = intent.getStringExtra(EXTRA_TITLE);
        artist = intent.getStringExtra(EXTRA_ARTIST);
        playing = intent.getBooleanExtra(EXTRA_PLAYING, true);
        promoteAndNotify();
        break;
      case ACTION_TOGGLE:
        if (c != null) c.onTogglePlayPause(); else stopSelf();
        break;
      case ACTION_NEXT:
        if (c != null) c.onNext();
        break;
      case ACTION_PREV:
        if (c != null) c.onPrev();
        break;
      case ACTION_STOP:
        if (c != null) c.onStopPlayback();
        stopSelf();
        break;
    }
    return START_NOT_STICKY;
  }

  @Override
  public void onTaskRemoved(Intent rootIntent) {
    // Приложение смахнули из недавних — плеер умрёт вместе с активностью, гасим сервис
    stopSelf();
    super.onTaskRemoved(rootIntent);
  }

  @Override
  public void onDestroy() {
    instance = null;
    if (session != null) {
      session.setActive(false);
      session.release();
      session = null;
    }
    stopForeground(true);
    super.onDestroy();
  }

  @Override
  public IBinder onBind(Intent intent) { return null; }

  // ============================================================
  // Уведомление + MediaSession
  // ============================================================

  private void update(String t, String a, boolean p) {
    if (t != null) title = t;
    artist = a != null ? a : "";
    playing = p;
    promoteAndNotify();
  }

  private void promoteAndNotify() {
    Notification n = buildNotification();
    try {
      if (Build.VERSION.SDK_INT >= 29) {
        startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
      } else {
        startForeground(NOTIF_ID, n);
      }
    } catch (Throwable t) {
      // Android 12+: отказ в старте FGS из фона — хотя бы обновим уведомление
      NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
      if (nm != null) nm.notify(NOTIF_ID, n);
    }
    updateSessionState();
  }

  private Notification buildNotification() {
    Notification.Builder b;
    if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, CHANNEL_ID);
    else b = new Notification.Builder(this);

    b.setSmallIcon(R.drawable.ic_play)
        .setContentTitle(title != null && !title.isEmpty() ? title : "Aliwir")
        .setContentText(artist != null && !artist.isEmpty() ? artist
            : (playing ? "Воспроизведение" : "Пауза"))
        .setOngoing(playing)
        .setOnlyAlertOnce(true)
        .setShowWhen(false)
        .setVisibility(Notification.VISIBILITY_PUBLIC);

    if (controllerActivity != null) {
      Intent open = new Intent(this, controllerActivity);
      open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
          | Intent.FLAG_ACTIVITY_SINGLE_TOP
          | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
      b.setContentIntent(PendingIntent.getActivity(this, 0, open, piFlags()));
    }

    b.addAction(android.R.drawable.ic_media_previous, "Предыдущий", actionPi(ACTION_PREV, 1));
    b.addAction(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
        playing ? "Пауза" : "Пуск", actionPi(ACTION_TOGGLE, 2));
    b.addAction(android.R.drawable.ic_media_next, "Следующий", actionPi(ACTION_NEXT, 3));
    b.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Стоп", actionPi(ACTION_STOP, 4));
    b.setDeleteIntent(actionPi(ACTION_STOP, 5)); // смахнули паузнутое уведомление → стоп

    if (session != null) {
      b.setStyle(new Notification.MediaStyle()
          .setMediaSession(session.getSessionToken())
          .setShowActionsInCompactView(0, 1, 2));
    }
    return b.build();
  }

  private PendingIntent actionPi(String action, int req) {
    Intent i = new Intent(this, MediaPlaybackService.class);
    i.setAction(action);
    return PendingIntent.getService(this, req, i, piFlags());
  }

  private static int piFlags() {
    int f = PendingIntent.FLAG_UPDATE_CURRENT;
    if (Build.VERSION.SDK_INT >= 23) f |= PendingIntent.FLAG_IMMUTABLE;
    return f;
  }

  private void updateSessionState() {
    if (session == null) return;
    session.setPlaybackState(new PlaybackState.Builder()
        .setActions(PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_PLAY
            | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
            | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_STOP)
        .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
            PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
        .build());
    session.setActive(true);
  }

  private void createChannel() {
    if (Build.VERSION.SDK_INT < 26) return;
    NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
    if (nm == null) return;
    NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
        "Воспроизведение медиа", NotificationManager.IMPORTANCE_LOW);
    ch.setDescription("Управление воспроизведением аудио и видео");
    ch.setSound(null, null);
    ch.setShowBadge(false);
    ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
    nm.createNotificationChannel(ch);
  }
}