package com.example.aliwir;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

/**
 * Круговой индикатор: диаметр = 2/3 ширины экрана, толщина линии 5dp.
 * Дуга заполняется по процентам, цвет плавно идёт от холодного (синий, 240°)
 * к горячему (красный, 0°) через HSV.
 */
public class CircleProgressView extends View {

    private float percent = 0f;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final float strokePx;
    private final int diameter;

    public CircleProgressView(Context c) { this(c, null); }

    public CircleProgressView(Context c, AttributeSet a) {
        super(c, a);
        strokePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 5f,
                getResources().getDisplayMetrics());
        diameter = (int) (getResources().getDisplayMetrics().widthPixels * 2f / 3f);

        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(strokePx);
        track.setColor(getResources().getColor(R.color.divider, getContext().getTheme()));

        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(strokePx);
        arc.setStrokeCap(Paint.Cap.ROUND);

        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 24f,
                getResources().getDisplayMetrics()));
        text.setColor(getResources().getColor(R.color.text_primary, getContext().getTheme()));
    }

    public void setPercent(float p) {
        percent = Math.max(0f, Math.min(100f, p));
        invalidate();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int size = diameter + (int) Math.ceil(strokePx * 2);
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = diameter / 2f;
        oval.set(cx - r, cy - r, cx + r, cy + r);

        canvas.drawArc(oval, 0f, 360f, false, track);

        // 240° (синий, холод) → 0° (красный, жар)
        float hue = 240f * (1f - percent / 100f);
        arc.setColor(Color.HSVToColor(new float[]{hue, 1f, 1f}));
        canvas.drawArc(oval, -90f, 360f * percent / 100f, false, arc);

        String s = ((int) percent) + "%";
        canvas.drawText(s, cx, cy - (text.descent() + text.ascent()) / 2f, text);
    }
}