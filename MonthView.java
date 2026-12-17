package com.example.aliwir;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ★ Главный фикс навигации: клик по дню передаёт ОТОБРАЖАЕМЫЕ год/месяц
 * (в Barsic брался сегодняшний месяц из Calendar.getInstance()).
 * ★ Счётчики событий — одно чтение хранилища на месяц.
 */
public class MonthView extends LinearLayout {

  public interface OnDayClickListener { void onDayClick(int year, int month, int day); }
  public interface OnNoteClickListener { void onNoteClick(); }
  public interface OnNoteItemClickListener { void onNoteItemClick(String noteFile); }
  public interface OnDateChangedListener { void onDateChanged(Calendar newDate); }

  private static final String[] MONTHS = { "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
      "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь" };

  private final Context context;
  private final Calendar calendar;
  private final DiaryStorageManager storageManager;
  private final MealseLogger log;

  private TextView monthYearText;
  private GridLayout dayGrid;
  private LinearLayout notesContainer;
  private ScrollView scrollView;

  private OnDayClickListener dayClickListener;
  private OnNoteClickListener noteClickListener;
  private OnNoteItemClickListener noteItemClickListener;
  private OnDateChangedListener dateChangedListener;

  public MonthView(Context context, Calendar calendar, DiaryStorageManager storageManager, MealseLogger log) {
    super(context);
    this.context = context;
    this.calendar = (Calendar) calendar.clone();
    this.storageManager = storageManager;
    this.log = log;
    setOrientation(VERTICAL);
    setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT));
    initViews();
    updateMonthView();
  }

  private void initViews() {
    scrollView = new ScrollView(context);
    scrollView.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    scrollView.setFillViewport(true);
    addView(scrollView);

    LinearLayout content = new LinearLayout(context);
    content.setOrientation(VERTICAL);
    int p = dp(16);
    content.setPadding(p, p, p, p);
    content.setLayoutParams(new ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    scrollView.addView(content);

    LinearLayout header = new LinearLayout(context);
    header.setOrientation(HORIZONTAL);
    header.setGravity(Gravity.CENTER);
    header.setPadding(0, 0, 0, dp(16));
    header.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

    Button prev = navButton("◀");
    prev.setOnClickListener(v -> shiftMonth(-1));
    Button next = navButton("▶");
    next.setOnClickListener(v -> shiftMonth(1));

    monthYearText = new TextView(context);
    monthYearText.setTextColor(context.getColor(R.color.text_primary));
    monthYearText.setTextSize(20);
    monthYearText.setGravity(Gravity.CENTER);
    monthYearText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

    header.addView(prev);
    header.addView(monthYearText);
    header.addView(next);
    content.addView(header);

    dayGrid = new GridLayout(context);
    dayGrid.setColumnCount(7);
    dayGrid.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    content.addView(dayGrid);

    String[] dayNames = { "Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс" };
    for (String name : dayNames) {
      TextView tv = new TextView(context);
      tv.setText(name);
      tv.setTextColor(context.getColor(R.color.accent));
      tv.setTextSize(12);
      tv.setGravity(Gravity.CENTER);
      tv.setPadding(dp(4), dp(4), dp(4), dp(4));
      GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
      lp.width = 0;
      lp.height = dp(32);
      lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
      tv.setLayoutParams(lp);
      dayGrid.addView(tv);
    }

    notesContainer = new LinearLayout(context);
    notesContainer.setOrientation(VERTICAL);
    notesContainer.setPadding(0, dp(12), 0, 0);
    notesContainer.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    content.addView(notesContainer);
  }

  private Button navButton(String text) {
    Button b = new Button(context);
    b.setText(text);
    b.setTextColor(context.getColor(R.color.text_primary));
    b.setBackgroundColor(context.getColor(R.color.surface_alt));
    return b;
  }

  private void shiftMonth(int delta) {
    calendar.add(Calendar.MONTH, delta);
    updateMonthView();
    if (log != null) log.log("MonthView shift " + delta + " → " + calendar.getTime());
    if (dateChangedListener != null) dateChangedListener.onDateChanged(calendar);
  }

  private void updateMonthView() {
    final int year = calendar.get(Calendar.YEAR);
    final int month = calendar.get(Calendar.MONTH);
    monthYearText.setText(MONTHS[month] + " " + year);
    if (log != null) log.log("MonthView updated: " + MONTHS[month] + " " + year);

    // ★ Одно чтение: события месяца → карта день → {всего, важных}
    Map<Integer, int[]> perDay = new HashMap<>();
    if (storageManager != null) {
      for (DiaryEvent e : storageManager.getEventsForMonth(year, month)) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(e.getDate());
        int d = c.get(Calendar.DAY_OF_MONTH);
        int[] cnt = perDay.get(d);
        if (cnt == null) { cnt = new int[2]; perDay.put(d, cnt); }
        cnt[0]++;
        if (e.isImportant()) cnt[1]++;
      }
    }

    int childCount = dayGrid.getChildCount();
    for (int i = childCount - 1; i >= 7; i--) dayGrid.removeViewAt(i);

    Calendar cal = (Calendar) calendar.clone();
    cal.set(Calendar.DAY_OF_MONTH, 1);
    int offset = cal.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY;
    if (offset < 0) offset += 7;
    int daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH);

    Calendar now = Calendar.getInstance();
    int todayDay = now.get(Calendar.DAY_OF_MONTH);
    int todayMonth = now.get(Calendar.MONTH);
    int todayYear = now.get(Calendar.YEAR);

    int maxLines = 1;
    for (int d = 1; d <= daysInMonth; d++) {
      int[] cnt = perDay.get(d);
      int lines = 1 + (cnt != null && cnt[0] > 0 ? 1 : 0) + (cnt != null && cnt[1] > 0 ? 1 : 0);
      if (lines > maxLines) maxLines = lines;
    }
    int cellHeight = Math.max(dp(56), Math.min(dp(120), dp(48) + (maxLines - 1) * dp(18)));

    for (int i = 0; i < offset + daysInMonth; i++) {
      final int dayNumber = i < offset ? 0 : i - offset + 1;

      LinearLayout dayCard = new LinearLayout(context);
      dayCard.setOrientation(VERTICAL);
      dayCard.setGravity(Gravity.CENTER);
      dayCard.setPadding(dp(4), dp(4), dp(4), dp(4));
      GradientDrawable bg = new GradientDrawable();
      bg.setCornerRadius(dp(8));

      if (dayNumber > 0) {
        bg.setColor(context.getColor(R.color.surface_alt));
        if (dayNumber == todayDay && month == todayMonth && year == todayYear) {
          bg.setStroke(dp(2), context.getColor(R.color.accent));
        }
        dayCard.setClickable(true);
        dayCard.setFocusable(true);
      } else {
        bg.setColor(context.getColor(android.R.color.transparent));
        dayCard.setClickable(false);
      }
      dayCard.setBackground(bg);

      TextView dayText = new TextView(context);
      dayText.setText(dayNumber > 0 ? String.valueOf(dayNumber) : "");
      dayText.setTextColor(context.getColor(dayNumber > 0 ? R.color.text_primary : android.R.color.transparent));
      dayText.setTextSize(16);
      dayText.setGravity(Gravity.CENTER);
      dayCard.addView(dayText);

      if (dayNumber > 0) {
        int[] cnt = perDay.get(dayNumber);
        if (cnt != null && cnt[0] > 0) {
          TextView c = new TextView(context);
          c.setText("📌 " + cnt[0]);
          c.setTextColor(context.getColor(R.color.success));
          c.setTextSize(11);
          c.setGravity(Gravity.CENTER);
          dayCard.addView(c);
        }
        if (cnt != null && cnt[1] > 0) {
          TextView imp = new TextView(context);
          imp.setText("⭐ " + cnt[1]);
          imp.setTextColor(context.getColor(R.color.warning));
          imp.setTextSize(11);
          imp.setGravity(Gravity.CENTER);
          dayCard.addView(imp);
        }
        final int selectedDay = dayNumber;
        dayCard.setOnClickListener(v -> {
          if (dayClickListener != null) {
            // ★ ОТОБРАЖАЕМЫЕ год/месяц, а не сегодняшние
            dayClickListener.onDayClick(year, month, selectedDay);
          }
        });
      }

      GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
      lp.width = 0;
      lp.height = cellHeight;
      lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
      lp.setMargins(dp(2), dp(2), dp(2), dp(2));
      dayCard.setLayoutParams(lp);
      dayGrid.addView(dayCard);
    }

    updateNotes();
    if (scrollView != null) scrollView.post(() -> scrollView.scrollTo(0, 0));
  }

  private void updateNotes() {
    notesContainer.removeAllViews();
    String key = DiaryDates.noteKey("month", calendar);
    List<DiaryNote> notes = storageManager != null ? storageManager.getNotes(key) : null;
    if (notes == null || notes.isEmpty()) {
      notesContainer.addView(createAddNoteItem());
    } else {
      TextView h = new TextView(context);
      h.setText("📝 Заметки:");
      h.setTextColor(context.getColor(R.color.accent));
      h.setTextSize(14);
      h.setPadding(0, dp(8), 0, dp(4));
      notesContainer.addView(h);
      for (DiaryNote n : notes) notesContainer.addView(createNoteItem(n));
    }
  }

  private LinearLayout createAddNoteItem() {
    LinearLayout item = new LinearLayout(context);
    item.setOrientation(HORIZONTAL);
    item.setPadding(dp(12), dp(10), dp(12), dp(10));
    item.setGravity(Gravity.CENTER_VERTICAL);
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(8));
    bg.setColor(context.getColor(R.color.surface_alt));
    bg.setStroke(dp(1), context.getColor(R.color.accent));
    item.setBackground(bg);
    item.setClickable(true);
    item.setFocusable(true);
    TextView t = new TextView(context);
    t.setText("➕ Добавить заметку");
    t.setTextColor(context.getColor(R.color.text_primary));
    t.setTextSize(14);
    t.setLayoutParams(new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
    item.addView(t);
    item.setOnClickListener(v -> { if (noteClickListener != null) noteClickListener.onNoteClick(); });
    return item;
  }

  private LinearLayout createNoteItem(DiaryNote note) {
    LinearLayout item = new LinearLayout(context);
    item.setOrientation(HORIZONTAL);
    item.setPadding(dp(12), dp(10), dp(12), dp(10));
    item.setGravity(Gravity.CENTER_VERTICAL);
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(8));
    bg.setColor(context.getColor(R.color.surface_alt));
    item.setBackground(bg);
    item.setClickable(true);
    item.setFocusable(true);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
        LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
    lp.bottomMargin = dp(6);
    item.setLayoutParams(lp);

    TextView rename = new TextView(context);
    rename.setText("✏️");
    rename.setTextSize(16);
    rename.setPadding(dp(8), 0, dp(8), 0);
    rename.setClickable(true);
    rename.setOnClickListener(v -> showRenameNoteDialog(note));
    item.addView(rename);

    TextView delete = new TextView(context);
    delete.setText("🗑️");
    delete.setTextSize(16);
    delete.setPadding(dp(8), 0, dp(8), 0);
    delete.setClickable(true);
    delete.setOnClickListener(v -> new AlertDialog.Builder(context)
        .setTitle("Удаление заметки")
        .setMessage("Удалить заметку \"" + note.getTitle() + "\"?")
        .setPositiveButton("Удалить", (d, w) -> {
          if (storageManager != null && storageManager.deleteNote(note.getFileName())) {
            Toast.makeText(context, "✅ Заметка удалена", Toast.LENGTH_SHORT).show();
            updateNotes();
          }
        })
        .setNegativeButton("Отмена", null).show());
    item.addView(delete);

    LinearLayout texts = new LinearLayout(context);
    texts.setOrientation(VERTICAL);
    texts.setLayoutParams(new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
    TextView title = new TextView(context);
    title.setText("📝 " + note.getTitle());
    title.setTextColor(context.getColor(R.color.text_primary));
    title.setTextSize(14);
    texts.addView(title);
    String content = note.getContent();
    if (content != null && !content.isEmpty()) {
      TextView preview = new TextView(context);
      preview.setText(content.length() > 50 ? content.substring(0, 50) + "..." : content);
      preview.setTextColor(context.getColor(R.color.text_secondary));
      preview.setTextSize(12);
      texts.addView(preview);
    }
    item.addView(texts);

    final String noteFile = note.getFileName();
    item.setOnClickListener(v -> {
      if (noteItemClickListener != null) noteItemClickListener.onNoteItemClick(noteFile);
    });
    return item;
  }

  private void showRenameNoteDialog(DiaryNote note) {
    EditText input = new EditText(context);
    input.setText(note.getTitle());
    input.setSelection(0, note.getTitle().length());
    input.setTextColor(context.getColor(R.color.text_primary));
    input.setHintTextColor(context.getColor(R.color.text_hint));
    input.setHint("Введите новое название");
    new AlertDialog.Builder(context).setTitle("Переименовать заметку").setView(input)
        .setPositiveButton("Переименовать", (d, w) -> {
          String newTitle = input.getText().toString().trim();
          if (newTitle.isEmpty()) {
            Toast.makeText(context, "Название не может быть пустым", Toast.LENGTH_SHORT).show();
            return;
          }
          note.setTitle(newTitle);
          if (storageManager != null) {
            storageManager.saveNote(note);
            updateNotes();
            Toast.makeText(context, "✅ Заметка переименована", Toast.LENGTH_SHORT).show();
          }
        })
        .setNegativeButton("Отмена", null).show();
  }

  private int dp(int v) {
    return Math.round(v * context.getResources().getDisplayMetrics().density);
  }

  public void setOnDayClickListener(OnDayClickListener l) { this.dayClickListener = l; }
  public void setOnNoteClickListener(OnNoteClickListener l) { this.noteClickListener = l; }
  public void setOnNoteItemClickListener(OnNoteItemClickListener l) { this.noteItemClickListener = l; }
  public void setOnDateChangedListener(OnDateChangedListener l) { this.dateChangedListener = l; }
}