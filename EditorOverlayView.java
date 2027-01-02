package com.example.aliwir;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Оверлей редактора: CROP / DRAW / MEASURE / PERSPECTIVE / TEXT. Координаты инструментов — в пикселях Bitmap.
 *
 * DRAW: список штрихов (цвет + ширина у каждого), собственные undo/redo внутри сессии.
 */
public class EditorOverlayView extends View {

  public static final int NONE = 0, CROP = 1, DRAW = 2, MEASURE = 3, PERSPECTIVE = 4, TEXT = 5;
  private int mode = NONE;

  // ================= Crop =================

  public interface OnCropChangedListener {
    void onCropChanged(int w, int h);
  }

  private OnCropChangedListener cropListener;

  private static final int D_NONE = 0, D_NEW = 1, D_MOVE = 2, D_L = 3, D_R = 4, D_T = 5, D_B = 6,
      D_TL = 7, D_TR = 8, D_BR = 9, D_BL = 10, D_RULER_L = 11, D_RULER_R = 12, D_RULER_T = 13,
      D_RULER_B = 14;
  private static final int MIN_SIZE = 8;

  private final Rect crop = new Rect();
  private final Rect cropStart = new Rect();
  private int cropDrag = D_NONE;
  private float downVx, downVy;
  private int downBx, downBy;

  private final Paint scrim = new Paint();
  private final Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint thirds = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint handle = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint handleDot = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint seg = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint drop = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint dropDot = new Paint(Paint.ANTI_ALIAS_FLAG);

  // ================= Draw (штрихи) =================

  public static class Stroke {
    public final Path path = new Path();
    public final int color;
    public final float widthPx;

    Stroke(int color, float widthPx) {
      this.color = color;
      this.widthPx = widthPx;
    }
  }

  public interface OnDrawChangedListener {
    void onDrawChanged(boolean canUndo, boolean canRedo);
  }

  private OnDrawChangedListener drawListener;

  private final List<Stroke> strokes = new ArrayList<>();
  private final ArrayDeque<Stroke> drawRedoStack = new ArrayDeque<>();
  private Stroke currentStroke;
  private int drawColor = Color.RED;
  private float drawWidthPx = 8;
  private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

  // ================= Measure / Perspective =================

  private float mx1, my1, mx2, my2;
  private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private String measureText = "";
  private final float[] quad = new float[8];
  private int dragCorner = -1;
  private final Paint quadPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

  // ================= Text =================

  private final Rect textRect = new Rect();
  private final Rect textStart = new Rect();
  private int textDrag = D_NONE;
  private float tDownVx, tDownVy;
  private int tDownBx, tDownBy;
  private String textValue = "";
  private float textSizePx = 48;
  private int textColor = Color.WHITE;
  private float textDeg = 0;
  private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint dash = new Paint(Paint.ANTI_ALIAS_FLAG);

  // ================= Mapping =================

  private float scaleX = 1, scaleY = 1, offX = 0, offY = 0;
  private int bw, bh;

  public EditorOverlayView(Context c, AttributeSet a) {
    super(c, a);
    scrim.setColor(Color.argb(140, 0, 0, 0));
    frame.setStyle(Paint.Style.STROKE);
    frame.setColor(Color.WHITE);
    frame.setStrokeWidth(dp(2));
    thirds.setStyle(Paint.Style.STROKE);
    thirds.setColor(Color.argb(90, 255, 255, 255));
    thirds.setStrokeWidth(dp(1));
    handle.setColor(Color.WHITE);
    handleDot.setColor(0xFF4FC3F7);
    track.setColor(Color.argb(70, 255, 255, 255));
    track.setStrokeWidth(dp(3));
    track.setStrokeCap(Paint.Cap.ROUND);
    seg.setColor(0xFF4FC3F7);
    seg.setStrokeWidth(dp(4));
    seg.setStrokeCap(Paint.Cap.ROUND);
    drop.setColor(0xFF4FC3F7);
    dropDot.setColor(Color.WHITE);

    strokePaint.setStyle(Paint.Style.STROKE);
    strokePaint.setStrokeCap(Paint.Cap.ROUND);
    strokePaint.setStrokeJoin(Paint.Join.ROUND);

    linePaint.setColor(Color.YELLOW);
    linePaint.setStrokeWidth(3);
    linePaint.setTextSize(36);
    quadPaint.setStyle(Paint.Style.STROKE);
    quadPaint.setColor(Color.CYAN);
    quadPaint.setStrokeWidth(3);
    handlePaint.setColor(Color.CYAN);

    dash.setStyle(Paint.Style.STROKE);
    dash.setColor(0xFF4FC3F7);
    dash.setStrokeWidth(dp(2));
    dash.setPathEffect(new DashPathEffect(new float[] { dp(8), dp(6) }, 0));
    textPaint.setTextAlign(Paint.Align.CENTER);
  }

