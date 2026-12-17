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

import java.util.Calendar;
import java.util.List;

public class YearView extends LinearLayout {

  public interface OnMonthClickListener { void onMonthClick(int year, int month); }
  public interface OnNoteClickListener { void onNoteClick(); }
  public interface OnNoteItemClickListener { void onNoteItemClick(String noteFile); }
  public interface OnDateChangedListener { void onDateChanged(Calendar newDate); }

  private static final String[] SHORT_MONTHS = { "Янв", "Фев", "Мар", "Апр", "Май", "Июн",
      "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек" };

  private final Context context;
  private final Calendar calendar;
  private final DiaryStorageManager storageManager;
  private final MealseLogger log;

  private TextView yearText;
  private GridLayout monthGrid;
  private LinearLayout notesContainer;
  private ScrollView scrollView;

  private OnMonthClickListener monthClickListener;
  private OnNoteClickListener noteClickListener;
  private OnNoteItemClickListener noteItemClickListener;
  private OnDateChangedListener dateChangedListener;

  public YearView(Context context, Calendar calendar, DiaryStorageManager storageManager, MealseLogger log) {
    super(context);
    this.context = context;
    this.calendar = (Calendar) calendar.clone();
    this.storageManager = storageManager;
    this.log = log;
    setOrientation(VERTICAL);
    setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT));
    initViews();
    updateYearView();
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
    header.setPadding(0, 0, 0, dp(20));
    header.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

    Button prev = navButton("◀");
    prev.setOnClickListener(v -> shiftYear(-1));
    Button next = navButton("▶");
    next.setOnClickListener(v -> shiftYear(1));

    yearText = new TextView(context);
    yearText.setTextColor(context.getColor(R.color.text_primary));
    yearText.setTextSize(20);
    yearText.setGravity(Gravity.CENTER);
    yearText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

    header.addView(prev);
    header.addView(yearText);
    header.addView(next);
    content.addView(header);

    monthGrid = new GridLayout(context);
    monthGrid.setColumnCount(3);
    monthGrid.setRowCount(4);
    monthGrid.setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    content.addView(monthGrid);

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

  private void shiftYear(int delta) {
    calendar.add(Calendar.YEAR, delta);
    updateYearView();
    if (log != null) log.log("YearView shift " + delta + " → " + calendar.get(Calendar.YEAR));
    if (dateChangedListener != null) dateChangedListener.onDateChanged(calendar);
  }

  private void updateYearView() {
    final int year = calendar.get(Calendar.YEAR);
    yearText.setText(String.valueOf(year));
    if (log != null) log.log("YearView updated: " + year);
    monthGrid.removeAllViews();

    // ★ Одно чтение: все активные события → счётчики по месяцам года
    int[][] counts = new int[12][2];
    if (storageManager != null) {
      for (DiaryEvent e : storageManager.getAllActiveEvents()) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(e.getDate());
        if (c.get(Calendar.YEAR) == year) {
          int m = c.get(Calendar.MONTH);
          counts[m][0]++;
          if (e.isImportant()) counts[m][1]++;
        }
      }
    }
    for (int m = 0; m < 12; m++) monthGrid.addView(createMonthCard(year, m, counts[m]));
    updateNotes();
    if (scrollView != null) scrollView.post(() -> scrollView.scrollTo(0, 0));
  }

  private LinearLayout createMonthCard(int year, int month, int[] cnt) {
    LinearLayout card = new LinearLayout(context);
    card.setOrientation(VERTICAL);
    card.setGravity(Gravity.CENTER);
    card.setPadding(dp(12), dp(16), dp(12), dp(16));
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(context.getColor(R.color.surface_alt));
    bg.setCornerRadius(dp(12));
    bg.setStroke(dp(1), context.getColor(R.color.accent));
    card.setBackground(bg);
    card.setClickable(true);
    card.setFocusable(true);

    TextView name = new TextView(context);
    name.setText(SHORT_MONTHS[month]);
    name.setTextColor(context.getColor(R.color.text_primary));
    name.setTextSize(16);
    name.setGravity(Gravity.CENTER);
    card.addView(name);

    TextView count = new TextView(context);
    count.setText("📌 " + cnt[0]);
    count.setTextColor(context.getColor(R.color.text_secondary));
    count.setTextSize(12);
    count.setGravity(Gravity.CENTER);
    card.addView(count);

    TextView imp = new TextView(context);
    imp.setText("⭐ " + cnt[1]);
    imp.setTextColor(context.getColor(R.color.warning));
    imp.setTextSize(12);
    imp.setGravity(Gravity.CENTER);
    card.addView(imp);

    GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
    lp.width = 0;
    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
    lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
    lp.setMargins(dp(4), dp(4), dp(4), dp(4));
    card.setLayoutParams(lp);

    card.setOnClickListener(v -> {
      if (monthClickListener != null) monthClickListener.onMonthClick(year, month);
    });
    return card;
  }

  private void updateNotes() {
    notesContainer.removeAllViews();
    String key = DiaryDates.noteKey("year", calendar);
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

  public void setOnMonthClickListener(OnMonthClickListener l) { this.monthClickListener = l; }
  public void setOnNoteClickListener(OnNoteClickListener l) { this.noteClickListener = l; }
  public void setOnNoteItemClickListener(OnNoteItemClickListener l) { this.noteItemClickListener = l; }
  public void setOnDateChangedListener(OnDateChangedListener l) { this.dateChangedListener = l; }
}