package com.example.aliwir;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

/**
 * Провайдер виджета ежедневника на главном экране.
 *
 * ★ ЖИВЫЕ ЧАСЫ: время в шапке — TextClock, тикает само (система обновляет его
 *   прямо в процессе лончера), никакие будильники и минутные пересборки
 *   не нужны. Остальной текст (день, дата, счётчик, строки списка) — Bitmap
 *   с обводкой; он перерисовывается при смене настроек и при изменении
 *   размера виджета (onAppWidgetOptionsChanged).
 *
 * Вся сборка содержимого — в DiaryWidgetUpdater (настройки там же).
 */
public class DiaryWidget extends AppWidgetProvider {

  private static final String TAG = "DiaryWidget";

  @Override
  public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
    super.onUpdate(context, appWidgetManager, appWidgetIds);
    MealseLogger.get(context, TAG).log("onUpdate ids=" + java.util.Arrays.toString(appWidgetIds));
    DiaryWidgetUpdater.updateAll(context);
  }

  @Override
  public void onAppWidgetOptionsChanged(Context context, AppWidgetManager mgr,
      int appWidgetId, android.os.Bundle newOptions) {
    // ★ размер изменился → перерисовать текст под новую ширину (многоточие)
    MealseLogger.get(context, TAG).log("options changed id=" + appWidgetId);
    DiaryWidgetUpdater.updateAll(context);
  }

  @Override
  public void onEnabled(Context context) {
    super.onEnabled(context);
    DiaryWidgetUpdater.updateAll(context);
  }

  @Override
  public void onDeleted(Context context, int[] appWidgetIds) {
    super.onDeleted(context, appWidgetIds);
    MealseLogger.get(context, TAG).log("удалены экземпляры: "
        + (appWidgetIds == null ? 0 : appWidgetIds.length));
  }
}
