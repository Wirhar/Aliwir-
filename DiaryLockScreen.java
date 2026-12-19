package com.example.aliwir;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.view.View;
import android.widget.RemoteViews;

import androidx.core.app.NotificationCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Постоянная карточка ежедневника на экране блокировки.
 *
 * ★ Тихая: канал IMPORTANCE_LOW + setOnlyAlertOnce + стабильный setWhen —
 *   обновление карточки НЕ всплывает и не звучит.
 * ★ Не удаляется: FLAG_NO_CLEAR | FLAG_ONGOING_EVENT + setOngoing(true),
 *   а если пользователь всё же смахнул (Android 14+ это разрешает) —
 *   setDeleteIntent мгновенно восстанавливает её.
 * ★ Не перепубликуется без нужды: если карточка уже показана и содержимое
 *   не изменилось — notify() не вызывается вообще.
 * ★ Показывается даже когда задач нет («Нет задач на сегодня»).
 */
public final class DiaryLockScreen {

  public static final String KEY_ENABLED = "diary_lock_card_enabled";
  private static final String KEY_SIG = "diary_lock_card_sig";
  private static final String KEY_WHEN = "diary_lock_card_when";

  public static final String ACTION_REPOST = "com.example.aliwir.lock.REPOST";

  private static final String CHANNEL_ID = "diary_lock_card";
  private static final int NOTIF_ID = 997;
  private static final int MAX_ROWS = 4;
  private static final String TAG = "DiaryLockScreen";

  private DiaryLockScreen() {}

