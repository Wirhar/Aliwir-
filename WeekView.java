package com.example.aliwir;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * ★ Фиксы: неделя всегда Пн–Вс (не зависит от локали), подпись по датам недели,
 * ключ заметок через DiaryDates (совпадает с активностью), сдвиг даты сообщается активности.
 */
public class WeekView extends LinearLayout {

  public interface OnDayClickListener { void onDayClick(int year, int month, int day); }
  public interface OnNoteClickListener { void onNoteClick(); }
  public interface OnNoteItemClickListener { void onNoteItemClick(String noteFile); }
  public interface OnDateChangedListener { void onDateChanged(Calendar newDate); }

  private final Context context;
  private final Calendar calendar;
  private final DiaryStorageManager storageManager;
  private final MealseLogger log;

  private TextView weekInfoText;
  private LinearLayout daysContainer, eventsContainer, notesContainer;
  private ScrollView scrollView;

  private OnDayClickListener dayClickListener;
  private OnNoteClickListener noteClickListener;
  private OnNoteItemClickListener noteItemClickListener;
  private OnDateChangedListener dateChangedListener;

  public WeekView(Context context, Calendar calendar, DiaryStorageManager storageManager, MealseLogger log) {
    super(context);
    this.context = context;
    this.calendar = (Calendar) calendar.clone();
    this.storageManager = storageManager;
    this.log = log;
    setOrientation(VERTICAL);
    setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT));
    initViews();
    updateWeekView();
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
    prev.setOnClickListener(v -> shiftWeek(-1));
    Button next = navButton("▶");
    next.setOnClickListener(v -> shiftWeek(1));

    weekInfoText = new TextView(context);
    weekInfoText.setTextColor(context.getColor(R.color.text_primary));
    weekInfoText.setTextSize(16);
    weekInfoText.setGravity(Gravity.CENTER);
    weekInfoText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

    header.addView(prev);
    header.addView(weekInfoText);
    header.addView(next);
    content.addView(header);

    daysContainer = new LinearLayout(context);
    daysContainer.setOrientation(HORIZONTAL);
    daysContainer.setWeightSum(7);
    daysContainer.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    content.addView(daysContainer);

    View divider = new View(context);
    divider.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, dp(1)));
    divider.setBackgroundColor(context.getColor(R.color.divider));
    content.addView(divider);

    eventsContainer = new LinearLayout(context);
    eventsContainer.setOrientation(VERTICAL);
    eventsContainer.setPadding(0, dp(12), 0, dp(12));
    eventsContainer.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    content.addView(eventsContainer);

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

  private void shiftWeek(int delta) {
    calendar.add(Calendar.DAY_OF_MONTH, 7 * delta); // надёжнее, чем WEEK_OF_YEAR
    updateWeekView();
    if (log != null) log.log("WeekView shift " + delta + " → " + calendar.getTime());
    if (dateChangedListener != null) dateChangedListener.onDateChanged(calendar);
  }

  private void updateWeekView() {
    Calendar monday = DiaryDates.mondayOf(calendar);
    Calendar sunday = (Calendar) monday.clone();
    sunday.add(Calendar.DAY_OF_MONTH, 6);
    SimpleDateFormat df = new SimpleDateFormat("dd.MM", Locale.getDefault());
    weekInfoText.setText("Неделя " + DiaryDates.isoWeek(calendar)
        + " · " + df.format(monday.getTime()) + " – " + df.format(sunday.getTime()));
    if (log != null) log.log("WeekView updated: " + weekInfoText.getText());

    // Одно чтение хранилища на всю неделю
    List<DiaryEvent> weekEvents = new ArrayList<>();
    long start = monday.getTimeInMillis();
    long end = start + 7L * 24 * 60 * 60 * 1000;
    if (storageManager != null) {
      for (DiaryEvent e : storageManager.getAllActiveEvents()) {
        if (e.getDate() >= start && e.getDate() < end) weekEvents.add(e);
      }
    }
    updateDays(monday, weekEvents);
    updateEvents(monday, weekEvents);
    updateNotes();
    if (scrollView != null) scrollView.post(() -> scrollView.scrollTo(0, 0));
  }

  private void updateDays(Calendar monday, List<DiaryEvent> weekEvents) {
    daysContainer.removeAllViews();
    String[] dayNames = { "Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс" };
    Calendar today = Calendar.getInstance();
    Calendar cal = (Calendar) monday.clone();

    for (int i = 0; i < 7; i++) {
      final int year = cal.get(Calendar.YEAR);
      final int month = cal.get(Calendar.MONTH);
      final int day = cal.get(Calendar.DAY_OF_MONTH);
      long dayStart = DiaryDates.startOfDay(cal.getTimeInMillis());

      int count = 0, important = 0;
      for (DiaryEvent e : weekEvents) {
        if (DiaryDates.startOfDay(e.getDate()) == dayStart) {
          count++;
          if (e.isImportant()) important++;
        }
      }

      LinearLayout item = new LinearLayout(context);
      item.setOrientation(VERTICAL);
      item.setGravity(Gravity.CENTER);
      item.setPadding(dp(4), dp(8), dp(4), dp(8));
      GradientDrawable bg = new GradientDrawable();
      bg.setCornerRadius(dp(8));
      bg.setColor(context.getColor(R.color.surface_alt));
      if (day == today.get(Calendar.DAY_OF_MONTH) && month == today.get(Calendar.MONTH)
          && year == today.get(Calendar.YEAR)) {
        bg.setStroke(dp(2), context.getColor(R.color.accent));
      }
      item.setBackground(bg);
      item.setClickable(true);
      item.setFocusable(true);

      TextView name = new TextView(context);
      name.setText(dayNames[i] + " " + day);
      name.setTextColor(context.getColor(R.color.text_primary));
      name.setTextSize(12);
      name.setGravity(Gravity.CENTER);
      item.addView(name);

      if (count > 0) {
        TextView c = new TextView(context);
        c.setText("📌" + count + (important > 0 ? " ⭐" + important : ""));
        c.setTextColor(context.getColor(R.color.success));
        c.setTextSize(10);
        c.setGravity(Gravity.CENTER);
        item.addView(c);
      }

      LayoutParams lp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
      lp.setMargins(dp(2), 0, dp(2), 0);
      item.setLayoutParams(lp);
      item.setOnClickListener(v -> {
        if (dayClickListener != null) dayClickListener.onDayClick(year, month, day);
      });
      daysContainer.addView(item);
      cal.add(Calendar.DAY_OF_MONTH, 1);
    }
  }

  private void updateEvents(Calendar monday, List<DiaryEvent> weekEvents) {
    eventsContainer.removeAllViews();
    SimpleDateFormat sdf = new SimpleDateFormat("dd.MM", Locale.getDefault());
    Calendar cal = (Calendar) monday.clone();
    boolean hasEvents = false;
    for (int i = 0; i < 7; i++) {
      long dayStart = DiaryDates.startOfDay(cal.getTimeInMillis());
      List<DiaryEvent> dayEvents = new ArrayList<>();
      for (DiaryEvent e : weekEvents) {
        if (DiaryDates.startOfDay(e.getDate()) == dayStart) dayEvents.add(e);
      }
      if (!dayEvents.isEmpty()) {
        hasEvents = true;
        TextView header = new TextView(context);
        header.setText("📅 " + sdf.format(cal.getTime()));
        header.setTextColor(context.getColor(R.color.accent));
        header.setTextSize(14);
        header.setPadding(0, dp(8), 0, dp(4));
        eventsContainer.addView(header);
        dayEvents.sort((a, b) -> a.getTime().compareTo(b.getTime()));
        for (DiaryEvent e : dayEvents) eventsContainer.addView(createEventItem(e));
      }
      cal.add(Calendar.DAY_OF_MONTH, 1);
    }
    if (!hasEvents) {
      TextView empty = new TextView(context);
      empty.setText("📭 Нет событий на этой неделе");
      empty.setTextColor(context.getColor(R.color.text_hint));
      empty.setGravity(Gravity.CENTER);
      empty.setPadding(dp(16), dp(16), dp(16), dp(16));
      eventsContainer.addView(empty);
    }
  }

  private LinearLayout createEventItem(DiaryEvent event) {
    LinearLayout item = new LinearLayout(context);
    item.setOrientation(HORIZONTAL);
    item.setPadding(dp(12), dp(6), dp(12), dp(6));
    item.setGravity(Gravity.CENTER_VERTICAL);
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(8));
    bg.setColor(context.getColor(R.color.surface_alt));
    item.setBackground(bg);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
        LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
    lp.bottomMargin = dp(4);
    item.setLayoutParams(lp);

    TextView title = new TextView(context);
    title.setText(event.getDisplayTime() + " - " + event.getTitle());
    title.setTextColor(context.getColor(R.color.text_primary));
    title.setTextSize(13);
    title.setLayoutParams(new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
    item.addView(title);

    StringBuilder icons = new StringBuilder();
    if (event.isImportant()) icons.append("⭐");
    if (event.isHasSoundReminder()) icons.append("🔊");
    if (event.isHasVisualReminder()) icons.append("👁️");
    if (icons.length() > 0) {
      TextView ic = new TextView(context);
      ic.setText(icons.toString());
      ic.setTextSize(12);
      item.addView(ic);
    }
    return item;
  }

  private void updateNotes() {
    notesContainer.removeAllViews();
    String key = DiaryDates.noteKey("week", calendar);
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