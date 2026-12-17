package com.example.aliwir;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Распознаваемые текстовые файлы + рекурсивный поиск (Aliwir исключается). */
public final class TextDocuments {

    public static final String[] EXTENSIONS = {
        "txt", "md", "log", "json", "xml", "csv", "html", "htm", "js",
        "java", "kt", "kts", "gradle", "properties", "ini", "yaml", "yml",
        "sh", "py", "conf"
    };

    private static final int MAX_DEPTH = 32;

    private TextDocuments() {}

    public static boolean isTextFile(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase();
        for (String ext : EXTENSIONS) {
            if (lower.endsWith("." + ext)) return true;
        }
        return false;
    }

    /**
     * ★ Скан с исключением скрытой папки Aliwir.
     * Если root сам внутри Aliwir — её содержимое сканируется обычно.
     */
    public static List<File> scan(Context ctx, File root) {
        List<File> out = new ArrayList<>();
        if (root == null || !root.isDirectory()) return out;
        File vault = VaultManager.vaultDir(ctx);
        boolean allowVault = VaultManager.isInsideVault(ctx, root);
        scanRecursive(root, out, 0, vault, allowVault);
        Collections.sort(out,
            (a, b) -> a.getAbsolutePath().compareToIgnoreCase(b.getAbsolutePath()));
        return out;
    }

    private static void scanRecursive(File dir, List<File> out, int depth,
                                      File vault, boolean allowVault) {
        if (depth > MAX_DEPTH) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File f : children) {
            if (f.isHidden()) continue;
            if (f.isDirectory()) {
                if (!allowVault && f.equals(vault)) continue; // не входим в Aliwir
                scanRecursive(f, out, depth + 1, vault, allowVault);
            } else if (isTextFile(f.getName())) {
                out.add(f);
            }
        }
    }
}