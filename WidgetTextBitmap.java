package com.example.aliwir;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;

/**
 * ★ Рендер текста с обводкой («подложкой цвета фона») в Bitmap для RemoteViews.
 *
 * Зачем: RemoteViews не умеет включать stroke (обводку) у TextView/TextClock,
 * поэтому текст с обводкой рисуется в Bitmap и показывается через ImageView.
 *
 * Правила обводки:
 *  - цвет обводки = цвет фона виджета (его передаёт вызывающий код);
 *  - обводка ВСЕГДА полностью непрозрачная (альфа 255): ползунок
 *    «Прозрачность фона» действует только на подложку widget_bg;
 *  - толщина обводки привязана к размеру шрифта (STROKE_FRACTION от размера),
 *    поэтому обводка повторяет контур букв и цифр, не выходя за их пределы;
 *  - альфа заливки сохраняется: приглушённый второстепенный текст (0xB3)
 *    остаётся приглушённым, при этом кольцо обводки видно полностью.
 *
 * ★ Межстрочный интервал (spacingAdjustPx, может быть отрицательным):
 *  - положительное значение — дополнительный пустой отступ СВЕРХУ строки;
 *  - отрицательное — строка подтягивается вверх: пустое пространство метрик
 *    шрифта над чернилами (descent предыдущей строки и т.п.) отрезается
 *    прямо в битмапе, поэтому строки становятся ближе стандартного;
 *  - отрезание ограничено реальными чернилами строки (Paint.getTextBounds)
 *    минус кольцо обводки — буквы, надстрочные знаки и обводка не обрезаются;
 *  - при глубоком минусе строка упирается в физический минимум:
 *    сверху — чернила этой строки, снизу — чернила предыдущей;
 *    дальше интервал не сжать без наложения букв.
 */
public final class WidgetTextBitmap {

  /** Толщина обводки как доля от размера шрифта (0.06 = 6%). */
  public static final float STROKE_FRACTION = 0.06f;

  private WidgetTextBitmap() {
  }

