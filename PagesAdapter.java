package com.example.aliwir;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/**
 * Адаптер страниц с карточками для ViewPager2.
 * Принцип перенесён из Barsic (MenuActionsFragment):
 * клик по карточке → лог → явный Intent → startActivity().
 * Карточка с target == null открывает PlaceholderActivity с её названием.
 */
public class PagesAdapter extends RecyclerView.Adapter<PagesAdapter.PageHolder> {

    private static final long CLICK_DEBOUNCE_MS = 400; // защита от двойного тапа

    private final Activity activity;
    private final List<PagesCatalog.Page> pages;
    private final MealseLogger log;
    private long lastClickAt = 0L;

    public PagesAdapter(Activity activity, List<PagesCatalog.Page> pages) {
        this.activity = activity;
        this.pages = pages;
        this.log = MealseLogger.get(activity, "PagesAdapter");
    }

    @NonNull
    @Override
    public PageHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View pageView = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_page, parent, false);
        // ViewPager2 требует, чтобы страница заполняла весь pager
        pageView.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return new PageHolder(pageView);
    }

    @Override
    public void onBindViewHolder(@NonNull PageHolder holder, int position) {
        PagesCatalog.Page page = pages.get(position);
        for (int i = 0; i < holder.cardViews.length && i < page.cards.length; i++) {
            bindCard(holder.cardViews[i], page.cards[i]);
        }
    }

    private void bindCard(View cardView, PagesCatalog.Card card) {
        ((ImageView) cardView.findViewById(R.id.card_icon)).setImageResource(card.iconRes);
        ((TextView) cardView.findViewById(R.id.card_title)).setText(card.title);
        cardView.setOnClickListener(v -> openCard(card));
    }

    /** Принцип Barsic: клик по карточке запускает активность явным Intent. */
    private void openCard(PagesCatalog.Card card) {
        long now = SystemClock.elapsedRealtime();
        if (now - lastClickAt < CLICK_DEBOUNCE_MS) return;
        lastClickAt = now;

        boolean hasTarget = card.target != null;
        Class<?> target = hasTarget ? card.target : PlaceholderActivity.class;
        log.log("card click: " + card.title + " → " + target.getSimpleName());

        try {
            Intent intent = new Intent(activity, target);
            if (!hasTarget) {
                intent.putExtra(PlaceholderActivity.EXTRA_TITLE, card.title);
            }
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            log.logError("openCard", e);
            Toast.makeText(activity, "Не удалось открыть: " + card.title, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public int getItemCount() {
        return pages.size();
    }

    /** Страница: 2 ряда по 2 карточки (item_page.xml + item_card.xml). */
    static class PageHolder extends RecyclerView.ViewHolder {
        final View[] cardViews = new View[4];

        PageHolder(@NonNull View pageView) {
            super(pageView);
            LinearLayout row0 = pageView.findViewById(R.id.row_0);
            LinearLayout row1 = pageView.findViewById(R.id.row_1);
            LayoutInflater inflater = LayoutInflater.from(pageView.getContext());
            for (int i = 0; i < cardViews.length; i++) {
                LinearLayout row = (i < 2) ? row0 : row1;
                // inflate с parent, но attachToRoot=false — сохраняются
                // layout_weight/0dp из item_card.xml (карточки делят ряд поровну)
                View card = inflater.inflate(R.layout.item_card, row, false);
                row.addView(card);
                cardViews[i] = card;
            }
        }
    }
}