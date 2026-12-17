package com.example.aliwir;

import java.util.Calendar;

/** Единые правила дат/недель/ключей заметок для календаря и ежедневника. */
public final class DiaryDates {

  private DiaryDates() {}

  public static long startOfDay(long ts) {
    Calendar c = Calendar.getInstance();
    c.setTimeInMillis(ts);
    zero(c);
    return c.getTimeInMillis();
  }

  public static Calendar dayCal(Calendar c) {
    Calendar r = (Calendar) c.clone();
    zero(r);
    return r;
  }

  /** Понедельник недели, содержащей дату (явно, независимо от локали). */
  public static Calendar mondayOf(Calendar c) {
    Calendar r = (Calendar) c.clone();
    r.setFirstDayOfWeek(Calendar.MONDAY);
    r.setMinimalDaysInFirstWeek(4);
    r.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
    zero(r);
    return r;
  }

  public static int isoWeek(Calendar c) {
    Calendar r = (Calendar) c.clone();
    r.setFirstDayOfWeek(Calendar.MONDAY);
    r.setMinimalDaysInFirstWeek(4);
    return r.get(Calendar.WEEK_OF_YEAR);
  }

  public static int isoWeekYear(Calendar c) {
    Calendar r = (Calendar) c.clone();
    r.setFirstDayOfWeek(Calendar.MONDAY);
    r.setMinimalDaysInFirstWeek(4);
    r.set(Calendar.DAY_OF_WEEK, Calendar.THURSDAY);
    return r.get(Calendar.YEAR);
  }

  /** Единые ключи заметок для активности и всех видов. */
  public static String noteKey(String type, Calendar c) {
    int y = c.get(Calendar.YEAR);
    int m = c.get(Calendar.MONTH);
    int d = c.get(Calendar.DAY_OF_MONTH);
    switch (type) {
      case "year":  return "year_" + y;
      case "month": return "month_" + y + "_" + m;
      case "week":
        Calendar mon = mondayOf(c);
        return "week_" + isoWeekYear(mon) + "_" + isoWeek(mon);
      case "day":   return "day_" + y + "_" + m + "_" + d;
      default:      return "note_" + System.currentTimeMillis();
    }
  }

  private static void zero(Calendar c) {
    c.set(Calendar.HOUR_OF_DAY, 0);
    c.set(Calendar.MINUTE, 0);
    c.set(Calendar.SECOND, 0);
    c.set(Calendar.MILLISECOND, 0);
  }
}