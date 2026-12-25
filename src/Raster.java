package dev.plasticbuild.label;

class Raster {
  static byte[] packet(int[] pixels, int w, int h) {
    int stride = h / 8;
    byte[] data = new byte[13 + stride * w];
    byte[] header = {27, 64, 29, 118, 48, 0, (byte) stride, 0, (byte) w, (byte) (w >> 8)};
    System.arraycopy(header, 0, data, 0, 10);
    for (int x = 0; x < w; x++)
      for (int y = 0; y < h; y++)
        if ((pixels[y * w + x] & 255) < 128)
          data[10 + x * stride + (h - 1 - y) / 8] |= 1 << (y % 8);
    data[data.length - 3] = 27;
    data[data.length - 2] = 100;
    return data;
  }
}