  // ================= Публичное API =================

  public void setOnCropChangedListener(OnCropChangedListener l) {
    cropListener = l;
    notifyCrop();
  }

  public void setOnDrawChangedListener(OnDrawChangedListener l) {
    drawListener = l;
    notifyDraw();
  }

  public void setMapping(int bw, int bh, float sx, float sy, float ox, float oy) {
    this.bw = bw;
    this.bh = bh;
    scaleX = sx;
    scaleY = sy;
    offX = ox;
    offY = oy;
    if (mode == CROP) {
      if (crop.isEmpty() || crop.right > bw || crop.bottom > bh || crop.width() < MIN_SIZE
          || crop.height() < MIN_SIZE)
        crop.set(bw / 4, bh / 4, bw * 3 / 4, bh * 3 / 4);
      notifyCrop();
    }
    if (mode == PERSPECTIVE && quad[2] == 0) {
      float ix = bw * 0.1f, iy = bh * 0.1f;
      quad[0] = ix;
      quad[1] = iy;
      quad[2] = bw - ix;
      quad[3] = iy;
      quad[4] = bw - ix;
      quad[5] = bh - iy;
      quad[6] = ix;
      quad[7] = bh - iy;
    }
    if (mode == TEXT && (textRect.isEmpty() || textRect.right > bw || textRect.bottom > bh))
      textRect.set(bw / 4, bh / 2 - bh / 16, bw * 3 / 4, bh / 2 + bh / 16);
    invalidate();
  }

  public void setMode(int m) {
    mode = m;
    dragCorner = -1;
    cropDrag = D_NONE;
    textDrag = D_NONE;
    currentStroke = null;
    if (m == PERSPECTIVE)
      quad[2] = 0;
    if (m == CROP)
      notifyCrop();
    if (m == DRAW)
      notifyDraw();
    invalidate();
  }

  public Rect getCrop() {
    return new Rect(crop);
  }

  public String getMeasureText() {
    return measureText;
  }

  public float[] getQuad() {
    return quad.clone();
  }

  public Rect getTextRect() {
    return new Rect(textRect);
  }

  public int getBitmapWidth() {
    return bw;
  }

  public int getBitmapHeight() {
    return bh;
  }

  public void setTextParams(String s, float sizePx, int color, float deg) {
    textValue = s == null ? "" : s;
    textSizePx = sizePx;
    textColor = color;
    textDeg = deg;
    invalidate();
  }

  public void setCropSize(int w, int h) {
    if (mode != CROP || bw <= 0 || bh <= 0)
      return;
    w = cl(w, MIN_SIZE, bw);
    h = cl(h, MIN_SIZE, bh);
    int left = cl(crop.left, 0, bw - w);
    int top = cl(crop.top, 0, bh - h);
    crop.set(left, top, left + w, top + h);
    notifyCrop();
    invalidate();
  }

  // ================= Draw API =================

  public void setDrawParams(int color, float widthPx) {
    drawColor = color;
    drawWidthPx = Math.max(1, widthPx);
  }

  public void setDrawColor(int c) {
    drawColor = c;
  }

  public void clearDraw() {
    strokes.clear();
    drawRedoStack.clear();
    currentStroke = null;
    notifyDraw();
    invalidate();
  }

