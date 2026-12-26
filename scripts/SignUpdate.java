package cn.sky.bloom;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.cert.Certificate;
import java.util.Arrays;
import java.util.Base64;

/** Offline tool. Key and password are supplied as private local files, never committed. */
public final class SignUpdate {
  public static void main(String[] args) throws Exception {
    if (args.length != 5 && args.length != 6)
      throw new IllegalArgumentException("usage: keystore alias passwordFile unsignedManifest apk [publicCertPem]");
    Path manifest = Paths.get(args[3]);
    String source = Files.readString(manifest, StandardCharsets.UTF_8);
    Release release = new Release(source);
    if (!release.signature.isEmpty() || release.sha256.isEmpty())
      throw new IOException("Expected unsigned manifest with SHA-256");
    if (!Release.digest(Files.readAllBytes(Paths.get(args[4]))).equals(release.sha256))
      throw new IOException("APK checksum does not match manifest");
    char[] password;
    try (BufferedReader br = Files.newBufferedReader(Paths.get(args[2]), StandardCharsets.UTF_8)) {
      password = br.readLine().toCharArray();
    }
    try {
      KeyStore store = KeyStore.getInstance("PKCS12");
      try (InputStream in = Files.newInputStream(Paths.get(args[0]))) { store.load(in, password); }
      Certificate certificate = store.getCertificate(args[1]);
      if (certificate == null || !Release.CERT_SHA256.equals(Release.digest(certificate.getEncoded())))
        throw new GeneralSecurityException("Unexpected release certificate");
      java.security.Signature signer = java.security.Signature.getInstance("SHA256withRSA");
      signer.initSign((PrivateKey) store.getKey(args[1], password));
      signer.update(release.signingBytes());
      String signed = source.stripTrailing() + "\nsignature=" + Base64.getEncoder().encodeToString(signer.sign()) + "\n";
      Release result = new Release(signed);
      if (!result.authentic(certificate.getPublicKey())) throw new GeneralSecurityException("Manifest verification failed");
      Files.writeString(manifest, signed, StandardCharsets.UTF_8);
      if (args.length == 6) {
        String pem = "-----BEGIN CERTIFICATE-----\n"
            + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(certificate.getEncoded())
            + "\n-----END CERTIFICATE-----\n";
        Files.writeString(Paths.get(args[5]), pem, StandardCharsets.US_ASCII);
      }
      System.out.println("Developer-signed manifest verified for " + result.name);
    } finally { Arrays.fill(password, '\0'); }
  }
}
