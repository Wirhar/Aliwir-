package com.example.aliwir;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Раздел «Разрешения» для SettingsActivity.
 *
 * Строит список разрешений с состоянием и кнопкой явного принятия:
 *  • обычные runtime-разрешения Android;
 *  • специальные (все файлы, точные будильники, без оптимизации батареи);
 *  • ★ Xiaomi MIUI/HyperOS: Автозапуск, Контроль активности («Нет ограничений»),
 *    «Всплывающие окна в фоне», показ на экране блокировки — без них виджет
 *    ежедневника на рабочем столе показывает «не удалось добавить виджет»,
 *    т.к. система убивает фоновый процесс-провайдер.
 *
 * Использование:
 *   AppPermissions.render(this, findViewById(R.id.permissions_container)); // onCreate
 *   AppPermissions.render(this, findViewById(R.id.permissions_container)); // onResume
 */
public final class AppPermissions {

  private static final String TAG = "AppPermissions";

  private static final int REQ_NOTIFICATIONS = 1201;
  private static final int REQ_LOCATION = 1202;
  private static final int REQ_NEARBY = 1203;
  private static final int REQ_MEDIA = 1204;

  /** Состояние разрешения. */
  private enum State { GRANTED, DENIED, MANUAL }

  private interface Checker { State get(Activity a); }
  private interface Action { void run(Activity a); }

  private static final class Perm {
    final String title, why;
    final Checker checker;
    final Action action;
    final String button;
    Perm(String title, String why, String button, Checker c, Action a) {
      this.title = title; this.why = why; this.button = button;
      this.checker = c; this.action = a;
    }
  }

  private AppPermissions() {}

  // ============================================================
  // Публичная точка входа
  // ============================================================

  /** Перерисовывает раздел целиком (дёшево: ~12 строк). Вызывать в onCreate и onResume. */
  public static void render(Activity a, ViewGroup container) {
    if (a == null || container == null) return;
    MealseLogger log = MealseLogger.get(a, TAG);
    container.removeAllViews();

    List<Perm> perms = buildList(a);

    int granted = 0, denied = 0, manual = 0;
    for (Perm p : perms) {
      State s = safeState(a, p);
      if (s == State.GRANTED) granted++;
      else if (s == State.DENIED) denied++;
      else manual++;
    }

    TextView summary = new TextView(a);
    summary.setText("Разрешено: " + granted + " · не разрешено: " + denied
        + " · проверить вручную: " + manual);
    summary.setTextColor(a.getColor(denied > 0 ? R.color.warning : R.color.text_secondary));
    summary.setTextSize(13);
    summary.setPadding(0, 0, 0, dp(a, 8));
    container.addView(summary);

    for (Perm p : perms) container.addView(buildRow(a, p));

    log.log("render: granted=" + granted + ", denied=" + denied + ", manual=" + manual
        + ", sdk=" + Build.VERSION.SDK_INT + ", device=" + Build.MANUFACTURER + " " + Build.MODEL);
  }

  private static State safeState(Activity a, Perm p) {
    try { return p.checker.get(a); }
    catch (Throwable t) {
      MealseLogger.get(a, TAG).logError("state: " + p.title, t);
      return State.MANUAL;
    }
  }

  // ============================================================
  // Список разрешений
  // ============================================================

