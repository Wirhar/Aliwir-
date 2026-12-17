package com.example.aliwir;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

/**
 * Единая логика Runtime-разрешений для всех экранов приложения.
 *
 * Проблема, которую решает: после двух отказов пользователя (или отключения тумблера
 * в системных настройках) системный диалог запроса разрешения больше не появляется,
 * а requestPermissions() молча возвращает отказ. Из-за этого переключатель в настройках
 * «залипал»: повторное включение ни к чему не вело. Теперь в этом состоянии приложение
 * сразу ведёт пользователя на нужную страницу системных настроек.
 */
public final class PermissionHelper {

  /** Что делать с разрешением в ответ на нажатие переключателя / запрос. */
  public enum Action {
    GRANTED,                  // разрешение уже включено — отключать умеет только система
    REQUEST,                  // можно показать системный диалог
    OPEN_NOTIFICATION_SETTINGS, // молча отказано — открываем страницу «Уведомления» этого приложения
    OPEN_APP_SETTINGS           // молча отказано — открываем страницу приложения в системных настройках
  }

  private static final String PREFIX_ASKED = "asked_";

  private PermissionHelper() {}

  /** Возвращает требуемое действие для разрешения (нужен Activity). */
  public static Action plan(Activity activity, String perm) {
    if (activity.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED)
      return Action.GRANTED;
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M)
      return Action.OPEN_APP_SETTINGS;

    boolean askedBefore = prefs(activity).getBoolean(askKey(perm), false);
    // Системный диалог ещё покажется: либо это первый запрос,
    // либо пользователь не запрещал «навсегда» (shouldShowRequestPermissionRationale == true)
    if (!askedBefore || activity.shouldShowRequestPermissionRationale(perm))
      return Action.REQUEST;

    return Manifest.permission.POST_NOTIFICATIONS.equals(perm)
        ? Action.OPEN_NOTIFICATION_SETTINGS
        : Action.OPEN_APP_SETTINGS;
  }

  /** Запоминаем, что системный запрос уже показывали (после двух отказов он больше не появится). */
  public static void markAsked(Context c, String perm) {
    prefs(c).edit().putBoolean(askKey(perm), true).apply();
  }

  /** Страница уведомлений именно этого приложения: главный тумблер + все каналы. */
  public static void openNotificationSettings(Activity a) {
    try {
      Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
      i.putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName());
      a.startActivity(i);
    } catch (Throwable t) {
      openAppSettings(a);
    }
  }

  /** Страница приложения в системных настройках (все разрешения одним списком). */
  public static void openAppSettings(Activity a) {
    try {
      Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
      i.setData(Uri.parse("package:" + a.getPackageName()));
      a.startActivity(i);
    } catch (Throwable t) {
      Toast.makeText(a, "Откройте настройки приложения вручную", Toast.LENGTH_LONG).show();
    }
  }

  private static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE);
  }

  private static String askKey(String perm) {
    return PREFIX_ASKED + perm;
  }
}
