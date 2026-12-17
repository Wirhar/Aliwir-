package com.example.aliwir;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.viewpager2.widget.ViewPager2;

import java.util.List;

import android.content.Intent;
import android.widget.ImageButton;

import android.content.Intent;
import com.example.aliwir.PagesAdapter.OnCardActionHandler;
import java.io.File;
import java.util.ArrayList;

/**
 * Главная страница: перелистывание страниц с карточками (принцип Barsic). - Без заголовка приложения и без «Главное меню». - Сверху — панель управления (control_panel) под будущие кнопки. - На каждой странице 4 карточки для запуска активностей. - Стартовая страница — в центре, свайп в обе стороны.
 */
// было: public class MainActivity extends Activity {
public class MainActivity extends BaseActivity implements OnCardActionHandler {

  // requestCode для pick-режима ФМ при запуске просмотрщиков с карточек
  private static final int REQ_PICK_FOR_TEXT = PagesAdapter.REQ_PICK_FOR_TEXT;
  private static final int REQ_PICK_FOR_IMAGE = PagesAdapter.REQ_PICK_FOR_IMAGE;
  private static final int REQ_PICK_FOR_VIDEO = PagesAdapter.REQ_PICK_FOR_VIDEO;

  private ViewPager2 pager;
  private LinearLayout dots;
  private TextView pageLabel;
  private MealseLogger log;
  private List<PagesCatalog.Page> pages;
  private int startPage;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);

    applyHeaderTitle();

    log = MealseLogger.get(this, "MainActivity");
    log.log("onCreate");

    pages = PagesCatalog.build();
    startPage = 2; // стартовая — страница с файловым менеджером (фиксировано)

    pager = findViewById(R.id.pager);
    dots = findViewById(R.id.page_indicator);
    pageLabel = findViewById(R.id.page_label);

    // ★ Кнопка настроек напротив названия приложения (как в Mealse)
    ImageButton btnSettings = findViewById(R.id.btn_settings);
    btnSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

    // было: pager.setAdapter(new PagesAdapter(this, pages));
    pager.setAdapter(new PagesAdapter(this, pages, this));
    pager.setOffscreenPageLimit(1);
    pager.setCurrentItem(startPage, false);

  }

  private void buildDots() {
    dots.removeAllViews();
    int size = Math.round(8 * getResources().getDisplayMetrics().density);
    int margin = Math.round(4 * getResources().getDisplayMetrics().density);
    for (int i = 0; i < pages.size(); i++) {
      ImageView dot = new ImageView(this);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
      lp.setMargins(margin, 0, margin, 0);
      dot.setLayoutParams(lp);
      dot.setImageResource(R.drawable.dot_inactive);
      dots.addView(dot);
    }
  }

  private void updateIndicator(int position) {
    for (int i = 0; i < dots.getChildCount(); i++) {
      ((ImageView) dots.getChildAt(i))
          .setImageResource(i == position ? R.drawable.dot_active : R.drawable.dot_inactive);
    }
    pageLabel.setText((position + 1) + " / " + pages.size());
  }

  /** «Назад»: сначала возврат на стартовую страницу, затем выход. */
  @Override
  public void onBackPressed() {
    if (pager != null && pager.getCurrentItem() != startPage) {
      pager.setCurrentItem(startPage, true);
      return;
    }
    super.onBackPressed();
  }

  /** OnCardActionHandler: запуск pick-режима ФМ для конкретного просмотрщика. */
  @Override
  public void onPickFor(int requestCode) {
    try {
      Intent i = new Intent(this, FileManagerActivity.class);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
      startActivityForResult(i, requestCode);
    } catch (Exception e) {
      log.log("onPickFor failed: " + e.getMessage());
      android.widget.Toast.makeText(this, "Не удалось открыть файловый менеджер: " + e.getMessage(),
          android.widget.Toast.LENGTH_SHORT).show();
    }
  }

  /** Результат pick-режима: запуск соответствующего просмотрщика. */
  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (resultCode != RESULT_OK || data == null)
      return;

    String path = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
    if (path == null || path.isEmpty()) {
      log.log("onActivityResult: EXTRA_PICKED_PATH пуст для rc=" + requestCode);
      return;
    }
    File f = new File(path);
    if (!f.exists() || !f.isFile()) {
      android.widget.Toast
          .makeText(this, "Файл недоступен: " + f.getName(), android.widget.Toast.LENGTH_SHORT)
          .show();
      return;
    }

    try {
      if (requestCode == REQ_PICK_FOR_TEXT) {
        MAS_TextEditor.view(this, f);
      } else if (requestCode == REQ_PICK_FOR_IMAGE) {
        ArrayList<String> list = new ArrayList<>();
        list.add(f.getAbsolutePath());
        ImagePreviewActivity.start(this, list, 0);
      } else if (requestCode == REQ_PICK_FOR_VIDEO) {
        MAS_VideoPlayerActivity.start(this, f.getAbsolutePath());
      }
    } catch (Exception e) {
      log.log("onActivityResult: launch failed: " + e.getMessage());
      android.widget.Toast
          .makeText(this, "Не удалось открыть: " + e.getMessage(), android.widget.Toast.LENGTH_LONG)
          .show();
    }
  }

  private void applyHeaderTitle() {
    TextView t = findViewById(R.id.app_title);
    if (t != null) {
      t.setText(getSharedPreferences(SettingsActivity.PREFS, MODE_PRIVATE)
          .getString(SettingsActivity.KEY_HEADER, SettingsActivity.DEFAULT_HEADER));
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    applyHeaderTitle();
  }
}