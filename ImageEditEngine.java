package com.example.aliwir;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.media.FaceDetector;

import java.util.ArrayDeque;

/** Пиксельные операции над Bitmap + стек отмены (в памяти). */
public class ImageEditEngine {

  private Bitmap current;
  private final ArrayDeque<Bitmap> undo = new ArrayDeque<>();
  private final ArrayDeque<Bitmap> redo = new ArrayDeque<>();
  private static final int MAX_UNDO = 6;

  public void load(Bitmap b) {
    clear();
    current = b;
  }

  public Bitmap get() {
    return current;
  }

  public boolean canUndo() {
    return !undo.isEmpty();
  }

  public boolean canRedo() {
    return !redo.isEmpty();
  }

  private void push() {
    undo.addLast(current
        .copy(current.getConfig() == null ? Bitmap.Config.ARGB_8888 : current.getConfig(), false));
    if (undo.size() > MAX_UNDO) {
      Bitmap old = undo.removeFirst();
      old.recycle();
    }
    for (Bitmap b : redo)
      b.recycle();
    redo.clear();
  }

  public void undo() {
    if (undo.isEmpty())
      return;
    redo.addLast(current);
    current = undo.removeLast();
  }

  public void redo() {
    if (redo.isEmpty())
      return;
    undo.addLast(current);
    current = redo.removeLast();
  }

  public void clear() {
    for (Bitmap b : undo)
      b.recycle();
    for (Bitmap b : redo)
      b.recycle();
    undo.clear();
    redo.clear();
  }

  private void set(Bitmap b) {
    push();
    current = b;
  }

  // ================= Трансформация =================

  public void rotate90() {
    Matrix m = new Matrix();
    m.postRotate(90);
    set(Bitmap.createBitmap(current, 0, 0, current.getWidth(), current.getHeight(), m, true));
  }

  public void rotateAngle(float deg) {
    Matrix m = new Matrix();
    m.postRotate(deg);
    set(Bitmap.createBitmap(current, 0, 0, current.getWidth(), current.getHeight(), m, true));
  }

  public void flip(boolean horizontal) {
    Matrix m = new Matrix();
    m.postScale(horizontal ? -1 : 1, horizontal ? 1 : -1);
    set(Bitmap.createBitmap(current, 0, 0, current.getWidth(), current.getHeight(), m, true));
  }

  public void resize(int w, int h) {
    if (w < 1 || h < 1)
      return;
    set(Bitmap.createScaledBitmap(current, w, h, true));
  }

  public void crop(Rect r) {
    r.intersect(0, 0, current.getWidth(), current.getHeight());
    if (r.width() < 1 || r.height() < 1)
      return;
    set(Bitmap.createBitmap(current, r.left, r.top, r.width(), r.height()));
  }

  /** InstaFill (базовый): растягивает края до целевого соотношения. */
  /** InstaFill (content-aware): расширение холста до targetRatio с достройкой фона. */
  public void instaFill(float targetRatio) {
    int w = current.getWidth(), h = current.getHeight();
    int nw = w, nh = h;
    if ((float) w / h < targetRatio)
      nw = Math.round(h * targetRatio);
    else
      nh = Math.round(w / targetRatio);
    if (nw == w && nh == h)
      return;
    int ox = (nw - w) / 2, oy = (nh - h) / 2;

    int[] src = new int[w * h];
    current.getPixels(src, 0, w, 0, 0, w, h);
    int[] out = new int[nw * nh];
    boolean[] border = new boolean[nw * nh];

    // зерно: внутренность = оригинал, границы = отражение оригинала
    for (int y = 0; y < nh; y++)
      for (int x = 0; x < nw; x++) {
        int sx = x - ox, sy = y - oy;
        if (sx >= 0 && sx < w && sy >= 0 && sy < h)
          out[y * nw + x] = src[sy * w + sx];
        else {
          int rx = reflect(sx, 0, w - 1), ry = reflect(sy, 0, h - 1);
          out[y * nw + x] = src[ry * w + rx];
          border[y * nw + x] = true;
        }
      }
    // диффузия только по границам — сглаживает швы, продолжая цвета/структуру фона
    int[] tmp = out.clone();
    for (int it = 0; it < 24; it++) {
      for (int y = 0; y < nh; y++)
        for (int x = 0; x < nw; x++) {
          int i = y * nw + x;
          if (!border[i])
            continue;
          int r = 0, g = 0, b = 0, n = 0;
          int[] nb = { i - 1, i + 1, i - nw, i + nw };
          for (int k = 0; k < 4; k++) {
            int j = nb[k];
            if (k == 0 && x == 0)
              continue;
            if (k == 1 && x == nw - 1)
              continue;
            if (j < 0 || j >= nw * nh)
              continue;
            int p = out[j];
            r += Color.red(p);
            g += Color.green(p);
            b += Color.blue(p);
            n++;
          }
          if (n > 0)
            tmp[i] = Color.rgb(r / n, g / n, b / n);
        }
      System.arraycopy(tmp, 0, out, 0, out.length);
    }
    Bitmap res = Bitmap.createBitmap(nw, nh, Bitmap.Config.ARGB_8888);
    res.setPixels(out, 0, nw, 0, 0, nw, nh);
    set(res);
  }

