package com.example.aliwir;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import java.util.ArrayList;
import java.util.List;

/** «Сообщение» о событиях дня на главном/лок-скрине. Исправлены склонение, устаревшие события, каналы. */
public final class NotificationHelper {

  public static final String SOUND_CHANNEL_ID = "calendar_sound_channel";
  public static final String VISUAL_CHANNEL_ID = "calendar_visual_channel";
  public static final int LOCKSCREEN_NOTIFICATION_ID = 999;
  private static final String TAG = "NotificationHelper";

  private NotificationHelper() {}

  /** Каналы создаются ОДИН раз (без delete/recreate — не сбрасываем настройки пользователя). */
  public static void ensureChannels(Context c) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
    NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    if (nm == null) return;
    if (nm.getNotificationChannel(SOUND_CHANNEL_ID) == null) {
      NotificationChannel ch = new NotificationChannel(SOUND_CHANNEL_ID,
          "Звуковые напоминания", NotificationManager.IMPORTANCE_HIGH);
      ch.setDescription("Звуковые напоминания о событиях календаря");
      ch.enableVibration(true);
      ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), null);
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