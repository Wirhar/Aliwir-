package com.example.aliwir;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.widget.Button;

/** Вертикальная кнопка навигации ежедневника (текст повёрнут на -90°). */
public class VerticalButton extends Button {

  public VerticalButton(Context context) { super(context); init(); }
  public VerticalButton(Context context, AttributeSet attrs) { super(context, attrs); init(); }
  public VerticalButton(Context context, AttributeSet attrs, int defStyle) { super(context, attrs, defStyle); init(); }

  private void init() {
    setPadding(1, 1, 1, 1);
    setMinWidth(1);
    setMinHeight(1);
    setBackground(null);
    setIncludeFontPadding(false);
    setSingleLine(true);
  }

  @Override
  protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
    String text = getText().toString();
    float textWidth = getPaint().measureText(text);
    float textHeight = getPaint().getTextSize();
    setMeasuredDimension((int) (textHeight + 4), (int) (textWidth + 4));
  }

  @Override
  protected void onDraw(Canvas canvas) {
    String text = getText().toString();
    canvas.save();
    canvas.translate(getWidth() / 2f, getHeight() / 2f);
    canvas.rotate(-90);
    getPaint().setColor(getCurrentTextColor());
    getPaint().setTextAlign(Paint.Align.CENTER);
    float y = (getPaint().descent() + getPaint().ascent()) / 2f;
    canvas.drawText(text, 0, -y, getPaint());
    canvas.restore();
  }
}