  private static int reflect(int v, int lo, int hi) {
    int len = hi - lo + 1;
    if (len <= 1)
      return lo;
    int period = 2 * (len - 1);
    int m = ((v - lo) % period + period) % period;
    return m < len ? lo + m : lo + period - m;
  }

  /** Рыбий глаз (пер-пиксельная дисторсия). */
  public void fisheye(float strength) {
    int w = current.getWidth(), h = current.getHeight();
    int[] src = new int[w * h];
    current.getPixels(src, 0, w, 0, 0, w, h);
    int[] dst = new int[w * h];
    float cx = w / 2f, cy = h / 2f, r = Math.min(cx, cy);
    for (int y = 0; y < h; y++)
      for (int x = 0; x < w; x++) {
        float dx = (x - cx) / r, dy = (y - cy) / r;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        float k = 1 + strength * d * d;
        int sx = Math.round(cx + dx * k * r), sy = Math.round(cy + dy * k * r);
        dst[y * w + x] = (sx >= 0 && sx < w && sy >= 0 && sy < h) ? src[sy * w + sx] : Color.BLACK;
      }
    Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    out.setPixels(dst, 0, w, 0, 0, w, h);
    set(out);
  }

  // ================= Коррекция =================

  public void adjust(float brightness, float contrast, float saturation) {
    ColorMatrix cm = new ColorMatrix();
    cm.setSaturation(saturation);
    ColorMatrix bc = new ColorMatrix(new float[] { contrast, 0, 0, 0, brightness, 0, contrast, 0, 0,
        brightness, 0, 0, contrast, 0, brightness, 0, 0, 0, 1, 0 });
    cm.postConcat(bc);
    applyMatrix(cm);
  }

  public void temperature(float k) { // k>0 теплее, k<0 холоднее
    applyMatrix(new ColorMatrix(
        new float[] { 1 + k, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1 - k, 0, 0, 0, 0, 0, 1, 0 }));
  }

  public void gamma(float g) {
    int[] lut = new int[256];
    for (int i = 0; i < 256; i++)
      lut[i] = (int) (255 * Math.pow(i / 255f, 1f / g));
    int w = current.getWidth(), h = current.getHeight();
    int[] px = new int[w * h];
    current.getPixels(px, 0, w, 0, 0, w, h);
    for (int i = 0; i < px.length; i++) {
      int p = px[i];
      px[i] = Color.argb(Color.alpha(p), lut[Color.red(p)], lut[Color.green(p)],
          lut[Color.blue(p)]);
    }
    Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    out.setPixels(px, 0, w, 0, 0, w, h);
    set(out);
  }

  // ================= Резкость / размытие =================

  public void sharpen() {
    convolve(new float[] { 0, -1, 0, -1, 5, -1, 0, -1, 0 }, 1, 0);
  }

  public void blur(int radius) {
    if (radius < 1)
      radius = 1;
    int w = current.getWidth(), h = current.getHeight();
    int[] px = new int[w * h];
    current.getPixels(px, 0, w, 0, 0, w, h);
    int[] tmp = new int[w * h];
    boxBlurH(px, tmp, w, h, radius);
    boxBlurV(tmp, px, w, h, radius);
    Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    out.setPixels(px, 0, w, 0, 0, w, h);
    set(out);
  }

