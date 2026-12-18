package com.example.aliwir;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

/**
 * Провайдер виджета ежедневника на главном экране.
 * Вся сборка содержимого — в DiaryWidgetUpdater (настройки там же).
 */
public class DiaryWidget extends AppWidgetProvider {

  private static final String TAG = "DiaryWidget";

  @Override
  public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
    super.onUpdate(context, appWidgetManager, appWidgetIds);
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
    MealseLogger.get(context, TAG).log("widget instances removed: "
        + (appWidgetIds == null ? 0 : appWidgetIds.length));
  }
}
