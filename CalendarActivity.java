package com.example.aliwir;

import android.Manifest;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Toolbar;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.io.File;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Календарь (перенос из Barsic: CalendarActivity + CalendarFragment без фрагментов). ★ Системная «назад» = шаг назад по истории (месяц + выбранная дата). ★ Выход — только кнопкой ⬅ в тулбаре слева вверху.
 */
public class CalendarActivity extends BaseActivity {

  private static final String TAG = "CalendarActivity";
  private static final int REQ_POST_NOTIFICATIONS = 1101;
  private static final int HISTORY_LIMIT = 100;

  private MealseLogger log;
  private CalendarStorageManager storage;

  private TextView monthYearText, selectedDateText, noEventsText;
  private GridView calendarGrid;
  private RecyclerView eventsRecyclerView;
  private CalendarAdapter calendarAdapter;
  private EventsAdapter eventsAdapter;

  private Calendar currentCalendar;
  private long selectedDate;
  /** История навигации: {месяц (millis), выбранная дата}. */
  private final ArrayDeque<long[]> history = new ArrayDeque<>();
  private BroadcastReceiver updateReceiver;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_calendar);
    log = MealseLogger.get(this, TAG);
    log.log("onCreate");

    Toolbar toolbar = findViewById(R.id.calendar_toolbar);
    setSupportActionBar(toolbar);
    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle("📅 Календарь");
      getSupportActionBar().setDisplayHomeAsUpEnabled(true); // это кнопка ВЫХОДА
    }

    storage = new CalendarStorageManager(this);
    currentCalendar = Calendar.getInstance();
    selectedDate = DiaryDates.startOfDay(System.currentTimeMillis());

    monthYearText = findViewById(R.id.calendarMonthYear);
    selectedDateText = findViewById(R.id.selectedDateText);
    noEventsText = findViewById(R.id.noEventsText);
    calendarGrid = findViewById(R.id.calendarGrid);
    eventsRecyclerView = findViewById(R.id.eventsRecyclerView);
    eventsRecyclerView.setLayoutManager(new LinearLayoutManager(this));
    eventsAdapter = new EventsAdapter(new ArrayList<>(), this::onEventClick, this::onEventDelete);
    eventsRecyclerView.setAdapter(eventsAdapter);

    calendarAdapter = new CalendarAdapter(this, currentCalendar, selectedDate,
        storage.getEventCountsForMonth(currentCalendar.get(Calendar.YEAR),
            currentCalendar.get(Calendar.MONTH)),
        date -> {
          pushHistory();
          selectedDate = date;
          log.log("date selected: " + new Date(date));
          updateEventsForDate();
          calendarAdapter.setSelectedDate(date);
          NotificationHelper.updateLockScreenNotification(this);
        }, date -> showEventDialog(date, null));
    calendarGrid.setAdapter(calendarAdapter);

    setupNavigationButtons();
    NotificationHelper.ensureChannels(this);
    requestNotificationPermission();
    CalendarSync.scheduleAllFutureReminders(this);
    registerUpdateReceiver();
    updateCalendar();
    NotificationHelper.updateLockScreenNotification(this);
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_calendar, menu);
    return true;
  }

  private void setupNavigationButtons() {
    findViewById(R.id.prevMonthButton).setOnClickListener(v -> navigateMonth(-1));
    findViewById(R.id.nextMonthButton).setOnClickListener(v -> navigateMonth(1));
    findViewById(R.id.todayButton).setOnClickListener(v -> {
      pushHistory();
      currentCalendar = Calendar.getInstance();
      selectedDate = DiaryDates.startOfDay(currentCalendar.getTimeInMillis());
      log.log("nav: today");
      updateCalendar();
      NotificationHelper.updateLockScreenNotification(this);
    });
    findViewById(R.id.addEventButton).setOnClickListener(v -> showEventDialog(selectedDate, null));
  }

  private void navigateMonth(int delta) {
    pushHistory();
    currentCalendar.add(Calendar.MONTH, delta);
    selectedDate = shiftSelectedToDisplayedMonth();
    log.log("nav month " + (delta > 0 ? "+" : "") + delta + " → "
        + new SimpleDateFormat("MM.yyyy", Locale.getDefault()).format(currentCalendar.getTime()));
    updateCalendar();
    NotificationHelper.updateLockScreenNotification(this);
  }

  /** ★ Фикс: выбранная дата следует за отображаемым месяцем (день clamp-ится). */
  private long shiftSelectedToDisplayedMonth() {
    Calendar sel = Calendar.getInstance();
    sel.setTimeInMillis(selectedDate);
    if (sel.get(Calendar.YEAR) == currentCalendar.get(Calendar.YEAR)
        && sel.get(Calendar.MONTH) == currentCalendar.get(Calendar.MONTH)) {
      return selectedDate;
    }
    Calendar target = (Calendar) currentCalendar.clone();
    target.set(Calendar.DAY_OF_MONTH, 1);
    int day = Math.min(sel.get(Calendar.DAY_OF_MONTH),
        target.getActualMaximum(Calendar.DAY_OF_MONTH));
    target.set(Calendar.DAY_OF_MONTH, day);
    return DiaryDates.startOfDay(target.getTimeInMillis());
  }

  private void pushHistory() {
    history.push(new long[] { currentCalendar.getTimeInMillis(), selectedDate });
    if (history.size() > HISTORY_LIMIT)
      history.removeLast();
    log.log("history push (size=" + history.size() + ")");
  }

  /** ★ Системная «назад»: шаг назад по истории, НЕ выход. */
  @Override
  public void onBackPressed() {
    if (!history.isEmpty()) {
      long[] s = history.pop();
      currentCalendar.setTimeInMillis(s[0]);
      selectedDate = s[1];
      log.log("back → "
          + new SimpleDateFormat("MM.yyyy", Locale.getDefault()).format(currentCalendar.getTime())
          + ", selected=" + new Date(selectedDate));
      updateCalendar();
      NotificationHelper.updateLockScreenNotification(this);
    } else {
      log.log("back: history empty — stay (exit via toolbar arrow)");
      Toast.makeText(this, "Шагов назад нет. Выход — кнопкой ⬅ вверху слева", Toast.LENGTH_SHORT)
          .show();
    }
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    if (item.getItemId() == android.R.id.home) {
      log.log("exit via toolbar arrow");
      finish();
      return true;
    }
    if (item.getItemId() == R.id.calendar_menu_backup) {
      performBackup();
      return true;
    }
    if (item.getItemId() == R.id.calendar_menu_restore) {
      performRestore();
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  private void performBackup() {
    boolean ok = storage.createBackup();
    toast(ok ? "✅ Бекап создан" : "❌ Ошибка создания бекапа");
    log.log("calendar backup: " + ok);
  }

  private void performRestore() {
    String backup = storage.getLatestBackup();
    if (backup == null) {
      toast("❌ Бекапы не найдены");
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle("Восстановление").setMessage("Восстановить календарь из бекапа?\n\n"
            + new File(backup).getName() + "\n\nТекущие события будут заменены.")
        .setPositiveButton("Восстановить", (d, w) -> {
          for (CalendarEvent e : storage.loadEvents())
            CalendarSync.cancelSoundReminder(this, e.getId()); // гасим старые будильники
          boolean ok = storage.restoreFromBackup(backup);
          toast(ok ? "✅ Бекап восстановлен" : "❌ Ошибка восстановления");
          if (ok) {
            CalendarSync.scheduleAllFutureReminders(this);
            refreshCounts();
            updateEventsForDate();
            NotificationHelper.updateLockScreenNotification(this);
            CalendarSync.sendUpdateBroadcast(this);
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void updateCalendar() {
    Map<Long, Integer> counts = storage.getEventCountsForMonth(currentCalendar.get(Calendar.YEAR),
        currentCalendar.get(Calendar.MONTH));
    calendarAdapter.setCalendar(currentCalendar);
    calendarAdapter.setCounts(counts);
    calendarAdapter.setSelectedDate(selectedDate);
    monthYearText.setText(
        new SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(currentCalendar.getTime()));
    updateEventsForDate();
  }

  private void refreshCounts() {
    calendarAdapter.setCounts(storage.getEventCountsForMonth(currentCalendar.get(Calendar.YEAR),
        currentCalendar.get(Calendar.MONTH)));
  }

  private void updateEventsForDate() {
    List<CalendarEvent> events = storage.getEventsForDate(selectedDate);
    eventsAdapter.updateData(events);
    noEventsText.setVisibility(events.isEmpty() ? View.VISIBLE : View.GONE);
    eventsRecyclerView.setVisibility(events.isEmpty() ? View.GONE : View.VISIBLE);
    selectedDateText.setText("📋 События за "
        + new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date(selectedDate)));
    log.log("events for " + new Date(selectedDate) + ": " + events.size());
  }

  // ==================== ДИАЛОГ СОБЫТИЯ (добавление/редактирование) ====================

  private void showEventDialog(final long date, final CalendarEvent existing) {
    View v = getLayoutInflater().inflate(R.layout.dialog_add_event, null);
    final EditText titleInput = v.findViewById(R.id.eventTitleInput);
    final EditText hourInput = v.findViewById(R.id.eventHourInput);
    final EditText minuteInput = v.findViewById(R.id.eventMinuteInput);
    final EditText descriptionInput = v.findViewById(R.id.eventDescriptionInput);
    final CheckBox soundCheck = v.findViewById(R.id.soundReminderCheckBox);
    final View soundOptions = v.findViewById(R.id.soundReminderOptions);
    final EditText soundTimeInput = v.findViewById(R.id.soundReminderTimeInput);
    final Spinner soundSpinner = v.findViewById(R.id.soundReminderSpinner);
    final CheckBox visualCheck = v.findViewById(R.id.visualReminderCheckBox);

    clampInput(hourInput, 0, 23);
    clampInput(minuteInput, 0, 59);
    clampInput(soundTimeInput, 1, 60);
    soundCheck.setOnCheckedChangeListener(
        (b, checked) -> soundOptions.setVisibility(checked ? View.VISIBLE : View.GONE));

    final String[] sounds = { "По умолчанию", "Мелодия 1", "Мелодия 2", "Мелодия 3", "Без звука" };
    ArrayAdapter<String> soundAdapter = new ArrayAdapter<>(this,
        android.R.layout.simple_spinner_item, sounds);
    soundAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    soundSpinner.setAdapter(soundAdapter);

    Calendar now = Calendar.getInstance();
    hourInput.setText(String.format(Locale.getDefault(), "%02d", now.get(Calendar.HOUR_OF_DAY)));
    minuteInput.setText(String.format(Locale.getDefault(), "%02d", now.get(Calendar.MINUTE)));
    soundTimeInput.setText("15");
    soundOptions.setVisibility(View.GONE);

    if (existing != null) {
      titleInput.setText(existing.getTitle());
      String[] tp = existing.getTime().split(":");
      if (tp.length == 2) {
        hourInput.setText(tp[0]);
        minuteInput.setText(tp[1]);
      }
      descriptionInput.setText(existing.getDescription());
      soundCheck.setChecked(existing.isHasSoundReminder());
      visualCheck.setChecked(existing.isHasVisualReminder());
      if (existing.getSoundReminderSound() != null) {
        for (int i = 0; i < sounds.length; i++) {
          if (sounds[i].equals(existing.getSoundReminderSound())) {
            soundSpinner.setSelection(i);
            break;
          }
        }
      }
      if (existing.isHasSoundReminder()) {
        // ★ Фикс: diff от полного времени события, а не от начала дня
        long diff = CalendarSync.eventTimestamp(existing) - existing.getSoundReminderTime();
        int minutes = (int) (diff / (60 * 1000));
        soundTimeInput.setText(minutes > 0 && minutes <= 60 ? String.valueOf(minutes) : "15");
        soundOptions.setVisibility(View.VISIBLE);
      }
    }

    String title = (existing == null ? "Добавить событие\n" : "Редактировать событие\n")
        + new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date(date));

    new AlertDialog.Builder(this).setTitle(title).setView(v)
        .setPositiveButton("Сохранить", (d, w) -> {
          String t = titleInput.getText().toString().trim();
          if (t.isEmpty()) {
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

          CalendarEvent event = existing != null ? existing : new CalendarEvent();
          event.setDate(date);
          event.setTime(time);
          event.setTitle(t);
          event.setDescription(descriptionInput.getText().toString().trim());
          if (existing == null)
            event.setSource("calendar");

          if (soundCheck.isChecked()) {
            event.setHasSoundReminder(true);
            int mr;
            try {
              mr = Integer.parseInt(soundTimeInput.getText().toString());
              mr = Math.max(1, Math.min(60, mr));
            } catch (NumberFormatException e) {
              mr = 15;
            }
            Calendar ec = Calendar.getInstance();
            ec.setTimeInMillis(date);
            ec.set(Calendar.HOUR_OF_DAY, hour);
            ec.set(Calendar.MINUTE, minute);
            ec.set(Calendar.SECOND, 0);
            ec.set(Calendar.MILLISECOND, 0);
            event.setSoundReminderTime(ec.getTimeInMillis() - mr * 60L * 1000);
            event.setSoundReminderSound(soundSpinner.getSelectedItem().toString());
          } else {
            event.setHasSoundReminder(false);
          }
          event.setHasVisualReminder(visualCheck.isChecked());

          if (storage.saveEvent(event)) {
            log.log((existing == null ? "event added: " : "event updated: ") + event.getTitle());
            toast(existing == null ? "✅ Событие добавлено" : "✅ Событие обновлено");
            CalendarSync.cancelSoundReminder(this, event.getId());
            if (event.isHasSoundReminder())
              CalendarSync.scheduleSoundReminder(this, event);
            refreshCounts();
            updateEventsForDate();
            NotificationHelper.updateLockScreenNotification(this);
            CalendarSync.sendUpdateBroadcast(this);
          } else {
            toast("❌ Ошибка сохранения");
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void clampInput(final EditText et, final int min, final int max) {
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

  // ==================== ПРОСМОТР / УДАЛЕНИЕ ====================

  private void onEventClick(int position) {
    List<CalendarEvent> events = eventsAdapter.getEvents();
    if (position >= events.size())
      return;
    CalendarEvent e = events.get(position);
    log.log("event clicked: " + e.getTitle());
    String details = "📅 Дата: " + e.getDisplayDate() + "\n⏰ Время: " + e.getDisplayTime()
        + "\n📝 Заголовок: " + e.getTitle() + "\n📄 Описание: "
        + (e.getDescription() == null || e.getDescription().isEmpty() ? "—" : e.getDescription())
        + "\n🔊 Звуковое напоминание: " + (e.isHasSoundReminder() ? "Включено" : "Выключено")
        + "\n👁️ Визуальное напоминание: " + (e.isHasVisualReminder() ? "Включено" : "Выключено")
        + "\n📌 Источник: " + ("diary".equals(e.getSource()) ? "Ежедневник" : "Календарь");
    if (e.isHasSoundReminder()) {
      details += "\n⏰ Звук в: " + new SimpleDateFormat("HH:mm", Locale.getDefault())
          .format(new Date(e.getSoundReminderTime()));
    }
    new AlertDialog.Builder(this).setTitle("📋 Детали события").setMessage(details)
        .setPositiveButton("✏️ Редактировать", (d, w) -> showEventDialog(e.getDate(), e))
        .setNeutralButton("🗑️ Удалить", (d, w) -> confirmDelete(e))
        .setNegativeButton("Закрыть", null).show();
  }

  private void onEventDelete(int position) {
    List<CalendarEvent> events = eventsAdapter.getEvents();
    if (position < events.size())
      confirmDelete(events.get(position));
  }

  private void confirmDelete(CalendarEvent e) {
    new AlertDialog.Builder(this).setTitle("Удаление")
        .setMessage("Удалить событие \"" + e.getTitle() + "\"?")
        .setPositiveButton("Удалить", (d, w) -> {
          if (storage.deleteEvent(e.getId())) {
            log.log("event deleted: " + e.getTitle());
            toast("✅ Событие удалено");
            CalendarSync.cancelSoundReminder(this, e.getId());
            refreshCounts();
            updateEventsForDate();
            NotificationHelper.updateLockScreenNotification(this);
            CalendarSync.sendUpdateBroadcast(this);
          }
        }).setNegativeButton("Отмена", null).show();
  }

  // ==================== ОБНОВЛЕНИЯ / ЖИЗНЕННЫЙ ЦИКЛ ====================

  private void registerUpdateReceiver() {
    updateReceiver = new BroadcastReceiver() {
      @Override
      public void onReceive(Context context, Intent intent) {
        if (intent != null && CalendarSync.ACTION_UPDATE.equals(intent.getAction())) {
          log.log("UPDATE broadcast received → refresh");
          refreshCounts();
          updateEventsForDate();
          NotificationHelper.updateLockScreenNotification(CalendarActivity.this);
        }
      }
    };
    IntentFilter filter = new IntentFilter(CalendarSync.ACTION_UPDATE);
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        registerReceiver(updateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
      } else {
        registerReceiver(updateReceiver, filter);
      }
      log.log("update receiver registered");
    } catch (Exception e) {
      log.logError("register update receiver", e);
    }
  }

  private void requestNotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)
      return;
    String perm = Manifest.permission.POST_NOTIFICATIONS;
    if (checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED)
      return;
    PermissionHelper.Action a = PermissionHelper.plan(this, perm);
    if (a == PermissionHelper.Action.REQUEST) {
      log.log("requesting POST_NOTIFICATIONS");
      PermissionHelper.markAsked(this, perm);
      requestPermissions(new String[] { perm }, REQ_POST_NOTIFICATIONS);
    } else {
      // Системный диалог больше не появится — ведём прямо в настройки
      Toast.makeText(this, "Уведомления запрещены навсегда — включите на открывшейся странице",
          Toast.LENGTH_LONG).show();
      if (a == PermissionHelper.Action.OPEN_NOTIFICATION_SETTINGS)
        PermissionHelper.openNotificationSettings(this);
      else
        PermissionHelper.openAppSettings(this);
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    log.log("onResume → sync diary");
    CalendarSync.syncDiaryToCalendar(this);
    refreshCounts();
    updateEventsForDate();
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    try {
      if (updateReceiver != null)
        unregisterReceiver(updateReceiver);
    } catch (Exception ignored) {
    }
    if (storage != null)
      storage.close();
    log.log("onDestroy");
  }

  private void toast(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }
}