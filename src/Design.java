package dev.plasticbuild.label;

import android.graphics.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import java.util.*;

final class Design {
  static final int FONT = 0,
      ALIGN = 2,
      BOLD = 3,
      ITALIC = 4,
      UNDERLINE = 5,
      STRIKE = 6,
      MODE = 7,
      FRAME = 8,
      INVERSE = 10,
      MIRROR = 11,
      ROTATE = 12,
      LENGTH = 13,
      HEIGHT = 14,
      VERTICAL = 16,
      X = 17,
      Y = 18,
      SIZE = 19,
      PITCH = 20,
      GAP = 21,
      CURVE = 22,
      THRESHOLD = 23,
      SHAPE = 24,
      LINE = 25,
      SCALE = 26,
      WRAP = 27,
      N = 28;
  static final int TEXT = 0,
      QR = 1,
      CODE128 = 2,
      EAN = 3,
      QRTEXT = 4,
      PHOTO = 5,
      PHOTOTEXT = 6,
      TABLE = 7;
  static final String[] modes = {
    "Text", "QR code", "Code 128", "EAN-13", "QR + text", "Picture", "Picture + text", "Table"
  };
  static final String[] fonts = {
    "sans-serif",
    "serif",
    "monospace",
    "sans-serif-condensed",
    "cursive",
    "casual",
    "sans-serif-black",
    "sans-serif-light"
  };
  static final String[] fontNames = {
    "Sans", "Serif", "Mono", "Condensed", "Script", "Casual", "Heavy", "Light", "Imported"
  };
  static final int[] lengths = {40, 20, 25, 30, 35, 45, 50, 60, 70, 80, 100},
      heights = {12, 10, 9, 8, 6};
  static final String[] frames = {
    "None", "Square", "Rounded", "Double", "Dashed", "Dotted", "Capsule"
  };
  static final String[] shapes = {
    "None", "Circle", "Square", "Triangle", "Diamond", "Star", "Heart", "Solid dot"
  };
  static final String[] lines = {"None", "Above", "Below", "Both", "Left", "Right"};

  static final int[] initial() {
    int[] a = new int[N];
    a[THRESHOLD] = 128;
    a[SCALE] = 100;
    a[WRAP] = 1;
    return a;
  }

  int[] s = initial();
  String text = "";
  Bitmap photo;

  Design copy() {
    Design a = new Design();
    a.s = s.clone();
    a.text = text;
    a.photo = photo;
    return a;
  }

  int w() {
    return lengths[s[LENGTH]] * 8;
  }

  int h() {
    return heights[s[HEIGHT]] * 8;
  }

  boolean picture() {
    return s[MODE] == PHOTO || s[MODE] == PHOTOTEXT;
  }

  Typeface face(Typeface imported) {
    return s[FONT] >= fonts.length && imported != null
        ? imported
        : Typeface.create(fonts[Math.min(s[FONT], fonts.length - 1)], 0);
  }

  static class Result {
    Bitmap bitmap;
    byte[] packet;
    String warning;
    float fitted;
  }

  Result render(Typeface imported) {
    Result result = new Result();
    int w = w(), h = h();
    Bitmap image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(image);
    drawLayout(c, imported, result, false);
    int[] pixels = new int[w * h];
    image.getPixels(pixels, 0, w, 0, 0, w, h);
    boolean ink = false;
    for (int i = 0; i < pixels.length; i++) {
      boolean black = (pixels[i] & 255) < 128;
      ink |= black;
      pixels[i] = black ^ (s[INVERSE] > 0) ? Color.BLACK : Color.WHITE;
    }
    image.setPixels(pixels, 0, w, 0, 0, w, h);
    result.bitmap = image;
    if (ink && result.warning == null) result.packet = Raster.packet(pixels, w, h);
    return result;
  }

  // Draw text in printer coordinates at the screen canvas resolution.
  boolean drawPreview(Canvas c, Typeface imported) {
    if ((s[MODE] != TEXT && s[MODE] != TABLE)) return false;
    drawLayout(c, imported, new Result(), true);
    return true;
  }

