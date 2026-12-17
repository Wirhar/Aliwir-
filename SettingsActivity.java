package com.example.aliwir;

import android.Manifest;
import android.app.AlertDialog;
import android.app.UiModeManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Настройки: тема, название в шапке главной, разрешения. Включение runtime-разрешений — системным запросом; отключение и «все файлы» — через системные настройки (приложение не может отозвать их само).
 */
public class SettingsActivity extends BaseActivity {

  private static final String TAG = "SettingsActivity";
  public static final String PREFS = "aliwir_settings";
  private static final String KEY_THEME = "theme_mode"; // 0=системная,1=светлая,2=тёмная
  public static final String KEY_HEADER = "header_title";
  public static final String DEFAULT_HEADER = "Aliwir";

  private static final int REQ_PERMS = 4801;

  private static final int K_ALL_FILES = 0, K_STORAGE = 1, K_PHOTOS = 2, K_VIDEOS = 3, K_AUDIO = 4,
      K_NEARBY = 5, K_NOTIF = 6;

  private RadioGroup themeGroup;
  private boolean applying = false;
  private TextView tvHeaderValue;

  private RadioGroup logGroup;
  private TextView tvLogPath;
  private boolean applyingLog = false;

  private Switch swAllFiles, swStorage, swPhotos, swVideos, swAudio, swNearby, swNotif;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_settings);

    ImageButton back = findViewById(R.id.settings_btn_back);
    back.setOnClickListener(v -> finish());

    // ---- Тема ----
    themeGroup = findViewById(R.id.settings_theme_group);
    selectCurrentTheme();
    themeGroup.setOnCheckedChangeListener((g, id) -> {
      if (applying)
        return;
      int mode = id == R.id.theme_light ? 1 : id == R.id.theme_dark ? 2 : 0;
      applyTheme(mode);
    });

    // ---- Название в шапке ----
    tvHeaderValue = findViewById(R.id.tv_header_value);
    LinearLayout rowHeader = findViewById(R.id.row_header_title);
    tvHeaderValue.setText(getHeaderTitle());
    rowHeader.setOnClickListener(v -> askHeaderTitle());

    // ---- Разрешения ----
    swAllFiles = findViewById(R.id.sw_all_files);
    swStorage = findViewById(R.id.sw_storage_legacy);
    swPhotos = findViewById(R.id.sw_photos);
    swVideos = findViewById(R.id.sw_videos);
    swAudio = findViewById(R.id.sw_audio);
    swNearby = findViewById(R.id.sw_nearby);
    swNotif = findViewById(R.id.sw_notifications);

    bind(swAllFiles, K_ALL_FILES);
    bind(swStorage, K_STORAGE);
    bind(swPhotos, K_PHOTOS);
    bind(swVideos, K_VIDEOS);
    bind(swAudio, K_AUDIO);
    bind(swNearby, K_NEARBY);
    bind(swNotif, K_NOTIF);

    applyVisibility();
    refreshPermissions();

    // ---- Место хранения логов ----
    logGroup = findViewById(R.id.settings_log_group);
    tvLogPath = findViewById(R.id.tv_log_path);
    selectLogLocation();
    logGroup.setOnCheckedChangeListener((g, id) -> {
      if (applyingLog)
        return;
      String loc = id == R.id.log_internal ? MealseLogger.LOG_LOC_INTERNAL
          : MealseLogger.LOG_LOC_EXTERNAL;
      applyLogLocation(loc);
    });
  }

  @Override
  protected void onResume() {
    super.onResume();
    refreshPermissions();
    tvHeaderValue.setText(getHeaderTitle());
    updateLogPath();
  }

  // ================= Тема =================

  private void selectCurrentTheme() {
    applying = true;
    int mode = prefs().getInt(KEY_THEME, 0);
    if (mode == 1)
      themeGroup.check(R.id.theme_light);
    else if (mode == 2)
      themeGroup.check(R.id.theme_dark);
    else
      themeGroup.check(R.id.theme_system);
    applying = false;
  }

  private void applyTheme(int mode) {
    prefs().edit().putInt(KEY_THEME, mode).apply();
    boolean ok = false;
    if (Build.VERSION.SDK_INT >= 31) {
      try {
        UiModeManager um = (UiModeManager) getSystemService(Context.UI_MODE_SERVICE);
        if (um != null) {
          int night = mode == 1 ? UiModeManager.MODE_NIGHT_NO
              : mode == 2 ? UiModeManager.MODE_NIGHT_YES : UiModeManager.MODE_NIGHT_AUTO;
          um.setApplicationNightMode(night);
          ok = true;
        }
      } catch (Throwable t) {
        Log.w(TAG, "setApplicationNightMode: " + t.getMessage());
      }
    }
    if (!ok)
      Toast.makeText(this, "Тема применена внутри приложения", Toast.LENGTH_SHORT).show();
    recreate();
  }

  // ================= Название в шапке =================

  private String getHeaderTitle() {
    return prefs().getString(KEY_HEADER, DEFAULT_HEADER);
  }

  private void askHeaderTitle() {
    EditText input = new EditText(this);
    input.setText(getHeaderTitle());
    input.setSelection(0, input.getText().length());
    new AlertDialog.Builder(this).setTitle("Название в шапке главной").setView(input)
        .setPositiveButton("Сохранить", (d, w) -> {
          String name = input.getText().toString().trim();
          if (name.isEmpty())
            name = DEFAULT_HEADER;
          prefs().edit().putString(KEY_HEADER, name).apply();
          tvHeaderValue.setText(name);
          Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show();
        }).setNeutralButton("По умолчанию", (d, w) -> {
          prefs().edit().putString(KEY_HEADER, DEFAULT_HEADER).apply();
          tvHeaderValue.setText(DEFAULT_HEADER);
        }).setNegativeButton("Отмена", null).show();
  }

  // ================= Разрешения =================

  private void applyVisibility() {
    boolean r = Build.VERSION.SDK_INT >= 30;
    boolean t33 = Build.VERSION.SDK_INT >= 33;
    row(swAllFiles).setVisibility(r ? View.VISIBLE : View.GONE);
    row(swStorage).setVisibility(t33 ? View.GONE : View.VISIBLE);
    row(swPhotos).setVisibility(t33 ? View.VISIBLE : View.GONE);
    row(swVideos).setVisibility(t33 ? View.VISIBLE : View.GONE);
    row(swAudio).setVisibility(t33 ? View.VISIBLE : View.GONE);
    row(swNotif).setVisibility(t33 ? View.VISIBLE : View.GONE);
  }

  private View row(View sw) {
    return (View) sw.getParent();
  }

  private void bind(Switch sw, final int kind) {
    sw.setOnClickListener(v -> {
      boolean granted = isGrantedKind(kind);
      sw.setChecked(granted); // показываем фактическое состояние
      if (kind == K_ALL_FILES) {
        openAllFilesSettings();
        return;
      }
      String perm = permFor(kind);
      if (perm == null)
        return;
      if (!granted) {
        requestPermissions(new String[] { perm }, REQ_PERMS);
      } else {
        Toast.makeText(this, "Отключите разрешение в системных настройках", Toast.LENGTH_LONG)
            .show();
        openAppSettings();
      }
    });
  }

  private void refreshPermissions() {
    swAllFiles.setChecked(isGrantedKind(K_ALL_FILES));
    swStorage.setChecked(isGrantedKind(K_STORAGE));
    swPhotos.setChecked(isGrantedKind(K_PHOTOS));
    swVideos.setChecked(isGrantedKind(K_VIDEOS));
    swAudio.setChecked(isGrantedKind(K_AUDIO));
    swNearby.setChecked(isGrantedKind(K_NEARBY));
    swNotif.setChecked(isGrantedKind(K_NOTIF));
  }

  private String permFor(int kind) {
    switch (kind) {
      case K_STORAGE:
        return Manifest.permission.READ_EXTERNAL_STORAGE;
      case K_PHOTOS:
        return Manifest.permission.READ_MEDIA_IMAGES;
      case K_VIDEOS:
        return Manifest.permission.READ_MEDIA_VIDEO;
      case K_AUDIO:
        return Manifest.permission.READ_MEDIA_AUDIO;
      case K_NEARBY:
        return Build.VERSION.SDK_INT >= 33 ? Manifest.permission.NEARBY_WIFI_DEVICES
            : Manifest.permission.ACCESS_FINE_LOCATION;
      case K_NOTIF:
        return Manifest.permission.POST_NOTIFICATIONS;
      default:
        return null;
    }
  }

  private boolean isGrantedKind(int kind) {
    if (kind == K_ALL_FILES) {
      return Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
    }
    String perm = permFor(kind);
    return perm != null && checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, String[] permissions,
      int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    if (requestCode == REQ_PERMS)
      refreshPermissions();
  }

  private void openAllFilesSettings() {
    try {
      Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
      i.setData(Uri.parse("package:" + getPackageName()));
      startActivity(i);
    } catch (Exception e) {
      try {
        startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
      } catch (Exception e2) {
        openAppSettings();
      }
    }
  }

  private void openAppSettings() {
    try {
      Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
      i.setData(Uri.parse("package:" + getPackageName()));
      startActivity(i);
    } catch (Exception e) {
      Toast.makeText(this, "Откройте настройки приложения вручную", Toast.LENGTH_LONG).show();
    }
  }

  private SharedPreferences prefs() {
    return getSharedPreferences(PREFS, MODE_PRIVATE);
  }

  private void selectLogLocation() {
    applyingLog = true;
    boolean internal = MealseLogger.isInternalLog(this);
    logGroup.check(internal ? R.id.log_internal : R.id.log_external);
    applyingLog = false;
    updateLogPath();
  }

  private void applyLogLocation(String loc) {
    prefs().edit().putString(MealseLogger.KEY_LOG_LOCATION, loc).apply();
    MealseLogger.resetAll(); // новые логи пойдут в выбранное место
    updateLogPath();
    Toast.makeText(this,
        "Логи: "
            + (MealseLogger.LOG_LOC_INTERNAL.equals(loc) ? "внутренняя память" : "внешняя память"),
        Toast.LENGTH_SHORT).show();
  }

  private void updateLogPath() {
    if (tvLogPath != null)
      tvLogPath.setText(MealseLogger.getLogDirPath(this));
  }
}