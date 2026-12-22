package com.example.aliwir;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * ★ Доступ к файлам через SAF без MANAGE_EXTERNAL_STORAGE и без androidx.documentfile. Пользователь один раз выбирает папку — приложение получает постоянный доступ только к ней. Список/создание/чтение/запись/переименование/удаление/копирование.
 */
public final class SafStorage {

  private static final String TAG = "SafStorage";
  private static final String KEY_TREE = "saf_tree_uri";

  private static final String[] PROJECTION = { Document.COLUMN_DOCUMENT_ID,
      Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE,
      Document.COLUMN_LAST_MODIFIED };

  /** Описание документа SAF. */
  public static final class Doc {
    public final Uri uri;
    public final String docId;
    public final String name;
    public final String mime;
    public final boolean dir;
    public final long size;
    public final long modified;

    Doc(Uri uri, String docId, String name, String mime, boolean dir, long size, long modified) {
      this.uri = uri;
      this.docId = docId;
      this.name = name;
      this.mime = mime;
      this.dir = dir;
      this.size = size;
      this.modified = modified;
    }

    @Override
    public String toString() {
      return name + (dir ? "/" : "");
    }
  }

  private SafStorage() {
  }

  private static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE);
  }

  // ---------- Выбор папки ----------

  public static void pickTree(Activity a, int requestCode) {
    try {
      Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
      i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
          | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
      a.startActivityForResult(i, requestCode);
    } catch (Throwable t) {
      MealseLogger.get(a, TAG).logError("pickTree", t);
    }
  }

  /** Вызвать из onActivityResult. */
  public static boolean onTreePicked(Context c, Intent data) {
    if (data == null || data.getData() == null)
      return false;
    Uri tree = data.getData();
    try {
      c.getContentResolver().takePersistableUriPermission(tree,
          Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
      prefs(c).edit().putString(KEY_TREE, tree.toString()).apply();
      MealseLogger.get(c, TAG).log("папка выбрана");
      return true;
    } catch (Throwable t) {
      MealseLogger.get(c, TAG).logError("takePersistableUriPermission", t);
      return false;
    }
  }

  public static Uri getTree(Context c) {
    String s = prefs(c).getString(KEY_TREE, null);
    if (s == null)
      return null;
    Uri u = Uri.parse(s);
    try {
      for (UriPermission p : c.getContentResolver().getPersistedUriPermissions()) {
        if (p.getUri().equals(u) && p.isReadPermission())
          return u;
      }
    } catch (Throwable ignored) {
    }
    return null;
  }

  public static boolean hasTree(Context c) {
    return getTree(c) != null;
  }

  public static void forgetTree(Context c) {
    prefs(c).edit().remove(KEY_TREE).apply();
  }

  /** Каталог приложения — доступен без разрешений, работать обычным java.io.File. */
  public static File appDir(Context c) {
    File ext = c.getExternalFilesDir(null);
    return ext != null ? ext : c.getFilesDir();
  }

  // ---------- Чтение структуры ----------

  public static Doc root(Context c) {
    Uri tree = getTree(c);
    if (tree == null)
      return null;
    try {
      String id = DocumentsContract.getTreeDocumentId(tree);
      Uri docUri = DocumentsContract.buildDocumentUriUsingTree(tree, id);
      Doc d = query(c, docUri, id);
      return d != null ? d : new Doc(docUri, id, "Папка", Document.MIME_TYPE_DIR, true, 0, 0);
    } catch (Throwable t) {
      MealseLogger.get(c, TAG).logError("root", t);
      return null;
    }
  }

  private static Doc query(Context c, Uri docUri, String docId) {
    Cursor cur = null;
    try {
      cur = c.getContentResolver().query(docUri, PROJECTION, null, null, null);
      if (cur != null && cur.moveToFirst()) {
        String name = cur.getString(1);
        String mime = cur.getString(2);
        long size = cur.isNull(3) ? 0 : cur.getLong(3);
        long mod = cur.isNull(4) ? 0 : cur.getLong(4);
        return new Doc(docUri, docId, name, mime, Document.MIME_TYPE_DIR.equals(mime), size, mod);
      }
    } catch (Throwable t) {
      MealseLogger.get(c, TAG).logError("query", t);
    } finally {
      if (cur != null)
        try {
          cur.close();
        } catch (Throwable ignored) {
        }
    }
    return null;
  }

  public static List<Doc> list(Context c, Doc dir) {
    List<Doc> out = new ArrayList<>();
    Uri tree = getTree(c);
    if (dir == null || !dir.dir || tree == null)
      return out;
    Cursor cur = null;
    try {
      Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, dir.docId);
      cur = c.getContentResolver().query(children, PROJECTION, null, null, null);
      if (cur != null) {
        while (cur.moveToNext()) {
          String id = cur.getString(0);
          String name = cur.getString(1);
          String mime = cur.getString(2);
          long size = cur.isNull(3) ? 0 : cur.getLong(3);
          long mod = cur.isNull(4) ? 0 : cur.getLong(4);
          out.add(new Doc(DocumentsContract.buildDocumentUriUsingTree(tree, id), id, name, mime,
              Document.MIME_TYPE_DIR.equals(mime), size, mod));
        }
      }
    } catch (Throwable t) {
      MealseLogger.get(c, TAG).logError("list", t);
    } finally {
      if (cur != null)
        try {
          cur.close();
        } catch (Throwable ignored) {
        }
    }
    out.sort((x, y) -> {
      if (x.dir != y.dir)
        return x.dir ? -1 : 1;
      String a = x.name == null ? "" : x.name;
      String b = y.name == null ? "" : y.name;
      return a.compareToIgnoreCase(b);
    });
    return out;
  }

  public static Doc findChild(Context c, Doc dir, String name) {
    for (Doc d : list(c, dir)) {
      if (name.equalsIgnoreCase(d.name))
        return d;
    }
    return null;
  }

  // ---------- Изменение ----------

  public static Doc mkdir(Context c, Doc parent, String name) {
    return createInternal(c, parent, name, Document.MIME_TYPE_DIR);
  }

  public static Doc create(Context c, Doc parent, String name, String mime) {
    return createInternal(c, parent, name, mime == null ? "application/octet-stream" : mime);
  }

  private static Doc createInternal(Context c, Doc parent, String name, String mime) {
    if (parent == null)
      return null;
    try {
      Doc ex = findChild(c, parent, name);
      if (ex != null)
        return ex;
      Uri newUri = DocumentsContract.createDocument(c.getContentResolver(), parent.uri, mime, name);
      if (newUri == null)
        return null;
      String id = DocumentsContract.getDocumentId(newUri);
      Doc d = query(c, newUri, id);
      return d != null ? d
          : new Doc(newUri, id, name, mime, Document.MIME_TYPE_DIR.equals(mime), 0,
              System.currentTimeMillis());
    } catch (Throwable t) {
      MealseLogger.get(c, TAG).logError("create: " + name, t);
      return null;
    }
  }

  public static Doc rename(Context c, Doc f, String newName) {
    if (f == null)
      return null;
    try {
      Uri newUri = DocumentsContract.renameDocument(c.getContentResolver(), f.uri, newName);
      if (newUri == null)
        return null;
      String id = DocumentsContract.getDocumentId(newUri);
      Doc d = query(c, newUri, id);
      return d != null ? d : new Doc(newUri, id, newName, f.mime, f.dir, f.size, f.modified);
    } catch (Throwable t) {
      MealseLogger.get(c, TAG).logError("rename", t);
      return null;
    }
  }

  public static boolean delete(Context c, Doc f) {
    if (f == null)
      return false;
    try {
      return DocumentsContract.deleteDocument(c.getContentResolver(), f.uri);
    } catch (Throwable t) {
      MealseLogger.get(c, TAG).logError("delete", t);
      return false;
    }
  }

  // ---------- Содержимое ----------

  public static String readText(Context c, Doc f) {
    if (f == null)
      return null;
    InputStream in = null;
    try {
      in = c.getContentResolver().openInputStream(f.uri);
      if (in == null)
        return null;
      java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
      byte[] buf = new byte[8192];
      int n;
      while ((n = in.read(buf)) != -1)
        bos.write(buf, 0, n);
      return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    } catch (Throwable t) {
      MealseLogger.get(c, TAG).logError("readText", t);
      return null;
    } finally {
      if (in != null)
        try {
          in.close();
        } catch (Throwable ignored) {
        }
    }
  }

  public static boolean writeText(Context c, Doc f, String text) {
    if (f == null)
      return false;
    OutputStream out = null;
    try {
      out = c.getContentResolver().openOutputStream(f.uri, "wt");
      if (out == null)
        return false;
      out.write(text.getBytes(StandardCharsets.UTF_8));
      out.flush();
      return true;
    } catch (Throwable t) {
      MealseLogger.get(c, TAG).logError("writeText", t);
      return false;
    } finally {
      if (out != null)
        try {
          out.close();
        } catch (Throwable ignored) {
        }
    }
  }

  public static boolean copy(Context c, Doc src, Doc dstDir, String name) {
    if (src == null || dstDir == null)
      return false;
    String mime = c.getContentResolver().getType(src.uri);
    Doc dst = create(c, dstDir, name, mime);
    if (dst == null)
      return false;
    InputStream in = null;
    OutputStream out = null;
    try {
      in = c.getContentResolver().openInputStream(src.uri);
      out = c.getContentResolver().openOutputStream(dst.uri, "w");
      if (in == null || out == null)
        return false;
      byte[] buf = new byte[64 * 1024];
      int n;
      while ((n = in.read(buf)) != -1)
        out.write(buf, 0, n);
      out.flush();
      return true;
    } catch (Throwable t) {
      MealseLogger.get(c, TAG).logError("copy", t);
      return false;
    } finally {
      if (in != null)
        try {
          in.close();
        } catch (Throwable ignored) {
        }
      if (out != null)
        try {
          out.close();
        } catch (Throwable ignored) {
        }
    }
  }

  /** Экспорт файла из приватного каталога (логи, бэкап) в выбранную папку. */
  public static boolean exportFile(Context c, File src, Doc dstDir, String name) {
    if (src == null || !src.exists() || dstDir == null)
      return false;
    Doc dst = create(c, dstDir, name, "text/plain");
    if (dst == null)
      return false;
    InputStream in = null;
    OutputStream out = null;
    try {
      in = new FileInputStream(src);
      out = c.getContentResolver().openOutputStream(dst.uri, "w");
      if (out == null)
        return false;
      byte[] buf = new byte[64 * 1024];
      int n;
      while ((n = in.read(buf)) != -1)
        out.write(buf, 0, n);
      out.flush();
      return true;
    } catch (Throwable t) {
      MealseLogger.get(c, TAG).logError("exportFile", t);
      return false;
    } finally {
      if (in != null)
        try {
          in.close();
        } catch (Throwable ignored) {
        }
      if (out != null)
        try {
          out.close();
        } catch (Throwable ignored) {
        }
    }
  }
}