  private void drawLayout(Canvas c, Typeface imported, Result result, boolean preview) {
    int w = w(), h = h();
    boolean reverse = preview && s[INVERSE] > 0;
    c.drawColor(reverse ? Color.BLACK : Color.WHITE);
    c.scale(s[MIRROR] == 1 ? -1 : 1, 1, w / 2f, h / 2f);
    c.rotate(180 * s[ROTATE], w / 2f, h / 2f);
    Paint p = new Paint();
    p.setColor(reverse ? Color.WHITE : Color.BLACK);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(2);
    int frame = s[FRAME], pad = frame == 3 ? 12 : frame == 0 ? 5 : 9;
    if (frame != 0) {
      int radius = frame == 2 ? 10 : frame == 6 ? h / 2 : 0;
      if (frame == 4 || frame == 5)
        p.setPathEffect(
            new DashPathEffect(frame == 4 ? new float[] {8, 4} : new float[] {2, 3}, 0));
      c.drawRoundRect(4, 4, w - 4, h - 4, radius, radius, p);
      if (frame == 3) c.drawRect(8, 8, w - 8, h - 8, p);
      p.setPathEffect(null);
    }
    Rect area = new Rect(pad, pad, w - pad, h - pad);
    switch (s[LINE]) {
      case 3:
      case 1:
        c.drawLine(pad, pad, w - pad, pad, p);
        area.top += 5;
        break;
      case 4:
        c.drawLine(pad, pad, pad, h - pad, p);
        area.left += 5;
        break;
      case 5:
        c.drawLine(w - pad, pad, w - pad, h - pad, p);
        area.right -= 5;
        break;
    }
    if (s[LINE] == 2 || s[LINE] == 3) {
      c.drawLine(pad, h - pad, w - pad, h - pad, p);
      area.bottom -= 5;
    }
    if (s[SHAPE] > 0) {
      int d = Math.min(area.height(), area.width() / 4);
      int x = text.trim().isEmpty() && s[MODE] == TEXT ? area.centerX() : area.left + d / 2;
      shape(c, x, area.centerY(), d, p);
      area.left += d + 4;
    }
    p.setStyle(Paint.Style.FILL);
    p.setStrokeWidth(0);
    int mode = s[MODE];
    c.save();
    c.clipRect(area);
    c.translate(s[X], s[Y]);
    try {
      String label = text;
      if (picture()) {
        if (photo == null) throw new IllegalArgumentException("Choose a picture");
        int width = mode == PHOTO ? area.width() : Math.min(area.height(), area.width() / 2);
        float factor =
            Math.min((float) width / photo.getWidth(), (float) area.height() / photo.getHeight())
                * s[SCALE]
                / 100;
        int a = Math.max(1, Math.round(photo.getWidth() * factor)),
            b = Math.max(1, Math.round(photo.getHeight() * factor));
        Bitmap scaled = Bitmap.createScaledBitmap(photo, a, b, true);
        c.drawBitmap(
            Imports.threshold(scaled, s[THRESHOLD]),
            area.left + (width - a) / 2,
            area.top + (area.height() - b) / 2,
            null);
        area.left += width + 4;
      }
      if (mode >= QR && mode <= QRTEXT) {
        if (label.trim().isEmpty()) throw new IllegalArgumentException("Type code data");
        boolean both = mode == QRTEXT;
        BarcodeFormat format =
            mode == CODE128
                ? BarcodeFormat.CODE_128
                : mode == EAN ? BarcodeFormat.EAN_13 : BarcodeFormat.QR_CODE;
        String[] parts = label.split("\n", 2);
        int width = both ? area.height() : area.width();
        BitMatrix m;
        try {
          m =
              new MultiFormatWriter()
                  .encode(
                      both ? parts[0] : label,
                      format,
                      width,
                      area.height(),
                      Collections.singletonMap(EncodeHintType.CHARACTER_SET, "UTF-8"));
        } catch (Exception e) {
          throw new IllegalArgumentException(
              mode == EAN ? "Enter 12 digits or a valid EAN-13" : "Check the code data");
        }
        if (m.getWidth() > width || m.getHeight() > area.height())
          throw new IllegalArgumentException("Code too large for this label");
        for (int y = 0; y < m.getHeight(); y++)
          for (int x = 0; x < m.getWidth(); x++)
            if (m.get(x, y)) c.drawPoint(area.left + x + .5f, area.top + y + .5f, p);
        area.left += width + 3;
        label = parts[parts.length - 1];
      }
      if (mode == TEXT || mode == QRTEXT || mode == PHOTOTEXT || mode == TABLE) {
        p.setAntiAlias(true);
        p.setTypeface(Typeface.create(face(imported), s[BOLD] + 2 * s[ITALIC]));
        p.setUnderlineText(s[UNDERLINE] > 0);
        p.setStrikeThruText(s[STRIKE] > 0);
        p.setLetterSpacing(s[PITCH] / 100f);
        if (mode == TABLE) {
          String[] rows = label.split("\n", -1);
          int cols = 1;
          for (String line : rows) cols = Math.max(cols, line.split("[|\t]", -1).length);
          if (area.height() / rows.length < 12 || area.width() / cols < 10)
            throw new IllegalArgumentException("Too many cells");
          for (int y = 0; y < rows.length; y++) {
            String[] values = rows[y].split("[|\t]", -1);
            for (int x = 0; x < cols; x++) {
              Rect cell =
                  new Rect(
                      area.left + area.width() * x / cols,
                      area.top + area.height() * y / rows.length,
                      area.left + area.width() * (x + 1) / cols - 1,
                      area.top + area.height() * (y + 1) / rows.length - 1);
              p.setStyle(Paint.Style.STROKE);
              p.setStrokeWidth(1);
              c.drawRect(cell, p);
              p.setStyle(Paint.Style.FILL);
              p.setStrokeWidth(0);
              cell.inset(2, 2);
              if (x < values.length && !values[x].isEmpty())
                drawText(c, p, cell, values[x], result);
            }
          }
        } else if (!label.trim().isEmpty()) drawText(c, p, area, label, result);
      }
    } catch (IllegalArgumentException e) {
      result.warning = e.getMessage() == null ? "Check label" : e.getMessage();
    }
    c.restore();
  }

