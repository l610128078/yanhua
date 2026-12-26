package cn.sky.bloom;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

class UpdateNetworkCheck {
  static byte[] apk = "SkyBloom sample APK payload (network verification test)".getBytes(StandardCharsets.UTF_8);
  static String unsigned(String hash) {
    return "versionCode=99\nversionName=9.9.9\nnotes=测试\\n安全更新\nsha256=" + hash + "\n";
  }
  static String signed(KeyPair key, String hash) throws Exception {
    String text = unsigned(hash);
    Signature s = Signature.getInstance("SHA256withRSA");
    s.initSign(key.getPrivate());
    s.update(new Release(text).signingBytes());
    return text + "signature=" + Base64.getEncoder().encodeToString(s.sign()) + "\n";
  }
  static UpdateNetwork.Response response(byte[] data, long size) {
    return new UpdateNetwork.Response(new ByteArrayInputStream(data), size, () -> {});
  }
  static void reject(boolean valid, String message) { if (valid) throw new AssertionError(message); }
  public static void main(String[] args) throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    KeyPair key = generator.generateKeyPair(), wrong = generator.generateKeyPair();
    String valid = signed(key, Release.digest(apk));
    Release r = new Release(valid);
    if (!r.authentic(key.getPublic())) throw new AssertionError("manifest signature");
    reject(r.authentic(wrong.getPublic()), "wrong developer certificate key accepted");
    reject(new Release(valid.replace("9.9.9", "9.9.8")).authentic(key.getPublic()), "name tampering");
    reject(new Release(valid.replace("versionCode=99","versionCode=100")).authentic(key.getPublic()), "version tampering");
    reject(new Release(valid.replace("安全更新","危险更新")).authentic(key.getPublic()), "notes tampering");
    reject(new Release(unsigned(Release.digest(apk))).authentic(key.getPublic()), "unsigned manifest");
    ArrayList<String> attempted = new ArrayList<>();
    Release found = UpdateNetwork.check((route, manifest) -> {
      attempted.add(route.url);
      if (attempted.size() == 1) throw new IOException("direct unreachable");
      String f = attempted.size() == 2 ? valid.replace("9.9.9","9.9.8") : valid;
      return response(f.getBytes(StandardCharsets.UTF_8), -1);
    }, key.getPublic(), 88);
    if (found.code != 99 || attempted.size() != 3) throw new AssertionError("manifest fallback");
    if (!attempted.get(1).contains("cdn.jsdelivr.net/gh/") || !attempted.get(2).contains("fastly.jsdelivr.net/gh/"))
      throw new AssertionError("wrong fallback routing");
    reject(UpdateNetwork.allowed(new URL("http://github.com/")), "cleartext");
    reject(UpdateNetwork.allowed(new URL("https://github.com.evil.test/")), "lookalike");
    reject(UpdateNetwork.allowed(new URL("https://token@github.com/")), "embedded token");
    reject(UpdateNetwork.redirectAllowed(new URL("https://github.com/"), new URL("https://cdn.jsdelivr.net/")), "cross trust redirect");
    if (!UpdateNetwork.redirectAllowed(new URL("https://github.com/"), new URL("https://release-assets.githubusercontent.com/asset")))
      throw new AssertionError("official assets redirect");
    File part = Files.createTempFile("skybloom-check",".apk").toFile();
    try {
      attempted.clear();
      String route = UpdateNetwork.download((source, manifest) -> {
        attempted.add(source.url);
        if (attempted.size() == 1) throw new IOException("direct timeout");
        if (attempted.size() == 2) return response("tampered".getBytes(StandardCharsets.UTF_8), 8);
        return response(apk, apk.length);
      }, r, key.getPublic(), 88, part, (source, count, total) -> {}, () -> false);
      if (!route.contains("fastly") || attempted.size() != 3
          || !Arrays.equals(Files.readAllBytes(part.toPath()), apk)) throw new AssertionError("asset fallback");
      if (!attempted.get(0).contains("/releases/download/v9.9.9/")
          || !attempted.get(2).contains("@v9.9.9/downloads/")) throw new AssertionError("mutable mirror asset");
      try {
        UpdateNetwork.download((source, manifest) -> response(apk, apk.length + 2),
            r, key.getPublic(), 88, part, (s,n,t) -> {}, () -> false);
        throw new AssertionError("truncated response accepted");
      } catch (IOException expected) { if (part.exists()) throw new AssertionError("bad APK retained"); }
      try {
        UpdateNetwork.download((source, manifest) -> response(apk, apk.length),
            r, key.getPublic(), 99, part, (s,n,t) -> {}, () -> false);
        throw new AssertionError("same version accepted");
      } catch (IOException expected) {}
      AtomicBoolean canceled = new AtomicBoolean();
      try {
        UpdateNetwork.download((source, manifest) -> response(apk, apk.length),
            r, key.getPublic(), 88, part, (s,n,t) -> canceled.set(true), canceled::get);
        throw new AssertionError("cancel ignored");
      } catch (IOException expected) { if (part.exists()) throw new AssertionError("partial retained"); }
    } finally { part.delete(); }
    System.out.println("Signed manifests, rejects tampering and redirects, verified CDN fallback, truncation, cancellation and downgrade checks passed.");
  }
}
