package dev.plasticbuild.label;

import android.content.*;
import android.graphics.*;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;

final class Projects {
  private final File dir;

  Projects(Context c) {
    dir = new File(c.getFilesDir(), "projects");
    dir.mkdirs();
  }

  String[] all() {
    String[] names = dir.list((d, n) -> n.endsWith(".label"));
    if (names == null) return new String[0];
    Arrays.sort(names, String.CASE_INSENSITIVE_ORDER);
    for (int i = 0; i < names.length; i++) names[i] = names[i].substring(0, names[i].length() - 6);
    return names;
  }

  AtomicFile file(String name) {
    return new AtomicFile(new File(dir, name + ".label"));
  }

  void save(String name, Design a) throws IOException {
    AtomicFile f = file(name);
    FileOutputStream stream = f.startWrite();
    try {
      DataOutputStream out = new DataOutputStream(stream);
      out.writeInt(a.s.length);
      for (int i : a.s) out.writeInt(i);
      out.writeUTF(a.text);
      out.writeBoolean(a.picture() && a.photo != null);
      if (a.picture() && a.photo != null && !a.photo.compress(Bitmap.CompressFormat.PNG, 100, out))
        throw new IOException();
      out.flush();
      f.finishWrite(stream);
    } catch (Exception e) {
      f.failWrite(stream);
      throw new IOException(e);
    }
  }

  Design load(String name) throws IOException {
    try (DataInputStream in = new DataInputStream(file(name).openRead())) {
      Design a = new Design();
      int n = in.readInt();
      if (n < 1 || n > a.s.length) throw new IOException();
      for (int i = 0; i < n; i++) a.s[i] = in.readInt();
      a.text = in.readUTF();
      if (in.readBoolean()) {
        a.photo = BitmapFactory.decodeStream(in);
        if (a.photo == null) throw new IOException();
      }
      return a;
    }
  }
}
