package com.example.aliwir;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Toolbar;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Экран добавления/редактирования записи ежедневника (перенос на BaseActivity). */
public class DiaryAddEventActivity extends BaseActivity {

  private static final String TAG = "DiaryAddEventActivity";
  private static final String[] REPEAT_TYPES = { "none", "daily", "weekly", "weekdays", "monthly",
      "quarter", "halfyear", "yearly" }; // ★ workdays → weekdays (индекс 5 прежний)
  private static final int IDX_WEEKDAYS = 3;
  private static final String[] WEEKDAY_NAMES = { "Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс" };

  private MealseLogger log;
  private DiaryStorageManager storageManager;

  private EditText titleInput, hourInput, minuteInput, descriptionInput, soundReminderTimeInput;
  private CheckBox soundReminderCheckBox, visualReminderCheckBox, importantCheckBox;
  private View soundReminderOptions;
  private Spinner soundReminderSpinner, repeatSpinner;
  private TextView dateDisplayText;

  private long selectedDate;
  private String editingEventId;
  private Calendar currentCalendar;

  private boolean[] weekdaysChecked = { true, true, true, true, true, false, false }; // по умолчанию Пн–Пт
  private TextView weekdaysRow;
  private int lastRepeatPos = 0; // чтобы диалог не открывался сам при загрузке на редактирование

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_diary_add_event);
    log = MealseLogger.get(this, TAG);
    log.log("onCreate");

    Toolbar toolbar = findViewById(R.id.diary_add_toolbar);
    setSupportActionBar(toolbar);
    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle("✏️ Новая запись");
      getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    storageManager = new DiaryStorageManager(this);
    selectedDate = getIntent().getLongExtra("date", System.currentTimeMillis());
    editingEventId = getIntent().getStringExtra("event_id");
    currentCalendar = Calendar.getInstance();
    currentCalendar.setTimeInMillis(selectedDate);

    initViews();
    setupInputFilters();
    if (editingEventId != null) {
      loadEventForEditing(editingEventId);
      if (getSupportActionBar() != null)
        getSupportActionBar().setTitle("✏️ Редактирование");
    }
    updateDateDisplay();
    setupDateNavigation();
    log.log("date=" + currentCalendar.getTime() + ", editing=" + editingEventId);
  }

  private void initViews() {
    titleInput = findViewById(R.id.diary_add_title);
    hourInput = findViewById(R.id.diary_add_hour);
    minuteInput = findViewById(R.id.diary_add_minute);
    descriptionInput = findViewById(R.id.diary_add_description);
    soundReminderCheckBox = findViewById(R.id.diary_add_sound_reminder);
    soundReminderOptions = findViewById(R.id.diary_add_sound_options);
    soundReminderTimeInput = findViewById(R.id.diary_add_sound_time);
    soundReminderSpinner = findViewById(R.id.diary_add_sound_spinner);
    visualReminderCheckBox = findViewById(R.id.diary_add_visual_reminder);
    importantCheckBox = findViewById(R.id.diary_add_important);
    repeatSpinner = findViewById(R.id.diary_add_repeat);
    dateDisplayText = findViewById(R.id.diary_add_date_display);

    String[] repeatOptions = { "Нет", "Ежедневно", "Еженедельно", "Дни недели…", "Ежемесячно",
        "Квартал (3 месяца)", "Полугодие (6 месяцев)", "Ежегодно" }; // ★
    ArrayAdapter<String> ra = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
        repeatOptions);
    ra.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    repeatSpinner.setAdapter(ra);

    // ★ Дни недели: строка под спиннером + диалог при выборе типа
    weekdaysRow = findViewById(R.id.diary_add_weekdays_row);
    if (weekdaysRow != null)
      weekdaysRow.setOnClickListener(v -> showWeekdaysDialog());
    repeatSpinner
        .setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position,
              long id) {
            boolean wd = position == IDX_WEEKDAYS;
            if (weekdaysRow != null)
              weekdaysRow.setVisibility(wd ? View.VISIBLE : View.GONE);
            if (wd) {
              updateWeekdaysRow();
              if (position != lastRepeatPos)
                showWeekdaysDialog();
            }
            lastRepeatPos = position;
          }

          @Override
          public void onNothingSelected(android.widget.AdapterView<?> parent) {
          }
        });
    updateWeekdaysRow();

    String[] sounds = { "По умолчанию", "Мелодия 1", "Мелодия 2", "Мелодия 3", "Без звука" };
    ArrayAdapter<String> sa = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
        sounds);
    sa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    soundReminderSpinner.setAdapter(sa);

    soundReminderCheckBox.setOnCheckedChangeListener(
        (b, checked) -> soundReminderOptions.setVisibility(checked ? View.VISIBLE : View.GONE));

    Calendar now = Calendar.getInstance();
    hourInput.setText(String.format(Locale.getDefault(), "%02d", now.get(Calendar.HOUR_OF_DAY)));
    minuteInput.setText(String.format(Locale.getDefault(), "%02d", now.get(Calendar.MINUTE)));
    soundReminderTimeInput.setText("15");
    soundReminderOptions.setVisibility(View.GONE);

    View save = findViewById(R.id.diary_add_save);
    save.setOnClickListener(v -> saveEvent());
  }

  private void setupDateNavigation() {
    Button prev = findViewById(R.id.diary_add_prev_date);
    Button next = findViewById(R.id.diary_add_next_date);
    prev.setOnClickListener(v -> {
      currentCalendar.add(Calendar.DAY_OF_MONTH, -1);
      updateDateDisplay();
      log.log("date nav -1 → " + currentCalendar.getTime());
    });
    next.setOnClickListener(v -> {
      currentCalendar.add(Calendar.DAY_OF_MONTH, 1);
      updateDateDisplay();
      log.log("date nav +1 → " + currentCalendar.getTime());
    });
    dateDisplayText.setOnClickListener(v -> {
      DatePickerDialog dlg = new DatePickerDialog(this, (view, y, m, d) -> {
        currentCalendar.set(y, m, d);
        updateDateDisplay();
        log.log("date picked → " + currentCalendar.getTime());
      }, currentCalendar.get(Calendar.YEAR), currentCalendar.get(Calendar.MONTH),
          currentCalendar.get(Calendar.DAY_OF_MONTH));
      dlg.show();
    });
  }

  private void updateDateDisplay() {
    String dateStr = new SimpleDateFormat("dd.MM.yyyy (EEEE)", Locale.getDefault())
        .format(currentCalendar.getTime());
    dateDisplayText.setText("📅 " + dateStr + " ▼");
    dateDisplayText.setTextColor(getColor(R.color.accent));
  }

  private void setupInputFilters() {
    clamp(hourInput, 0, 23);
    clamp(minuteInput, 0, 59);
    clamp(soundReminderTimeInput, 1, 60);
  }

  private void clamp(final EditText et, final int min, final int max) {
    et.setFilters(new InputFilter[] { new InputFilter.LengthFilter(2) });
    et.addTextChangedListener(new TextWatcher() {
      private boolean updating = false;

      @Override
      public void beforeTextChanged(CharSequence s, int a, int b, int c) {
      }

      @Override
      public void onTextChanged(CharSequence s, int a, int b, int c) {
      }

      @Override
      public void afterTextChanged(android.text.Editable s) {
        if (updating || s.length() == 0)
          return;
        try {
          int value = Integer.parseInt(s.toString());
          int clamped = Math.max(min, Math.min(max, value));
          if (clamped != value) {
            updating = true;
            s.replace(0, s.length(), String.valueOf(clamped));
            et.setSelection(s.length());
            updating = false;
          }
        } catch (NumberFormatException e) {
          s.clear();
        }
      }
    });
  }

  private void loadEventForEditing(String eventId) {
    DiaryEvent event = storageManager.getEventById(eventId);
    if (event == null) {
      toast("Событие не найдено");
      finish();
      return;
    }
    currentCalendar.setTimeInMillis(event.getDate());
    titleInput.setText(event.getTitle());
    String[] tp = event.getTime().split(":");
    if (tp.length == 2) {
      hourInput.setText(tp[0]);
      minuteInput.setText(tp[1]);
    }
    descriptionInput.setText(event.getDescription());
    soundReminderCheckBox.setChecked(event.isHasSoundReminder());
    visualReminderCheckBox.setChecked(event.isHasVisualReminder());
    importantCheckBox.setChecked(event.isImportant());
    if (event.isHasSoundReminder()) {
      soundReminderOptions.setVisibility(View.VISIBLE);
      long diff = CalendarSync.eventTimestamp(CalendarSync.fromDiary(event))
          - event.getSoundReminderTime();
      int minutes = (int) (diff / (60 * 1000));
      soundReminderTimeInput.setText(minutes > 0 && minutes <= 60 ? String.valueOf(minutes) : "15");
    }
    // ★ Повтор: legacy "workdays" → "Дни недели" с Пн–Пт (конвертируется при сохранении)
    String rt = event.getRepeatType();
    if ("workdays".equals(rt)) {
      weekdaysChecked = new boolean[] { true, true, true, true, true, false, false };
      rt = "weekdays";
    } else if ("weekdays".equals(rt)) {
      weekdaysChecked = event.getWeekdaysChecked();
    }
    for (int i = 0; i < REPEAT_TYPES.length; i++) {
      if (REPEAT_TYPES[i].equals(rt)) {
        repeatSpinner.setSelection(i);
        lastRepeatPos = i; // не открывать диалог автоматически
        break;
      }
    }
    if (weekdaysRow != null)
      weekdaysRow.setVisibility("weekdays".equals(rt) ? View.VISIBLE : View.GONE);
    updateWeekdaysRow();
    log.log("editing loaded: " + event.getTitle());
  }

  private boolean hasUnsavedChanges() {
    String t = titleInput.getText().toString().trim();
    String d = descriptionInput.getText().toString().trim();
    return !t.isEmpty() || !d.isEmpty();
  }

  private void showUnsavedChangesDialog() {
    new AlertDialog.Builder(this).setTitle("Несохранённые изменения")
        .setMessage("Сохранить изменения перед выходом?")
        .setPositiveButton("Сохранить", (d, w) -> saveEvent())
        .setNegativeButton("Не сохранять", (d, w) -> finish()).setNeutralButton("Отмена", null)
        .show();
  }

  private void saveEvent() {
    String title = titleInput.getText().toString().trim();
    if (title.isEmpty()) {
      toast("Введите заголовок");
      return;
    }
    String hs = hourInput.getText().toString().trim();
    String ms = minuteInput.getText().toString().trim();
    if (hs.isEmpty() || ms.isEmpty()) {
      toast("Введите время");
      return;
    }
    int hour = Math.min(23, Integer.parseInt(hs));
    int minute = Math.min(59, Integer.parseInt(ms));
    String time = String.format(Locale.getDefault(), "%02d:%02d", hour, minute);

    DiaryEvent event = editingEventId != null ? storageManager.getEventById(editingEventId)
        : new DiaryEvent();
    if (event == null) {
      toast("Ошибка загрузки события");
      return;
    }

    // ★ Редактирование выполненной записи возвращает её в активные
    if (event.isCompleted()) {
      event.setStatus("active");
    }

    event.setDate(DiaryDates.startOfDay(currentCalendar.getTimeInMillis()));
    event.setTitle(title);
    event.setTime(time);
    event.setDescription(descriptionInput.getText().toString().trim());
    event.setImportant(importantCheckBox.isChecked());

    if (soundReminderCheckBox.isChecked()) {
      event.setHasSoundReminder(true);
      int mr;
      try {
        mr = Integer.parseInt(soundReminderTimeInput.getText().toString());
        mr = Math.max(1, Math.min(60, mr));
      } catch (NumberFormatException e) {
        mr = 15;
      }
      Calendar ec = Calendar.getInstance();
      ec.setTimeInMillis(event.getDate());
      ec.set(Calendar.HOUR_OF_DAY, hour);
      ec.set(Calendar.MINUTE, minute);
      ec.set(Calendar.SECOND, 0);
      ec.set(Calendar.MILLISECOND, 0);
      event.setSoundReminderTime(ec.getTimeInMillis() - mr * 60L * 1000);
      event.setSoundReminderSound(soundReminderSpinner.getSelectedItem().toString());
    } else {
      event.setHasSoundReminder(false);
    }
    event.setHasVisualReminder(visualReminderCheckBox.isChecked());
    event.setRepeatType(REPEAT_TYPES[repeatSpinner.getSelectedItemPosition()]);
    // ★ Дни недели: сохраняем выбор; для остальных типов очищаем
    if ("weekdays".equals(event.getRepeatType())) {
      event.setRepeatWeekdays(weekdaysToCsv());
    } else {
      event.setRepeatWeekdays(null);
    }
    if (editingEventId != null)
      event.setUpdatedAt(System.currentTimeMillis());

    if (storageManager.saveEvent(event)) {
      log.log("saved: " + event.getTitle() + " on " + event.getDisplayDate() + ", repeat="
          + event.getRepeatType());
      toast("✅ Запись сохранена");
      CalendarSync.cancelSoundReminder(this, event.getId());
      if (event.isHasSoundReminder()) {
        CalendarSync.scheduleSoundReminder(this, CalendarSync.fromDiary(event));
      }
      CalendarSync.syncDiaryToCalendar(this); // календарь + уведомление + broadcast
      Intent result = new Intent();
      result.putExtra("event_id", event.getId());
      setResult(RESULT_OK, result);
      finish();
    } else {
      toast("❌ Ошибка сохранения");
    }
  }

  // ============================================================
  // ★ Выбор дней недели
  // ============================================================

  private void showWeekdaysDialog() {
    final boolean[] tmp = weekdaysChecked.clone();
    new AlertDialog.Builder(this).setTitle("Дни недели")
        .setMultiChoiceItems(WEEKDAY_NAMES, tmp, (d, which, isChecked) -> tmp[which] = isChecked)
        .setPositiveButton("ОК", (d, w) -> {
          boolean any = false;
          for (boolean b : tmp)
            if (b) {
              any = true;
              break;
            }
          if (!any) {
            toast("Выберите хотя бы один день");
            return;
          } // прежний выбор сохраняется
          weekdaysChecked = tmp;
          updateWeekdaysRow();
        }).setNegativeButton("Отмена", null).show();
  }

  private void updateWeekdaysRow() {
    if (weekdaysRow == null)
      return;
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < 7; i++)
      if (weekdaysChecked[i]) {
        if (sb.length() > 0)
          sb.append(", ");
        sb.append(WEEKDAY_NAMES[i]);
      }
    weekdaysRow.setText("🗓 Дни: " + (sb.length() > 0 ? sb.toString() : "—") + " ✎");
  }

  private String weekdaysToCsv() {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < 7; i++)
      if (weekdaysChecked[i]) {
        if (sb.length() > 0)
          sb.append(',');
        sb.append(i + 1);
      }
    return sb.toString();
  }

  /** «Назад» здесь = шаг назад в ежедневник (с защитой несохранённых изменений). */
  @Override
  public void onBackPressed() {
    if (hasUnsavedChanges()) {
      showUnsavedChangesDialog();
    } else {
      log.log("back → diary");
      finish();
    }
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    if (item.getItemId() == android.R.id.home) {
      onBackPressed();
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    if (storageManager != null)
      storageManager.close();
    log.log("onDestroy");
  }

  private void toast(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }
}