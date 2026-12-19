package com.example.aliwir;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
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

    private final int textColor, subColor;
    private final boolean enabled;

    DiaryRowFactory(Context c, Intent intent) {
      this.c = c;
      this.appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1);
      this.textColor = intent.getIntExtra("text_color", 0xFF212121);
      this.subColor = intent.getIntExtra("sub_color", 0xFF757575);
      this.enabled = intent.getBooleanExtra("enabled", true);
      MealseLogger.get(c, TAG).log("factory params: text=" + textColor + ", enabled=" + enabled);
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
        safe.setTextViewText(R.id.widget_row_time, "");
        safe.setTextViewText(R.id.widget_row_title, "");
        safe.setViewVisibility(R.id.widget_row_line, View.INVISIBLE);
        return safe;
      }
    }

    private RemoteViews buildRow(int position) {
      RemoteViews row = new RemoteViews(c.getPackageName(), R.layout.diary_widget_row);

      if (error) {
        row.setTextViewText(R.id.widget_row_time, "");
        row.setTextViewText(R.id.widget_row_title,
            "Не удалось прочитать задачи — откройте ежедневник");
        row.setTextColor(R.id.widget_row_title, DiaryWidgetUpdater.subColor(c));
        row.setViewVisibility(R.id.widget_row_line, View.INVISIBLE);
        return row;
      }
      if (position >= events.size())
        return row;

      DiaryEvent e = events.get(position);
      if (e == null) {
        row.setTextViewText(R.id.widget_row_time, "");
        row.setTextViewText(R.id.widget_row_title, "Виджет выключен — включите в ежедневнике");
        row.setTextColor(R.id.widget_row_title, DiaryWidgetUpdater.subColor(c));
        row.setViewVisibility(R.id.widget_row_line, View.INVISIBLE);
        return row;
      }

      // ★ цвета — из ползунков, без тем
      int timeColor = DiaryWidgetUpdater.eventTimeColor(e, c);
      String time = e.getTime() == null ? "" : e.getTime();
      row.setTextViewText(R.id.widget_row_time, time.isEmpty() ? "весь день" : time);
      row.setTextColor(R.id.widget_row_time, timeColor);
      row.setTextViewText(R.id.widget_row_title, e.getTitle() == null ? "" : e.getTitle());
      row.setTextColor(R.id.widget_row_title, DiaryWidgetUpdater.titleColor(c));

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
