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
 * Служба адаптера прокручиваемого списка задач виджета ежедневника. Отдаёт строки: время + заголовок + линия-подчёркивание (у повторяющихся задач линия штриховая, цвет совпадает с цветом времени). Тап по строке — fill-in intent, объединяется с PendingIntentTemplate из DiaryWidgetUpdater и открывает именно эту задачу в ежедневнике.
 *
 * Все методы защищены от падений: любая ошибка внутри строки не должна ломать весь виджет (иначе система показывает «Не удалось загрузить виджет»).
 */
public class DiaryWidgetViewsService extends RemoteViewsService {

  private static final String TAG = "DiaryWidgetViews";

  @Override
  public RemoteViewsFactory onGetViewFactory(Intent intent) {
    MealseLogger.get(getApplicationContext(), TAG).log("onGetViewFactory");
    return new DiaryRowFactory(getApplicationContext(), intent);
  }

  /** Фабрика строк списка виджета. */
  public static class DiaryRowFactory implements RemoteViewsService.RemoteViewsFactory {

    private final Context c;
    private final int appWidgetId;
    private List<DiaryEvent> events = new ArrayList<>();
    private boolean error = false;

    private final int textColor, subColor, bgOutline;
    private final int rowWidthPx;
    private final boolean enabled;

    DiaryRowFactory(Context c, Intent intent) {
      this.c = c;
      this.appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1);
      this.textColor = intent.getIntExtra("text_color", 0xFF212121);
      this.subColor = intent.getIntExtra("sub_color", 0xFF757575);
      this.bgOutline = intent.getIntExtra("bg_color", 0xFFFFFFFF);
      this.rowWidthPx = intent.getIntExtra("row_width_px", 0);
      this.enabled = intent.getBooleanExtra("enabled", true);
      MealseLogger.get(c, TAG).log("factory params: text=" + textColor + ", bg=" + bgOutline
        + ", width=" + rowWidthPx + ", enabled=" + enabled);
    }

    @Override
    public void onCreate() {
      MealseLogger.get(c, TAG).log("factory created, widgetId=" + appWidgetId);
    }

    @Override
    public void onDataSetChanged() {
      error = false;
      events.clear();
      if (!DiaryWidgetUpdater.isEnabled(c)) {
        events.add(null); // заглушка «виджет выключен»
        return;
      }
      try {
        DiaryStorageManager sm = new DiaryStorageManager(c);
        List<DiaryEvent> all = sm
            .getEventsForDate(DiaryDates.startOfDay(System.currentTimeMillis()));
        sm.close();
        int cap = DiaryWidgetUpdater.maxRows(c);
        for (int i = 0; i < all.size() && i < cap; i++)
          events.add(all.get(i));
        MealseLogger.get(c, TAG).log("onDataSetChanged OK, rows=" + events.size());
      } catch (Throwable t) {
        error = true;
        MealseLogger.get(c, TAG).logError("onDataSetChanged", t);
      }
    }

    @Override
    public void onDestroy() {
      events.clear();
    }

    @Override
    public int getCount() {
      if (error)
        return 1; // одна строка-заглушка об ошибке
      return events.size(); // 0 → ListView показывает empty view
    }

    @Override
    public RemoteViews getViewAt(int position) {
      try {
        return buildRow(position);
      } catch (Throwable t) {
        // Никогда не роняем фабрику — показываем безопасную пустую строку
        MealseLogger.get(c, TAG).logError("getViewAt pos=" + position, t);
        RemoteViews safe = new RemoteViews(c.getPackageName(), R.layout.diary_widget_row);
        putText(safe, R.id.widget_row_time, "", 0, DiaryWidgetUpdater.ROW_TIME_SP, false, 0);
        putText(safe, R.id.widget_row_title, "", 0, DiaryWidgetUpdater.ROW_TITLE_SP, false, 0);
        safe.setViewVisibility(R.id.widget_row_line, View.INVISIBLE);
        return safe;
      }
    }


