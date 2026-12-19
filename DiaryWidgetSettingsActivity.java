package com.example.aliwir;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Настройки виджета ежедневника.
 *
 * ★ Палитра вместо тем: две одинаковые шкалы «белый → радуга (красный…фиолетовый) → чёрный». Дорожка бегунка рисуется градиентом той же палитры, ползунок подкрашивается выбранным цветом, ниже — живой предпросмотр (прямоугольник фона + текст). Прозрачность фона — отдельный ползунок, применяется и к предпросмотру. Размер шрифта шапки — свободный ввод целого (минимум 20); день и дата на 5 sp меньше; размер счётчика задач не меняется.
 */
public class DiaryWidgetSettingsActivity extends BaseActivity {

  private static final String TAG = "DiaryWidgetSettings";

  private Switch swEnabled;
  private SeekBar sbTextColor, sbBgColor, sbBgAlpha, sbHeaderSpacing;
  private TextView tvTextColor, tvBgColor, tvBgAlpha, tvContrastWarning;
  private ImageView ivPreviewBg;
  private ImageView ivPreviewTime, ivPreviewDay, ivPreviewDate, ivPreviewCount;
  private EditText etHeaderSize;
  private TextView tvHeaderSizeHint;
  private TextView tvHeaderSpacing;

  private MealseLogger log;
  private boolean applying = false;

