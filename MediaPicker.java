package com.example.aliwir;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

/** ★ Системный Photo Picker / SAF вместо широких медиа-разрешений. */
public final class MediaPicker {

  public static final int REQ_IMAGE = 1401;
  public static final int REQ_VIDEO = 1402;
  public static final int REQ_ANY = 1403;

  private MediaPicker() {}

  public static void pickImage(Activity a) { pick(a, "image/*", REQ_IMAGE); }
  public static void pickVideo(Activity a) { pick(a, "video/*", REQ_VIDEO); }
  public static void pickAny(Activity a) { pick(a, "*/*", REQ_ANY); }

  private static void pick(Activity a, String mime, int req) {
    Intent i;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        && !"*/*".equals(mime)) {
      i = new Intent(MediaStore.ACTION_PICK_IMAGES);
      i.setType(mime);
    } else {
      i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
      i.addCategory(Intent.CATEGORY_OPENABLE);
      i.setType(mime);
    }
    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    try {
      a.startActivityForResult(i, req);
    } catch (Throwable t) {
      Intent fb = new Intent(Intent.ACTION_GET_CONTENT);
      fb.setType(mime);
      fb.addCategory(Intent.CATEGORY_OPENABLE);
      try { a.startActivityForResult(fb, req); } catch (Throwable ignored) {}
    }
  }

  /** Закрепить доступ к выбранному файлу (для повторного открытия). */
  public static Uri takePermission(Activity a, Intent data) {
    if (data == null || data.getData() == null) return null;
    Uri u = data.getData();
    try {
      a.getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
    } catch (Throwable ignored) {}
    return u;
  }
}