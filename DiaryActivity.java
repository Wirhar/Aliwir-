package com.example.aliwir;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.PopupMenu;
import android.widget.Toast;
import android.widget.Toolbar;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Ежедневник (перенос из Barsic). ★ Системная «назад» = шаг назад по истории (вид + дата). Выход — стрелкой тулбара слева вверху. ★ Дата, выбранная стрелками внутри вида, синхронизируется с активностью (OnDateChangedListener).
 */
public class DiaryActivity extends BaseActivity {

  private static final String TAG = "DiaryActivity";
  private static final int REQUEST_ADD_EVENT = 1001;
  private static final int REQUEST_EDIT_NOTE = 1002;
  private static final int REQ_POST_NOTIFICATIONS = 1102;
  private static final int HISTORY_LIMIT = 100;

  private enum ViewMode {
    YEAR, MONTH, WEEK, DAY
  }

  private static final class NavState {
    final ViewMode mode;
    final long date;

    NavState(ViewMode mode, long date) {
      this.mode = mode;
      this.date = date;
    }
  }

  private MealseLogger log;
  private DiaryStorageManager storageManager;

  private View btnYear, btnMonth, btnWeek, btnDay, btnMenu;
  private View selectedNavButton;
  private ViewMode currentMode = ViewMode.MONTH;
  private Calendar currentCalendar;
  private FrameLayout contentContainer;

