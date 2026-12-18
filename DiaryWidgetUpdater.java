package com.example.aliwir;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.TypedValue;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Логика виджета ежедневника: сборка содержимого, настройки (вкл/выкл, размер,
 * тема, размер шрифта шапки).
 *
 * Виджет показывает задачи на текущий день в хронологическом порядке
 * (время + заголовок + подчёркивание; у повторяющихся задач линия штриховая).
 * Список внутри виджета прокручивается (RemoteViewsService-адаптер).
 * Тап по строке открывает именно эту задачу в ежедневнике.
 * Обновление происходит: при изменении событий (через CalendarSync.syncDiaryToCalendar),
 * при входе в ежедневник и по расписанию провайдера (раз в 30 минут).
 * Время в шапке идёт через TextClock — обновляется само, без пересборки виджета.
 */
public final class DiaryWidgetUpdater {

  /** Ключи настроек в aliwir_settings. */
  public static final String KEY_ENABLED = "diary_widget_enabled";
  public static final String KEY_SIZE = "diary_widget_size";        // 0=компактный,1=средний,2=большой
  public static final String KEY_THEME = "diary_widget_theme";      // 0=светлая,1=тёмная,2=акцентная,3=прозрачная
  public static final String KEY_HEADER_SIZE = "diary_widget_header_size"; // размер шрифта шапки, sp

  /** Максимум задач в зависимости от размера: S/M/L. */
  private static final int[] MAX_ROWS = {4, 8, 12};

  /** Цвета по темам: { фон(drawable), заголовок, время, второстепенный текст }. */
  private static final int[] THEME_BG = {
      R.drawable.widget_bg_light, R.drawable.widget_bg_dark,
      R.drawable.widget_bg_accent, R.drawable.widget_bg_transparent };
  private static final int[] THEME_TITLE = { 0xFF212121, 0xFFF2F2F2, 0xFFFFFFFF, 0xFFFFFFFF };
  private static final int[] THEME_TIME = { 0xFF7A5CE0, 0xFFB39DDB, 0xFFFFD66B, 0xFF9FC8FF };
  private static final int[] THEME_SUB = { 0xFF757575, 0xFF9E9E9E, 0xCCFFFFFF, 0xB3FFFFFF };

  /** Штриховая линия-подчёркивание по темам (цвет совпадает с цветом времени). */
  private static final int[] THEME_LINE_DASH = {
      R.drawable.widget_line_dash_light, R.drawable.widget_line_dash_dark,
      R.drawable.widget_line_dash_accent, R.drawable.widget_line_dash_transparent };

  private static final String TAG = "DiaryWidgetUpdater";

  private DiaryWidgetUpdater() {}

