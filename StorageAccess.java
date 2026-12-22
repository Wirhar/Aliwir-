package com.example.aliwir;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.widget.Toast;

/**
 * ★ Единая точка запроса доступа к файлам.
 *
 * Если MANAGE_EXTERNAL_STORAGE объявлено в манифесте (сборка full) — открываем
 * системный экран «Все файлы» (тумблер активен).
 * Если не объявлено (сборка play) — экран был бы с серым тумблером, поэтому
 * сразу предлагаем выбрать папку через SAF. Функциональность сохраняется.
 */
public final class StorageAccess {

  private static final String TAG = "StorageAccess";
  public static final String PERM_ALL_FILES = "android.permission.MANAGE_EXTERNAL_STORAGE";

  private static Boolean sDeclared;

  private StorageAccess() {}

  /** Объявлено ли разрешение в манифесте установленной сборки. */
  public static boolean isAllFilesDeclared(Context c) {
    if (sDeclared != null) return sDeclared;
    boolean found = false;
    try {
      PackageInfo pi = c.getPackageManager()
          .getPackageInfo(c.getPackageName(), PackageManager.GET_PERMISSIONS);
      if (pi.requestedPermissions != null) {
        for (String p : pi.requestedPermissions) {
          if (PERM_ALL_FILES.equals(p)) { found = true; break; }
        }
      }
    } catch (Throwable t) {
      MealseLogger.get(c, TAG).logError("isAllFilesDeclared", t);
    }
    sDeclared = found;
    MealseLogger.get(c, TAG).log("MANAGE_EXTERNAL_STORAGE объявлено=" + found);
    return found;
  }

  public static boolean isAllFilesGranted(Context c) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false;
    if (!isAllFilesDeclared(c)) return false;
    try { return Environment.isExternalStorageManager(); }
    catch (Throwable t) { return false; }
  }

  /** Есть ли широкий доступ: либо все файлы, либо выбранная папка SAF. */
  public static boolean hasBroadStorage(Context c) {
    return isAllFilesGranted(c) || SafStorage.hasTree(c);
  }

  /** Единственный метод, который должен вызываться из UI для запроса доступа. */
  public static void requestStorage(Activity a, int reqTree) {
    MealseLogger.get(a, TAG).log("requestStorage: declared=" + isAllFilesDeclared(a)
        + ", granted=" + isAllFilesGranted(a) + ", tree=" + SafStorage.hasTree(a));

    if (isAllFilesDeclared(a)) {
      if (isAllFilesGranted(a)) { toast(a, "Доступ ко всем файлам уже разрешён"); return; }
      if (openAllFilesSettings(a)) return;
    }
    // ★ сборка play или системный экран недоступен → SAF
    SafStorage.pickTree(a, reqTree);
    toast(a, "Выберите папку — доступ сохранится постоянно");
  }

  /** Открывает «Все файлы» ТОЛЬКО если разрешение объявлено (иначе тумблер серый). */
  public static boolean openAllFilesSettings(Activity a) {
    if (!isAllFilesDeclared(a)) {
      MealseLogger.get(a, TAG).warn("экран не открываем: разрешение не объявлено, тумблер был бы серым");
      return false;
    }
    Intent app = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:" + a.getPackageName()));
    if (start(a, app)) return true;
    return start(a, new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
  }

  private static boolean start(Activity a, Intent i) {
    try {
      i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      a.startActivity(i);
      return true;
    } catch (Throwable t) {
      MealseLogger.get(a, TAG).warn("не открылось: " + i.getAction());
      return false;
    }
  }

  private static void toast(Activity a, String s) {
    Toast.makeText(a, s, Toast.LENGTH_LONG).show();
  }
}