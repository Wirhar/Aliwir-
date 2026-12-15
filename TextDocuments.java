package com.example.aliwir;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Общие для редактора и списка документов:
 *  - расширения, которые редактор распознаёт;
 *  - рекурсивный поиск всех таких файлов в папке и подпапках (без лимита числа).
 */
public final class TextDocuments {

    public static final String[] EXTENSIONS = {
        "txt", "md", "log", "json", "xml", "csv", "html", "htm", "js",
        "java", "kt", "kts", "gradle", "properties", "ini", "yaml", "yml",
        "sh", "py", "conf"
    };

    private static final int MAX_DEPTH = 32; // только защита от циклов, не лимит файлов

    private TextDocuments() {}

    public static boolean isTextFile(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase();
        for (String ext : EXTENSIONS) {
            if (lower.endsWith("." + ext)) return true;
        }
        return false;
    }

    /** Все распознаваемые файлы в root и подпапках, отсортированы по пути. */
    public static List<File> scan(File root) {
        List<File> out = new ArrayList<>();
        if (root == null || !root.isDirectory()) return out;
        scanRecursive(root, out, 0);
        Collections.sort(out,
            (a, b) -> a.getAbsolutePath().compareToIgnoreCase(b.getAbsolutePath()));
        return out;
    }

    private static void scanRecursive(File dir, List<File> out, int depth) {
        if (depth > MAX_DEPTH) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File f : children) {
            if (f.isHidden()) continue;
            if (f.isDirectory()) {
                scanRecursive(f, out, depth + 1);
            } else if (isTextFile(f.getName())) {
                out.add(f);
            }
        }
    }
}