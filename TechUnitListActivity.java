package com.example.aliwir;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class TechUnitListActivity extends BaseActivity {

    private static final int REQ_IMPORT_JSON = 5201;
    private static final int REQ_RESTORE_ZIP = 5202;

    private ListView listView;
    private TextView emptyView;
    private TechUnitStorageManager storageManager;
    private MealseLogger log;
    private List<TechUnit> units = new ArrayList<>();
    private ArrayAdapter<String> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tech_unit_list);
        log = MealseLogger.get(this, "TechUnitList");

        android.widget.Toolbar toolbar = findViewById(R.id.tech_list_toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("⚙️ Технологические единицы");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        storageManager = new TechUnitStorageManager(this);
        listView = findViewById(R.id.techUnitListView);
        emptyView = findViewById(R.id.emptyView);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<>());
        listView.setAdapter(adapter);

        listView.setOnItemClickListener((p, v, pos, id) -> {
            if (pos < units.size()) openEditor(units.get(pos));
        });
        listView.setOnItemLongClickListener((p, v, pos, id) -> {
            if (pos < units.size()) { showActions(units.get(pos)); return true; }
            return false;
        });
        loadUnits();
    }

    @Override protected void onResume() { super.onResume(); loadUnits(); }
    @Override protected void onDestroy() { super.onDestroy(); if (storageManager != null) storageManager.close(); }

    private void loadUnits() {
        units = storageManager.getAllTechUnits();
        List<String> names = new ArrayList<>();
        for (TechUnit u : units) names.add(u.getDisplayName());
        adapter.clear();
        adapter.addAll(names);
        adapter.notifyDataSetChanged();
        emptyView.setVisibility(units.isEmpty() ? View.VISIBLE : View.GONE);
        listView.setVisibility(units.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void openEditor(TechUnit unit) {
        Intent i = new Intent(this, TechUnitEditorActivity.class);
        if (unit != null) i.putExtra("tech_unit_id", unit.getId());
        startActivity(i);
    }

    private void showActions(TechUnit unit) {
        new AlertDialog.Builder(this).setTitle(unit.getName())
                .setItems(new String[]{"👁️ Просмотр", "✏️ Редактировать", "🗑️ Удалить"}, (d, w) -> {
                    if (w == 0 || w == 1) openEditor(unit);
                    else confirmDelete(unit);
                }).setNegativeButton("Отмена", null).show();
    }

    private void confirmDelete(TechUnit unit) {
        new AlertDialog.Builder(this).setTitle("Удаление")
                .setMessage("Удалить \"" + unit.getName() + "\"?")
                .setPositiveButton("Удалить", (d, w) -> {
                    if (storageManager.deleteTechUnit(unit.getId())) { toast("✅ Удалено"); loadUnits(); }
                    else toast("❌ Ошибка удаления");
                }).setNegativeButton("Отмена", null).show();
    }

    // ==================== Меню ====================

    @Override public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.tech_unit_menu, menu);
        return true;
    }

    @Override public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) { finish(); return true; }
        if (id == R.id.menu_add_tech_unit) { openEditor(null); return true; }
        if (id == R.id.menu_refresh) { loadUnits(); return true; }
        if (id == R.id.menu_export_json) { exportJson(); return true; }
        if (id == R.id.menu_import_json) { pickJson(); return true; }
        if (id == R.id.menu_backup_tech_units) { doBackup(); return true; }
        if (id == R.id.menu_restore_tech_units) { pickRestore(); return true; }
        return super.onOptionsItemSelected(item);
    }

    private void exportJson() {
        String path = storageManager.exportAllJson();
        toast(path != null ? "✅ JSON: " + new File(path).getName() : "❌ Ошибка экспорта");
    }

    private void pickJson() {
        try {
            Intent i = new Intent(this, FileManagerActivity.class);
            i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
            i.putExtra(FileManagerActivity.EXTRA_PICK_EXTENSIONS, new String[]{"json"});
            startActivityForResult(i, REQ_IMPORT_JSON);
        } catch (Exception e) { toast("Ошибка: " + e.getMessage()); }
    }

    private void doBackup() {
        boolean ok = storageManager.createBackup();
        toast(ok ? "✅ Бекап создан" : "❌ Ошибка бекапа");
    }

    private void pickRestore() {
        try {
            Intent i = new Intent(this, FileManagerActivity.class);
            i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
            i.putExtra(FileManagerActivity.EXTRA_PICK_EXTENSIONS, new String[]{"zip"});
            startActivityForResult(i, REQ_RESTORE_ZIP);
        } catch (Exception e) { toast("Ошибка: " + e.getMessage()); }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        String path = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
        if (path == null || path.isEmpty()) return;

        if (requestCode == REQ_IMPORT_JSON) {
            final int n = storageManager.importJson(new File(path));
            toast(n > 0 ? "✅ Импортировано: " + n : "❌ Не распознано");
            loadUnits();
        } else if (requestCode == REQ_RESTORE_ZIP) {
            final File zip = new File(path);
            new AlertDialog.Builder(this).setTitle("Восстановление")
                    .setMessage(zip.getName() + "\n\nТекущие данные (единицы и двигатели) будут заменены.")
                    .setPositiveButton("Восстановить", (d, w) -> {
                        boolean ok = storageManager.restoreFromBackup(zip.getAbsolutePath());
                        toast(ok ? "✅ Восстановлено" : "❌ Ошибка");
                        loadUnits();
                    }).setNegativeButton("Отмена", null).show();
        }
    }

    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); }
}