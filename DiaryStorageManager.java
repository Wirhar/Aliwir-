package com.example.aliwir;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Type;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class DiaryStorageManager {
  private static final String TAG = "DiaryStorageManager";
  private static final String DIARY_FOLDER = "diary";
  private static final String DATA_FILE = "diary_events.json";
  private static final String NOTES_FILE = "diary_notes.json";

  private final Context context;
  private final File diaryDir;
  private final File dataFile;
  private final File notesFile;
  private final File backupDir;
  private final Gson gson;
  private final MealseLogger log;

  public DiaryStorageManager(Context context) {
    this.context = context.getApplicationContext();
    this.diaryDir = new File(this.context.getFilesDir(), DIARY_FOLDER);
    this.dataFile = new File(diaryDir, DATA_FILE);
    this.notesFile = new File(diaryDir, NOTES_FILE);
    this.backupDir = new File(new File(this.context.getFilesDir(), "backups"), "diary"); // ★ files/backups/diary
    this.gson = new GsonBuilder().setPrettyPrinting().create();
    this.log = MealseLogger.get(this.context, TAG);
    if (!diaryDir.exists())
      diaryDir.mkdirs();
    if (!backupDir.exists())
      backupDir.mkdirs();
  }

  // ==================== СОБЫТИЯ ====================

  public boolean saveEvent(DiaryEvent event) {
    if (event == null) {
      log.warn("saveEvent: null");
      return false;
    }
    try {
      List<DiaryEvent> events = loadEvents();
      boolean found = false;
      for (int i = 0; i < events.size(); i++) {
        if (events.get(i).getId().equals(event.getId())) {
          events.set(i, event);
          found = true;
          break;
        }
      }
      if (!found)
        events.add(event);
      saveEvents(events);
      log.log("Event saved: " + event.getTitle() + " on " + event.getDisplayDate());
      return true;
    } catch (Exception e) {
      log.logError("Error saving event", e);
      return false;
    }
  }

  public List<DiaryEvent> loadEvents() {
    if (!dataFile.exists())
      return new ArrayList<>();
    try (FileReader reader = new FileReader(dataFile)) {
      Type listType = new TypeToken<List<DiaryEvent>>() {
      }.getType();
      List<DiaryEvent> events = gson.fromJson(reader, listType);
      return events != null ? events : new ArrayList<>();
    } catch (Exception e) {
      log.logError("Error loading events", e);
      return new ArrayList<>();
    }
  }

  private void saveEvents(List<DiaryEvent> events) {
    try (FileWriter writer = new FileWriter(dataFile)) {
      gson.toJson(events, writer);
      log.log("Saved " + events.size() + " events");
    } catch (IOException e) {
      log.logError("Error saving events", e);
    }
  }

  public List<DiaryEvent> getEventsForDate(long date) {
    long start = DiaryDates.startOfDay(date);
    long end = start + 24L * 60 * 60 * 1000 - 1;
    List<DiaryEvent> result = new ArrayList<>();
    for (DiaryEvent e : loadEvents()) {
      if (e.isActive() && e.getDate() >= start && e.getDate() <= end)
        result.add(e);
    }
    result.sort((a, b) -> a.getTime().compareTo(b.getTime()));
    return result;
  }

  /** ★ Новое: активные + выполненные (для секции «Выполненные» в DayView). */
  public List<DiaryEvent> getEventsForDateWithCompleted(long date) {
    long start = DiaryDates.startOfDay(date);
    long end = start + 24L * 60 * 60 * 1000 - 1;
    List<DiaryEvent> result = new ArrayList<>();
    for (DiaryEvent e : loadEvents()) {
      if (!e.isCancelled() && e.getDate() >= start && e.getDate() <= end)
        result.add(e);
    }
    result.sort((a, b) -> a.getTime().compareTo(b.getTime()));
    return result;
  }

  public List<DiaryEvent> getAllActiveEvents() {
    List<DiaryEvent> result = new ArrayList<>();
    for (DiaryEvent e : loadEvents())
      if (e.isActive())
        result.add(e);
    return result;
  }

  public List<DiaryEvent> getEventsForMonth(int year, int month) {
    Calendar cal = Calendar.getInstance();
    cal.set(year, month, 1, 0, 0, 0);
    cal.set(Calendar.MILLISECOND, 0);
    long start = cal.getTimeInMillis();
    cal.set(year, month, cal.getActualMaximum(Calendar.DAY_OF_MONTH), 23, 59, 59);
    cal.set(Calendar.MILLISECOND, 999);
    long end = cal.getTimeInMillis();
    List<DiaryEvent> result = new ArrayList<>();
    for (DiaryEvent e : loadEvents()) {
      if (e.isActive() && e.getDate() >= start && e.getDate() <= end)
        result.add(e);
    }
    return result;
  }

  public int getEventCountForDate(long date) {
    return getEventsForDate(date).size();
  }

  public int getImportantCountForDate(long date) {
    int n = 0;
    for (DiaryEvent e : getEventsForDate(date))
      if (e.isImportant())
        n++;
    return n;
  }

  public int getEventCountForMonth(int year, int month) {
    return getEventsForMonth(year, month).size();
  }

  public int getImportantCountForMonth(int year, int month) {
    int n = 0;
    for (DiaryEvent e : getEventsForMonth(year, month))
      if (e.isImportant())
        n++;
    return n;
  }

  public DiaryEvent getEventById(String id) {
    if (id == null)
      return null;
    for (DiaryEvent e : loadEvents())
      if (id.equals(e.getId()))
        return e;
    return null;
  }

  public boolean deleteEvent(String id) {
    if (id == null)
      return false;
    List<DiaryEvent> events = loadEvents();
    boolean removed = events.removeIf(e -> id.equals(e.getId()));
    if (removed) {
      saveEvents(events);
      log.log("Event deleted: " + id);
    }
    return removed;
  }

  public boolean toggleImportant(String id) {
    List<DiaryEvent> events = loadEvents();
    for (DiaryEvent e : events) {
      if (e.getId().equals(id)) {
        e.setImportant(!e.isImportant());
        saveEvents(events);
        return true;
      }
    }
    return false;
  }

  public boolean hasEventsForDate(long date) {
    return !getEventsForDate(date).isEmpty();
  }

  public DiaryEvent completeEvent(String eventId) {
    if (eventId == null)
      return null;
    log.log("completeEvent: id=" + eventId);
    List<DiaryEvent> events = loadEvents();
    DiaryEvent target = null;
    int index = -1;
    for (int i = 0; i < events.size(); i++) {
      if (events.get(i).getId().equals(eventId)) {
        target = events.get(i);
        index = i;
        break;
      }
    }
    if (target == null || !target.isActive()) {
      log.warn("completeEvent: not found or not active");
      return null;
    }

    DiaryEvent nextEvent = null;
    if (target.isRepeating()) {
      target.setLastOccurrenceDate(target.getDate());
      target.setOccurrenceCount(target.getOccurrenceCount() + 1);
      target.setUpdatedAt(System.currentTimeMillis());
      long nextDate = target.getNextOccurrenceDate();
      if (nextDate > 0) {
        nextEvent = new DiaryEvent();
        nextEvent.setDate(nextDate);
        nextEvent.setTime(target.getTime());
        nextEvent.setTitle(target.getTitle());
        nextEvent.setDescription(target.getDescription());
        nextEvent.setHasSoundReminder(target.isHasSoundReminder());
        nextEvent
            .setSoundReminderTime(target.computeNextReminderTime(nextEvent.getEventTimestamp())); // ★
        nextEvent.setSoundReminderSound(target.getSoundReminderSound());
        nextEvent.setHasVisualReminder(target.isHasVisualReminder());
        nextEvent.setImportant(target.isImportant());
        nextEvent.setRepeatType(target.getRepeatType());
        nextEvent.setRepeatWeekdays(target.getRepeatWeekdays()); // ★
        nextEvent.setRepeatEndDate(target.getRepeatEndDate());
        nextEvent.setStatus("active");
        events.add(nextEvent);
        log.log("Next occurrence: " + nextEvent.getDisplayDate() + " " + nextEvent.getTime());
      }
    }
    target.setStatus("completed");
    target.setUpdatedAt(System.currentTimeMillis());
    events.set(index, target);
    saveEvents(events);
    log.log("Event completed: " + target.getTitle());
    return nextEvent;
  }

  public void processPendingRepeatingEvents() {
    List<DiaryEvent> events = loadEvents();
    List<DiaryEvent> newEvents = new ArrayList<>();
    List<DiaryEvent> eventsToUpdate = new ArrayList<>();
    boolean modified = false;
    long today = DiaryDates.startOfDay(System.currentTimeMillis());

    for (DiaryEvent event : events) {
      if (!event.isRepeating() || !event.isActive() || event.getDate() >= today)
        continue;
      DiaryEvent current = event;
      while (current.getDate() < today) {
        current.setLastOccurrenceDate(current.getDate());
        current.setOccurrenceCount(current.getOccurrenceCount() + 1);
        DiaryEvent next = current.createNextOccurrence();
        current.setStatus("completed");
        current.setUpdatedAt(System.currentTimeMillis());
        eventsToUpdate.add(current);
        modified = true;
        if (next == null)
          break;
        current = next;
        if (current.getDate() >= today) {
          boolean exists = false;
          for (DiaryEvent e : events)
            if (e.getId().equals(current.getId())) {
              exists = true;
              break;
            }
          if (!exists) {
            newEvents.add(current);
            log.log("Created missed occurrence: " + current.getTitle() + " on "
                + current.getDisplayDate());
          }
          break;
        }
      }
    }

    if (modified) {
      for (DiaryEvent up : eventsToUpdate) {
        for (int i = 0; i < events.size(); i++) {
          if (events.get(i).getId().equals(up.getId())) {
            events.set(i, up);
            break;
          }
        }
      }
      events.addAll(newEvents);
      saveEvents(events);
      log.log("Processed " + newEvents.size() + " pending repeating events");
    }
  }

  // ==================== ЗАМЕТКИ ====================

  public boolean saveNote(DiaryNote note) {
    if (note == null)
      return false;
    try {
      List<DiaryNote> notes = loadNotes();
      boolean found = false;
      for (int i = 0; i < notes.size(); i++) {
        if (notes.get(i).getFileName().equals(note.getFileName())) {
          notes.set(i, note);
          found = true;
          break;
        }
      }
      if (!found)
        notes.add(note);
      saveNotes(notes);
      File notesDir = new File(context.getFilesDir(), "diary_notes");
      if (!notesDir.exists())
        notesDir.mkdirs();
      File noteFile = new File(notesDir, note.getFileName());
      if (!noteFile.exists())
        noteFile.createNewFile();
      if (note.getContent() != null && !note.getContent().isEmpty()) {
        try (FileWriter w = new FileWriter(noteFile)) {
          w.write(note.getContent());
        }
      }
      log.log("Note saved: " + note.getTitle());
      return true;
    } catch (Exception e) {
      log.logError("Error saving note", e);
      return false;
    }
  }

  public List<DiaryNote> loadNotes() {
    if (!notesFile.exists())
      return new ArrayList<>();
    try (FileReader reader = new FileReader(notesFile)) {
      Type listType = new TypeToken<List<DiaryNote>>() {
      }.getType();
      List<DiaryNote> notes = gson.fromJson(reader, listType);
      return notes != null ? notes : new ArrayList<>();
    } catch (Exception e) {
      log.logError("Error loading notes", e);
      return new ArrayList<>();
    }
  }

  private void saveNotes(List<DiaryNote> notes) {
    try (FileWriter writer = new FileWriter(notesFile)) {
      gson.toJson(notes, writer);
    } catch (IOException e) {
      log.logError("Error saving notes", e);
    }
  }

  public List<DiaryNote> getNotes(String key) {
    if (key == null)
      return new ArrayList<>();
    List<DiaryNote> result = new ArrayList<>();
    for (DiaryNote n : loadNotes())
      if (key.equals(n.getKey()))
        result.add(n);
    result.sort((a, b) -> Long.compare(b.getCreatedAt(), a.getCreatedAt()));
    return result;
  }

  public DiaryNote getNoteByFileName(String fileName) {
    if (fileName == null)
      return null;
    for (DiaryNote n : loadNotes())
      if (fileName.equals(n.getFileName()))
        return n;
    return null;
  }

  public boolean deleteNote(String fileName) {
    if (fileName == null)
      return false;
    List<DiaryNote> notes = loadNotes();
    boolean removed = notes.removeIf(n -> fileName.equals(n.getFileName()));
    if (removed) {
      saveNotes(notes);
      File noteFile = new File(new File(context.getFilesDir(), "diary_notes"), fileName);
      if (noteFile.exists())
        noteFile.delete();
      log.log("Note deleted: " + fileName);
    }
    return removed;
  }

  public void clearAllEvents() {
    saveEvents(new ArrayList<>());
    log.log("All events cleared");
  }

  public void clearAllNotes() {
    saveNotes(new ArrayList<>());
    log.log("All notes cleared");
  }

  public void updateNotesList(List<DiaryNote> notes) {
    if (notes == null)
      return;
    List<DiaryNote> existing = loadNotes();
    for (DiaryNote n : notes) {
      boolean found = false;
      for (int i = 0; i < existing.size(); i++) {
        if (existing.get(i).getFileName().equals(n.getFileName())) {
          existing.set(i, n);
          found = true;
          break;
        }
      }
      if (!found)
        existing.add(n);
    }
    saveNotes(existing);
  }

  // ==================== БЕКАП ====================

  public boolean createBackup() {
    if (!dataFile.exists()) {
      log.warn("No data to backup");
      return false;
    }
    String ts = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date());
    File backupFile = new File(backupDir, "diary_backup_" + ts + ".json");
    try (FileReader r = new FileReader(dataFile); FileWriter w = new FileWriter(backupFile)) {
      char[] buf = new char[8192];
      int n;
      while ((n = r.read(buf)) != -1)
        w.write(buf, 0, n);
      log.log("Backup created: " + backupFile.getName());
      return true;
    } catch (IOException e) {
      log.logError("Error creating backup", e);
      return false;
    }
  }

  /** ★ Последний по алфавиту = самый свежий (имена ГГГГ-ММ-ДД). */
  public String getLatestBackup() {
    File[] backups = backupDir.listFiles();
    if (backups == null)
      return null;
    String latest = null;
    for (File f : backups) {
      String name = f.getName();
      if (f.isFile() && name.startsWith("diary_backup_") && name.endsWith(".json")) {
        if (latest == null || name.compareTo(latest) > 0)
          latest = name;
      }
    }
    return latest != null ? new File(backupDir, latest).getAbsolutePath() : null;
  }

  public boolean restoreFromBackup(String backupPath) {
    if (backupPath == null)
      return false;
    File backupFile = new File(backupPath);
    if (!backupFile.exists())
      return false;
    createBackup();
    try (FileReader r = new FileReader(backupFile); FileWriter w = new FileWriter(dataFile)) {
      char[] buf = new char[8192];
      int n;
      while ((n = r.read(buf)) != -1)
        w.write(buf, 0, n);
      log.log("Restored from backup: " + backupPath);
      return true;
    } catch (IOException e) {
      log.logError("Error restoring from backup", e);
      return false;
    }
  }

  public File getDiaryDir() {
    return diaryDir;
  }

  public void close() {
  }
}