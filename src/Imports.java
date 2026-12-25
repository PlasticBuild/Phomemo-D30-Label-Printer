package dev.plasticbuild.label;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.speech.RecognizerIntent;
import android.widget.Toast;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Enumeration;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

/** One-time, read-only document grants. Never retain the user's document URI. */
final class Imports {
  private static final int PICTURE = 3001, SCAN = 3002, FONT = 3003, SHEET = 3004, VOICE = 3005;
  private static final int MB = 1024 * 1024;
  private final Activity activity;
  private final Consumer<String> insert;
  private final Consumer<Bitmap> addPicture;
  private final Consumer<Typeface> addFont;
  private boolean loading;

  Imports(
      Activity activity,
      Consumer<String> insert,
      Consumer<Bitmap> addPicture,
      Consumer<Typeface> addFont) {
    this.activity = activity;
    this.insert = insert;
    this.addPicture = addPicture;
    this.addFont = addFont;
  }

  void picture() {
    open(PICTURE, "image/*");
  }

  void scan() {
    open(SCAN, "image/*");
  }

  // Providers frequently label fonts and spreadsheets as application/octet-stream.
  void font() {
    open(FONT, "*/*");
  }

  void sheet() {
    open(SHEET, "*/*");
  }

  private void open(int code, String type) {
    launch(
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        code);
  }

