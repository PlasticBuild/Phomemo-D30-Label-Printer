package dev.plasticbuild.label;

import java.io.IOException;
import java.net.URL;
import org.json.*;

public class ReleaseChecks {
  static JSONObject release(String version) throws Exception {
    JSONObject asset =
        new JSONObject()
            .put("name", "Label.apk")
            .put("state", "uploaded")
            .put("size", 300000)
            .put(
                "browser_download_url",
                "https://github.com/PlasticBuild/Phomemo-D30-Label-Printer/releases/download/"
                    + version
                    + "/Label.apk");
    return new JSONObject()
        .put("draft", false)
        .put("prerelease", false)
        .put("tag_name", version)
        .put("assets", new JSONArray().put(asset));
  }

  static void reject(JSONObject r) throws Exception {
    try {
      UpdateRelease.parse(r, "0.2.0");
      throw new AssertionError();
    } catch (IOException expected) {
    }
  }

  public static void main(String[] args) throws Exception {
    for (String v : new String[] {"v0.2.0", "0.0.9", "v0.1.99"})
      assert UpdateRelease.parse(release(v), "0.2.0") == null;
    for (String v : new String[] {"v0.2.1", "0.10.0", "v1.0.0"})
      assert UpdateRelease.parse(release(v), "0.2.0") != null;
    for (String v : new String[] {"v1.0.0-test", "v0.3.3/", "1.2", "v../../../", "v9999999.0.3"})
      reject(release(v));
    for (String field : new String[] {"draft", "prerelease"})
      reject(release("v0.3.0").put(field, true));
    for (String key : new String[] {"name", "browser_download_url", "state", "digest", "size"}) {
      JSONObject r = release("v0.3.0");
      r.getJSONArray("assets")
          .getJSONObject(0)
          .put(key, key.equals("size") ? 666666666 : "untrusted");
      reject(r);
    }
    for (String url :
        new String[] {
          "https://release-assets.githubusercontent.com/download",
          "https://objects.githubusercontent.com/file"
        }) assert UpdateRelease.trustedRedirect(new URL(url));
    for (String url :
        new String[] {
          "http://release-assets.githubusercontent.com/download",
          "https://objects.githubusercontent.com.bad.com/file",
          "https://objects.githubusercontent.com@invalid.com/file",
          "https://objects.githubusercontent.com:4443/file"
        }) assert !UpdateRelease.trustedRedirect(new URL(url));
    System.out.println("Release metadata and URL checks passed.");
  }
}
