package com.example.aliwir;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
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
 * Плоский список изображений (папка + подпапки) с поиском по префиксу имени. ★ Превью изображений + 3 размера: S(48dp) / M(96dp) / L(во всю ширину). Тап → ImagePreviewActivity со всем отображаемым списком.
 */
public class ImageDocsListActivity extends BaseActivity {

  public static final String EXTRA_ROOT = "imgdocs_root";

  private static final String PREFS = "imgdocs_prefs";
  private static final String KEY_SIZE = "size_mode";
  public static final int SIZE_S = 0, SIZE_M = 1, SIZE_L = 2;

  private File root;
  private ListView list;
  private TextView empty, subtitle;
  private ProgressBar loading;
  private DocsAdapter adapter;
  private Button btnS, btnM, btnL;
  private DocsSelectionHelper selection;

  private int sizeMode = SIZE_S;

  private final List<DocEntry> allEntries = new ArrayList<>();
  private String query = "", queryRaw = "";

  private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "ImageDocsScan");
    t.setDaemon(true);
    return t;
  });
  private final ExecutorService thumbExec = Executors.newFixedThreadPool(2, r -> {
    Thread t = new Thread(r, "ImageThumb");
    t.setDaemon(true);
    return t;
  });
  private final Handler ui = new Handler(Looper.getMainLooper());

  private final LruCache<String, Bitmap> thumbCache = new LruCache<String, Bitmap>(
      (int) (Runtime.getRuntime().maxMemory() / 8)) {
    @Override
    protected int sizeOf(String key, Bitmap value) {
      return value.getByteCount();
    }
  };

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_image_docs_list);

    ImageButton back = findViewById(R.id.imgdocs_btn_back);
    back.setOnClickListener(v -> finish());

    TextView title = findViewById(R.id.imgdocs_title);
    title.setText("Изображения");
    subtitle = findViewById(R.id.imgdocs_subtitle);
    list = findViewById(R.id.imgdocs_list);
    empty = findViewById(R.id.imgdocs_empty);
    loading = findViewById(R.id.imgdocs_loading);
    EditText search = findViewById(R.id.imgdocs_search);
    btnS = findViewById(R.id.imgdocs_size_s);
    btnM = findViewById(R.id.imgdocs_size_m);
    btnL = findViewById(R.id.imgdocs_size_l);

    sizeMode = getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY_SIZE, SIZE_S);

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
      ArrayList<String> paths = new ArrayList<>();
      for (int i = 0; i < adapter.getCount(); i++)
        paths.add(adapter.getItem(i).file.getAbsolutePath());
      ImagePreviewActivity.start(this, paths, position);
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

    btnS.setOnClickListener(v -> setSizeMode(SIZE_S));
    btnM.setOnClickListener(v -> setSizeMode(SIZE_M));
    btnL.setOnClickListener(v -> setSizeMode(SIZE_L));
    updateSizeButtons();

    scan();
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    // Выбор папки-назначения для «Копировать» / «Перенести» обрабатывает хелпер
    if (selection != null && selection.handleActivityResult(requestCode, resultCode, data))
      return;
  }

  private void setSizeMode(int mode) {
    if (sizeMode == mode)
      return;
    sizeMode = mode;
    getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt(KEY_SIZE, mode).apply();
    updateSizeButtons();
    adapter.notifyDataSetChanged();
  }

  private void updateSizeButtons() {
    styleSize(btnS, sizeMode == SIZE_S);
    styleSize(btnM, sizeMode == SIZE_M);
    styleSize(btnL, sizeMode == SIZE_L);
  }

  private void styleSize(Button b, boolean active) {
    b.setTextColor(getColor(active ? R.color.accent : R.color.text_secondary));
    b.setBackgroundColor(getColor(active ? R.color.surface_alt : android.R.color.transparent));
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
      final List<File> files = ImageDocuments.scan(this, root);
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

  private void applyFilter() {
    List<DocEntry> shown;
    if (query.isEmpty())
      shown = allEntries;
    else {
      shown = new ArrayList<>();
      for (DocEntry e : allEntries)
        if (e.lowerName.startsWith(query))
          shown.add(e);
    }
    adapter.replaceAll(shown);
    empty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
    empty.setText(query.isEmpty() ? "Изображения не найдены"
        : "Ничего не найдено по запросу «" + queryRaw + "»");
    String count = query.isEmpty() ? allEntries.size() + " файл(ов)"
        : "найдено " + shown.size() + " из " + allEntries.size();
    subtitle.setText(root.getAbsolutePath() + " · " + count);
  }

  // ============================================================
  // Превью
  // ============================================================

  private int targetPxForMode() {
    if (sizeMode == SIZE_L)
      return getResources().getDisplayMetrics().widthPixels;
    int dp = sizeMode == SIZE_M ? 96 : 48;
    return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
        getResources().getDisplayMetrics()));
  }

  private void loadThumb(ImageView iv, String path, int targetPx) {
    final String key = path + "@" + targetPx;
    iv.setTag(key);
    Bitmap cached = thumbCache.get(key);
    if (cached != null) {
      iv.setImageBitmap(cached);
      return;
    }
    iv.setImageResource(R.drawable.ic_file_image);
    thumbExec.execute(() -> {
      final Bitmap bmp = decodeThumb(path, targetPx);
      if (bmp != null)
        thumbCache.put(key, bmp);
      ui.post(() -> {
        if (key.equals(iv.getTag())) {
          if (bmp != null)
            iv.setImageBitmap(bmp);
          else
            iv.setImageResource(R.drawable.ic_file_image);
        }
      });
    });
  }

  private static Bitmap decodeThumb(String path, int targetPx) {
    try {
      BitmapFactory.Options o = new BitmapFactory.Options();
      o.inJustDecodeBounds = true;
      BitmapFactory.decodeFile(path, o);
      int maxSide = Math.max(o.outWidth, o.outHeight);
      int sample = 1;
      while (maxSide / sample > targetPx)
        sample *= 2;
      o.inJustDecodeBounds = false;
      o.inSampleSize = sample;
      o.inPreferredConfig = Bitmap.Config.RGB_565;
      return BitmapFactory.decodeFile(path, o);
    } catch (Throwable t) {
      return null;
    }
  }

  @Override
  protected void onDestroy() {
    exec.shutdownNow();
    thumbExec.shutdownNow();
    ui.removeCallbacksAndMessages(null);
    thumbCache.evictAll();
    super.onDestroy();
  }

  // ============================================================

  private static class DocEntry {
    final File file;
    final String lowerName, relPath, sizeText;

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

  private class DocsAdapter extends BaseAdapter {
    private final List<DocEntry> items = new ArrayList<>();

    void replaceAll(List<DocEntry> e) {
      items.clear();
      if (e != null)
        items.addAll(e);
      notifyDataSetChanged();
    }

    @Override
    public int getCount() {
      return items.size();
    }

    @Override
    public DocEntry getItem(int p) {
      return items.get(p);
    }

    @Override
    public long getItemId(int p) {
      return p;
    }

    // ★ три отдельных типа строк → ListView не смешивает разметки при смене размера
    @Override
    public int getViewTypeCount() {
      return 3;
    }

    @Override
    public int getItemViewType(int position) {
      return sizeMode;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
      int layout = sizeMode == SIZE_L ? R.layout.list_item_image_l
          : sizeMode == SIZE_M ? R.layout.list_item_image_m : R.layout.list_item_image_s;
      View v = convertView;
      if (v == null)
        v = LayoutInflater.from(ImageDocsListActivity.this).inflate(layout, parent, false);

      DocEntry e = getItem(position);
      ImageView thumb = v.findViewById(R.id.img_thumb);
      TextView name = v.findViewById(R.id.img_name);
      TextView info = v.findViewById(R.id.img_info);

      v.setForeground(selection != null && selection.isSelected(e.file.getAbsolutePath())
          ? new ColorDrawable(0x337C4DFF)
          : null);

      name.setText(e.file.getName());
      info.setText(e.relPath + " · " + e.sizeText);
      loadThumb(thumb, e.file.getAbsolutePath(), targetPxForMode());
      return v;
    }
  }
}