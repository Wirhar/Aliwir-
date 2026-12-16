package com.example.aliwir;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.style.LineBackgroundSpan;

/**
 * Сплошное подчёркивание заданного цвета, НЕ меняющее цвет текста.
 * Рисует линию под каждой строкой (учитывает переносы), в отличие от
 * UnderlineSpan/paint-flag, которые красят линию цветом текста.
 */
public class ColoredUnderlineSpan implements LineBackgroundSpan {

    private final Paint linePaint;
    private final float gapPx;

    public ColoredUnderlineSpan(int color, float thicknessPx) {
        float th = Math.max(1f, thicknessPx);
        this.gapPx = th;
        linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setColor(color);
        linePaint.setStrokeWidth(th);
        linePaint.setStyle(Paint.Style.STROKE);
    }

    @Override
    public void drawBackground(Canvas canvas, Paint paint, int left, int right,
                               int top, int baseline, int bottom,
                               CharSequence text, int start, int end, int lineNumber) {
        if (end <= start) return;
        float width = paint.measureText(text, start, end);
        if (width <= 0) return;
        float y = baseline + paint.descent() + gapPx;
        canvas.drawLine(left, y, left + width, y, linePaint);
    }
}