  void voice() {
    new AlertDialog.Builder(activity)
        .setTitle("Dictate a label")
        .setMessage(
            "Your phone’s speech service handles the audio. Label asks for offline recognition, but"
                + " the service may use the internet.")
        .setNegativeButton("Cancel", null)
        .setPositiveButton(
            "Speak",
            (d, i) ->
                launch(
                    new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1),
                    VOICE))
        .show();
  }

  private void launch(Intent intent, int code) {
    if (loading) {
      message("Please wait for the current import.");
      return;
    }
    try {
      activity.startActivityForResult(intent, code);
    } catch (ActivityNotFoundException | SecurityException e) {
      message(
          code == VOICE
              ? "Speech recognition is unavailable. Try your keyboard microphone."
              : "The Android file picker is unavailable.");
    }
  }

  private void message(String text) {
    Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
  }

  boolean result(int code, int resultCode, Intent data) {
    if (code < PICTURE || code > VOICE) return false;
    if (resultCode != Activity.RESULT_OK || data == null) return true;
    if (code == VOICE) {
      ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
      if (results != null && !results.isEmpty() && results.get(0) != null)
        insert.accept(results.get(0));
      else message("No speech recognized.");
      return true;
    }
    Uri uri = data.getData();
    if (uri == null || !"content".equals(uri.getScheme())) {
      message("Please select a document from the file picker.");
      return true;
    }
    loading = true;
    new Thread(
            () -> {
              try {
                if (code == SHEET) {
                  Cells cells = readSheet(uri);
                  finish(() -> choose(cells));
                } else if (code == FONT) {
                  Typeface font = importFont(uri);
                  finish(() -> addFont.accept(font));
                } else {
                  Bitmap gray = grayscale(uri, code == SCAN ? 1800 : 1024);
                  if (code == PICTURE) finish(() -> addPicture.accept(gray));
                  else {
                    String value = scanImage(gray);
                    // Codes always become plain text. Never launch a scanned URL.
                    finish(() -> insert.accept(value));
                  }
                }
              } catch (NotFoundException e) {
                finish(
                    () ->
                        message(
                            "No readable code. Try a sharp, tightly cropped photo with a white"
                                + " margin."));
              } catch (Exception e) {
                String error =
                    code == SHEET
                        ? "Choose a UTF-8 CSV or XLSX file up to 8 MB."
                        : code == FONT
                            ? "Choose a valid TTF or OTF font up to 12 MB."
                            : "Choose a supported picture up to 20 MB.";
                finish(() -> message("Couldn’t import this file. " + error));
              } catch (OutOfMemoryError e) {
                finish(() -> message("This file is too large. Try a smaller file."));
              }
            },
            "Label import")
        .start();
    return true;
  }

  private void finish(Runnable action) {
    activity.runOnUiThread(
        () -> {
          loading = false;
          if (!activity.isDestroyed() && !activity.isFinishing()) action.run();
        });
  }

  private File copy(Uri uri, int limit) throws IOException {
    File temp = File.createTempFile("label-", ".tmp", activity.getCacheDir());
    try (InputStream in = activity.getContentResolver().openInputStream(uri);
        FileOutputStream out = new FileOutputStream(temp)) {
      if (in == null) throw new IOException();
      byte[] block = new byte[16384];
      int length;
      while ((length = in.read(block)) != -1) {
        if ((limit -= length) < 0) throw new IOException();
        out.write(block, 0, length);
      }
    } catch (IOException | RuntimeException e) {
      temp.delete();
      throw e;
    }
    return temp;
  }

  private static File fontFile(Context context) {
    return new File(context.getFilesDir(), "imported-font");
  }

  static Typeface savedFont(Context context) {
    File saved = fontFile(context);
    try {
      return saved.exists() ? new Typeface.Builder(saved).build() : null;
    } catch (RuntimeException e) {
      return null;
    }
  }

  private Typeface importFont(Uri uri) throws IOException {
    File temp = copy(uri, 12 * MB);
    try {
      Typeface font = new Typeface.Builder(temp).build();
      if (font == null || !temp.renameTo(fontFile(activity))) throw new IOException();
      return font;
    } finally {
      temp.delete();
    }
  }

  private Bitmap grayscale(Uri uri, int limit) throws IOException {
    File temp = copy(uri, 20 * MB);
    try {
      Bitmap source =
          ImageDecoder.decodeBitmap(
              ImageDecoder.createSource(temp),
              (decoder, info, src) -> {
                int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                float scale = Math.min(1f, limit / (float) Math.max(w, h));
                decoder.setTargetSize(
                    Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
              });
      Bitmap gray =
          Bitmap.createBitmap(source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
      Canvas canvas = new Canvas(gray);
      canvas.drawColor(Color.WHITE);
      Paint paint = new Paint();
      ColorMatrix mono = new ColorMatrix();
      mono.setSaturation(0f);
      paint.setColorFilter(new ColorMatrixColorFilter(mono));
      canvas.drawBitmap(source, 0f, 0f, paint);
      return gray;
    } finally {
      temp.delete();
    }
  }

  /** For best results, scale the grayscale source to the print area before thresholding. */
  static Bitmap threshold(Bitmap gray, int level) {
    int w = gray.getWidth(), h = gray.getHeight();
    int[] row = new int[w];
    Bitmap result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    for (int y = 0; y < h; y++) {
      gray.getPixels(row, 0, w, 0, y, w, 1);
      for (int x = 0; x < w; x++) row[x] = (row[x] & 255) < level ? Color.BLACK : Color.WHITE;
      result.setPixels(row, 0, w, 0, y, w, 1);
    }
    return result;
  }

  private static String scanImage(Bitmap gray) throws NotFoundException {
    int w = gray.getWidth(), h = gray.getHeight();
    int[] pixels = new int[w * h];
    gray.getPixels(pixels, 0, w, 0, 0, w, h);
    EnumMap<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
    hints.put(DecodeHintType.TRY_HARDER, true);
    hints.put(DecodeHintType.ALSO_INVERTED, true);
    try {
      return decode(pixels, w, h, hints);
    } catch (NotFoundException e) {
      // A photo of a 1D code may be turned sideways.
      int[] rotated = new int[pixels.length];
      for (int y = 0; y < h; y++) {
        for (int x = 0; x < w; x++) rotated[x * h + h - 1 - y] = pixels[y * w + x];
      }
      return decode(rotated, h, w, hints);
    }
  }

  private static String decode(int[] pixels, int w, int h, EnumMap<DecodeHintType, Object> hints)
      throws NotFoundException {
    RGBLuminanceSource source = new RGBLuminanceSource(w, h, pixels);
    return new MultiFormatReader()
        .decode(new BinaryBitmap(new HybridBinarizer(source)), hints)
        .getText();
  }

  static final class Cells {
    final ArrayList<String> labels = new ArrayList<>(), values = new ArrayList<>();

    boolean full() {
      return values.size() >= 2000;
    }

    void add(String address, String text) {
      if (full() || text == null || text.trim().isEmpty()) return;
      String preview = text.length() > 80 ? text.substring(0, 80) + "…" : text;
      labels.add(address + "     " + preview.replace('\n', ' ').replace('\r', ' '));
      values.add(text);
    }
  }

  private void choose(Cells cells) {
    if (cells.values.isEmpty()) {
      message("No readable values in the sheet.");
      return;
    }
    new AlertDialog.Builder(activity)
        .setTitle(cells.full() ? "Insert a cell · first 2,000" : "Insert a cell")
        .setItems(cells.labels.toArray(new String[0]), (d, i) -> insert.accept(cells.values.get(i)))
        .setNegativeButton("Cancel", null)
        .show();
  }

  private Cells readSheet(Uri uri) throws Exception {
    File temp = copy(uri, 8 * MB);
    try {
      return parse(temp);
    } finally {
      temp.delete();
    }
  }

  static Cells parse(File file) throws Exception {
    try (InputStream stream = new java.io.BufferedInputStream(new java.io.FileInputStream(file))) {
      stream.mark(4);
      if (stream.read() == 'P'
          && stream.read() == 'K'
          && stream.read() == 3
          && stream.read() == 4) {
        return workbook(file);
      }
      stream.reset();
      String text =
          StandardCharsets.UTF_8
              .newDecoder()
              .decode(ByteBuffer.wrap(read(stream, 8 * MB)))
              .toString();
      if (text.indexOf(0) >= 0) throw new IOException();
      return csv(text.startsWith("\uFEFF") ? text.substring(1) : text);
    }
  }

  private static byte[] read(InputStream in, int max) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] block = new byte[8192];
    int n;
    while ((n = in.read(block)) != -1) {
      if ((max -= n) < 0) throw new IOException();
      out.write(block, 0, n);
    }
    return out.toByteArray();
  }

  static Cells csv(String text) throws IOException {
    Cells cells = new Cells();
    char delimiter = ',';
    boolean quoted = false;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c == '"') quoted = !quoted;
      if (!quoted && (c == '\n' || c == '\r')) break;
      if (!quoted && (c == ',' || c == ';' || c == '\t')) {
        delimiter = c;
        break;
      }
    }
    StringBuilder value = new StringBuilder();
    int row = 1, column = 1;
    quoted = false;
    for (int i = 0; i <= text.length() && !cells.full(); i++) {
      char c = i < text.length() ? text.charAt(i) : '\n';
      if (c == '"' && quoted && i + 1 < text.length() && text.charAt(i + 1) == '"') {
        value.append('"');
        i++;
      } else if (c == '"' && (quoted || value.length() == 0)) {
        quoted = !quoted;
      } else if (!quoted && (c == delimiter || c == '\n' || c == '\r')) {
        if (value.length() > 0) cells.add(columnName(column) + row, value.toString());
        value.setLength(0);
        if (c == delimiter) column++;
        else {
          row++;
          column = 1;
          if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
        }
      } else {
        if (value.length() >= 32767) throw new IOException();
        value.append(c);
      }
    }
    if (quoted) throw new IOException();
    return cells;
  }

  private static String columnName(int n) {
    StringBuilder column = new StringBuilder();
    while (n > 0) {
      n--;
      column.append((char) ('A' + n % 26));
      n /= 26;
    }
    return column.reverse().toString();
  }

  // Read only the selected XML parts. Never extract paths, follow links, or evaluate formulas.
  private static XmlPullParser xml(ZipFile zip, ZipEntry entry) throws Exception {
    byte[] bytes;
    try (InputStream in = zip.getInputStream(entry)) {
      bytes = read(in, 8 * MB);
    }
    XmlPullParser parser = XmlPullParserFactory.newInstance().newPullParser();
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
    parser.setInput(new ByteArrayInputStream(bytes), null);
    return parser;
  }

  private static int next(XmlPullParser parser) throws Exception {
    int event = parser.nextToken();
    if (event == XmlPullParser.DOCDECL || parser.getDepth() > 64) throw new IOException();
    return event;
  }

  static Cells workbook(File file) throws Exception {
    Cells cells = new Cells();
    try (ZipFile zip = new ZipFile(file)) {
      ZipEntry sheet = zip.getEntry("xl/worksheets/sheet1.xml");
      if (sheet == null) {
        Enumeration<? extends ZipEntry> parts = zip.entries();
        while (parts.hasMoreElements()) {
          ZipEntry candidate = parts.nextElement();
          if (candidate.getName().matches("xl/worksheets/sheet[0-9]+\\.xml")) {
            sheet = candidate;
            break;
          }
        }
      }
      if (sheet == null) throw new IOException();
      ArrayList<String> strings = new ArrayList<>();
      ZipEntry shared = zip.getEntry("xl/sharedStrings.xml");
      int event;
      StringBuilder value = new StringBuilder();
      if (shared != null) {
        XmlPullParser p = xml(zip, shared);
        while ((event = next(p)) != XmlPullParser.END_DOCUMENT) {
          if (event == XmlPullParser.START_TAG && "t".equals(p.getName()))
            value.append(p.nextText());
          if (event == XmlPullParser.END_TAG && "si".equals(p.getName())) {
            if (strings.size() >= 100000 || value.length() > 32767) throw new IOException();
            strings.add(value.toString());
            value.setLength(0);
          }
        }
      }
      XmlPullParser p = xml(zip, sheet);
      String type = null, address = null;
      while (!cells.full() && (event = next(p)) != XmlPullParser.END_DOCUMENT) {
        String tag = p.getName();
        if (event == XmlPullParser.START_TAG) {
          if ("c".equals(tag)) {
            type = p.getAttributeValue(null, "t");
            address = p.getAttributeValue(null, "r");
            if (address == null || address.length() > 12) address = "·";
            value.setLength(0);
          } else if (address != null && ("v".equals(tag) || "t".equals(tag))) {
            value.append(p.nextText());
            if (value.length() > 32767) throw new IOException();
          }
        } else if (event == XmlPullParser.END_TAG && "c".equals(tag)) {
          String data = value.toString();
          if (!data.isEmpty()) {
            if ("s".equals(type)) data = strings.get(Integer.parseInt(data.trim()));
            if ("b".equals(type)) data = "1".equals(data) ? "TRUE" : "FALSE";
            if (!"e".equals(type)) cells.add(address, data);
          }
          address = null;
        }
      }
    }
    return cells;
  }
}
