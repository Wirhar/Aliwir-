package com.example.aliwir;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Мультивыбор + панель действий для списков документов/изображений/видео/аудио. */
public class DocsSelectionHelper {

  public interface Host {
    List<File> displayedFiles();

    void notifyDataSetChanged();

    void rescan();
  }

  private static final int REQ_DEST_COPY = 4701;
  private static final int REQ_DEST_MOVE = 4702;

  private final BaseActivity act;
  private final Host host;
  private final Set<String> selected = new LinkedHashSet<>();
  private boolean mode = false;

  private final View bar;
  private final View searchToHide;
  private final TextView count;
  private final Button bAll, bCopy, bMove, bRename, bFolder, bDelete, bClose; // ★ bFolder
  private List<File> pendingFiles;

  public DocsSelectionHelper(BaseActivity act, Host host, View bar, View searchToHide) {
    this.act = act;
    this.host = host;
    this.bar = bar;
    this.searchToHide = searchToHide;
    count = bar.findViewById(R.id.sel_count);
    bAll = bar.findViewById(R.id.sel_all);
    bCopy = bar.findViewById(R.id.sel_copy);
    bMove = bar.findViewById(R.id.sel_move);
    bRename = bar.findViewById(R.id.sel_rename);
    bFolder = bar.findViewById(R.id.sel_folder); // ★
    bDelete = bar.findViewById(R.id.sel_delete);
    bClose = bar.findViewById(R.id.sel_close);

    bAll.setOnClickListener(v -> toggleAll());
    bCopy.setOnClickListener(v -> startDest(REQ_DEST_COPY));
    bMove.setOnClickListener(v -> startDest(REQ_DEST_MOVE));
    bRename.setOnClickListener(v -> renameSingle());
    bFolder.setOnClickListener(v -> openContainingFolder()); // ★
    bDelete.setOnClickListener(v -> confirmDelete());
    bClose.setOnClickListener(v -> exit());
    updateBar();
  }

  public boolean isMode() {
    return mode;
  }

  public boolean isSelected(String path) {
    return selected.contains(path);
  }

  public void enter(String path) {
    mode = true;
    selected.clear();
    selected.add(path);
    showBar(true);
    updateBar();
    host.notifyDataSetChanged();
  }

  public void toggle(String path) {
    if (!mode)
      return;
    if (!selected.remove(path))
      selected.add(path);
    if (selected.isEmpty()) {
      exit();
      return;
    }
    updateBar();
    host.notifyDataSetChanged();
  }

  public void exit() {
    mode = false;
    selected.clear();
    showBar(false);
    host.notifyDataSetChanged();
  }

  private void showBar(boolean on) {
    bar.setVisibility(on ? View.VISIBLE : View.GONE);
    if (searchToHide != null)
      searchToHide.setVisibility(on ? View.GONE : View.VISIBLE);
  }

  private void toggleAll() {
    List<File> all = host.displayedFiles();
    if (selected.size() == all.size())
      selected.clear();
    else {
      selected.clear();
      for (File f : all)
        selected.add(f.getAbsolutePath());
    }
    if (selected.isEmpty()) {
      exit();
      return;
    }
    updateBar();
    host.notifyDataSetChanged();
  }

  private List<File> selectedFiles() {
    List<File> out = new ArrayList<>();
    for (String p : selected)
      out.add(new File(p));
    return out;
  }

  private void updateBar() {
    count.setText(selected.size() + " выбрано");
    boolean one = selected.size() == 1;
    bRename.setEnabled(one);
    bRename.setAlpha(one ? 1f : 0.4f);
    bFolder.setEnabled(one);            // ★ «Папка» — как «Имя», только для одного файла
    bFolder.setAlpha(one ? 1f : 0.4f);  // ★
    boolean any = !selected.isEmpty();
    bCopy.setEnabled(any);
    bMove.setEnabled(any);
    bDelete.setEnabled(any);
  }

  // ============================================================
  // ★ Открыть папку, в которой находится выбранный файл
  // ============================================================

  private void openContainingFolder() {
    if (selected.size() != 1)
      return;
    File f = selectedFiles().get(0);
    File dir = f.getParentFile();
    if (dir == null || !dir.isDirectory()) {
      Toast.makeText(act, "Папка недоступна", Toast.LENGTH_SHORT).show();
      return;
    }
    try {
      Intent i = new Intent(act, FileManagerActivity.class);
      i.putExtra(FileManagerActivity.EXTRA_START_DIR, dir.getAbsolutePath());
      act.startActivity(i);
    } catch (Exception e) {
      Toast.makeText(act, "Не удалось открыть папку: " + e.getMessage(),
          Toast.LENGTH_SHORT).show();
    }
  }

  private void startDest(int req) {
    pendingFiles = selectedFiles();
    Intent i = new Intent(act, FileManagerActivity.class);
    i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
    i.putExtra(FileManagerActivity.EXTRA_PICK_MODE_FOLDER, true);
    i.putExtra(FileManagerActivity.EXTRA_PICK_CONFIRM_LABEL,
        req == REQ_DEST_MOVE ? "Перенести сюда" : "Вставить сюда");
    act.startActivityForResult(i, req);
  }

  public boolean handleActivityResult(int req, int res, Intent data) {
    if (req != REQ_DEST_COPY && req != REQ_DEST_MOVE)
      return false;
    if (res != BaseActivity.RESULT_OK || data == null || pendingFiles == null) {
      pendingFiles = null;
      return true;
    }
    String dir = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
    if (dir == null || dir.isEmpty()) {
      pendingFiles = null;
      return true;
    }
    File dest = new File(dir);
    if (!dest.isDirectory()) {
      pendingFiles = null;
      return true;
    }
    final List<File> files = pendingFiles;
    pendingFiles = null;
    final boolean isMove = req == REQ_DEST_MOVE;
    runOp(isMove ? "Перенос" : "Копирование",
        () -> isMove ? FileOps.moveSync(files, dest) : FileOps.copySync(files, dest));
    return true;
  }

  private void confirmDelete() {
    final List<File> files = selectedFiles();
    new AlertDialog.Builder(act).setTitle("Удалить " + files.size() + " файл(ов)?")
        .setMessage("Файлы будут удалены безвозвратно.")
        .setPositiveButton("Удалить", (d, w) -> runOp("Удаление", () -> FileOps.deleteSync(files)))
        .setNegativeButton("Отмена", null).show();
  }

  private void renameSingle() {
    if (selected.size() != 1)
      return;
    final File f = selectedFiles().get(0);
    EditText input = new EditText(act);
    input.setText(f.getName());
    new AlertDialog.Builder(act).setTitle("Переименовать").setView(input)
        .setPositiveButton("ОК", (d, w) -> {
          String name = input.getText().toString().trim();
          if (name.isEmpty())
            return;
          runOp("Переименование", () -> FileOps.renameSync(f, name));
        }).setNegativeButton("Отмена", null).show();
  }

  private interface Op {
    int[] run();
  }

  private void runOp(String title, Op op) {
    ProgressDialog pd = new ProgressDialog(act);
    pd.setMessage(title + "…");
    pd.setCancelable(false);
    pd.show();
    new Thread(() -> {
      int[] r;
      try {
        r = op.run();
      } catch (Throwable t) {
        r = new int[] { 0, 1 };
      }
      final int ok = r[0], fail = r[1];
      act.runOnUiThread(() -> {
        pd.dismiss();
        Toast.makeText(act, title + ": " + ok + (fail > 0 ? ", ошибок: " + fail : ""),
            Toast.LENGTH_SHORT).show();
        exit();
        host.rescan();
      });
    }, "DocsOp").start();
  }
}