  public boolean canDrawUndo() {
    return !strokes.isEmpty();
  }

  public boolean canDrawRedo() {
    return !drawRedoStack.isEmpty();
  }

  public void drawUndo() {
    if (strokes.isEmpty())
      return;
    drawRedoStack.push(strokes.remove(strokes.size() - 1));
    currentStroke = null;
    notifyDraw();
    invalidate();
  }

  public void drawRedo() {
    if (drawRedoStack.isEmpty())
      return;
    strokes.add(drawRedoStack.pop());
    notifyDraw();
    invalidate();
  }

  /** Отрисовка всех штрихов в координатах Bitmap (для предпросмотра и штампа). */
  public void renderDrawTo(Canvas c) {
    for (Stroke s : strokes) {
      strokePaint.setColor(s.color);
      strokePaint.setStrokeWidth(s.widthPx);
      c.drawPath(s.path, strokePaint);
    }
  }

  /** Совместимость: объединённый путь всех штрихов. */
  public Path getDrawPath() {
    Path p = new Path();
    for (Stroke s : strokes)
      p.addPath(s.path);
    return p;
  }

  private void notifyDraw() {
    if (drawListener != null)
      drawListener.onDrawChanged(canDrawUndo(), canDrawRedo());
  }

  private void notifyCrop() {
    if (cropListener != null && mode == CROP && crop.width() > 0 && crop.height() > 0)
      cropListener.onCropChanged(crop.width(), crop.height());
  }

  private float toBx(float x) {
    return (x - offX) / scaleX;
  }

  private float toBy(float y) {
    return (y - offY) / scaleY;
  }

  private float toVx(float x) {
    return x * scaleX + offX;
  }

  private float toVy(float y) {
    return y * scaleY + offY;
  }

  private float rulerY() {
    return dp(18);
  }

  private float rulerX() {
    return dp(18);
  }

  // ================= Отрисовка =================

  @Override
  protected void onDraw(Canvas c) {
    if (mode == CROP) {
      float l = toVx(crop.left), t = toVy(crop.top), r = toVx(crop.right), b = toVy(crop.bottom);
      c.drawRect(0, 0, getWidth(), t, scrim);
      c.drawRect(0, b, getWidth(), getHeight(), scrim);
      c.drawRect(0, t, l, b, scrim);
      c.drawRect(r, t, getWidth(), b, scrim);
      c.drawRect(l, t, r, b, frame);
      float w3 = (r - l) / 3f, h3 = (b - t) / 3f;
      for (int i = 1; i < 3; i++) {
        c.drawLine(l + w3 * i, t, l + w3 * i, b, thirds);
        c.drawLine(l, t + h3 * i, r, t + h3 * i, thirds);
      }
      corner(c, l, t);
      corner(c, r, t);
      corner(c, r, b);
      corner(c, l, b);
      bar(c, (l + r) / 2f, t, true);
      bar(c, (l + r) / 2f, b, true);
      bar(c, l, (t + b) / 2f, false);
      bar(c, r, (t + b) / 2f, false);
      drawTopRuler(c, l, r);
      drawLeftRuler(c, t, b);
    } else if (mode == DRAW) {
      c.save();
      c.translate(offX, offY);
      c.scale(scaleX, scaleY);
      renderDrawTo(c);
      c.restore();
    } else if (mode == MEASURE) {
      c.drawLine(toVx(mx1), toVy(my1), toVx(mx2), toVy(my2), linePaint);
      c.drawText(measureText, toVx(mx2) + 10, toVy(my2) - 10, linePaint);
    } else if (mode == PERSPECTIVE) {
      for (int i = 0; i < 4; i++) {
        int j = (i + 1) % 4;
        c.drawLine(toVx(quad[i * 2]), toVy(quad[i * 2 + 1]), toVx(quad[j * 2]),
            toVy(quad[j * 2 + 1]), quadPaint);
      }
      for (int i = 0; i < 4; i++)
        c.drawCircle(toVx(quad[i * 2]), toVy(quad[i * 2 + 1]), 16, handlePaint);
    } else if (mode == TEXT) {
      float l = toVx(textRect.left), t = toVy(textRect.top), r = toVx(textRect.right),
          b = toVy(textRect.bottom);
      c.drawRect(l, t, r, b, dash);
      corner(c, l, t);
      corner(c, r, t);
      corner(c, r, b);
      corner(c, l, b);
      if (!textValue.isEmpty()) {
        textPaint.setColor(textColor);
        textPaint.setTextSize(textSizePx * scaleX);
        float cx = (l + r) / 2f, cy = (t + b) / 2f;
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseY = cy - (fm.ascent + fm.descent) / 2f;
        c.save();
        c.rotate(textDeg, cx, cy);
        c.drawText(textValue, cx, baseY, textPaint);
        c.restore();
      }
    }
  }

