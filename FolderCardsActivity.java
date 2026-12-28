package com.example.aliwir;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.app.AlertDialog;
import android.widget.EditText;

/**
 * ★ Карточки подпапок (все уровни) выбранной папки — форма как на стартовом экране. Меню: выбор папки через внутренний ФМ. Клик по карточке → плитки файлов.
 */
public class FolderCardsActivity extends BaseActivity {

  private static final int REQ_PICK_ROOT = 5301;
  private static final String PREFS = "folder_cards_prefs";
  private static final String KEY_ROOT = "root_path";
  private static final int MAX_DEPTH = 32;

  private RecyclerView list;
  private TextView empty, subtitle;
  private ProgressBar loading;
  private CardsAdapter adapter;
  private File root;
  private MealseLogger log;

  private final List<FolderEntry> entries = new ArrayList<>();
  private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "FolderCardsScan");
    t.setDaemon(true);
    return t;
  });
  private final Handler ui = new Handler(Looper.getMainLooper());

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_folder_cards);
    log = MealseLogger.get(this, "FolderCards");

    android.widget.Toolbar toolbar = findViewById(R.id.folder_cards_toolbar);
    setSupportActionBar(toolbar);
    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle("🗂 Медиа-папки");
      getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    list = findViewById(R.id.folder_cards_list);
    empty = findViewById(R.id.folder_cards_empty);
    subtitle = findViewById(R.id.folder_cards_subtitle);
    loading = findViewById(R.id.folder_cards_loading);
    list.setLayoutManager(new LinearLayoutManager(this));
    adapter = new CardsAdapter();
    list.setAdapter(adapter);

    String path = getIntent().getStringExtra("root");
    if (path == null)
      path = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_ROOT, null);
    root = path != null ? new File(path) : null;

    if (root != null && root.isDirectory())
      scan();
    else
      showEmpty("Выберите папку в меню ⋮ → «📂 Выбрать папку»");
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_folder_cards, menu);
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    int id = item.getItemId();
    if (id == android.R.id.home) {
      finish();
      return true;
    }
    if (id == R.id.fc_action_pick) {
      pickFolder();
      return true;
    }
    if (id == R.id.fc_action_new_folder) {
      askNewFolder();
      return true;
    }
    if (id == R.id.fc_action_refresh) {
      if (root != null)
        scan();
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  private void pickFolder() {
    try {
      Intent i = new Intent(this, FileManagerActivity.class);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE_FOLDER, true);
      i.putExtra(FileManagerActivity.EXTRA_PICK_CONFIRM_LABEL, "Выбрать эту папку");
      startActivityForResult(i, REQ_PICK_ROOT);
    } catch (Exception e) {
      toast("Не удалось открыть файловый менеджер: " + e.getMessage());
    }
  }

  private void askNewFolder() {
    if (root == null || !root.isDirectory()) {
      toast("Сначала выберите папку");
      return;
    }
    EditText input = new EditText(this);
    input.setHint("Имя новой папки");
    new AlertDialog.Builder(this).setTitle("Новая папка").setView(input)
        .setPositiveButton("Создать", (d, w) -> {
          String name = input.getText().toString().trim();
          if (name.isEmpty()) {
            toast("Введите имя");
            return;
          }
          File dir = new File(root, name);
          if (dir.exists()) {
            toast("Папка уже существует");
            return;
          }
          if (dir.mkdirs()) {
            toast("✅ Папка создана");
            scan();
          } else
            toast("❌ Не удалось создать");
        }).setNegativeButton("Отмена", null).show();
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode != REQ_PICK_ROOT || resultCode != RESULT_OK || data == null)
      return;
    String path = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
    if (path == null || path.isEmpty()) {
      toast("Папка не выбрана");
      return;
    }
    root = new File(path);
    getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_ROOT, path).apply();
    scan();
  }

  private void scan() {
    if (root == null || !root.isDirectory()) {
      showEmpty("Папка недоступна");
      return;
    }
    loading.setVisibility(View.VISIBLE);
    empty.setVisibility(View.GONE);
    final File vault = VaultManager.vaultDir(this);
    final boolean allowVault = VaultManager.isInsideVault(this, root);
    exec.execute(() -> {
      List<FolderEntry> out = new ArrayList<>();
      walk(root, "", 0, out, vault, allowVault);
      Collections.sort(out, (a, b) -> a.relPath.compareToIgnoreCase(b.relPath));
      ui.post(() -> {
        loading.setVisibility(View.GONE);
        entries.clear();
        entries.addAll(out);
        adapter.notifyDataSetChanged();
        subtitle.setText(root.getAbsolutePath() + " · " + out.size() + " папок");
        if (out.isEmpty())
          showEmpty("В выбранной папке нет подпапок");
        else {
          empty.setVisibility(View.GONE);
          list.setVisibility(View.VISIBLE);
        }
      });
    });
  }

  /** Рекурсивный сбор всех подпапок + число файлов внутри (всех уровней). */
  private int walk(File dir, String relBase, int depth, List<FolderEntry> out, File vault,
      boolean allowVault) {
    if (depth > MAX_DEPTH)
      return 0;
    File[] kids = dir.listFiles();
    if (kids == null)
      return 0;
    int count = 0;
    for (File f : kids) {
      if (f.isHidden())
        continue;
      if (f.isDirectory()) {
        if (!allowVault && f.equals(vault))
          continue;
        String rel = relBase.isEmpty() ? f.getName() : relBase + "/" + f.getName();
        int c = walk(f, rel, depth + 1, out, vault, allowVault);
        out.add(new FolderEntry(f, rel, c));
        count += c;
      } else
        count++;
    }
    return count;
  }

  private void showEmpty(String msg) {
    loading.setVisibility(View.GONE);
    list.setVisibility(View.GONE);
    empty.setVisibility(View.VISIBLE);
    empty.setText(msg);
    subtitle.setText(root != null ? root.getAbsolutePath() : "");
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    exec.shutdownNow();
    ui.removeCallbacksAndMessages(null);
  }

  private void toast(String m) {
    Toast.makeText(this, m, Toast.LENGTH_SHORT).show();
  }

  // ==================== Данные / адаптер ====================

  private static class FolderEntry {
    final File dir;
    final String relPath;
    final int fileCount;

    FolderEntry(File d, String r, int c) {
      dir = d;
      relPath = r;
      fileCount = c;
    }
  }

  private class CardsAdapter extends RecyclerView.Adapter<CardsAdapter.VH> {
    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int vt) {
      View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_card, parent, false);
      return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
      FolderEntry e = entries.get(pos);
      h.icon.setText("📁");
      h.title.setText(e.dir.getName());
      h.subtitle.setText(e.relPath + " · " + e.fileCount + " файлов");
      h.subtitle.setVisibility(View.VISIBLE);
      h.itemView
          .setOnClickListener(v -> FolderTilesActivity.start(FolderCardsActivity.this, e.dir));
    }

    @Override
    public int getItemCount() {
      return entries.size();
    }

    class VH extends RecyclerView.ViewHolder {
      TextView icon, title, subtitle;

      VH(View v) {
        super(v);
        icon = v.findViewById(R.id.card_icon);
        title = v.findViewById(R.id.card_title);
        subtitle = v.findViewById(R.id.card_subtitle);
      }
    }
  }
}