  private void boxBlurH(int[] in, int[] out, int w, int h, int r) {
    for (int y = 0; y < h; y++) {
      int sr = 0, sg = 0, sb = 0, n = 0;
      for (int x = -r; x <= r; x++) {
        int xx = clamp(x, 0, w - 1);
        int p = in[y * w + xx];
        sr += Color.red(p);
        sg += Color.green(p);
        sb += Color.blue(p);
        n++;
      }
      for (int x = 0; x < w; x++) {
        out[y * w + x] = Color.rgb(sr / n, sg / n, sb / n);
        int add = clamp(x + r + 1, 0, w - 1), sub = clamp(x - r, 0, w - 1);
        int pa = in[y * w + add], ps = in[y * w + sub];
        sr += Color.red(pa) - Color.red(ps);
        sg += Color.green(pa) - Color.green(ps);
        sb += Color.blue(pa) - Color.blue(ps);
      }
    }
  }

  private void boxBlurV(int[] in, int[] out, int w, int h, int r) {
    for (int x = 0; x < w; x++) {
      int sr = 0, sg = 0, sb = 0, n = 0;
      for (int y = -r; y <= r; y++) {
        int yy = clamp(y, 0, h - 1);
        int p = in[yy * w + x];
        sr += Color.red(p);
        sg += Color.green(p);
        sb += Color.blue(p);
        n++;
      }
      for (int y = 0; y < h; y++) {
        out[y * w + x] = Color.rgb(sr / n, sg / n, sb / n);
        int add = clamp(y + r + 1, 0, h - 1), sub = clamp(y - r, 0, h - 1);
        int pa = in[add * w + x], ps = in[sub * w + x];
        sr += Color.red(pa) - Color.red(ps);
        sg += Color.green(pa) - Color.green(ps);
        sb += Color.blue(pa) - Color.blue(ps);
      }
    }
  }

  private void convolve(float[] k, float div, float offset) {
    int w = current.getWidth(), h = current.getHeight();
    int[] src = new int[w * h];
    current.getPixels(src, 0, w, 0, 0, w, h);
    int[] dst = new int[w * h];
    for (int y = 0; y < h; y++)
      for (int x = 0; x < w; x++) {
        float rr = 0, gg = 0, bb = 0;
        int ki = 0;
        for (int dy = -1; dy <= 1; dy++)
          for (int dx = -1; dx <= 1; dx++) {
            int xx = clamp(x + dx, 0, w - 1), yy = clamp(y + dy, 0, h - 1);
            int p = src[yy * w + xx];
            float kv = k[ki++];
            rr += Color.red(p) * kv;
            gg += Color.green(p) * kv;
            bb += Color.blue(p) * kv;
          }
        dst[y * w + x] = Color.rgb(clamp((int) (rr / div + offset), 0, 255),
            clamp((int) (gg / div + offset), 0, 255), clamp((int) (bb / div + offset), 0, 255));
      }
    Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    out.setPixels(dst, 0, w, 0, 0, w, h);
    set(out);
  }

  /** Перспектива: выпрямление четырёхугольника (TL,TR,BR,BL) в прямоугольник. */
  public void perspective(float[] q) {
    double wTop = dist(q[0], q[1], q[2], q[3]), wBot = dist(q[6], q[7], q[4], q[5]);
    double hL = dist(q[0], q[1], q[6], q[7]), hR = dist(q[2], q[3], q[4], q[5]);
    int outW = (int) Math.max(wTop, wBot), outH = (int) Math.max(hL, hR);
    if (outW < 2 || outH < 2)
      return;

    double[] dst = { 0, 0, outW, 0, outW, outH, 0, outH };
    double[] srcQ = { q[0], q[1], q[2], q[3], q[4], q[5], q[6], q[7] };
    double[] H = homography(dst, srcQ); // dst→src
    if (H == null)
      return;

    int w = current.getWidth(), h = current.getHeight();
    int[] src = new int[w * h];
    current.getPixels(src, 0, w, 0, 0, w, h);
    int[] out = new int[outW * outH];
    for (int y = 0; y < outH; y++)
      for (int x = 0; x < outW; x++) {
        double den = H[6] * x + H[7] * y + 1;
        double u = (H[0] * x + H[1] * y + H[2]) / den;
        double v = (H[3] * x + H[4] * y + H[5]) / den;
        out[y * outW + x] = bilinear(src, w, h, u, v);
      }
    Bitmap res = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
    res.setPixels(out, 0, outW, 0, 0, outW, outH);
    set(res);
  }