  private void corner(Canvas c, float x, float y) {
    c.drawCircle(x, y, dp(8), handle);
    c.drawCircle(x, y, dp(4), handleDot);
  }

  private void bar(Canvas c, float x, float y, boolean horizontal) {
    float len = dp(14), th = dp(3);
    if (horizontal)
      c.drawRoundRect(x - len, y - th, x + len, y + th, th, th, handle);
    else
      c.drawRoundRect(x - th, y - len, x + th, y + len, th, th, handle);
  }

  private void drawTopRuler(Canvas c, float l, float r) {
    float y = rulerY();
    float a = clF(l, dp(10), getWidth() - dp(10));
    float b = clF(r, dp(10), getWidth() - dp(10));
    c.drawLine(dp(10), y, getWidth() - dp(10), y, track);
    c.drawLine(a, y, b, y, seg);
    dropDown(c, a, y);
    dropDown(c, b, y);
  }

  private void drawLeftRuler(Canvas c, float t, float b) {
    float x = rulerX();
    float a = clF(t, dp(10), getHeight() - dp(10));
    float bb = clF(b, dp(10), getHeight() - dp(10));
    c.drawLine(x, dp(10), x, getHeight() - dp(10), track);
    c.drawLine(x, a, x, bb, seg);
    dropRight(c, x, a);
    dropRight(c, x, bb);
  }

  private void dropDown(Canvas c, float x, float yTip) {
    float r = dp(9), tip = dp(10);
    float cy = yTip - tip - r;
    Path p = new Path();
    p.moveTo(x, yTip);
    p.lineTo(x - r * 0.85f, cy + r * 0.45f);
    p.lineTo(x + r * 0.85f, cy + r * 0.45f);
    p.close();
    c.drawPath(p, drop);
    c.drawCircle(x, cy, r, drop);
    c.drawCircle(x, cy, dp(3), dropDot);
  }

  private void dropRight(Canvas c, float xTip, float y) {
    float r = dp(9), tip = dp(10);
    float cx = xTip - tip - r;
    Path p = new Path();
    p.moveTo(xTip, y);
    p.lineTo(cx + r * 0.45f, y - r * 0.85f);
    p.lineTo(cx + r * 0.45f, y + r * 0.85f);
    p.close();
    c.drawPath(p, drop);
    c.drawCircle(cx, y, r, drop);
    c.drawCircle(cx, y, dp(3), dropDot);
  }

  // ================= Касания =================

  @Override
  public boolean onTouchEvent(MotionEvent e) {
    if (mode == NONE)
      return false;
    float vx = e.getX(), vy = e.getY();
    float bx = toBx(vx), by = toBy(vy);

    if (mode == CROP) {
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          downVx = vx;
          downVy = vy;
          downBx = (int) bx;
          downBy = (int) by;
          cropStart.set(crop);
          cropDrag = hitRect(vx, vy, crop, true);
          if (cropDrag == D_NEW) {
            int sx = cl(downBx, 0, bw - 1), sy = cl(downBy, 0, bh - 1);
            crop.set(sx, sy, Math.min(bw, sx + MIN_SIZE), Math.min(bh, sy + MIN_SIZE));
            cropStart.set(crop);
            notifyCrop();
          }
          break;
        case MotionEvent.ACTION_MOVE: {
          Rect before = new Rect(crop);
          dragRect(cropStart, crop, cropDrag, bx, by, downVx, downVy, downBx, downBy);
          if (!crop.equals(before))
            notifyCrop();
          break;
        }
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          cropDrag = D_NONE;
          break;
      }
      invalidate();
      return true;
    }

