package com.example.aliwir;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.security.MessageDigest;

/** Скрытая папка Aliwir во внутренней памяти + пароль (SHA-256, без тостов). */
public final class VaultManager {
  public static final String VAULT_NAME = "Aliwir";
  private static final String PREFS = "aliwir_vault";
  private static final String KEY_HASH = "pw_hash";

  private VaultManager() {
  }

  public static File vaultDir(Context c) {
    File d = new File(c.getFilesDir(), VAULT_NAME);
    if (!d.exists())
      d.mkdirs();
    return d;
  }

  public static boolean isVaultRoot(Context c, File f) {
    return f != null && f.isDirectory() && VAULT_NAME.equals(f.getName())
        && f.getParentFile() != null && f.getParentFile().equals(c.getFilesDir());
  }

  public static boolean hasPassword(Context c) {
    return prefs(c).getString(KEY_HASH, null) != null;
  }

  public static boolean check(Context c, String pw) {
    String h = prefs(c).getString(KEY_HASH, null);
    return h != null && h.equals(hash(pw));
  }

  public static void set(Context c, String pw) {
    prefs(c).edit().putString(KEY_HASH, hash(pw)).apply();
  }

  public static void clear(Context c) {
    prefs(c).edit().remove(KEY_HASH).apply();
  }

  private static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
  }

  private static String hash(String s) {
    try {
      byte[] b = MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"));
      StringBuilder sb = new StringBuilder();
      for (byte x : b)
        sb.append(String.format("%02x", x));
      return sb.toString();
    } catch (Exception e) {
      return s;
    }
  }

  /** true, если файл/папка — сама Aliwir или лежит внутри неё. */
  public static boolean isInsideVault(Context c, File f) {
    if (f == null)
      return false;
    String vp = vaultDir(c).getAbsolutePath();
    String fp = f.getAbsolutePath();
    return fp.equals(vp) || fp.startsWith(vp + File.separator);
  }
}