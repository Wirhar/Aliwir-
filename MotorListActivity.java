package com.example.aliwir;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Список электродвигателей (перенос из Barsic → Aliwir/BaseActivity).
 *
 * ★ Меню: добавить, импорт JSON, обновление, бекап, восстановление, удалить все. ★ Импорт/восстановление — через pick-mode FileManagerActivity. ★ Бекапы: files/backups/motors/motors_backup_ГГГГ-ММ-ДД_ЧЧ-ММ-СС.zip
 */
public class MotorListActivity extends BaseActivity {

  private static final String TAG = "MotorList";
  private static final int REQ_IMPORT_JSON = 5101;
  private static final int REQ_RESTORE_ZIP = 5102;

  private RecyclerView recyclerView;
  private TextView emptyView;
  private MotorListAdapter adapter;
  private MotorStorageManager storageManager;
  private MealseLogger log;
  private List<ElectricMotor> motors = new ArrayList<>();
  private List<ElectricMotor> filteredMotors = new ArrayList<>();
  private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

  // ============================================================
  // Lifecycle
  // ============================================================

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_motor_list);
    log = MealseLogger.get(this, TAG);
    log.log("onCreate");

     // ★ Toolbar обязателен: тема NoActionBar, без него меню не появится
    android.widget.Toolbar toolbar = findViewById(R.id.motor_toolbar);
    setSupportActionBar(toolbar);
    if (getSupportActionBar() != null) {
        getSupportActionBar().setTitle("⚡ Электродвигатели");
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    storageManager = new MotorStorageManager(this);
    initViews();
    loadMotors();
  }

  @Override
  protected void onResume() {
    super.onResume();
    loadMotors();
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    if (storageManager != null)
      storageManager.close();
    log.log("onDestroy");
  }

  // ============================================================
  // Views
  // ============================================================

  private void initViews() {
    recyclerView = findViewById(R.id.motorRecyclerView);
    emptyView = findViewById(R.id.emptyView);
    recyclerView.setLayoutManager(new LinearLayoutManager(this));
    adapter = new MotorListAdapter(filteredMotors, this::onMotorClick, this::onMotorLongClick);
    recyclerView.setAdapter(adapter);
  }

  private void loadMotors() {
    motors = storageManager.getAllMotors();
    filteredMotors.clear();
    filteredMotors.addAll(motors);
    adapter.updateData(filteredMotors);
    emptyView.setVisibility(filteredMotors.isEmpty() ? View.VISIBLE : View.GONE);
    recyclerView.setVisibility(filteredMotors.isEmpty() ? View.GONE : View.VISIBLE);
    log.log("loaded " + motors.size() + " motors");
  }

  // ============================================================
  // Клик / долгий клик
  // ============================================================

  private void onMotorClick(int position) {
    if (position < 0 || position >= filteredMotors.size())
      return;
    ElectricMotor m = filteredMotors.get(position);
    Intent i = new Intent(this, MotorEditorActivity.class);
    i.putExtra("motor_id", m.getId());
    startActivity(i);
  }

  private void onMotorLongClick(int position) {
    if (position < 0 || position >= filteredMotors.size())
      return;
    ElectricMotor m = filteredMotors.get(position);
    new AlertDialog.Builder(this).setTitle(m.getBrand())
        .setItems(new String[] { "✏️ Редактировать", "🗑️ Удалить" }, (d, w) -> {
          if (w == 0)
            onMotorClick(position);
          else
            confirmDelete(m);
        }).setNegativeButton("Отмена", null).show();
  }

  private void confirmDelete(ElectricMotor m) {
    new AlertDialog.Builder(this).setTitle("Удаление")
        .setMessage("Удалить двигатель \"" + m.getBrand() + "\"?")
        .setPositiveButton("Удалить", (d, w) -> {
          if (storageManager.deleteMotor(m.getId())) {
            toast("✅ Двигатель удалён");
            loadMotors();
          } else {
            toast("❌ Ошибка удаления");
          }
        }).setNegativeButton("Отмена", null).show();
  }

  // ============================================================
  // Меню
  // ============================================================

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_motor_list, menu);
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    int id = item.getItemId();
    if (id == android.R.id.home) {
      finish();
      return true;
    }
    if (id == R.id.menu_add_motor) {
      startActivity(new Intent(this, MotorEditorActivity.class));
      return true;
    }
    if (id == R.id.menu_import_json) {
      pickJsonForImport();
      return true;
    }
    if (id == R.id.menu_refresh) {
      loadMotors();
      return true;
    }
    if (id == R.id.menu_backup) {
      doBackup();
      return true;
    }
    if (id == R.id.menu_restore) {
      pickRestoreZip();
      return true;
    }
    if (id == R.id.menu_delete_all) {
      confirmDeleteAll();
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  // ============================================================
  // ★ Бекап / восстановление
  // ============================================================

  private void doBackup() {
    boolean ok = storageManager.createBackup();
    toast(ok ? "✅ Бекап создан" : "❌ Ошибка создания бекапа");
  }

  private void pickRestoreZip() {
    try {
      Intent i = new Intent(this, FileManagerActivity.class);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
      i.putExtra(FileManagerActivity.EXTRA_PICK_EXTENSIONS, new String[] { "zip" });
      startActivityForResult(i, REQ_RESTORE_ZIP);
    } catch (Exception e) {
      toast("Не удалось открыть менеджер: " + e.getMessage());
    }
  }

  private void confirmRestore(File zip) {
    new AlertDialog.Builder(this).setTitle("Восстановить двигатели")
        .setMessage(zip.getName() + "\n\nТекущие данные будут заменены.")
        .setPositiveButton("Восстановить", (d, w) -> {
          boolean ok = storageManager.restoreFromBackup(zip.getAbsolutePath());
          toast(ok ? "✅ Восстановлено" : "❌ Ошибка восстановления");
          if (ok)
            loadMotors();
        }).setNegativeButton("Отмена", null).show();
  }

  // ============================================================
  // Импорт JSON
  // ============================================================

  private void pickJsonForImport() {
    try {
      Intent i = new Intent(this, FileManagerActivity.class);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
      i.putExtra(FileManagerActivity.EXTRA_PICK_EXTENSIONS, new String[] { "json" });
      startActivityForResult(i, REQ_IMPORT_JSON);
    } catch (Exception e) {
      toast("Не удалось открыть менеджер: " + e.getMessage());
    }
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (resultCode != RESULT_OK || data == null)
      return;

    if (requestCode == REQ_RESTORE_ZIP) {
      String path = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
      if (path != null && !path.isEmpty())
        confirmRestore(new File(path));
      return;
    }

    if (requestCode == REQ_IMPORT_JSON) {
      String path = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
      if (path == null || path.isEmpty())
        return;
      importJsonFile(new File(path));
    }
  }

  private void importJsonFile(File file) {
    if (!file.exists()) {
      toast("Файл не найден");
      return;
    }
    new Thread(() -> {
      try {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new FileReader(file))) {
          String line;
          while ((line = r.readLine()) != null)
            sb.append(line);
        }
        String json = sb.toString();

        // Одиночный двигатель
        // Одиночный двигатель
        ElectricMotor parsed = null;
        try {
          parsed = gson.fromJson(json, ElectricMotor.class);
        } catch (Exception ignored) {
        }
        if (parsed != null && parsed.getBrand() != null && !parsed.getBrand().isEmpty()) {
          if (parsed.getId() == null || parsed.getId().isEmpty())
            parsed.setId(String.valueOf(System.currentTimeMillis()));
          storageManager.saveMotor(parsed);
          final String importedBrand = parsed.getBrand(); // ★ effectively final для лямбды
          runOnUiThread(() -> {
            toast("✅ Импортирован: " + importedBrand);
            loadMotors();
          });
          return;
        }

        // Список двигателей
        List<ElectricMotor> list = null;
        try {
          list = gson.fromJson(json, new TypeToken<List<ElectricMotor>>() {
          }.getType());
        } catch (Exception ignored) {
        }
        if (list != null && !list.isEmpty()) {
          int n = 0;
          for (ElectricMotor m : list) {
            if (m.getId() == null || m.getId().isEmpty())
              m.setId(String.valueOf(System.currentTimeMillis() + n));
            storageManager.saveMotor(m);
            n++;
          }
          final int importedCount = n; // ★ effectively final для лямбды
          runOnUiThread(() -> {
            toast("✅ Импортировано: " + importedCount);
            loadMotors();
          });
        } else {
          runOnUiThread(() -> toast("❌ Не удалось распознать данные"));
        }
      } catch (Exception e) {
        log.logError("importJsonFile", e);
        runOnUiThread(() -> toast("❌ Ошибка: " + e.getMessage()));
      }
    }).start();
  }

  // ============================================================
  // Удалить все
  // ============================================================

  private void confirmDeleteAll() {
    new AlertDialog.Builder(this).setTitle("Удалить все двигатели?")
        .setMessage("Это действие необратимо.").setPositiveButton("Удалить всё", (d, w) -> {
          for (ElectricMotor m : motors)
            storageManager.deleteMotor(m.getId());
          loadMotors();
          toast("🗑️ Все двигатели удалены");
        }).setNegativeButton("Отмена", null).show();
  }

  // ============================================================
  // Хелперы
  // ============================================================

  private void toast(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }
}