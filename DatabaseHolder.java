package com.example.aliwir;

import android.content.Context;
import com.example.aliwir.MealseLogger;

public final class DatabaseHolder {
  private static final String TAG = "MessengerDb";
  private static volatile MealseDatabase instance;
  private static final Object LOCK = new Object();

  private DatabaseHolder() {
  }

  public static MealseDatabase get(Context context) {
    if (instance != null)
      return instance;
    synchronized (LOCK) {
      if (instance != null)
        return instance;
      Context appCtx = context.getApplicationContext();
      MealseLogger log = MealseLogger.get(appCtx, TAG);
      log.log("DatabaseHolder: создаю Room-базу " + MealseDatabase.DB_NAME);

      // Используем наш ручной класс вместо Room.databaseBuilder
      instance = MealseDatabaseImpl.create(appCtx);
      // вместо new MealseDatabaseImpl(appCtx)

      log.log("DatabaseHolder: база создана");
      return instance;
    }
  }

  public static void close() {
    synchronized (LOCK) {
      if (instance != null) {
        try {
          instance.close();
        } catch (Exception ignored) {
        }
        instance = null;
      }
    }
  }

  public static boolean isInitialized() {
    return instance != null;
  }
}