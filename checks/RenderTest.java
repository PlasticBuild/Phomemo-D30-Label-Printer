package dev.plasticbuild.label;

import static org.junit.Assert.*;

import android.graphics.*;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE, qualifiers = "w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RenderTest {
  @Test
  public void modes() throws Exception {
    for (int mode = 0; mode < 8; mode++) {
      Design d = new Design();
      d.s[Design.MODE] = mode;
      d.text =
          new String[] {
                "M3 × 12 mm\nSocket screws",
                "M3x12",
                "993712",
                "1234567890128",
                "M3x12\nSocket screws",
                "",
                "Socket screws",
                "M3 | 12 mm\nM4 | 16 mm"
              }
              [mode];
      d.photo = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
      d.photo.eraseColor(Color.WHITE);
      new Canvas(d.photo).drawCircle(32, 32, 24, new Paint());
      Design.Result result = d.render(null);
      Bitmap b = result.bitmap;
      assertNull("mode " + mode + " : " + result.warning, result.warning);
      assertNotNull("mode " + mode, result.packet);
      assertEquals(13 + d.w() * d.h() / 8, result.packet.length);
      if (mode >= 1 && mode <= 4) {
        int[] pixels = new int[d.w() * d.h()];
        b.getPixels(pixels, 0, d.w(), 0, 0, d.w(), d.h());
        Result value =
            new MultiFormatReader()
                .decode(
                    new BinaryBitmap(
                        new HybridBinarizer(new RGBLuminanceSource(d.w(), d.h(), pixels))));
        assertEquals(d.text.split("\n")[0], value.getText());
      }
      System.out.println("OK " + mode);
    }
  }

  @Test
  public void sizes() {
    int n = 0;
    for (int l = 0; l < Design.lengths.length; l++)
      for (int h = 0; h < Design.heights.length; h++)
        for (int m = 0; m < 8; m++) {
          Design d = new Design();
          d.s[Design.LENGTH] = l;
          d.s[Design.HEIGHT] = h;
          d.s[Design.MODE] = m;
          d.text = m == 3 ? "1234567890128" : m == 7 ? "M3|12" : "M3";
          d.photo = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888);
          d.photo.eraseColor(Color.BLACK);
          Design.Result result = d.render(null);
          assertNull("L=" + l + " H=" + h + " M=" + m + " " + result.warning, result.warning);
          assertNotNull(result.packet);
          assertEquals(13 + d.w() * d.h() / 8, result.packet.length);
          assertEquals(d.h() / 8, result.packet[6]);
          assertEquals(d.w(), (result.packet[8] & 255) + 256 * (result.packet[9] & 255));
          n++;
        }
    System.out.println("Size and mode permutations : " + n);
  }

  @Test
  public void guardrails() {
    Design d = new Design();
    assertNull(d.render(null).packet);
    d.text = "Wrong data";
    d.s[Design.MODE] = Design.EAN;
    assertNotNull(d.render(null).warning);
    assertNull(d.render(null).packet);
    d.s[Design.MODE] = Design.PHOTO;
    assertNull(d.render(null).packet);
    d.s[Design.MODE] = Design.TEXT;
    d.text = "two\nlines";
    d.s[Design.CURVE] = 1;
    assertNull(d.render(null).packet);
    d.text = "one line";
    assertNotNull(d.render(null).packet);
    d.text = "independent";
    Design c = d.copy();
    d.text = "changed";
    d.s[Design.CURVE] = 0;
    assertEquals("independent", c.text);
    assertEquals(1, c.s[Design.CURVE]);
  }

  @Test
  public void imports() throws Exception {
    assertEquals(
        java.util.Arrays.asList("Socket screws", "M3", "12"),
        Imports.csv("\"Socket screws\",M3,12\r\n").values);
    java.lang.reflect.Method scan = Imports.class.getDeclaredMethod("scanImage", Bitmap.class);
    scan.setAccessible(true);
    for (int i = 1; i <= 4; i++) {
      Design d = new Design();
      d.s[Design.MODE] = i;
      d.text = i == 3 ? "1234567890128" : "M3";
      Bitmap b = d.render(null).bitmap;
      assertEquals(d.text, scan.invoke(null, b));
    }
  }

  @Test
  public void wrap() {
    Design d = new Design();
    d.text = "Stainless steel machine screws and washers.";
    float auto = d.render(null).fitted;
    d.s[Design.WRAP] = 0;
    assertTrue(auto > d.render(null).fitted);
  }
}
