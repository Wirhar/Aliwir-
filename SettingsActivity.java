package com.example.aliwir;

import android.Manifest;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.UiModeManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.RingtoneManager;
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
 * Настройки: тема, название в шапке главной, разрешения, звук напоминаний, точные будильники.
 *
 * ★ Исправление «залипшего» разрешения: после двух отказов (или отключения тумблера в системных настройках) системный диалог больше не показывается, и requestPermissions() молча возвращает отказ. Теперь в этом состоянии переключатель сразу ведёт на нужную страницу системных настроек — уведомления открываются прямо на страницу «Уведомления» этого приложения.
 *
 * ★ Выбор мелодии напоминаний внутри приложения: строка «Звук напоминаний» открывает системный выбор мелодии, выбранное сразу применяется к каналу «Звуковые напоминания» (см. NotificationHelper). Ходить в системные настройки ради мелодии больше не нужно.
 */
public class SettingsActivity extends BaseActivity {

  private static final String TAG = "SettingsActivity";
  public static final String PREFS = "aliwir_settings";
  private static final String KEY_THEME = "theme_mode"; // 0=системная,1=светлая,2=тёмная
  public static final String KEY_HEADER = "header_title";
  public static final String DEFAULT_HEADER = "Aliwir";

  private static final int REQ_PERMS = 4801;
  private static final int REQ_RINGTONE = 4802;

  private static final int K_ALL_FILES = 0, K_STORAGE = 1, K_PHOTOS = 2, K_VIDEOS = 3, K_AUDIO = 4,
      K_NEARBY = 5, K_NOTIF = 6;

  private RadioGroup themeGroup;
  private boolean applying = false;
  private TextView tvHeaderValue;

  private RadioGroup logGroup;
  private TextView tvLogPath;
  private boolean applyingLog = false;

