package com.example.aliwir;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

/**
 * ★ ПОСТОЯННАЯ КАРТОЧКА НА ЭКРАНЕ БЛОКИРОВКИ ОТКЛЮЧЕНА.
 *
 * Причина: заменить системную заставку локскрина нельзя, а постоянное
 * уведомление — единственный способ «висеть» там всегда, и оно мешало.
 * Теперь на экране блокировки появляются только уведомления напоминаний
 * в назначенное время (CalendarReminderReceiver) — их можно смахнуть.
 *
 * Класс оставлен как: (а) одноразовый уборщик старой карточки/каналов,
 * (б) набор переходов в системные настройки.
 */
public final class DiaryLockScreen {

  /** Всегда false — функция постоянного показа удалена. */
  public static final String KEY_ENABLED = "diary_lock_card_enabled";
  private static final String KEY_CLEANED = "diary_lock_card_cleaned";

  private static final int NOTIF_ID = 997;
  private static final String CHANNEL_OLD = "diary_lock_card";
  private static final String CHANNEL_MIN = "diary_lock_card_min";
  private static final String TAG = "DiaryLockScreen";

  private DiaryLockScreen() {}

  private static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE);
  }

  /** ★ Всегда выключено. */
  public static boolean isEnabled(Context c) { return false; }

  public static void setEnabled(Context c, boolean v) {
    prefs(c).edit().putBoolean(KEY_ENABLED, false).apply();
    cleanup(c);
  }

  /** ★ Вызывается из DiaryWidgetUpdater.updateAll — только уборка, ничего не публикует. */
  public static void update(Context context) { cleanup(context); }

  public static void update(Context context, boolean force) { cleanup(context); }

  public static void cancel(Context c) { cleanup(c); }

  public static void markUnposted(Context c) { /* больше не нужно */ }

  /** Снимает старую карточку и удаляет её каналы — один раз. */
  public static void cleanup(Context context) {
    try {
      Context c = context.getApplicationContext();
      NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
      if (nm == null) return;
      nm.cancel(NOTIF_ID);
      if (prefs(c).getBoolean(KEY_CLEANED, false)) return;

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        if (nm.getNotificationChannel(CHANNEL_OLD) != null) nm.deleteNotificationChannel(CHANNEL_OLD);
        if (nm.getNotificationChannel(CHANNEL_MIN) != null) nm.deleteNotificationChannel(CHANNEL_MIN);
      }
      prefs(c).edit()
          .putBoolean(KEY_CLEANED, true)
          .putBoolean(KEY_ENABLED, false)
          .remove("diary_lock_card_sig")
          .remove("diary_lock_card_when")
          .remove("diary_lock_card_posted")
          .remove("diary_lock_card_last_post")
          .apply();
      MealseLogger.get(c, TAG).log("постоянная карточка и её каналы удалены");
    } catch (Throwable t) {
      MealseLogger.get(context, TAG).logError("cleanup", t);
    }
  }

  // ---------- диагностика и переходы в настройки ----------

  public static boolean keyguardDeclared(Context c) {
    try {
      AppWidgetManager mgr = AppWidgetManager.getInstance(c);
      ComponentName me = new ComponentName(c, DiaryWidget.class);
      for (AppWidgetProviderInfo i : mgr.getInstalledProviders()) {
        if (me.equals(i.provider)) {
          boolean ok = (i.widgetCategory & AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD) != 0;
          MealseLogger.get(c, TAG).log("keyguardDeclared=" + ok + ", category=" + i.widgetCategory);
          return ok;
        }
      }
    } catch (Throwable t) {
      MealseLogger.get(c, TAG).logError("keyguardDeclared", t);
    }
    return false;
  }
  
  public static boolean hasNotificationPermission(Context c) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)
      return true;
    return c.checkSelfPermission(
        android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
  }

  public static boolean openLockScreenWidgetSettings(Activity a) {
    Intent[] tries = { new Intent(Settings.ACTION_DISPLAY_SETTINGS),
        new Intent(Settings.ACTION_SECURITY_SETTINGS), new Intent(Settings.ACTION_SETTINGS) };
    for (Intent i : tries) {
      try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        a.startActivity(i);
        return true;
      } catch (Throwable ignored) {}
    }
    return false;
  }

  public static void openNotificationSettings(Activity a) {
    try {
      Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
      i.putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName());
      i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      a.startActivity(i);
    } catch (Throwable t) {
      openLockScreenWidgetSettings(a);
    }
  }
}