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
    System.out.println("Update checks passed for " + r.name + "\n" + r.notes);
  }
}
