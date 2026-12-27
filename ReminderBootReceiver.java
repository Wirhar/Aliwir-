package com.example.aliwir;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * ★ AlarmManager стирает ВСЕ будильники при перезагрузке устройства
 * и при обновлении/переустановке приложения. Этот приёмник восстанавливает
 * расписание напоминаний из хранилища в обоих случаях.
 */
public class ReminderBootReceiver extends BroadcastReceiver {

  @Override
  public void onReceive(Context context, Intent intent) {
    if (intent == null || intent.getAction() == null) return;
    String action = intent.getAction();
    if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
        && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;

    MealseLogger log = MealseLogger.get(context, "ReminderBoot");
    log.log("received " + action + " → перепланирование напоминаний");
    try {
      DiaryStorageManager dm = new DiaryStorageManager(context);
      dm.processPendingRepeatingEvents(); // догон пропущенных повторов
      dm.close();
      CalendarSync.syncDiaryToCalendar(context);
      CalendarSync.scheduleAllFutureReminders(context);
    } catch (Exception e) {
      log.logError("reschedule after boot/update", e);
    }
  }
}