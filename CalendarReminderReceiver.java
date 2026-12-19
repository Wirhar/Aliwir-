package com.example.aliwir;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;

public class CalendarReminderReceiver extends BroadcastReceiver {

  private static final String TAG = "CalendarReminderReceiver";

  @Override
  public void onReceive(Context context, Intent intent) {
    MealseLogger log = MealseLogger.get(context, TAG);
    String title = intent.getStringExtra("event_title");
    String description = intent.getStringExtra("event_description");
    String time = intent.getStringExtra("event_time");
    String eventId = intent.getStringExtra("event_id");
    String reminderSound = intent.getStringExtra("reminder_sound");
    boolean hasSound = intent.getBooleanExtra("has_sound_reminder", false);
    String source = intent.getStringExtra("source");

    log.log("reminder fired: id=" + eventId + ", title=" + title + ", source=" + source);
    if (!hasSound)
      return;
    if (title == null)
      title = "📅 Напоминание";

    // Автоперезапись повторяющихся событий дневника + планирование следующего повторения
    try {
      if (eventId != null) {
        DiaryStorageManager dm = new DiaryStorageManager(context);
        DiaryEvent e = dm.getEventById(eventId);
        if (e != null && e.isRepeating() && e.isActive()) {
          DiaryEvent next = dm.completeEvent(eventId);
          CalendarSync.syncDiaryToCalendar(context);
          if (next != null && next.isHasSoundReminder()) {
            CalendarSync.scheduleSoundReminder(context, CalendarSync.fromDiary(next));
            log.log("next repeating reminder scheduled: " + next.getDisplayDate());
          }
        }
        dm.close();
      }
    } catch (Exception e) {
      log.logError("auto-repeat processing", e);
    }

    String content = "⏰ " + title + " в " + (time != null ? time : "");
    if (description != null && !description.isEmpty())
      content += "\n📝 " + description;
    showSoundNotification(context, title, content, eventId, reminderSound, source);
    NotificationHelper.updateLockScreenNotification(context);
  }

  private void showSoundNotification(Context context, String title, String content, String eventId,
      String reminderSound, String source) {
    MealseLogger log = MealseLogger.get(context, TAG);
    NotificationManager nm = (NotificationManager) context
        .getSystemService(Context.NOTIFICATION_SERVICE);
    if (nm == null)
      return;
    NotificationHelper.ensureChannels(context);

    Class<?> target = "diary".equals(source) ? DiaryActivity.class : CalendarActivity.class;
    Intent intent = new Intent(context, target);
    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    PendingIntent pi = PendingIntent.getActivity(context, eventId != null ? eventId.hashCode() : 0,
        intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

    // ★ Канал выбирается по варианту звука события:
    // «Без звука» → беззвучный канал, иначе канал с выбранной в настройках мелодией.
    // На Android 8+ именно канал определяет звук; setSound() самого уведомления системой игнорируется.
    String channelId = NotificationHelper.channelForSound(reminderSound);
    NotificationCompat.Builder b = new NotificationCompat.Builder(context,
        NotificationHelper.SOUND_CHANNEL_ID).setSmallIcon(android.R.drawable.ic_menu_today)
        .setContentTitle("🔔 " + title).setContentText(content)
        .setStyle(new NotificationCompat.BigTextStyle().bigText(content))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC) // ★ видно на локскрине
        .setContentIntent(pi).setAutoCancel(true) // ★ смахивается и исчезает по тапу
        .setOngoing(false) // ★ НЕ постоянное
        .setOnlyAlertOnce(true).setShowWhen(true).setWhen(System.currentTimeMillis());

    if ("Без звука".equals(reminderSound)) {
      b.setSound(null);
    } else {
      b.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
    }

    int id = eventId != null ? eventId.hashCode() : (int) System.currentTimeMillis();
    nm.notify(id, b.build());
    log.log("sound notification shown: id=" + id + ", channel=" + channelId);
  }
}
