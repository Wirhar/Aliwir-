package com.example.aliwir;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Логика виджета ежедневника: сборка содержимого, настройки (вкл/выкл, размер, тема).
 *
 * Виджет показывает задачи на текущий день в хронологическом порядке
 * (время + заголовок). Тап по строке открывает именно эту задачу в ежедневнике.
 * Обновление происходит: при изменении событий (через CalendarSync.syncDiaryToCalendar),
 * при входе в ежедневник и по расписанию провайдера (раз в 30 минут).
 */
public final class DiaryWidgetUpdater {

  /** Ключи настроек в aliwir_settings. */
  public static final String KEY_ENABLED = "diary_widget_enabled";
  public static final String KEY_SIZE = "diary_widget_size";    // 0=компактный,1=средний,2=большой
  public static final String KEY_THEME = "diary_widget_theme";  // 0=светлая,1=тёмная,2=акцентная

  /** Максимум задач в зависимости от размера: S/M/L. */
  private static final int[] MAX_ROWS = {4, 8, 12};

  /** Цвета по темам: { фон(drawable), заголовок, время, второстепенный текст }. */
  private static final int[] THEME_BG = {
      R.drawable.widget_bg_light, R.drawable.widget_bg_dark, R.drawable.widget_bg_accent };
  private static final int[] THEME_TITLE = { 0xFF212121, 0xFFF2F2F2, 0xFFFFFFFF };
  private static final int[] THEME_TIME = { 0xFF7A5CE0, 0xFFB39DDB, 0xFFFFD66B };
  private static final int[] THEME_SUB = { 0xFF757575, 0xFF9E9E9E, 0xCCFFFFFF };

  private static final String TAG = "DiaryWidgetUpdater";

  private DiaryWidgetUpdater() {}

  private static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE);
  }

  public static boolean isEnabled(Context c) { return prefs(c).getBoolean(KEY_ENABLED, true); }
  public static void setEnabled(Context c, boolean v) {
    prefs(c).edit().putBoolean(KEY_ENABLED, v).apply();
  }

  public static int getSize(Context c) { return clamp(prefs(c).getInt(KEY_SIZE, 1)); }
  public static void setSize(Context c, int v) { prefs(c).edit().putInt(KEY_SIZE, clamp(v)).apply(); }

  public static int getTheme(Context c) { return clamp(prefs(c).getInt(KEY_THEME, 0)); }
  public static void setTheme(Context c, int v) { prefs(c).edit().putInt(KEY_THEME, clamp(v)).apply(); }

  private static int clamp(int v) { return Math.max(0, Math.min(2, v)); }

  /** Обновить все экземпляры виджета на главном экране. */
  public static void updateAll(Context context) {
    try {
      Context c = context.getApplicationContext();
      AppWidgetManager mgr = AppWidgetManager.getInstance(c);
      if (mgr == null) return;
      int[] ids = mgr.getAppWidgetIds(new ComponentName(c, DiaryWidget.class));
      if (ids == null || ids.length == 0) return;
      RemoteViews views = buildViews(c);
      mgr.updateAppWidget(ids, views);
    } catch (Throwable t) {
      MealseLogger.get(context, TAG).logError("updateAll", t);
    }
  }

  /** Собирает содержимое виджета согласно настройкам. */
  public static RemoteViews buildViews(Context c) {
    boolean enabled = isEnabled(c);
    int theme = getTheme(c);
    int maxRows = MAX_ROWS[getSize(c)];

    RemoteViews views = new RemoteViews(c.getPackageName(), R.layout.diary_widget);
    views.setInt(R.id.widget_root, "setBackgroundResource", THEME_BG[theme]);

    // Шапка: «<дата> — N задач» → открыть ежедневник
    String date = new SimpleDateFormat("d MMMM", new Locale("ru")).format(new Date());
    int count = 0;
    try {
      DiaryStorageManager sm = new DiaryStorageManager(c);
      count = sm.getEventCountForDate(DiaryDates.startOfDay(System.currentTimeMillis()));
      sm.close();
    } catch (Throwable ignored) {}
    String header = enabled
        ? "📔 " + date + " — " + count + " " + NotificationHelper.plural(count, "задача", "задачи", "задач")
        : "📔 Виджет выключен";
    views.setTextViewText(R.id.widget_header, header);
    views.setTextColor(R.id.widget_header, THEME_TITLE[theme]);

    Intent open = new Intent(c, DiaryActivity.class);
    open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    PendingIntent openPi = PendingIntent.getActivity(c, 1000, open,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    views.setOnClickPendingIntent(R.id.widget_header, openPi);
    views.setOnClickPendingIntent(R.id.widget_root, openPi);

    views.removeAllViews(R.id.widget_rows);

    if (!enabled) {
      addInfoRow(views, c, theme, "Включите виджет в ежедневнике → 📱 Виджет");
      return views;
    }

    List<DiaryEvent> events;
    try {
      DiaryStorageManager sm = new DiaryStorageManager(c);
      events = sm.getEventsForDate(DiaryDates.startOfDay(System.currentTimeMillis()));
      sm.close();
    } catch (Throwable t) {
      events = null;
    }

    if (events == null || events.isEmpty()) {
      addInfoRow(views, c, theme, "Нет задач на сегодня");
      return views;
    }

    // getEventsForDate уже сортирует по времени (строки вида «HH:mm»)
    int shown = 0;
    for (DiaryEvent e : events) {
      if (shown >= maxRows) break;
      views.addView(R.id.widget_rows, buildRow(c, e, theme));
      shown++;
    }

    int hidden = events.size() - shown;
    if (hidden > 0) {
      RemoteViews more = buildInfoRow(c, theme,
          "+" + hidden + " " + NotificationHelper.plural(hidden, "задача", "задачи", "задач") + " в ежедневнике");
      views.addView(R.id.widget_rows, more);
    }
    return views;
  }

  /** Строка с задачей: время + заголовок, тап открывает задачу. */
  private static RemoteViews buildRow(Context c, DiaryEvent e, int theme) {
    RemoteViews row = new RemoteViews(c.getPackageName(), R.layout.diary_widget_row);
    String time = e.getTime() == null ? "" : e.getTime();
    row.setTextViewText(R.id.widget_row_time, time.isEmpty() ? "весь день" : time);
    row.setTextViewText(R.id.widget_row_title, e.getTitle() == null ? "" : e.getTitle());
    row.setTextColor(R.id.widget_row_time, e.isImportant() ? 0xFFE53935 : THEME_TIME[theme]);
    row.setTextColor(R.id.widget_row_title, THEME_TITLE[theme]);

    Intent i = new Intent(c, DiaryActivity.class);
    i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    i.putExtra("open_event_id", e.getId());
    i.putExtra("date", e.getDate());
    PendingIntent pi = PendingIntent.getActivity(c,
        (e.getId() == null ? "" : e.getId()).hashCode(), i,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    row.setOnClickPendingIntent(R.id.widget_row_item, pi);
    return row;
  }

  /** Информационная строка (пустой день, «+N ещё», «виджет выключен»). */
  private static void addInfoRow(RemoteViews views, Context c, int theme, String text) {
    views.addView(R.id.widget_rows, buildInfoRow(c, theme, text));
  }

  private static RemoteViews buildInfoRow(Context c, int theme, String text) {
    RemoteViews row = new RemoteViews(c.getPackageName(), R.layout.diary_widget_row);
    row.setTextViewText(R.id.widget_row_time, "");
    row.setTextViewText(R.id.widget_row_title, text);
    row.setTextColor(R.id.widget_row_title, THEME_SUB[theme]);
    return row;
  }
}
