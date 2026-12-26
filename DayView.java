package com.example.aliwir;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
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

public class DayView extends LinearLayout {

  public interface OnAddEventListener {
    void onAddEvent();
  }

  public interface OnNoteClickListener {
    void onNoteClick();
  }

  public interface OnNoteItemClickListener {
    void onNoteItemClick(String noteFile);
  }

  public interface OnEventEditListener {
    void onEventEdit(DiaryEvent event);
  }

  public interface OnEventDeleteListener {
    void onEventDelete(DiaryEvent event);
  }

  public interface OnEventCompleteListener {
    void onEventComplete(DiaryEvent event);
  }

  /** ★ Новое: сообщает активности о сдвиге даты стрелками ◀▶. */
  public interface OnDateChangedListener {
    void onDateChanged(Calendar newDate);
  }

  private final Context context;
  private final Calendar calendar;
  private final DiaryStorageManager storageManager;
  private final MealseLogger log;

  private TextView dayInfoText;
  private LinearLayout eventsContainer, notesContainer;
  private ScrollView scrollView;

  private OnAddEventListener addEventListener;
  private OnNoteClickListener noteClickListener;
  private OnNoteItemClickListener noteItemClickListener;
  private OnEventEditListener eventEditListener;
  private OnEventDeleteListener eventDeleteListener;
  private OnEventCompleteListener eventCompleteListener;
  private OnDateChangedListener dateChangedListener;

