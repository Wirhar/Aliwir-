package com.example.aliwir;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Настройки виджета ежедневника (открывается из меню ежедневника → «📱 Виджет»):
 * включение/выключение, размер (число задач в списке), цветовая тема
 * (светлая/тёмная/акцентная/прозрачная), размер шрифта шапки,
 * кнопка «Добавить на главный экран» (requestPinAppWidget, Android 8+).
 * Любое изменение сразу применяется ко всем экземплярам виджета.
 */
public class DiaryWidgetSettingsActivity extends BaseActivity {

  private static final String TAG = "DiaryWidgetSettings";

  private Switch swEnabled;
  private RadioGroup sizeGroup;
  private RadioGroup themeGroup;
  private TextView tvHeaderSize;
  private boolean applying = false;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.diary_widget_settings);

    ImageButton back = findViewById(R.id.widget_settings_back);
    if (back != null) back.setOnClickListener(v -> finish());

    swEnabled = findViewById(R.id.sw_widget_enabled);
    sizeGroup = findViewById(R.id.widget_size_group);
    themeGroup = findViewById(R.id.widget_theme_group);
    tvHeaderSize = findViewById(R.id.tv_header_size);
    Button addBtn = findViewById(R.id.btn_widget_add_home);
    Button minus = findViewById(R.id.btn_header_size_minus);
    Button plus = findViewById(R.id.btn_header_size_plus);

    applyCurrentState();
    checkProviderRegistered();

    if (addBtn != null) addBtn.setOnClickListener(v -> addToHomeScreen());

    if (minus != null) {
      minus.setOnClickListener(v -> changeHeaderSize(-1));
    }
    if (plus != null) {
      plus.setOnClickListener(v -> changeHeaderSize(1));
    }

    if (swEnabled != null) {
      swEnabled.setOnCheckedChangeListener((b, checked) -> {
        if (applying) return;
        DiaryWidgetUpdater.setEnabled(this, checked);
        DiaryWidgetUpdater.updateAll(this);
        Toast.makeText(this, checked ? "Виджет включён" : "Виджет выключен", Toast.LENGTH_SHORT).show();
      });
    }
    if (sizeGroup != null) {
      sizeGroup.setOnCheckedChangeListener((g, id) -> {
        if (applying) return;
        int size = id == R.id.widget_size_s ? 0 : id == R.id.widget_size_l ? 2 : 1;
        DiaryWidgetUpdater.setSize(this, size);
        DiaryWidgetUpdater.updateAll(this);
      });
    }
    if (themeGroup != null) {
      themeGroup.setOnCheckedChangeListener((g, id) -> {
        if (applying) return;
        int theme = id == R.id.widget_theme_dark ? 1
            : id == R.id.widget_theme_accent ? 2
            : id == R.id.widget_theme_transparent ? 3 : 0;
        DiaryWidgetUpdater.setTheme(this, theme);
        DiaryWidgetUpdater.updateAll(this);
      });
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    applyCurrentState(); // настройки могли поменяться из другого экрана
  }

  /** Шаг размера шрифта шапки: −1 или +1 sp (диапазон 10–30). */
  private void changeHeaderSize(int delta) {
    if (applying) return;
    int current = DiaryWidgetUpdater.getHeaderSize(this);
    DiaryWidgetUpdater.setHeaderSize(this, current + delta);
    applyHeaderSizeLabel();
    DiaryWidgetUpdater.updateAll(this);
  }

  private void applyHeaderSizeLabel() {
    if (tvHeaderSize != null) {
      tvHeaderSize.setText(DiaryWidgetUpdater.getHeaderSize(this) + " sp");
    }
  }

  /**
   * Кнопка «Добавить на главный экран».
   * requestPinAppWidget показывает системный диалог закрепления виджета;
   * работает только из активного окна приложения и только если лончер
   * поддерживает запрос закрепления. Иначе — понятная инструкция вручную.
   */
  private void addToHomeScreen() {
    try {
      ComponentName provider = new ComponentName(this, DiaryWidget.class);
      AppWidgetManager mgr = AppWidgetManager.getInstance(this);
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && mgr.isRequestPinAppWidgetSupported()) {
        // После успешного закрепления провайдер получит APPWIDGET_UPDATE и сразу отрисуется
        Intent success = new Intent(this, DiaryWidget.class);
        success.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        PendingIntent cb = PendingIntent.getBroadcast(this, 3001, success,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        mgr.requestPinAppWidget(provider, null, cb);
      } else {
        String appName;
        try {
          appName = getPackageManager().getApplicationLabel(getApplicationInfo()).toString();
        } catch (Throwable t) {
          appName = getPackageName();
        }
        Toast.makeText(this,
            "Лончер не поддерживает автодобавление. Добавьте вручную: долгое нажатие "
                + "на главном экране → «Виджеты» → «" + appName + "»",
            Toast.LENGTH_LONG).show();
      }
    } catch (Throwable t) {
      MealseLogger.get(this, TAG).logError("addToHomeScreen", t);
    }
  }

  /**
   * Диагностика: зарегистрирован ли провайдер виджета и объявлена ли
   * служба списка. Если служба не объявлена — виджет на экране покажет
   * «Не удалось загрузить виджет» (списку неоткуда брать данные).
   */
  private void checkProviderRegistered() {
    try {
      AppWidgetManager mgr = AppWidgetManager.getInstance(this);
      ComponentName me = new ComponentName(this, DiaryWidget.class);
      boolean registered = false;
      for (AppWidgetProviderInfo info : mgr.getInstalledProviders()) {
        if (me.equals(info.provider)) { registered = true; break; }
      }
      boolean serviceOk = getPackageManager().resolveService(
          new Intent(this, DiaryWidgetViewsService.class), 0) != null;
      if (!registered) {
        Toast.makeText(this,
            "⚠️ Виджет ещё не виден системе. Перезагрузите телефон и/или переустановите приложение",
            Toast.LENGTH_LONG).show();
      } else if (!serviceOk) {
        Toast.makeText(this,
            "❌ Служба списка виджета не объявлена в манифесте — добавьте <service> из ВИДЖЕТ.md (Правка 4)",
            Toast.LENGTH_LONG).show();
      } else {
        Toast.makeText(this,
            "✅ Виджет и служба списка зарегистрированы. Нажмите «Добавить на главный экран»",
            Toast.LENGTH_LONG).show();
      }
      MealseLogger.get(this, TAG).log("provider registered=" + registered + ", service declared=" + serviceOk);
    } catch (Throwable t) {
      MealseLogger.get(this, TAG).logError("checkProviderRegistered", t);
    }
  }

  /** Отражает сохранённые настройки (без перезапуска логики). */
  private void applyCurrentState() {
    applying = true;
    try {
      if (swEnabled != null) swEnabled.setChecked(DiaryWidgetUpdater.isEnabled(this));
      if (sizeGroup != null) {
        int size = DiaryWidgetUpdater.getSize(this);
        sizeGroup.check(size == 0 ? R.id.widget_size_s : size == 2 ? R.id.widget_size_l : R.id.widget_size_m);
      }
      if (themeGroup != null) {
        int theme = DiaryWidgetUpdater.getTheme(this);
        themeGroup.check(theme == 1 ? R.id.widget_theme_dark
            : theme == 2 ? R.id.widget_theme_accent
            : theme == 3 ? R.id.widget_theme_transparent : R.id.widget_theme_light);
      }
      applyHeaderSizeLabel();
    } finally {
      applying = false;
    }
  }
}
