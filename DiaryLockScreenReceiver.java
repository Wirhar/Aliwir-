package com.example.aliwir;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * ★ Восстанавливает карточку на экране блокировки: • ACTION_REPOST — пользователь смахнул уведомление (deleteIntent); • SCREEN_ON / USER_PRESENT — экран включился (регистрируется в рантайме). Если функция выключена — ничего не публикует.
 */
public class DiaryLockScreenReceiver extends BroadcastReceiver {

  private static final String TAG = "DiaryLockReceiver";

  @Override
  public void onReceive(Context context, Intent intent) {
    String a = intent == null ? null : intent.getAction();
    MealseLogger log = MealseLogger.get(context, TAG);

    if (!DiaryLockScreen.isEnabled(context)) {
      log.log("выключено — не восстанавливаем (" + a + ")");
      return;
    }
    boolean force = DiaryLockScreen.ACTION_REPOST.equals(a);
    log.log("восстановление карточки, action=" + a + ", force=" + force);
    if (DiaryLockScreen.ACTION_REPOST.equals(a)) {
      DiaryLockScreen.markUnposted(context);
    }
    DiaryLockScreen.update(context, DiaryLockScreen.ACTION_REPOST.equals(a));
  }
}