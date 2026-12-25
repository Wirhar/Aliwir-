package com.example.aliwir;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Enumeration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * ★ Полный бекап внутреннего хранилища приложения («📦 Приложение», getFilesDir()):
 * медиа, изображения, документы, вложения чата, данные календаря/ежедневника и т.д.
 * Корзина (Trash/) исключается.
 *
 * Архив: filemanager_backup_ГГГГ-ММ-ДД_ЧЧ-ММ-СС.zip (алфавит = хронология).
 * Запись через .part + rename — как в ZipCompressor. Прогесс/отмена — через ZipCompressor.Ui.
 *
 * Восстановление: слияние с перезаписью совпадающих путей; файлы, которых нет
 * в архиве, НЕ удаляются. Корзина не затрагивается. Защита от zip-slip.
 */
public final class FileManagerBackup {

  private static final int BUF = 64 * 1024;
  private static final String PREFIX = "filemanager_backup_";

  private FileManagerBackup() {}

  // ============================================================
  // Создание бекапа
  // ============================================================

  public static void createBackup(File root, File excludeDir, File outDir,
      ZipCompressor.Ui ui, MealseLogger log, Runnable onDone) {
    if (root == null || !root.isDirectory() || outDir == null) return;
    final AtomicBoolean cancelled = new AtomicBoolean(false);
    final String name = PREFIX
        + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date()) + ".zip";
    final File target = new File(outDir, name);
    final File part = new File(target.getAbsolutePath() + ".part");
    final long total = Math.max(sizeOf(root, excludeDir), 1);

    ui.runOnUi(() -> {
      if (ui.isAlive()) ui.showProgress("Бекап", name, () -> cancelled.set(true));
    });

