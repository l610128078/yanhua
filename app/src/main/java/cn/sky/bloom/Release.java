package cn.sky.bloom;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Base64;
import java.util.Locale;
import java.util.Properties;

final class Release {
  static final String REPO = "l610128078/yanhua";
  static final String RAW = "https://raw.githubusercontent.com/" + REPO + "/main/";
  static final String WEB = "https://github.com/" + REPO + "/";
  // DER certificate SHA-256 from the original signed SkyBloom APK, not a private key.
  static final String CERT_SHA256 = "45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211";
  final int code;
  final String name, notes, sha256, signature;

  Release(String data) throws IOException {
    Properties p = new Properties();
    try {
      p.load(new StringReader(data));
      code = Integer.parseInt(p.getProperty("versionCode", "0"));
      name = p.getProperty("versionName", "");
      notes = p.getProperty("notes", "").trim();
      sha256 = p.getProperty("sha256", "").toLowerCase(Locale.ROOT);
      signature = p.getProperty("signature", "");
    } catch (IllegalArgumentException invalid) {
      throw new IOException("Invalid release", invalid);
    }
    if (code <= 0 || !validVersionName(name)
        || notes.isEmpty() || notes.length() > 5000
        || (!sha256.isEmpty() && !sha256.matches("[0-9a-f]{64}"))
        || signature.length() > 1024
        || (!signature.isEmpty() && sha256.isEmpty()))
      throw new IOException("Invalid release");
  }

  // One grammar for the signed manifest and the installer provider filename.
  static boolean validVersionName(String name) {
    return name != null && name.matches("[0-9]{1,6}(\\.[0-9]{1,6}){1,2}(-beta\\.[1-9][0-9]{0,5})?");
  }

  static boolean validApkName(String name) {
    return name != null && name.startsWith("SkyBloom-") && name.endsWith(".apk")
        && validVersionName(name.substring("SkyBloom-".length(), name.length() - ".apk".length()));
  }

  boolean beta() { return name.contains("-beta."); }

  String apk() {
    return "SkyBloom-" + name + ".apk";
  }

  String download(boolean browser) {
    // Retained for old manifest checks and browser fallback; the verified downloader uses routes().
    return (browser ? WEB + "raw/refs/heads/main/" : RAW) + "downloads/" + apk();
  }

  String asset() {
    return WEB + "releases/download/v" + name + "/" + apk();
  }

  boolean newer(long installed) {
    return code > installed;
  }

  // Same generation on the opposite channel is a deliberate replacement,
  // not a downgrade. Never offer an unsigned legacy manifest for a switch.
  boolean switchesChannel(long installed, String installedName) {
    if (code != installed || signature.isEmpty() || !validVersionName(installedName)) return false;
    boolean installedBeta = installedName.contains("-beta.");
    return beta() != installedBeta
        && name.split("-beta\\.", 2)[0].equals(installedName.split("-beta\\.", 2)[0]);
  }

  boolean installable(long installed, String installedName) {
    return newer(installed) || switchesChannel(installed, installedName);
  }

  byte[] signingBytes() {
    // LF-separated, UTF-8 canonical form. Notes contain decoded Properties escapes.
    return ("SkyBloom-update-v1\n" + code + "\n" + name + "\n" + sha256 + "\n" + notes + "\n")
        .getBytes(StandardCharsets.UTF_8);
  }

  boolean authentic(PublicKey key) {
    if (key == null || signature.isEmpty() || sha256.isEmpty()) return false;
    try {
      java.security.Signature verifier = java.security.Signature.getInstance("SHA256withRSA");
      verifier.initVerify(key);
      verifier.update(signingBytes());
      return verifier.verify(Base64.getDecoder().decode(signature));
    } catch (GeneralSecurityException | IllegalArgumentException bad) {
      return false;
    }
  }

  static String hex(byte[] bytes) {
    StringBuilder out = new StringBuilder(bytes.length * 2);
    for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 255));
    return out.toString();
  }

  static String digest(byte[] data) throws GeneralSecurityException {
    return hex(MessageDigest.getInstance("SHA-256").digest(data));
  }
}
