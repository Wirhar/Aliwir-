package com.example.aliwir;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.graphics.drawable.ColorDrawable;
import android.content.Intent;

/**
 * Плоский список всех текстовых документов в папке и подпапках (без лимита). ★ Поиск: префикс имени файла, без учёта регистра. Тап по элементу → открытие в MAS_TextEditor.
 */
public class TextDocsListActivity extends BaseActivity {

  public static final String EXTRA_ROOT = "docs_root";

  private File root;
  private ListView list;
  private TextView empty;
  private TextView subtitle;
  private ProgressBar loading;
  private EditText search;
  private DocsAdapter adapter;
  private DocsSelectionHelper selection;

  /** Полный результат сканирования с предвычисленными полями. */
  private final List<DocEntry> allEntries = new ArrayList<>();
  private String query = ""; // в нижнем регистре, для сравнения
  private String queryRaw = ""; // как ввёл пользователь, для текста

  private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "TextDocsScan");
    t.setDaemon(true);
    return t;
  });
  private final Handler ui = new Handler(Looper.getMainLooper());

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_text_docs_list);

    ImageButton back = findViewById(R.id.docs_btn_back);
    back.setOnClickListener(v -> finish());

    TextView title = findViewById(R.id.docs_title);
    title.setText("Документы");
    subtitle = findViewById(R.id.docs_subtitle);
    list = findViewById(R.id.docs_list);
    empty = findViewById(R.id.docs_empty);
    loading = findViewById(R.id.docs_loading);
    search = findViewById(R.id.docs_search);

    String path = getIntent().getStringExtra(EXTRA_ROOT);
    root = path != null ? new File(path) : null;
    subtitle.setText(root != null ? root.getAbsolutePath() : "");

    adapter = new DocsAdapter();
    list.setAdapter(adapter);
    list.setOnItemClickListener((parent, view, position, id) -> {
      if (selection.isMode()) {
        selection.toggle(adapter.getItem(position).file.getAbsolutePath());
        return;
      }
      DocEntry e = adapter.getItem(position);
      if (e != null)
        MAS_TextEditor.open(this, e.file);
    });

    selection = new DocsSelectionHelper(this, new DocsSelectionHelper.Host() {
      @Override
      public List<File> displayedFiles() {
        List<File> out = new ArrayList<>();
        for (int i = 0; i < adapter.getCount(); i++)
          out.add(adapter.getItem(i).file);
        return out;
      }

      @Override
      public void notifyDataSetChanged() {
        adapter.notifyDataSetChanged();
      }

      @Override
      public void rescan() {
        scan();
      }
    }, findViewById(R.id.sel_bar), findViewById(R.id.docs_search)); // ← свой id поиска

    list.setOnItemLongClickListener((p, v, pos, id) -> {
      selection.enter(adapter.getItem(pos).file.getAbsolutePath());
      return true;
    });

    // ★ Поиск по префиксу имени, без учёта регистра
    search.addTextChangedListener(new TextWatcher() {
      @Override
      public void beforeTextChanged(CharSequence s, int a, int b, int c) {
      }

      @Override
      public void afterTextChanged(Editable s) {
      }

      @Override
      public void onTextChanged(CharSequence s, int a, int b, int c) {
        queryRaw = s.toString().trim();
        query = queryRaw.toLowerCase();
        applyFilter();
      }
    });

    scan();
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    // Выбор папки-назначения для «Копировать» / «Перенести» обрабатывает хелпер
    if (selection != null && selection.handleActivityResult(requestCode, resultCode, data))
      return;
  }

  private void scan() {
    if (root == null || !root.isDirectory()) {
      empty.setVisibility(View.VISIBLE);
      empty.setText("Папка недоступна");
      return;
    }
    loading.setVisibility(View.VISIBLE);
    empty.setVisibility(View.GONE);
    exec.execute(() -> {
                  final List<File> files = TextDocuments.scan(this, root);
      // предвычисление полей — вне UI-потока
      final String base = root.getAbsolutePath();
      final List<DocEntry> entries = new ArrayList<>(files.size());
      for (File f : files)
        entries.add(new DocEntry(f, base));
      ui.post(() -> {
        loading.setVisibility(View.GONE);
        allEntries.clear();
        allEntries.addAll(entries);
        applyFilter();
      });
    });
  }

  /** ★ Фильтрация полного списка по текущему запросу. */
  private void applyFilter() {
    List<DocEntry> shown;
    if (query.isEmpty()) {
      shown = allEntries;
    } else {
      shown = new ArrayList<>();
      for (DocEntry e : allEntries) {
        if (e.lowerName.startsWith(query))
          shown.add(e);
      }
    }
    adapter.replaceAll(shown);

    empty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
    empty.setText(query.isEmpty() ? "Текстовые документы не найдены"
        : "Ничего не найдено по запросу «" + queryRaw + "»");

    String count = query.isEmpty() ? allEntries.size() + " файл(ов)"
        : "найдено " + shown.size() + " из " + allEntries.size();
    subtitle.setText(root.getAbsolutePath() + " · " + count);
  }

  @Override
  protected void onDestroy() {
    exec.shutdownNow();
    ui.removeCallbacksAndMessages(null);
    super.onDestroy();
  }

  // ============================================================
  // Запись списка (предвычисленные поля для быстрого поиска/отрисовки)
  // ============================================================

  private static class DocEntry {
    final File file;
    final String lowerName;
    final String relPath;
    final String sizeText;

    DocEntry(File f, String base) {
      file = f;
      lowerName = f.getName().toLowerCase();
      String abs = f.getAbsolutePath();
      String rel = abs.startsWith(base) ? abs.substring(base.length()) : abs;
      if (rel.startsWith("/"))
        rel = rel.substring(1);
      relPath = rel;
      sizeText = AttachmentInfo.formatSize(f.length());
    }
  }

  // ============================================================
  // Адаптер (переиспользует list_item_file.xml)
  // ============================================================

  private class DocsAdapter extends BaseAdapter {
    private final List<DocEntry> items = new ArrayList<>();

    void replaceAll(List<DocEntry> entries) {
      items.clear();
      if (entries != null)
        items.addAll(entries);
      notifyDataSetChanged();
    }

    @Override
    public int getCount() {
      return items.size();
    }

    @Override
    public DocEntry getItem(int position) {
      return items.get(position);
    }

    @Override
    public long getItemId(int position) {
      return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
      View v = convertView;
      if (v == null) {
        v = LayoutInflater.from(TextDocsListActivity.this).inflate(R.layout.list_item_file, parent,
            false);
      }
      DocEntry e = getItem(position);
      ImageView icon = v.findViewById(R.id.file_icon);
      TextView name = v.findViewById(R.id.file_name);
      TextView info = v.findViewById(R.id.file_info);

      v.setForeground(selection != null && selection.isSelected(e.file.getAbsolutePath())
          ? new ColorDrawable(0x337C4DFF)
          : null);

      icon.setImageResource(R.drawable.ic_file_document);
      name.setText(e.file.getName());
      info.setText(e.relPath + " · " + e.sizeText);
      return v;
    }
  }
}