package dev.plasticbuild.label;

import java.util.*;

class Test {
  public static void main(String[] args) {
    for (int w : new int[] {160, 240, 320, 400, 800})
      for (int h : new int[] {48, 64, 72, 80, 96}) {
        int[] a = new int[w * h];
        Arrays.fill(a, -1);
        a[0] = a[w * h - 1] = 0;
        byte[] b = Raster.packet(a, w, h);
        assert b.length == 13 + w * h / 8 && b[6] == h / 8 && (b[8] & 255) + 256 * b[9] == w;
        assert b[10 + h / 8 - 1] == 1 && b[10 + (w - 1) * h / 8] == -128;
        assert b[b.length - 3] == 27 && b[b.length - 2] == 100;
      }
    System.out.println("25 raster cases OK");
  }
}