  private static List<Perm> buildList(Activity a) {
    List<Perm> l = new ArrayList<>();

    // ---------- ★ HyperOS / MIUI: критично для виджета ----------

    l.add(new Perm("Автозапуск (Xiaomi)",
        "Без него HyperOS не даёт лончеру поднять процесс виджета в фоне — "
            + "на рабочем столе будет «не удалось добавить виджет».",
        "Открыть",
        act -> State.MANUAL,
        AppPermissions::openAutostart));

    l.add(new Perm("Контроль активности → «Нет ограничений»",
        "Снимает ограничение батареи: процесс виджета не убивается сразу после ухода "
            + "с экрана приложения.",
        "Открыть",
        act -> State.MANUAL,
        AppPermissions::openMiuiPower));

    l.add(new Perm("Всплывающие окна в фоновом режиме",
        "Разрешение MIUI/HyperOS. Нужно, чтобы фоновые напоминания и обновление "
            + "виджета не блокировались.",
        "Открыть",
        act -> State.MANUAL,
        AppPermissions::openMiuiPermEditor));

    l.add(new Perm("Показ на экране блокировки",
        "Для визуальных напоминаний календаря на экране блокировки.",
        "Открыть",
        act -> State.MANUAL,
        AppPermissions::openMiuiPermEditor));

    // ---------- Специальные разрешения Android ----------

    l.add(new Perm("Без оптимизации батареи (Android)",
        "Стандартный запрос Doze-исключения. Дополняет «Контроль активности» Xiaomi.",
        "Разрешить",
        AppPermissions::stateBattery,
        AppPermissions::requestBattery));

    l.add(new Perm("Доступ ко всем файлам",
        "Файловый менеджер и логи в общей папке. Android 11+.",
        "Разрешить",
        AppPermissions::stateAllFiles,
        AppPermissions::requestAllFiles));

    l.add(new Perm("Точные будильники и напоминания",
        "Звуковые напоминания календаря и ежедневника срабатывают минута в минуту.",
        "Разрешить",
        AppPermissions::stateExactAlarm,
        AppPermissions::requestExactAlarm));

    l.add(new Perm("Уведомления",
        "Напоминания о событиях и «сообщение» о задачах дня на экране блокировки.",
        "Разрешить",
        AppPermissions::stateNotifications,
        AppPermissions::requestNotifications));

    // ---------- Runtime-разрешения ----------

    l.add(new Perm("Местоположение",
        "Требуется системой для обнаружения устройств Wi-Fi Direct.",
        "Разрешить",
        act -> has(act, android.Manifest.permission.ACCESS_FINE_LOCATION),
        act -> request(act, new String[] { android.Manifest.permission.ACCESS_FINE_LOCATION }, REQ_LOCATION)));

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      l.add(new Perm("Устройства поблизости",
          "Wi-Fi Direct на Android 13+ (без доступа к геоданным).",
          "Разрешить",
          act -> has(act, android.Manifest.permission.NEARBY_WIFI_DEVICES),
          act -> request(act, new String[] { android.Manifest.permission.NEARBY_WIFI_DEVICES }, REQ_NEARBY)));

      l.add(new Perm("Фото, видео и аудио",
          "Просмотрщики изображений/видео и списки документов.",
          "Разрешить",
          AppPermissions::stateMedia,
          act -> request(act, new String[] {
              android.Manifest.permission.READ_MEDIA_IMAGES,
              android.Manifest.permission.READ_MEDIA_VIDEO,
              android.Manifest.permission.READ_MEDIA_AUDIO }, REQ_MEDIA)));
    }

    // ---------- Служебное ----------

    l.add(new Perm("Все настройки приложения",
        "Если нужный пункт не открылся — здесь он доступен вручную.",
        "Открыть",
        act -> State.MANUAL,
        AppPermissions::openAppDetails));

    l.add(new Perm("Настройки виджета ежедневника",
        "Включение, размер, тема и диагностика регистрации виджета.",
        "Открыть",
        act -> State.MANUAL,
        act -> {
          try { act.startActivity(new Intent(act, DiaryWidgetSettingsActivity.class)); }
          catch (Throwable t) { toast(act, "Не удалось открыть настройки виджета"); }
        }));

