// ==================== ImageEditorActivity.java ====================
package com.example.aliwir;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ImageEditorActivity extends BaseActivity {

  private static final int REQ_OPEN = 5501, REQ_CAMERA = 5502, REQ_CAM_PERM = 5503,
      REQ_SAVE_PICK = 5504;
  private static final int MODE_HIDDEN = 0, MODE_ICONS = 1, MODE_FULL = 2;
  private static final int TOOL_NONE = 0, TOOL_CROP = 1, TOOL_PERSPECTIVE = 2, TOOL_DRAW = 3,
      TOOL_MEASURE = 4, TOOL_TEXT = 5;

  private ZoomableImageView image;
  private EditorOverlayView overlay;
  private LinearLayout panel;
  private ScrollView panelScroll;
  private View chooser;
  private int panelMode = MODE_HIDDEN;
  private int activeTool = TOOL_NONE;

  private final ImageEditEngine engine = new ImageEditEngine();
  private File sourceFile;
  private File saveDir;
  private String cameraPath;
  private MealseLogger log;
  private GestureDetector edgeGesture;

  private android.widget.ImageButton btnToolCancel, btnToolApply;
  private TextView cropSizeLabel, textSizeLabel;

  // Строка 2
  private LinearLayout toolRow2;
  private EditText textInput;
  private View colorChip;
  private SeekBar colorSeek;
  private android.widget.ImageButton btnRotate;

  private BitmapDrawable colorScale;
  private GradientDrawable colorThumb;

  private int textColor = 0xFFFFFFFF;
  private float textDeg = 0;
  private String textValue = "";
  private boolean suppressTextWatcher = false;

  private TextView drawWidthLabel;
  private android.widget.ImageButton btnDrawUndo, btnDrawRedo;

  // ==================== Lifecycle ====================

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_image_editor);
    log = MealseLogger.get(this, "ImageEditor");

    android.widget.Toolbar toolbar = findViewById(R.id.ie_toolbar);
    setSupportActionBar(toolbar);
    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle("🎨 Фоторедактор");
      getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    int toolBtn = dp(40);
    int gap = dp(12);

    btnToolCancel = new android.widget.ImageButton(this);
    btnToolCancel.setImageResource(R.drawable.ic_close);
    btnToolCancel.setBackgroundColor(0);
    btnToolCancel.setColorFilter(getColor(R.color.danger));
    btnToolCancel.setVisibility(View.GONE);
    btnToolCancel.setOnClickListener(v -> cancelTool());
    toolbar.addView(btnToolCancel,
        new android.widget.Toolbar.LayoutParams(toolBtn, toolBtn, Gravity.START));

    btnToolApply = new android.widget.ImageButton(this);
    btnToolApply.setImageResource(R.drawable.ic_check);
    btnToolApply.setBackgroundColor(0);
    btnToolApply.setColorFilter(getColor(R.color.success));
    btnToolApply.setVisibility(View.GONE);
    btnToolApply.setOnClickListener(v -> applyTool());
    android.widget.Toolbar.LayoutParams lpApply = new android.widget.Toolbar.LayoutParams(toolBtn,
        toolBtn, Gravity.START);
    lpApply.leftMargin = gap;
    toolbar.addView(btnToolApply, lpApply);

    cropSizeLabel = new TextView(this);
    cropSizeLabel.setTextColor(getColor(R.color.text_primary));
    cropSizeLabel.setTextSize(14);
    cropSizeLabel.setTypeface(null, android.graphics.Typeface.BOLD);
    cropSizeLabel.setGravity(Gravity.CENTER);
    cropSizeLabel.setPaintFlags(cropSizeLabel.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
    android.util.TypedValue ripple = new android.util.TypedValue();
    getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
    cropSizeLabel.setBackgroundResource(ripple.resourceId);
    cropSizeLabel.setPadding(dp(10), dp(6), dp(10), dp(6));
    cropSizeLabel.setClickable(true);
    cropSizeLabel.setFocusable(true);
    cropSizeLabel.setVisibility(View.GONE);
    cropSizeLabel.setOnClickListener(v -> askCropSize());
    android.widget.Toolbar.LayoutParams lpSize = new android.widget.Toolbar.LayoutParams(
        android.widget.Toolbar.LayoutParams.WRAP_CONTENT,
        android.widget.Toolbar.LayoutParams.WRAP_CONTENT, Gravity.START);
    lpSize.leftMargin = gap;
    toolbar.addView(cropSizeLabel, lpSize);

    textSizeLabel = new TextView(this);
    textSizeLabel.setTextColor(getColor(R.color.text_primary));
    textSizeLabel.setTextSize(14);
    textSizeLabel.setTypeface(null, android.graphics.Typeface.BOLD);
    textSizeLabel.setPaintFlags(textSizeLabel.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
    textSizeLabel.setPadding(dp(8), dp(6), dp(8), dp(6));
    textSizeLabel.setVisibility(View.GONE);
    textSizeLabel.setOnClickListener(v -> askTextSize());
    android.widget.Toolbar.LayoutParams lpTs = new android.widget.Toolbar.LayoutParams(
        android.widget.Toolbar.LayoutParams.WRAP_CONTENT,
        android.widget.Toolbar.LayoutParams.WRAP_CONTENT, Gravity.START);
    lpTs.leftMargin = gap;
    toolbar.addView(textSizeLabel, lpTs);

    drawWidthLabel = new TextView(this);
    drawWidthLabel.setTextColor(getColor(R.color.text_primary));
    drawWidthLabel.setTextSize(14);
    drawWidthLabel.setTypeface(null, android.graphics.Typeface.BOLD);
    drawWidthLabel.setPaintFlags(drawWidthLabel.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
    drawWidthLabel.setPadding(dp(8), dp(6), dp(8), dp(6));
    drawWidthLabel.setVisibility(View.GONE);
    drawWidthLabel.setOnClickListener(v -> askDrawWidth());
    android.widget.Toolbar.LayoutParams lpDw = new android.widget.Toolbar.LayoutParams(
        android.widget.Toolbar.LayoutParams.WRAP_CONTENT,
        android.widget.Toolbar.LayoutParams.WRAP_CONTENT, Gravity.START);
    lpDw.leftMargin = gap;
    toolbar.addView(drawWidthLabel, lpDw);

    btnDrawUndo = new android.widget.ImageButton(this);
    btnDrawUndo.setImageResource(R.drawable.ic_undo);
    btnDrawUndo.setBackgroundColor(0);
    btnDrawUndo.setColorFilter(getColor(R.color.text_primary));
    btnDrawUndo.setVisibility(View.GONE);
    btnDrawUndo.setOnClickListener(v -> overlay.drawUndo());
    android.widget.Toolbar.LayoutParams lpDu = new android.widget.Toolbar.LayoutParams(dp(40),
        dp(40), Gravity.START);
    lpDu.leftMargin = dp(8);
    toolbar.addView(btnDrawUndo, lpDu);

    btnDrawRedo = new android.widget.ImageButton(this);
    btnDrawRedo.setImageResource(R.drawable.ic_redo);
    btnDrawRedo.setBackgroundColor(0);
    btnDrawRedo.setColorFilter(getColor(R.color.text_primary));
    btnDrawRedo.setVisibility(View.GONE);
    btnDrawRedo.setOnClickListener(v -> overlay.drawRedo());
    android.widget.Toolbar.LayoutParams lpDr = new android.widget.Toolbar.LayoutParams(dp(40),
        dp(40), Gravity.START);
    lpDr.leftMargin = dp(4);
    toolbar.addView(btnDrawRedo, lpDr);

    image = findViewById(R.id.ie_image);
    overlay = findViewById(R.id.ie_overlay);
    panel = findViewById(R.id.ie_panel);
    panelScroll = findViewById(R.id.ie_panel_scroll);
    chooser = findViewById(R.id.ie_chooser);

    toolRow2 = findViewById(R.id.ie_tool_row2);
    textInput = findViewById(R.id.ie_text_input);
    colorChip = findViewById(R.id.ie_color_chip);
    colorSeek = findViewById(R.id.ie_color_seek);
    btnRotate = findViewById(R.id.ie_btn_rotate);

    findViewById(R.id.ie_btn_open).setOnClickListener(v -> openFromFileManager());
    findViewById(R.id.ie_btn_camera).setOnClickListener(v -> openCameraWithPermission());

    overlay.setOnCropChangedListener((w, h) -> {
      if (cropSizeLabel != null)
        cropSizeLabel.setText(w + "/" + h);
    });

    overlay.setOnDrawChangedListener((canU, canR) -> {
      btnDrawUndo.setEnabled(canU);
      btnDrawUndo.setAlpha(canU ? 1f : 0.35f);
      btnDrawRedo.setEnabled(canR);
      btnDrawRedo.setAlpha(canR ? 1f : 0.35f);
    });

    // ★ Живое редактирование текста: ввод сразу обновляет предпросмотр
    textInput.addTextChangedListener(new TextWatcher() {
      @Override
      public void beforeTextChanged(CharSequence s, int a, int b, int c) {
      }

      @Override
      public void onTextChanged(CharSequence s, int a, int b, int c) {
      }

      @Override
      public void afterTextChanged(Editable s) {
        if (suppressTextWatcher)
          return;
        textValue = s.toString();
        pushTextParams();
      }
    });

    colorSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override
      public void onProgressChanged(SeekBar s, int p, boolean u) {
        textColor = colorForProgress(p);
        updateColorChip(); // applyTextColor сам разведёт текст/рисунок
      }

      @Override
      public void onStartTrackingTouch(SeekBar s) {
      }

      @Override
      public void onStopTrackingTouch(SeekBar s) {
      }
    });

    btnRotate.setOnClickListener(v -> {
      textDeg = (textDeg + 90) % 360;
      pushTextParams();
      toast("Поворот текста: " + (int) textDeg + "°");
    });

    disableForceDark();
    syncColorControls();
    setupToolRows();
    buildPanel();
    setPanelMode(MODE_HIDDEN);
    setupEdgeGesture();

    String path = getIntent().getStringExtra("image_path");
    if (path != null)
      loadBitmap(new File(path));
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    engine.clear();
  }

  // ==================== Стартовый выбор ====================

  private void openFromFileManager() {
    Intent i = new Intent(this, FileManagerActivity.class);
    i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
    i.putExtra(FileManagerActivity.EXTRA_PICK_EXTENSIONS, ImageDocuments.EXTENSIONS);
    startActivityForResult(i, REQ_OPEN);
  }

  private void openCameraWithPermission() {
    if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
      requestPermissions(new String[] { Manifest.permission.CAMERA }, REQ_CAM_PERM);
      return;
    }
    try {
      File dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
      if (dir == null)
        dir = getCacheDir();
      File f = File.createTempFile(
          "IMG_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()), ".jpg",
          dir);
      cameraPath = f.getAbsolutePath();
      Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f);
      Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
      i.putExtra(MediaStore.EXTRA_OUTPUT, uri);
      i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
      startActivityForResult(i, REQ_CAMERA);
    } catch (Exception e) {
      toast("Камера недоступна: " + e.getMessage());
    }
  }

  @Override
  public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
    super.onRequestPermissionsResult(rc, p, r);
    if (rc == REQ_CAM_PERM && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED)
      openCameraWithPermission();
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);

    if (requestCode == REQ_CAMERA) {
      if (cameraPath != null) {
        File f = new File(cameraPath);
        if (f.exists() && f.length() > 0)
          loadBitmap(f);
        cameraPath = null;
      }
      return;
    }

    if (requestCode == REQ_SAVE_PICK) {
      String name = null;
      if (resultCode == RESULT_OK && data != null) {
        name = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_NAME);
        if (name == null || name.isEmpty()) {
          String p = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
          if (p != null)
            name = new File(p).getName();
        }
      }
      askSaveName(name != null && !name.isEmpty() ? name : defaultCopyName());
      return;
    }

    if (resultCode != RESULT_OK || data == null)
      return;
    if (requestCode == REQ_OPEN) {
      String path = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
      if (path != null)
        loadBitmap(new File(path));
    }
  }

  private void loadBitmap(File f) {
    try {
      BitmapFactory.Options o = new BitmapFactory.Options();
      o.inJustDecodeBounds = true;
      BitmapFactory.decodeFile(f.getAbsolutePath(), o);
      int max = Math.max(o.outWidth, o.outHeight);
      int sample = 1;
      while (max / sample > 2048)
        sample *= 2;
      BitmapFactory.Options d = new BitmapFactory.Options();
      d.inSampleSize = sample;
      Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), d);
      if (b == null) {
        toast("Не удалось открыть изображение");
        return;
      }
      engine.load(b);
      sourceFile = f;
      chooser.setVisibility(View.GONE);
      image.setImageBitmap(b);
      image.post(() -> {
        image.fitCenter();
        syncOverlayMapping();
      });
      setPanelMode(MODE_ICONS);
      invalidateOptionsMenu();
    } catch (Exception e) {
      toast("Ошибка: " + e.getMessage());
    }
  }

  private void refreshImage() {
    image.setImageBitmap(engine.get());
    image.post(this::syncOverlayMapping);
    invalidateOptionsMenu();
  }

  private void syncOverlayMapping() {
    Bitmap b = engine.get();
    if (b == null)
      return;
    float[] v = new float[9];
    image.getImageMatrix().getValues(v);
    overlay.setMapping(b.getWidth(), b.getHeight(), v[Matrix.MSCALE_X], v[Matrix.MSCALE_Y],
        v[Matrix.MTRANS_X], v[Matrix.MTRANS_Y]);
  }

  // ==================== Правая панель + жесты ====================

  private void setupEdgeGesture() {
    edgeGesture = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
      @Override
      public boolean onDown(MotionEvent e) {
        return true;
      }

      @Override
      public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
        if (e1 == null || e2 == null)
          return false;
        float dx = e2.getX() - e1.getX();
        int w = image.getWidth();
        boolean fromRight = e1.getX() > w * 0.8f;
        if (fromRight && dx < -80 && Math.abs(vx) > 200) {
          advancePanel();
          return true;
        }
        if (dx > 80 && Math.abs(vx) > 200 && panelMode != MODE_HIDDEN) {
          retreatPanel();
          return true;
        }
        return false;
      }

      @Override
      public boolean onSingleTapConfirmed(MotionEvent e) {
        if (panelMode != MODE_HIDDEN && !tapOnChrome(e))
          setPanelMode(MODE_HIDDEN);
        return true;
      }
    });
  }

  private boolean tapOnChrome(MotionEvent e) {
    float x = e.getX(), y = e.getY();
    int[] loc = new int[2];
    View tb = findViewById(R.id.ie_toolbar);
    if (tb != null) {
      tb.getLocationInWindow(loc);
      if (x >= loc[0] && x <= loc[0] + tb.getWidth() && y >= loc[1] && y <= loc[1] + tb.getHeight())
        return true;
    }
    if (toolRow2 != null && toolRow2.getVisibility() == View.VISIBLE) {
      toolRow2.getLocationInWindow(loc);
      if (x >= loc[0] && x <= loc[0] + toolRow2.getWidth() && y >= loc[1]
          && y <= loc[1] + toolRow2.getHeight())
        return true;
    }
    if (panelScroll != null && panelScroll.getVisibility() == View.VISIBLE) {
      panelScroll.getLocationInWindow(loc);
      if (x >= loc[0] && x <= loc[0] + panelScroll.getWidth() && y >= loc[1]
          && y <= loc[1] + panelScroll.getHeight())
        return true;
    }
    return false;
  }

  @Override
  public boolean dispatchTouchEvent(MotionEvent ev) {
    if (edgeGesture != null)
      edgeGesture.onTouchEvent(ev);
    return super.dispatchTouchEvent(ev);
  }

  private void advancePanel() {
    if (panelMode < MODE_FULL)
      setPanelMode(panelMode + 1);
  }

  private void retreatPanel() {
    if (panelMode > MODE_HIDDEN)
      setPanelMode(panelMode - 1);
  }

  private void setPanelMode(int mode) {
    panelMode = mode;
    int width = mode == MODE_HIDDEN ? 0 : mode == MODE_ICONS ? dp(56) : dp(230);
    android.view.ViewGroup.LayoutParams lp = panelScroll.getLayoutParams();
    lp.width = width;
    panelScroll.setLayoutParams(lp);
    panelScroll.setVisibility(mode == MODE_HIDDEN ? View.GONE : View.VISIBLE);
    for (int i = 0; i < panel.getChildCount(); i++) {
      View row = panel.getChildAt(i);
      Object tag = row.getTag();
      if (tag instanceof Boolean && (Boolean) tag) {
        LinearLayout ll = (LinearLayout) row;
        ll.getChildAt(1).setVisibility(mode == MODE_FULL ? View.VISIBLE : View.GONE);
      } else if (row instanceof TextView) {
        row.setVisibility(mode == MODE_FULL ? View.VISIBLE : View.GONE);
      }
    }
  }

  private void buildPanel() {
    panel.removeAllViews();
    block("Трансформация");
    fn("↻", "Поворот 90°", () -> {
      engine.rotate90();
      refreshImage();
    });
    fn("✂", "Обрезка", this::startCrop);
    fn("⤢", "Изменение размера", this::askResize);
    fn("▣", "InstaFill", () -> slider("InstaFill: соотношение", 50, 200, 100, val -> {
      engine.instaFill(val / 100f);
      refreshImage();
    }));
    fn("🐟", "Рыбий глаз", () -> slider("Рыбий глаз", 0, 100, 40, val -> {
      engine.fisheye(val / 100f);
      refreshImage();
    }));
    fn("📐", "Выравнивание по горизонту", () -> slider("Угол, °", -45, 45, 0, val -> {
      engine.rotateAngle(val);
      refreshImage();
    }));
    fn("⬱", "Отражение", () -> {
      engine.flip(true);
      refreshImage();
    });
    fn("⬒", "Перспектива", this::startPerspective);
    fn("📏", "Измерение длин и углов", this::startMeasure);

    block("Коррекция");
    fn("☀", "Яркость", () -> slider("Яркость", -100, 100, 0, val -> {
      engine.adjust(val, 1, 1);
      refreshImage();
    }));
    fn("◐", "Контраст", () -> slider("Контраст", 50, 200, 100, val -> {
      engine.adjust(0, val / 100f, 1);
      refreshImage();
    }));
    fn("🎨", "Насыщенность", () -> slider("Насыщенность", 0, 200, 100, val -> {
      engine.adjust(0, 1, val / 100f);
      refreshImage();
    }));
    fn("🌡", "Температура", () -> slider("Температура", -50, 50, 0, val -> {
      engine.temperature(val / 100f);
      refreshImage();
    }));
    fn("🔆", "Экспозиция (гамма)", () -> slider("Гамма", 50, 200, 100, val -> {
      engine.gamma(val / 100f);
      refreshImage();
    }));

    block("Резкость и размытие");
    fn("🔺", "Резкость", () -> {
      engine.sharpen();
      refreshImage();
    });
    fn("💧", "Размытие", () -> slider("Радиус", 1, 20, 4, val -> {
      engine.blur(val);
      refreshImage();
    }));

    block("Фильтры и эффекты");
    fn("⬛", "Ч/Б", () -> {
      engine.grayscale();
      refreshImage();
    });
    fn("🟫", "Сепия", () -> {
      engine.sepia();
      refreshImage();
    });
    fn("🔄", "Инверсия", () -> {
      engine.invert();
      refreshImage();
    });
    fn("🌑", "Виньетка", () -> slider("Сила", 0, 100, 60, val -> {
      engine.vignette(val / 100f);
      refreshImage();
    }));
    fn("🎚", "Постеризация", () -> slider("Уровни", 2, 16, 4, val -> {
      engine.posterize(val);
      refreshImage();
    }));

    block("Работа с лицами");
    fn("🙂", "Найти лица", this::showFaces);
    fn("✨", "Сглаживание кожи", () -> {
      engine.smoothSkin();
      refreshImage();
    });

    block("Наложение и обработка");
    fn("🅰", "Текст", this::startText);
    fn("🖌", "Рисунок", this::startDraw);
  }

  private void block(String title) {
    TextView t = new TextView(this);
    t.setText(title);
    t.setTextColor(getColor(R.color.accent));
    t.setTextSize(13);
    t.setPadding(dp(8), dp(12), dp(8), dp(4));
    t.setTag(Boolean.FALSE);
    panel.addView(t);
  }

  private void fn(String icon, String label, Runnable action) {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(dp(8), dp(10), dp(8), dp(10));
    row.setTag(Boolean.TRUE);
    TextView ic = new TextView(this);
    ic.setText(icon);
    ic.setTextSize(18);
    ic.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
    ic.setGravity(Gravity.CENTER);
    TextView lb = new TextView(this);
    lb.setText(label);
    lb.setTextColor(getColor(R.color.text_primary));
    lb.setTextSize(13);
    lb.setPadding(dp(8), 0, 0, 0);
    row.addView(ic);
    row.addView(lb);
    row.setOnClickListener(v -> action.run());
    panel.addView(row);
  }

  // ==================== Инструменты ====================

  private void slider(String title, int min, int max, int init,
      java.util.function.IntConsumer apply) {
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    int p = dp(16);
    root.setPadding(p, p, p, p);
    TextView val = new TextView(this);
    val.setText(String.valueOf(init));
    SeekBar sb = new SeekBar(this);
    sb.setMax(max - min);
    sb.setProgress(init - min);
    sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override
      public void onProgressChanged(SeekBar s, int pr, boolean u) {
        val.setText(String.valueOf(pr + min));
      }

      @Override
      public void onStartTrackingTouch(SeekBar s) {
      }

      @Override
      public void onStopTrackingTouch(SeekBar s) {
      }
    });
    root.addView(val);
    root.addView(sb);
    new AlertDialog.Builder(this).setTitle(title).setView(root)
        .setPositiveButton("Применить", (d, w) -> apply.accept(sb.getProgress() + min))
        .setNegativeButton("Отмена", null).show();
  }

  private void askResize() {
    Bitmap b = engine.get();
    if (b == null)
      return;
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    int p = dp(16);
    root.setPadding(p, p, p, p);
    EditText w = new EditText(this);
    w.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    w.setText(String.valueOf(b.getWidth()));
    EditText h = new EditText(this);
    h.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    h.setText(String.valueOf(b.getHeight()));
    root.addView(w);
    root.addView(h);
    new AlertDialog.Builder(this).setTitle("Размер (Ш×В)").setView(root)
        .setPositiveButton("OK", (d, x) -> {
          try {
            engine.resize(Integer.parseInt(w.getText().toString()),
                Integer.parseInt(h.getText().toString()));
            refreshImage();
          } catch (Exception e) {
            toast("Некорректный размер");
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void startCrop() {
    enterTool(TOOL_CROP, "Обрезка: выделите/скорректируйте область · ✓ применить · ✕ отмена");
  }

  private void startPerspective() {
    enterTool(TOOL_PERSPECTIVE, "Перспектива: перетащите 4 угла · ✓ применить · ✕ отмена");
  }

  private void startDraw() {
    enterTool(TOOL_DRAW, "Рисунок: цвет/ширина в шапке · ↺/↻ штрих · ✓ применить · ✕ отмена");
  }

  private void startMeasure() {
    enterTool(TOOL_MEASURE, "Измерение: проведите линию · ✓ завершить · ✕ отмена");
  }

  private void startText() {
    if (engine.get() == null)
      return;
    if (textValue == null || textValue.isEmpty())
      textValue = "Текст";
    enterTool(TOOL_TEXT, "Текст: правьте строку и разместите поле · ✓ применить · ✕ отмена · v3");
    float def = engine.get().getWidth() / 12f;
    textSizeLabel.setText((int) def + "px");
    suppressTextWatcher = true;
    textInput.setText(textValue);
    textInput.setSelection(0, textInput.getText().length());
    suppressTextWatcher = false;
    colorSeek.setProgress(progressForColor(textColor));
    syncColorControls();
    pushTextParams();
    textInput.requestFocus();
    textInput.post(() -> {
      InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
      if (imm != null)
        imm.showSoftInput(textInput, InputMethodManager.SHOW_IMPLICIT);
    });
  }

  private void enterTool(int tool, String hint) {
    if (activeTool != TOOL_NONE)
      cancelTool();
    activeTool = tool;
    overlay.setMode(tool == TOOL_CROP ? EditorOverlayView.CROP
        : tool == TOOL_PERSPECTIVE ? EditorOverlayView.PERSPECTIVE
            : tool == TOOL_DRAW ? EditorOverlayView.DRAW
                : tool == TOOL_TEXT ? EditorOverlayView.TEXT : EditorOverlayView.MEASURE);
    syncOverlayMapping();
    if (getSupportActionBar() != null)
      getSupportActionBar().setTitle("");
    btnToolCancel.setVisibility(View.VISIBLE);
    btnToolApply.setVisibility(View.VISIBLE);

    if (cropSizeLabel != null) {
      cropSizeLabel.setVisibility(tool == TOOL_CROP ? View.VISIBLE : View.GONE);
      if (tool == TOOL_CROP) {
        Rect r = overlay.getCrop();
        cropSizeLabel.setText(r.width() + "/" + r.height());
      }
    }
    boolean isText = tool == TOOL_TEXT;
    boolean isDraw = tool == TOOL_DRAW;
    textSizeLabel.setVisibility(isText ? View.VISIBLE : View.GONE);
    btnRotate.setVisibility(isText ? View.VISIBLE : View.GONE);
    drawWidthLabel.setVisibility(isDraw ? View.VISIBLE : View.GONE);
    btnDrawUndo.setVisibility(isDraw ? View.VISIBLE : View.GONE);
    btnDrawRedo.setVisibility(isDraw ? View.VISIBLE : View.GONE);
    toolRow2.setVisibility((isText || isDraw) ? View.VISIBLE : View.GONE);
    textInput.setVisibility(isText ? View.VISIBLE : View.GONE);

    if (isDraw) {
      overlay.clearDraw();
      float defW = Math.max(4, engine.get().getWidth() / 200f);
      drawWidthLabel.setText((int) defW + "px");
      overlay.setDrawParams(textColor, defW);
      colorSeek.setProgress(progressForColor(textColor));
      updateColorChip();
    }

    image.post(this::syncOverlayMapping);
    invalidateOptionsMenu();
    toast(hint);
  }

  private void exitTool() {
    activeTool = TOOL_NONE;
    overlay.setMode(EditorOverlayView.NONE);
    btnToolCancel.setVisibility(View.GONE);
    btnToolApply.setVisibility(View.GONE);
    if (cropSizeLabel != null)
      cropSizeLabel.setVisibility(View.GONE);
    textSizeLabel.setVisibility(View.GONE);
    btnRotate.setVisibility(View.GONE);
    drawWidthLabel.setVisibility(View.GONE);
    btnDrawUndo.setVisibility(View.GONE);
    btnDrawRedo.setVisibility(View.GONE);
    toolRow2.setVisibility(View.GONE);
    InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
    if (imm != null)
      imm.hideSoftInputFromWindow(textInput.getWindowToken(), 0);
    if (getSupportActionBar() != null)
      getSupportActionBar().setTitle("🎨 Фоторедактор");
    image.post(this::syncOverlayMapping);
    invalidateOptionsMenu();
  }

  private void cancelTool() {
    exitTool();
  }

  private void applyTool() {
    int t = activeTool;
    if (t == TOOL_CROP) {
      engine.crop(overlay.getCrop());
      exitTool();
      refreshImage();
    } else if (t == TOOL_PERSPECTIVE) {
      engine.perspective(overlay.getQuad());
      exitTool();
      refreshImage();
    } else if (t == TOOL_DRAW) {
      Bitmap b = engine.get();
      if (b != null && overlay.canDrawUndo()) {
        Bitmap stamp = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(stamp);
        overlay.renderDrawTo(c);
        engine.overlay(stamp, 0, 0);
        stamp.recycle();
      }
      exitTool();
      refreshImage();
    } else if (t == TOOL_MEASURE) {
      String m = overlay.getMeasureText();
      if (m != null && !m.isEmpty()) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(
            CLIPBOARD_SERVICE);
        if (cm != null)
          cm.setPrimaryClip(android.content.ClipData.newPlainText("measure", m));
        toast("📏 " + m + " — скопировано");
      }
      exitTool();
    } else if (t == TOOL_TEXT) {
      if (textValue == null || textValue.trim().isEmpty()) {
        toast("Пустой текст");
        return;
      }
      Rect r = overlay.getTextRect();
      engine.drawText(textValue, (r.left + r.right) / 2f, (r.top + r.bottom) / 2f, parseSizeLabel(),
          textColor, textDeg);
      exitTool();
      refreshImage();
    } else
      exitTool();
  }

  @Override
  public void onBackPressed() {
    if (activeTool != TOOL_NONE)
      cancelTool();
    else
      super.onBackPressed();
  }

  private void askCropSize() {
    if (activeTool != TOOL_CROP)
      return;
    final int maxW = overlay.getBitmapWidth(), maxH = overlay.getBitmapHeight();
    if (maxW <= 0 || maxH <= 0) {
      toast("Изображение не готово");
      return;
    }
    Rect cur = overlay.getCrop();

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    int p = dp(16);
    root.setPadding(p, p, p, p);

    TextView hint = new TextView(this);
    hint.setText("Кадр: " + maxW + " × " + maxH + " px");
    hint.setTextColor(getColor(R.color.text_secondary));
    hint.setTextSize(12);
    hint.setPadding(0, 0, 0, dp(10));
    root.addView(hint);

    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);

    final EditText wIn = new EditText(this);
    wIn.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    wIn.setText(String.valueOf(cur.width()));
    wIn.setSelection(0, wIn.getText().length());
    wIn.setLayoutParams(
        new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

    TextView slash = new TextView(this);
    slash.setText(" / ");
    slash.setTextColor(getColor(R.color.text_primary));
    slash.setTextSize(18);

    final EditText hIn = new EditText(this);
    hIn.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    hIn.setText(String.valueOf(cur.height()));
    hIn.setSelection(0, hIn.getText().length());
    hIn.setLayoutParams(
        new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

    row.addView(wIn);
    row.addView(slash);
    row.addView(hIn);
    root.addView(row);

    new AlertDialog.Builder(this).setTitle("Размер участка (Ш/В)").setView(root)
        .setPositiveButton("Применить", (d, which) -> {
          try {
            int w = Integer.parseInt(wIn.getText().toString().trim());
            int h = Integer.parseInt(hIn.getText().toString().trim());
            if (w < 1 || h < 1) {
              toast("Введите размер больше нуля");
              return;
            }
            overlay.setCropSize(w, h);
          } catch (Exception e) {
            toast("Некорректный размер");
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void pushTextParams() {
    overlay.setTextParams(textValue, parseSizeLabel(), textColor, textDeg);
  }

  private float parseSizeLabel() {
    try {
      return Float.parseFloat(textSizeLabel.getText().toString().replace("px", "").trim());
    } catch (Exception e) {
      return engine.get() != null ? engine.get().getWidth() / 12f : 48;
    }
  }

  private void askTextSize() {
    EditText in = new EditText(this);
    in.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    in.setText(String.valueOf((int) parseSizeLabel()));
    new AlertDialog.Builder(this).setTitle("Размер шрифта (px)").setView(in)
        .setPositiveButton("OK", (d, w) -> {
          try {
            int s = Integer.parseInt(in.getText().toString().trim());
            if (s > 0) {
              textSizeLabel.setText(s + "px");
              pushTextParams();
            }
          } catch (Exception ignored) {
          }
        }).setNegativeButton("Отмена", null).show();
  }

  /** 0 = белый, 1..360 = радуга, 361 = чёрный. */
  private int colorForProgress(int p) {
    if (p <= 0)
      return 0xFFFFFFFF;
    if (p >= 361)
      return 0xFF000000;
    return android.graphics.Color.HSVToColor(new float[] { (p - 1) % 360, 1f, 1f });
  }

  private int progressForColor(int c) {
    if (c == 0xFFFFFFFF)
      return 0;
    if (c == 0xFF000000)
      return 361;
    float[] hsv = new float[3];
    android.graphics.Color.colorToHSV(c, hsv);
    if (hsv[1] < 0.02f)
      return 361; // чёрный/серый цвет — к чёрному краю, а не к красному
    return (int) hsv[0] + 1;
  }

  private void setupToolRows() {
    android.widget.Toolbar toolbar = findViewById(R.id.ie_toolbar);

    toolRow2.removeView(btnRotate);
    android.widget.Toolbar.LayoutParams lpRot = new android.widget.Toolbar.LayoutParams(dp(40),
        dp(40), Gravity.START);
    lpRot.leftMargin = dp(8);
    toolbar.addView(btnRotate, lpRot);
    btnRotate.setVisibility(View.GONE);

    toolRow2.removeAllViews();
    LinearLayout.LayoutParams lpSeek = new LinearLayout.LayoutParams(dp(110),
        LinearLayout.LayoutParams.WRAP_CONTENT);
    lpSeek.leftMargin = dp(4);
    toolRow2.addView(colorSeek, lpSeek);

    LinearLayout.LayoutParams lpChip = new LinearLayout.LayoutParams(dp(22), dp(22));
    lpChip.leftMargin = dp(8);
    toolRow2.addView(colorChip, lpChip);

    LinearLayout.LayoutParams lpText = new LinearLayout.LayoutParams(0,
        LinearLayout.LayoutParams.WRAP_CONTENT, 1);
    lpText.leftMargin = dp(8);
    toolRow2.addView(textInput, lpText);

    // ★ снимаем ВСЕ тема-tint'ы: иначе тёмная тема перекрашивает наши drawable
    colorChip.setBackgroundTintList(null);
    colorSeek.setThumbTintList(null);
    colorSeek.setProgressTintList(null);
    colorSeek.setProgressBackgroundTintList(null);
    colorSeek.setSplitTrack(false); // thumb рисуется сплошным, без «прорези» шкалой
  }

  private void applyTextColor(int color) {
    textColor = color;
    int border = contrastBorder(color);

    // 1) контрольный квадрат — BitmapDrawable: force dark не трогает битмапы
    int s = dp(22);
    Bitmap chipBmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
    Canvas cc = new Canvas(chipBmp);
    Paint cp = new Paint(Paint.ANTI_ALIAS_FLAG);
    cp.setColor(color);
    cc.drawRoundRect(0, 0, s, s, dp(4), dp(4), cp);
    cp.setStyle(Paint.Style.STROKE);
    cp.setStrokeWidth(dp(2));
    cp.setColor(border);
    cc.drawRoundRect(dp(1), dp(1), s - dp(1), s - dp(1), dp(4), dp(4), cp);
    colorChip.setBackgroundTintList(null);
    colorChip.setBackground(new android.graphics.drawable.BitmapDrawable(getResources(), chipBmp));

    // 2) «капля» бегунка — тоже растровая
    int t = dp(20);
    Bitmap thumbBmp = Bitmap.createBitmap(t, t, Bitmap.Config.ARGB_8888);
    Canvas tc = new Canvas(thumbBmp);
    Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    tp.setColor(color);
    tc.drawCircle(t / 2f, t / 2f, t / 2f - dp(2), tp);
    tp.setStyle(Paint.Style.STROKE);
    tp.setStrokeWidth(dp(2));
    tp.setColor(border);
    tc.drawCircle(t / 2f, t / 2f, t / 2f - dp(2), tp);
    colorSeek.setThumbTintList(null);
    colorSeek.setThumb(new android.graphics.drawable.BitmapDrawable(getResources(), thumbBmp));

    // 3) шкала — явный LayerDrawable, tint'ы сняты, force dark запрещён на view
    GradientDrawable trackBg = new GradientDrawable();
    trackBg.setShape(GradientDrawable.RECTANGLE);
    trackBg.setCornerRadius(dp(3));
    trackBg.setColor(0xFF808080);
    trackBg.setSize(1, dp(6));
    GradientDrawable trackFg = new GradientDrawable();
    trackFg.setShape(GradientDrawable.RECTANGLE);
    trackFg.setCornerRadius(dp(3));
    trackFg.setColor(color);
    trackFg.setSize(1, dp(6));
    android.graphics.drawable.ClipDrawable clip = new android.graphics.drawable.ClipDrawable(
        trackFg, Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL);
    android.graphics.drawable.LayerDrawable track = new android.graphics.drawable.LayerDrawable(
        new android.graphics.drawable.Drawable[] { trackBg, clip });
    track.setId(0, android.R.id.background);
    track.setId(1, android.R.id.progress);
    colorSeek.setProgressTintList(null);
    colorSeek.setProgressBackgroundTintList(null);
    colorSeek.setProgressDrawable(track);

    // 4) предпросмотр — тот же цвет для активного инструмента
    if (activeTool == TOOL_DRAW)
      overlay.setDrawParams(color, parseDrawWidth());
    else
      overlay.setTextParams(textValue, parseSizeLabel(), color, textDeg);
  }

  private float parseDrawWidth() {
    try {
      return Float.parseFloat(drawWidthLabel.getText().toString().replace("px", "").trim());
    } catch (Exception e) {
      return engine.get() != null ? Math.max(4, engine.get().getWidth() / 200f) : 8;
    }
  }

  private void askDrawWidth() {
    EditText in = new EditText(this);
    in.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    in.setText(String.valueOf((int) parseDrawWidth()));
    new AlertDialog.Builder(this).setTitle("Ширина линии (px)").setView(in)
        .setPositiveButton("OK", (d, w) -> {
          try {
            int s = Integer.parseInt(in.getText().toString().trim());
            if (s > 0) {
              drawWidthLabel.setText(s + "px");
              overlay.setDrawParams(textColor, s);
            }
          } catch (Exception ignored) {
          }
        }).setNegativeButton("Отмена", null).show();
  }

  /** Контрастная рамка: тёмная для светлого цвета, светлая для тёмного. */
  private int contrastBorder(int c) {
    double lum = 0.299 * android.graphics.Color.red(c) + 0.587 * android.graphics.Color.green(c)
        + 0.114 * android.graphics.Color.blue(c);
    return lum > 128 ? 0xFF000000 : 0xFFFFFFFF;
  }

  private void updateColorChip() {
    applyTextColor(textColor);
  }

  /** Синхронизация цвета: индикатор, бегунок, шкала и поле ввода показывают один и тот же цвет. */
  private void syncColorControls() {
    // Рамка контрастна ЗАЛИВКЕ (не фону): на белом квадрате — тёмная, на чёрном — светлая.
    // Так белый и чёрный читаются на любой теме: и на тёмной, и на светлой панели.
    int stroke = isLightColor(textColor) ? 0xFF4A5568 : 0xFFCBD5E0;

    GradientDrawable chip = new GradientDrawable();
    chip.setShape(GradientDrawable.RECTANGLE);
    chip.setCornerRadius(dp(4));
    chip.setColor(textColor);
    chip.setStroke(dp(2), stroke);
    colorChip.setBackground(chip);

    // бегунок рисуем сами (GradientDrawable-овал): он не зависит от темы, стиля и OEM,
    // поэтому цвет всегда совпадает с выбором
    if (colorThumb == null) {
      colorThumb = new GradientDrawable();
      colorThumb.setShape(GradientDrawable.OVAL);
      colorThumb.setSize(dp(18), dp(18));
      colorSeek.setThumb(colorThumb);
    }
    colorThumb.setColor(textColor);
    colorThumb.setStroke(dp(2), stroke);
    colorSeek.invalidate();

    // шкала — своя полоса «белый → цвета → чёрный» по той же формуле, что и выбор цвета
    if (colorScale == null)
      colorScale = buildColorScale();
    colorSeek.setProgressDrawable(colorScale);

    syncTextInputColor();
  }

  /** ★ Запрет принудительного затемнения (Android forceDark / MIUI dark mode для приложений). */
  private void disableForceDark() {
    if (android.os.Build.VERSION.SDK_INT < 29)
      return;
    getWindow().getDecorView().setForceDarkAllowed(false);
    View[] views = { image, overlay, colorChip, colorSeek, toolRow2, findViewById(R.id.ie_toolbar),
        panel, panelScroll, drawWidthLabel, btnDrawUndo, btnDrawRedo };
    for (View v : views)
      if (v != null)
        v.setForceDarkAllowed(false);
  }

  private boolean isNightMode() {
    return (getResources().getConfiguration().uiMode
        & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
  }

  private boolean isLightColor(int c) {
    float lum = (android.graphics.Color.red(c) * 0.299f + android.graphics.Color.green(c) * 0.587f
        + android.graphics.Color.blue(c) * 0.114f) / 255f;
    return lum > 0.5f;
  }

  /**
   * Полоса шкалы: слева белый, в середине цвета, справа чёрный; вокруг — нейтральная кайма, чтобы белое и чёрное крыло шкалы было видно и на светлой, и на тёмной панели.
   */
  private BitmapDrawable buildColorScale() {
    int w = 256, h = 8;
    Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas cv = new Canvas(bm);
    Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
    Path path = new Path();
    path.addRoundRect(new RectF(0, 0, w, h), h / 2f, h / 2f, Path.Direction.CW);
    cv.clipPath(path);
    for (int x = 0; x < w; x++) {
      pt.setColor(colorForProgress(Math.round(361f * x / (w - 1))));
      cv.drawLine(x, 0, x, h, pt);
    }
    // кайма: 1px по контуру
    pt = new Paint(Paint.ANTI_ALIAS_FLAG);
    pt.setStyle(Paint.Style.STROKE);
    pt.setStrokeWidth(1);
    pt.setColor(0xFF6B7280);
    cv.drawPath(path, pt);
    return new BitmapDrawable(getResources(), bm);
  }

  /** Поле ввода: цвет строки — выбранный цвет; фон поля — контрастный ему, чтобы текст читался. */
  private void syncTextInputColor() {
    if (textInput == null)
      return;
    float lum = (android.graphics.Color.red(textColor) * 0.299f
        + android.graphics.Color.green(textColor) * 0.587f
        + android.graphics.Color.blue(textColor) * 0.114f) / 255f;
    boolean light = lum > 0.5f;
    textInput.setTextColor(textColor);
    textInput.setHintTextColor(0x80808080);
    textInput.setBackgroundColor(light ? 0xFF20242E : 0xFFF2F5F9);
  }

  private void showFaces() {
    Rect[] faces = engine.detectFaces();
    if (faces.length == 0) {
      toast("Лица не найдены");
      return;
    }
    Bitmap b = engine.get();
    Bitmap stamp = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(stamp);
    Paint p = new Paint();
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(4);
    p.setColor(0xFF00FF00);
    for (Rect r : faces)
      c.drawRect(r, p);
    engine.overlay(stamp, 0, 0);
    stamp.recycle();
    refreshImage();
    toast("Найдено лиц: " + faces.length);
  }

  // ==================== Сохранение ====================

  private void save() {
    if (engine.get() == null)
      return;
    saveDir = resolveSaveDir();
    if (saveDir == null || !saveDir.isDirectory()) {
      toast("Папка недоступна");
      return;
    }
    try {
      Intent i = new Intent(this, FileManagerActivity.class);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
      i.putExtra(FileManagerActivity.EXTRA_PICK_EXTENSIONS, ImageDocuments.EXTENSIONS);
      i.putExtra(FileManagerActivity.EXTRA_START_DIR, saveDir.getAbsolutePath());
      startActivityForResult(i, REQ_SAVE_PICK);
    } catch (Exception e) {
      toast("Не удалось открыть папку: " + e.getMessage());
    }
  }

  private File resolveSaveDir() {
    if (sourceFile != null && sourceFile.getParentFile() != null
        && sourceFile.getParentFile().isDirectory())
      return sourceFile.getParentFile();
    File dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
    return dir != null ? dir : getFilesDir();
  }

  private String defaultCopyName() {
    String src = sourceFile != null ? sourceFile.getName() : "image.png";
    int dot = src.lastIndexOf('.');
    String base = dot > 0 ? src.substring(0, dot) : src;
    String ext = dot > 0 ? src.substring(dot) : ".png";

    base = base.replaceAll("\\(\\d+\\)$", "");
    for (int n = 1; n < 1000; n++) {
      String candidate = base + "(" + n + ")" + ext;
      if (!new File(saveDir, candidate).exists())
        return candidate;
    }
    return base + "(" + System.currentTimeMillis() + ")" + ext;
  }

  private void askSaveName(String name) {
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    int p = dp(16);
    root.setPadding(p, p, p, p);

    TextView path = new TextView(this);
    path.setText("📁 " + saveDir.getAbsolutePath());
    path.setTextColor(getColor(R.color.text_secondary));
    path.setTextSize(12);
    path.setPadding(0, 0, 0, dp(10));
    root.addView(path);

    final EditText input = new EditText(this);
    input.setText(name);
    int dot = name.lastIndexOf('.');
    input.setSelection(0, dot > 0 ? dot : name.length());
    root.addView(input);

    new AlertDialog.Builder(this).setTitle("Сохранить изображение").setView(root)
        .setPositiveButton("Сохранить", (d, w) -> {
          String n = input.getText().toString().trim();
          if (n.isEmpty()) {
            toast("Введите имя");
            return;
          }
          if (!n.contains("."))
            n += ".png";
          final File target = new File(saveDir, n);
          if (target.exists()) {
            new AlertDialog.Builder(this).setTitle("Файл существует")
                .setMessage("«" + n + "» уже есть в этой папке.\nЗаменить его новым изображением?")
                .setPositiveButton("Заменить", (d2, w2) -> writeBitmap(target))
                .setNegativeButton("Отмена", null).show();
          } else
            writeBitmap(target);
        }).setNegativeButton("Отмена", null).show();
  }

  private void writeBitmap(File target) {
    Bitmap b = engine.get();
    if (b == null)
      return;
    String lower = target.getName().toLowerCase();
    Bitmap.CompressFormat fmt = lower.endsWith(".png") ? Bitmap.CompressFormat.PNG
        : lower.endsWith(".webp") ? Bitmap.CompressFormat.WEBP : Bitmap.CompressFormat.JPEG;
    try (FileOutputStream os = new FileOutputStream(target)) {
      b.compress(fmt, fmt == Bitmap.CompressFormat.JPEG ? 95 : 100, os);
      toast("✅ Сохранено: " + target.getName());
    } catch (Exception e) {
      toast("Ошибка сохранения: " + e.getMessage());
    }
  }

  // ==================== Меню верхней панели ====================

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_image_editor, menu);
    return true;
  }

  @Override
  public boolean onPrepareOptionsMenu(Menu menu) {
    boolean hasImage = engine.get() != null;
    boolean tool = activeTool != TOOL_NONE;
    MenuItem undo = menu.findItem(R.id.ie_action_undo);
    MenuItem redo = menu.findItem(R.id.ie_action_redo);
    MenuItem save = menu.findItem(R.id.ie_action_save);
    if (undo != null) {
      undo.setVisible(hasImage && !tool);
      undo.setEnabled(engine.canUndo());
    }
    if (redo != null) {
      redo.setVisible(hasImage && !tool);
      redo.setEnabled(engine.canRedo());
    }
    if (save != null)
      save.setVisible(hasImage && !tool);
    return super.onPrepareOptionsMenu(menu);
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    int id = item.getItemId();
    if (id == android.R.id.home) {
      finish();
      return true;
    }
    if (id == R.id.ie_action_undo) {
      engine.undo();
      refreshImage();
      return true;
    }
    if (id == R.id.ie_action_redo) {
      engine.redo();
      refreshImage();
      return true;
    }
    if (id == R.id.ie_action_save) {
      save();
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  // ==================== Хелперы ====================

  private int dp(int v) {
    return Math.round(v * getResources().getDisplayMetrics().density);
  }

  private void toast(String m) {
    Toast.makeText(this, m, Toast.LENGTH_SHORT).show();
  }
}
