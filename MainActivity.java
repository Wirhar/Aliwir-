package com.example.aliwir;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.viewpager2.widget.ViewPager2;

import com.example.aliwir.PagesAdapter.OnCardActionHandler;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Главная страница: перелистывание страниц с карточками (принцип Barsic).
 * ★ Календарь/Ежедневник — на странице 2 (свайп слева направо от центра).
 * ★ Подзаголовки календарных карточек обновляются в onResume и по broadcast UPDATE_CALENDAR.
 */
public class MainActivity extends BaseActivity implements OnCardActionHandler {

  private static final int REQ_PICK_FOR_TEXT = PagesAdapter.REQ_PICK_FOR_TEXT;
  private static final int REQ_PICK_FOR_IMAGE = PagesAdapter.REQ_PICK_FOR_IMAGE;
  private static final int REQ_PICK_FOR_VIDEO = PagesAdapter.REQ_PICK_FOR_VIDEO;

  private ViewPager2 pager;
  private LinearLayout dots;
  private TextView pageLabel;
  private MealseLogger log;
  private List<PagesCatalog.Page> pages;
  private PagesAdapter adapter;
  private int startPage;
  private BroadcastReceiver calendarUpdateReceiver;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);

    applyHeaderTitle();

    log = MealseLogger.get(this, "MainActivity");
    log.log("onCreate");

    pages = PagesCatalog.build(this); // ★ с живыми подзаголовками календаря
    startPage = 2; // стартовая — центральная страница с файловым менеджером

    pager = findViewById(R.id.pager);
    dots = findViewById(R.id.page_indicator);
    pageLabel = findViewById(R.id.page_label);

    ImageButton btnSettings = findViewById(R.id.btn_settings);
    btnSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

    adapter = new PagesAdapter(this, pages, this);
    pager.setAdapter(adapter);
    pager.setOffscreenPageLimit(1);
    pager.setCurrentItem(startPage, false);

    buildDots();
    updateIndicator(startPage);
    pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
      @Override public void onPageSelected(int position) {
        updateIndicator(position);
      }
    });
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

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (resultCode != RESULT_OK || data == null) return;

    String path = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
    if (path == null || path.isEmpty()) {
      log.log("onActivityResult: EXTRA_PICKED_PATH пуст для rc=" + requestCode);
      return;
    }
    File f = new File(path);
    if (!f.exists() || !f.isFile()) {
      android.widget.Toast.makeText(this, "Файл недоступен: " + f.getName(),
          android.widget.Toast.LENGTH_SHORT).show();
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
      android.widget.Toast.makeText(this, "Не удалось открыть: " + e.getMessage(),
          android.widget.Toast.LENGTH_LONG).show();
    }
  }

  /** ★ Обновление «сообщений» (события сегодня) на карточках страницы 2. */
  private void refreshCalendarCards() {
    try {
      pages.get(1).cards[0] = new PagesCatalog.Card("Календарь",
          PagesCatalog.calendarSubtitle(this), "📅", CalendarActivity.class);
      pages.get(1).cards[1] = new PagesCatalog.Card("Ежедневник",
          PagesCatalog.diarySubtitle(this), "📔", DiaryActivity.class);
      if (adapter != null) adapter.notifyItemChanged(1);
      log.log("calendar cards refreshed: " + pages.get(1).cards[0].subtitle);
    } catch (Exception e) {
      log.logError("refreshCalendarCards", e);
    }
  }

  @Override
  protected void onStart() {
    super.onStart();
    calendarUpdateReceiver = new BroadcastReceiver() {
      @Override public void onReceive(Context context, Intent intent) {
        if (intent != null && CalendarSync.ACTION_UPDATE.equals(intent.getAction())) {
          log.log("UPDATE_CALENDAR received → refresh cards");
          refreshCalendarCards();
        }
      }
    };
    IntentFilter filter = new IntentFilter(CalendarSync.ACTION_UPDATE);
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        registerReceiver(calendarUpdateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
      } else {
        registerReceiver(calendarUpdateReceiver, filter);
      }
    } catch (Exception e) {
      log.logError("register calendarUpdateReceiver", e);
    }
  }

  @Override
  protected void onStop() {
    super.onStop();
    try {
      if (calendarUpdateReceiver != null) unregisterReceiver(calendarUpdateReceiver);
    } catch (Exception ignored) {}
    calendarUpdateReceiver = null;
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
    refreshCalendarCards(); // ★ актуальные события дня при возврате на главный экран
  }
}