  private static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE);
  }

  public static boolean isEnabled(Context c) { return prefs(c).getBoolean(KEY_ENABLED, false); }

  public static void setEnabled(Context c, boolean v) {
    prefs(c).edit().putBoolean(KEY_ENABLED, v).apply();
    MealseLogger.get(c, TAG).logState("lockCard", String.valueOf(v));
    if (v) update(c, true);
    else cancel(c);
  }

  public static void cancel(Context c) {
    try {
      NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
      if (nm != null) nm.cancel(NOTIF_ID);
      prefs(c).edit().remove(KEY_SIG).remove(KEY_WHEN).apply();
      MealseLogger.get(c, TAG).log("карточка снята (выключена)");
    } catch (Throwable ignored) {}
  }

  public static boolean hasNotificationPermission(Context c) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true;
    return c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
        == PackageManager.PERMISSION_GRANTED;
  }

  /** Тихий канал: без звука, без вибрации, без всплытия. */
  private static void ensureChannel(Context c) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
    NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    if (nm == null) return;
    NotificationChannel old = nm.getNotificationChannel(CHANNEL_ID);
    if (old != null && old.getImportance() > NotificationManager.IMPORTANCE_LOW) {
      nm.deleteNotificationChannel(CHANNEL_ID);   // понизить важность можно только пересозданием
      old = null;
    }
    if (old != null) return;
    NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
        "Ежедневник на экране блокировки", NotificationManager.IMPORTANCE_LOW);
    ch.setDescription("Постоянная карточка: живые часы и задачи дня");
    ch.setSound(null, null);
    ch.enableVibration(false);
    ch.enableLights(false);
    ch.setShowBadge(false);
    ch.setBypassDnd(false);
    ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
    nm.createNotificationChannel(ch);
  }

  public static void update(Context context) { update(context, false); }

  /**
   * @param force true — перепубликовать даже если содержимое не менялось
   *              (используется после смахивания пользователем).
   */
  public static void update(Context context, boolean force) {
    MealseLogger log = MealseLogger.get(context, TAG);
    try {
      Context c = context.getApplicationContext();
      NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
      if (nm == null) return;

      if (!isEnabled(c)) { return; }                       // выключено — ничего не делаем
      if (!hasNotificationPermission(c) || !nm.areNotificationsEnabled()) {
        log.warn("нет разрешения на уведомления — карточка не показана");
        return;
      }
      ensureChannel(c);

      int text = DiaryWidgetUpdater.textColor(c);
      int sub = DiaryWidgetUpdater.subColor(c);
      int bg = DiaryWidgetUpdater.bgColor(c) | 0xFF000000;

      List<DiaryEvent> events = null;
      try {
        DiaryStorageManager sm = new DiaryStorageManager(c);
        events = sm.getEventsForDate(DiaryDates.startOfDay(System.currentTimeMillis()));
        sm.close();
      } catch (Throwable t) {
        log.logError("чтение задач", t);
      }

      String sig = signature(c, events, text, bg);
      boolean posted = isPosted(nm);
      String last = prefs(c).getString(KEY_SIG, null);

      // ★ главный анти-спам: уже показана и ничего не изменилось — не трогаем
      if (posted && !force && sig.equals(last)) {
        log.log("без изменений — карточка не перепубликуется");
        return;
      }

      int count = events == null ? 0 : events.size();
      String countStr = count + " " + NotificationHelper.plural(count, "задача", "задачи", "задач");

      RemoteViews small = buildCard(c, text, sub, bg, countStr, events, false);
      RemoteViews big = buildCard(c, text, sub, bg, countStr, events, true);

      Intent open = new Intent(c, DiaryActivity.class);
      open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
      PendingIntent pi = PendingIntent.getActivity(c, 3100, open,
          PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

      // ★ стабильное время: пока карточка висит, when не меняется —
      //   система не считает её «новой» и не всплывает повторно
      long when = prefs(c).getLong(KEY_WHEN, 0L);
      if (when == 0L || !posted) when = System.currentTimeMillis();

      NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL_ID)
          .setSmallIcon(android.R.drawable.ic_menu_today)
          .setContentTitle("Ежедневник")
          .setContentText(countStr)
          .setStyle(new NotificationCompat.DecoratedCustomViewStyle())
          .setCustomContentView(small)
          .setCustomBigContentView(big)
          .setContentIntent(pi)
          .setDeleteIntent(repostIntent(c))     // ★ смахнули → мгновенно восстанавливаем
          .setOngoing(true)
          .setAutoCancel(false)
          .setOnlyAlertOnce(true)
          .setShowWhen(false)
          .setWhen(when)
          .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
          .setCategory(NotificationCompat.CATEGORY_SERVICE)
          .setPriority(NotificationCompat.PRIORITY_LOW)
          .setSound(null)
          .setVibrate(null)
          .setDefaults(0);

      Notification n = b.build();
      n.flags |= Notification.FLAG_NO_CLEAR | Notification.FLAG_ONGOING_EVENT;

      nm.notify(NOTIF_ID, n);
      prefs(c).edit().putString(KEY_SIG, sig).putLong(KEY_WHEN, when).apply();
      log.log("карточка опубликована: задач=" + count + ", posted=" + posted + ", force=" + force);
    } catch (Throwable t) {
      log.logError("update", t);
    }
  }

  /** Карточка сейчас в статус-баре? */
  private static boolean isPosted(NotificationManager nm) {
    try {
      for (StatusBarNotification s : nm.getActiveNotifications()) {
        if (s.getId() == NOTIF_ID) return true;
      }
    } catch (Throwable ignored) {}
    return false;
  }

  private static PendingIntent repostIntent(Context c) {
    Intent i = new Intent(c, DiaryLockScreenReceiver.class);
    i.setAction(ACTION_REPOST);
    return PendingIntent.getBroadcast(c, 3101, i,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  /** Отпечаток содержимого — чтобы не перепубликовать без изменений. */
  private static String signature(Context c, List<DiaryEvent> events, int text, int bg) {
    StringBuilder sb = new StringBuilder();
    sb.append(DiaryDates.startOfDay(System.currentTimeMillis())).append('|')
        .append(text).append('|').append(bg).append('|')
        .append(DiaryWidgetUpdater.isEnabled(c)).append('|')
        .append(events == null ? 0 : events.size());
    if (events != null) {
      int n = Math.min(events.size(), MAX_ROWS);
      for (int i = 0; i < n; i++) {
        DiaryEvent e = events.get(i);
        sb.append('|').append(e.getId()).append(':').append(e.getTime()).append(':')
            .append(e.getTitle()).append(':').append(e.isImportant())
            .append(':').append(e.isRepeating());
      }
    }
    return sb.toString();
  }

  private static RemoteViews buildCard(Context c, int text, int sub, int bg, String countStr,
      List<DiaryEvent> events, boolean expanded) {
    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.diary_lock_card);
    v.setInt(R.id.lock_root, "setBackgroundColor", bg);
    v.setTextColor(R.id.lock_time, text);
    v.setTextColor(R.id.lock_day, sub);
    v.setTextColor(R.id.lock_date, text);
    v.setTextColor(R.id.lock_count, sub);

    Locale ru = new Locale("ru");
    Date now = new Date();
    v.setTextViewText(R.id.lock_day, new SimpleDateFormat("EEEE", ru).format(now));
    v.setTextViewText(R.id.lock_date, new SimpleDateFormat("d MMMM", ru).format(now));
    v.setTextViewText(R.id.lock_count, countStr);

    v.removeAllViews(R.id.lock_rows);
    if (!expanded) {
      v.setViewVisibility(R.id.lock_rows, View.GONE);
      return v;
    }
    v.setViewVisibility(R.id.lock_rows, View.VISIBLE);

    if (events == null || events.isEmpty()) {
      RemoteViews row = new RemoteViews(c.getPackageName(), R.layout.diary_lock_row);
      row.setTextViewText(R.id.lock_row_time, "");
      row.setTextViewText(R.id.lock_row_title, "Нет задач на сегодня");
      row.setTextColor(R.id.lock_row_title, sub);
      row.setViewVisibility(R.id.lock_row_line, View.GONE);
      v.addView(R.id.lock_rows, row);
      return v;
    }

    int n = Math.min(events.size(), MAX_ROWS);
    for (int i = 0; i < n; i++) {
      DiaryEvent e = events.get(i);
      RemoteViews row = new RemoteViews(c.getPackageName(), R.layout.diary_lock_row);
      int tc = DiaryWidgetUpdater.eventTimeColor(e, c);
      String time = (e.getTime() == null || e.getTime().isEmpty()) ? "весь день" : e.getTime();
      row.setTextViewText(R.id.lock_row_time, time);
      row.setTextColor(R.id.lock_row_time, tc);
      row.setTextViewText(R.id.lock_row_title, e.getTitle() == null ? "" : e.getTitle());
      row.setTextColor(R.id.lock_row_title, text);
      row.setImageViewResource(R.id.lock_row_line, DiaryWidgetUpdater.lineDrawable(e.isRepeating()));
      row.setInt(R.id.lock_row_line, "setColorFilter", tc);
      v.addView(R.id.lock_rows, row);
    }
    if (events.size() > n) {
      RemoteViews more = new RemoteViews(c.getPackageName(), R.layout.diary_lock_row);
      more.setTextViewText(R.id.lock_row_time, "");
      more.setTextViewText(R.id.lock_row_title, "…ещё " + (events.size() - n));
      more.setTextColor(R.id.lock_row_title, sub);
      more.setViewVisibility(R.id.lock_row_line, View.GONE);
      v.addView(R.id.lock_rows, more);
    }
    return v;
  }

  // ============================================================
  // Поддержка keyguard и переходы в настройки
  // ============================================================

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

  public static boolean openLockScreenWidgetSettings(Activity a) {
    Intent[] tries = {
        new Intent(Settings.ACTION_DISPLAY_SETTINGS),
        new Intent(Settings.ACTION_SECURITY_SETTINGS),
        new Intent(Settings.ACTION_SETTINGS)
    };
    for (Intent i : tries) {
      try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        a.startActivity(i);
        MealseLogger.get(a, TAG).log("открыты настройки: " + i.getAction());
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