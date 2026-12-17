package com.example.aliwir;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Сетка месяца. ★ Фикс: счётчики событий приходят готовой картой (одно чтение JSON),
 * а не читаются из хранилища на каждую ячейку.
 */
public class CalendarAdapter extends BaseAdapter {

  public interface OnDateSelectedListener { void onDateSelected(long date); }
  public interface OnDateLongClickListener { void onDateLongClick(long date); }

  private final Context context;
  private Calendar calendar;
  private List<Date> days;
  private long selectedDate;
  private Map<Long, Integer> counts;
  private final OnDateSelectedListener selectedListener;
  private final OnDateLongClickListener longClickListener;

  public CalendarAdapter(Context context, Calendar calendar, long selectedDate,
      Map<Long, Integer> counts, OnDateSelectedListener sel, OnDateLongClickListener longClick) {
    this.context = context;
    this.calendar = calendar;
    this.selectedDate = selectedDate;
    this.counts = counts;
    this.selectedListener = sel;
    this.longClickListener = longClick;
    updateDays();
  }

  public void setCalendar(Calendar calendar) {
    this.calendar = calendar;
    updateDays();
    notifyDataSetChanged();
  }

  public void setSelectedDate(long selectedDate) {
    this.selectedDate = selectedDate;
    notifyDataSetChanged();
  }

  public void setCounts(Map<Long, Integer> counts) {
    this.counts = counts;
    notifyDataSetChanged();
  }

  private void updateDays() {
    days = new ArrayList<>();
    Calendar cal = (Calendar) calendar.clone();
    cal.set(Calendar.DAY_OF_MONTH, 1);
    int offset = cal.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY;
    if (offset < 0) offset += 7;
    for (int i = 0; i < offset; i++) days.add(null);
    int daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
    for (int i = 1; i <= daysInMonth; i++) {
      Calendar d = (Calendar) cal.clone();
      d.set(Calendar.DAY_OF_MONTH, i);
      days.add(d.getTime());
    }
  }

  @Override public int getCount() { return days.size(); }
  @Override public Object getItem(int position) { return days.get(position); }
  @Override public long getItemId(int position) { return position; }

  @Override
  public View getView(int position, View convertView, ViewGroup parent) {
    if (convertView == null) {
      convertView = LayoutInflater.from(context).inflate(R.layout.item_calendar_day, parent, false);
    }
    TextView dayText = convertView.findViewById(R.id.dayText);
    TextView eventCountText = convertView.findViewById(R.id.eventCountText);
    View indicator = convertView.findViewById(R.id.eventIndicator);

    Date date = days.get(position);
    if (date == null) {
      dayText.setText("");
      eventCountText.setVisibility(View.GONE);
      indicator.setVisibility(View.GONE);
      convertView.setBackgroundColor(0);
      convertView.setClickable(false);
      convertView.setOnClickListener(null);
      convertView.setOnLongClickListener(null);
      return convertView;
    }

    dayText.setText(new SimpleDateFormat("d", Locale.getDefault()).format(date));
    final long dayStart = DiaryDates.startOfDay(date.getTime());

    int count = counts != null && counts.get(dayStart) != null ? counts.get(dayStart) : 0;
    if (count > 0) {
      indicator.setVisibility(View.VISIBLE);
      eventCountText.setText(String.valueOf(count));
      eventCountText.setVisibility(View.VISIBLE);
    } else {
      indicator.setVisibility(View.GONE);
      eventCountText.setVisibility(View.GONE);
    }

    long today = DiaryDates.startOfDay(System.currentTimeMillis());
    if (dayStart == DiaryDates.startOfDay(selectedDate)) {
      convertView.setBackgroundColor(context.getColor(R.color.accent));
      dayText.setTextColor(context.getColor(R.color.on_accent));
    } else if (dayStart == today) {
      convertView.setBackgroundColor(context.getColor(R.color.surface_alt));
      dayText.setTextColor(context.getColor(R.color.accent));
    } else {
      convertView.setBackgroundColor(0);
      dayText.setTextColor(context.getColor(R.color.text_primary));
    }

    convertView.setClickable(true);
    convertView.setOnClickListener(v -> {
      if (selectedListener != null) selectedListener.onDateSelected(dayStart);
    });
    convertView.setOnLongClickListener(v -> {
      if (longClickListener != null) { longClickListener.onDateLongClick(dayStart); return true; }
      return false;
    });
    return convertView;
  }
}