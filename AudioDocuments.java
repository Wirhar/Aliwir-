package com.example.aliwir;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Распознаваемые аудио + рекурсивный поиск (Aliwir-сейф исключается). Аналог VideoDocuments. */
public final class AudioDocuments {

    public static final String[] EXTENSIONS = {
        "mp3", "wav", "flac", "aac", "ogg", "oga", "m4a", "m4b",
        "opus", "amr", "mid", "midi", "mka", "aiff", "aif", "wma"
    };

    private static final int MAX_DEPTH = 32;

    private AudioDocuments() {}

    public static boolean isAudioFile(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase();
        for (String ext : EXTENSIONS) {
            if (lower.endsWith("." + ext)) return true;
        }
        return false;
    }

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
                if (!allowVault && f.equals(vault)) continue;
                scanRecursive(f, out, depth + 1, vault, allowVault);
            } else if (isAudioFile(f.getName())) {
                out.add(f);
            }
        }
    }
}