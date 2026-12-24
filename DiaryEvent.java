package com.example.aliwir;

import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Модель события ежедневника. Логирование убрано из модели (нет Context). */
public class DiaryEvent implements Serializable {
  private static final long serialVersionUID = 1L;

  private String id;
  private long date;
  private String time;
  private String title;
  private String description;

  private boolean hasSoundReminder;
  private long soundReminderTime;
  private String soundReminderSound;
  private boolean hasVisualReminder;
  private boolean important;

  private String repeatType; // none|daily|weekly|monthly|yearly|workdays|quarter|halfyear
  private String repeatWeekdays; // ★ "1,3,5" — ISO-дни: 1=Пн … 7=Вс (для repeatType="weekdays")
  private long repeatEndDate;
  private long lastOccurrenceDate;
  private int occurrenceCount;

  private long createdAt;
  private long updatedAt;
  private String status; // active|completed|cancelled

  public DiaryEvent() {
    this.id = String.valueOf(System.currentTimeMillis());
    this.createdAt = System.currentTimeMillis();
    this.updatedAt = System.currentTimeMillis();
    this.time = "00:00";
    this.repeatType = "none";
    this.status = "active";
  }

  public DiaryEvent(long date, String time, String title, String description) {
    this();
    this.date = date;
    this.time = time;
    this.title = title;
    this.description = description;
  }

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public long getDate() {
    return date;
  }

  public void setDate(long date) {
    this.date = date;
  }

  public String getTime() {
    return time;
  }

  public void setTime(String time) {
    this.time = time;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public boolean isHasSoundReminder() {
    return hasSoundReminder;
  }

  public void setHasSoundReminder(boolean v) {
    this.hasSoundReminder = v;
  }

  public long getSoundReminderTime() {
    return soundReminderTime;
  }

  public void setSoundReminderTime(long v) {
    this.soundReminderTime = v;
  }

  public String getSoundReminderSound() {
    return soundReminderSound;
  }

  public void setSoundReminderSound(String v) {
    this.soundReminderSound = v;
  }

  public boolean isHasVisualReminder() {
    return hasVisualReminder;
  }

  public void setHasVisualReminder(boolean v) {
    this.hasVisualReminder = v;
  }

  public boolean isImportant() {
    return important;
  }

  public void setImportant(boolean v) {
    this.important = v;
  }

  public String getRepeatType() {
    return repeatType;
  }

  public void setRepeatType(String v) {
    this.repeatType = v;
  }

  public String getRepeatWeekdays() {
    return repeatWeekdays;
  }

  public void setRepeatWeekdays(String v) {
    this.repeatWeekdays = v;
  }

  /** ★ CSV "1,3,5" → boolean[7] (индекс 0=Пн … 6=Вс). */
  public boolean[] getWeekdaysChecked() {
    boolean[] out = new boolean[7];
    if (repeatWeekdays != null) {
      for (String p : repeatWeekdays.split(",")) {
        try {
          int d = Integer.parseInt(p.trim());
          if (d >= 1 && d <= 7)
            out[d - 1] = true;
        } catch (NumberFormatException ignored) {
        }
      }
    }
    return out;
  }

  /** ★ «Пн, Ср, Пт» для отображения. */
  public String getWeekdaysDisplay() {
    String[] names = { "Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс" };
    boolean[] c = getWeekdaysChecked();
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < 7; i++)
      if (c[i]) {
        if (sb.length() > 0)
          sb.append(", ");
        sb.append(names[i]);
      }
    return sb.length() > 0 ? sb.toString() : "—";
  }

  public long getRepeatEndDate() {
    return repeatEndDate;
  }

  public void setRepeatEndDate(long v) {
    this.repeatEndDate = v;
  }

  public long getLastOccurrenceDate() {
    return lastOccurrenceDate;
  }

  public void setLastOccurrenceDate(long v) {
    this.lastOccurrenceDate = v;
  }

  public int getOccurrenceCount() {
    return occurrenceCount;
  }

  public void setOccurrenceCount(int v) {
    this.occurrenceCount = v;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public long getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(long v) {
    this.createdAt = v;
  }

  public long getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(long v) {
    this.updatedAt = v;
  }

  public String getDisplayDate() {
    return new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date(date));
  }

  public String getDisplayTime() {
    return time != null ? time : "00:00";
  }

  public String getFullDisplay() {
    return getDisplayDate() + " " + getDisplayTime() + " - " + title;
  }

  public String getRepeatDisplay() {
    switch (repeatType) {
      case "daily":
        return "Ежедневно";
      case "weekly":
        return "Еженедельно";
      case "weekdays":
        return "Дни недели: " + getWeekdaysDisplay();
      case "workdays":
        return "Рабочие дни (Пн-Пт)"; // legacy — старые записи
      case "monthly":
        return "Ежемесячно";
      case "quarter":
        return "Квартал (3 месяца)";
      case "halfyear":
        return "Полугодие (6 месяцев)";
      case "yearly":
        return "Ежегодно";
      default:
        return "Нет";
    }
  }

  public boolean isRepeating() {
    return !"none".equals(repeatType);
  }

  public boolean isActive() {
    return "active".equals(status);
  }

  public boolean isCompleted() {
    return "completed".equals(status);
  }

  public boolean isCancelled() {
    return "cancelled".equals(status);
  }

