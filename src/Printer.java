package dev.plasticbuild.label;

import android.bluetooth.*;
import android.bluetooth.le.*;
import android.os.*;
import java.util.*;

class Printer extends BluetoothGattCallback {
  final Label ui;
  final Handler main = new Handler(Looper.getMainLooper());
  BluetoothLeScanner scanner;
  BluetoothGatt link;
  BluetoothGattCharacteristic tx;
  ScanCallback scan;
  byte[] job;
  int pos, remaining;
  boolean active;

  Printer(Label a) {
    ui = a;
  }

  void status(String s) {
    ui.state.setText(s);
    ui.refresh();
  }

  void stopScan() {
    if (scan != null)
      try {
        scanner.stopScan(scan);
      } catch (Exception ignored) {
      }
    scan = null;
  }

  void close() {
    main.removeCallbacksAndMessages(null);
    stopScan();
    if (link != null)
      try {
        link.close();
      } catch (Exception ignored) {
      }
    link = null;
    tx = null;
    job = null;
  }

  void fail(String msg) {
    boolean interrupted = job != null;
    close();
    status(interrupted ? "Interrupted · check label" : msg);
    if (active) main.postDelayed(this::start, 5500);
  }

  void start() {
    if (!active || job != null || !ui.allowed()) return;
    close();
    try {
      BluetoothAdapter adapter = ui.getSystemService(BluetoothManager.class).getAdapter();
      if (adapter == null || !adapter.isEnabled()) {
        fail("Turn on Bluetooth");
        return;
      }
      scanner = adapter.getBluetoothLeScanner();
      status("Finding D30…");
      String saved = ui.prefs.getString("printer", "");
      scan =
          new ScanCallback() {
            public void onScanFailed(int code) {
              if (scan == this) fail("Scan error " + code);
            }

            public void onScanResult(int type, ScanResult result) {
              if (scan != this) return;
              BluetoothDevice d = result.getDevice();
              String name =
                  result.getScanRecord() == null ? null : result.getScanRecord().getDeviceName();
              if (name == null) name = d.getName();
              if (saved.isEmpty()
                  ? (name == null || !name.toUpperCase(Locale.ROOT).contains("D30"))
                  : !saved.equals(d.getAddress())) return;
              stopScan();
              status("Connecting…");
              link = d.connectGatt(ui, false, Printer.this, BluetoothDevice.TRANSPORT_LE);
              main.removeCallbacks(timeout);
              main.postDelayed(timeout, 12000);
            }
          };
      scanner.startScan(scan);
      main.postDelayed(timeout, 12000);
    } catch (Exception e) {
      fail("Bluetooth unavailable");
    }
  }

  Runnable timeout = () -> fail("D30 offline · retry");

  public void onConnectionStateChange(BluetoothGatt g, int code, int state) {
    main.post(
        () -> {
          if (g != link) return;
          if (code != 0 || state != 2 || !g.discoverServices()) fail("D30 disconnected");
        });
  }

  public void onServicesDiscovered(BluetoothGatt g, int code) {
    main.post(
        () -> {
          if (g != link) return;
          BluetoothGattService s =
              g.getService(UUID.fromString("0000ff00-0000-1000-8000-00805f9b34fb"));
          tx =
              s == null
                  ? null
                  : s.getCharacteristic(UUID.fromString("0000ff02-0000-1000-8000-00805f9b34fb"));
          if (code != 0 || tx == null) {
            fail("Unknown D30 service");
            return;
          }
          main.removeCallbacks(timeout);
          ui.prefs.edit().putString("printer", g.getDevice().getAddress()).apply();
          status("●  D30 connected");
        });
  }

  void print(byte[] data, int count) {
    job = data;
    remaining = count;
    pos = 0;
    status("Sending…");
    write();
  }

  void write() {
    if (job == null) return;
    int end =
        pos == 0 ? 10 : pos == job.length - 3 ? job.length : Math.min(pos + 20, job.length - 3);
    tx.setWriteType((tx.getProperties() & 8) != 0 ? 2 : 1);
    tx.setValue(Arrays.copyOfRange(job, pos, end));
    pos = end;
    main.postDelayed(timeout, 5000);
    if (!link.writeCharacteristic(tx)) fail("Write failed");
  }

  public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int code) {
    main.post(
        () -> {
          if (g != link || job == null) return;
          main.removeCallbacks(timeout);
          if (code != 0) {
            fail("Write failed");
            return;
          }
          if (pos < job.length) main.postDelayed(this::write, tx.getWriteType() == 1 ? 12 : 0);
          else if (--remaining > 0) {
            pos = 0;
            main.postDelayed(this::write, 2200);
          } else {
            job = null;
            status("●  D30 connected");
            ui.toast("Sent to D30");
            if (!active) close();
          }
        });
  }
}
