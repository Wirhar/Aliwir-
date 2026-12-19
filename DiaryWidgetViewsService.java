package com.example.aliwir;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.util.ArrayList;
import java.util.List;

/**
 * Строки задач виджета.
 * ★ Ни один путь не отдаёт null/битый RemoteViews: getLoadingView и аварийная
 *   строка всегда валидны — иначе лончер рисует «не удалось добавить виджет».
 * ★ Ширина битмапов ограничена (заголовок не может быть бесконечным).
 */
public class DiaryWidgetViewsService extends RemoteViewsService {

  private static final String TAG = "DiaryWidgetViews";
  /** Жёсткий предел ширины битмапа строки, px. */
  private static final int MAX_BITMAP_PX = 2048;

  @Override
  public RemoteViewsFactory onGetViewFactory(Intent intent) {
    MealseLogger.get(getApplicationContext(), TAG).log("onGetViewFactory");
    return new DiaryRowFactory(getApplicationContext(), intent);
  }

  public static class DiaryRowFactory implements RemoteViewsService.RemoteViewsFactory {

    private final Context c;
    private final int appWidgetId;
    private final int textColor, subColor, outlineColor, rowWidthPx;
    private final boolean enabled;
    private final List<DiaryEvent> events = new ArrayList<>();
    private boolean error = false;

    DiaryRowFactory(Context c, Intent i) {
      this.c = c;
      this.appWidgetId = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1);
      this.textColor = i.getIntExtra("text_color", 0xFF000000);
      this.subColor = i.getIntExtra("sub_color", 0xFF444444);
      this.outlineColor = i.getIntExtra("bg_color", 0xFFFFFFFF);
      int w = i.getIntExtra("row_width_px", 0);
      if (w <= 0) {
        int screen = c.getResources().getDisplayMetrics().widthPixels;
        w = Math.max((int) WidgetTextBitmap.dpToPx(c, 140),
            screen - (int) WidgetTextBitmap.dpToPx(c, 40));
      }
      this.rowWidthPx = Math.min(w, MAX_BITMAP_PX);
      this.enabled = i.getBooleanExtra("enabled", true);
      MealseLogger.get(c, TAG).log("factory params: id=" + appWidgetId
          + ", width=" + rowWidthPx + ", enabled=" + enabled
          + ", text=" + DiaryWidgetUpdater.hex(textColor)
          + ", outline=" + DiaryWidgetUpdater.hex(outlineColor));
    }

    @Override public void onCreate() {
      MealseLogger.get(c, TAG).log("factory created, widgetId=" + appWidgetId);
    }

    @Override
    public void onDataSetChanged() {
      error = false;
      events.clear();
      if (!enabled) { events.add(null); return; }
      try {
        DiaryStorageManager sm = new DiaryStorageManager(c);
        List<DiaryEvent> all = sm.getEventsForDate(DiaryDates.startOfDay(System.currentTimeMillis()));
        sm.close();
        int cap = DiaryWidgetUpdater.maxRows(c);
        for (int k = 0; k < all.size() && k < cap; k++) events.add(all.get(k));
        MealseLogger.get(c, TAG).log("onDataSetChanged OK, rows=" + events.size());
      } catch (Throwable t) {
        error = true;
        MealseLogger.get(c, TAG).logError("onDataSetChanged", t);
      }
    }

    @Override public void onDestroy() { events.clear(); }

    @Override public int getCount() { return error ? 1 : events.size(); }

    @Override
    public RemoteViews getViewAt(int position) {
      try {
        RemoteViews r = buildRow(position);
        if (r != null) return r;
      } catch (Throwable t) {
        MealseLogger.get(c, TAG).logError("getViewAt pos=" + position, t);
      }
      return messageRow(" ");
    }

    /** ★ Не null: пустая, но валидная строка для состояния загрузки. */
    @Override
    public RemoteViews getLoadingView() { return messageRow(" "); }

    @Override public int getViewTypeCount() { return 1; }
    @Override public long getItemId(int position) { return position; }
    @Override public boolean hasStableIds() { return false; }

    // ------------------------------------------------------------

    private RemoteViews buildRow(int position) {
      if (error) return messageRow("Не удалось прочитать задачи");
      if (position < 0 || position >= events.size()) return messageRow(" ");
      DiaryEvent e = events.get(position);
      if (e == null) return messageRow("Виджет выключен — включите в ежедневнике");

      RemoteViews row = new RemoteViews(c.getPackageName(), R.layout.diary_widget_row);
      int tc = DiaryWidgetUpdater.eventTimeColor(e, c);
      String time = (e.getTime() == null || e.getTime().isEmpty()) ? "весь день" : e.getTime();
      String title = e.getTitle() == null ? "" : e.getTitle();

      Bitmap tb = WidgetTextBitmap.render(c, time, DiaryWidgetUpdater.ROW_TIME_SP,
          tc, outlineColor, false, 0, 0);
      if (tb == null) return messageRow(title);
      row.setImageViewBitmap(R.id.widget_row_time, tb);

      int gap = (int) WidgetTextBitmap.dpToPx(c, 34);
      int titleMax = Math.max((int) WidgetTextBitmap.dpToPx(c, 40),
          Math.min(MAX_BITMAP_PX, rowWidthPx - tb.getWidth() - gap));
      Bitmap nb = WidgetTextBitmap.render(c, title.isEmpty() ? " " : title,
          DiaryWidgetUpdater.ROW_TITLE_SP, textColor, outlineColor, false, titleMax, 0);
      if (nb == null) return messageRow(title);
      row.setImageViewBitmap(R.id.widget_row_title, nb);

      row.setImageViewResource(R.id.widget_row_line,
          DiaryWidgetUpdater.lineDrawable(e.isRepeating()));
      row.setInt(R.id.widget_row_line, "setColorFilter", tc);
      row.setViewVisibility(R.id.widget_row_line, View.VISIBLE);

      Intent fill = new Intent();
      fill.putExtra("open_event_id", e.getId());
      fill.putExtra("date", e.getDate());
      row.setOnClickFillInIntent(R.id.widget_row_item, fill);
      return row;
    }

    /** Строка-сообщение без линии (аварийная / выключено / загрузка). */
    private RemoteViews messageRow(String text) {
      try {
        RemoteViews row = new RemoteViews(c.getPackageName(), R.layout.diary_widget_row);
        Bitmap sp = WidgetTextBitmap.render(c, " ", DiaryWidgetUpdater.ROW_TIME_SP,
            subColor, outlineColor, false, 0, 0);
        if (sp != null) row.setImageViewBitmap(R.id.widget_row_time, sp);
        Bitmap tb = WidgetTextBitmap.render(c, text == null || text.isEmpty() ? " " : text,
            DiaryWidgetUpdater.ROW_TITLE_SP, subColor, outlineColor, false,
            Math.min(MAX_BITMAP_PX, rowWidthPx), 0);
        if (tb != null) row.setImageViewBitmap(R.id.widget_row_title, tb);
        row.setViewVisibility(R.id.widget_row_line, View.INVISIBLE);
        return row;
      } catch (Throwable t) {
        MealseLogger.get(c, TAG).logError("messageRow", t);
        return new RemoteViews(c.getPackageName(), R.layout.diary_widget_row);
      }
    }
  }
}