    return l;
  }

  // ============================================================
  // Строка UI
  // ============================================================

  private static LinearLayout buildRow(Activity a, Perm p) {
    State s = safeState(a, p);

    LinearLayout card = new LinearLayout(a);
    card.setOrientation(LinearLayout.VERTICAL);
    int pad = dp(a, 12);
    card.setPadding(pad, pad, pad, pad);
    card.setBackgroundColor(a.getColor(R.color.surface_alt));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.bottomMargin = dp(a, 8);
    card.setLayoutParams(lp);

    LinearLayout top = new LinearLayout(a);
    top.setOrientation(LinearLayout.HORIZONTAL);
    top.setGravity(Gravity.CENTER_VERTICAL);

    LinearLayout texts = new LinearLayout(a);
    texts.setOrientation(LinearLayout.VERTICAL);
    texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

    TextView title = new TextView(a);
    title.setText(p.title);
    title.setTextColor(a.getColor(R.color.text_primary));
    title.setTextSize(15);
    texts.addView(title);

    TextView status = new TextView(a);
    status.setText(s == State.GRANTED ? "✅ Разрешено"
        : s == State.DENIED ? "⚠️ Не разрешено" : "❔ Проверьте вручную");
    status.setTextColor(a.getColor(s == State.GRANTED ? R.color.success
        : s == State.DENIED ? R.color.warning : R.color.text_hint));
    status.setTextSize(12);
    texts.addView(status);

    TextView why = new TextView(a);
    why.setText(p.why);
    why.setTextColor(a.getColor(R.color.text_secondary));
    why.setTextSize(11);
    why.setPadding(0, dp(a, 4), 0, 0);
    texts.addView(why);

    top.addView(texts);

    Button btn = new Button(a);
    btn.setText(s == State.GRANTED ? "Изменить" : p.button);
    btn.setTextSize(12);
    btn.setTextColor(a.getColor(R.color.on_accent));
    btn.setBackgroundColor(a.getColor(s == State.DENIED ? R.color.accent : R.color.text_hint));
    btn.setOnClickListener(v -> {
      MealseLogger.get(a, TAG).log("action: " + p.title);
      try { p.action.run(a); }
      catch (Throwable t) {
        MealseLogger.get(a, TAG).logError("action: " + p.title, t);
        openAppDetails(a);
      }
    });
    top.addView(btn);

    card.addView(top);
    return card;
  }

  // ============================================================
  // Проверки состояния
  // ============================================================

  private static State has(Activity a, String perm) {
    return a.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED
        ? State.GRANTED : State.DENIED;
  }

  private static State stateNotifications(Activity a) {
    NotificationManager nm = (NotificationManager) a.getSystemService(Context.NOTIFICATION_SERVICE);
    boolean enabled = nm == null || nm.areNotificationsEnabled();
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      return enabled && has(a, android.Manifest.permission.POST_NOTIFICATIONS) == State.GRANTED
          ? State.GRANTED : State.DENIED;
    }
    return enabled ? State.GRANTED : State.DENIED;
  }

  private static State stateAllFiles(Activity a) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return State.GRANTED;
    return Environment.isExternalStorageManager() ? State.GRANTED : State.DENIED;
  }

  private static State stateExactAlarm(Activity a) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return State.GRANTED;
    AlarmManager am = (AlarmManager) a.getSystemService(Context.ALARM_SERVICE);
    return am != null && am.canScheduleExactAlarms() ? State.GRANTED : State.DENIED;
  }

  private static State stateBattery(Activity a) {
    PowerManager pm = (PowerManager) a.getSystemService(Context.POWER_SERVICE);
    return pm != null && pm.isIgnoringBatteryOptimizations(a.getPackageName())
        ? State.GRANTED : State.DENIED;
  }

  private static State stateMedia(Activity a) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return State.GRANTED;
    return has(a, android.Manifest.permission.READ_MEDIA_IMAGES) == State.GRANTED
        && has(a, android.Manifest.permission.READ_MEDIA_VIDEO) == State.GRANTED
        && has(a, android.Manifest.permission.READ_MEDIA_AUDIO) == State.GRANTED
        ? State.GRANTED : State.DENIED;
  }

  // ============================================================
  // Запросы / переходы
  // ============================================================

  private static void request(Activity a, String[] perms, int code) {
    try { a.requestPermissions(perms, code); }
    catch (Throwable t) { MealseLogger.get(a, TAG).logError("requestPermissions", t); }
  }

  private static void requestNotifications(Activity a) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        && has(a, android.Manifest.permission.POST_NOTIFICATIONS) == State.DENIED) {
      request(a, new String[] { android.Manifest.permission.POST_NOTIFICATIONS }, REQ_NOTIFICATIONS);
      return;
    }
    // Уведомления выключены в настройках системы
    try {
      Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
      i.putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName());
      a.startActivity(i);
    } catch (Throwable t) { openAppDetails(a); }
  }

  private static void requestAllFiles(Activity a) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) { toast(a, "Не требуется на этой версии Android"); return; }
    Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:" + a.getPackageName()));
    if (!start(a, i)) start(a, new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
  }

  private static void requestExactAlarm(Activity a) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) { toast(a, "Не требуется на этой версии Android"); return; }
    Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
        Uri.parse("package:" + a.getPackageName()));
    if (!start(a, i)) openAppDetails(a);
  }

  private static void requestBattery(Activity a) {
    Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:" + a.getPackageName()));
    if (!start(a, i)) start(a, new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
  }

  /** ★ Автозапуск MIUI/HyperOS. */
  private static void openAutostart(Activity a) {
    List<Intent> tries = new ArrayList<>();
    tries.add(component("com.miui.securitycenter",
        "com.miui.permcenter.autostart.AutoStartManagementActivity"));
    tries.add(component("com.miui.securitycenter",
        "com.miui.permcenter.autostart.AutoStartManagementActivity2"));
    tries.add(component("com.android.settings",
        "com.miui.permcenter.autostart.AutoStartManagementActivity"));
    if (!startAny(a, tries)) {
      openAppDetails(a);
      toast(a, "Найдите «Автозапуск» и включите для Aliwir");
    }
  }

  /** ★ Контроль активности / «Нет ограничений» MIUI. */
  private static void openMiuiPower(Activity a) {
    List<Intent> tries = new ArrayList<>();
    Intent h = component("com.miui.powerkeeper",
        "com.miui.powerkeeper.ui.HiddenAppsConfigActivity");
    if (h != null) {
      h.putExtra("package_name", a.getPackageName());
      h.putExtra("package_label", appLabel(a));
    }
    tries.add(h);
    tries.add(component("com.miui.powerkeeper",
        "com.miui.powerkeeper.ui.HiddenAppsContainerManagementActivity"));
    tries.add(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    if (!startAny(a, tries)) {
      openAppDetails(a);
      toast(a, "Батарея → «Нет ограничений»");
    }
  }

  /** ★ Редактор разрешений MIUI (всплывающие окна в фоне, экран блокировки). */
  private static void openMiuiPermEditor(Activity a) {
    List<Intent> tries = new ArrayList<>();
    String[] classes = {
        "com.miui.permcenter.permissions.PermissionsEditorActivity",
        "com.miui.permcenter.permissions.AppPermissionsEditorActivity"
    };
    for (String cls : classes) {
      Intent i = component("com.miui.securitycenter", cls);
      if (i != null) { i.putExtra("extra_pkgname", a.getPackageName()); tries.add(i); }
    }
    Intent byAction = new Intent("miui.intent.action.APP_PERM_EDITOR");
    byAction.putExtra("extra_pkgname", a.getPackageName());
    tries.add(byAction);
    if (!startAny(a, tries)) {
      openAppDetails(a);
      toast(a, "Разрешения → «Всплывающие окна в фоне» → Разрешить");
    }
  }

  private static void openAppDetails(Activity a) {
    start(a, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:" + a.getPackageName())));
  }

  // ============================================================
  // Утилиты
  // ============================================================

  private static Intent component(String pkg, String cls) {
    Intent i = new Intent();
    i.setComponent(new ComponentName(pkg, cls));
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    return i;
  }

  private static boolean start(Activity a, Intent i) {
    if (i == null) return false;
    try {
      a.startActivity(i);
      MealseLogger.get(a, TAG).log("opened: " + i);
      return true;
    } catch (Throwable t) {
      MealseLogger.get(a, TAG).warn("не открылось: " + i + " — " + t.getMessage());
      return false;
    }
  }

  private static boolean startAny(Activity a, List<Intent> list) {
    for (Intent i : list) if (start(a, i)) return true;
    return false;
  }

  private static String appLabel(Activity a) {
    try { return a.getApplicationInfo().loadLabel(a.getPackageManager()).toString(); }
    catch (Throwable t) { return a.getPackageName(); }
  }

  private static int dp(Activity a, int v) {
    return Math.round(v * a.getResources().getDisplayMetrics().density);
  }

  private static void toast(Activity a, String msg) {
    Toast.makeText(a, msg, Toast.LENGTH_LONG).show();
  }
}