    if (mode == DRAW) {
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          currentStroke = new Stroke(drawColor, drawWidthPx);
          currentStroke.path.moveTo(bx, by);
          currentStroke.path.lineTo(bx, by); // точка при тапе (ROUND cap)
          strokes.add(currentStroke);
          drawRedoStack.clear();
          notifyDraw();
          break;
        case MotionEvent.ACTION_MOVE:
          if (currentStroke != null)
            currentStroke.path.lineTo(bx, by);
          break;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          currentStroke = null;
          notifyDraw();
          break;
      }
      invalidate();
      return true;
    }

    if (mode == MEASURE) {
      if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
        mx1 = bx;
        my1 = by;
        mx2 = bx;
        my2 = by;
      } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
        mx2 = bx;
        my2 = by;
      }
      float dx = mx2 - mx1, dy = my2 - my1;
      measureText = String.format(java.util.Locale.US, "%.0f px / %.1f°",
          (float) Math.sqrt(dx * dx + dy * dy), (float) Math.toDegrees(Math.atan2(dy, dx)));
      invalidate();
      return true;
    }

    if (mode == PERSPECTIVE) {
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          dragCorner = nearestCorner(vx, vy);
          break;
        case MotionEvent.ACTION_MOVE:
          if (dragCorner >= 0) {
            quad[dragCorner * 2] = bx;
            quad[dragCorner * 2 + 1] = by;
          }
          break;
        case MotionEvent.ACTION_UP:
          dragCorner = -1;
          break;
      }
      invalidate();
      return true;
    }

    if (mode == TEXT) {
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          tDownVx = vx;
          tDownVy = vy;
          tDownBx = (int) bx;
          tDownBy = (int) by;
          textStart.set(textRect);
          textDrag = hitRect(vx, vy, textRect, false);
          if (textDrag == D_NEW) {
            int sx = cl(tDownBx, 0, bw - 1), sy = cl(tDownBy, 0, bh - 1);
            textRect.set(sx, sy, Math.min(bw, sx + MIN_SIZE), Math.min(bh, sy + MIN_SIZE));
            textStart.set(textRect);
          }
          break;
        case MotionEvent.ACTION_MOVE:
          dragRect(textStart, textRect, textDrag, bx, by, tDownVx, tDownVy, tDownBx, tDownBy);
          break;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          textDrag = D_NONE;
          break;
      }
      invalidate();
      return true;
    }
    return false;
  }

  private int hitRect(float vx, float vy, Rect r, boolean rulers) {
    float l = toVx(r.left), t = toVy(r.top), rr = toVx(r.right), b = toVy(r.bottom);
    float tol = dp(30);
    if (rulers) {
      float ry = rulerY(), rx = rulerX();
      float al = clF(l, dp(10), getWidth() - dp(10)), ar = clF(rr, dp(10), getWidth() - dp(10));
      float at = clF(t, dp(10), getHeight() - dp(10)), ab = clF(b, dp(10), getHeight() - dp(10));
      if (near(vx, vy, al, ry - dp(10), tol))
        return D_RULER_L;
      if (near(vx, vy, ar, ry - dp(10), tol))
        return D_RULER_R;
      if (near(vx, vy, rx - dp(10), at, tol))
        return D_RULER_T;
      if (near(vx, vy, rx - dp(10), ab, tol))
        return D_RULER_B;
    }
    float ct = dp(26);
    if (near(vx, vy, l, t, ct))
      return D_TL;
    if (near(vx, vy, rr, t, ct))
      return D_TR;
    if (near(vx, vy, rr, b, ct))
      return D_BR;
    if (near(vx, vy, l, b, ct))
      return D_BL;
    float et = dp(18);
    if (Math.abs(vy - t) < et && vx > l && vx < rr)
      return D_T;
    if (Math.abs(vy - b) < et && vx > l && vx < rr)
      return D_B;
    if (Math.abs(vx - l) < et && vy > t && vy < b)
      return D_L;
    if (Math.abs(vx - rr) < et && vy > t && vy < b)
      return D_R;
    if (vx > l && vx < rr && vy > t && vy < b)
      return D_MOVE;
    return D_NEW;
  }

  private void dragRect(Rect start, Rect out, int drag, float bx, float by, float dVx, float dVy,
      int dBx, int dBy) {
    if (drag == D_NONE)
      return;
    int dx = Math.round(bx - toBx(dVx)), dy = Math.round(by - toBy(dVy));
    Rect n = new Rect(start);
    switch (drag) {
      case D_MOVE: {
        int w = start.width(), h = start.height();
        n.left = cl(start.left + dx, 0, bw - w);
        n.top = cl(start.top + dy, 0, bh - h);
        n.right = n.left + w;
        n.bottom = n.top + h;
        break;
      }
      case D_L:
      case D_RULER_L:
        n.left = cl(start.left + dx, 0, start.right - MIN_SIZE);
        break;
      case D_R:
      case D_RULER_R:
        n.right = cl(start.right + dx, start.left + MIN_SIZE, bw);
        break;
      case D_T:
      case D_RULER_T:
        n.top = cl(start.top + dy, 0, start.bottom - MIN_SIZE);
        break;
      case D_B:
      case D_RULER_B:
        n.bottom = cl(start.bottom + dy, start.top + MIN_SIZE, bh);
        break;
      case D_TL:
        n.left = cl(start.left + dx, 0, start.right - MIN_SIZE);
        n.top = cl(start.top + dy, 0, start.bottom - MIN_SIZE);
        break;
      case D_TR:
        n.right = cl(start.right + dx, start.left + MIN_SIZE, bw);
        n.top = cl(start.top + dy, 0, start.bottom - MIN_SIZE);
        break;
      case D_BR:
        n.right = cl(start.right + dx, start.left + MIN_SIZE, bw);
        n.bottom = cl(start.bottom + dy, start.top + MIN_SIZE, bh);
        break;
      case D_BL:
        n.left = cl(start.left + dx, 0, start.right - MIN_SIZE);
        n.bottom = cl(start.bottom + dy, start.top + MIN_SIZE, bh);
        break;
      case D_NEW: {
        int cx = cl((int) bx, 0, bw), cy = cl((int) by, 0, bh);
        n.left = Math.min(dBx, cx);
        n.right = Math.max(dBx, cx);
        n.top = Math.min(dBy, cy);
        n.bottom = Math.max(dBy, cy);
        if (n.right - n.left < MIN_SIZE)
          n.right = Math.min(bw, n.left + MIN_SIZE);
        if (n.bottom - n.top < MIN_SIZE)
          n.bottom = Math.min(bh, n.top + MIN_SIZE);
        break;
      }
    }
    out.set(n);
  }

  private boolean near(float x, float y, float px, float py, float tol) {
    float dx = x - px, dy = y - py;
    return dx * dx + dy * dy <= tol * tol;
  }

  private int nearestCorner(float vx, float vy) {
    int best = -1;
    float bd = 60 * 60;
    for (int i = 0; i < 4; i++) {
      float dx = toVx(quad[i * 2]) - vx, dy = toVy(quad[i * 2 + 1]) - vy;
      float d = dx * dx + dy * dy;
      if (d < bd) {
        bd = d;
        best = i;
      }
    }
    return best;
  }

  private static int cl(int v, int a, int b) {
    return v < a ? a : v > b ? b : v;
  }

  private static float clF(float v, float a, float b) {
    return v < a ? a : v > b ? b : v;
  }

  private int dp(int v) {
    return Math.round(v * getResources().getDisplayMetrics().density);
  }
}