  private final ArrayDeque<NavState> history = new ArrayDeque<>();

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_diary);
    log = MealseLogger.get(this, TAG);
    log.log("onCreate");

    Toolbar toolbar = findViewById(R.id.diary_toolbar);
    setSupportActionBar(toolbar);
    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle("📔 Ежедневник");
      getSupportActionBar().setDisplayHomeAsUpEnabled(true); // кнопка ВЫХОДА слева вверху
    }

    storageManager = new DiaryStorageManager(this);
    storageManager.processPendingRepeatingEvents();
    CalendarSync.syncDiaryToCalendar(this);

    currentCalendar = DiaryDates.dayCal(Calendar.getInstance());
    contentContainer = findViewById(R.id.diaryContentContainer);
    initNavButtons();
    NotificationHelper.ensureChannels(this);
    requestNotificationPermission();
    openEventFromWidget(getIntent());
    openEventFromWidget(getIntent());

    contentContainer.post(() -> {
      applyView(ViewMode.MONTH);
      highlightNavButton(btnMonth);
      log.log("initial view: MONTH");
    });
  }

  private void initNavButtons() {
    btnMenu = findViewById(R.id.navBtnMenu);
    btnYear = findViewById(R.id.navBtnYear);
    btnMonth = findViewById(R.id.navBtnMonth);
    btnWeek = findViewById(R.id.navBtnWeek);
    btnDay = findViewById(R.id.navBtnDay);
    if (btnMenu != null)
      btnMenu.setOnClickListener(v -> showBackupMenu());
    if (btnYear != null)
      btnYear.setOnClickListener(v -> navigateTo(ViewMode.YEAR));
    if (btnMonth != null)
      btnMonth.setOnClickListener(v -> navigateTo(ViewMode.MONTH));
    if (btnWeek != null)
      btnWeek.setOnClickListener(v -> navigateTo(ViewMode.WEEK));
    if (btnDay != null)
      btnDay.setOnClickListener(v -> navigateTo(ViewMode.DAY));
  }

  // ==================== НАВИГАЦИЯ + ИСТОРИЯ ====================

  private void pushHistory() {
    history.push(new NavState(currentMode, currentCalendar.getTimeInMillis()));
    if (history.size() > HISTORY_LIMIT)
      history.removeLast();
    log.log("history push: " + currentMode + " @ " + fmt(currentCalendar.getTimeInMillis())
        + " (size=" + history.size() + ")");
  }

  private void navigateTo(ViewMode mode) {
    if (currentMode == mode)
      return;
    pushHistory();
    currentMode = mode;
    applyView(mode);
    highlightNavButton(buttonFor(mode));
    log.log("nav → " + mode);
  }

  /** Создаёт вид БЕЗ записи в историю (используется и при восстановлении назад). */
  private void applyView(ViewMode mode) {
    if (contentContainer == null)
      return;
    contentContainer.removeAllViews();
    switch (mode) {
      case YEAR:
        switchToYearView();
        break;
      case MONTH:
        switchToMonthView();
        break;
      case WEEK:
        switchToWeekView();
        break;
      case DAY:
        switchToDayView();
        break;
    }
  }

  private View buttonFor(ViewMode mode) {
    switch (mode) {
      case YEAR:
        return btnYear;
      case MONTH:
        return btnMonth;
      case WEEK:
        return btnWeek;
      case DAY:
        return btnDay;
      default:
        return null;
    }
  }

  /** ★ Системная «назад»: шаг назад (вид + дата), НЕ выход. */
  @Override
  public void onBackPressed() {
    if (!history.isEmpty()) {
      NavState s = history.pop();
      currentMode = s.mode;
      currentCalendar.setTimeInMillis(s.date);
      log.log("back → " + s.mode + " @ " + fmt(s.date));
      applyView(currentMode);
      highlightNavButton(buttonFor(currentMode));
    } else {
      log.log("back: history empty — stay (exit via toolbar arrow)");
      Toast.makeText(this, "Шагов назад нет. Выход — кнопкой ⬅ вверху слева", Toast.LENGTH_SHORT)
          .show();
    }
  }

  /** Колбэк из видов: пользователь сдвинул дату стрелками ◀▶ внутри вида. */
  private void onInnerDateChanged(Calendar newDate) {
    pushHistory(); // старое состояние (до сдвига)
    currentCalendar = DiaryDates.dayCal(newDate);
    log.log("inner date changed → " + fmt(currentCalendar.getTimeInMillis()));
  }

  private void highlightNavButton(View button) {
    if (selectedNavButton instanceof Button) {
      ((Button) selectedNavButton).setTextColor(getColor(R.color.text_primary));
    }
    selectedNavButton = button;
    if (button instanceof Button) {
      ((Button) button).setTextColor(getColor(R.color.accent));
    }
  }

  // ==================== ВИДЫ ====================

  private void switchToYearView() {
    YearView v = new YearView(this, currentCalendar, storageManager, log);
    v.setOnDateChangedListener(this::onInnerDateChanged);
    v.setOnMonthClickListener((year, month) -> {
      pushHistory();
      currentCalendar.set(year, month, 1);
      currentCalendar = DiaryDates.dayCal(currentCalendar);
      currentMode = ViewMode.MONTH;
      applyView(ViewMode.MONTH);
      highlightNavButton(btnMonth);
      log.log("year→month: " + year + "-" + (month + 1));
    });
    v.setOnNoteClickListener(
        () -> openNoteEditor(null, DiaryDates.noteKey("year", currentCalendar)));
    v.setOnNoteItemClickListener(
        f -> openNoteEditor(f, DiaryDates.noteKey("year", currentCalendar)));
    contentContainer.addView(v);
    log.log("view: YEAR");
  }

  private void switchToMonthView() {
    MonthView v = new MonthView(this, currentCalendar, storageManager, log);
    v.setOnDateChangedListener(this::onInnerDateChanged);
    v.setOnDayClickListener((year, month, day) -> {
      pushHistory();
      currentCalendar.set(year, month, day);
      currentCalendar = DiaryDates.dayCal(currentCalendar);
      currentMode = ViewMode.DAY;
      applyView(ViewMode.DAY);
      highlightNavButton(btnDay);
      log.log("month→day: " + fmt(currentCalendar.getTimeInMillis()));
    });
    v.setOnNoteClickListener(
        () -> openNoteEditor(null, DiaryDates.noteKey("month", currentCalendar)));
    v.setOnNoteItemClickListener(
        f -> openNoteEditor(f, DiaryDates.noteKey("month", currentCalendar)));
    contentContainer.addView(v);
    log.log("view: MONTH");
  }

  private void switchToWeekView() {
    WeekView v = new WeekView(this, currentCalendar, storageManager, log);
    v.setOnDateChangedListener(this::onInnerDateChanged);
    v.setOnDayClickListener((year, month, day) -> {
      pushHistory();
      currentCalendar.set(year, month, day);
      currentCalendar = DiaryDates.dayCal(currentCalendar);
      currentMode = ViewMode.DAY;
      applyView(ViewMode.DAY);
      highlightNavButton(btnDay);
      log.log("week→day: " + fmt(currentCalendar.getTimeInMillis()));
    });
    v.setOnNoteClickListener(
        () -> openNoteEditor(null, DiaryDates.noteKey("week", currentCalendar)));
    v.setOnNoteItemClickListener(
        f -> openNoteEditor(f, DiaryDates.noteKey("week", currentCalendar)));
    contentContainer.addView(v);
    log.log("view: WEEK");
  }

  private void switchToDayView() {
    DayView v = new DayView(this, currentCalendar, storageManager, log);
    v.setOnDateChangedListener(this::onInnerDateChanged);
    v.setOnAddEventListener(() -> {
      Intent i = new Intent(this, DiaryAddEventActivity.class);
      i.putExtra("date", DiaryDates.startOfDay(currentCalendar.getTimeInMillis()));
      startActivityForResult(i, REQUEST_ADD_EVENT);
    });
    v.setOnNoteClickListener(
        () -> openNoteEditor(null, DiaryDates.noteKey("day", currentCalendar)));
    v.setOnNoteItemClickListener(
        f -> openNoteEditor(f, DiaryDates.noteKey("day", currentCalendar)));
    v.setOnEventEditListener(event -> {
      Intent i = new Intent(this, DiaryAddEventActivity.class);
      i.putExtra("event_id", event.getId());
      i.putExtra("date", event.getDate());
      startActivityForResult(i, REQUEST_ADD_EVENT);
    });
    v.setOnEventDeleteListener(this::deleteEvent);
    v.setOnEventCompleteListener(this::completeEvent);
    contentContainer.addView(v);
    log.log("view: DAY");
  }

  // ==================== СОБЫТИЯ ====================

  /** Тап по задаче в виджете: открыть именно эту задачу. */
  private void openEventFromWidget(Intent from) {
    if (from == null)
      return;
    String openId = from.getStringExtra("open_event_id");
    if (openId == null || openId.isEmpty())
      return;
    try {
      DiaryEvent e = storageManager.getEventById(openId);
      if (e == null) {
        toast("Задача не найдена");
        return;
      }
      Intent i = new Intent(this, DiaryAddEventActivity.class);
      i.putExtra("event_id", e.getId());
      i.putExtra("date", e.getDate());
      startActivityForResult(i, REQUEST_ADD_EVENT);
    } catch (Throwable t) {
      log.logError("openEventFromWidget", t);
    }
  }

  private void deleteEvent(DiaryEvent event) {
    new AlertDialog.Builder(this).setTitle("Удаление")
        .setMessage("Удалить событие \"" + event.getTitle() + "\"?")
        .setPositiveButton("Удалить", (d, w) -> {
          if (storageManager.deleteEvent(event.getId())) {
            log.log("event deleted: " + event.getTitle());
            toast("✅ Событие удалено");
            CalendarSync.cancelSoundReminder(this, event.getId());
            CalendarSync.syncDiaryToCalendar(this);
            applyView(currentMode);
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void completeEvent(DiaryEvent event) {
    String repeatInfo = event.isRepeating()
        ? "\n\n🔄 " + event.getRepeatDisplay() + " (выполнено " + (event.getOccurrenceCount() + 1)
            + " раз)"
        : "";
    new AlertDialog.Builder(this).setTitle("Выполнение")
        .setMessage("Отметить событие \"" + event.getTitle() + "\" как выполненное?" + repeatInfo)
        .setPositiveButton("Выполнено", (d, w) -> {
          DiaryEvent next = storageManager.completeEvent(event.getId());
          CalendarSync.cancelSoundReminder(this, event.getId());
          if (next != null) {
            toast("✅ Выполнено. Следующее: " + next.getDisplayDate());
            if (next.isHasSoundReminder()) {
              CalendarSync.scheduleSoundReminder(this, CalendarSync.fromDiary(next));
            }
          } else {
            toast("✅ Событие выполнено");
          }
          log.log("event completed: " + event.getTitle());
          CalendarSync.syncDiaryToCalendar(this);
          applyView(currentMode);
        }).setNegativeButton("Отмена", null).show();
  }

  // ==================== ЗАМЕТКИ ====================

  private void openNoteEditor(String noteFile, String noteKey) {
    try {
      File notesDir = new File(getFilesDir(), "diary_notes");
      if (!notesDir.exists())
        notesDir.mkdirs();
      String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
          .format(new Date());
      File file;
      boolean isNew = noteFile == null || noteFile.isEmpty();
      if (!isNew) {
        file = new File(notesDir, noteFile);
        if (!file.exists())
          isNew = true;
      } else {
        file = null;
      }
      if (isNew) {
        String fileName = "note_" + timestamp + ".txt";
        file = new File(notesDir, fileName);
        if (!file.exists())
          file.createNewFile();
        storageManager.saveNote(new DiaryNote(fileName,
            "Заметка от "
                + new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(new Date()),
            "", noteKey));
      }
      if (file == null || !file.exists()) {
        toast("Ошибка создания файла заметки");
        return;
      }

      // Aliwir MAS_TextEditor: extras file_path / read_only / focus_input
      Intent intent = new Intent(this, MAS_TextEditor.class);
      intent.putExtra("file_path", file.getAbsolutePath());
      intent.putExtra("read_only", false);
      intent.putExtra("focus_input", isNew);
      startActivityForResult(intent, REQUEST_EDIT_NOTE);
      log.log("note editor opened: " + file.getName() + " (key=" + noteKey + ")");
    } catch (Exception e) {
      log.logError("openNoteEditor", e);
      toast("Ошибка открытия редактора: " + e.getMessage());
    }
  }

  /**
   * ★ Фикс: Aliwir-редактор не возвращает RESULT_OK, поэтому заголовки/содержимое заметок перечитываем из файлов в onResume.
   */
  private void refreshNotesFromFiles() {
    try {
      List<DiaryNote> notes = storageManager.loadNotes();
      File notesDir = new File(getFilesDir(), "diary_notes");
      boolean changed = false;
      for (DiaryNote note : notes) {
        File f = new File(notesDir, note.getFileName());
        if (!f.exists())
          continue;
        try (BufferedReader reader = new BufferedReader(new FileReader(f))) {
          StringBuilder content = new StringBuilder();
          String firstLine = null;
          String line;
          while ((line = reader.readLine()) != null) {
            if (firstLine == null)
              firstLine = line;
            content.append(line).append("\n");
          }
          if (firstLine != null && !firstLine.isEmpty() && !firstLine.equals(note.getTitle())) {
            note.setTitle(firstLine);
            changed = true;
          }
          if (!content.toString().equals(note.getContent())) {
            note.setContent(content.toString());
            changed = true;
          }
        } catch (IOException e) {
          log.logError("read note file: " + note.getFileName(), e);
        }
      }
      if (changed) {
        storageManager.updateNotesList(notes);
        log.log("notes refreshed from files");
      }
    } catch (Exception e) {
      log.logError("refreshNotesFromFiles", e);
    }
  }

  // ==================== БЕКАП ====================

  private void showBackupMenu() {
    try {
      PopupMenu popup = new PopupMenu(this, btnMenu);
      popup.getMenu().add(1, 1, 1, "💾 Создать бекап");
      popup.getMenu().add(1, 2, 2, "📂 Восстановить из бекапа");
      popup.getMenu().add(1, 3, 3, "🗑️ Очистить всё");
      popup.setOnMenuItemClickListener(item -> {
        if (item.getItemId() == 1) {
          performBackup();
          return true;
        }
        if (item.getItemId() == 2) {
          performRestore();
          return true;
        }
        if (item.getItemId() == 3) {
          confirmClearAll();
          return true;
        }
        return false;
      });
      popup.show();
    } catch (Exception e) {
      log.logError("showBackupMenu", e);
    }
  }

  private void performBackup() {
    boolean ok = storageManager.createBackup();
    toast(ok ? "✅ Бекап создан" : "❌ Ошибка создания бекапа");
    log.log("backup: " + ok);
  }

  private void performRestore() {
    String backup = storageManager.getLatestBackup();
    if (backup == null) {
      toast("❌ Бекапы не найдены");
      return;
    }
    new AlertDialog.Builder(this).setTitle("Восстановление")
        .setMessage("Восстановить из бекапа? Текущие данные будут заменены.")
        .setPositiveButton("Восстановить", (d, w) -> {
          boolean ok = storageManager.restoreFromBackup(backup);
          toast(ok ? "✅ Бекап восстановлен" : "❌ Ошибка восстановления");
          log.log("restore: " + ok + " (" + backup + ")");
          CalendarSync.syncDiaryToCalendar(this);
          applyView(currentMode);
        }).setNegativeButton("Отмена", null).show();
  }

  private void confirmClearAll() {
    new AlertDialog.Builder(this).setTitle("Очистка данных")
        .setMessage("Удалить все события и заметки? Данные будут потеряны безвозвратно.")
        .setPositiveButton("Удалить всё", (d, w) -> {
          storageManager.clearAllEvents();
          storageManager.clearAllNotes();
          log.log("all data cleared");
          CalendarSync.syncDiaryToCalendar(this);
          applyView(currentMode);
          toast("🗑️ Все данные удалены");
        }).setNegativeButton("Отмена", null).show();
  }

  // ==================== МЕНЮ / ЖИЗНЕННЫЙ ЦИКЛ ====================

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.diary_menu, menu);
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    int id = item.getItemId();
    if (id == android.R.id.home) {
      log.log("exit via toolbar arrow");
      finish();
      return true;
    }
    if (id == R.id.diary_menu_backup) {
      performBackup();
      return true;
    }
    if (id == R.id.diary_menu_restore) {
      performRestore();
      return true;
    }
    if (id == R.id.diary_menu_widget_settings) {
      startActivity(new Intent(this, DiaryWidgetSettingsActivity.class));
      return true;
    }
    if (id == R.id.diary_menu_widget_settings) {
      startActivity(new Intent(this, DiaryWidgetSettingsActivity.class));
      return true;
    }

    if (id == R.id.diary_menu_process_repeat) {
      storageManager.processPendingRepeatingEvents();
      CalendarSync.syncDiaryToCalendar(this);
      CalendarSync.scheduleAllFutureReminders(this); // ★ идемпотентно: FLAG_UPDATE_CURRENT перезапишет те же PendingIntent
      applyView(currentMode);
      toast("🔄 Повторяющиеся события обработаны");
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode == REQUEST_ADD_EVENT && resultCode == RESULT_OK) {
      log.log("event added/edited → refresh");
      CalendarSync.syncDiaryToCalendar(this);
      applyView(currentMode);
    }
    // Заметки перечитываются в onResume (редактор Aliwir не шлёт RESULT_OK)
  }

  @Override
  protected void onResume() {
    super.onResume();
    log.log("onResume");
    storageManager.processPendingRepeatingEvents();
    CalendarSync.syncDiaryToCalendar(this);
    CalendarSync.scheduleAllFutureReminders(this); // ★ идемпотентно: FLAG_UPDATE_CURRENT перезапишет те же PendingIntent
    DiaryWidgetUpdater.updateAll(this);
    DiaryWidgetUpdater.updateAll(this);
    refreshNotesFromFiles();
    applyView(currentMode); // дата сохраняется — currentCalendar синхронизирован с видами
  }

  private void requestNotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)
      return;
    String perm = Manifest.permission.POST_NOTIFICATIONS;
    if (checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED)
      return;
    PermissionHelper.Action a = PermissionHelper.plan(this, perm);
    if (a == PermissionHelper.Action.REQUEST) {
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
  protected void onDestroy() {
    super.onDestroy();
    if (storageManager != null)
      storageManager.close();
    log.log("onDestroy");
  }

  private String fmt(long ts) {
    return new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date(ts));
  }

  private void toast(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }
}