  /** sp → px с учётом плотности экрана. */
  public static float spToPx(Context c, float sp) {
    return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp,
        c.getResources().getDisplayMetrics());
  }

  /** dp → px. */
  public static float dpToPx(Context c, float dp) {
    return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
        c.getResources().getDisplayMetrics());
  }

  /** Толщина обводки в px: доля от размера шрифта, минимум 1px. */
  public static float strokePx(Context c, float textSizeSp) {
    float px = spToPx(c, textSizeSp);
    return Math.max(1f, px * STROKE_FRACTION);
  }

  /**
   * Рисует текст в Bitmap без изменения межстрочного интервала.
   * (См. документацию полной версии ниже.)
   */
  public static Bitmap render(Context c, String text, float textSizeSp,
                              int fillColor, int strokeColor,
                              boolean bold, int maxWidthPx) {
    return render(c, text, textSizeSp, fillColor, strokeColor, bold, maxWidthPx, 0);
  }

  /**
   * Рисует текст в Bitmap: сначала обводка (цвет фона, всегда непрозрачная),
   * затем сам текст (fillColor — цвет текста, альфа сохраняется).
   *
   * @param text            строка (null или пустая → пробел: сохраняет высоту строки);
   * @param textSizeSp      размер шрифта в sp;
   * @param fillColor       цвет текста (альфа учитывается);
   * @param strokeColor     цвет обводки — принудительно делается непрозрачным;
   * @param bold            полужирный шрифт (время в шапке);
   * @param maxWidthPx      максимальная ширина текста в px (0 — без ограничения,
   *                        иначе текст сжимается с многоточием; отступ обводки
   *                        учитывается, чтобы многоточие не срезалось кольцом);
   * @param spacingAdjustPx коррекция межстрочного интервала в px: &gt;0 — пустой
   *                        отступ сверху; &lt;0 — подтягивание вверх: сначала
   *                        сжимается пустое место НАД чернилами строки, затем
   *                        пустой «спуск» ПОД чернилами (зона descent без
   *                        хвостов); оба лимита — реальные чернила (getTextBounds)
   *                        минус кольцо обводки, буквы не обрезаются;
   *                        0 — стандартная геометрия строки.
   * @return Bitmap с плотностью экрана (ImageView wrap_content покажет его
   *         в натуральных dp), либо null при ошибке.
   */
  public static Bitmap render(Context c, String text, float textSizeSp,
                              int fillColor, int strokeColor,
                              boolean bold, int maxWidthPx, int spacingAdjustPx) {
    try {
      if (c == null) return null;
      int dpi = c.getResources().getDisplayMetrics().densityDpi;
      if (text == null || text.length() == 0) text = " ";

      float sizePx = spToPx(c, textSizeSp);
      float stroke = strokePx(c, textSizeSp);
      int pad = (int) Math.ceil(stroke) + 1;

      TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
      paint.setTextSize(sizePx);
      paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
      paint.setColor(fillColor);

      CharSequence shown = text;
      if (maxWidthPx > 0) {
        int avail = Math.max(1, maxWidthPx - pad * 2);
        CharSequence ell = TextUtils.ellipsize(text, paint, avail, TextUtils.TruncateAt.END);
        if (ell != null && ell.length() > 0) shown = ell.toString();
      }
      if (shown == null || shown.length() == 0) shown = " ";
      String s = shown.toString();

      Paint.FontMetrics fm = paint.getFontMetrics();
      int ascent = (int) Math.floor(fm.ascent);
      int descent = (int) Math.ceil(fm.descent);
      int textW = (int) Math.ceil(paint.measureText(s));

      // реальные чернила строки (без пустого пространства метрик)
      Rect ink = new Rect();
      paint.getTextBounds(s, 0, s.length(), ink);

      // сколько пустого места над чернилами (паддинг + ascent без чернил)
      int emptyTop = ink.isEmpty() ? 0 : ((pad - ascent) + ink.top);

      // сколько можно отрезать сверху и снизу, не задев чернила и кольцо обводки
      int trimTop = 0;
      int trimBottom = 0;
      if (spacingAdjustPx < 0 && !ink.isEmpty()) {
        int budget = -spacingAdjustPx;
        int safeTop = Math.max(0, emptyTop - (int) Math.ceil(stroke));
        trimTop = Math.min(budget, safeTop);
        int rest = budget - trimTop;
        if (rest > 0) {
          // пустое место под чернилами: зона спуска (descent − ink.bottom)
          // плюс нижний паддинг, минус кольцо обводки
          int safeBottom = Math.max(0, (descent + pad) - ink.bottom
              - (int) Math.ceil(stroke));
          trimBottom = Math.min(rest, safeBottom);
        }
      }
      int topPad = spacingAdjustPx > 0 ? pad + spacingAdjustPx : pad;

      int w = textW + pad * 2;
      int h = (descent - ascent) + pad + topPad - trimTop - trimBottom;
      if (w < 1) w = 1;
      if (h < 1) h = 1;

      Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
      bmp.setDensity(dpi);
      Canvas canvas = new Canvas(bmp);
      float baseline = topPad - ascent - trimTop;

      // 1) обводка: цвет фона, всегда 100% непрозрачная; половина толщины
      //    уйдёт под сам текст — снаружи останется ровно толщина обводки
      Paint strokePaint = new Paint(paint);
      strokePaint.setColor(strokeColor | 0xFF000000);
      strokePaint.setStyle(Paint.Style.STROKE);
      strokePaint.setStrokeJoin(Paint.Join.ROUND);
      strokePaint.setStrokeCap(Paint.Cap.ROUND);
      strokePaint.setStrokeWidth(stroke * 2f);
      canvas.drawText(s, pad, baseline, strokePaint);

      // 2) сам текст поверх обводки (альфа заливки сохраняется)
      canvas.drawText(s, pad, baseline, paint);
      return bmp;
    } catch (Throwable t) {
      if (c != null) MealseLogger.get(c, "WidgetTextBitmap").logError("render", t);
      return null;
    }
  }
}