  public DayView(Context context, Calendar calendar, DiaryStorageManager storageManager,
      MealseLogger log) {
    super(context);
    this.context = context;
    this.calendar = (Calendar) calendar.clone();
    this.storageManager = storageManager;
    this.log = log;
    setOrientation(VERTICAL);
    setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT));
    initViews();
    updateDayView();
  }

  private void initViews() {
    scrollView = new ScrollView(context);
    scrollView.setLayoutParams(
        new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    scrollView.setFillViewport(true);
    addView(scrollView);

    LinearLayout content = new LinearLayout(context);
    content.setOrientation(VERTICAL);
    int p = dp(16);
    content.setPadding(p, p, p, p);
    content.setLayoutParams(
        new ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    scrollView.addView(content);

    LinearLayout header = new LinearLayout(context);
    header.setOrientation(HORIZONTAL);
    header.setGravity(Gravity.CENTER);
    header.setPadding(0, 0, 0, dp(16));
    header.setLayoutParams(
        new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

    Button prev = navButton("◀");
    prev.setOnClickListener(v -> shiftDay(-1));
    Button next = navButton("▶");
    next.setOnClickListener(v -> shiftDay(1));

    dayInfoText = new TextView(context);
    dayInfoText.setTextColor(context.getColor(R.color.text_primary));
    dayInfoText.setTextSize(18);
    dayInfoText.setGravity(Gravity.CENTER);
    dayInfoText
        .setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

    header.addView(prev);
    header.addView(dayInfoText);
    header.addView(next);
    content.addView(header);

    eventsContainer = new LinearLayout(context);
    eventsContainer.setOrientation(VERTICAL);
    eventsContainer.setPadding(0, dp(8), 0, dp(8));
    eventsContainer.setLayoutParams(
        new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    content.addView(eventsContainer);

    Button add = new Button(context);
    add.setText("➕ Создать запись");
    add.setTextColor(context.getColor(R.color.on_accent));
    add.setBackgroundColor(context.getColor(R.color.accent));
    add.setPadding(dp(16), dp(12), dp(16), dp(12));
    add.setOnClickListener(v -> {
      if (addEventListener != null)
        addEventListener.onAddEvent();
    });
    content.addView(add);

    notesContainer = new LinearLayout(context);
    notesContainer.setOrientation(VERTICAL);
    notesContainer.setPadding(0, dp(12), 0, 0);
    notesContainer.setLayoutParams(
        new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    content.addView(notesContainer);
  }

  private Button navButton(String text) {
    Button b = new Button(context);
    b.setText(text);
    b.setTextColor(context.getColor(R.color.text_primary));
    b.setBackgroundColor(context.getColor(R.color.surface_alt));
    return b;
  }

  private void shiftDay(int delta) {
    calendar.add(Calendar.DAY_OF_MONTH, delta);
    updateDayView();
    if (log != null)
      log.log("DayView shift " + delta + " → " + calendar.getTime());
    if (dateChangedListener != null)
      dateChangedListener.onDateChanged(calendar);
  }

  private void updateDayView() {
    dayInfoText.setText(
        new SimpleDateFormat("dd MMMM yyyy, EEEE", Locale.getDefault()).format(calendar.getTime()));
    updateEvents();
    updateNotes();
    if (scrollView != null)
      scrollView.post(() -> scrollView.scrollTo(0, 0));
  }

  private void updateEvents() {
    eventsContainer.removeAllViews();
    long dayStart = DiaryDates.startOfDay(calendar.getTimeInMillis());
    // ★ выполненные тоже показываем (секция «Выполненные»)
    List<DiaryEvent> events = storageManager != null
        ? storageManager.getEventsForDateWithCompleted(dayStart)
        : new ArrayList<>();

    if (events.isEmpty()) {
      TextView empty = new TextView(context);
      empty.setText("📭 Нет записей на этот день");
      empty.setTextColor(context.getColor(R.color.text_hint));
      empty.setGravity(Gravity.CENTER);
      empty.setPadding(dp(16), dp(32), dp(16), dp(32));
      eventsContainer.addView(empty);
      return;
    }

    List<DiaryEvent> active = new ArrayList<>();
    List<DiaryEvent> completed = new ArrayList<>();
    for (DiaryEvent e : events)
      (e.isCompleted() ? completed : active).add(e);
    for (DiaryEvent e : active)
      eventsContainer.addView(createEventCard(e));
    if (!completed.isEmpty()) {
      TextView divider = new TextView(context);
      divider.setText("--- Выполненные ---");
      divider.setTextColor(context.getColor(R.color.text_hint));
      divider.setGravity(Gravity.CENTER);
      divider.setPadding(0, dp(16), 0, dp(8));
      eventsContainer.addView(divider);
      for (DiaryEvent e : completed)
        eventsContainer.addView(createEventCard(e));
    }
  }

  private LinearLayout createEventCard(DiaryEvent event) {
    LinearLayout card = new LinearLayout(context);
    card.setOrientation(VERTICAL);
    card.setPadding(dp(12), dp(10), dp(12), dp(10));
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(8));
    bg.setColor(context.getColor(R.color.surface_alt));
    if (event.isImportant())
      bg.setStroke(dp(2), context.getColor(R.color.warning));
    if (event.isCompleted())
      bg.setStroke(dp(1), context.getColor(R.color.success));
    card.setBackground(bg);
    LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,
        LayoutParams.WRAP_CONTENT);
    cardLp.bottomMargin = dp(6);
    card.setLayoutParams(cardLp);

    LinearLayout top = new LinearLayout(context);
    top.setOrientation(HORIZONTAL);
    top.setGravity(Gravity.CENTER_VERTICAL);
    top.setLayoutParams(
        new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

    TextView time = new TextView(context);
    time.setText(event.getDisplayTime());
    time.setTextColor(context.getColor(R.color.accent));
    time.setTextSize(14);
    time.setPadding(0, 0, dp(12), 0);
    top.addView(time);

    TextView title = new TextView(context);
    String t = event.getTitle();
    if (event.isImportant())
      t = "⭐ " + t;
    if (event.isCompleted())
      t = "✓ " + t;
    title.setText(t);
    title.setTextColor(
        context.getColor(event.isCompleted() ? R.color.success : R.color.text_primary));
    title.setTextSize(15);
    title.setMaxLines(2);
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    top.addView(title);

    if (event.isActive()) {
      top.addView(iconButton("✅", R.color.success, v -> {
        if (eventCompleteListener != null)
          eventCompleteListener.onEventComplete(event);
      }));
    }
    top.addView(iconButton("✏️", R.color.accent, v -> {
      if (eventEditListener != null)
        eventEditListener.onEventEdit(event);
    }));
    top.addView(iconButton("🗑️", R.color.danger, v -> {
      if (eventDeleteListener != null)
        eventDeleteListener.onEventDelete(event);
    }));
    card.addView(top);

    // ★ Повтор — отдельной строкой под заголовком, не выталкивает кнопки за экран
    if (event.isRepeating() && event.isActive()) {
      TextView rep = new TextView(context);
      rep.setText("🔄 " + event.getRepeatDisplay()
          + (event.getOccurrenceCount() > 0 ? " #" + (event.getOccurrenceCount() + 1) : ""));
      rep.setTextColor(context.getColor(R.color.warning));
      rep.setTextSize(11);
      rep.setMaxLines(1);
      rep.setEllipsize(android.text.TextUtils.TruncateAt.END);
      rep.setPadding(dp(12), dp(2), 0, 0);
      card.addView(rep);
    }

    if (event.getDescription() != null && !event.getDescription().isEmpty()) {
      TextView desc = new TextView(context);
      desc.setText(event.getDescription());
      desc.setTextColor(context.getColor(R.color.text_secondary));
      desc.setTextSize(12);
      desc.setMaxLines(4);
      desc.setEllipsize(android.text.TextUtils.TruncateAt.END);
      desc.setPadding(dp(12), dp(4), 0, 0);
      card.addView(desc);
    }

    StringBuilder icons = new StringBuilder();
    if (event.isHasSoundReminder())
      icons.append("🔊 ");
    if (event.isHasVisualReminder())
      icons.append("👁️ ");
    if (event.isRepeating() && event.getRepeatEndDate() > 0) {
      icons.append("до ").append(new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
          .format(new java.util.Date(event.getRepeatEndDate())));
    }
    if (icons.length() > 0) {
      TextView row = new TextView(context);
      row.setText(icons.toString().trim());
      row.setTextSize(11);
      row.setTextColor(context.getColor(R.color.text_secondary));
      row.setPadding(dp(12), dp(4), 0, 0);
      card.addView(row);
    }
    return card;
  }

  private TextView iconButton(String text, int colorRes, OnClickListener l) {
    TextView b = new TextView(context);
    b.setText(text);
    b.setTextColor(context.getColor(colorRes));
    b.setTextSize(16);
    b.setPadding(dp(8), 0, dp(8), 0);
    b.setClickable(true);
    b.setFocusable(true);
    b.setOnClickListener(l);
    return b;
  }

  private void updateNotes() {
    notesContainer.removeAllViews();
    String key = DiaryDates.noteKey("day", calendar);
    List<DiaryNote> notes = storageManager != null ? storageManager.getNotes(key) : null;
    if (notes == null || notes.isEmpty()) {
      notesContainer.addView(createAddNoteItem());
    } else {
      notesContainer.addView(notesHeader());
      for (DiaryNote n : notes)
        notesContainer.addView(createNoteItem(n));
    }
  }

  private TextView notesHeader() {
    TextView h = new TextView(context);
    h.setText("📝 Заметки:");
    h.setTextColor(context.getColor(R.color.accent));
    h.setTextSize(14);
    h.setPadding(0, dp(8), 0, dp(4));
    return h;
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
    item.setOnClickListener(v -> {
      if (noteClickListener != null)
        noteClickListener.onNoteClick();
    });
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
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT,
        LayoutParams.WRAP_CONTENT);
    lp.bottomMargin = dp(6);
    item.setLayoutParams(lp);

    item.addView(iconButton("✏️", R.color.accent, v -> showRenameNoteDialog(note)));
    item.addView(iconButton("🗑️", R.color.danger,
        v -> new AlertDialog.Builder(context).setTitle("Удаление заметки")
            .setMessage("Удалить заметку \"" + note.getTitle() + "\"?")
            .setPositiveButton("Удалить", (d, w) -> {
              if (storageManager != null && storageManager.deleteNote(note.getFileName())) {
                Toast.makeText(context, "✅ Заметка удалена", Toast.LENGTH_SHORT).show();
                updateNotes();
              }
            }).setNegativeButton("Отмена", null).show()));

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

    TextView date = new TextView(context);
    date.setText(new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
        .format(new java.util.Date(note.getCreatedAt())));
    date.setTextColor(context.getColor(R.color.text_hint));
    date.setTextSize(11);
    item.addView(date);

    final String noteFile = note.getFileName();
    item.setOnClickListener(v -> {
      if (noteItemClickListener != null)
        noteItemClickListener.onNoteItemClick(noteFile);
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
        }).setNegativeButton("Отмена", null).show();
  }

  private int dp(int v) {
    return Math.round(v * context.getResources().getDisplayMetrics().density);
  }

  public void setOnAddEventListener(OnAddEventListener l) {
    this.addEventListener = l;
  }

  public void setOnNoteClickListener(OnNoteClickListener l) {
    this.noteClickListener = l;
  }

  public void setOnNoteItemClickListener(OnNoteItemClickListener l) {
    this.noteItemClickListener = l;
  }

  public void setOnEventEditListener(OnEventEditListener l) {
    this.eventEditListener = l;
  }

  public void setOnEventDeleteListener(OnEventDeleteListener l) {
    this.eventDeleteListener = l;
  }

  public void setOnEventCompleteListener(OnEventCompleteListener l) {
    this.eventCompleteListener = l;
  }

  public void setOnDateChangedListener(OnDateChangedListener l) {
    this.dateChangedListener = l;
  }
}