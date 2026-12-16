package com.example.aliwir;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/** Файловые операции для мультивыбора. Возвращают {ok, fail}. */
public final class FileOps {

    private FileOps() {}

    public static int[] deleteSync(List<File> files) {
        int ok = 0, fail = 0;
        for (File f : files) { if (f.delete()) ok++; else fail++; }
        return new int[]{ok, fail};
    }

    public static int[] renameSync(File f, String newName) {
        File dst = new File(f.getParentFile(), newName);
        if (dst.exists()) return new int[]{0, 1};
        return f.renameTo(dst) ? new int[]{1, 0} : new int[]{0, 1};
    }

    public static int[] copySync(List<File> files, File destDir) {
        int ok = 0, fail = 0;
        for (File f : files) {
            File dst = uniqueDest(destDir, f.getName());
            if (copyFile(f, dst)) ok++; else fail++;
        }
        return new int[]{ok, fail};
    }

    public static int[] moveSync(List<File> files, File destDir) {
        int ok = 0, fail = 0;
        for (File f : files) {
            File dst = uniqueDest(destDir, f.getName());
            if (f.renameTo(dst)) { ok++; continue; }
            if (copyFile(f, dst) && f.delete()) ok++; else fail++;
        }
        return new int[]{ok, fail};
    }

    private static File uniqueDest(File dir, String name) {
        File dst = new File(dir, name);
        if (!dst.exists()) return dst;
        String base = name, ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) { base = name.substring(0, dot); ext = name.substring(dot); }
        for (int i = 1; ; i++) {
            dst = new File(dir, base + " (" + i + ")" + ext);
            if (!dst.exists()) return dst;
        }
    }

    private static boolean copyFile(File src, File dst) {
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            out.flush();
            return true;
        } catch (IOException e) {
            if (dst.exists()) dst.delete();
            return false;
        }
    }
}