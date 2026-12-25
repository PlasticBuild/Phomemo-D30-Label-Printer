package dev.plasticbuild.label;

import static dev.plasticbuild.label.Design.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import java.util.function.IntConsumer;

public class Label extends Activity {
  SharedPreferences prefs;
  Printer printer;
  Updates updates;
  Imports imports;
  Projects projects;
  Typeface imported;
  Design design = new Design();
  Design.Result result;
  final Deque<Design> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
  Button state, quantity, send, dimensions, back, forward;
  EditText input;
  Paper preview;
  LinearLayout body, tools;
  ScrollView scroller;
  TextView detail;
  int current, copies = 1;
  boolean dark, restoring;
  int bg, surface, tile, ink, muted, accent, tint;
  String[] perms = {"android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT"};

  boolean allowed() {
    return checkSelfPermission(perms[0]) + checkSelfPermission(perms[1]) == 0;
  }

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  void toast(String msg) {
    Toast.makeText(this, msg, 0).show();
  }

  GradientDrawable box(int color) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(13));
    return d;
  }

  LinearLayout column() {
    LinearLayout v = new LinearLayout(this);
    v.setOrientation(1);
    return v;
  }

  LinearLayout row(LinearLayout parent) {
    LinearLayout r = new LinearLayout(this);
    r.setGravity(Gravity.CENTER_VERTICAL);
    parent.addView(r, -1, -2);
    return r;
  }

  LinearLayout row() {
    return row(tools);
  }

  void add(LinearLayout r, View v, float weight, int h) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(h), weight);
    p.setMargins(dp(3), dp(3), dp(3), dp(3));
    r.addView(v, p);
  }

  void color(Button b, int fill, int text) {
    b.setBackground(
        new RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x4058ac9a), box(fill), box(Color.WHITE)));
    b.setTextColor(text);
  }

  Button button(LinearLayout r, String title, float weight, Runnable action) {
    Button b = new Button(this);
    b.setAllCaps(false);
    b.setText(title);
    b.setTextSize(14);
    b.setMaxLines(2);
    b.setMinWidth(0);
    b.setMinHeight(0);
    b.setStateListAnimator(null);
    b.setPadding(dp(2), 0, dp(2), 0);
    color(b, tile, ink);
    b.setOnClickListener(v -> action.run());
    add(r, b, weight, 48);
    return b;
  }

  TextView caption(LinearLayout parent, String label) {
    TextView t = new TextView(this);
    t.setText(label);
    t.setTextSize(13);
    t.setTextColor(muted);
    t.setPadding(dp(6), dp(6), dp(6), dp(5));
    parent.addView(t, -1, -2);
    return t;
  }

  void remember() {
    if (restoring) return;
    undo.push(design.copy());
    while (undo.size() > 40) undo.removeLast();
    redo.clear();
  }

  void restore(Design d) {
    restoring = true;
    design = d;
    input.setText(d.text);
    input.setSelection(input.length());
    restoring = false;
    refresh();
    panel(current);
  }

  void travel(Deque<Design> from, Deque<Design> to) {
    if (!from.isEmpty()) {
      to.push(design.copy());
      restore(from.pop());
    }
  }

  void set(int k, int v) {
    if (design.s[k] == v) return;
    remember();
    design.s[k] = v;
    if (k == LENGTH || k == HEIGHT || k == MODE) {
      design.s[X] = design.s[Y] = 0;
    }
    refresh();
  }

  void select(String title, String[] vals, IntConsumer cb) {
    new AlertDialog.Builder(this).setTitle(title).setItems(vals, (d, i) -> cb.accept(i)).show();
  }

  void toggle(LinearLayout r, String name, int k) {
    Button b = button(r, name, 1, () -> {});
    Runnable style =
        () -> {
          boolean on = design.s[k] == 1;
          color(b, on ? accent : tile, on ? bg : ink);
          b.setSelected(on);
        };
    style.run();
    b.setOnClickListener(
        v -> {
          set(k, 1 - design.s[k]);
          style.run();
        });
  }

  void choice(LinearLayout r, String title, int k, String... values) {
    Button b = button(r, values[design.s[k]], 1, () -> {});
    b.setOnClickListener(
        v ->
            select(
                title,
                values,
                i -> {
                  set(k, i);
                  panel(current);
                }));
  }

  void group(LinearLayout r, int k, String... opts) {
    for (int j = 0; j < opts.length; j++) {
      final int index = j;
      Button b =
          button(
              r,
              opts[j],
              1,
              () -> {
                set(k, index);
                panel(current);
              });
      if (design.s[k] == j) color(b, tint, accent);
    }
  }

  void slider(String title, int key, int low, int high) {
    LinearLayout r = row();
    TextView t = new TextView(this);
    t.setTextSize(13);
    t.setTextColor(ink);
    add(r, t, 2.5f, 48);
    t.setGravity(Gravity.CENTER_VERTICAL);
    SeekBar bar = new SeekBar(this);
    bar.setMin(low);
    bar.setMax(high);
    bar.setProgress(design.s[key]);
    bar.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
    bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
    Runnable update =
        () ->
            t.setText(
                title
                    + "  "
                    + (key == SIZE && bar.getProgress() == 0 ? "Auto" : bar.getProgress() + ""));
    button(
        r,
        "−",
        1,
        () -> {
          int v = Math.max(low, bar.getProgress() - 1);
          if (key == SIZE && v < 5)
            v = bar.getProgress() == 0 ? Math.max(5, (int) result.fitted - 1) : 0;
          set(key, v);
          bar.setProgress(v);
          update.run();
        });
    add(r, bar, 3.5f, 48);
    button(
        r,
        "+",
        1,
        () -> {
          int v = Math.min(high, bar.getProgress() + 1);
          if (key == SIZE && v < 5) v = Math.max(5, (int) result.fitted);
          set(key, v);
          bar.setProgress(v);
          update.run();
        });
    bar.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onStartTrackingTouch(SeekBar b) {
            remember();
          }

          public void onStopTrackingTouch(SeekBar b) {
            b.setProgress(design.s[key]);
            update.run();
          }

          public void onProgressChanged(SeekBar b, int value, boolean user) {
            if (user) {
              design.s[key] = key == SIZE && value < 5 ? 0 : value;
              refresh();
            }
            update.run();
          }
        });
    update.run();
  }

  protected void onCreate(Bundle bundle) {
    super.onCreate(bundle);
    if (bundle != null) copies = bundle.getInt("copies", 1);
    prefs = getPreferences(0);
    printer = new Printer(this);
    updates = new Updates(this);
    projects = new Projects(this);
    imports = new Imports(this, this::insertText, this::setPicture, this::setFont);
    imported = Imports.savedFont(this);
    int mode = prefs.getInt("theme", 0);
    dark =
        mode == 3
            || mode == 1
            || (mode == 0 && (getResources().getConfiguration().uiMode & 48) == 32);
    setTheme(
        dark
            ? android.R.style.Theme_Material_NoActionBar
            : android.R.style.Theme_Material_Light_NoActionBar);
    bg = dark ? 0xff101716 : 0xffeff4f2;
    surface = dark ? 0xff1b2524 : Color.WHITE;
    tile = dark ? 0xff293534 : 0xffeff4f2;
    ink = dark ? 0xfff0f8f6 : 0xff152d28;
    muted = dark ? 0xffa7bcb7 : 0xff526b65;
    accent = dark ? 0xff67e0bd : 0xff006854;
    tint = dark ? 0xff193f36 : 0xffd2f2e7;
    if (mode == 3) {
      bg = surface = Color.BLACK;
      tile = 0xff161616;
      ink = Color.WHITE;
      muted = 0xffbbbbbb;
    }
    if (prefs.contains("accent") || mode == 3) {
      accent = readable(prefs.getInt("accent", accent));
      if (mode != 3) {
        bg = mix(dark ? 0xff111111 : 0xfffafafa, accent, .04f);
        surface = dark ? mix(0xff1a1a1a, accent, .035f) : Color.WHITE;
        tile = mix(dark ? 0xff282828 : 0xfff5f5f5, accent, .05f);
        ink = dark ? 0xfffafafa : 0xff202020;
        muted = dark ? 0xffbbbbbb : 0xff595959;
      }
      tint = mix(surface, accent, dark ? .14f : .10f);
    }
    getWindow().setStatusBarColor(bg);
    getWindow().setNavigationBarColor(surface);
    getWindow()
        .getDecorView()
        .setSystemUiVisibility(
            dark
                ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    for (int i = 0; i < N; i++) design.s[i] = prefs.getInt("s" + i, design.s[i]);
    if (!prefs.contains("s20")) {
      design.s[PITCH] = new int[] {0, 8, 18, -4}[design.s[9]];
      design.s[GAP] = design.s[15] * 4;
    }
    if (design.picture()) design.s[MODE] = TEXT;
    if (!prefs.contains("s19") && design.s[1] > 0)
      design.s[SIZE] = Math.round(74 * (100 - 15 * design.s[1]) / 100f);
    if (bundle != null && bundle.getBoolean("hasDraft"))
      try {
        design = projects.load(".draft");
      } catch (Exception ignored) {
      }
    LinearLayout root = column();
    root.setBackgroundColor(bg);
    LinearLayout header = row(root);
    header.setPadding(dp(14), dp(5), dp(10), dp(2));
    TextView title = new TextView(this);
    title.setText("Label");
    title.setGravity(Gravity.CENTER_VERTICAL);
    title.setTextSize(25);
    title.setTypeface(Typeface.DEFAULT_BOLD);
    title.setTextColor(ink);
    add(header, title, 1.6f, 50);
    state = button(header, "Connect D30", 3, this::printerMenu);
    color(state, tint, accent);
    state.setTextSize(13);
    Button config = button(header, "⚙︎", 1, this::settings);
    config.setTextSize(23);
    config.setContentDescription("Settings");
    color(config, bg, ink);
    scroller = new ScrollView(this);
    scroller.setFillViewport(true);
    root.addView(scroller, new LinearLayout.LayoutParams(-1, 0, 1));
    body = column();
    body.setPadding(dp(10), 0, dp(10), dp(6));
    scroller.addView(body);
    LinearLayout r = row(body);
    dimensions = button(r, "", 3, () -> panel(7));
    color(dimensions, bg, accent);
    back = button(r, "↶", 1, () -> travel(undo, redo));
    forward = button(r, "↷", 1, () -> travel(redo, undo));
    back.setContentDescription("Undo");
    forward.setContentDescription("Redo");
    back.setTextSize(24);
    forward.setTextSize(24);
    button(
        r,
        "Clear",
        1.3f,
        () -> {
          remember();
          Design d = new Design();
          d.s[LENGTH] = design.s[LENGTH];
          d.s[HEIGHT] = design.s[HEIGHT];
          current = 0;
          restore(d);
        });
    preview = new Paper(this);
    body.addView(preview, new LinearLayout.LayoutParams(-1, dp(155), 1));
    detail = caption(body, "");
    detail.setGravity(Gravity.CENTER);
    input = new EditText(this);
    input.setHint("Type your label");
    input.setTextSize(20);
    input.setMaxLines(4);
    input.setFilters(
        new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(512)});
    input.setTextColor(ink);
    input.setHintTextColor(muted);
    input.setBackground(box(surface));
    input.setPadding(dp(14), dp(14), dp(14), dp(14));
    body.addView(input, -1, -2);
    input.setText(design.text);
    input.setSelection(input.length());
    input.addTextChangedListener(
        new TextWatcher() {
          public void onTextChanged(CharSequence s, int a, int b, int c) {}

          public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            remember();
          }

          public void afterTextChanged(Editable s) {
            design.text = s.toString();
            if (!restoring) refresh();
          }
        });
    tools = column();
    tools.setPadding(dp(5), dp(6), dp(5), dp(6));
    tools.setBackground(box(surface));
    LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
    tp.topMargin = dp(12);
    body.addView(tools, tp);
    LinearLayout footer = row(root);
    footer.setBackgroundColor(surface);
    footer.setPadding(dp(10), dp(6), dp(10), dp(8));
    button(footer, "Save", 1, this::save);
    button(footer, "Open", 1, this::open);
    quantity = button(footer, "Copies", 1.45f, this::chooseCopies);
    send =
        button(
            footer,
            "Print",
            2.2f,
            () -> {
              if (printer.tx == null) {
                printerMenu();
                return;
              }
              if (result.packet != null) printer.print(result.packet, copies);
            });
    send.setTextSize(17);
    setContentView(root);
    refresh();
    panel(0);
    if (!allowed() && bundle == null) requestPermissions(perms, 1);
  }

  void printerMenu() {
    if (!allowed()) {
      requestPermissions(perms, 1);
      return;
    }
    if (printer.job == null)
      new AlertDialog.Builder(this)
          .setTitle("Phomemo D30")
          .setMessage(
              "Power on the D30 and disconnect Print Master. To switch printers, turn off the old"
                  + " one first.")
          .setPositiveButton("Reconnect", (d, i) -> printer.start())
          .setNeutralButton(
              "Forget D30",
              (d, i) -> {
                prefs.edit().remove("printer").apply();
                printer.start();
              })
          .show();
  }

  int mix(int a, int b, float t) {
    return Color.rgb(
        Math.round(Color.red(a) * (1 - t) + Color.red(b) * t),
        Math.round(Color.green(a) * (1 - t) + Color.green(b) * t),
        Math.round(Color.blue(a) * (1 - t) + Color.blue(b) * t));
  }

  int readable(int c) {
    for (int i = 0; i < 24 && (dark ? Color.luminance(c) < .41 : Color.luminance(c) > .135); i++)
      c = mix(c, dark ? Color.WHITE : Color.BLACK, .08f);
    return c;
  }

  void palette() {
    LinearLayout pane = column();
    pane.setPadding(dp(20), 0, dp(20), 0);
    EditText custom = new EditText(this);
    custom.setSingleLine(true);
    custom.setHint("#RRGGBB");
    TextView sample = caption(pane, "Accent preview");
    sample.setGravity(Gravity.CENTER);
    sample.setTextColor(bg);
    String[] names = {"Green", "Orange", "Blue", "Red", "Purple", "Pink", "Gold", "Teal", "Indigo"};
    String[] colors = {
      "18C598", "FF831A", "398BFF", "F43840", "AC59EF", "F84B9A", "F9C322", "00B7CA", "6871FF"
    };
    LinearLayout r = null;
    for (int i = 0; i < names.length; i++) {
      if (i % 3 == 0) r = row(pane);
      String hex = "#" + colors[i];
      Button b = button(r, names[i], 1, () -> custom.setText(hex));
      color(b, readable(Color.parseColor(hex)), bg);
    }
    caption(pane, "Custom hex color · brightness adjusts for contrast");
    pane.addView(custom);
    custom.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

          public void onTextChanged(CharSequence s, int a, int b, int c) {}

          public void afterTextChanged(Editable s) {
            String hex = s.toString().trim();
            if (hex.matches("#?[a-fA-F0-9]{6}"))
              sample.setBackground(box(readable(Color.parseColor("#" + hex.replace("#", "")))));
          }
        });
    custom.setText(
        String.format(Locale.ROOT, "#%06X", prefs.getInt("accent", 0xff18c598) & 0xffffff));
    ScrollView scroll = new ScrollView(this);
    scroll.addView(pane);
    AlertDialog dialog =
        new AlertDialog.Builder(this)
            .setTitle("Accent color")
            .setView(scroll)
            .setNegativeButton("Cancel", null)
            .setNeutralButton(
                "Default",
                (d, i) -> {
                  if (printer.job == null) {
                    prefs.edit().remove("accent").apply();
                    recreate();
                  } else toast("Finish printing first");
                })
            .setPositiveButton("Apply", null)
            .show();
    dialog
        .getButton(-1)
        .setOnClickListener(
            v -> {
              String hex = custom.getText().toString().trim();
              if (!hex.matches("#?[a-fA-F0-9]{6}")) {
                custom.setError("Enter six hex digits");
                return;
              }
              if (printer.job != null) {
                toast("Finish printing first");
                return;
              }
              prefs.edit().putInt("accent", Color.parseColor("#" + hex.replace("#", ""))).apply();
              dialog.dismiss();
              recreate();
            });
  }

  float trayPosition;

  void settings() {
    String[] names = {"System", "Dark", "Light", "AMOLED black"};
    select(
        "Label 0.3.1",
        new String[] {
          "Appearance   ·   " + names[prefs.getInt("theme", 0)],
          "Paper and copies",
          "Check for updates",
          "Daily GitHub checks   ·   " + (updates.automatic() ? "On" : "Off"),
          "About and privacy",
          "Accent color"
        },
        i -> {
          if (i == 0)
            select(
                "Appearance",
                names,
                j -> {
                  if (printer.job != null) {
                    toast("Finish printing first");
                    return;
                  }
                  prefs.edit().putInt("theme", j).apply();
                  recreate();
                });
          if (i == 1) panel(7);
          if (i == 2) updates.check();
          if (i == 3) {
            updates.setAutomatic(!updates.automatic());
            toast("Daily checks " + (updates.automatic() ? "on" : "off"));
          }
          if (i == 5) palette();
          if (i == 4)
            new AlertDialog.Builder(this)
                .setTitle("Label for D30")
                .setMessage(
                    "203 dpi  ·  v0.3.1\n\n"
                        + "Designs and Bluetooth printing stay local. Update checks contact GitHub"
                        + " for PlasticBuild/Phomemo-D30-Label-Printer. Dictation uses your phone’s speech service.\n\n"
                        + "Codes use ZXing © ZXing authors, Apache 2.0.")
                .setPositiveButton("OK", null)
                .show();
        });
  }

  void tool(LinearLayout r, String icon, String name, Runnable action) {
    Button b = button(r, icon + "\n" + name, 1, action);
    b.getLayoutParams().height = dp(68);
    b.setContentDescription(name);
    b.setTextSize(13);
    SpannableString t = new SpannableString(b.getText());
    t.setSpan(new android.text.style.RelativeSizeSpan(1.6f), 0, icon.length(), 33);
    t.setSpan(new android.text.style.ForegroundColorSpan(accent), 0, icon.length(), 33);
    b.setText(t);
  }

  void panel(int index) {
    current = index;
    tools.removeAllViews();
    preview.invalidate();
    LinearLayout r = row();
    if (index == 0) {
      tools.removeAllViews();
      LinearLayout strip = column();
      HorizontalScrollView tray =
          new HorizontalScrollView(this) {
            protected void onMeasure(int width, int height) {
              int available = MeasureSpec.getSize(width);
              strip.getLayoutParams().width = Math.max(dp(624), available * 2);
              super.onMeasure(width, height);
            }

            protected void onSizeChanged(int w, int h, int oldW, int oldH) {
              super.onSizeChanged(w, h, oldW, oldH);
              post(() -> scrollTo(Math.round(trayPosition * (strip.getWidth() - getWidth())), 0));
            }
          };
      tray.addView(strip, new FrameLayout.LayoutParams(dp(624), -2));
      tray.setHorizontalScrollBarEnabled(false);
      tools.addView(tray, -1, -2);
      ProgressBar track = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
      track.setMax(100);
      track.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
      track.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(tile));
      track.setProgress(50);
      tools.addView(track, -1, dp(6));
      tray.setOnScrollChangeListener(
          (v, x, y, ox, oy) -> {
            trayPosition =
                Math.min(
                    1f, Math.max(0f, x / (float) Math.max(1, strip.getWidth() - v.getWidth())));
            track.setProgress(50 + Math.round(50 * trayPosition));
          });
      r = row(strip);
      tool(r, "Aa", "Text", () -> panel(1));
      tool(r, "☆", "Icon", this::icons);
      tool(r, "▢", "Border", () -> panel(5));
      tool(r, "▧", "Picture", () -> panel(6));
      LinearLayout first = r;
      r = row(strip);
      tool(r, "◷", "Time", this::time);
      tool(r, "▥", "Barcode", () -> panel(4));
      tool(
          r,
          "▦",
          "QR code",
          () -> {
            set(MODE, QR);
            panel(4);
          });
      tool(r, "▤", "Sheet", imports::sheet);
      LinearLayout lower = r;
      r = first;
      tool(r, "╱", "Line", () -> select("Line", lines, i -> set(LINE, i)));
      tool(r, "◇", "Shape", () -> select("Shape", shapes, i -> set(SHAPE, i)));
      tool(
          r,
          "⊞",
          "Table",
          () -> {
            set(MODE, TABLE);
            panel(4);
          });
      tool(r, "Ab", "Font", () -> panel(2));
      r = lower;
      tool(r, "⌗", "Scan", imports::scan);
      tool(r, "◉", "Dictate", imports::voice);
      tool(r, "↔", "Paper", () -> panel(7));
      tool(r, "↗", "Export", this::share);
    } else {
      if (index <= 4) {
        String[] tabs = {"Style", "Font", "Align", "Data"};
        for (int i = 1; i <= 4; i++) {
          int n = i;
          Button tab = button(r, tabs[i - 1], 1, () -> panel(n));
          color(tab, index == i ? tint : surface, index == i ? accent : muted);
        }
      } else {
        TextView t = new TextView(this);
        t.setText(new String[] {"Border and shapes", "Picture", "Paper and copies"}[index - 5]);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setTextSize(17);
        t.setTextColor(ink);
        add(r, t, 4, 48);
      }
      Button done = button(r, "Done", 1, () -> panel(0));
      color(done, surface, accent);
      if (index == 1) {
        slider("Size", SIZE, 0, 96);
        r = row();
        toggle(r, "Bold", BOLD);
        toggle(r, "Italic", ITALIC);
        toggle(r, "Underline", UNDERLINE);
        toggle(r, "Strike", STRIKE);
        slider("Pitch", PITCH, -5, 35);
        slider("Line gap", GAP, 0, 20);
        group(row(), CURVE, "Straight", "Arch up", "Arch down");
        r = row();
        toggle(r, "Reverse", INVERSE);
        toggle(r, "Mirror", MIRROR);
        toggle(r, "Flip 180°", ROTATE);
      }
      if (index == 2) {
        for (int i = 0; i < fonts.length; i++) {
          if (i % 2 == 0) r = row();
          int n = i;
          Button b =
              button(
                  r,
                  fontNames[i],
                  1,
                  () -> {
                    set(FONT, n);
                    panel(2);
                  });
          b.setTypeface(Typeface.create(fonts[i], 0));
          b.setTextSize(18);
          if (design.s[FONT] == n) color(b, tint, accent);
        }
        r = row();
        button(r, "Import TTF / OTF", 1, imports::font);
        if (imported != null) {
          Button custom =
              button(
                  r,
                  "Imported",
                  1,
                  () -> {
                    set(FONT, 8);
                    panel(2);
                  });
          custom.setTypeface(imported);
          if (design.s[FONT] == 8) color(custom, tint, accent);
        }
      }
      if (index == 3) {
        group(row(), ALIGN, "Center", "Left", "Right", "Justify");
        group(row(), VERTICAL, "Middle", "Top", "Bottom");
        r = row();
        button(r, "←", 1, () -> move(-1, 0));
        button(r, "↑", 1, () -> move(0, -1));
        button(r, "↓", 1, () -> move(0, 1));
        button(r, "→", 1, () -> move(1, 0));
        button(
            r,
            "Reset",
            1,
            () -> {
              remember();
              design.s[X] = design.s[Y] = design.s[SIZE] = 0;
              refresh();
            });
        toggle(row(), "Word wrap", WRAP);
        caption(
            tools,
            "Drag the preview to move. Drag the corner to size text. Check the edges for"
                + " clipping.");
      }
      if (index == 4) {
        group(row(), MODE, "Text", "QR code", "Code 128", "EAN-13", "QR + text");
        if (design.s[MODE] == QRTEXT)
          caption(tools, "First line for the QR code, remaining lines for the caption.");
        if (design.s[MODE] == TABLE)
          caption(tools, "Separate cells with | and rows with a new line.");
        r = row();
        button(r, "From sheet", 1, imports::sheet);
        button(r, "Scan image", 1, imports::scan);
        button(r, "Dictate", 1, imports::voice);
      }
      if (index == 5) {
        caption(tools, "Frame");
        choice(row(), "Border", FRAME, frames);
        caption(tools, "Shape and line");
        r = row();
        choice(r, "Shape", SHAPE, shapes);
        choice(r, "Line", LINE, lines);
      }
      if (index == 6) {
        r = row();
        button(r, "Choose picture", 1, imports::picture);
        button(
            r,
            "Text only",
            1,
            () -> {
              set(MODE, TEXT);
              panel(0);
            });
        if (design.photo != null) {
          r = row();
          button(r, "Picture only", 1, () -> set(MODE, PHOTO));
          button(r, "Picture + text", 1, () -> set(MODE, PHOTOTEXT));
          slider("Black level", THRESHOLD, 1, 254);
          slider("Scale %", SCALE, 10, 100);
        }
      }
      if (index == 7) {
        caption(tools, "Length × printable height");
        r = row();
        choice(r, "Label length", LENGTH, units(lengths));
        choice(r, "Printable height", HEIGHT, units(heights));
        r = row();
        button(r, "Copies · " + copies, 1, this::chooseCopies);
        caption(tools, "Use 40 × 12 mm for 1.57 × 0.47 inch labels.");
      }
    }
    if (index != 0) {
      getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(), 0);
      scroller.post(
          () ->
              scroller.scrollTo(
                  0,
                  Math.min(
                      Math.max(0, body.getHeight() - scroller.getHeight()), preview.getTop())));
    } else scroller.scrollTo(0, 0);
  }

  void move(int x, int y) {
    remember();
    int[] a = design.s;
    a[X] =
        Math.min(
            design.w() / 2, Math.max(-design.w() / 2, a[X] + (a[MIRROR] == a[ROTATE] ? x : -x)));
    a[Y] = Math.min(design.h() / 2, Math.max(-design.h() / 2, a[Y] + (a[ROTATE] == 0 ? y : -y)));
    refresh();
  }

  String[] units(int[] arr) {
    String[] opts = new String[arr.length];
    for (int i = 0; i < arr.length; i++) opts[i] = arr[i] + " mm";
    return opts;
  }

  void share() {
    if (result.packet == null) {
      toast("Create a label first");
      return;
    }
    Intent i =
        new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .setType("image/png")
            .putExtra(Intent.EXTRA_TITLE, "Label.png");
    startActivityForResult(i, 55);
  }

  void insertText(String s) {
    int a = Math.max(0, input.getSelectionStart()), b = Math.max(0, input.getSelectionEnd());
    input.getText().replace(Math.min(a, b), Math.max(a, b), s);
  }

  void setPicture(Bitmap photo) {
    remember();
    design.photo = photo;
    design.s[MODE] = design.text.trim().isEmpty() ? PHOTO : PHOTOTEXT;
    design.s[X] = design.s[Y] = 0;
    refresh();
    panel(6);
  }

  void setFont(Typeface font) {
    imported = font;
    set(FONT, 8);
    refresh();
    panel(2);
  }

  void icons() {
    String[] values =
        "★ ♥ ✓ ✕ ⚠︎ ⚡︎ → ← ↑ ↓ ° ± Ø Ω ⌀ ∞ ♻︎ ● ◆ □ ½ ¼ ¾ △ ☆ ☀︎ ☕︎ ✂︎ ☺︎ ✿".split(" ");
    GridView g = new GridView(this);
    g.setNumColumns(5);
    g.setAdapter(
        new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, values) {
          public View getView(int n, View v, ViewGroup p) {
            TextView t = (TextView) super.getView(n, v, p);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(23);
            t.setPadding(0, 0, 0, 0);
            return t;
          }
        });
    AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Insert icon").setView(g).create();
    g.setOnItemClickListener(
        (parent, v, n, id) -> {
          insertText(values[n]);
          dialog.dismiss();
        });
    dialog.show();
  }

  void time() {
    Date now = new Date();
    String[] patterns = {
      "MMM d, yyyy", "yyyy-MM-dd", "MM/dd/yyyy", "h:mm a", "HH:mm", "yyyy-MM-dd HH:mm"
    };
    String[] values = new String[patterns.length];
    for (int j = 0; j < values.length; j++)
      values[j] = new java.text.SimpleDateFormat(patterns[j], Locale.getDefault()).format(now);
    select("Insert date or time", values, i -> insertText(values[i]));
  }

  void save() {
    EditText name = new EditText(this);
    name.setHint("Label name");
    name.setSingleLine(true);
    name.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(48)});
    name.setText(design.text.split("\n", 2)[0].replace('/', '-'));
    name.selectAll();
    new AlertDialog.Builder(this)
        .setTitle("Save on this phone")
        .setView(name)
        .setNegativeButton("Cancel", null)
        .setPositiveButton(
            "Save",
            (d, i) -> {
              String n = name.getText().toString().trim();
              if (n.isEmpty() || n.startsWith(".") || n.contains("/")) {
                toast("Choose a name without / or a leading dot");
                return;
              }
              Runnable store =
                  () -> {
                    try {
                      projects.save(n, design);
                      toast("Saved");
                    } catch (Exception e) {
                      toast("Could not save");
                    }
                  };
              if (projects.file(n).getBaseFile().exists())
                new AlertDialog.Builder(this)
                    .setTitle("Replace " + n + "?")
                    .setPositiveButton("Replace", (a, b) -> store.run())
                    .setNegativeButton("Cancel", null)
                    .show();
              else store.run();
            })
        .show();
  }

  void open() {
    List<String> list = new ArrayList<>(Arrays.asList(projects.all()));
    list.remove(".draft");
    if (list.isEmpty()) {
      toast("No saved labels yet");
      return;
    }
    select(
        "Saved labels",
        list.toArray(new String[0]),
        i -> {
          String name = list.get(i);
          new AlertDialog.Builder(this)
              .setTitle(name)
              .setPositiveButton(
                  "Open",
                  (d, j) -> {
                    try {
                      Design a = projects.load(name);
                      remember();
                      current = 0;
                      restore(a);
                    } catch (Exception e) {
                      toast("Could not load");
                    }
                  })
              .setNeutralButton(
                  "Delete",
                  (d, j) ->
                      new AlertDialog.Builder(this)
                          .setTitle("Delete " + name + "?")
                          .setPositiveButton("Delete", (x, y) -> projects.file(name).delete())
                          .setNegativeButton("Cancel", null)
                          .show())
              .show();
        });
  }

  void chooseCopies() {
    if (!quantity.isEnabled()) return;
    NumberPicker picker = new NumberPicker(this);
    picker.setMinValue(1);
    picker.setMaxValue(99);
    picker.setWrapSelectorWheel(false);
    picker.setValue(copies);
    new AlertDialog.Builder(this)
        .setTitle("Copies")
        .setView(picker)
        .setNegativeButton("Cancel", null)
        .setPositiveButton("Set", (dialog, which) -> {
          picker.clearFocus();
          copies = picker.getValue();
          refresh();
          if (current == 7) panel(7);
        })
        .show();
  }

  void refresh() {
    result = design.render(imported);
    preview.image = result.bitmap;
    preview.invalidate();
    dimensions.setText(design.w() / 8 + " × " + design.h() / 8 + " mm  ▾");
    detail.setText(
        result.warning != null
            ? result.warning
            : modes[design.s[MODE]]
                + (result.fitted > 0 ? "  ·  " + Math.round(result.fitted) + " px" : "")
                + (design.s[X] != 0 || design.s[Y] != 0
                    ? "  ·  Offset " + design.s[X] + ", " + design.s[Y]
                    : ""));
    detail.setTextColor(result.warning == null ? muted : dark ? 0xffffae98 : 0xffa32b0e);
    back.setEnabled(!undo.isEmpty());
    forward.setEnabled(!redo.isEmpty());
    back.setAlpha(back.isEnabled() ? 1 : .32f);
    forward.setAlpha(forward.isEnabled() ? 1 : .32f);
    boolean ok = result.packet != null && printer.job == null;
    quantity.setText("Copies\n" + copies);
    quantity.setEnabled(printer.job == null);
    send.setEnabled(ok);
    color(send, ok ? accent : tint, ok ? bg : muted);
    send.setText(
        printer.job != null ? "Sending…" : copies == 1 ? "Print label" : "Print × " + copies);
  }

  protected void onActivityResult(int req, int status, Intent data) {
    if (req == 55) {
      if (status == RESULT_OK && data != null && data.getData() != null)
        try (java.io.OutputStream out = getContentResolver().openOutputStream(data.getData())) {
          if (!result.bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
            throw new java.io.IOException();
          toast("PNG saved");
        } catch (Exception e) {
          toast("Could not save PNG");
        }
      return;
    }
    if (!imports.result(req, status, data)) super.onActivityResult(req, status, data);
  }

  public void onBackPressed() {
    if (current != 0) panel(0);
    else super.onBackPressed();
  }

  protected void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putInt("copies", copies);
    try {
      projects.save(".draft", design);
      b.putBoolean("hasDraft", true);
    } catch (Exception ignored) {
    }
  }

  protected void onStart() {
    super.onStart();
    printer.active = true;
    if (allowed() && printer.link == null) printer.start();
  }

  public void onRequestPermissionsResult(int id, String[] p, int[] results) {
    if (allowed()) printer.start();
  }

  protected void onResume() {
    super.onResume();
    updates.onResume();
  }

  protected void onPause() {
    updates.onPause();
    SharedPreferences.Editor e = prefs.edit();
    for (int i = 0; i < N; i++) e.putInt("s" + i, design.s[i]);
    e.apply();
    super.onPause();
  }

  protected void onStop() {
    printer.active = false;
    if (printer.job == null) printer.close();
    super.onStop();
  }

  protected void onDestroy() {
    updates.close();
    printer.close();
    super.onDestroy();
  }
}
