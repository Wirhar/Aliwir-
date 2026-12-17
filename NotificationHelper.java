package com.example.aliwir;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import androidx.annotation.RequiresApi;
import androidx.core.app.NotificationCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * «Сообщение» о событиях дня на главном/лок-скрине.
 *
 * ★ Главный фикс звука: на Android 8+ звук уведомления определяется КАНАЛОМ,
 * а не setSound() самого уведомления. Поэтому мелодия выбирается внутри приложения
 * (см. SettingsActivity → «Звук напоминаний») и применяется к каналу —
 * обновлять звук существующего канала системой разрешено (в отличие от важности).
 */
public final class NotificationHelper {

  public static final String SOUND_CHANNEL_ID = "calendar_sound_channel";
  /** Новый канал: события с вариантом «Без звука» не должны звучать через звуковой канал. */
  public static final String SILENT_CHANNEL_ID = "calendar_silent_channel";
  public static final String VISUAL_CHANNEL_ID = "calendar_visual_channel";
  public static final int LOCKSCREEN_NOTIFICATION_ID = 999;
  /**
   * Ключ в aliwir_settings:
   *  нет ключа / null → системный звук по умолчанию;
   *  пустая строка ""  → «Без звука»;
   *  иначе             → сохранённый URI выбранной мелодии.
   */
  public static final String KEY_REMINDER_SOUND = "reminder_sound_uri";
  private static final String TAG = "NotificationHelper";

  private NotificationHelper() {}