  private Switch swAllFiles, swStorage, swPhotos, swVideos, swAudio, swNearby, swNotif, swExact;
  private LinearLayout rowSound;
  private TextView tvSoundValue;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_settings);

    // ★ Раздел разрешений
    AppPermissions.render(this, findViewById(R.id.permissions_container));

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

    // ---- Звук напоминаний (мелодия ежедневника) ----
    rowSound = findViewById(R.id.row_sound_reminder);
    tvSoundValue = findViewById(R.id.tv_sound_value);
    if (rowSound != null) {
      rowSound.setOnClickListener(v -> onPickSound());
      updateSoundValue();
    }

    // ---- Точные будильники (напоминания срабатывают вовремя) ----
    swExact = findViewById(R.id.sw_exact_alarm);
    if (swExact != null) {
      swExact.setOnClickListener(v -> {
        boolean ok = alarmsAllowed();
        swExact.setChecked(ok);
        if (!ok) {
          try {
            Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
          } catch (Throwable t) {
            PermissionHelper.openAppSettings(this);
          }
        } else {
          Toast.makeText(this, "Отключите разрешение в системных настройках", Toast.LENGTH_LONG)
              .show();
          PermissionHelper.openAppSettings(this);
        }
      });
    }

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
    updateSoundValue();
    AppPermissions.render(this, findViewById(R.id.permissions_container));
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
    if (swExact != null)
      row(swExact).setVisibility(Build.VERSION.SDK_INT >= 31 ? View.VISIBLE : View.GONE);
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
      handlePermission(perm);
    });
  }

  /**
   * ★ Единая логика через PermissionHelper: - разрешение ещё не «запрещено навсегда» → системный диалог; - запрещено навсегда (два отказа / отключено в настройках) → прямой переход на страницу уведомлений этого приложения (для уведомлений) или на страницу приложения (для остальных).
   */
  private void handlePermission(String perm) {
    PermissionHelper.Action action = PermissionHelper.plan(this, perm);
    switch (action) {
      case GRANTED:
        // Разрешение включено; отозвать его само приложение не может.
        Toast.makeText(this, "Разрешение включено. Отключить можно только в системных настройках",
            Toast.LENGTH_LONG).show();
        PermissionHelper.openAppSettings(this);
        break;
      case REQUEST:
        PermissionHelper.markAsked(this, perm);
        requestPermissions(new String[] { perm }, REQ_PERMS);
        break;
      case OPEN_NOTIFICATION_SETTINGS:
        Toast.makeText(this,
            "Системный диалог больше не появится — включите «Уведомления» на открывшейся странице",
            Toast.LENGTH_LONG).show();
        PermissionHelper.openNotificationSettings(this);
        break;
      case OPEN_APP_SETTINGS:
      default:
        Toast.makeText(this,
            "Системный диалог больше не появится — включите разрешение на открывшейся странице",
            Toast.LENGTH_LONG).show();
        PermissionHelper.openAppSettings(this);
        break;
    }
  }

  private void refreshPermissions() {
    swAllFiles.setChecked(isGrantedKind(K_ALL_FILES));
    swStorage.setChecked(isGrantedKind(K_STORAGE));
    swPhotos.setChecked(isGrantedKind(K_PHOTOS));
    swVideos.setChecked(isGrantedKind(K_VIDEOS));
    swAudio.setChecked(isGrantedKind(K_AUDIO));
    swNearby.setChecked(isGrantedKind(K_NEARBY));
    swNotif.setChecked(isGrantedKind(K_NOTIF));
    if (swExact != null)
      swExact.setChecked(alarmsAllowed());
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

  /** Разрешены ли точные будильники (Android 12+; на старых версиях — всегда да). */
  private boolean alarmsAllowed() {
    if (Build.VERSION.SDK_INT < 31)
      return true;
    try {
      AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
      return am == null || am.canScheduleExactAlarms();
    } catch (Throwable t) {
      return true;
    }
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, String[] permissions,
      int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    if (requestCode == REQ_PERMS)
      refreshPermissions();
  }

  // ================= Звук напоминаний =================

  /** Выбор мелодии напоминаний внутри приложения, без походов в системные настройки. */
  private void onPickSound() {
    // Без разрешения на уведомления мелодия не прозвучит — сначала получаем разрешение
    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
        Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
      PermissionHelper.Action a = PermissionHelper.plan(this,
          Manifest.permission.POST_NOTIFICATIONS);
      if (a == PermissionHelper.Action.REQUEST) {
        PermissionHelper.markAsked(this, Manifest.permission.POST_NOTIFICATIONS);
        requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, REQ_PERMS);
      } else {
        Toast.makeText(this, "Сначала включите уведомления — открываю страницу настроек",
            Toast.LENGTH_LONG).show();
        if (a == PermissionHelper.Action.OPEN_NOTIFICATION_SETTINGS)
          PermissionHelper.openNotificationSettings(this);
        else
          PermissionHelper.openAppSettings(this);
      }
      return;
    }
    try {
      Intent i = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
      i.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION);
      i.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Звук напоминаний");
      i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
      i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true);
      Uri current = NotificationHelper.getReminderSound(this);
      if (current != null)
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current);
      startActivityForResult(i, REQ_RINGTONE);
    } catch (Throwable t) {
      // На редких прошивках системного выбора мелодии нет — открываем настройки уведомлений
      PermissionHelper.openNotificationSettings(this);
    }
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode == REQ_RINGTONE) {
      Uri picked = data != null ? data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
          : null;
      NotificationHelper.setReminderSound(this, picked); // null = «Без звука»
      updateSoundValue();
      Toast.makeText(this, "Звук напоминаний: " + NotificationHelper.getReminderSoundName(this),
          Toast.LENGTH_SHORT).show();
    }
  }

  private void updateSoundValue() {
    if (tvSoundValue != null)
      tvSoundValue.setText(NotificationHelper.getReminderSoundName(this));
  }

  // ================= Системные страницы =================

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
    PermissionHelper.openAppSettings(this);
  }

  private SharedPreferences prefs() {
    return getSharedPreferences(PREFS, MODE_PRIVATE);
  }

  // ================= Место хранения логов =================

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
