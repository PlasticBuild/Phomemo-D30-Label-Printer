package dev.plasticbuild.label;

import static org.junit.Assert.*;
import android.app.AlertDialog;
import android.content.Intent;
import android.view.*;
import android.widget.NumberPicker;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CopiesTest {
  NumberPicker findPicker(View v) {
    if (v instanceof NumberPicker) return (NumberPicker) v;
    if (v instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) v;
      for (int i = 0; i < group.getChildCount(); i++) {
        NumberPicker result = findPicker(group.getChildAt(i));
        if (result != null) return result;
      }
    }
    return null;
  }

  @Test public void smoothPreviewKeepsPacket() {
    Design design = new Design();
    design.text = "Gears";
    byte[] original = design.render(null).packet;
    assertNotNull(original);
    android.graphics.Bitmap screen = android.graphics.Bitmap.createBitmap(
        design.w() * 3, design.h() * 3, android.graphics.Bitmap.Config.ARGB_8888);
    android.graphics.Canvas canvas = new android.graphics.Canvas(screen);
    canvas.scale(3, 3);
    assertTrue(design.drawPreview(canvas, null));
    boolean smooth = false;
    for (int y = 0; y < screen.getHeight() && !smooth; y++)
      for (int x = 0; x < screen.getWidth(); x++) {
        int shade = screen.getPixel(x, y) & 255;
        if (shade > 0 && shade < 255) { smooth = true; break; }
      }
    assertTrue(smooth);
    assertArrayEquals(original, design.render(null).packet);
  }

  @Test public void d30Quantity() {
    Intent intent = new Intent(RuntimeEnvironment.getApplication(), Label.class).putExtra("stock", -1);
    try (org.robolectric.android.controller.ActivityController<Label> ctrl =
        Robolectric.buildActivity(Label.class, intent)) {
      Label label = ctrl.get();
      label.setTheme(android.R.style.Theme_Material_Light_NoActionBar);
      ctrl.setup();
      label.input.setText("Parts");
      assertEquals(1, label.copies);
      for (int value : new int[]{3, 99, 1}) {
        label.quantity.performClick();
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        NumberPicker picker = findPicker(dialog.getWindow().getDecorView());
        assertEquals(label.copies, picker.getValue());
        assertEquals(1, picker.getMinValue());
        assertEquals(99, picker.getMaxValue());
        picker.setValue(value);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(value, label.copies);
        assertEquals(value == 1 ? "Print label" : "Print × " + value, label.send.getText().toString());
        assertNotNull(label.result.packet);
      }
    }
  }
}
