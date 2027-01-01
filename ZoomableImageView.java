package com.example.aliwir;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/** ImageView с pinch-zoom, панорамированием, double-tap и одиночным тапом. Без AppCompat. */
public class ZoomableImageView extends ImageView {

    private final Matrix matrix = new Matrix();
    private final float[] vals = new float[9];
    private float minScale = 1f, maxScale = 8f;
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    private float lastX, lastY;
    private boolean dragging;
    private Runnable onSingleTap;

    public ZoomableImageView(Context c, AttributeSet a) {
        super(c, a);
        setScaleType(ScaleType.MATRIX);
        scaleDetector = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                float factor = d.getScaleFactor();
                matrix.getValues(vals);
                float cur = vals[Matrix.MSCALE_X];
                float next = Math.max(minScale, Math.min(maxScale, cur * factor));
                factor = next / cur;
                matrix.postScale(factor, factor, d.getFocusX(), d.getFocusY());
                setImageMatrix(matrix);
                return true;
            }
        });
        gestureDetector = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDoubleTap(MotionEvent e) {
                matrix.getValues(vals);
                float cur = vals[Matrix.MSCALE_X];
                if (cur > minScale * 1.1f) fitCenter();
                else { matrix.postScale(2.5f, 2.5f, e.getX(), e.getY()); setImageMatrix(matrix); }
                return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                if (onSingleTap != null) onSingleTap.run();
                return true;
            }
        });
    }

    public void setOnSingleTap(Runnable r) { onSingleTap = r; }

    @Override public void setImageDrawable(Drawable d) {
        super.setImageDrawable(d);
        post(this::fitCenter);
    }

    public void fitCenter() {
        Drawable d = getDrawable();
        if (d == null || getWidth() == 0) return;
        float dw = d.getIntrinsicWidth(), dh = d.getIntrinsicHeight();
        float scale = Math.min(getWidth() / dw, getHeight() / dh);
        minScale = scale;
        matrix.reset();
        matrix.postScale(scale, scale);
        matrix.postTranslate((getWidth() - dw * scale) / 2f, (getHeight() - dh * scale) / 2f);
        setImageMatrix(matrix);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        scaleDetector.onTouchEvent(e);
        gestureDetector.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = e.getX(); lastY = e.getY(); dragging = true; break;
            case MotionEvent.ACTION_MOVE:
                if (dragging && !scaleDetector.isInProgress() && e.getPointerCount() == 1) {
                    matrix.getValues(vals);
                    if (vals[Matrix.MSCALE_X] > minScale * 1.01f) {
                        matrix.postTranslate(e.getX() - lastX, e.getY() - lastY);
                        setImageMatrix(matrix);
                    }
                    lastX = e.getX(); lastY = e.getY();
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false; break;
        }
        return true;
    }
}