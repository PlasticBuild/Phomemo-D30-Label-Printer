package dev.plasticbuild.label;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Checks on foreground entry. User approval is required both here and in Android. */
final class Updates {
  private final Activity activity;
  private final SharedPreferences prefs;
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private boolean resumed, closed, checking, manual, downloading;
  private Runnable pending;
  private UpdateRelease needsPermission;
  private AlertDialog dialog;

  Updates(Activity activity) {
    this.activity = activity;
    prefs = activity.getSharedPreferences("updates", Context.MODE_PRIVATE);
  }

  boolean automatic() {
    return prefs.getBoolean("auto", true);
  }

  void setAutomatic(boolean enabled) {
    prefs.edit().putBoolean("auto", enabled).apply();
    if (enabled) schedule();
  }

  void onResume() {
    resumed = true;
    if (needsPermission != null) {
      UpdateRelease release = needsPermission;
      needsPermission = null;
      if (activity.getPackageManager().canRequestPackageInstalls()) download(release);
      else toast("Installation permission was not granted. No update was downloaded.");
    } else if (pending != null) {
      Runnable result = pending;
      pending = null;
      result.run();
    } else schedule();
  }

  void onPause() {
    resumed = false;
  }

  void close() {
    closed = true;
    pending = null;
    worker.shutdownNow();
    if (dialog != null) dialog.dismiss();
  }

  private void schedule() {
    long elapsed = System.currentTimeMillis() - prefs.getLong("checked", 0L);
    if (automatic() && (elapsed < 0 || elapsed >= 86400000L)) check(false);
  }

  private void deliver(Runnable result) {
    activity.runOnUiThread(
        () -> {
          if (closed || activity.isFinishing() || activity.isDestroyed()) return;
          if (resumed) result.run();
          else pending = result;
        });
  }

  private void toast(String text) {
    Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
  }

  void check() {
    check(true);
  }

  private void check(boolean requested) {
    if (closed) return;
    if (downloading) {
      if (requested) toast("Downloading and verifying Label…");
      return;
    }
    if (requested) {
      manual = true;
      toast("Checking GitHub…");
    }
    if (checking) return;
    checking = true;
    prefs.edit().putLong("checked", System.currentTimeMillis()).apply();
    worker.execute(
        () -> {
          try {
            PackageInfo installed =
                activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            UpdateRelease release = UpdateRelease.latest(installed.versionName);
            deliver(() -> finishCheck(release, false));
          } catch (Exception e) {
            deliver(() -> finishCheck(null, true));
          }
        });
  }

  private void finishCheck(UpdateRelease release, boolean failed) {
    checking = false;
    boolean requested = manual;
    manual = false;
    if (release == null) {
      if (requested)
        toast(failed ? "Couldn’t check GitHub. Please try again later." : "Label is up to date.");
      return;
    }
    if (!requested && (!automatic() || release.version.equals(prefs.getString("shown", ""))))
      return;
    prefs.edit().putString("shown", release.version).apply();
    dialog =
        new AlertDialog.Builder(activity)
            .setTitle("Label " + release.version + " is available")
            .setMessage(
                "Save your label first. Label will download the APK from GitHub and verify its"
                    + " signature. Android will ask you to confirm installation.")
            .setNegativeButton("Later", null)
            .setPositiveButton("Update", (d, i) -> begin(release))
            .show();
  }

  private void begin(UpdateRelease release) {
    if (activity.getPackageManager().canRequestPackageInstalls()) {
      download(release);
      return;
    }
    dialog =
        new AlertDialog.Builder(activity)
            .setTitle("Allow updates from Label")
            .setMessage("In Android settings, allow this source and return to Label to continue.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton(
                "Open settings",
                (d, i) -> {
                  try {
                    needsPermission = release;
                    activity.startActivity(
                        new Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + activity.getPackageName())));
                  } catch (RuntimeException blocked) {
                    needsPermission = null;
                    toast(
                        "Android blocked the permission screen. Check Install unknown apps in"
                            + " Settings.");
                  }
                })
            .show();
  }

  private void download(UpdateRelease release) {
    downloading = true;
    toast("Downloading and verifying Label " + release.version + "…");
    worker.execute(
        () -> {
          File temp = null;
          try {
            temp = File.createTempFile("candidate-", ".apk", activity.getCacheDir());
            release.download(temp);
            verify(temp, release.version);
            if (Thread.currentThread().isInterrupted()
                || !temp.renameTo(UpdateProvider.target(activity)))
              throw new IOException("Could not stage update");
            deliver(this::install);
          } catch (Exception e) {
            deliver(
                () -> {
                  downloading = false;
                  toast("Couldn’t download or verify the update. Nothing was installed.");
                });
          } finally {
            if (temp != null) temp.delete();
          }
        });
  }

  private void verify(File apk, String expectedVersion) throws Exception {
    PackageManager pm = activity.getPackageManager();
    PackageInfo current =
        pm.getPackageInfo(activity.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
    PackageInfo next =
        pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
    if (next == null
        || !current.packageName.equals(next.packageName)
        || next.getLongVersionCode() <= current.getLongVersionCode()
        || !expectedVersion.equals(next.versionName)
        || current.signingInfo == null
        || next.signingInfo == null) throw new SecurityException("Unexpected package or version");
    Signature[] oldSigners = current.signingInfo.getApkContentsSigners();
    Signature[] newSigners = next.signingInfo.getApkContentsSigners();
    if (oldSigners.length == 0
        || oldSigners.length != newSigners.length
        || !new HashSet<>(Arrays.asList(oldSigners))
            .equals(new HashSet<>(Arrays.asList(newSigners))))
      throw new SecurityException("Unexpected signing certificate");
  }

  private void install() {
    downloading = false;
    // Grant only a read-only URI to the installer. The system owns confirmation.
    try {
      activity.startActivity(
          new Intent(Intent.ACTION_INSTALL_PACKAGE, UpdateProvider.URI)
              .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    } catch (ActivityNotFoundException | SecurityException unavailable) {
      try {
        activity.startActivity(
            new Intent(Intent.ACTION_VIEW)
                .setDataAndType(UpdateProvider.URI, UpdateProvider.MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
      } catch (RuntimeException blocked) {
        toast("Android could not open the package installer.");
      }
    }
  }
}
