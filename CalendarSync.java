package com.example.aliwir;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Синхронизация дневник → календарь + планирование напоминаний + broadcast обновления UI. Фикс Barsic: устаревшие (выполненные/удалённые) события дневника теперь УДАЛЯЮТСЯ из календаря, поэтому «сообщения» на главном/лок-скрине не зависают.
 */
public final class CalendarSync {

  public static final String ACTION_UPDATE = "com.example.aliwir.action.UPDATE_CALENDAR";
  private static final String TAG = "CalendarSync";

  private CalendarSync() {
  }

  public static CalendarEvent fromDiary(DiaryEvent e) {
    CalendarEvent ce = new CalendarEvent();
    ce.setId(e.getId());
    ce.setDate(e.getDate());
    ce.setTime(e.getTime());
    ce.setTitle(e.getTitle());
    ce.setDescription(e.getDescription());
    ce.setHasSoundReminder(e.isHasSoundReminder());
    ce.setSoundReminderTime(e.getSoundReminderTime());
    ce.setSoundReminderSound(e.getSoundReminderSound());
    ce.setHasVisualReminder(e.isHasVisualReminder());
    ce.setCreatedAt(e.getCreatedAt());
    ce.setSource("diary");
    return ce;
  }

  public static void syncDiaryToCalendar(Context c) {
    MealseLogger log = MealseLogger.get(c, TAG);
    DiaryStorageManager dm = new DiaryStorageManager(c);
    CalendarStorageManager cm = new CalendarStorageManager(c);
    try {
      List<DiaryEvent> active = dm.getAllActiveEvents();
      Map<String, DiaryEvent> byId = new HashMap<>();
      for (DiaryEvent e : active)
        byId.put(e.getId(), e);

      List<CalendarEvent> cal = cm.loadEvents();
      int removed = 0;
      Iterator<CalendarEvent> it = cal.iterator();
      while (it.hasNext()) {
        CalendarEvent ce = it.next();
        if ("diary".equals(ce.getSource()) && !byId.containsKey(ce.getId())) {
          it.remove();
          removed++;
        }
      }
      for (DiaryEvent e : active) {
        CalendarEvent ce = fromDiary(e);
        boolean found = false;
        for (int i = 0; i < cal.size(); i++) {
          if (cal.get(i).getId().equals(e.getId())) {
            cal.set(i, ce);
            found = true;
            break;
          }
        }
        if (!found)
          cal.add(ce);
      }
      cm.saveAllEvents(cal);
      log.log("sync diary→calendar: active=" + active.size() + ", removedStale=" + removed);
      NotificationHelper.updateLockScreenNotification(c);
      DiaryWidgetUpdater.updateAll(c); // виджет живёт вместе с ежедневником
      sendUpdateBroadcast(c);
    } catch (Exception e) {
      log.logError("syncDiaryToCalendar failed", e);
    } finally {
      dm.close();
      cm.close();
    }
  }

  public static void sendUpdateBroadcast(Context c) {
    try {
      Intent i = new Intent(ACTION_UPDATE);
      i.setPackage(c.getPackageName());
      c.sendBroadcast(i);
      MealseLogger.get(c, TAG).log("UPDATE broadcast sent");
    } catch (Exception e) {
      MealseLogger.get(c, TAG).logError("sendUpdateBroadcast", e);
    }
  }

  public static long eventTimestamp(CalendarEvent e) {
    try {
      java.util.Calendar cal = java.util.Calendar.getInstance();
      cal.setTimeInMillis(e.getDate());
      String[] tp = e.getTime().split(":");
      if (tp.length == 2) {
        cal.set(java.util.Calendar.HOUR_OF_DAY, Integer.parseInt(tp[0]));
        cal.set(java.util.Calendar.MINUTE, Integer.parseInt(tp[1]));
        cal.set(java.util.Calendar.SECOND, 0);
        cal.set(java.util.Calendar.MILLISECOND, 0);
      }
      return cal.getTimeInMillis();
    } catch (Exception ex) {
      return e.getDate();
    }
  }

  public static void scheduleSoundReminder(Context c, CalendarEvent e) {
    MealseLogger log = MealseLogger.get(c, TAG);
    if (e == null || !e.isHasSoundReminder())
      return;
    long reminderTime = e.getSoundReminderTime();
    if (reminderTime <= System.currentTimeMillis()) {
      log.log("reminder skipped (past): " + e.getTitle());
      return;
    }
    try {
      AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
      if (am == null)
        return;
      PendingIntent pi = buildReminderIntent(c, e);
      boolean exact = true;
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
        exact = false;
        log.warn("exact alarms not allowed → inexact for " + e.getTitle());
      }
      if (exact) {
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminderTime, pi);
      } else {
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminderTime, pi);
      }
      log.log("reminder scheduled: " + e.getTitle() + " at " + new Date(reminderTime));
    } catch (Exception ex) {
      log.logError("scheduleSoundReminder: " + e.getTitle(), ex);
    }
  }

  public static void cancelSoundReminder(Context c, String eventId) {
    if (eventId == null)
      return;
    try {
      AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
      Intent intent = new Intent(c, CalendarReminderReceiver.class);
      PendingIntent pi = PendingIntent.getBroadcast(c, eventId.hashCode(), intent,
          PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
      if (am != null)
        am.cancel(pi);
      MealseLogger.get(c, TAG).log("reminder cancelled: id=" + eventId);
    } catch (Exception ex) {
      MealseLogger.get(c, TAG).logError("cancelSoundReminder", ex);
    }
  }

  /** Планирует все будущие напоминания из объединённого хранилища календаря. */
  public static void scheduleAllFutureReminders(Context c) {
    MealseLogger log = MealseLogger.get(c, TAG);
    CalendarStorageManager cm = new CalendarStorageManager(c);
    long now = System.currentTimeMillis();
    int n = 0;
    for (CalendarEvent e : cm.loadEvents()) {
      if (e.isHasSoundReminder() && e.getSoundReminderTime() > now) {
        scheduleSoundReminder(c, e);
        n++;
      }
    }
    cm.close();
    log.log("scheduled " + n + " future reminders");
  }

  private static PendingIntent buildReminderIntent(Context c, CalendarEvent e) {
    Intent intent = new Intent(c, CalendarReminderReceiver.class);
    intent.putExtra("event_title", e.getTitle());
    intent.putExtra("event_description", e.getDescription());
    intent.putExtra("event_time", e.getDisplayTime());
    intent.putExtra("event_id", e.getId());
    intent.putExtra("reminder_sound", e.getSoundReminderSound());
    intent.putExtra("has_sound_reminder", true);
    intent.putExtra("source", e.getSource());
    return PendingIntent.getBroadcast(c, e.getId().hashCode(), intent,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }
}