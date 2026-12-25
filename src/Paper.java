package dev.plasticbuild.label;

import static dev.plasticbuild.label.Design.*;

import android.graphics.*;
import android.view.*;

final class Paper extends View {
  final Label ui;
  Bitmap image;
  final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  float left, top, scale = 1, x0, y0;
  int dx, dy, sz;
  boolean moved, resize;

  Paper(Label a) {
    super(a);
    ui = a;
    setContentDescription("Label preview. Tap for text tools or drag to position.");
    setOnClickListener(v -> ui.panel(1));
  }

  protected void onDraw(Canvas c) {
    if (image == null) return;
    int w = image.getWidth(), h = image.getHeight();
    scale = Math.min((getWidth() - ui.dp(34)) / (float) w, (getHeight() - ui.dp(36)) / (float) h);
    if (scale <= 0) return;
    left = (getWidth() - scale * w) / 2;
    top = (getHeight() - scale * h) / 2 + ui.dp(5);
    float right = left + scale * w, bottom = top + scale * h;
    RectF r = new RectF(left, top, right, bottom);
    paint.setColor(Color.WHITE);
    paint.setStyle(Paint.Style.FILL);
    paint.setFilterBitmap(false);
    c.drawRoundRect(r, ui.dp(8), ui.dp(8), paint);
    c.save();
    Path path = new Path();
    path.addRoundRect(r, ui.dp(8), ui.dp(8), Path.Direction.CW);
    c.clipPath(path);
    c.save();
    c.translate(left, top);
    c.scale(scale, scale);
    boolean drawn = ui.design.drawPreview(c, ui.imported);
    c.restore();
    if (!drawn) c.drawBitmap(image, null, r, paint);
    c.restore();
    paint.setColor(ui.muted);
    paint.setTextAlign(Paint.Align.CENTER);
    paint.setTextSize(ui.dp(10));
    for (int i = 0; i <= w / 8; i++) {
      float x = left + i * 8 * scale;
      int interval = 8 * scale < ui.dp(5) ? 10 : 5;
      c.drawLine(x, top - ui.dp(3), x, top - ui.dp(i % interval == 0 ? 9 : 6), paint);
      if (i % interval == 0) c.drawText("" + i, x, top - ui.dp(12), paint);
    }
    for (int i = 0; i <= h / 8; i++)
      c.drawLine(
          left - ui.dp(3),
          top + i * 8 * scale,
          left - ui.dp(i % 5 == 0 ? 9 : 6),
          top + i * 8 * scale,
          paint);
    if (ui.current == 3 || moved) {
      paint.setColor(ui.accent);
      paint.setStrokeWidth(ui.dp(1));
      paint.setStyle(Paint.Style.STROKE);
      c.drawRect(left + scale * 4, top + scale * 4, right - scale * 4, bottom - scale * 4, paint);
      paint.setStyle(Paint.Style.FILL);
      c.drawCircle(right, bottom, ui.dp(10), paint);
      paint.setColor(Color.WHITE);
      paint.setTextSize(ui.dp(14));
      c.drawText("↘", right, bottom + ui.dp(5), paint);
    }
  }

  public boolean onTouchEvent(MotionEvent e) {
    if (image == null || scale <= 0) return false;
    float x = e.getX(), y = e.getY();
    int[] a = ui.design.s;
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        x0 = x;
        y0 = y;
        dx = a[Design.X];
        dy = a[Design.Y];
        sz = Math.max(6, Math.round(ui.result.fitted));
        moved = false;
        resize =
            ui.current == 3
                && Math.abs(x - left - image.getWidth() * scale) < ui.dp(24)
                && Math.abs(y - top - image.getHeight() * scale) < ui.dp(24);
        getParent().requestDisallowInterceptTouchEvent(true);
        return true;
      case MotionEvent.ACTION_MOVE:
        if (!moved && Math.hypot(x - x0, y - y0) > ui.dp(5)) {
          ui.remember();
          moved = true;
        }
        if (moved) {
          if (resize)
            a[SIZE] = Math.max(5, Math.min(96, sz + Math.round((x - x0 + y - y0) / (2 * scale))));
          else {
            a[Design.X] =
                Math.min(
                    image.getWidth() / 2,
                    Math.max(
                        -image.getWidth() / 2,
                        dx + Math.round((x - x0) / scale) * (a[MIRROR] == a[ROTATE] ? 1 : -1)));
            a[Design.Y] =
                Math.min(
                    image.getHeight() / 2,
                    Math.max(
                        -image.getHeight() / 2,
                        dy + Math.round((y - y0) / scale) * (a[ROTATE] == 0 ? 1 : -1)));
          }
          ui.refresh();
        }
        return true;
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL:
        if (!moved && e.getActionMasked() == MotionEvent.ACTION_UP) performClick();
        moved = false;
        invalidate();
        return true;
    }
    return true;
  }
}
