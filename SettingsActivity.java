package com.example.aliwir;

import android.app.UiModeManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.widget.ImageButton;
import android.widget.RadioGroup;
import android.widget.Toast;

/**
 * Настройки. На данном этапе — выбор темы (системная / светлая / тёмная).
 *
 * ★ Системно для этого приложения: UiModeManager.setApplicationNightMode (API 31+).
 * Режим персистится системой и применяется поверх системной темы только для
 * этого приложения. Если прошивка запрещает — меняем только локальную тему.
 */
public class SettingsActivity extends BaseActivity {

    private static final String TAG = "SettingsActivity";
    private static final String PREFS = "aliwir_settings";
    private static final String KEY_THEME = "theme_mode"; // 0=системная, 1=светлая, 2=тёмная

    private RadioGroup themeGroup;
    private boolean applying = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        ImageButton back = findViewById(R.id.settings_btn_back);
        back.setOnClickListener(v -> finish());

        themeGroup = findViewById(R.id.settings_theme_group);
        selectCurrentTheme();

        themeGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (applying) return;
            int mode;
            if (checkedId == R.id.theme_light) mode = 1;
            else if (checkedId == R.id.theme_dark) mode = 2;
            else mode = 0;
            applyTheme(mode);
        });
    }

    private void selectCurrentTheme() {
        applying = true;
        int mode = getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY_THEME, 0);
        if (mode == 1) themeGroup.check(R.id.theme_light);
        else if (mode == 2) themeGroup.check(R.id.theme_dark);
        else themeGroup.check(R.id.theme_system);
        applying = false;
    }

    private void applyTheme(int mode) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt(KEY_THEME, mode).apply();

        boolean systemApplied = false;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                UiModeManager um = (UiModeManager) getSystemService(Context.UI_MODE_SERVICE);
                if (um != null) {
                    int night;
                    if (mode == 1) night = UiModeManager.MODE_NIGHT_NO;
                    else if (mode == 2) night = UiModeManager.MODE_NIGHT_YES;
                    else night = UiModeManager.MODE_NIGHT_AUTO; // следовать системе
                    um.setApplicationNightMode(night);
                    systemApplied = true;
                    Log.i(TAG, "setApplicationNightMode: " + night);
                }
            } catch (Throwable t) {
                // Некоторые прошивки запрещают смену системного режима —
                // тогда остаётся только внутриприложенческая тема.
                Log.w(TAG, "setApplicationNightMode недоступен: " + t.getMessage());
            }
        }

        if (!systemApplied) {
            Toast.makeText(this, "Тема применена внутри приложения", Toast.LENGTH_SHORT).show();
        }

        // Перезапускаем экран, чтобы применить новые цвета.
        // Остальные активности система пересоздаст сама при смене uiMode.
        recreate();
    }
}