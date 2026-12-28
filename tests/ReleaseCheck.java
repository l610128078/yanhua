package cn.sky.bloom;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;

class ReleaseCheck {
  static String file(String path) throws Exception {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  public static void main(String[] args) throws Exception {
    Release r = new Release(file("update.properties"));
    String gradle = file("app/build.gradle");
    java.util.regex.Matcher m=java.util.regex.Pattern.compile("versionCode\\s+(\\d+)").matcher(gradle);
    if(!m.find())throw new AssertionError("missing build version");
    int build=Integer.parseInt(m.group(1));
    if (r.beta() || build<r.code || build==r.code&&!gradle.contains("versionName \"" + r.name + "\"")
        || !Files.isRegularFile(Paths.get("downloads", r.apk()))
        || !r.newer(r.code - 1)
        || r.newer(r.code)
        || r.newer(r.code + 1)
        || !r.download(false).endsWith("downloads/" + r.apk())
        || !r.download(true).endsWith("downloads/" + r.apk())) throw new AssertionError();
    if (!r.signature.isEmpty()) {
      java.security.cert.Certificate cert;
      try (java.io.InputStream in = Files.newInputStream(Paths.get("tests/fixtures/skybloom-release-cert.crt"))) {
        cert = java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(in);
      }
      if (!Release.CERT_SHA256.equals(Release.digest(cert.getEncoded()))
          || !r.authentic(cert.getPublicKey())
          || !r.sha256.equals(Release.digest(Files.readAllBytes(Paths.get("downloads", r.apk())))))
        throw new AssertionError("developer-signed manifest or APK mismatched");
    }
    for (String name :
        new String[] {"1/../../a", "12", "2.0?url=x", "2.0#", "https://example.org/a"}) {
      try {
        new Release("versionCode=8\nversionName=" + name + "\nnotes=test");
        throw new AssertionError();
      } catch (java.io.IOException expected) {
      }
    }
    for (String name : new String[]{"1.14.16", "1.14.15-beta.1", "1.14.17-beta.2",
        "1.2", "123456.123456.123456-beta.123456"}) {
      Release fixture = new Release("versionCode=99\nversionName=" + name + "\nnotes=fixture");
      if (!Release.validVersionName(name) || !Release.validApkName(fixture.apk())
          || fixture.beta() != name.contains("-beta.")) throw new AssertionError("Rejected valid APK name: " + name);
    }
    for (String name : new String[]{"1", "1.2.3.4", "1234567.2", "1.2-beta.0", "1.2-beta.01",
        "1.2-beta.1234567", "1.2-beta", "1.2-BETA.1", "1.2-beta.1-extra", "../1.2",
        "1.2/3", "1.2\\3", "1.2%2f3", "1.2?x=1", "1.2#fragment", "1.2 "}) {
      if (Release.validVersionName(name) || Release.validApkName("SkyBloom-" + name + ".apk"))
        throw new AssertionError("Accepted invalid version: " + name);
    }
    for (String file : new String[]{null, "", "SkyBloom-.apk", "partial-SkyBloom-1.2-beta.1.apk",
        "SkyBloom-1.2-beta.1.apk.part", "../SkyBloom-1.2.apk", "SkyBloom-1.2.apk/other",
        "SkyBloom-1.2-beta.1.apK", "SkyBloom-1.2-beta.1.apk\n"}) {
      if (Release.validApkName(file)) throw new AssertionError("Accepted invalid APK filename");
    }
    System.out.println("PASS strict stable and beta installer APK filename validator");
    System.out.println("Update checks passed for " + r.name + "\n" + r.notes);
  }
}
