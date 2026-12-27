package com.example.aliwir;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.AbsoluteSizeSpan;
import android.util.TypedValue;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Toolbar;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import android.graphics.Paint;

/**
 * Текстовый редактор. - Без EXTRA_PATH → чистый лист (новый документ), редактируемый. - Меню: Открыть (через ФМ с фильтром текстовых файлов), Сохранить, Сохранить как, Переименовать, Поиск, Информация, нумерация, размер. - При выходе с несохранёнными изменениями — предложение сохранить.
 */
public class MAS_TextEditor extends BaseActivity {

  private static final String TAG = "TextEditor";
  private static final String EXTRA_PATH = "file_path";
  private static final String EXTRA_READ_ONLY = "read_only";
  private static final String EXTRA_FOCUS_INPUT = "focus_input";

  private static final int MAX_FILE_SIZE_MB = 5;
  private static final int MAX_CHARS_FOR_LINE_NUMBERS = 200_000;

  private static final String PREFS = "mealse_editor_prefs";
  private static final String KEY_FONT_SIZE = "font_size_sp";
  private static final String KEY_LINE_NUMBERS = "show_line_numbers";

  /** requestCode для «Открыть» через ФМ. */
  private static final int REQ_OPEN_TEXT = 4110;
  private static final int REQ_PICK_DIR_FOR_DOCS = 4111;

  /** ★ Форматы, которые редактор открывает (передаются в ФМ как фильтр). */
  private static final String[] TEXT_EXTENSIONS = TextDocuments.EXTENSIONS;

  private static final String KEY_LINE_SPACING = "line_spacing";
  private static final String KEY_UNDERLINE = "underline_color";
  private static final int NO_UNDERLINE = 0;

  private static final int[] FONT_PRESETS = { 10, 12, 14, 16, 18, 20, 24, 28 };
  private static final float[] SPACING_PRESETS = { 1f, 1.15f, 1.5f, 1.8f, 2f };

  private float lineSpacing = 1f;
  private int underlineColor = NO_UNDERLINE;

  private Toolbar toolbar;
  private TextView lineNumbers;
  private EditText content;
  private ScrollView scroll;

  private File currentFile;
  private String originalContent;
  private boolean readOnly;
  private boolean isModified;
  private MealseLogger log;

  private SharedPreferences prefs;
  private int currentFontSize = 14;
  private boolean showLineNumbers = true;
  private boolean spanWarnShown = false;
  // ★ Undo / Redo
  private EditHistoryManager history;
  private boolean applyingHistory = false;
  private final android.os.Handler historyHandler = new android.os.Handler(
      android.os.Looper.getMainLooper());
  private Runnable pendingPush;
  private static final long PUSH_DELAY_MS = 600;
  private static final int MAX_HISTORY = 30;

  // ============================================================
  // Статические методы запуска
  // ============================================================

  public static void open(Context context, File file) {
    Intent i = new Intent(context, MAS_TextEditor.class);
    i.putExtra(EXTRA_PATH, file.getAbsolutePath());
    i.putExtra(EXTRA_READ_ONLY, false);
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    context.startActivity(i);
  }

  public static void view(Context context, File file) {
    Intent i = new Intent(context, MAS_TextEditor.class);
    i.putExtra(EXTRA_PATH, file.getAbsolutePath());
    i.putExtra(EXTRA_READ_ONLY, true);
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    context.startActivity(i);
  }

  public static void createNew(Context context, File file) {
    Intent i = new Intent(context, MAS_TextEditor.class);
    i.putExtra(EXTRA_PATH, file.getAbsolutePath());
    i.putExtra(EXTRA_READ_ONLY, false);
    i.putExtra(EXTRA_FOCUS_INPUT, true);
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    context.startActivity(i);
  }

