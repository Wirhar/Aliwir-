package com.example.aliwir;

import android.app.AlertDialog;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Рендерит Menu как список «иконка + название» (без обрезки до значков). */
public final class IconTitleMenu {

    public interface Dispatch { void onItem(MenuItem item); }

    private IconTitleMenu() {}

    public static void show(Context ctx, String title, Menu menu, Dispatch dispatch) {
        final List<MenuItem> items = new ArrayList<>();
        for (int i = 0; i < menu.size(); i++) {
            MenuItem mi = menu.getItem(i);
            if (mi.isVisible()) items.add(mi);
        }
        if (items.isEmpty()) return;

        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public MenuItem getItem(int p) { return items.get(p); }
            @Override public long getItemId(int p) { return p; }
            @Override public View getView(int p, View cv, ViewGroup parent) {
                View v = cv != null ? cv : LayoutInflater.from(ctx)
                    .inflate(R.layout.item_icon_title, parent, false);
                MenuItem mi = getItem(p);
                ImageView icon = v.findViewById(R.id.it_icon);
                TextView tv = v.findViewById(R.id.it_title);
                if (mi.getIcon() != null) { icon.setImageDrawable(mi.getIcon()); icon.setVisibility(View.VISIBLE); }
                else icon.setVisibility(View.GONE);
                tv.setText(mi.getTitle());
                v.setAlpha(mi.isEnabled() ? 1f : 0.4f);
                return v;
            }
        };

        // ★ setAdapter есть у Builder, а не у AlertDialog
        new AlertDialog.Builder(ctx)
            .setTitle(title)
            .setAdapter(adapter, (d, which) -> {
                d.dismiss();
                MenuItem mi = items.get(which);
                if (mi.hasSubMenu()) {
                    show(ctx, String.valueOf(mi.getTitle()), mi.getSubMenu(), dispatch);
                } else {
                    dispatch.onItem(mi);
                }
            })
            .show();
    }
}