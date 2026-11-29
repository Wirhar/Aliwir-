package com.example.aliwir;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.viewpager2.widget.ViewPager2;

import java.util.List;

/**
 * Главная страница: перелистывание страниц с карточками (принцип Barsic).
 * - Без заголовка приложения и без «Главное меню».
 * - Сверху — панель управления (control_panel) под будущие кнопки.
 * - На каждой странице 4 карточки для запуска активностей.
 * - Стартовая страница — в центре, свайп в обе стороны.
 */
// было:  public class MainActivity extends Activity {
public class MainActivity extends BaseActivity {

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

        log = MealseLogger.get(this, "MainActivity");
        log.log("onCreate");

        pages = PagesCatalog.build();
        startPage = pages.size() / 2; // центр: свайп и влево, и вправо

        // Панель управления вместо заголовка — кнопки добавятся позже
        LinearLayout controlPanel = findViewById(R.id.control_panel);

        pager = findViewById(R.id.pager);
        dots = findViewById(R.id.page_indicator);
        pageLabel = findViewById(R.id.page_label);

        //pager.setAdapter(new PagesAdapter(this, pages));
        pager.setOffscreenPageLimit(1);
        pager.setCurrentItem(startPage, false);

        buildDots();
        updateIndicator(startPage);

        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateIndicator(position);
                log.log("page → " + (position + 1) + "/" + pages.size());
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
            ((ImageView) dots.getChildAt(i)).setImageResource(
                    i == position ? R.drawable.dot_active : R.drawable.dot_inactive);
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
}