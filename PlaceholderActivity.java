package com.example.aliwir;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.ScrollView;
import android.widget.TextView;

/** Заглушка: показывает название карточки. Заменяется реальными активностями. */
// было:  public class PlaceholderActivity extends Activity {
public class PlaceholderActivity extends BaseActivity {

    public static final String EXTRA_TITLE = "title";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String title = getIntent().getStringExtra(EXTRA_TITLE);
        if (title == null) title = "Активность";

        TextView tv = new TextView(this);
        tv.setText("🚧 " + title + "\n\nЗдесь будет экран активности.");
        tv.setTextSize(18);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(32, 32, 32, 32);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(tv);
        setContentView(scroll);

        MealseLogger.get(this, "Placeholder").log("open: " + title);
    }
}