    /** ★ Максимальная ширина заголовка в px (для многоточия). 0 — неизвестна. */
    private int maxTitlePx() {
      if (rowWidthPx <= 0) return 0;
      int pad = (int) WidgetTextBitmap.dpToPx(c, 24);   // 12dp × 2 (поля виджета)
      int timeCol = (int) WidgetTextBitmap.dpToPx(c, 58);
      int gap = (int) WidgetTextBitmap.dpToPx(c, 6);
      return Math.max(40, rowWidthPx - pad - timeCol - gap - 8);
    }

    /** ★ Максимальная ширина времени в px. */
    private int maxTimePx() {
      return (int) WidgetTextBitmap.dpToPx(c, 72);
    }

    /** ★ Рисует текст с обводкой цвета фона (всегда непрозрачной) в ImageView строки. */
    private void putText(RemoteViews row, int viewId, String text, int fillColor,
        float sizeSp, boolean bold, int maxWidthPx) {
      Bitmap bmp = WidgetTextBitmap.render(c, text, sizeSp, fillColor, bgOutline, bold, maxWidthPx);
      if (bmp != null) {
        row.setImageViewBitmap(viewId, bmp);
      }
    }

    private RemoteViews buildRow(int position) {
      RemoteViews row = new RemoteViews(c.getPackageName(), R.layout.diary_widget_row);

      if (error) {
        putText(row, R.id.widget_row_time, "", 0, DiaryWidgetUpdater.ROW_TIME_SP, false, 0);
        putText(row, R.id.widget_row_title,
            "Не удалось прочитать задачи — откройте ежедневник",
            DiaryWidgetUpdater.subColor(c), DiaryWidgetUpdater.ROW_TITLE_SP, false, maxTitlePx());
        row.setViewVisibility(R.id.widget_row_line, View.INVISIBLE);
        return row;
      }
      if (position >= events.size())
        return row;

      DiaryEvent e = events.get(position);
      if (e == null) {
        putText(row, R.id.widget_row_time, "", 0, DiaryWidgetUpdater.ROW_TIME_SP, false, 0);
        putText(row, R.id.widget_row_title, "Виджет выключен — включите в ежедневнике",
            DiaryWidgetUpdater.subColor(c), DiaryWidgetUpdater.ROW_TITLE_SP, false, maxTitlePx());
        row.setViewVisibility(R.id.widget_row_line, View.INVISIBLE);
        return row;
      }

      // ★ цвета — из ползунков, без тем; текст рисуется с обводкой цвета фона
      int timeColor = DiaryWidgetUpdater.eventTimeColor(e, c);
      String time = e.getTime() == null ? "" : e.getTime();
      putText(row, R.id.widget_row_time, time.isEmpty() ? "весь день" : time,
          timeColor, DiaryWidgetUpdater.ROW_TIME_SP, false, maxTimePx());
      putText(row, R.id.widget_row_title, e.getTitle() == null ? "" : e.getTitle(),
          DiaryWidgetUpdater.titleColor(c), DiaryWidgetUpdater.ROW_TITLE_SP, false, maxTitlePx());

      // ★ линия всегда цвета времени; у повторяющихся — штриховая
      row.setImageViewResource(R.id.widget_row_line,
          DiaryWidgetUpdater.lineDrawable(e.isRepeating()));
      row.setInt(R.id.widget_row_line, "setColorFilter", timeColor);
      row.setViewVisibility(R.id.widget_row_line, View.VISIBLE);

      Intent fill = new Intent();
      fill.putExtra("open_event_id", e.getId());
      fill.putExtra("date", e.getDate());
      row.setOnClickFillInIntent(R.id.widget_row_item, fill);
      return row;
    }

    @Override
    public RemoteViews getLoadingView() {
      return null; // используется загрузочная вёрстка системы
    }

    @Override
    public int getViewTypeCount() {
      return 1;
    }

    @Override
    public long getItemId(int position) {
      return position;
    }

    @Override
    public boolean hasStableIds() {
      return false;
    }
  }
}
