package com.example.aliwir;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

import android.appwidget.AppWidgetProviderInfo;
import java.util.ArrayList;
import java.util.List;

/**
 * Логика виджета ежедневника.
 *
 * ★ ПАЛИТРА (шкала 0..310): 0..9 — БЕЛЫЙ (видимая полоса, а не один пиксель); 10..300 — радуга по порядку: оттенок 0°..290° (красный → оранжевый → жёлтый → зелёный → голубой → синий → фиолетовый); 301..310 — ЧЁРНЫЙ (видимая полоса). Дорожка рисуется прямоугольником (без скругления), иначе края срезаются и сквозь них просвечивает фон — оба конца выглядели белыми.
 *
 * ★ ОБВОДКА ТЕКСТА: цвет обводки = цвет фона виджета, но обводка ВСЕГДА 100% непрозрачная (ползунок «Прозрачность фона» действует только на подложку). Толщина — 6% от размера шрифта: обводка облегает буквы и цифры, не выходя за их пределы. Реализация — WidgetTextBitmap.
 *
 * Два независимых бегунка (текст и фон) берут цвет из одной палитры. Прозрачность фона — отдельный ползунок, влияет только на подложку. Шапка: время = headerSize, день недели = headerSize − HEADER_SUB_DELTA, дата = headerSize − 2×HEADER_SUB_DELTA; межстрочный интервал строк шапки — отдельная настройка (0..40 dp, задаётся отступом сверху у строк день/дата/счётчик). размер счётчика задач не меняется.
 */
public final class DiaryWidgetUpdater {

  // ---------- ★ Обводка текста ----------
  /** Доля толщины обводки от размера шрифта (6%). */
  public static final float OUTLINE_FRACTION = 0.06f;
  /** Размеры шрифтов, заданные в разметке (sp). */
  public static final int ROW_TIME_SP = 13;
  public static final int ROW_TITLE_SP = 14;
  public static final int EMPTY_SP = 13;
  public static final int COUNT_SP = 12;

  // ---------- Ключи настроек ----------
  public static final String KEY_ENABLED = "diary_widget_enabled";
  public static final String KEY_SIZE = "diary_widget_size"; // legacy
  public static final String KEY_THEME = "diary_widget_theme"; // legacy
  public static final String KEY_HEADER_SIZE = "diary_widget_header_size";
  public static final String KEY_BG_ALPHA = "diary_widget_bg_alpha";
  public static final String KEY_TEXT_INDEX = "diary_widget_text_index";
  public static final String KEY_BG_INDEX = "diary_widget_bg_index";
  public static final String KEY_TEXT_HUE = "diary_widget_text_hue"; // legacy
  public static final String KEY_BG_HUE = "diary_widget_bg_hue"; // legacy
  /** ★ Версия шкалы палитры (2 = полосы белого/чёрного по краям). */
  public static final String KEY_PALETTE_VER = "diary_widget_palette_ver";
  private static final int PALETTE_VERSION = 2;

  // ---------- ★ Палитра с полосами по краям ----------
  /** Сколько шагов занимает белая полоса в начале. */
  public static final int WHITE_BAND = 10;
  public static final int RAINBOW_HUE_MAX = 290;
  public static final int RAINBOW_STEPS = RAINBOW_HUE_MAX + 1; // 291
  public static final int RAINBOW_FIRST = WHITE_BAND; // 10
  public static final int RAINBOW_LAST = RAINBOW_FIRST + RAINBOW_STEPS - 1; // 300
  /** Сколько шагов занимает чёрная полоса в конце. */
  public static final int BLACK_BAND = 10;
  public static final int BLACK_FIRST = RAINBOW_LAST + 1; // 301
  public static final int PALETTE_MAX = RAINBOW_LAST + BLACK_BAND; // 310

  /** Совместимость: одиночные индексы-концы. */
  public static final int PALETTE_WHITE_INDEX = 0;
  public static final int PALETTE_BLACK_INDEX = PALETTE_MAX;