  private android.graphics.drawable.GradientDrawable thumbText, thumbBg;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.diary_widget_settings);
    log = MealseLogger.get(this, TAG);
    log.log("onCreate");

    ImageButton back = findViewById(R.id.widget_settings_back);
    if (back != null)
      back.setOnClickListener(v -> finish());

    swEnabled = findViewById(R.id.sw_widget_enabled);
    sbTextColor = findViewById(R.id.sb_text_hue);
    sbBgColor = findViewById(R.id.sb_bg_hue);
    sbBgAlpha = findViewById(R.id.sb_bg_alpha);
    tvTextColor = findViewById(R.id.tv_text_color);
    tvBgColor = findViewById(R.id.tv_bg_color);
    tvBgAlpha = findViewById(R.id.tv_bg_alpha);
    tvContrastWarning = findViewById(R.id.tv_contrast_warning);
    ivPreviewBg = findViewById(R.id.iv_preview_bg);
    ivPreviewTime = findViewById(R.id.iv_preview_time);
    ivPreviewDay = findViewById(R.id.iv_preview_day);
    ivPreviewDate = findViewById(R.id.iv_preview_date);
    ivPreviewCount = findViewById(R.id.iv_preview_count);
    etHeaderSize = findViewById(R.id.et_header_size);
    tvHeaderSizeHint = findViewById(R.id.tv_header_size_hint);
    tvHeaderSpacing = findViewById(R.id.tv_header_spacing);
    sbHeaderSpacing = findViewById(R.id.sb_header_spacing);
    Button addBtn = findViewById(R.id.btn_widget_add_home);
    Button addLockBtn = findViewById(R.id.btn_widget_add_lock);
    Button applySize = findViewById(R.id.btn_header_size_apply);

    // ★ Дорожки-палитры рисуем программно (точный градиент белый→радуга→чёрный)
    // ★ Дорожки-палитры + цветные ползунки с обводкой
    setupPaletteBar(sbTextColor);
    setupPaletteBar(sbBgColor);

    applyCurrentState();
    checkProviderRegistered();

    if (addBtn != null)
      addBtn.setOnClickListener(v -> addToHomeScreen());

    if (addLockBtn != null)
      addLockBtn.setOnClickListener(v -> addToLockScreen());

    if (swEnabled != null) {
      swEnabled.setOnCheckedChangeListener((b, checked) -> {
        if (applying)
          return;
        DiaryWidgetUpdater.setEnabled(this, checked);
        DiaryWidgetUpdater.updateAll(this);
        Toast.makeText(this, checked ? "Виджет включён" : "Виджет выключен", Toast.LENGTH_SHORT)
            .show();
      });
    }

    // ---------- Цвет текста ----------
    if (sbTextColor != null) {
      sbTextColor.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
        @Override
        public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
          if (applying || !fromUser)
            return;
          DiaryWidgetUpdater.setTextIndex(DiaryWidgetSettingsActivity.this, p);
          updateColorLabels();
          updatePreview();
          DiaryWidgetUpdater.updateAll(DiaryWidgetSettingsActivity.this);
        }

        @Override
        public void onStartTrackingTouch(SeekBar sb) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar sb) {
          log.log("textIndex → " + sb.getProgress() + " ("
              + DiaryWidgetUpdater.colorName(sb.getProgress()) + ")");
        }
      });
    }

    // ---------- Цвет фона ----------
    if (sbBgColor != null) {
      sbBgColor.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
        @Override
        public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
          if (applying || !fromUser)
            return;
          DiaryWidgetUpdater.setBgIndex(DiaryWidgetSettingsActivity.this, p);
          updateColorLabels();
          updatePreview();
          DiaryWidgetUpdater.updateAll(DiaryWidgetSettingsActivity.this);
        }

        @Override
        public void onStartTrackingTouch(SeekBar sb) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar sb) {
          log.log("bgIndex → " + sb.getProgress() + " ("
              + DiaryWidgetUpdater.colorName(sb.getProgress()) + ")");
        }
      });
    }

    // ---------- Прозрачность фона ----------
    if (sbBgAlpha != null) {
      sbBgAlpha.setMax(DiaryWidgetUpdater.BG_ALPHA_MAX);
      sbBgAlpha.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
        @Override
        public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
          if (tvBgAlpha != null)
            tvBgAlpha.setText("Прозрачность фона: " + p + " %");
          if (applying || !fromUser)
            return;
          DiaryWidgetUpdater.setBgAlphaPercent(DiaryWidgetSettingsActivity.this, p);
          updatePreview();
          DiaryWidgetUpdater.updateAll(DiaryWidgetSettingsActivity.this);
        }

        @Override
        public void onStartTrackingTouch(SeekBar sb) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar sb) {
          log.log("bgAlpha → " + sb.getProgress() + "%");
        }
      });
    }

    // ---------- Размер шрифта шапки ----------
    if (applySize != null)
      applySize.setOnClickListener(v -> applyHeaderSizeFromInput());
    if (etHeaderSize != null) {
      etHeaderSize.setOnEditorActionListener((v, actionId, event) -> {
        boolean done = actionId == EditorInfo.IME_ACTION_DONE
            || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                && event.getAction() == KeyEvent.ACTION_DOWN);
        if (done) {
          applyHeaderSizeFromInput();
          return true;
        }
        return false;
      });
    }

    // ---------- Межстрочный интервал шапки ----------
    if (sbHeaderSpacing != null && tvHeaderSpacing != null) {
      sbHeaderSpacing
          .setMax(DiaryWidgetUpdater.HEADER_SPACING_MAX - DiaryWidgetUpdater.HEADER_SPACING_MIN);
      sbHeaderSpacing.setProgress(
          DiaryWidgetUpdater.getHeaderSpacing(this) - DiaryWidgetUpdater.HEADER_SPACING_MIN);
      tvHeaderSpacing
          .setText("Интервал строк шапки: " + DiaryWidgetUpdater.getHeaderSpacing(this) + " dp");
      sbHeaderSpacing.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
        @Override
        public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
          if (fromUser)
            DiaryWidgetUpdater.setHeaderSpacing(DiaryWidgetSettingsActivity.this,
                progress + DiaryWidgetUpdater.HEADER_SPACING_MIN);
          if (tvHeaderSpacing != null)
            tvHeaderSpacing.setText("Интервал строк шапки: "
                + DiaryWidgetUpdater.getHeaderSpacing(DiaryWidgetSettingsActivity.this) + " dp");
          updatePreview();
        }

        @Override
        public void onStartTrackingTouch(SeekBar sb) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar sb) {
          log.log("headerSpacing → " + (sb.getProgress() + DiaryWidgetUpdater.HEADER_SPACING_MIN)
              + " dp");
        }
      });
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    applyCurrentState();
  }

  // ============================================================
  // Дорожка-палитра
  // ============================================================

  /**
   * ★ Дорожка = градиент палитры, нарисованный ПРЯМОУГОЛЬНИКОМ. Скругление (drawRoundRect с r = h/2) срезало края в прозрачность, и сквозь них просвечивал фон — оба конца выглядели белыми. Возвращает ползунок-кружок, чтобы белый/чёрный были видны.
   */
  private android.graphics.drawable.GradientDrawable setupPaletteBar(SeekBar sb) {
    if (sb == null)
      return null;
    sb.setMax(DiaryWidgetUpdater.PALETTE_MAX);
    android.graphics.drawable.GradientDrawable thumb = null;
    try {
      int w = 1024;
      int h = dp(14);
      Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
      Canvas canvas = new Canvas(bmp);
      Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
      paint.setShader(new LinearGradient(0, 0, w, 0, DiaryWidgetUpdater.trackColors(),
          DiaryWidgetUpdater.trackPositions(), Shader.TileMode.CLAMP));
      canvas.drawRect(0, 0, w, h, paint); // ★ без скругления — края не срезаются

      sb.setProgressDrawable(new BitmapDrawable(getResources(), bmp));
      sb.setSplitTrack(false);
      sb.setMinimumHeight(dp(28));

      thumb = new android.graphics.drawable.GradientDrawable();
      thumb.setShape(android.graphics.drawable.GradientDrawable.OVAL);
      thumb.setSize(dp(24), dp(24));
      thumb.setStroke(dp(2), 0xFF808080); // обводка: виден и белый, и чёрный
      thumb.setColor(0xFFFFFFFF);
      sb.setThumb(thumb);
      sb.setThumbOffset(dp(12));
    } catch (Throwable t) {
      log.logError("setupPaletteBar", t);
    }
    return thumb;
  }

  private void updateColorLabels() {
    int ti = DiaryWidgetUpdater.getTextIndex(this);
    int bi = DiaryWidgetUpdater.getBgIndex(this);
    int tc = DiaryWidgetUpdater.paletteColor(ti);
    int bc = DiaryWidgetUpdater.paletteColor(bi);

    if (tvTextColor != null) {
      tvTextColor.setText(
          "Цвет текста: " + DiaryWidgetUpdater.colorName(ti) + "  " + DiaryWidgetUpdater.hex(tc));
    }
    if (tvBgColor != null) {
      tvBgColor.setText(
          "Цвет фона: " + DiaryWidgetUpdater.colorName(bi) + "  " + DiaryWidgetUpdater.hex(bc));
    }
    if (thumbText != null) {
      thumbText.setColor(tc);
    }
    if (thumbBg != null) {
      thumbBg.setColor(bc);
    }
    if (sbTextColor != null)
      sbTextColor.invalidate();
    if (sbBgColor != null)
      sbBgColor.invalidate();
  }

  // ============================================================
  // Подписи и предпросмотр
  // ============================================================

  private void updatePreview() {
    int text = DiaryWidgetUpdater.textColor(this);
    int sub = DiaryWidgetUpdater.subColor(this);
    int bg = DiaryWidgetUpdater.bgColor(this);
    int alphaPercent = DiaryWidgetUpdater.getBgAlphaPercent(this);
    int headerSize = DiaryWidgetUpdater.getHeaderSize(this);
    int subSize = DiaryWidgetUpdater.subHeaderSize(headerSize);
    int dateSize = Math.max(8, subSize - DiaryWidgetUpdater.HEADER_SUB_DELTA);

    // ★ межстрочный интервал: тот же, что и в виджете (встроен в битмапы,
    // может быть отрицательным — строки сближаются без обрезки букв)
    int spacingPx = (int) (DiaryWidgetUpdater.getHeaderSpacing(this)
        * getResources().getDisplayMetrics().density);

    if (ivPreviewBg != null) {
      ivPreviewBg.setImageResource(R.drawable.widget_preview_rect);
      ivPreviewBg.setColorFilter(bg);
      ivPreviewBg.setImageAlpha(alphaPercent * 255 / 100);
    }
    // ★ Предпросмотр рисуется тем же рендером, что и виджет: с обводкой цвета фона
    int bgOutline = DiaryWidgetUpdater.outlineColor(this);
    putPreviewText(ivPreviewTime,
        new SimpleDateFormat("HH:mm", new Locale("ru")).format(new Date()), text, headerSize, true,
        bgOutline, 0);
    putPreviewText(ivPreviewDay, new SimpleDateFormat("EEEE", new Locale("ru")).format(new Date()),
        sub, subSize, false, bgOutline, spacingPx);
    putPreviewText(ivPreviewDate,
        new SimpleDateFormat("d MMMM", new Locale("ru")).format(new Date()), text, dateSize, false,
        bgOutline, spacingPx);
    putPreviewText(ivPreviewCount, "3 задачи", sub, DiaryWidgetUpdater.COUNT_SP, false, bgOutline,
        spacingPx);

    if (tvContrastWarning != null) {
      tvContrastWarning
          .setVisibility(DiaryWidgetUpdater.isContrastRisky(this) ? View.VISIBLE : View.GONE);
    }
  }

  /**
   * ★ Предпросмотр: текст с обводкой через тот же рендер, что и в виджете. spacingPx — коррекция межстрочного интервала (px, может быть отрицательной).
   */
  private void putPreviewText(ImageView iv, String text, int fillColor, float sizeSp, boolean bold,
      int bgOutline, int spacingPx) {
    if (iv == null)
      return;
    Bitmap bmp = WidgetTextBitmap.render(this, text, sizeSp, fillColor, bgOutline, bold, 0,
        spacingPx);
    if (bmp != null)
      iv.setImageBitmap(bmp);
  }

  // ============================================================
  // Размер шрифта
  // ============================================================

  private void applyHeaderSizeFromInput() {
    if (etHeaderSize == null)
      return;
    String raw = etHeaderSize.getText().toString().trim();
    if (raw.isEmpty()) {
      Toast.makeText(this,
          "Введите целое число (минимум " + DiaryWidgetUpdater.HEADER_SIZE_MIN + ")",
          Toast.LENGTH_SHORT).show();
      return;
    }
    int value;
    try {
      value = Integer.parseInt(raw);
    } catch (NumberFormatException e) {
      Toast.makeText(this, "Только целые цифры", Toast.LENGTH_SHORT).show();
      return;
    }
    if (value < DiaryWidgetUpdater.HEADER_SIZE_MIN) {
      Toast.makeText(this, "Минимум " + DiaryWidgetUpdater.HEADER_SIZE_MIN + " sp",
          Toast.LENGTH_SHORT).show();
      value = DiaryWidgetUpdater.HEADER_SIZE_MIN;
    }
    if (value > DiaryWidgetUpdater.HEADER_SIZE_MAX) {
      Toast.makeText(this,
          "Максимум " + DiaryWidgetUpdater.HEADER_SIZE_MAX + " sp — значение ограничено",
          Toast.LENGTH_SHORT).show();
      value = DiaryWidgetUpdater.HEADER_SIZE_MAX;
    }

    DiaryWidgetUpdater.setHeaderSize(this, value);
    DiaryWidgetUpdater.updateAll(this);
    etHeaderSize.setText(String.valueOf(value));
    etHeaderSize.setSelection(etHeaderSize.getText().length());
    etHeaderSize.clearFocus();
    hideKeyboard();
    updateHeaderHint();
    updatePreview();
    log.log("headerSize → " + value);
    Toast.makeText(this,
        "Время " + value + " sp · день и дата " + DiaryWidgetUpdater.subHeaderSize(value) + " sp",
        Toast.LENGTH_SHORT).show();
  }

  private void updateHeaderHint() {
    if (tvHeaderSizeHint == null)
      return;
    int size = DiaryWidgetUpdater.getHeaderSize(this);
    tvHeaderSizeHint
        .setText("Время: " + size + " sp · день недели: " + DiaryWidgetUpdater.subHeaderSize(size)
            + " sp (на " + DiaryWidgetUpdater.HEADER_SUB_DELTA + " меньше) · дата: "
            + Math.max(8,
                DiaryWidgetUpdater.subHeaderSize(size) - DiaryWidgetUpdater.HEADER_SUB_DELTA)
            + " sp (на 10 меньше). Целое число, минимум " + DiaryWidgetUpdater.HEADER_SIZE_MIN
            + ". Размер счётчика задач не меняется.");
  }

  // ============================================================
  // Отражение сохранённых настроек
  // ============================================================

  private void applyCurrentState() {
    applying = true;
    try {
      if (swEnabled != null)
        swEnabled.setChecked(DiaryWidgetUpdater.isEnabled(this));
      if (sbTextColor != null)
        sbTextColor.setProgress(DiaryWidgetUpdater.getTextIndex(this));
      if (sbBgColor != null)
        sbBgColor.setProgress(DiaryWidgetUpdater.getBgIndex(this));

      int alpha = DiaryWidgetUpdater.getBgAlphaPercent(this);
      if (sbBgAlpha != null)
        sbBgAlpha.setProgress(alpha);
      if (tvBgAlpha != null)
        tvBgAlpha.setText("Прозрачность фона: " + alpha + " %");

      int size = DiaryWidgetUpdater.getHeaderSize(this);
      if (etHeaderSize != null)
        etHeaderSize.setText(String.valueOf(size));
      if (sbHeaderSpacing != null)
        sbHeaderSpacing.setProgress(
            DiaryWidgetUpdater.getHeaderSpacing(this) - DiaryWidgetUpdater.HEADER_SPACING_MIN);
      if (tvHeaderSpacing != null)
        tvHeaderSpacing
            .setText("Интервал строк шапки: " + DiaryWidgetUpdater.getHeaderSpacing(this) + " dp");

      updateHeaderHint();
      updateColorLabels();
      updatePreview();
    } finally {
      applying = false;
    }
  }

  // ============================================================
  // Добавление на рабочий стол
  // ============================================================

  private void addToHomeScreen() {
    try {
      ComponentName provider = new ComponentName(this, DiaryWidget.class);
      AppWidgetManager mgr = AppWidgetManager.getInstance(this);
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && mgr.isRequestPinAppWidgetSupported()) {
        Intent success = new Intent(this, DiaryWidget.class);
        success.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        PendingIntent cb = PendingIntent.getBroadcast(this, 3001, success,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        mgr.requestPinAppWidget(provider, null, cb);
        log.log("requestPinAppWidget отправлен");
      } else {
        Toast
            .makeText(this,
                "Лончер не поддерживает автодобавление. Добавьте вручную: "
                    + "долгое нажатие на главном экране → «Виджеты» → Aliwir",
                Toast.LENGTH_LONG)
            .show();
      }
    } catch (Throwable t) {
      log.logError("addToHomeScreen", t);
    }
  }

  private void checkProviderRegistered() {
    try {
      AppWidgetManager mgr = AppWidgetManager.getInstance(this);
      ComponentName me = new ComponentName(this, DiaryWidget.class);
      boolean registered = false;
      for (AppWidgetProviderInfo info : mgr.getInstalledProviders()) {
        if (me.equals(info.provider)) {
          registered = true;
          break;
        }
      }
      boolean serviceOk = getPackageManager()
          .resolveService(new Intent(this, DiaryWidgetViewsService.class), 0) != null;
      if (!registered) {
        Toast.makeText(this, "⚠️ Виджет ещё не виден системе. Перезагрузите телефон "
            + "и/или переустановите приложение", Toast.LENGTH_LONG).show();
      } else if (!serviceOk) {
        Toast.makeText(this, "❌ Служба списка виджета не объявлена в манифесте", Toast.LENGTH_LONG)
            .show();
      }
      log.log("provider registered=" + registered + ", service declared=" + serviceOk);
    } catch (Throwable t) {
      log.logError("checkProviderRegistered", t);
    }
  }

  private int dp(int v) {
    return Math.round(v * getResources().getDisplayMetrics().density);
  }

  // ============================================================
  // ★ Добавление на экран блокировки
  // ============================================================

  private void addToLockScreen() {
    log.log("addToLockScreen");

    if (!DiaryLockScreen.hasNotificationPermission(this)
        && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      requestPermissions(new String[] { android.Manifest.permission.POST_NOTIFICATIONS }, 3200);
      return; // карточку включим в onRequestPermissionsResult
    }

    DiaryLockScreen.setEnabled(this, true); // ★ публикует ровно один раз, тихо

    if (!DiaryLockScreen.hasNotificationPermission(this)) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        requestPermissions(new String[] { android.Manifest.permission.POST_NOTIFICATIONS }, 3200);
      }
    }
    DiaryLockScreen.update(this);
    DiaryWidgetUpdater.updateAll(this);

    // 2) Полноценный keyguard-виджет — если прошивка умеет
    boolean keyguard = DiaryLockScreen.keyguardDeclared(this);
    boolean modern = Build.VERSION.SDK_INT >= 36;

    String msg = "✅ Карточка ежедневника включена — она появится на заблокированном экране "
        + "среди уведомлений (живые часы + задачи дня).\n\n"
        + "Разрешите показ содержимого уведомлений на экране блокировки: "
        + "Настройки → Уведомления → Экран блокировки → «Показывать всё содержимое».\n\n"
        + (keyguard ? "Провайдер объявлен как keyguard-виджет. "
            : "⚠️ Система не приняла keyguard-категорию у провайдера. ")
        + (modern
            ? "Полноценные виджеты локскрина есть в Android 16 QPR2 и новее, но включаются "
                + "в самой прошивке: Настройки → Экран блокировки (Display & touch → Lock display) "
                + "→ Виджеты → добавьте «Ежедневник»."
            : "На этой версии Android полноценные виджеты локскрина недоступны — "
                + "работает вариант с карточкой.");

    new android.app.AlertDialog.Builder(this).setTitle("Виджет на экране блокировки")
        .setMessage(msg).setPositiveButton("Настройки блокировки", (d, w) -> {
          if (!DiaryLockScreen.openLockScreenWidgetSettings(this)) {
            DiaryLockScreen.openNotificationSettings(this);
          }
        })
        .setNeutralButton("Настройки уведомлений",
            (d, w) -> DiaryLockScreen.openNotificationSettings(this))
        .setNegativeButton("Закрыть", null).show();
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, String[] permissions,
      int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    if (requestCode == 3200) {
      boolean granted = grantResults.length > 0
          && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
      log.log("POST_NOTIFICATIONS granted=" + granted);
      if (granted)
        DiaryLockScreen.setEnabled(this, true);
      else
        Toast
            .makeText(this, "Без разрешения на уведомления карточка не появится", Toast.LENGTH_LONG)
            .show();
    }
  }
}