  private static double dist(float x1, float y1, float x2, float y2) {
    return Math.sqrt((x2 - x1) * (x2 - x1) + (y2 - y1) * (y2 - y1));
  }

  /** Гомография из 4 соответствий (dst→src), h33=1, решение 8x8. */
  private static double[] homography(double[] dst, double[] src) {
    double[][] a = new double[8][9];
    for (int i = 0; i < 4; i++) {
      double x = dst[i * 2], y = dst[i * 2 + 1], u = src[i * 2], v = src[i * 2 + 1];
      a[i * 2] = new double[] { x, y, 1, 0, 0, 0, -x * u, -y * u, u };
      a[i * 2 + 1] = new double[] { 0, 0, 0, x, y, 1, -x * v, -y * v, v };
    }
    for (int col = 0; col < 8; col++) {
      int piv = col;
      for (int r = col + 1; r < 8; r++)
        if (Math.abs(a[r][col]) > Math.abs(a[piv][col]))
          piv = r;
      double[] t = a[col];
      a[col] = a[piv];
      a[piv] = t;
      if (Math.abs(a[col][col]) < 1e-9)
        return null;
      for (int r = 0; r < 8; r++) {
        if (r == col)
          continue;
        double f = a[r][col] / a[col][col];
        for (int c = col; c < 9; c++)
          a[r][c] -= f * a[col][c];
      }
    }
    double[] h = new double[8];
    for (int i = 0; i < 8; i++)
      h[i] = a[i][8] / a[i][i];
    return h;
  }

  private static int bilinear(int[] src, int w, int h, double u, double v) {
    if (u < 0 || v < 0 || u > w - 1 || v > h - 1)
      return Color.BLACK;
    int x0 = (int) Math.floor(u), y0 = (int) Math.floor(v);
    int x1 = Math.min(x0 + 1, w - 1), y1 = Math.min(y0 + 1, h - 1);
    double fx = u - x0, fy = v - y0;
    int c00 = src[y0 * w + x0], c10 = src[y0 * w + x1], c01 = src[y1 * w + x0],
        c11 = src[y1 * w + x1];
    int r = (int) ((Color.red(c00) * (1 - fx) + Color.red(c10) * fx) * (1 - fy)
        + (Color.red(c01) * (1 - fx) + Color.red(c11) * fx) * fy);
    int g = (int) ((Color.green(c00) * (1 - fx) + Color.green(c10) * fx) * (1 - fy)
        + (Color.green(c01) * (1 - fx) + Color.green(c11) * fx) * fy);
    int b = (int) ((Color.blue(c00) * (1 - fx) + Color.blue(c10) * fx) * (1 - fy)
        + (Color.blue(c01) * (1 - fx) + Color.blue(c11) * fx) * fy);
    return Color.rgb(clamp(r, 0, 255), clamp(g, 0, 255), clamp(b, 0, 255));
  }

  // ================= Фильтры =================

  public void grayscale() {
    ColorMatrix cm = new ColorMatrix();
    cm.setSaturation(0);
    applyMatrix(cm);
  }

  public void invert() {
    applyMatrix(new ColorMatrix(
        new float[] { -1, 0, 0, 0, 255, 0, -1, 0, 0, 255, 0, 0, -1, 0, 255, 0, 0, 0, 1, 0 }));
  }

  public void sepia() {
    applyMatrix(new ColorMatrix(new float[] { 0.393f, 0.769f, 0.189f, 0, 0, 0.349f, 0.686f, 0.168f,
        0, 0, 0.272f, 0.534f, 0.131f, 0, 0, 0, 0, 0, 1, 0 }));
  }

  public void posterize(int levels) {
    int w = current.getWidth(), h = current.getHeight();
    int[] px = new int[w * h];
    current.getPixels(px, 0, w, 0, 0, w, h);
    int step = 255 / Math.max(2, levels);
    for (int i = 0; i < px.length; i++) {
      int p = px[i];
      px[i] = Color.rgb((Color.red(p) / step) * step, (Color.green(p) / step) * step,
          (Color.blue(p) / step) * step);
    }
    Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    out.setPixels(px, 0, w, 0, 0, w, h);
    set(out);
  }