  /** Опорные оттенки градиента дорожки. */
  private static final float[] TRACK_HUES = { 0f, 60f, 120f, 180f, 240f, 290f };

  public static final int TEXT_INDEX_DEFAULT = PALETTE_MAX; // чёрный текст
  public static final int BG_INDEX_DEFAULT = 0; // белый фон

  private static final int SUB_ALPHA = 0xB3;
  public static final int IMPORTANT_TIME_COLOR = 0xFFE53935;

  // ---------- Размеры шрифта шапки ----------
  public static final int HEADER_SIZE_MIN = 20;
  public static final int HEADER_SIZE_MAX = 80;
  public static final int HEADER_SIZE_DEFAULT = 20;
  public static final int HEADER_SUB_DELTA = 20; // шаг разницы шрифтов

  // ---------- ★ Межстрочный интервал шапки ----------
  /** Ключ настроек: интервал между строками шапки, dp. */
  public static final String KEY_HEADER_SPACING = "diary_widget_header_spacing";
  /** Диапазон интервала: 0 = как раньше; минус — плотнее стандартного. */
  public static final int HEADER_SPACING_MIN = -20;
  public static final int HEADER_SPACING_MAX = 20;
  public static final int HEADER_SPACING_DEFAULT = 0;

  // ---------- Прозрачность фона ----------
  public static final int BG_ALPHA_MIN = 0;
  public static final int BG_ALPHA_MAX = 100;
  public static final int BG_ALPHA_DEFAULT = 100;

  private static final int SCROLL_SAFETY_CAP = 200;
  public static final boolean PROBE_HEADER_ONLY = false;

  private static final int REQ_OPEN_DIARY = 1000;
  private static final int REQ_OPEN_TASK = 1001;

  /** Сколько задач показываем на локскрине (статический список). */
  private static final int LOCK_MAX_ROWS = 5;

  private static final String TAG = "DiaryWidgetUpdater";

  private DiaryWidgetUpdater() {
  }

  // ============================================================
  // Палитра
  // ============================================================

  public static int clampIndex(int index) {
    return Math.max(0, Math.min(PALETTE_MAX, index));
  }

  /** ★ 0..9 — белый, 10..300 — радуга, 301..310 — чёрный. */
  public static int paletteColor(int index) {
    int i = clampIndex(index);
    if (i < RAINBOW_FIRST)
      return 0xFFFFFFFF;
    if (i > RAINBOW_LAST)
      return 0xFF000000;
    float hue = i - RAINBOW_FIRST; // 0..290
    return Color.HSVToColor(new float[] { hue, 1f, 1f });
  }

  public static String colorName(int index) {
    int i = clampIndex(index);
    if (i < RAINBOW_FIRST)
      return "белый";
    if (i > RAINBOW_LAST)
      return "чёрный";
    float h = i - RAINBOW_FIRST;
    if (h < 15)
      return "красный";
    if (h < 45)
      return "оранжевый";
    if (h < 70)
      return "жёлтый";
    if (h < 100)
      return "салатовый";
    if (h < 150)
      return "зелёный";
    if (h < 195)
      return "голубой";
    if (h < 250)
      return "синий";
    if (h < 275)
      return "сине-фиолетовый";
    return "фиолетовый";
  }

  /**
   * ★ Цвета дорожки: белая полоса, спектр, чёрная полоса. Парные точки на одной позиции дают резкую границу (без размытия в белый).
   */
  public static int[] trackColors() {
    int n = TRACK_HUES.length + 4;
    int[] c = new int[n];
    c[0] = 0xFFFFFFFF;
    c[1] = 0xFFFFFFFF;
    for (int i = 0; i < TRACK_HUES.length; i++) {
      c[2 + i] = Color.HSVToColor(new float[] { TRACK_HUES[i], 1f, 1f });
    }
    c[n - 2] = 0xFF000000;
    c[n - 1] = 0xFF000000;
    return c;
  }

