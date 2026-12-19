package com.example.aliwir;

import android.os.Build;

public class AliwirApp extends MealseApp {

  @Override
  public void onCreate() {
    super.onCreate();

    MealseLogger log = MealseLogger.get(this, "App");

    // ★ В процессе виджета больше ничего не делаем
    if (isWidgetProcess()) {
      log.log("Aliwir: widget process — лёгкая инициализация завершена");
      return;
    }

    log.log("════════════════════════════════");
    log.log("Aliwir запущено · SDK " + Build.VERSION.SDK_INT + " · "
        + Build.MANUFACTURER + " " + Build.MODEL);
    log.log("Логи: " + MealseLogger.getLogDirPath(this));
    log.log("════════════════════════════════");

    // ★ УБРАНО отсюда:
    // MealseLogger.resetAll();            — ломал writer'ы MealseApp
    // MealseLogger.installCrashHandler(); — уже установлен в MealseApp
    // MealseLogger.startLogcatCapture();  — уже запущен в MealseApp
  }
}