  public void vignette(float strength) {
    Bitmap out = current.copy(Bitmap.Config.ARGB_8888, true);
    Canvas c = new Canvas(out);
    float r = Math.max(out.getWidth(), out.getHeight()) * 0.7f;
    RadialGradient g = new RadialGradient(out.getWidth() / 2f, out.getHeight() / 2f, r,
        new int[] { Color.TRANSPARENT, Color.argb((int) (200 * strength), 0, 0, 0) },
        new float[] { 0.5f, 1f }, Shader.TileMode.CLAMP);
    Paint p = new Paint();
    p.setShader(g);
    c.drawRect(0, 0, out.getWidth(), out.getHeight(), p);
    set(out);
  }

  // ================= Лица =================

  public Rect[] detectFaces() {
    Bitmap rgb = current.copy(Bitmap.Config.RGB_565, false);
    if (rgb.getWidth() % 2 != 0)
      rgb = Bitmap.createScaledBitmap(rgb, rgb.getWidth() - 1, rgb.getHeight(), true);
    FaceDetector fd = new FaceDetector(rgb.getWidth(), rgb.getHeight(), 8);
    FaceDetector.Face[] faces = new FaceDetector.Face[8];
    int n = fd.findFaces(rgb, faces);
    Rect[] out = new Rect[n];
    for (int i = 0; i < n; i++) {
      android.graphics.PointF mid = new android.graphics.PointF();
      faces[i].getMidPoint(mid);
      float d = faces[i].eyesDistance();
      out[i] = new Rect((int) (mid.x - d), (int) (mid.y - d), (int) (mid.x + d), (int) (mid.y + d));
    }
    rgb.recycle();
    return out;
  }

  /** Сглаживание кожи: размытие внутри областей лиц. */
  public void smoothSkin() {
    Rect[] faces = detectFaces();
    if (faces.length == 0)
      return;
    Bitmap blurred = current.copy(Bitmap.Config.ARGB_8888, true);
    // размытие всей копии
    int w = blurred.getWidth(), h = blurred.getHeight();
    int[] px = new int[w * h];
    blurred.getPixels(px, 0, w, 0, 0, w, h);
    int[] tmp = new int[w * h];
    boxBlurH(px, tmp, w, h, 4);
    boxBlurV(tmp, px, w, h, 4);
    blurred.setPixels(px, 0, w, 0, 0, w, h);
    Bitmap out = current.copy(Bitmap.Config.ARGB_8888, true);
    Canvas c = new Canvas(out);
    Paint p = new Paint();
    for (Rect r : faces)
      c.drawBitmap(blurred, r, r, p);
    blurred.recycle();
    set(out);
  }

  // ================= Наложение =================

  public void drawText(String text, float x, float y, float size, int color) {
    Bitmap out = current.copy(Bitmap.Config.ARGB_8888, true);
    Canvas c = new Canvas(out);
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    p.setColor(color);
    p.setTextSize(size);
    c.drawText(text, x, y, p);
    set(out);
  }
  
      /** Текст с поворотом вокруг центра (cx, cy), выравнивание по центру. */
    public void drawText(String text, float cx, float cy, float sizePx, int color, float degrees) {
        Bitmap out = current.copy(Bitmap.Config.ARGB_8888, true);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color); p.setTextSize(sizePx); p.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = p.getFontMetrics();
        float baseY = cy - (fm.ascent + fm.descent) / 2f;
        c.save(); c.rotate(degrees, cx, cy); c.drawText(text, cx, baseY, p); c.restore();
        set(out);
    }

  public void overlay(Bitmap stamp, float x, float y) {
    Bitmap out = current.copy(Bitmap.Config.ARGB_8888, true);
    new Canvas(out).drawBitmap(stamp, x, y, null);
    set(out);
  }

  // ================= Внутренние =================

  private void applyMatrix(ColorMatrix cm) {
    Bitmap out = Bitmap.createBitmap(current.getWidth(), current.getHeight(),
        Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(out);
    Paint p = new Paint();
    p.setColorFilter(new ColorMatrixColorFilter(cm));
    c.drawBitmap(current, 0, 0, p);
    set(out);
  }

  private static int clamp(int v, int a, int b) {
    return v < a ? a : v > b ? b : v;
  }
}