  public long getNextOccurrenceDate() {
    if (!isRepeating())
      return -1;
    Calendar cal = Calendar.getInstance();
    cal.setTimeInMillis(lastOccurrenceDate > 0 ? lastOccurrenceDate : date);
    String[] tp = time.split(":");
    if (tp.length == 2) {
      cal.set(Calendar.HOUR_OF_DAY, Integer.parseInt(tp[0]));
      cal.set(Calendar.MINUTE, Integer.parseInt(tp[1]));
    }
    cal.set(Calendar.SECOND, 0);
    cal.set(Calendar.MILLISECOND, 0);
    switch (repeatType) {
      case "daily":
        cal.add(Calendar.DAY_OF_MONTH, 1);
        break;
      case "weekly":
        cal.add(Calendar.WEEK_OF_YEAR, 1);
        break;
      case "workdays":
        cal.add(Calendar.DAY_OF_MONTH, 1);
        while (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY
            || cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
          cal.add(Calendar.DAY_OF_MONTH, 1);
        }
        break;
      case "weekdays": { // ★ конкретные дни недели
        boolean[] days = getWeekdaysChecked();
        boolean any = false;
        for (boolean b : days)
          if (b) {
            any = true;
            break;
          }
        if (!any) {
          cal.add(Calendar.WEEK_OF_YEAR, 1);
          break;
        } // страховка: пусто → еженедельно
        for (int i = 0; i < 7; i++) {
          cal.add(Calendar.DAY_OF_MONTH, 1);
          int iso = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1; // Пн=1 … Вс=7
          if (days[iso - 1])
            break;
        }
        break;
      }
      case "monthly":
        cal.add(Calendar.MONTH, 1);
        break;
      case "quarter":
        cal.add(Calendar.MONTH, 3);
        break;
      case "halfyear":
        cal.add(Calendar.MONTH, 6);
        break;
      case "yearly":
        cal.add(Calendar.YEAR, 1);
        break;
      default:
        return -1;
    }
    long next = cal.getTimeInMillis();
    if (repeatEndDate > 0 && next > repeatEndDate)
      return -1;
    return next;
  }

  public DiaryEvent createNextOccurrence() {
    if (!isRepeating() || !isActive())
      return null;
    long nextDate = getNextOccurrenceDate();
    if (nextDate <= 0)
      return null;
    DiaryEvent e = new DiaryEvent();
    e.setDate(nextDate);
    e.setTime(time);
    e.setTitle(title);
    e.setDescription(description);
    e.setHasSoundReminder(hasSoundReminder);
    e.setSoundReminderTime(computeNextReminderTime(e.getEventTimestamp())); // ★ от новой даты
    e.setSoundReminderSound(soundReminderSound);
    e.setHasVisualReminder(hasVisualReminder);
    e.setImportant(important);
    e.setRepeatType(repeatType);
    e.setRepeatWeekdays(repeatWeekdays); // ★ дни недели переносим в следующее повторение
    e.setRepeatEndDate(repeatEndDate);
    e.setStatus("active");
    return e;
  }

  public DiaryEvent completeAndCreateNext() {
    if (!isRepeating() || !isActive())
      return null;
    this.status = "completed";
    this.lastOccurrenceDate = this.date;
    this.updatedAt = System.currentTimeMillis();
    return createNextOccurrence();
  }

  public DiaryEvent cancel() {
    status = "cancelled";
    updatedAt = System.currentTimeMillis();
    return this;
  }

  public DiaryEvent restore() {
    status = "active";
    updatedAt = System.currentTimeMillis();
    return this;
  }

  public String getStatusDisplay() {
    switch (status) {
      case "active":
        return "Активно";
      case "completed":
        return "Выполнено ✓";
      case "cancelled":
        return "Отменено ✗";
      default:
        return "Неизвестно";
    }
  }

  public boolean isOverdue() {
    return isActive() && date < System.currentTimeMillis();
  }

  public long getDaysUntil() {
    return (date - System.currentTimeMillis()) / (24L * 60 * 60 * 1000);
  }

  @Override
  public String toString() {
    return getFullDisplay();
  }

  @Override
  public boolean equals(Object o) {
    if (this == o)
      return true;
    if (!(o instanceof DiaryEvent))
      return false;
    DiaryEvent that = (DiaryEvent) o;
    return id != null && id.equals(that.id);
  }

  @Override
  public int hashCode() {
    return id != null ? id.hashCode() : 0;
  }

  /** ★ Полный timestamp события: дата + время «ЧЧ:ММ». */
  public long getEventTimestamp() {
    Calendar cal = Calendar.getInstance();
    cal.setTimeInMillis(date);
    String[] tp = time != null ? time.split(":") : new String[0];
    if (tp.length == 2) {
      try {
        cal.set(Calendar.HOUR_OF_DAY, Integer.parseInt(tp[0]));
        cal.set(Calendar.MINUTE, Integer.parseInt(tp[1]));
      } catch (NumberFormatException ignored) {
      }
    }
    cal.set(Calendar.SECOND, 0);
    cal.set(Calendar.MILLISECOND, 0);
    return cal.getTimeInMillis();
  }

  /** ★ Напоминание следующего повторения: то же «за сколько до события», но от новой даты. */
  public long computeNextReminderTime(long nextEventTimestamp) {
    if (!hasSoundReminder)
      return 0;
    long offset = getEventTimestamp() - soundReminderTime;
    if (offset <= 0 || offset > 24L * 60 * 60 * 1000)
      offset = 15L * 60 * 1000; // страховка для старых записей
    return nextEventTimestamp - offset;
  }
}