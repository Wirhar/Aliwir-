package com.example.aliwir;

import java.util.ArrayList;
import java.util.List;

/**
 * Единственное место, где описываются страницы и карточки. Чтобы подключить реальную активность — замени null на её класс: new Card("Калькулятор", R.drawable.ic_card_placeholder, CalculatorActivity.class)
 */
public final class PagesCatalog {

  public static final class Card {
    public final String title;
    public final int iconRes;
    public final Class<?> target; // null → PlaceholderActivity

    public Card(String title, int iconRes, Class<?> target) {
      this.title = title;
      this.iconRes = iconRes;
      this.target = target;
    }
  }

  public static final class Page {
    public final String name;
    public final Card[] cards; // ровно 4

    public Page(String name, Card[] cards) {
      this.name = name;
      this.cards = cards;
    }
  }

  private PagesCatalog() {
  }

    /** 5 страниц × 4 карточки; стартовая — центральная (индекс 2). */
  public static List<Page> build() {
    List<Page> pages = new ArrayList<>();
    for (int p = 0; p < 5; p++) {
      Card[] cards = new Card[4];
      for (int c = 0; c < 4; c++) {
        cards[c] = new Card("Стр. " + (p + 1) + " · Карточка " + (c + 1),
            R.drawable.ic_card_placeholder, null);
      }
      pages.add(new Page("Страница " + (p + 1), cards));
    }

    // ★ Принцип Barsic: реальная активность вместо заглушки.
    // Индекс 2 — стартовая (центральная) страница, карточка 0 — левая верхняя.
    pages.get(2).cards[0] =
        new Card("Файлы", R.drawable.ic_folder, FileManagerActivity.class);

    return pages;
  }
}