  private static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE);
  }

  public static boolean isEnabled(Context c) { return prefs(c).getBoolean(KEY_ENABLED, true); }
  public static void setEnabled(Context c, boolean v) {
    prefs(c).edit().putBoolean(KEY_ENABLED, v).apply();
  }

  public static int getSize(Context c) { return clampSize(prefs(c).getInt(KEY_SIZE, 1)); }
  public static void setSize(Context c, int v) {
    prefs(c).edit().putInt(KEY_SIZE, clampSize(v)).apply();
  }

  public static int getTheme(Context c) { return clampTheme(prefs(c).getInt(KEY_THEME, 0)); }
  public static void setTheme(Context c, int v) {
    prefs(c).edit().putInt(KEY_THEME, clampTheme(v)).apply();
  }

  /** Размер шрифта шапки (время, день недели, дата), sp. По умолчанию 20. */
  public static int getHeaderSize(Context c) {
    return Math.max(10, Math.min(30, prefs(c).getInt(KEY_HEADER_SIZE, 20)));
  }
  public static void setHeaderSize(Context c, int v) {
    prefs(c).edit().putInt(KEY_HEADER_SIZE, Math.max(10, Math.min(30, v))).apply();
  }

  private static int clampSize(int v) { return Math.max(0, Math.min(2, v)); }
  private static int clampTheme(int v) { return Math.max(0, Math.min(3, v)); }

  /** Цвета и ресурсы по теме — общие для виджета и фабрики списка. */
  public static int titleColor(int theme) { return THEME_TITLE[clampTheme(theme)]; }
  public static int timeColor(int theme) { return THEME_TIME[clampTheme(theme)]; }
  public static int subColor(int theme) { return THEME_SUB[clampTheme(theme)]; }
  public static int maxRows(Context c) { return MAX_ROWS[getSize(c)]; }
  public static int lineDashDrawable(int theme) {
    return THEME_LINE_DASH[clampTheme(theme)];
  }

  /** Обновить все экземпляры виджета на главном экране. */
  public static void updateAll(Context context) {
    try {
      Context c = context.getApplicationContext();
      AppWidgetManager mgr = AppWidgetManager.getInstance(c);
      if (mgr == null) return;
      int[] ids = mgr.getAppWidgetIds(new ComponentName(c, DiaryWidget.class));
      if (ids == null || ids.length == 0) return;
      for (int id : ids) {
        RemoteViews views = buildViews(c, id);
        mgr.updateAppWidget(id, views);
        mgr.notifyAppWidgetViewDataChanged(id, R.id.widget_list);
      }
    } catch (Throwable t) {
      MealseLogger.get(context, TAG).logError("updateAll", t);
    }
  }

  /** Собирает содержимое виджета (шапка + прокручиваемый список задач). */
  public static RemoteViews buildViews(Context c, int appWidgetId) {
    boolean enabled = isEnabled(c);
    int theme = getTheme(c);
    int title = titleColor(theme);
    int sub = subColor(theme);
    int headerSize = getHeaderSize(c);

    RemoteViews views = new RemoteViews(c.getPackageName(), R.layout.diary_widget);
    views.setInt(R.id.widget_root, "setBackgroundResource", THEME_BG[theme]);

    // Шапка: время (TextClock обновляется само), день недели, дата, счётчик задач
    views.setTextColor(R.id.widget_header_time, title);
    views.setTextColor(R.id.widget_header_day, sub);
    views.setTextColor(R.id.widget_header_date, title);
    views.setTextColor(R.id.widget_header_count, sub);
    views.setTextViewTextSize(R.id.widget_header_time, TypedValue.COMPLEX_UNIT_SP, headerSize);
    views.setTextViewTextSize(R.id.widget_header_day, TypedValue.COMPLEX_UNIT_SP, Math.max(8, headerSize - 6));
    views.setTextViewTextSize(R.id.widget_header_date, TypedValue.COMPLEX_UNIT_SP, Math.max(8, headerSize - 6));

    views.setTextViewText(R.id.widget_header_day,
        new SimpleDateFormat("EEEE", new Locale("ru")).format(new Date()));
    views.setTextViewText(R.id.widget_header_date,
        new SimpleDateFormat("d MMMM", new Locale("ru")).format(new Date()));

    int count = 0;
    try {
      DiaryStorageManager sm = new DiaryStorageManager(c);
      count = sm.getEventCountForDate(DiaryDates.startOfDay(System.currentTimeMillis()));
      sm.close();
    } catch (Throwable ignored) {}
    views.setTextViewText(R.id.widget_header_count, enabled
        ? count + " " + NotificationHelper.plural(count, "задача", "задачи", "задач")
        : "");

    // Тап по фону виджета → открыть ежедневник
    views.setOnClickPendingIntent(R.id.widget_root,
        openDiaryIntent(c, 1000, null));

    // Прокручиваемый список задач (адаптер из DiaryWidgetViewsService)
    Intent svc = new Intent(c, DiaryWidgetViewsService.class);
    svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
    svc.setData(Uri.parse("widget://diary/" + appWidgetId));
    views.setRemoteAdapter(R.id.widget_list, svc);
    views.setPendingIntentTemplate(R.id.widget_list, openDiaryIntent(c, 1001, null));
    views.setEmptyView(R.id.widget_list, R.id.widget_empty);
    views.setTextViewText(R.id.widget_empty, enabled
        ? "Нет задач на сегодня"
        : "Виджет выключен — включите в ежедневнике");
    views.setTextColor(R.id.widget_empty, sub);
    return views;
  }

  /** PendingIntent на DiaryActivity (с задачей — через fill-in intent из адаптера). */
  private static PendingIntent openDiaryIntent(Context c, int requestCode, String eventId) {
    Intent i = new Intent(c, DiaryActivity.class);
    i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    if (eventId != null) i.putExtra("open_event_id", eventId);
    return PendingIntent.getActivity(c, requestCode, i,
        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }
}
