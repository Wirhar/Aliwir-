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
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends BaseActivity {

    private static final String TAG = "SettingsActivity";
    public static final String PREFS = "aliwir_settings";
    private static final String KEY_THEME = "theme_mode";
    public static final String KEY_HEADER = "header_title";
    public static final String DEFAULT_HEADER = "Aliwir";
    private static final int REQ_PERMS = 4801;

    private static final int K_ALL_FILES = 0, K_STORAGE = 1, K_PHOTOS = 2,
            K_VIDEOS = 3, K_AUDIO = 4, K_NEARBY = 5, K_NOTIF = 6;

    private MealseLogger log;
    private RadioGroup themeGroup, logGroup;
    private TextView tvHeaderValue, tvLogPath;
    private boolean applying = false, applyingLog = false;
    private Switch swAllFiles, swStorage, swPhotos, swVideos, swAudio, swNearby, swNotif;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        log = MealseLogger.get(this, TAG);
        log.log("onCreate START");
        try {
            setContentView(R.layout.activity_settings);

            ImageButton back = findViewById(R.id.settings_btn_back);
            if (back != null) back.setOnClickListener(v -> finish());

            themeGroup = findViewById(R.id.settings_theme_group);
            if (themeGroup != null) {
                selectCurrentTheme();
                themeGroup.setOnCheckedChangeListener((g, id) -> {
                    if (applying) return;
                    int mode = id == R.id.theme_light ? 1 : id == R.id.theme_dark ? 2 : 0;
                    applyTheme(mode);
                });
            }

            tvHeaderValue = findViewById(R.id.tv_header_value);
            LinearLayout rowHeader = findViewById(R.id.row_header_title);
            if (tvHeaderValue != null) tvHeaderValue.setText(getHeaderTitle());
            if (rowHeader != null) rowHeader.setOnClickListener(v -> askHeaderTitle());

            swAllFiles = bindSwitch(R.id.sw_all_files, K_ALL_FILES);
            swStorage = bindSwitch(R.id.sw_storage_legacy, K_STORAGE);
            swPhotos = bindSwitch(R.id.sw_photos, K_PHOTOS);
            swVideos = bindSwitch(R.id.sw_videos, K_VIDEOS);
            swAudio = bindSwitch(R.id.sw_audio, K_AUDIO);
            swNearby = bindSwitch(R.id.sw_nearby, K_NEARBY);
            swNotif = bindSwitch(R.id.sw_notifications, K_NOTIF);
            applyVisibility();
            refreshPermissions();

            logGroup = findViewById(R.id.settings_log_group);
            tvLogPath = findViewById(R.id.tv_log_path);
            if (logGroup != null) {
                selectLogLocation();
                logGroup.setOnCheckedChangeListener((g, id) -> {
                    if (applyingLog) return;
                    applyLogLocation(id == R.id.log_internal
                        ? MealseLogger.LOG_LOC_INTERNAL : MealseLogger.LOG_LOC_EXTERNAL);
                });
            }
            updateLogPath();
            log.log("onCreate END");
        } catch (Throwable t) {
            log.logError("onCreate", t);
            Toast.makeText(this, "Ошибка настроек: " + t.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            refreshPermissions();
            if (tvHeaderValue != null) tvHeaderValue.setText(getHeaderTitle());
            updateLogPath();
        } catch (Throwable t) {
            log.logError("onResume", t);
        }
    }

    // ================= Тема =================
    private void selectCurrentTheme() {
        applying = true;
        int mode = prefs().getInt(KEY_THEME, 0);
        if (mode == 1) themeGroup.check(R.id.theme_light);
        else if (mode == 2) themeGroup.check(R.id.theme_dark);
        else themeGroup.check(R.id.theme_system);
        applying = false;
    }

    private void applyTheme(int mode) {
        prefs().edit().putInt(KEY_THEME, mode).apply();
        boolean ok = false;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                UiModeManager um = (UiModeManager) getSystemService(Context.UI_MODE_SERVICE);
                if (um != null) {
                    um.setApplicationNightMode(mode == 1 ? UiModeManager.MODE_NIGHT_NO
                        : mode == 2 ? UiModeManager.MODE_NIGHT_YES : UiModeManager.MODE_NIGHT_AUTO);
                    ok = true;
                }
            } catch (Throwable t) { log.warn("setApplicationNightMode: " + t.getMessage()); }
        }
        if (!ok) Toast.makeText(this, "Тема применена внутри приложения", Toast.LENGTH_SHORT).show();
        recreate();
    }

    // ================= Название =================
    private String getHeaderTitle() { return prefs().getString(KEY_HEADER, DEFAULT_HEADER); }

    private void askHeaderTitle() {
        EditText input = new EditText(this);
        input.setText(getHeaderTitle());
        input.setSelection(0, input.getText().length());
        new AlertDialog.Builder(this).setTitle("Название в шапке главной").setView(input)
            .setPositiveButton("Сохранить", (d, w) -> {
                String name = input.getText().toString().trim();
                if (name.isEmpty()) name = DEFAULT_HEADER;
                prefs().edit().putString(KEY_HEADER, name).apply();
                if (tvHeaderValue != null) tvHeaderValue.setText(name);
            })
            .setNeutralButton("По умолчанию", (d, w) -> {
                prefs().edit().putString(KEY_HEADER, DEFAULT_HEADER).apply();
                if (tvHeaderValue != null) tvHeaderValue.setText(DEFAULT_HEADER);
            })
            .setNegativeButton("Отмена", null).show();
    }

    // ================= Разрешения =================
    private Switch bindSwitch(int id, final int kind) {
        Switch sw = findViewById(id);
        if (sw == null) { log.warn("switch missing id=" + id); return null; }
        sw.setOnClickListener(v -> {
            boolean granted = isGrantedKind(kind);
            sw.setChecked(granted);
            if (kind == K_ALL_FILES) { openAllFilesSettings(); return; }
            String perm = permFor(kind);
            if (perm == null) return;
            if (!granted) {
                try { requestPermissions(new String[]{perm}, REQ_PERMS); }
                catch (Throwable t) { log.logError("requestPermissions", t); openAppSettings(); }
            } else {
                Toast.makeText(this, "Отключите разрешение в системных настройках", Toast.LENGTH_LONG).show();
                openAppSettings();
            }
        });
        return sw;
    }

    private void applyVisibility() {
        boolean r = Build.VERSION.SDK_INT >= 30, t33 = Build.VERSION.SDK_INT >= 33;
        setRow(swAllFiles, r);
        setRow(swStorage, !t33);
        setRow(swPhotos, t33);
        setRow(swVideos, t33);
        setRow(swAudio, t33);
        setRow(swNotif, t33);
    }

    private void setRow(Switch sw, boolean visible) {
        if (sw == null) return;
        View parent = (sw.getParent() instanceof View) ? (View) sw.getParent() : null;
        if (parent != null) parent.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void refreshPermissions() {
        setChecked(swAllFiles, K_ALL_FILES);
        setChecked(swStorage, K_STORAGE);
        setChecked(swPhotos, K_PHOTOS);
        setChecked(swVideos, K_VIDEOS);
        setChecked(swAudio, K_AUDIO);
        setChecked(swNearby, K_NEARBY);
        setChecked(swNotif, K_NOTIF);
    }

    private void setChecked(Switch sw, int kind) { if (sw != null) sw.setChecked(isGrantedKind(kind)); }

    private String permFor(int kind) {
        switch (kind) {
            case K_STORAGE: return Manifest.permission.READ_EXTERNAL_STORAGE;
            case K_PHOTOS: return Manifest.permission.READ_MEDIA_IMAGES;
            case K_VIDEOS: return Manifest.permission.READ_MEDIA_VIDEO;
            case K_AUDIO: return Manifest.permission.READ_MEDIA_AUDIO;
            case K_NEARBY: return Build.VERSION.SDK_INT >= 33
                    ? Manifest.permission.NEARBY_WIFI_DEVICES : Manifest.permission.ACCESS_FINE_LOCATION;
            case K_NOTIF: return Manifest.permission.POST_NOTIFICATIONS;
            default: return null;
        }
    }

    private boolean isGrantedKind(int kind) {
        try {
            if (kind == K_ALL_FILES)
                return Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
            String perm = permFor(kind);
            return perm != null && checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) { return false; }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMS) refreshPermissions();
    }

    private void openAllFilesSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
            catch (Exception e2) { openAppSettings(); }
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

    // ================= Логи =================
    private void selectLogLocation() {
        applyingLog = true;
        logGroup.check(MealseLogger.isInternalLog(this) ? R.id.log_internal : R.id.log_external);
        applyingLog = false;
    }

    private void applyLogLocation(String loc) {
        prefs().edit().putString(MealseLogger.KEY_LOG_LOCATION, loc).apply();
        try { MealseLogger.resetAll(); } catch (Throwable t) { log.warn("resetAll: " + t.getMessage()); }
        updateLogPath();
        Toast.makeText(this, "Логи: " + (MealseLogger.LOG_LOC_INTERNAL.equals(loc)
            ? "внутренняя память" : "внешняя память"), Toast.LENGTH_SHORT).show();
    }

    private void updateLogPath() {
        if (tvLogPath != null) tvLogPath.setText(MealseLogger.getLogDirPath(this));
    }

    private SharedPreferences prefs() { return getSharedPreferences(PREFS, MODE_PRIVATE); }
}