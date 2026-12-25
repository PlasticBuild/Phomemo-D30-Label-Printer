package dev.plasticbuild.label;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

/** Only stable, public GitHub releases. Neither credentials nor app data are sent. */
final class UpdateRelease {
  private static final String REPO = "PlasticBuild/Phomemo-D30-Label-Printer";
  private static final String ENDPOINT =
      "https://api.github.com/repos/" + REPO + "/releases/latest";
  private static final String ASSET = "Label.apk";
  private static final int MAX_BYTES = 32 * 1024 * 1024;
  final String version;
  private final String url;
  private final long size;
  private final String digest;

  private UpdateRelease(String version, String url, long size, String digest) {
    this.version = version;
    this.url = url;
    this.size = size;
    this.digest = digest;
  }

  static UpdateRelease latest(String installed) throws Exception {
    ByteArrayOutputStream json = new ByteArrayOutputStream();
    fetch(ENDPOINT, json, 1024 * 1024);
    return parse(new JSONObject(new String(json.toByteArray(), StandardCharsets.UTF_8)), installed);
  }

  static UpdateRelease parse(JSONObject release, String installed) throws Exception {
    if (release.getBoolean("draft") || release.getBoolean("prerelease"))
      throw new IOException("Not a stable release");
    String tag = release.getString("tag_name");
    String version = tag.startsWith("v") ? tag.substring(1) : tag;
    if (number(version) <= number(installed)) return null;
    String expected = "https://github.com/" + REPO + "/releases/download/" + tag + "/" + ASSET;
    JSONArray assets = release.getJSONArray("assets");
    for (int i = 0; i < assets.length(); i++) {
      JSONObject asset = assets.getJSONObject(i);
      if (!ASSET.equals(asset.getString("name"))) continue;
      long size = asset.getLong("size");
      String digest = asset.isNull("digest") ? "" : asset.getString("digest");
      if (!expected.equals(asset.getString("browser_download_url"))
          || !"uploaded".equals(asset.getString("state"))
          || size <= 0
          || size > MAX_BYTES
          || (!digest.isEmpty() && !digest.matches("sha256:[0-9a-fA-F]{64}")))
        throw new IOException("Unexpected APK metadata");
      return new UpdateRelease(version, expected, size, digest);
    }
    throw new IOException("Release has no " + ASSET);
  }

  private static long number(String version) throws IOException {
    if (version == null || !version.matches("[0-9]{1,6}([.][0-9]{1,6}){2}"))
      throw new IOException("Invalid release version");
    long value = 0;
    for (String part : version.split("[.]")) value = 1000000L * value + Integer.parseInt(part);
    return value;
  }

  void download(File apk) throws Exception {
    MessageDigest hash = MessageDigest.getInstance("SHA-256");
    try (OutputStream out = new java.security.DigestOutputStream(new FileOutputStream(apk), hash)) {
      fetch(url, out, size);
    }
    StringBuilder actual = new StringBuilder("sha256:");
    for (byte b : hash.digest()) actual.append(String.format(Locale.ROOT, "%02x", b & 255));
    if (apk.length() != size || (!digest.isEmpty() && !digest.equalsIgnoreCase(actual.toString())))
      throw new IOException("APK verification failed");
  }

  static boolean trustedRedirect(URL url) {
    return "https".equals(url.getProtocol())
        && url.getUserInfo() == null
        && (url.getPort() == -1 || url.getPort() == 443)
        && ("release-assets.githubusercontent.com".equals(url.getHost())
            || "objects.githubusercontent.com".equals(url.getHost()));
  }

  private static void fetch(String initial, OutputStream out, long limit) throws IOException {
    URL url = new URL(initial);
    boolean metadata = ENDPOINT.equals(initial);
    for (int redirects = 0; redirects <= 3; redirects++) {
      HttpsURLConnection c = (HttpsURLConnection) url.openConnection();
      c.setInstanceFollowRedirects(false);
      c.setConnectTimeout(12000);
      c.setReadTimeout(18000);
      c.setUseCaches(false);
      c.setRequestProperty("User-Agent", "PlasticBuild-Label");
      c.setRequestProperty(
          "Accept", metadata ? "application/vnd.github+json" : "application/octet-stream");
      try {
        int code = c.getResponseCode();
        if (!metadata
            && (code == 301 || code == 302 || code == 303 || code == 307 || code == 308)) {
          String target = c.getHeaderField("Location");
          if (target == null || !trustedRedirect(url = new URL(url, target)))
            throw new IOException("Unexpected download redirect");
          continue;
        }
        if (code != 200) throw new IOException("HTTP " + code);
        try (InputStream in = c.getInputStream()) {
          byte[] buf = new byte[16384];
          int len;
          while ((len = in.read(buf)) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            limit -= len;
            if (limit < 0) throw new IOException("Response too large");
            out.write(buf, 0, len);
          }
        }
        return;
      } finally {
        c.disconnect();
      }
    }
    throw new IOException("Too many redirects");
  }
}
