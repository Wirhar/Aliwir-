package com.example.aliwir;

import java.util.ArrayList;
import java.util.List;

/**
 * Единственное место, где описываются страницы и карточки. Карточки как в Barsic: эмодзи-иконка, заголовок, подзаголовок. Чтобы подключить реальную активность — замени null на её класс.
 */
public final class PagesCatalog {

  public static final class Card {
    public final String title;
    public final String subtitle;
    public final String icon; // эмодзи, как в Barsic (🌐 📂 📄)
    public final Class<?> target; // null → PlaceholderActivity

    public Card(String title, String subtitle, String icon, Class<?> target) {
      this.title = title;
      this.subtitle = subtitle;
      this.icon = icon;
      this.target = target;
    }
  }

  public static final class Page {
    public final String name;
    public final Card[] cards; // количество любое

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
            "Здесь будет экран активности", "🚧", null);
      }
      pages.add(new Page("Страница " + (p + 1), cards));
    }

    // ★ Карточка один в один как в Barsic: те же иконка и тексты
    pages.get(2).cards[0] = new Card("Файловый менеджер", "Просмотр и управление файлами", "📂",
        FileManagerActivity.class);

    // ★ Под карточкой файлового менеджера — сопряжение Wi-Fi Direct
    pages.get(2).cards[1] = new Card("Wi-Fi Direct", "Сопряжение и передача файлов", "📡",
        WifiDirectActivity.class);

    return pages;
  }
}