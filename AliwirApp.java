package com.example.aliwir;

import android.app.Application;
import android.os.Build;

public class AliwirApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        MealseLogger.resetAll();
        MealseLogger log = MealseLogger.get(this, "App");
        log.log("════════════════════════════════");
        log.log("Aliwir запущено · SDK " + Build.VERSION.SDK_INT
                + " · " + Build.MANUFACTURER + " " + Build.MODEL);
        log.log("Логи: " + MealseLogger.getLogDirPath(this));
        log.log("════════════════════════════════");
        MealseLogger.installCrashHandler(this);
        MealseLogger.startLogcatCapture(this); // можно убрать, если не нужен
    }
}