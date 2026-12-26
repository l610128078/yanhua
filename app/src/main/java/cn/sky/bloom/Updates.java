package cn.sky.bloom;

import android.app.*;
import android.content.*;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Environment;
import android.widget.Toast;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

final class Updates {
  static final AtomicBoolean checking = new AtomicBoolean();
  static final AtomicBoolean manualCheck = new AtomicBoolean();
  static final String AUTHOR = "繁星所爱之人";
  static final String ACCOUNT = "l610128078";
  static final String API =
      "https://api.github.com/repos/" + Release.REPO + "/contents/update.properties?ref=main";

  static PackageInfo installed(Activity a) {
    try {
      return a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
    } catch (android.content.pm.PackageManager.NameNotFoundException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  static String fetch(String address) throws IOException {
    HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
    try {
      c.setConnectTimeout(5500);
      c.setReadTimeout(6000);
      c.setInstanceFollowRedirects(false);
      c.setUseCaches(false);
      c.setRequestProperty("User-Agent", "SkyBloom-Android");
      c.setRequestProperty("Accept", "application/vnd.github.raw+json");
      if (c.getResponseCode() != 200) throw new IOException();
      try (InputStream in = c.getInputStream();
          ByteArrayOutputStream b = new ByteArrayOutputStream()) {
        byte[] block = new byte[2048];
        int n;
        while ((n = in.read(block)) != -1) {
          if (b.size() + n > 32768) throw new IOException();
          b.write(block, 0, n);
        }
        return new String(b.toByteArray(), StandardCharsets.UTF_8);
      }
    } finally {
      c.disconnect();
    }
  }

  static Release read() throws IOException {
    try {
      return new Release(fetch(Release.RAW + "update.properties"));
    } catch (Exception failed) {
      return new Release(fetch(API));
    }
  }

  static void toast(Activity a, String s) {
    Toast.makeText(a, s, Toast.LENGTH_SHORT).show();
  }

  static void open(Activity a, String link) {
    try {
      a.startActivity(
          new Intent(Intent.ACTION_VIEW, Uri.parse(link)).addCategory(Intent.CATEGORY_BROWSABLE));
    } catch (RuntimeException ex) {
      toast(a, "没有可用的浏览器");
    }
  }

  static void download(Activity a, Release r) {
    try {
      DownloadManager dm = (DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE);
      DownloadManager.Request req = new DownloadManager.Request(Uri.parse(r.download(false)));
      req.setTitle("天幕烟花 v" + r.name)
          .setDescription("下载完成后点通知，按系统提示安装")
          .setMimeType("application/vnd.android.package-archive")
          .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, r.apk())
          .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
      dm.enqueue(req);
      toast(a, "已提交系统下载，请在通知或下载目录查看");
    } catch (RuntimeException e) {
      new AlertDialog.Builder(a)
          .setTitle("无法启动系统下载")
          .setMessage("可以改用浏览器下载安装包。")
          .setPositiveButton("浏览器下载", (d, w) -> open(a, r.download(true)))
          .setNegativeButton("取消", null)
          .show();
    }
  }

  static boolean available(Activity a) {
    if (a.isFinishing() || a.isDestroyed() || !a.hasWindowFocus()) return false;
    if (a instanceof Main) {
      Main m = (Main) a;
      return m.resumed && !m.recording && !m.busy && m.shutter.isEnabled();
    }
    return true;
  }

  static void check(Activity a, boolean manual) {
    SharedPreferences prefs = a.getSharedPreferences("updates", 0);
    long elapsed = System.currentTimeMillis() - prefs.getLong("checked", 0);
    if (!manual && elapsed >= 0 && elapsed < 21600000L) return;
    AtomicBoolean lock = manual ? manualCheck : checking;
    if (!lock.compareAndSet(false, true)) {
      if (manual) toast(a, "正在检查，请稍后再试");
      return;
    }
    if (manual) toast(a, "正在检查 GitHub 更新…");
    new Thread(
            () -> {
              Release result;
              try {
                result = read();
              } catch (Exception error) {
                result = null;
              }
              final Release r = result;
              a.runOnUiThread(
                  () -> {
                    lock.set(false);
                    if (a.isFinishing() || a.isDestroyed()) return;
                    if (r == null) {
                      if (manual && available(a))
                        new AlertDialog.Builder(a)
                            .setTitle("检查更新失败")
                            .setMessage("未能读取 GitHub 版本信息，请检查网络后重试。")
                            .setPositiveButton("重试", (d, w) -> check(a, true))
                            .setNeutralButton(
                                "打开仓库", (d, w) -> open(a, Release.WEB + "tree/main/downloads"))
                            .setNegativeButton("取消", null)
                            .show();
                      return;
                    }
                    PackageInfo local = installed(a);
                    boolean newer = r.newer(local.getLongVersionCode());
                    if (!available(a) && newer) return;
                    prefs.edit().putLong("checked", System.currentTimeMillis()).apply();
                    if (!available(a) || (!newer && !manual)) return;
                    AlertDialog.Builder box = new AlertDialog.Builder(a);
                    if (newer) {
                      box.setTitle("发现新版本 v" + r.name)
                          .setMessage(
                              "当前 v"
                                  + local.versionName
                                  + "　→　v"
                                  + r.name
                                  + "\n\n本次更新\n"
                                  + r.notes
                                  + "\n\n下载后请按系统提示安装。")
                          .setPositiveButton("直接下载", (d, w) -> download(a, r))
                          .setNeutralButton("浏览器下载", (d, w) -> open(a, r.download(true)))
                          .setNegativeButton("稍后", null);
                    } else {
                      box.setTitle("已是最新版本 v" + local.versionName)
                          .setMessage(
                              r.code == local.getLongVersionCode()
                                  ? "本次更新\n" + r.notes
                                  : "当前版本高于 GitHub 发布版")
                          .setPositiveButton("知道了", null);
                    }
                    box.show();
                  });
            },
            "SkyBloomUpdates")
        .start();
  }
}
