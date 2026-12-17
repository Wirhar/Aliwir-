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
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CalendarStorageManager {
  private static final String TAG = "CalendarStorageManager";
  private static final String CALENDAR_FOLDER = "calendar";
  private static final String EVENTS_FILE = "events.json";

  private final File calendarDir;
  private final File eventsFile;
  private final Gson gson;
  private final MealseLogger log;

  public CalendarStorageManager(Context context) {
    Context app = context.getApplicationContext();
    this.calendarDir = new File(app.getFilesDir(), CALENDAR_FOLDER);
    this.eventsFile = new File(calendarDir, EVENTS_FILE);
    this.gson = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
    this.log = MealseLogger.get(app, TAG);
    if (!calendarDir.exists()) {
      calendarDir.mkdirs();
      log.log("Created calendar directory: " + calendarDir.getAbsolutePath());
    }
  }

  public boolean saveEvent(CalendarEvent event) {
    if (event == null) { log.warn("saveEvent: null event"); return false; }
    try {
      List<CalendarEvent> events = loadEvents();
      boolean found = false;
      for (int i = 0; i < events.size(); i++) {
        if (events.get(i).getId().equals(event.getId())) { events.set(i, event); found = true; break; }
      }
      if (!found) events.add(event);
      saveEvents(events);
      log.log("Event saved: " + event.getTitle() + ", source=" + event.getSource());
      return true;
    } catch (Exception e) {
      log.logError("Error saving event", e);
      return false;
    }
  }

  public List<CalendarEvent> loadEvents() {
    if (!eventsFile.exists()) return new ArrayList<>();
    try (FileReader reader = new FileReader(eventsFile)) {
      Type listType = new TypeToken<List<CalendarEvent>>() {}.getType();
      List<CalendarEvent> events = gson.fromJson(reader, listType);
      return events != null ? events : new ArrayList<>();
    } catch (Exception e) {
      log.logError("Error loading events", e);
      return new ArrayList<>();
    }
  }

  /** ★ Новое: атомарная перезапись всего списка (для CalendarSync). */
  public void saveAllEvents(List<CalendarEvent> events) {
    saveEvents(events != null ? events : new ArrayList<>());
  }

  public List<CalendarEvent> getEventsForDate(long date) {
    long start = DiaryDates.startOfDay(date);
    long end = start + 24L * 60 * 60 * 1000 - 1;
    List<CalendarEvent> result = new ArrayList<>();
    for (CalendarEvent e : loadEvents()) {
      if (e.getDate() >= start && e.getDate() <= end) result.add(e);
    }
    result.sort((a, b) -> a.getTime().compareTo(b.getTime()));
    return result;
  }

  /** ★ Новое: счётчики по дням месяца ОДНИМ чтением файла (фикс тормозов сетки). */
  public Map<Long, Integer> getEventCountsForMonth(int year, int month) {
    Map<Long, Integer> counts = new HashMap<>();
    for (CalendarEvent e : loadEvents()) {
      Calendar c = Calendar.getInstance();
      c.setTimeInMillis(e.getDate());
      if (c.get(Calendar.YEAR) == year && c.get(Calendar.MONTH) == month) {
        long day = DiaryDates.startOfDay(e.getDate());
        Integer n = counts.get(day);
        counts.put(day, n == null ? 1 : n + 1);
      }
    }
    return counts;
  }

  public CalendarEvent getEventById(String id) {
    if (id == null) return null;
    for (CalendarEvent e : loadEvents()) if (id.equals(e.getId())) return e;
    return null;
  }

  public boolean deleteEvent(String id) {
    if (id == null) return false;
    List<CalendarEvent> events = loadEvents();
    boolean removed = events.removeIf(e -> id.equals(e.getId()));
    if (removed) { saveEvents(events); log.log("Event deleted: " + id); }
    return removed;
  }

  public boolean deleteEventsForDate(long date) {
    long start = DiaryDates.startOfDay(date);
    long end = start + 24L * 60 * 60 * 1000 - 1;
    List<CalendarEvent> events = loadEvents();
    boolean removed = events.removeIf(e -> e.getDate() >= start && e.getDate() <= end);
    if (removed) { saveEvents(events); log.log("Events deleted for date: " + date); }
    return removed;
  }

  private void saveEvents(List<CalendarEvent> events) {
    try (FileWriter writer = new FileWriter(eventsFile)) {
      gson.toJson(events, writer);
      log.log("Saved " + events.size() + " events");
    } catch (IOException e) {
      log.logError("Error saving events", e);
    }
  }

  public boolean hasEventsForDate(long date) { return !getEventsForDate(date).isEmpty(); }
  public int getEventCountForDate(long date) { return getEventsForDate(date).size(); }
  public void clearAll() { saveEvents(new ArrayList<>()); log.log("All events cleared"); }
  public File getCalendarDir() { return calendarDir; }

  /** В Aliwir логгер-singleton не закрываем (см. MealseLogger.resetAll в AliwirApp). */
  public void close() { }
}