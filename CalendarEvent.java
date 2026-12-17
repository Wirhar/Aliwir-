package com.example.aliwir;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class CalendarEvent implements Serializable {
  private static final long serialVersionUID = 1L;

  @SerializedName("id") private String id;
  @SerializedName("date") private long date;
  @SerializedName("time") private String time;
  @SerializedName("title") private String title;
  @SerializedName("description") private String description;
  @SerializedName("hasSoundReminder") private boolean hasSoundReminder;
  @SerializedName("soundReminderTime") private long soundReminderTime;
  @SerializedName("soundReminderSound") private String soundReminderSound;
  @SerializedName("hasVisualReminder") private boolean hasVisualReminder;
  @SerializedName("createdAt") private long createdAt;
  @SerializedName("source") private String source; // "calendar" | "diary"

  public CalendarEvent() {
    this.id = String.valueOf(System.currentTimeMillis());
    this.createdAt = System.currentTimeMillis();
    this.time = "00:00";
    this.source = "calendar";
  }

  public CalendarEvent(long date, String time, String title, String description) {
    this();
    this.date = date; this.time = time; this.title = title; this.description = description;
  }

  public String getId() { return id; }
  public void setId(String id) { this.id = id; }
  public long getDate() { return date; }
  public void setDate(long date) { this.date = date; }
  public String getTime() { return time; }
  public void setTime(String time) { this.time = time; }
  public String getTitle() { return title; }
  public void setTitle(String title) { this.title = title; }
  public String getDescription() { return description; }
  public void setDescription(String description) { this.description = description; }
  public boolean isHasSoundReminder() { return hasSoundReminder; }
  public void setHasSoundReminder(boolean v) { this.hasSoundReminder = v; }
  public long getSoundReminderTime() { return soundReminderTime; }
  public void setSoundReminderTime(long v) { this.soundReminderTime = v; }
  public String getSoundReminderSound() { return soundReminderSound; }
  public void setSoundReminderSound(String v) { this.soundReminderSound = v; }
  public boolean isHasVisualReminder() { return hasVisualReminder; }
  public void setHasVisualReminder(boolean v) { this.hasVisualReminder = v; }
  public long getCreatedAt() { return createdAt; }
  public void setCreatedAt(long v) { this.createdAt = v; }
  public String getSource() { return source; }
  public void setSource(String source) { this.source = source; }

  public String getDisplayDate() {
    return new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date(date));
  }
  public String getDisplayTime() { return time != null ? time : "00:00"; }
  public String getFullDisplay() { return getDisplayDate() + " " + getDisplayTime() + " - " + title; }
}