  /** Текущая мелодия напоминаний. null = «Без звука» (пустая строка в настройках). */
  public static Uri getReminderSound(Context c) {
    try {
      String s = c.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE)
          .getString(KEY_REMINDER_SOUND, null);
      if (s == null) return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
      if (s.isEmpty()) return null;
      return Uri.parse(s);
    } catch (Throwable t) {
      return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
    }
  }

  /** Сохраняет выбранную мелодию (null = «Без звука») и сразу применяет к каналу. */
  public static void setReminderSound(Context c, Uri uri) {
    try {
      c.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE).edit()
          .putString(KEY_REMINDER_SOUND, uri == null ? "" : uri.toString()).apply();
    } catch (Throwable ignored) {}
    updateSoundChannel(c);
  }

  /** Обновляет звук существующего канала без его пересоздания — выбор пользователя не сбрасывается. */
  public static void updateSoundChannel(Context c) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
    try {
      NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
      if (nm == null) return;
      NotificationChannel ch = nm.getNotificationChannel(SOUND_CHANNEL_ID);
      if (ch == null) {
        ensureChannels(c);
        ch = nm.getNotificationChannel(SOUND_CHANNEL_ID);
      }
      if (ch == null) return;
      ch.setSound(getReminderSound(c), notificationAttrs());
      nm.createNotificationChannel(ch); // повторное создание с тем же id = обновление
    } catch (Throwable ignored) {}
  }

  /** Канал для события: «Без звука» → беззвучный канал, иначе канал с мелодией. */
  public static String channelForSound(String reminderSound) {
    return "Без звука".equals(reminderSound) ? SILENT_CHANNEL_ID : SOUND_CHANNEL_ID;
  }

  /** Человекочитаемое название мелодии для настроек. */
  public static String getReminderSoundName(Context c) {
    try {
      String s = c.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE)
          .getString(KEY_REMINDER_SOUND, null);
      if (s != null && s.isEmpty()) return "Без звука";
      Uri uri = getReminderSound(c);
      if (uri == null) return "Без звука";
      if (s == null) return "По умолчанию";
      try {
        Ringtone r = RingtoneManager.getRingtone(c, uri);
        if (r != null) {
          String n = r.getTitle(c);
          if (n != null && !n.isEmpty()) return n;
        }
      } catch (Throwable ignored) {}
      return "Выбранная мелодия";
    } catch (Throwable t) {
      return "По умолчанию";
    }
  }

  /** Каналы создаются ОДИН раз (без delete/recreate — не сбрасываем настройки пользователя). */
  public static void ensureChannels(Context c) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
    NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    if (nm == null) return;
    if (nm.getNotificationChannel(SOUND_CHANNEL_ID) == null) {
      NotificationChannel ch = new NotificationChannel(SOUND_CHANNEL_ID,
          "Звуковые напоминания", NotificationManager.IMPORTANCE_HIGH);
      ch.setDescription("Звуковые напоминания о событиях календаря и дневника");
      ch.enableVibration(true);
      ch.setSound(getReminderSound(c), notificationAttrs());
      ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
      nm.createNotificationChannel(ch);
    }
    if (nm.getNotificationChannel(SILENT_CHANNEL_ID) == null) {
      NotificationChannel ch = new NotificationChannel(SILENT_CHANNEL_ID,
          "Напоминания без звука", NotificationManager.IMPORTANCE_HIGH);
      ch.setDescription("Всплывающее напоминание без звукового сигнала");
      ch.enableVibration(false);
      ch.setSound(null, null);
      ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
      nm.createNotificationChannel(ch);
    }
    if (nm.getNotificationChannel(VISUAL_CHANNEL_ID) == null) {
      NotificationChannel ch = new NotificationChannel(VISUAL_CHANNEL_ID,
          "Визуальные напоминания", NotificationManager.IMPORTANCE_HIGH);
      ch.setDescription("Визуальные напоминания на экране блокировки");
      ch.enableVibration(false);
      ch.setSound(null, null);
      ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
      nm.createNotificationChannel(ch);
    }
  }

  @RequiresApi(Build.VERSION_CODES.O)
  private static AudioAttributes notificationAttrs() {
    return new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build();
  }

  public static void updateLockScreenNotification(Context context) {
    MealseLogger log = MealseLogger.get(context, TAG);
    try {
      Context c = context.getApplicationContext();
      ensureChannels(c);
      NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
      if (nm == null) return;

      CalendarStorageManager sm = new CalendarStorageManager(c);
      long today = DiaryDates.startOfDay(System.currentTimeMillis());
      List<CalendarEvent> todayEvents = sm.getEventsForDate(today);
      sm.close();

      long now = System.currentTimeMillis();
      List<CalendarEvent> visual = new ArrayList<>();
      for (CalendarEvent e : todayEvents) {
        if (e.isHasVisualReminder() && CalendarSync.eventTimestamp(e) > now) visual.add(e);
      }

      if (visual.isEmpty()) {
        nm.cancel(LOCKSCREEN_NOTIFICATION_ID);
        log.log("lockscreen notification cancelled (no future visual events today)");
        return;
      }

      StringBuilder content = new StringBuilder();
      for (int i = 0; i < visual.size(); i++) {
        if (i > 0) content.append("\n");
        content.append(visual.get(i).getDisplayTime()).append(" — ").append(visual.get(i).getTitle());
      }

      Class<?> target = CalendarActivity.class;
      for (CalendarEvent e : visual) {
        if ("diary".equals(e.getSource())) { target = DiaryActivity.class; break; }
      }
      Intent intent = new Intent(c, target);
      // ★ CLEAR_TOP вместо CLEAR_TASK — не уничтожаем главный экран Aliwir
      intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
      PendingIntent pi = PendingIntent.getActivity(c, 0, intent,
          PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

      int n = visual.size();
      String title = "📅 Сегодня " + n + " " + plural(n, "событие", "события", "событий");

      NotificationCompat.Builder b = new NotificationCompat.Builder(c, VISUAL_CHANNEL_ID)
          .setSmallIcon(android.R.drawable.ic_menu_today)
          .setContentTitle(title)
          .setContentText(content.toString())
          .setStyle(new NotificationCompat.BigTextStyle().bigText(content.toString()))
          .setPriority(NotificationCompat.PRIORITY_HIGH)
          .setCategory(NotificationCompat.CATEGORY_EVENT)
          .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
          .setOngoing(true)
          .setAutoCancel(false)
          .setContentIntent(pi)
          .setSound(null)
          .setVibrate(null)
          .setDefaults(0);

      nm.notify(LOCKSCREEN_NOTIFICATION_ID, b.build());
      log.log("lockscreen notification updated: " + n + " events, target=" + target.getSimpleName());
    } catch (Exception e) {
      log.logError("updateLockScreenNotification", e);
    }
  }

  /** Русское склонение: 1 событие / 2 события / 5 событий. */
  public static String plural(long n, String one, String few, String many) {
    long h = Math.abs(n) % 100;
    long t = h % 10;
    if (h > 10 && h < 20) return many;
    if (t == 1) return one;
    if (t >= 2 && t <= 4) return few;
    return many;
  }
}
