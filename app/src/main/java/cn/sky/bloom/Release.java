package cn.sky.bloom;

import java.io.*;
import java.util.Properties;

final class Release {
  static final String REPO = "l610128078/yanhua";
  static final String RAW = "https://raw.githubusercontent.com/" + REPO + "/main/";
  static final String WEB = "https://github.com/" + REPO + "/";
  final int code;
  final String name, notes;

  Release(String data) throws IOException {
    Properties p = new Properties();
    p.load(new StringReader(data));
    code = Integer.parseInt(p.getProperty("versionCode", "0"));
    name = p.getProperty("versionName", "");
    notes = p.getProperty("notes", "").trim();
    if (code <= 0
        || !name.matches("[0-9]{1,6}(\\.[0-9]{1,6}){1,2}")
        || notes.isEmpty()
        || notes.length() > 5000) throw new IOException("Invalid release");
  }

  String apk() {
    return "SkyBloom-" + name + ".apk";
  }

  String download(boolean browser) {
    return (browser ? WEB + "raw/refs/heads/main/" : RAW) + "downloads/" + apk();
  }

  boolean newer(long installed) {
    return code > installed;
  }
}
