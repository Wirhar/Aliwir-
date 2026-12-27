package com.example.aliwir;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * ★ Универсальный буфер отмены/повтора (undo/redo).
 *
 * Снапшоты хранятся как файлы во внутреннем хранилище приложения:
 *   files/edit_history/<сессия>/snap_N.bin   (видны в «📦 Приложение»).
 *
 * РАСШИРЯЕМОСТЬ: формат состояния задаётся через Codec<T>. Менеджер не знает,
 * что именно хранит — текст, параметры редактирования фото, байты медиа и т.д.
 *   • Текст: готовый TEXT_CODEC (String ↔ UTF-8).
 *   • Фото/медиа/другие форматы: реализуйте свой Codec<T> (например,
 *     Codec<EditState> с сериализацией операций или Codec<byte[]> для байтов) —
 *     сам менеджер менять не нужно.
 *
 * Кольцевой буфер (maxSnapshots). Одинаковые подряд состояния не дублируются.
 * Для тяжёлых форматов вызывайте push/undo/redo в фоне и подбирайте maxSnapshots.
 */
public class EditHistoryManager {

    /** Кодек состояния: формат-специфичная сериализация в байты и обратно. */
    public interface Codec<T> {
        byte[] encode(T state);
        T decode(byte[] data);
    }

    /** Готовый кодек для текста. */
    public static final Codec<String> TEXT_CODEC = new Codec<String>() {
        @Override public byte[] encode(String s) {
            return (s == null ? "" : s).getBytes(StandardCharsets.UTF_8);
        }
        @Override public String decode(byte[] d) {
            return new String(d, StandardCharsets.UTF_8);
        }
    };

    private final File sessionDir;
    private final int maxSnapshots;
    private final List<File> undoStack = new ArrayList<>(); // последний элемент = текущее состояние
    private final List<File> redoStack = new ArrayList<>();
    private int seq = 0;
    private byte[] lastEncoded; // для дедупликации

    public EditHistoryManager(Context ctx, String sessionKey, int maxSnapshots) {
        File root = new File(ctx.getFilesDir(), "edit_history");
        this.sessionDir = new File(root, sanitize(sessionKey));
        this.maxSnapshots = Math.max(2, maxSnapshots);
        if (!sessionDir.exists()) sessionDir.mkdirs();
    }

    /** Зафиксировать новое состояние. Очищает ветку повтора. */
    public <T> void push(T state, Codec<T> codec) {
        byte[] data = codec.encode(state);
        if (lastEncoded != null && Arrays.equals(data, lastEncoded)) return; // дедуп
        File f = new File(sessionDir, "snap_" + (seq++) + ".bin");
        if (!write(f, data)) return;
        undoStack.add(f);
        lastEncoded = data;
        for (File r : redoStack) r.delete();
        redoStack.clear();
        while (undoStack.size() > maxSnapshots) {
            File old = undoStack.remove(0);
            old.delete();
        }
    }

    /** Отмена: предыдущее состояние или null. */
    public <T> T undo(Codec<T> codec) {
        if (undoStack.size() < 2) return null;
        File current = undoStack.remove(undoStack.size() - 1);
        redoStack.add(current);
        File prev = undoStack.get(undoStack.size() - 1);
        byte[] data = read(prev);
        lastEncoded = data;
        return data != null ? codec.decode(data) : null;
    }

    /** Повтор: отменённое состояние или null. */
    public <T> T redo(Codec<T> codec) {
        if (redoStack.isEmpty()) return null;
        File f = redoStack.remove(redoStack.size() - 1);
        undoStack.add(f);
        byte[] data = read(f);
        lastEncoded = data;
        return data != null ? codec.decode(data) : null;
    }

    public boolean canUndo() { return undoStack.size() >= 2; }
    public boolean canRedo() { return !redoStack.isEmpty(); }

    public void clear() {
        for (File f : undoStack) f.delete();
        for (File f : redoStack) f.delete();
        undoStack.clear();
        redoStack.clear();
        lastEncoded = null;
    }

    /** Освобождает сессию (удаляет файлы). Вызывать при закрытии редактора. */
    public void close() {
        clear();
        File[] rest = sessionDir.listFiles();
        if (rest != null) for (File f : rest) f.delete();
        sessionDir.delete();
    }

    private static String sanitize(String s) {
        return s == null ? "session" : s.replaceAll("[^a-zA-Z0-9_-]", "_");
    }

    private static boolean write(File f, byte[] data) {
        try (FileOutputStream os = new FileOutputStream(f)) { os.write(data); return true; }
        catch (IOException e) { return false; }
    }

    private static byte[] read(File f) {
        if (!f.exists()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] data = new byte[(int) f.length()];
            int off = 0, r;
            while (off < data.length && (r = in.read(data, off, data.length - off)) != -1) off += r;
            return data;
        } catch (IOException e) { return null; }
    }
}