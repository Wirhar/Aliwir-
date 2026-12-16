package com.example.aliwir;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Распознаваемые видео + рекурсивный поиск (аналог ImageDocuments). */
public final class VideoDocuments {

    public static final String[] EXTENSIONS = {
        "mp4", "mkv", "webm", "3gp", "m4v", "avi", "mov", "ts", "m2ts", "flv"
    };

    private static final int MAX_DEPTH = 32;

    private VideoDocuments() {}

    public static boolean isVideoFile(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase();
        for (String ext : EXTENSIONS) {
            if (lower.endsWith("." + ext)) return true;
        }
        return false;
    }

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
            if (f.isDirectory()) scanRecursive(f, out, depth + 1);
            else if (isVideoFile(f.getName())) out.add(f);
        }
    }
}