  void drawText(Canvas c, Paint p, Rect a, String label, Result result) {
    String[] lines = label.split("\n", -1);
    boolean arc = s[CURVE] != 0 && s[MODE] != TABLE;
    if (arc && lines.length > 1) throw new IllegalArgumentException("Curved text needs one line");
    float max = 1;
    p.setTextSize(100);
    for (String line : lines) max = Math.max(max, p.measureText(line));
    float usable = a.height() - (lines.length - 1) * s[GAP];
    float size =
        Math.min(
            (a.width() - 4) * 100 / max,
            usable * 100 / ((p.descent() - p.ascent()) * lines.length) * (arc ? .64f : 1f));
    // Respect explicit lines. For a single paragraph, prefer larger text on
    // multiple lines only when it still fits inside the printable area.
    if (s[WRAP] == 1 && lines.length == 1 && !arc && s[MODE] != TABLE && label.indexOf(' ') >= 0) {
      String[] words = label.trim().split(" +");
      int high =
          Math.min(
              s[SIZE] > 0 ? s[SIZE] : 96,
              (int) (100 * (a.height() - s[GAP]) / (2 * (p.descent() - p.ascent()))));
      int low = Math.max(5, (int) size + 1);
      while (low <= high) {
        int trial = (high + low) / 2;
        ArrayList<String> wrapped = new ArrayList<>();
        String current = "";
        boolean fits = true;
        float limit = (a.width() - 4) * 100f / trial;
        for (String word : words) {
          if (p.measureText(word) > limit) {
            fits = false;
            break;
          }
          String joined = current.isEmpty() ? word : current + " " + word;
          if (p.measureText(joined) > limit) {
            wrapped.add(current);
            current = word;
          } else current = joined;
        }
        wrapped.add(current);
        float room = a.height() - (wrapped.size() - 1) * s[GAP];
        if (fits && room >= wrapped.size() * trial * (p.descent() - p.ascent()) / 100) {
          size = trial;
          lines = wrapped.toArray(new String[0]);
          usable = room;
          low = trial + 1;
        } else high = trial - 1;
      }
    }
    if (s[SIZE] > 0) size = Math.min(s[SIZE], size);
    if (size < 5) throw new IllegalArgumentException("Text too long for this label");
    p.setTextSize(size);
    result.fitted = size;
    float step = p.descent() - p.ascent();
    float slack = usable - step * lines.length;
    float baseline =
        a.top + (s[VERTICAL] == 0 ? slack / 2 : s[VERTICAL] == 1 ? 0 : slack) - p.ascent();
    for (String line : lines) {
      float extra = a.width() - p.measureText(line);
      float x = a.left + (s[ALIGN] == 0 ? extra / 2 : s[ALIGN] == 2 ? extra - 2 : 2);
      if (arc) {
        float bend = (s[CURVE] == 1 ? -1 : 1) * a.height() * .30f;
        Path path = new Path();
        path.moveTo(a.left, baseline - bend / 2);
        path.quadTo(a.centerX(), baseline + 1.5f * bend, a.right, baseline - bend / 2);
        c.drawTextOnPath(line, path, x - a.left, 0, p);
      } else if (s[ALIGN] == 3 && line.trim().contains(" ")) {
        String[] words = line.trim().split(" +");
        float width = 0;
        for (String word : words) width += p.measureText(word);
        float spacing = (a.width() - 4 - width) / (words.length - 1);
        for (String word : words) {
          c.drawText(word, x, baseline, p);
          x += p.measureText(word) + spacing;
        }
      } else c.drawText(line, x, baseline, p);
      baseline += step + s[GAP];
    }
  }

  void shape(Canvas c, int x, int y, int d, Paint p) {
    c.save();
    c.translate(x, y);
    float r = d / 2f - 2;
    int shape = s[SHAPE];
    Path path = new Path();
    if (shape == 7) p.setStyle(Paint.Style.FILL);
    if (shape == 1 || shape == 7) c.drawCircle(0, 0, r, p);
    else if (shape == 2) c.drawRect(-r, -r, r, r, p);
    else {
      if (shape == 6) {
        path.moveTo(0, r * .86f);
        path.cubicTo(-2 * r, -.48f * r, -.55f * r, -1.45f * r, 0, -.50f * r);
        path.cubicTo(.55f * r, -1.45f * r, 2 * r, -.48f * r, 0, r * .86f);
      } else {
        int n = shape == 5 ? 10 : shape;
        for (int i = 0; i < n; i++) {
          double angle = i * Math.PI * 2 / n;
          float radius = n == 10 && i % 2 == 1 ? r * .48f : r;
          float dx = radius * (float) Math.sin(angle), dy = -radius * (float) Math.cos(angle);
          if (i == 0) path.moveTo(dx, dy);
          else path.lineTo(dx, dy);
        }
      }
      path.close();
      c.drawPath(path, p);
    }
    c.restore();
  }
}