  /** Позиции точек: полосы белого/чёрного занимают свою реальную ширину. */
  public static float[] trackPositions() {
    int n = TRACK_HUES.length + 4;
    float[] p = new float[n];
    float whiteEnd = RAINBOW_FIRST / (float) PALETTE_MAX;
    float blackStart = BLACK_FIRST / (float) PALETTE_MAX;
    p[0] = 0f;
    p[1] = whiteEnd;
    for (int i = 0; i < TRACK_HUES.length; i++) {
      p[2 + i] = whiteEnd + (TRACK_HUES[i] / RAINBOW_HUE_MAX) * (blackStart - whiteEnd);
    }
    p[n - 2] = blackStart;
    p[n - 1] = 1f;
    return p;
  }

  // ============================================================
  // Настройки
  // ============================================================

  private static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE);
  }

  public static boolean isEnabled(Context c) {
    return prefs(c).getBoolean(KEY_ENABLED, true);
  }

  public static void setEnabled(Context c, boolean v) {
    prefs(c).edit().putBoolean(KEY_ENABLED, v).apply();
    MealseLogger.get(c, TAG).logState("enabled", String.valueOf(v));
  }

  public static int getSize(Context c) {
    return Math.max(0, Math.min(2, prefs(c).getInt(KEY_SIZE, 1)));
  }

  public static void setSize(Context c, int v) {
    prefs(c).edit().putInt(KEY_SIZE, Math.max(0, Math.min(2, v))).apply();
  }

  public static int getTextIndex(Context c) {
    ensureMigration(c);
    return clampIndex(prefs(c).getInt(KEY_TEXT_INDEX, TEXT_INDEX_DEFAULT));
  }

  public static void setTextIndex(Context c, int index) {
    prefs(c).edit().putInt(KEY_TEXT_INDEX, clampIndex(index)).apply();
    MealseLogger.get(c, TAG).logState("textIndex",
        clampIndex(index) + " (" + colorName(index) + ", " + hex(paletteColor(index)) + ")");
  }

  public static int getBgIndex(Context c) {
    ensureMigration(c);
    return clampIndex(prefs(c).getInt(KEY_BG_INDEX, BG_INDEX_DEFAULT));
  }

  public static void setBgIndex(Context c, int index) {
    prefs(c).edit().putInt(KEY_BG_INDEX, clampIndex(index)).apply();
    MealseLogger.get(c, TAG).logState("bgIndex",
        clampIndex(index) + " (" + colorName(index) + ", " + hex(paletteColor(index)) + ")");
  }

  /** Миграция: оттенки → индексы, затем шкала v1 (0..292) → v2 (0..310). */
  private static void ensureMigration(Context c) {
    SharedPreferences p = prefs(c);

    if (!p.contains(KEY_TEXT_INDEX) || !p.contains(KEY_BG_INDEX)) {
      int text = p.contains(KEY_TEXT_HUE) ? hueToIndexV1(p.getInt(KEY_TEXT_HUE, 260)) : 292;
      int bg = p.contains(KEY_BG_HUE) ? hueToIndexV1(p.getInt(KEY_BG_HUE, 230)) : 0;
      p.edit().putInt(KEY_TEXT_INDEX, text).putInt(KEY_BG_INDEX, bg).apply();
      MealseLogger.get(c, TAG).log("миграция оттенков → индексы v1: text=" + text + ", bg=" + bg);
    }

    if (p.getInt(KEY_PALETTE_VER, 1) < PALETTE_VERSION) {
      int t = remapV1toV2(p.getInt(KEY_TEXT_INDEX, TEXT_INDEX_DEFAULT));
      int b = remapV1toV2(p.getInt(KEY_BG_INDEX, BG_INDEX_DEFAULT));
      p.edit().putInt(KEY_TEXT_INDEX, t).putInt(KEY_BG_INDEX, b)
          .putInt(KEY_PALETTE_VER, PALETTE_VERSION).apply();
      MealseLogger.get(c, TAG).log("миграция палитры v1→v2: text=" + t + ", bg=" + b);
    }
  }

  private static int hueToIndexV1(int hue) {
    return Math.max(0, Math.min(RAINBOW_HUE_MAX, hue)) + 1;
  }

  /** v1: 0=белый, 1..291=радуга, 292=чёрный. */
  private static int remapV1toV2(int old) {
    if (old <= 0)
      return 0;
    if (old >= 292)
      return PALETTE_MAX;
    return clampIndex(old + WHITE_BAND - 1);
  }

  public static int getBgAlphaPercent(Context c) {
    return clampAlpha(prefs(c).getInt(KEY_BG_ALPHA, BG_ALPHA_DEFAULT));
  }

  public static void setBgAlphaPercent(Context c, int percent) {
    prefs(c).edit().putInt(KEY_BG_ALPHA, clampAlpha(percent)).apply();
    MealseLogger.get(c, TAG).logState("bgAlpha", clampAlpha(percent) + "%");
  }

  public static int getHeaderSize(Context c) {
    return clampHeader(prefs(c).getInt(KEY_HEADER_SIZE, HEADER_SIZE_DEFAULT));
  }

  public static void setHeaderSize(Context c, int v) {
    prefs(c).edit().putInt(KEY_HEADER_SIZE, clampHeader(v)).apply();
    MealseLogger.get(c, TAG).logState("headerSize", String.valueOf(clampHeader(v)));
  }

  /** Интервал между строками шапки (dp). */
  public static int getHeaderSpacing(Context c) {
    int v = prefs(c).getInt(KEY_HEADER_SPACING, HEADER_SPACING_DEFAULT);
    return Math.max(HEADER_SPACING_MIN, Math.min(HEADER_SPACING_MAX, v));
  }

  public static void setHeaderSpacing(Context c, int v) {
    v = Math.max(HEADER_SPACING_MIN, Math.min(HEADER_SPACING_MAX, v));
    prefs(c).edit().putInt(KEY_HEADER_SPACING, v).apply();
    MealseLogger.get(c, TAG).logState("headerSpacing", String.valueOf(v));
  }

  public static int subHeaderSize(int headerSize) {
    return Math.max(8, headerSize - HEADER_SUB_DELTA);
  }

  private static int clampHeader(int v) {
    return Math.max(HEADER_SIZE_MIN, Math.min(HEADER_SIZE_MAX, v));
  }

  private static int clampAlpha(int v) {
    return Math.max(BG_ALPHA_MIN, Math.min(BG_ALPHA_MAX, v));
  }

  // ============================================================
  // Цвета
  // ============================================================

  public static int textColor(Context c) {
    return paletteColor(getTextIndex(c));
  }

  public static int bgColor(Context c) {
    return paletteColor(getBgIndex(c));
  }

  public static int subTextColor(Context c) {
    return (textColor(c) & 0x00FFFFFF) | (SUB_ALPHA << 24);
  }

  public static int titleColor(Context c) {
    return textColor(c);
  }

  public static int timeColor(Context c) {
    return textColor(c);
  }

  public static int subColor(Context c) {
    return subTextColor(c);
  }

  public static int eventTimeColor(DiaryEvent e, Context c) {
    return (e != null && e.isImportant()) ? IMPORTANT_TIME_COLOR : timeColor(c);
  }

  public static int bgDrawable() {
    return R.drawable.widget_bg_light;
  }

  public static int lineDrawable(boolean repeating) {
    return repeating ? R.drawable.widget_line_dash : R.drawable.widget_line_solid;
  }

  public static int maxRows(Context c) {
    return SCROLL_SAFETY_CAP;
  }

  public static String hex(int color) {
    return String.format(Locale.US, "#%06X", 0xFFFFFF & color);
  }

  public static boolean isContrastRisky(Context c) {
    double lt = luminance(textColor(c));
    double lb = luminance(bgColor(c));
    double ratio = (Math.max(lt, lb) + 0.05) / (Math.min(lt, lb) + 0.05);
    return ratio < 3.0 || getBgAlphaPercent(c) < 30;
  }

  private static double luminance(int color) {
    return 0.2126 * channel(Color.red(color)) + 0.7152 * channel(Color.green(color))
        + 0.0722 * channel(Color.blue(color));
  }

  private static double channel(int v) {
    double s = v / 255.0;
    return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
  }

  // ---------- Совместимость ----------

  /** @deprecated используйте {@link #getTextIndex(Context)}. */
  @Deprecated
  public static int getTextHue(Context c) {
    int i = getTextIndex(c);
    return (i < RAINBOW_FIRST || i > RAINBOW_LAST) ? 0 : i - RAINBOW_FIRST;
  }

  /** @deprecated используйте {@link #setTextIndex(Context, int)}. */
  @Deprecated
  public static void setTextHue(Context c, int hue) {
    setTextIndex(c, hueToIndexV1(hue) + WHITE_BAND - 1);
  }

  /** @deprecated используйте {@link #getBgIndex(Context)}. */
  @Deprecated
  public static int getBgHue(Context c) {
    int i = getBgIndex(c);
    return (i < RAINBOW_FIRST || i > RAINBOW_LAST) ? 0 : i - RAINBOW_FIRST;
  }

  /** @deprecated используйте {@link #setBgIndex(Context, int)}. */
  @Deprecated
  public static void setBgHue(Context c, int hue) {
    setBgIndex(c, hueToIndexV1(hue) + WHITE_BAND - 1);
  }

  /** @deprecated тем больше нет. */
  @Deprecated
  public static int titleColor(int theme) {
    return 0xFF212121;
  }

  /** @deprecated используйте {@link #timeColor(Context)}. */
  @Deprecated
  public static int timeColor(int theme) {
    return 0xFF7A5CE0;
  }

  /** @deprecated используйте {@link #subColor(Context)}. */
  @Deprecated
  public static int subColor(int theme) {
    return 0xFF757575;
  }

  /** @deprecated используйте {@link #bgDrawable()}. */
  @Deprecated
  public static int bgDrawable(int theme) {
    return bgDrawable();
  }

  /** @deprecated используйте {@link #lineDrawable(boolean)}. */
  @Deprecated
  public static int lineDashDrawable(int theme) {
    return R.drawable.widget_line_dash;
  }

  // ============================================================
  // Обновление
  // ============================================================

  public static void updateAll(Context context) {
    MealseLogger log = MealseLogger.get(context, TAG);
    try {
      Context c = context.getApplicationContext();
      // ★ карточка на экране блокировки живёт независимо от наличия виджета на столе
      DiaryLockScreen.update(c);
      AppWidgetManager mgr = AppWidgetManager.getInstance(c);
      if (mgr == null) {
        log.warn("updateAll: AppWidgetManager == null");
        return;
      }
      int[] ids = mgr.getAppWidgetIds(new ComponentName(c, DiaryWidget.class));
      if (ids == null || ids.length == 0) {
        log.log("updateAll: экземпляров виджета нет");
        return;
      }
      log.log("updateAll: ids=" + Arrays.toString(ids));
      for (int id : ids) {
        try {
          RemoteViews views = buildViews(c, id);
          mgr.updateAppWidget(id, views);
          mgr.notifyAppWidgetViewDataChanged(id, R.id.widget_list);
          log.log("updateAll: обновлён id=" + id);
        } catch (Throwable t) {
          log.logError("updateAll id=" + id, t);
        }
      }
    } catch (Throwable t) {
      log.logError("updateAll", t);
    }
  }

  public static RemoteViews buildViews(Context c, int appWidgetId) {
    MealseLogger log = MealseLogger.get(c, TAG);

    boolean enabled = isEnabled(c);
    boolean keyguard = isKeyguard(c, appWidgetId); // ★ хост: стол или локскрин
    int alphaPercent = getBgAlphaPercent(c);
    int textColor = textColor(c);
    int subColor = subColor(c);
    int bgColor = bgColor(c);
    int headerSize = getHeaderSize(c);
    int subSize = subHeaderSize(headerSize - HEADER_SUB_DELTA-6);
    int dateSize = Math.max(8, subSize+6);
    int spacingPx = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
        getHeaderSpacing(c), c.getResources().getDisplayMetrics());

    // ★ для локскрина — своя разметка без ListView
    RemoteViews views = new RemoteViews(c.getPackageName(),
        keyguard ? R.layout.diary_widget_lock : R.layout.diary_widget);

    views.setImageViewResource(R.id.widget_bg, bgDrawable());
    views.setInt(R.id.widget_bg, "setColorFilter", bgColor);
    views.setInt(R.id.widget_bg, "setImageAlpha", alphaPercent * 255 / 100);

    int strokeColor = bgColor | 0xFF000000;

    // живые часы + кольцо-обводка (тикают сами)
    views.setTextColor(R.id.widget_header_time, textColor);
    views.setTextViewTextSize(R.id.widget_header_time, TypedValue.COMPLEX_UNIT_SP, headerSize);
    applyTimeOutline(views, c, strokeColor, headerSize);

    int widgetWidthPx = widgetWidthPx(c, appWidgetId);

    int count = 0;
    try {
      DiaryStorageManager sm = new DiaryStorageManager(c);
      count = sm.getEventCountForDate(DiaryDates.startOfDay(System.currentTimeMillis()));
      sm.close();
    } catch (Throwable t) {
      log.logError("buildViews: чтение числа задач", t);
    }

    Locale ru = new Locale("ru");
    Date now = new Date();

    putBitmapText(views, c, R.id.widget_header_day, new SimpleDateFormat("EEEE", ru).format(now),
        subColor, subSize, false, 0, spacingPx);
    putBitmapText(views, c, R.id.widget_header_date, new SimpleDateFormat("d MMMM", ru).format(now),
        textColor, dateSize, false, 0, spacingPx);
    putBitmapText(views, c, R.id.widget_header_count,
        enabled ? count + " " + NotificationHelper.plural(count, "задача", "задачи", "задач") : "",
        subColor, COUNT_SP, false, 0, spacingPx);

    int emptyMax = widgetWidthPx > 0
        ? Math.max(40, widgetWidthPx - (int) WidgetTextBitmap.dpToPx(c, 26))
        : 0;
    putBitmapText(views, c, R.id.widget_empty,
        enabled ? "Нет задач на сегодня" : "Виджет выключен — включите в ежедневнике", subColor,
        EMPTY_SP, false, emptyMax, 0);

    views.setOnClickPendingIntent(R.id.widget_root, openDiaryIntent(c, REQ_OPEN_DIARY, false));

    log.log("buildViews id=" + appWidgetId + ": host=" + (keyguard ? "keyguard" : "home")
        + ", text=" + hex(textColor) + ", bg=" + hex(bgColor) + ", alpha=" + alphaPercent
        + "%, header=" + headerSize + "/" + subSize + "/" + dateSize + ", spacing="
        + getHeaderSpacing(c) + "dp, enabled=" + enabled + ", count=" + count);

    if (PROBE_HEADER_ONLY) {
      if (!keyguard)
        views.setViewVisibility(R.id.widget_list, View.GONE);
      views.setViewVisibility(R.id.widget_empty, View.GONE);
      return views;
    }

    // ★ Локскрин: статические строки, без RemoteViewsService
    if (keyguard) {
      fillLockRows(views, c, textColor, strokeColor, widgetWidthPx, enabled);
      return views;
    }

    Intent svc = new Intent(c, DiaryWidgetViewsService.class);
    svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
    svc.putExtra("text_color", textColor);
    svc.putExtra("sub_color", subColor);
    svc.putExtra("bg_color", strokeColor);
    svc.putExtra("row_width_px", widgetWidthPx);
    svc.putExtra("enabled", enabled);
    svc.setData(Uri.parse("widget://diary/" + appWidgetId + "/" + textColor + "/" + subColor + "/"
        + strokeColor + "/" + widgetWidthPx + "/" + (enabled ? 1 : 0)));

    views.setRemoteAdapter(R.id.widget_list, svc);
    views.setPendingIntentTemplate(R.id.widget_list, openDiaryIntent(c, REQ_OPEN_TASK, true));
    views.setViewVisibility(R.id.widget_list, View.VISIBLE);
    views.setEmptyView(R.id.widget_list, R.id.widget_empty);
    return views;
  }

  /** ★ Определяем, где живёт экземпляр: рабочий стол или экран блокировки. */
  public static boolean isKeyguard(Context c, int appWidgetId) {
    try {
      Bundle o = AppWidgetManager.getInstance(c).getAppWidgetOptions(appWidgetId);
      if (o == null)
        return false;
      int cat = o.getInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
          AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN);
      return cat == AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD;
    } catch (Throwable t) {
      return false;
    }
  }

  /** ★ Статические строки задач для локскрина (тот же рендер и та же линия). */
  private static void fillLockRows(RemoteViews views, Context c, int textColor, int strokeColor,
      int widthPx, boolean enabled) {
    views.removeAllViews(R.id.widget_lock_rows);
    List<DiaryEvent> events = new ArrayList<>();
    if (enabled) {
      try {
        DiaryStorageManager sm = new DiaryStorageManager(c);
        events = sm.getEventsForDate(DiaryDates.startOfDay(System.currentTimeMillis()));
        sm.close();
      } catch (Throwable t) {
        MealseLogger.get(c, TAG).logError("fillLockRows", t);
      }
    }
    boolean empty = events.isEmpty();
    views.setViewVisibility(R.id.widget_lock_rows, empty ? View.GONE : View.VISIBLE);
    views.setViewVisibility(R.id.widget_empty, empty ? View.VISIBLE : View.GONE);

    int n = Math.min(events.size(), LOCK_MAX_ROWS);
    for (int i = 0; i < n; i++) {
      DiaryEvent e = events.get(i);
      RemoteViews row = new RemoteViews(c.getPackageName(), R.layout.diary_widget_row);
      int tc = eventTimeColor(e, c);
      String time = (e.getTime() == null || e.getTime().isEmpty()) ? "весь день" : e.getTime();

      Bitmap tb = WidgetTextBitmap.render(c, time, ROW_TIME_SP, tc, strokeColor, false, 0, 0);
      if (tb != null)
        row.setImageViewBitmap(R.id.widget_row_time, tb);

      int used = tb != null ? tb.getWidth() : 0;
      int titleMax = widthPx > 0
          ? Math.max(40, widthPx - used - (int) WidgetTextBitmap.dpToPx(c, 40))
          : 0;
      Bitmap nb = WidgetTextBitmap.render(c, e.getTitle() == null ? "" : e.getTitle(), ROW_TITLE_SP,
          textColor, strokeColor, false, titleMax, 0);
      if (nb != null)
        row.setImageViewBitmap(R.id.widget_row_title, nb);

      row.setImageViewResource(R.id.widget_row_line, lineDrawable(e.isRepeating()));
      row.setInt(R.id.widget_row_line, "setColorFilter", tc);
      views.addView(R.id.widget_lock_rows, row);
    }
    MealseLogger.get(c, TAG).log("lock rows=" + n + ", empty=" + empty);
  }

  // ============================================================
  // ★ Обводка текста (подложка цвета фона, всегда 100% непрозрачная)
  // ============================================================

  /** Цвет обводки: цвет фона виджета, всегда полностью непрозрачный. */
  public static int outlineColor(Context c) {
    return bgColor(c) | 0xFF000000;
  }

  /** Ширина виджета в px (для ограничения длины текста). 0 — неизвестна. */
  /** Ширина виджета в px. ★ Никогда не 0 — иначе битмапы строк без ограничения. */
  private static int widgetWidthPx(Context c, int appWidgetId) {
    try {
      AppWidgetManager mgr = AppWidgetManager.getInstance(c);
      if (mgr != null) {
        Bundle opts = mgr.getAppWidgetOptions(appWidgetId);
        if (opts != null) {
          int wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
          if (wDp <= 0)
            wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
          if (wDp > 0) {
            return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, wDp,
                c.getResources().getDisplayMetrics());
          }
        }
      }
    } catch (Throwable ignored) {
    }
    int screen = c.getResources().getDisplayMetrics().widthPixels;
    int pad = (int) WidgetTextBitmap.dpToPx(c, 40);
    return Math.max((int) WidgetTextBitmap.dpToPx(c, 140), screen - pad);
  }

  /** Рисует текст с обводкой в Bitmap и показывает его в ImageView. */
  /**
   * Рендер текста в Bitmap; spacingPx — коррекция межстрочного интервала (px, может быть отрицательной — см. WidgetTextBitmap.render).
   */
  private static void putBitmapText(RemoteViews views, Context c, int viewId, String text,
      int fillColor, float sizeSp, boolean bold, int maxWidthPx, int spacingPx) {
    Bitmap bmp = WidgetTextBitmap.render(c, text, sizeSp, fillColor, outlineColor(c), bold,
        maxWidthPx, spacingPx);
    if (bmp != null) {
      views.setImageViewBitmap(viewId, bmp);
    }
  }

  /**
   * ★ Обводка времени: 8 копий TextClock тем же шрифтом и цветом фона (всегда непрозрачным), сдвинутые во все стороны на толщину обводки. Копии тикают сами — время обновляется без пересборки виджета. Толщина обводки привязана к размеру шрифта шапки.
   */
  private static void applyTimeOutline(RemoteViews views, Context c, int strokeColor,
      int headerSize) {
    int[] ids = { R.id.widget_time_halo1, R.id.widget_time_halo2, R.id.widget_time_halo3,
        R.id.widget_time_halo4, R.id.widget_time_halo5, R.id.widget_time_halo6,
        R.id.widget_time_halo7, R.id.widget_time_halo8 };
    float dDp = Math.max(1f, Math.min(4f, Math.round(headerSize * OUTLINE_FRACTION)));
    int d = (int) Math.max(1, WidgetTextBitmap.dpToPx(c, dDp));
    // Отступы копий: {left, top, right, bottom}; сдвиг глифа = (left - d, top - d).
    // Все копии одного размера (текст + 2d), основная центрируется —
    // смещения выходят ровно на одну толщину обводки.
    int[][] pad = { { 0, 0, 2 * d, 2 * d }, // вверх-влево
        { d, 0, d, 2 * d }, // вверх
        { 2 * d, 0, 0, 2 * d }, // вверх-вправо
        { 0, d, 2 * d, d }, // влево
        { 2 * d, d, 0, d }, // вправо
        { 0, 2 * d, 2 * d, 0 }, // вниз-влево
        { d, 2 * d, d, 0 }, // вниз
        { 2 * d, 2 * d, 0, 0 } // вниз-вправо
    };
    for (int i = 0; i < ids.length; i++) {
      views.setTextColor(ids[i], strokeColor);
      views.setTextViewTextSize(ids[i], TypedValue.COMPLEX_UNIT_SP, headerSize);
      views.setViewPadding(ids[i], pad[i][0], pad[i][1], pad[i][2], pad[i][3]);
    }
  }

  private static PendingIntent openDiaryIntent(Context c, int requestCode, boolean mutable) {
    Intent i = new Intent(c, DiaryActivity.class);
    i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    int flags = PendingIntent.FLAG_UPDATE_CURRENT;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      flags |= mutable ? PendingIntent.FLAG_MUTABLE : PendingIntent.FLAG_IMMUTABLE;
    }
    return PendingIntent.getActivity(c, requestCode, i, flags);
  }
}
