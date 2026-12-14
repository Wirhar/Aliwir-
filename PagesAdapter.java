package com.example.aliwir;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

import android.app.Activity;
import android.content.Intent;

/**
 * Адаптер страниц для ViewPager2. Карточки во всю строку — как в Barsic (page_menu_actions.xml): эмодзи слева, заголовок + подзаголовок, стрелка ▶ справа. Клик → лог → явный Intent → startActivity() (принцип MenuActionsFragment).
 */
public class PagesAdapter extends RecyclerView.Adapter<PagesAdapter.PageHolder> {

  private static final long CLICK_DEBOUNCE_MS = 400; // защита от двойного тапа

  /** Колбэк в MainActivity для pick-режима и запуска просмотрщиков. */
  public interface OnCardActionHandler {
    void onPickFor(int requestCode);
  }

  public static final int REQ_PICK_FOR_TEXT = 6001;
  public static final int REQ_PICK_FOR_IMAGE = 6002;
  public static final int REQ_PICK_FOR_VIDEO = 6003;

  private final Activity activity;
  private final List<PagesCatalog.Page> pages;
  private final MealseLogger log;
  private long lastClickAt = 0L;

  private final OnCardActionHandler actionHandler;

  public PagesAdapter(Activity activity, List<PagesCatalog.Page> pages,
      OnCardActionHandler actionHandler) {
    this.activity = activity;
    this.pages = pages;
    this.actionHandler = actionHandler;
    this.log = MealseLogger.get(activity, "PagesAdapter");
  }

  @NonNull
  @Override
  public PageHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    View pageView = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_page, parent,
        false);
    // ViewPager2 требует, чтобы страница заполняла весь pager
    pageView.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT));
    return new PageHolder(pageView);
  }

  @Override
  public void onBindViewHolder(@NonNull PageHolder holder, int position) {
    PagesCatalog.Page page = pages.get(position);
    holder.container.removeAllViews();
    LayoutInflater inflater = LayoutInflater.from(holder.container.getContext());
    for (PagesCatalog.Card card : page.cards) {
      // inflate с parent, attachToRoot=false — сохраняется marginBottom=12dp
      View cardView = inflater.inflate(R.layout.item_card, holder.container, false);
      bindCard(cardView, card);
      holder.container.addView(cardView);
    }
  }

  private void bindCard(View cardView, PagesCatalog.Card card) {
    ((TextView) cardView.findViewById(R.id.card_icon)).setText(card.icon);
    ((TextView) cardView.findViewById(R.id.card_title)).setText(card.title);

    TextView subtitle = cardView.findViewById(R.id.card_subtitle);
    if (card.subtitle == null || card.subtitle.isEmpty()) {
      subtitle.setVisibility(View.GONE);
    } else {
      subtitle.setVisibility(View.VISIBLE);
      subtitle.setText(card.subtitle);
    }

    cardView.setOnClickListener(v -> openCard(card));
  }

  /** Принцип Barsic: клик по карточке запускает активность явным Intent. */
  /** Клик по карточке: обычный запуск target-активности ИЛИ pick-файл. */
  private void openCard(PagesCatalog.Card card) {
    long now = SystemClock.elapsedRealtime();
    if (now - lastClickAt < CLICK_DEBOUNCE_MS)
      return;
    lastClickAt = now;

    log.log("card click: " + card.title + ", action=" + card.action);

    switch (card.action) {
      case PICK_AND_OPEN_TEXT:
        if (actionHandler != null)
          actionHandler.onPickFor(REQ_PICK_FOR_TEXT);
        return;
      case PICK_AND_OPEN_IMAGE:
        if (actionHandler != null)
          actionHandler.onPickFor(REQ_PICK_FOR_IMAGE);
        return;
      case PICK_AND_OPEN_VIDEO:
        if (actionHandler != null)
          actionHandler.onPickFor(REQ_PICK_FOR_VIDEO);
        return;

      case OPEN_ACTIVITY:
      default:
        // обычный запуск (как было)
        boolean hasTarget = card.target != null;
        Class<?> target = hasTarget ? card.target : PlaceholderActivity.class;
        try {
          Intent intent = new Intent(activity, target);
          if (!hasTarget) {
            intent.putExtra(PlaceholderActivity.EXTRA_TITLE, card.title);
          }
          activity.startActivity(intent);
        } catch (android.content.ActivityNotFoundException e) {
          log.logError("openCard", e);
          android.widget.Toast.makeText(activity, "Не удалось открыть: " + card.title,
              android.widget.Toast.LENGTH_SHORT).show();
        }
    }
  }

  @Override
  public int getItemCount() {
    return pages.size();
  }

  /** Страница: вертикальный контейнер карточек во всю строку. */
  static class PageHolder extends RecyclerView.ViewHolder {
    final LinearLayout container;

    PageHolder(@NonNull View pageView) {
      super(pageView);
      container = pageView.findViewById(R.id.cards_container);
    }
  }
}