  // ============================================================
  // Lifecycle
  // ============================================================

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_text_editor);

    log = MealseLogger.get(this, TAG);
    log.log("onCreate");

    toolbar = findViewById(R.id.te_toolbar);
    lineNumbers = findViewById(R.id.te_line_numbers);
    content = findViewById(R.id.te_content);
    scroll = findViewById(R.id.te_scroll);

    setSupportActionBar(toolbar);
    if (getSupportActionBar() != null) {
      getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    String path = getIntent().getStringExtra(EXTRA_PATH);
    readOnly = getIntent().getBooleanExtra(EXTRA_READ_ONLY, false);
    boolean focusInput = getIntent().getBooleanExtra(EXTRA_FOCUS_INPUT, false);

    boolean newDoc = (path == null || path.isEmpty());
    if (newDoc) {
      readOnly = false;
      focusInput = true;
    }

    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle(readOnly ? "Просмотр" : "Редактор");
    }

    currentFile = newDoc ? null : new File(path);

    String sessionKey = currentFile != null
        ? "f_" + Math.abs(currentFile.getAbsolutePath().hashCode())
        : "new_" + System.currentTimeMillis();
    history = new EditHistoryManager(this, sessionKey, MAX_HISTORY);

    if (readOnly) {
      content.setFocusable(false);
      content.setClickable(false);
      content.setCursorVisible(false);
    } else {
      content.setFocusable(true);
      content.setClickable(true);
      content.setFocusableInTouchMode(true);
    }

    prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
    currentFontSize = prefs.getInt(KEY_FONT_SIZE, 14);
    showLineNumbers = prefs.getBoolean(KEY_LINE_NUMBERS, true);
    lineSpacing = prefs.getFloat(KEY_LINE_SPACING, 1f); // ★
    underlineColor = prefs.getInt(KEY_UNDERLINE, NO_UNDERLINE); // ★

    content.setTextSize(TypedValue.COMPLEX_UNIT_SP, currentFontSize);
    lineNumbers.setTextSize(TypedValue.COMPLEX_UNIT_SP, currentFontSize);
    applyLineNumbersVisibility();

    content.setHorizontallyScrolling(false);
    applyLineSpacing(); // ★
    applyUnderline(); // ★

    if (newDoc) {
      originalContent = "";
      content.setText("");
      updateLineNumbers();
      applyUnderline(); // ★
    } else {
      loadFile();
    }
    setupWatcher();
    history.push(content.getText().toString(), EditHistoryManager.TEXT_CODEC); // базовый снапшот

    if (getSupportActionBar() != null) {
      getSupportActionBar().setSubtitle(newDoc ? "Новый документ" : currentFile.getName());
    }

    if (focusInput && !readOnly) {
      content.requestFocus();
      content.post(() -> {
        try {
          android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(
              Context.INPUT_METHOD_SERVICE);
          if (imm != null) {
            imm.showSoftInput(content, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
          }
        } catch (Exception e) {
          log.logError("showSoftInput", e);
        }
      });
      getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
          | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
    }
  }

  private void loadFile() {
    if (currentFile == null || !currentFile.exists()) {
      toast("Файл не найден");
      finish();
      return;
    }
    long size = currentFile.length();
    if (size > MAX_FILE_SIZE_MB * 1024L * 1024L) {
      toast("Файл слишком большой (" + (size / 1024 / 1024) + " МБ)");
      finish();
      return;
    }
    try (BufferedReader r = new BufferedReader(new FileReader(currentFile))) {
      StringBuilder sb = new StringBuilder((int) Math.min(size, 1_000_000));
      char[] buf = new char[8192];
      int n;
      while ((n = r.read(buf)) != -1) {
        sb.append(buf, 0, n);
      }
      originalContent = sb.toString();
      content.setText(originalContent);
      updateLineNumbers();
      applyUnderline(); // ★ span поверх загруженного текста
      log.log("Загружено " + originalContent.length() + " симв.");
    } catch (IOException e) {
      log.logError("loadFile", e);
      toast("Ошибка чтения: " + e.getMessage());
      finish();
    }
  }

  private void setupWatcher() {
    content.addTextChangedListener(new TextWatcher() {
      @Override
      public void beforeTextChanged(CharSequence s, int a, int b, int c) {
      }

      @Override
      public void onTextChanged(CharSequence s, int a, int b, int c) {
        if (readOnly)
          return;
        boolean modified = originalContent != null && !s.toString().equals(originalContent);
        if (modified != isModified) {
          isModified = modified;
          updateToolbarSubtitle();
          invalidateOptionsMenu();
        }
        updateLineNumbers();
        if (!applyingHistory)
          schedulePush();
      }

      @Override
      public void afterTextChanged(Editable s) {
        // ★ держим подчёркивание на всём тексте, включая новый ввод
        if (underlineColor != NO_UNDERLINE)
          applyUnderline();
      }
    });
  }

  // ==================== ★ Undo / Redo ====================

  private void schedulePush() {
    if (pendingPush != null)
      historyHandler.removeCallbacks(pendingPush);
    pendingPush = () -> {
      if (!readOnly && !applyingHistory && history != null) {
        history.push(content.getText().toString(), EditHistoryManager.TEXT_CODEC);
        invalidateOptionsMenu();
      }
    };
    historyHandler.postDelayed(pendingPush, PUSH_DELAY_MS);
  }

  private void flushPendingPush() {
    if (pendingPush != null) {
      historyHandler.removeCallbacks(pendingPush);
      pendingPush.run();
      pendingPush = null;
    }
  }

  private void doUndo() {
    flushPendingPush();
    String prev = history.undo(EditHistoryManager.TEXT_CODEC);
    if (prev != null)
      applyHistoryText(prev);
    else
      toast("Нечего отменять");
    invalidateOptionsMenu();
  }

  private void doRedo() {
    String next = history.redo(EditHistoryManager.TEXT_CODEC);
    if (next != null)
      applyHistoryText(next);
    else
      toast("Нечего возвращать");
    invalidateOptionsMenu();
  }

  private void applyHistoryText(String text) {
    applyingHistory = true;
    int cursor = Math.max(0, Math.min(content.getSelectionStart(), text.length()));
    content.setText(text);
    content.setSelection(cursor);
    applyingHistory = false;
    isModified = originalContent != null && !text.equals(originalContent);
    updateToolbarSubtitle();
    updateLineNumbers();
    if (underlineColor != NO_UNDERLINE)
      applyUnderline();
  }

  private void updateLineNumbers() {
    if (lineNumbers == null || content == null)
      return;
    if (!showLineNumbers)
      return;
    String text = content.getText().toString();
    if (text.length() > MAX_CHARS_FOR_LINE_NUMBERS) {
      lineNumbers.setText("...");
      return;
    }
    int lines = 1;
    for (int i = 0; i < text.length(); i++) {
      if (text.charAt(i) == '\n')
        lines++;
    }
    StringBuilder sb = new StringBuilder(lines * 3);
    for (int i = 1; i <= lines; i++)
      sb.append(i).append('\n');
    lineNumbers.setText(sb);
  }

  private void updateToolbarSubtitle() {
    if (getSupportActionBar() == null)
      return;
    String name = currentFile != null ? currentFile.getName() : "Новый документ";
    getSupportActionBar().setSubtitle(name + (isModified ? " •" : ""));
  }

  // ============================================================
  // Меню
  // ============================================================

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_text_editor, menu);
    return true;
  }

  @Override
  public boolean onPrepareOptionsMenu(Menu menu) {
    MenuItem save = menu.findItem(R.id.te_action_save);
    MenuItem saveAs = menu.findItem(R.id.te_action_save_as);
    MenuItem rename = menu.findItem(R.id.te_action_rename);
    if (save != null)
      save.setVisible(!readOnly);
    if (saveAs != null)
      saveAs.setVisible(true);
    if (rename != null)
      rename.setVisible(!readOnly && currentFile != null);

    MenuItem undo = menu.findItem(R.id.te_action_undo);
    MenuItem redo = menu.findItem(R.id.te_action_redo);
    if (undo != null) {
      undo.setVisible(!readOnly);
      undo.setEnabled(history != null && history.canUndo());
    }
    if (redo != null) {
      redo.setVisible(!readOnly);
      redo.setEnabled(history != null && history.canRedo());
    }

    MenuItem ln = menu.findItem(R.id.te_action_line_numbers);
    if (ln != null)
      ln.setChecked(showLineNumbers);

    return super.onPrepareOptionsMenu(menu);
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    int id = item.getItemId();
    if (id == android.R.id.home) {
      tryExit();
      return true;
    }
    if (id == R.id.te_action_undo) {
      doUndo();
      return true;
    }
    if (id == R.id.te_action_redo) {
      doRedo();
      return true;
    }
    if (id == R.id.te_action_open) {
      askOpenDocument();
      return true;
    }
    if (id == R.id.te_action_docs) {
      pickDirectoryForDocs();
      return true;
    }
    if (id == R.id.te_action_save) {
      saveFile();
      return true;
    }
    if (id == R.id.te_action_search) {
      askSearch();
      return true;
    }
    if (id == R.id.te_action_info) {
      showInfo();
      return true;
    }
    if (id == R.id.te_action_save_as) {
      askSaveAs();
      return true;
    }
    if (id == R.id.te_action_rename) {
      askRename();
      return true;
    }
    if (id == R.id.te_action_line_numbers) {
      toggleLineNumbers();
      return true;
    }
    if (id == R.id.te_action_font_size) {
      askFontSize();
      return true;
    }
    if (id == R.id.te_action_line_spacing) {
      askLineSpacing();
      return true;
    }
    if (id == R.id.te_action_underline) {
      askUnderline();
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  // ============================================================
  // ★ Открыть документ через ФМ (только текстовые форматы)
  // ============================================================

  private void askOpenDocument() {
    if (!readOnly && isModified) {
      new AlertDialog.Builder(this).setTitle("Несохранённые изменения")
          .setMessage("Сохранить изменения перед открытием другого файла?")
          .setPositiveButton("Сохранить", (d, w) -> {
            if (currentFile != null) {
              saveFile();
              launchTextPicker();
            } else {
              askSaveAs();
            } // после «Сохранить как» нажать «Открыть» ещё раз
          }).setNegativeButton("Открыть без сохранения", (d, w) -> launchTextPicker())
          .setNeutralButton("Отмена", null).show();
    } else {
      launchTextPicker();
    }
  }

  private void launchTextPicker() {
    try {
      Intent i = new Intent(this, FileManagerActivity.class);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
      i.putExtra(FileManagerActivity.EXTRA_PICK_EXTENSIONS, TEXT_EXTENSIONS);
      startActivityForResult(i, REQ_OPEN_TEXT);
    } catch (Exception e) {
      toast("Не удалось открыть файловый менеджер: " + e.getMessage());
    }
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (resultCode != RESULT_OK || data == null)
      return;

    // ★ Выбор папки для списка документов
    if (requestCode == REQ_PICK_DIR_FOR_DOCS) {
      String dir = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
      if (dir == null || dir.isEmpty()) {
        toast("Папка не выбрана");
        return;
      }
      File rootDir = new File(dir);
      if (!rootDir.isDirectory()) {
        toast("Это не папка");
        return;
      }
      Intent i = new Intent(this, TextDocsListActivity.class);
      i.putExtra(TextDocsListActivity.EXTRA_ROOT, rootDir.getAbsolutePath());
      startActivity(i);
      return;
    }

    // «Открыть» одиночный файл (как было)
    if (requestCode != REQ_OPEN_TEXT)
      return;

    String path = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
    if (path == null || path.isEmpty()) {
      ArrayList<String> paths = data
          .getStringArrayListExtra(FileManagerActivity.EXTRA_PICKED_PATHS);
      if (paths != null && !paths.isEmpty())
        path = paths.get(0);
    }
    if (path == null || path.isEmpty()) {
      toast("Файл не выбран");
      return;
    }

    File f = new File(path);
    if (!f.exists() || !f.isFile()) {
      toast("Файл недоступен");
      return;
    }
    openPickedFile(f);
  }

  private void openPickedFile(File f) {
    currentFile = f;
    readOnly = false;
    content.setFocusable(true);
    content.setClickable(true);
    content.setFocusableInTouchMode(true);
    content.setCursorVisible(true);
    applyingHistory = true;
    loadFile();
    applyingHistory = false;
    if (history != null) {
      history.clear();
      history.push(content.getText().toString(), EditHistoryManager.TEXT_CODEC);
    }
    isModified = false;
    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle("Редактор");
      getSupportActionBar().setSubtitle(f.getName());
    }
    invalidateOptionsMenu();
  }

  /** ★ Выбор папки → плоский список всех текстовых документов в ней и подпапках. */
  private void pickDirectoryForDocs() {
    try {
      Intent i = new Intent(this, FileManagerActivity.class);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE_FOLDER, true);
      startActivityForResult(i, REQ_PICK_DIR_FOR_DOCS);
    } catch (Exception e) {
      toast("Не удалось открыть файловый менеджер: " + e.getMessage());
    }
  }

  // ============================================================
  // Нумерация / размер шрифта
  // ============================================================

  private void toggleLineNumbers() {
    showLineNumbers = !showLineNumbers;
    prefs.edit().putBoolean(KEY_LINE_NUMBERS, showLineNumbers).apply();
    applyLineNumbersVisibility();
    invalidateOptionsMenu();
  }

  private void applyLineNumbersVisibility() {
    lineNumbers.setVisibility(showLineNumbers ? View.VISIBLE : View.GONE);
    if (showLineNumbers)
      updateLineNumbers();
  }

  private void applyChosenSize(int sp) {
    if (sp < 8 || sp > 72) {
      toast("Размер 8–72 sp");
      return;
    }
    if (content.hasSelection() && content.getSelectionStart() != content.getSelectionEnd()) {
      applySizeToSelection(sp);
    } else {
      applyGlobalFontSize(sp);
    }
    invalidateOptionsMenu();
  }

  private void applyGlobalFontSize(int sp) {
    currentFontSize = sp;
    content.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    lineNumbers.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    prefs.edit().putInt(KEY_FONT_SIZE, sp).apply();
    Editable ed = content.getText();
    AbsoluteSizeSpan[] spans = ed.getSpans(0, ed.length(), AbsoluteSizeSpan.class);
    for (AbsoluteSizeSpan s : spans)
      ed.removeSpan(s);
    updateLineNumbers();
  }

  private void applySizeToSelection(int sp) {
    int a = content.getSelectionStart(), b = content.getSelectionEnd();
    if (a < 0 || b < 0 || a == b)
      return;
    if (a > b) {
      int t = a;
      a = b;
      b = t;
    }
    Editable ed = content.getText();
    AbsoluteSizeSpan[] old = ed.getSpans(a, b, AbsoluteSizeSpan.class);
    for (AbsoluteSizeSpan s : old)
      ed.removeSpan(s);
    int px = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp,
        getResources().getDisplayMetrics()));
    ed.setSpan(new AbsoluteSizeSpan(px, false), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    if (!spanWarnShown) {
      spanWarnShown = true;
      toast("Размер выделенного — только на экране; в .txt не сохраняется");
    }
  }

  private void askCustomFontSize() {
    EditText input = new EditText(this);
    input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    input.setFilters(
        new android.text.InputFilter[] { new android.text.InputFilter.LengthFilter(2) });
    input.setText(String.valueOf(currentFontSize));
    input.setSelection(0, input.getText().length());
    new AlertDialog.Builder(this).setTitle("Размер шрифта (8–72)").setView(input)
        .setPositiveButton("OK", (d, w) -> {
          try {
            applyChosenSize(Integer.parseInt(input.getText().toString().trim()));
          } catch (Exception e) {
            toast("Введите число");
          }
        }).setNegativeButton("Отмена", null).show();
  }

  // ================= Размер шрифта (диалог одиночного выбора) =================

  private void askFontSize() {
    String[] labels = new String[FONT_PRESETS.length + 1];
    int checked = FONT_PRESETS.length; // «Другой» если размер нестандартный
    for (int i = 0; i < FONT_PRESETS.length; i++) {
      labels[i] = FONT_PRESETS[i] + " sp";
      if (FONT_PRESETS[i] == currentFontSize)
        checked = i;
    }
    labels[FONT_PRESETS.length] = "Другой размер…";
    new AlertDialog.Builder(this).setTitle("Размер шрифта")
        .setSingleChoiceItems(labels, checked, (d, which) -> {
          d.dismiss();
          if (which == FONT_PRESETS.length)
            askCustomFontSize();
          else
            applyChosenSize(FONT_PRESETS[which]);
        }).setNegativeButton("Отмена", null).show();
  }

  // ================= Межстрочный интервал =================

  private void askLineSpacing() {
    String[] labels = { "1.0", "1.15", "1.5", "1.8", "2.0" };
    int checked = 0;
    for (int i = 0; i < SPACING_PRESETS.length; i++) {
      if (Math.abs(SPACING_PRESETS[i] - lineSpacing) < 0.001f) {
        checked = i;
        break;
      }
    }
    new AlertDialog.Builder(this).setTitle("Межстрочный интервал")
        .setSingleChoiceItems(labels, checked, (d, which) -> {
          d.dismiss();
          lineSpacing = SPACING_PRESETS[which];
          prefs.edit().putFloat(KEY_LINE_SPACING, lineSpacing).apply();
          applyLineSpacing();
        }).setNegativeButton("Отмена", null).show();
  }

  private void applyLineSpacing() {
    content.setLineSpacing(0f, lineSpacing);
  }

  // ================= Подчёркивание (сплошное) + цвет =================

  private void askUnderline() {
    String[] labels = { "Нет подчёркивания", "Чёрный", "Белый", "Красный" };
    int[] colors = { NO_UNDERLINE, 0xFF000000, 0xFFFFFFFF, 0xFFFF0000 };
    int checked = 0;
    for (int i = 0; i < colors.length; i++) {
      if (colors[i] == underlineColor) {
        checked = i;
        break;
      }
    }
    new AlertDialog.Builder(this).setTitle("Подчёркивание")
        .setSingleChoiceItems(labels, checked, (d, which) -> {
          d.dismiss();
          underlineColor = colors[which];
          prefs.edit().putInt(KEY_UNDERLINE, underlineColor).apply();
          applyUnderline();
        }).setNegativeButton("Отмена", null).show();
  }

  private void applyUnderline() {
    Editable ed = content.getText();
    ColoredUnderlineSpan[] old = ed.getSpans(0, ed.length(), ColoredUnderlineSpan.class);
    for (ColoredUnderlineSpan s : old)
      ed.removeSpan(s);

    if (underlineColor != NO_UNDERLINE && ed.length() > 0) {
      float th = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1.5f,
          getResources().getDisplayMetrics());
      ed.setSpan(new ColoredUnderlineSpan(underlineColor, th), 0, ed.length(),
          Spanned.SPAN_INCLUSIVE_INCLUSIVE);
    }
  }

  // ============================================================
  // Сохранение / переименование
  // ============================================================

  private void saveFile() {
    if (readOnly)
      return;
    if (currentFile == null) {
      askSaveAs();
      return;
    } // ★ новый документ → «Сохранить как»
    try (FileWriter w = new FileWriter(currentFile)) {
      w.write(content.getText().toString());
      originalContent = content.getText().toString();
      isModified = false;
      updateToolbarSubtitle();
      toast("✅ Сохранено");
    } catch (IOException e) {
      log.logError("saveFile", e);
      toast("❌ Ошибка: " + e.getMessage());
    }
  }

  private void askSaveAs() {
    EditText input = new EditText(this);
    input.setText(currentFile != null ? currentFile.getName() : "новый.txt");
    input.setSelection(0, input.getText().length());
    new AlertDialog.Builder(this).setTitle("Сохранить как").setView(input)
        .setPositiveButton("Сохранить", (d, w) -> {
          String name = input.getText().toString().trim();
          if (name.isEmpty()) {
            toast("Введите имя");
            return;
          }
          if (!name.contains("."))
            name += ".txt";
          performSaveAs(name);
        }).setNegativeButton("Отмена", null).show();
  }

  private void performSaveAs(String newName) {
    File parent = currentFile != null && currentFile.getParentFile() != null
        ? currentFile.getParentFile()
        : getFilesDir();
    File dst = new File(parent, newName);
    if (dst.exists()) {
      toast("Файл уже существует");
      return;
    }
    try (FileWriter w = new FileWriter(dst)) {
      w.write(content.getText().toString());
      currentFile = dst;
      originalContent = content.getText().toString();
      isModified = false;
      updateToolbarSubtitle();
      invalidateOptionsMenu();
      toast("✅ Сохранено: " + newName);
    } catch (IOException e) {
      toast("❌ Ошибка: " + e.getMessage());
    }
  }

  private void askRename() {
    if (readOnly || currentFile == null)
      return;
    EditText input = new EditText(this);
    input.setText(currentFile.getName());
    new AlertDialog.Builder(this).setTitle("Переименовать").setView(input)
        .setPositiveButton("ОК", (d, w) -> {
          String name = input.getText().toString().trim();
          if (name.isEmpty())
            return;
          File dst = new File(currentFile.getParentFile(), name);
          if (dst.exists()) {
            toast("Уже существует");
            return;
          }
          if (currentFile.renameTo(dst)) {
            currentFile = dst;
            updateToolbarSubtitle();
            toast("✅ Переименовано");
          } else {
            toast("❌ Не удалось");
          }
        }).setNegativeButton("Отмена", null).show();
  }

  // ============================================================
  // Поиск / инфо
  // ============================================================

  private void askSearch() {
    EditText input = new EditText(this);
    input.setHint("Что искать?");
    new AlertDialog.Builder(this).setTitle("Поиск").setView(input)
        .setPositiveButton("Найти", (d, w) -> {
          String q = input.getText().toString();
          if (q.isEmpty())
            return;
          findInText(q);
        }).setNegativeButton("Отмена", null).show();
  }

  private void findInText(String q) {
    String text = content.getText().toString();
    int idx = text.toLowerCase().indexOf(q.toLowerCase());
    if (idx < 0) {
      toast("Не найдено");
      return;
    }
    content.requestFocus();
    content.setSelection(idx, idx + q.length());
  }

  private void showInfo() {
    String name = currentFile != null ? currentFile.getName() : "Новый документ";
    String pathStr = currentFile != null ? currentFile.getAbsolutePath() : "(не сохранён)";
    long size = currentFile != null ? currentFile.length() : content.getText().length();
    String sizeStr = size < 1024 ? size + " B"
        : size < 1024 * 1024 ? (size / 1024) + " KB"
            : String.format(Locale.US, "%.2f MB", size / (1024.0 * 1024.0));
    String info = "📄 " + name + "\n📁 " + pathStr + "\n💾 " + sizeStr + "\n🔧 "
        + (readOnly ? "Просмотр" : "Редактирование")
        + (isModified ? "\n⚠ Есть несохранённые изменения" : "");
    new AlertDialog.Builder(this).setTitle("Информация").setMessage(info)
        .setPositiveButton("OK", null).show();
  }

  // ============================================================
  // Выход с предложением сохранить
  // ============================================================

  private void tryExit() {
    if (!readOnly && isModified) {
      new AlertDialog.Builder(this).setTitle("Несохранённые изменения")
          .setMessage("Сохранить перед выходом?").setPositiveButton("Сохранить", (d, w) -> {
            saveFile();
            // для нового документа saveFile откроет «Сохранить как»;
            // выходим только если файл уже есть и сохранён
            if (currentFile != null && !isModified)
              finish();
          }).setNegativeButton("Не сохранять", (d, w) -> finish()).setNeutralButton("Отмена", null)
          .show();
    } else {
      finish();
    }
  }

  @Override
  public void onBackPressed() {
    tryExit();
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    historyHandler.removeCallbacksAndMessages(null);
    if (history != null)
      history.close();
  }

  private void toast(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }
}