    new Thread(() -> {
      long[] done = {0};
      long[] lastReport = {0};
      boolean ok = false;
      ZipOutputStream zos = null;
      try {
        if (!outDir.exists()) outDir.mkdirs();
        zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(part), BUF));
        addRecursive(zos, root, "", excludeDir, target, done, total, ui, cancelled, lastReport);
        if (!cancelled.get()) { zos.finish(); zos.flush(); }
      } catch (Throwable t) {
        if (log != null) log.logError("createBackup", t);
        deleteQuietly(part);
      } finally {
        closeQuietly(zos);
      }
      if (!cancelled.get()) {
        if (target.exists()) deleteQuietly(target);
        ok = part.renameTo(target);
        if (!ok) deleteQuietly(part);
      } else {
        deleteQuietly(part);
      }
      final boolean fok = ok;
      final boolean wasCancelled = cancelled.get();
      ui.runOnUi(() -> {
        if (!ui.isAlive()) return;
        ui.dismissProgress();
        if (wasCancelled) ui.toast("Бекап отменён");
        else if (!fok) ui.toast("❌ Ошибка создания бекапа");
        else ui.toast("✅ Бекап создан: " + name);
        if (onDone != null) onDone.run();
      });
    }, "FmBackup").start();
  }

  private static void addRecursive(ZipOutputStream zos, File f, String entryPath,
      File excludeDir, File targetZip, long[] done, long total,
      ZipCompressor.Ui ui, AtomicBoolean cancelled, long[] lastReport) throws IOException {
    if (cancelled.get()) return;
    if (isExcluded(f, excludeDir)) return; // ★ корзина
    String abs = f.getAbsolutePath();
    if (abs.equals(targetZip.getAbsolutePath())
        || abs.equals(targetZip.getAbsolutePath() + ".part")) return; // самовключение

    if (f.isDirectory()) {
      if (!entryPath.isEmpty()) {
        zos.putNextEntry(new ZipEntry(entryPath + "/"));
        zos.closeEntry();
      }
      File[] kids = f.listFiles();
      if (kids != null) for (File k : kids) {
        if (cancelled.get()) return;
        String child = entryPath.isEmpty() ? k.getName() : entryPath + "/" + k.getName();
        addRecursive(zos, k, child, excludeDir, targetZip, done, total, ui, cancelled, lastReport);
      }
      return;
    }

    InputStream in = new BufferedInputStream(new FileInputStream(f), BUF);
    try {
      ZipEntry e = new ZipEntry(entryPath);
      e.setTime(f.lastModified());
      zos.putNextEntry(e);
      byte[] buf = new byte[BUF];
      int r;
      while ((r = in.read(buf)) != -1) {
        if (cancelled.get()) return;
        zos.write(buf, 0, r);
        done[0] += r;
        long now = System.currentTimeMillis();
        if (now - lastReport[0] > 100) {
          lastReport[0] = now;
          final long d = done[0];
          ui.runOnUi(() -> { if (ui.isAlive()) ui.updateProgress(d, total); });
        }
      }
    } finally {
      closeQuietly(in);
      zos.closeEntry();
    }
  }

  // ============================================================
  // Восстановление
  // ============================================================

  public static void restoreBackup(File zipFile, File destRoot, File excludeDir,
      ZipCompressor.Ui ui, MealseLogger log, Runnable onDone) {
    if (zipFile == null || !zipFile.isFile() || destRoot == null) return;
    final AtomicBoolean cancelled = new AtomicBoolean(false);

    ui.runOnUi(() -> {
      if (ui.isAlive()) ui.showProgress("Восстановление", zipFile.getName(), () -> cancelled.set(true));
    });

    new Thread(() -> {
      int ok = 0, fail = 0;
      long done = 0, total = 1, lastReport = 0;
      ZipFile zf = null;
      try {
        zf = new ZipFile(zipFile);
        long t = 0;
        Enumeration<? extends ZipEntry> en = zf.entries();
        while (en.hasMoreElements()) {
          ZipEntry e = en.nextElement();
          if (!e.isDirectory() && e.getSize() > 0) t += e.getSize();
        }
        total = Math.max(t, 1);
        String rootCanonical = destRoot.getCanonicalPath();

        en = zf.entries();
        while (en.hasMoreElements()) {
          if (cancelled.get()) break;
          ZipEntry e = en.nextElement();
          String name = e.getName();
          if (name == null || name.isEmpty()) continue;

          File out = new File(destRoot, name);
          String canon = out.getCanonicalPath();
          // ★ zip-slip: распаковываем строго внутрь destRoot
          if (!canon.startsWith(rootCanonical + File.separator)) {
            if (log != null) log.warn("restore: пропущен подозрительный путь " + name);
            continue;
          }
          if (isExcluded(out, excludeDir)) continue; // ★ корзину не трогаем

          if (e.isDirectory()) { out.mkdirs(); continue; }

          File parent = out.getParentFile();
          if (parent != null && !parent.exists()) parent.mkdirs();

          InputStream in = null;
          OutputStream os = null;
          try {
            in = new BufferedInputStream(zf.getInputStream(e), BUF);
            os = new BufferedOutputStream(new FileOutputStream(out), BUF);
            byte[] buf = new byte[BUF];
            int r;
            while ((r = in.read(buf)) != -1) {
              if (cancelled.get()) break;
              os.write(buf, 0, r);
              done += r;
              long now = System.currentTimeMillis();
              if (now - lastReport > 100) {
                lastReport = now;
                final long d = done, tt = total;
                ui.runOnUi(() -> { if (ui.isAlive()) ui.updateProgress(d, tt); });
              }
            }
            os.flush();
            if (!cancelled.get()) {
              ok++;
              if (e.getTime() > 0) out.setLastModified(e.getTime());
            }
          } catch (IOException ex) {
            fail++;
            if (log != null) log.logError("restore: " + name, ex);
          } finally {
            closeQuietly(in);
            closeQuietly(os);
          }
        }
      } catch (Throwable t) {
        if (log != null) log.logError("restoreBackup", t);
        fail++;
      } finally {
        if (zf != null) try { zf.close(); } catch (IOException ignored) {}
      }

      final int fok = ok, ffail = fail;
      final boolean wasCancelled = cancelled.get();
      ui.runOnUi(() -> {
        if (!ui.isAlive()) return;
        ui.dismissProgress();
        if (wasCancelled) ui.toast("Восстановление отменено");
        else ui.toast("✅ Восстановлено файлов: " + fok + (ffail > 0 ? ", ошибок: " + ffail : ""));
        if (onDone != null) onDone.run();
      });
    }, "FmRestore").start();
  }

  // ============================================================
  // Хелперы
  // ============================================================

  private static boolean isExcluded(File f, File excludeDir) {
    if (excludeDir == null) return false;
    try {
      String p = f.getCanonicalPath();
      String ex = excludeDir.getCanonicalPath();
      return p.equals(ex) || p.startsWith(ex + File.separator);
    } catch (IOException e) { return false; }
  }

  private static long sizeOf(File f, File excludeDir) {
    if (f == null || !f.exists() || isExcluded(f, excludeDir)) return 0;
    if (f.isFile()) return f.length();
    long s = 0;
    File[] kids = f.listFiles();
    if (kids != null) for (File k : kids) s += sizeOf(k, excludeDir);
    return s;
  }

  private static void deleteQuietly(File f) {
    try { if (f != null && f.exists()) f.delete(); } catch (Exception ignored) {}
  }

  private static void closeQuietly(java.io.Closeable c) {
    if (c == null) return;
    try { c.close(); } catch (Exception ignored) {}
  }
}