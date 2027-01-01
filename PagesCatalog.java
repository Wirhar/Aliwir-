package com.example.aliwir;

import android.content.Context;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Единственное место, где описываются страницы и карточки. ★ Страница 2 (индекс 1 — свайп СЛЕВА НАПРАВО от стартовой центральной страницы): карточки «Календарь» и «Ежедневник» (перенос из Barsic). ★ Подзаголовки карточек показывают события на сегодня — «сообщения» главного экрана.
 */
public final class PagesCatalog {

  public enum CardAction {
    OPEN_ACTIVITY, PICK_AND_OPEN_TEXT, PICK_AND_OPEN_IMAGE, PICK_AND_OPEN_VIDEO
  }

  public static final class Card {
    public final String title;
    public final String subtitle;
    public final String icon;
    public final Class<?> target;
    public final CardAction action;

    public Card(String title, String subtitle, String icon, Class<?> target) {
      this(title, subtitle, icon, target, CardAction.OPEN_ACTIVITY);
    }

    public Card(String title, String subtitle, String icon, Class<?> target, CardAction action) {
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
    for (int p = 0; p < 7; p++) { // было: p < 6
      Card[] cards = new Card[4];
      for (int c = 0; c < 4; c++) {
        cards[c] = new Card("Стр. " + (p + 1) + " · Карточка " + (c + 1),
            "Здесь будет экран активности", "🚧", null);
      }
      pages.add(new Page("Страница " + (p + 1), cards));
    }

    // ★ Электродвигатели — на странице 1 (после календаря и ежедневника)
    pages.get(0).cards[0] = new Card("Электродвигателя", "Справочник двигателей", "⚡",
        MotorListActivity.class);
    // ★ Технологические единицы — под электродвигателями (страница 0)
    pages.get(0).cards[1] = new Card("Технологические единицы", "Справочник тех. единиц", "⚙️",
        TechUnitListActivity.class);

    // ★ Страница 2 (индекс 1): свайп слева направо от центра — Календарь и Ежедневник
    pages.get(1).cards[0] = new Card("Календарь", "Планирование событий", "📅",
        CalendarActivity.class);
    pages.get(1).cards[1] = new Card("Ежедневник", "Заметки и события", "📔", DiaryActivity.class);

    // Страница 3 (стартовая, индекс 2) — меню
    pages.get(2).cards[0] = new Card("Файловый менеджер", "Просмотр и управление файлами", "📂",
        FileManagerActivity.class);
    pages.get(2).cards[1] = new Card("Wi-Fi Direct", "Сопряжение и передача файлов", "📡",
        WifiDirectActivity.class);
    // ★ Медиа-папки — под Wi-Fi Direct на стартовой странице
    pages.get(2).cards[2] = new Card("Медиа-папки", "Папки → плитки медиа", "🗂",
        FolderCardsActivity.class);

    // Страница 4 — текстовый редактор
    pages.get(3).cards[0] = new Card("Текстовый редактор", "Новый документ", "📝",
        MAS_TextEditor.class);

    // Страница 5 — изображения
    pages.get(4).cards[0] = new Card("Просмотр фото", "Пустой экран · меню «Открыть»", "🖼",
        ImagePreviewActivity.class);

    // ★ Фоторедактор — под «Просмотр фото»
    pages.get(4).cards[1] = new Card("Фоторедактор", "Редактирование изображений", "🎨",
        ImageEditorActivity.class);

    // Страница 6 — видео
    pages.get(5).cards[0] = new Card("Видеоплеер", "Пустой экран · «Открыть» / «Все видео»", "🎬",
        MAS_VideoPlayerActivity.class);

    // Страница 7 — аудио
    pages.get(6).cards[0] = new Card("Аудиоплеер", "Пустой экран · «Открыть» / «Все аудио»", "🎵",
        MAS_AudioPlayerActivity.class);

    return pages;
  }

  /** Сборка с живыми подзаголовками календарных карточек (события на сегодня). */
  public static List<Page> build(Context context) {
    List<Page> pages = build();
    pages.get(1).cards[0] = new Card("Календарь", calendarSubtitle(context), "📅",
        CalendarActivity.class);
    pages.get(1).cards[1] = new Card("Ежедневник", diarySubtitle(context), "📔",
        DiaryActivity.class);
    return pages;
  }

  /** «Сегодня: N событий» — по объединённому хранилищу календаря (включая синхронизированный дневник). */
  public static String calendarSubtitle(Context c) {
    try {
      CalendarStorageManager sm = new CalendarStorageManager(c);
      int n = sm.getEventCountForDate(DiaryDates.startOfDay(System.currentTimeMillis()));
      sm.close();
      return "Сегодня: " + n + " " + NotificationHelper.plural(n, "событие", "события", "событий");
    } catch (Exception e) {
      return "Планирование событий";
    }
  }

  public static String diarySubtitle(Context c) {
    try {
      DiaryStorageManager sm = new DiaryStorageManager(c);
      int today = sm.getEventCountForDate(DiaryDates.startOfDay(System.currentTimeMillis()));
      int active = sm.getAllActiveEvents().size();
      sm.close();
      return "Сегодня: " + today + " · активных записей: " + active;
    } catch (Exception e) {
      return "Заметки и события";
    }
  }
}