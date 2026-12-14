package com.example.aliwir;

import java.util.ArrayList;
import java.util.List;

/**
 * Единственное место, где описываются страницы и карточки.
 *
 * CardAction:
 *   OPEN_ACTIVITY     — обычный запуск target-активности (карточки меню);
 *   PICK_AND_OPEN_*   — сначала pick-режим ФМ (выбор файла), затем открытие
 *                       выбранным просмотрщиком (MAS_TextEditor / ImagePreview /
 *                       MAS_VideoPlayerActivity). target в этом случае игнорируется.
 */
public final class PagesCatalog {

  public enum CardAction {
    OPEN_ACTIVITY,
    PICK_AND_OPEN_TEXT,
    PICK_AND_OPEN_IMAGE,
    PICK_AND_OPEN_VIDEO
  }

  public static final class Card {
    public final String title;
    public final String subtitle;
    public final String icon;
    public final Class<?> target;     // только для OPEN_ACTIVITY
    public final CardAction action;

    public Card(String title, String subtitle, String icon, Class<?> target) {
      this(title, subtitle, icon, target, CardAction.OPEN_ACTIVITY);
    }

    public Card(String title, String subtitle, String icon,
                Class<?> target, CardAction action) {
      this.title = title;
      this.subtitle = subtitle;
      this.icon = icon;
      this.target = target;
      this.action = action != null ? action : CardAction.OPEN_ACTIVITY;
    }
  }

  public static final class Page {
    public final String name;
    public final Card[] cards;

    public Page(String name, Card[] cards) {
      this.name = name;
      this.cards = cards;
    }
  }

  private PagesCatalog() {
  }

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

    // Страница 2 (центральная, стартовая) — меню
    pages.get(2).cards[0] = new Card(
        "Файловый менеджер",
        "Просмотр и управление файлами",
        "📂",
        FileManagerActivity.class);

    pages.get(2).cards[1] = new Card(
        "Wi-Fi Direct",
        "Сопряжение и передача файлов",
        "📡",
        WifiDirectActivity.class);

    // ★ Страница 3 (свайп справа налево от центральной) — внутренние просмотрщики
    pages.get(3).cards[0] = new Card(
        "Текстовый редактор",
        "Открыть .txt/.md/.log/.json",
        "📝",
        null,
        CardAction.PICK_AND_OPEN_TEXT);

    pages.get(3).cards[1] = new Card(
        "Просмотр фото",
        "Открыть изображение",
        "🖼",
        null,
        CardAction.PICK_AND_OPEN_IMAGE);

    pages.get(3).cards[2] = new Card(
        "Видеоплеер",
        "Открыть видео",
        "🎬",
        null,
        CardAction.PICK_AND_OPEN_VIDEO);

    return pages;
  }
}