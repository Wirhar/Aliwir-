package com.example.aliwir;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ★ Единая точка маскирования чувствительных данных перед записью в лог.
 * Используется MealseLogger, ServerService, MealseApp, DeviceInfoHelper.
 */
public final class LogRedact {

  private static final Pattern P_HEX = Pattern.compile("\\b[0-9a-fA-F]{16,64}\\b");
  private static final Pattern P_MAC = Pattern.compile("\\b(?:[0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}\\b");
  private static final Pattern P_IP  = Pattern.compile("\\b(\\d{1,3}\\.\\d{1,3}\\.\\d{1,3})\\.\\d{1,3}\\b");

  private LogRedact() {}

  /** Маскирует MAC, IP и длинные hex-идентификаторы (ANDROID_ID, fingerprint). */
  public static String redact(String s) {
    if (s == null) return "null";
    try {
      String out = s;

      Matcher m = P_MAC.matcher(out);
      StringBuilder sb = new StringBuilder();
      while (m.find()) {
        m.appendReplacement(sb, Matcher.quoteReplacement(m.group().substring(0, 8) + ":…"));
      }
      m.appendTail(sb);
      out = sb.toString();

      out = P_IP.matcher(out).replaceAll("$1.x");

      m = P_HEX.matcher(out);
      sb = new StringBuilder();
      while (m.find()) {
        String v = m.group();
        m.appendReplacement(sb, Matcher.quoteReplacement(v.substring(0, 4) + "…(" + v.length() + ")"));
      }
      m.appendTail(sb);
      return sb.toString();
    } catch (Throwable t) {
      return "len=" + s.length();
    }
  }

  /** Для payload сообщений: содержимое не пишем вообще. */
  public static String redactPreview(String s, int maxChars) {
    if (s == null) return "null";
    return "len=" + s.length() + " (содержимое скрыто)";
  }

  /** URL без query/fragment (там бывают токены) + маскирование хоста. */
  public static String redactUrl(String url) {
    if (url == null) return "null";
    try {
      int q = url.indexOf('?');
      String base = q >= 0 ? url.substring(0, q) : url;
      int h = base.indexOf('#');
      if (h >= 0) base = base.substring(0, h);
      return redact(base) + (q >= 0 ? "?…" : "");
    } catch (Throwable t) {
      return "url(len=" + url.length() + ")";
    }
  }
}