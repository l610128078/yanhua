package cn.sky.bloom;

import android.app.*;
import android.content.*;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;
import java.io.*;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.util.concurrent.atomic.AtomicBoolean;

final class Updates {
  static boolean autoEnabled(Context a){
    return a.getSharedPreferences("updates",0).getBoolean(LaunchNotice.KEY,LaunchNotice.DEFAULT);
  }
  static final String BETA_KEY="includeBetaUpdates";
  static boolean betaEnabled(Context a){return a.getSharedPreferences("updates",0).getBoolean(BETA_KEY,false);}
  static boolean allowedChannel(Context a,Release r){return r!=null&&r.beta()==betaEnabled(a);}
  static boolean requireChannel(Activity a,Release r){
    if(allowedChannel(a,r))return true;
    toast(a,"更新渠道已切换，请重新检查更新。");return false;
  }
  static final AtomicBoolean manualCheck = new AtomicBoolean();
  static final String AUTHOR = "繁星所爱之人";
  static final String ACCOUNT = "l610128078";
  static final AtomicBoolean downloading = new AtomicBoolean();

  static PackageInfo installed(Context a) {
    try {
      return a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
    } catch (android.content.pm.PackageManager.NameNotFoundException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  static Signature signer(PackageInfo info) throws IOException {
    if (info == null || info.signingInfo == null) throw new IOException("No certificate");
    Signature[] signers = info.signingInfo.getApkContentsSigners();
    if (signers == null || signers.length != 1) throw new IOException("Unexpected signers");
    try {
      if (!Release.CERT_SHA256.equals(Release.digest(signers[0].toByteArray())))
        throw new IOException("Unexpected certificate");
    } catch (GeneralSecurityException invalid) { throw new IOException(invalid); }
    return signers[0];
  }

  static PublicKey trustedKey(Context a) throws IOException {
    try {
      PackageInfo info = a.getPackageManager().getPackageInfo(a.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
      return CertificateFactory.getInstance("X.509")
          .generateCertificate(new ByteArrayInputStream(signer(info).toByteArray())).getPublicKey();
    } catch (GeneralSecurityException | PackageManager.NameNotFoundException error) {
      throw new IOException(error);
    }
  }

  static Release read(Context a) throws IOException {
    PublicKey key = trustedKey(a);
    return UpdateNetwork.checkLive(UpdateNetwork::openHttp, key, installed(a).getLongVersionCode(), betaEnabled(a));
  }

  interface Reader { Release read(Context application) throws IOException; }

  // Keep the startup request on the application context and deliver its result to
  // the retained launch state, not to a destroyed Activity. No installer or
  // download is reachable from this path.
  static void checkStartup(Context application, LaunchNotice notice, Reader reader){
    if(!"cn.sky.bloom".equals(application.getPackageName())||!autoEnabled(application))return;
    Handler ui=new Handler(Looper.getMainLooper());
    new Thread(()->{
      Release result;
      try{result=reader.read(application);}catch(Exception ignored){result=null;}
      final Release r=result;
      ui.post(()->{
        PackageInfo local=installed(application);
        notice.offer(allowedChannel(application,r)?r:null,local.getLongVersionCode(),local.versionName,autoEnabled(application));
      });
    },"SkyBloomStartupUpdate").start();
  }

  static void verifyArchive(Activity a, File file, Release r) throws IOException {
    if (!file.isFile() || file.length() <= 0 || file.length() > UpdateNetwork.MAX_APK)
      throw new IOException("Invalid file");
    try (InputStream in = new FileInputStream(file)) {
      MessageDigest hash = MessageDigest.getInstance("SHA-256");
      byte[] buffer = new byte[32768];
      int n;
      while ((n = in.read(buffer)) != -1) hash.update(buffer, 0, n);
      if (!Release.hex(hash.digest()).equals(r.sha256)) throw new IOException("Checksum mismatch");
    } catch (GeneralSecurityException bad) { throw new IOException(bad); }
    PackageInfo archive = a.getPackageManager().getPackageArchiveInfo(file.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
    PackageInfo local=installed(a);
    if (archive == null || !a.getPackageName().equals(archive.packageName)
        || archive.getLongVersionCode() != r.code || !r.name.equals(archive.versionName)
        || !r.installable(local.getLongVersionCode(),local.versionName))
      throw new IOException("Incorrect package or version");
    signer(archive); // Android's parser verifies the signature; the signer must match SkyBloom's original certificate.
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

  static void browserDownload(Activity a, Release r) {
    if(!requireChannel(a,r))return;
    new AlertDialog.Builder(a).setTitle("用浏览器下载")
        .setMessage("可以选择官方地址或备用线路。浏览器下载的文件不会由本应用校验，请核对以下 SHA-256 后再安装。\n\n" + r.sha256)
        .setItems(new String[]{"GitHub 官方", "CDN 加速"}, (d, w) ->
            {if(requireChannel(a,r))open(a,w==0?r.asset():UpdateNetwork.cdn(UpdateNetwork.CDN[0],"v"+r.name,"downloads/"+r.apk()));})
        .setNegativeButton("取消", null).show();
  }

  static void install(Activity a, File file, Release r) {
    if(!requireChannel(a,r))return;
    try { verifyArchive(a,file,r); }
    catch(IOException invalid){toast(a,"安装包或版本已变化，请重新检查更新。");return;}
    if (!a.getPackageManager().canRequestPackageInstalls()) {
      new AlertDialog.Builder(a).setTitle("允许安装应用更新")
          .setMessage("安装包已验证。请在系统设置中允许天幕烟花安装应用，然后回来点击直接下载，不用重新下载。")
          .setPositiveButton("前往设置", (d,w) -> {
            try { a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + a.getPackageName()))); }
            catch (RuntimeException unsupported) { toast(a, "请在系统设置中允许此应用安装未知来源应用"); }
          })
          .setNegativeButton("稍后", null).show();
      return;
    }
    try {
      Intent prompt = new Intent(Intent.ACTION_VIEW);
      prompt.setDataAndType(UpdateFileProvider.uri(file), UpdateFileProvider.MIME);
      prompt.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      a.startActivity(prompt);
    } catch (RuntimeException unavailable) { toast(a, "无法打开系统安装器，请稍后重试"); }
  }

  static void download(Activity a, Release r) {
    if(!requireChannel(a,r))return;
    if (!downloading.compareAndSet(false, true)) { toast(a, "正在下载更新"); return; }
    AtomicBoolean cancel = new AtomicBoolean();
    ProgressDialog dialog = new ProgressDialog(a);
    dialog.setTitle("下载并校验 v" + r.name);
    dialog.setMessage("正在连接，连不上会自动换备用线路…");
    dialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
    dialog.setIndeterminate(true);
    dialog.setCancelable(false);
    dialog.setButton(DialogInterface.BUTTON_NEGATIVE, "取消下载", (d,w) -> cancel.set(true));
    dialog.show();
    new Thread(() -> {
      File dir = UpdateFileProvider.directory(a);
      File part = new File(dir, "partial-" + r.apk());
      File verified = new File(dir, r.apk());
      String route = null;
      try {
        PublicKey key = trustedKey(a);
        PackageInfo local=installed(a);
        long installed=local.getLongVersionCode();
        if (!allowedChannel(a,r) || !r.authentic(key) || !r.installable(installed,local.versionName)) throw new IOException("Untrusted manifest");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Storage unavailable");
        if (verified.exists()) {
          try { verifyArchive(a, verified, r); route = "已校验的本地安装包"; }
          catch (IOException bad) { if (!verified.delete()) throw bad; }
        }
        if (route == null) {
          route = UpdateNetwork.download(UpdateNetwork::openHttp, r, key, installed, local.versionName, part,
              (source, bytes, total) -> a.runOnUiThread(() -> {
                if (a.isDestroyed() || !dialog.isShowing()) return;
                dialog.setMessage(source + " · " + (bytes / 1024) + " KB，失败自动切换");
                dialog.setIndeterminate(total <= 0);
                if (total > 0) { dialog.setMax(100); dialog.setProgress((int)Math.min(100, bytes * 100 / total)); }
              }), () -> cancel.get() || !allowedChannel(a,r) || a.isFinishing() || a.isDestroyed());
          if (cancel.get() || !allowedChannel(a,r) || a.isFinishing() || a.isDestroyed()) throw new InterruptedIOException();
          verifyArchive(a, part, r);
          if (!part.renameTo(verified)) throw new IOException("Cannot save verified APK");
        }
      } catch (Exception failed) { route = null; }
      finally { if (part.exists()) part.delete(); downloading.set(false); }
      final String source = route;
      a.runOnUiThread(() -> {
        if (a.isFinishing() || a.isDestroyed()) return;
        dialog.dismiss();
        if(!requireChannel(a,r))return;
        if (cancel.get()) { toast(a, "已取消更新下载"); return; }
        if (source == null) {
          new AlertDialog.Builder(a).setTitle("下载或安全校验失败")
              .setMessage("官方和备用线路都试过了。未通过验证的安装包不会安装，请检查网络后再试。")
              .setPositiveButton("重试", (d,w) -> download(a, r))
              .setNeutralButton("浏览器下载", (d,w) -> browserDownload(a, r))
              .setNegativeButton("稍后", null).show();
        } else {
          new AlertDialog.Builder(a).setTitle("下载完成，已通过安全校验")
              .setMessage("线路：" + source + "\n已核对 SHA-256、签名证书、包名和版本。请按系统提示确认安装，不会自动安装。")
              .setPositiveButton("安装", (d,w) -> install(a, verified, r))
              .setNegativeButton("稍后", null).show();
        }
      });
    }, "SkyBloomDownload").start();
  }

  static boolean available(Activity a) {
    if(!"cn.sky.bloom".equals(a.getPackageName()))return false;
    if (a.isFinishing() || a.isDestroyed() || !a.hasWindowFocus()) return false;
    if (a instanceof Main) {
      Main m = (Main) a;
      return m.resumed && !m.recording && !m.busy && m.shutter.isEnabled();
    }
    return true;
  }

  static void check(Activity a, boolean manual) {
    check(a,manual,Updates::read);
  }

  static void check(Activity a, boolean manual, Reader reader) {
    if(!"cn.sky.bloom".equals(a.getPackageName())){if(manual)toast(a,"验收版不检查正式更新。");return;}
    if(!manual)return;
    if (!manualCheck.compareAndSet(false, true)) {
      toast(a, "正在检查，请稍后再试");
      return;
    }
    if (manual) toast(a, "正在检查更新…");
    new Thread(
            () -> {
              Release result;
              try {
                result = reader.read(a.getApplicationContext());
              } catch (Exception error) {
                result = null;
              }
              final Release r = result;
              a.runOnUiThread(
                  () -> {
                    manualCheck.set(false);
                    if (a.isFinishing() || a.isDestroyed()) return;
                    if (r == null) {
                      if (manual && available(a))
                        new AlertDialog.Builder(a)
                            .setTitle("检查更新失败")
                            .setMessage("暂时无法读取可信的版本信息，请检查网络后重试。")
                            .setPositiveButton("重试", (d, w) -> check(a, true))
                            .setNeutralButton(
                                "打开仓库", (d, w) -> open(a, Release.WEB + "tree/main/downloads"))
                            .setNegativeButton("取消", null)
                            .show();
                      return;
                    }
                    if(available(a))details(a,r);
                  });
            },
            "SkyBloomUpdates")
        .start();
  }

  static void details(Activity a,Release r){
    if(!requireChannel(a,r))return;
    PackageInfo local=installed(a);
    boolean switching=r.switchesChannel(local.getLongVersionCode(),local.versionName);
    boolean newer=r.installable(local.getLongVersionCode(),local.versionName);
    AlertDialog.Builder box = new AlertDialog.Builder(a);
    if (newer) {
      box.setTitle((switching?(r.beta()?"切换到测试版 v":"切换到正式版 v"):(r.beta()?"发现测试版 v":"发现正式版 v")) + r.name)
          .setMessage(
              "当前 v"
                  + local.versionName
                  + "　→　v"
                  + r.name
                  + "\n\n本次更新\n"
                  + r.notes
                  + (r.beta()?"\n\n这是测试版，可能不稳定。关闭开关后可切换同代或更高的正式版。":"")
                  + (switching?"\n\n同代版本可覆盖安装，保留现有应用数据。":"")
                  + "\n\n点击直接下载即可自动选择可用线路，验证安装包后由系统提示安装。")
          .setPositiveButton("直接下载", (d, w) -> download(a, r))
          .setNeutralButton("浏览器下载", (d, w) -> browserDownload(a, r))
          .setNegativeButton("稍后", null);
    } else {
      box.setTitle((r.code==local.getLongVersionCode()&&r.name.equals(local.versionName)?"已是最新版本 v":"暂无可切换版本 · 当前 v") + local.versionName)
          .setMessage(
              r.code == local.getLongVersionCode() && r.name.equals(local.versionName)
                  ? "本次更新\n" + r.notes
                  : "所选渠道暂无可安全覆盖安装的版本，请等待同代或更高版本发布。")
          .setPositiveButton("知道了", null);
    }
    box.show();
  }
}
