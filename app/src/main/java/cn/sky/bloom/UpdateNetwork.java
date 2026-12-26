package cn.sky.bloom;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Only the public SkyBloom feed and APK are read; no account tokens or app data are sent. */
final class UpdateNetwork {
  static final long MAX_APK = 64L * 1024 * 1024;
  static final String API = "https://api.github.com/repos/" + Release.REPO + "/contents/update.properties?ref=main";
  static final String[] CDN = {"cdn.jsdelivr.net", "fastly.jsdelivr.net", "gcore.jsdelivr.net"};
  static final String[] ALLOWED_HOSTS = {
    "github.com", "raw.githubusercontent.com", "api.github.com",
    "release-assets.githubusercontent.com", "objects.githubusercontent.com",
    "cdn.jsdelivr.net", "fastly.jsdelivr.net", "gcore.jsdelivr.net"
  };

  static final class Route {
    final String name, url;
    final boolean official;
    Route(String name, String url, boolean official) {
      this.name = name; this.url = url; this.official = official;
    }
  }

  static String cdn(String host, String ref, String path) {
    return "https://" + host + "/gh/" + Release.REPO + "@" + ref + "/" + path;
  }

  static Route[] checks() {
    ArrayList<Route> routes = new ArrayList<>();
    routes.add(new Route("GitHub 官方", Release.RAW + "update.properties", true));
    for (String host : CDN) routes.add(new Route("CDN · " + host, cdn(host, "main", "update.properties"), false));
    routes.add(new Route("GitHub 官方 API", API, true));
    return routes.toArray(new Route[0]);
  }

  static Route[] assets(Release r) {
    ArrayList<Route> routes = new ArrayList<>();
    routes.add(new Route("GitHub 官方", r.asset(), true));
    for (String host : CDN) routes.add(new Route("CDN · " + host, cdn(host, "v" + r.name, "downloads/" + r.apk()), false));
    routes.add(new Route("GitHub 原始文件", Release.RAW + "downloads/" + r.apk(), true));
    return routes.toArray(new Route[0]);
  }

  interface Progress {
    void show(String route, long bytes, long total);
  }

  interface Cancel {
    boolean stopped();
  }

  interface Transport {
    Response open(Route route, boolean manifest) throws IOException;
  }

  static class Response implements Closeable {
    final InputStream in;
    final long length;
    final Runnable cleanup;
    Response(InputStream in, long length, Runnable cleanup) {
      this.in = in; this.length = length; this.cleanup = cleanup;
    }
    @Override public void close() throws IOException {
      try { in.close(); } finally { cleanup.run(); }
    }
  }

  static boolean allowed(URL url) {
    return "https".equalsIgnoreCase(url.getProtocol())
        && Arrays.asList(ALLOWED_HOSTS).contains(url.getHost().toLowerCase(Locale.ROOT))
        && (url.getPort() == -1 || url.getPort() == 443)
        && url.getUserInfo() == null && url.getRef() == null;
  }

  static boolean redirectAllowed(URL from, URL to) {
    if (!allowed(to)) return false;
    // Never follow redirects from official endpoints to third-party CDN, or vice versa.
    boolean officialFrom = !Arrays.asList(CDN).contains(from.getHost().toLowerCase(Locale.ROOT));
    boolean officialTo = !Arrays.asList(CDN).contains(to.getHost().toLowerCase(Locale.ROOT));
    return officialFrom == officialTo;
  }

  static Response openHttp(Route route, boolean manifest) throws IOException {
    URL url = new URL(route.url);
    for (int redirects = 0; redirects <= 4; redirects++) {
      if (!allowed(url)) throw new IOException("Unsupported update address");
      HttpsURLConnection c = (HttpsURLConnection) url.openConnection();
      boolean keep = false;
      try {
        c.setConnectTimeout(5000);
        c.setReadTimeout(manifest ? 6000 : 12000);
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setRequestProperty("User-Agent", "SkyBloom-Android");
        c.setRequestProperty("Accept", url.getHost().equals("api.github.com")
            ? "application/vnd.github.raw+json" : "*/*");
        c.setRequestProperty("Accept-Encoding", "identity");
        int status = c.getResponseCode();
        if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
          String location = c.getHeaderField("Location");
          if (location == null || redirects == 4) throw new IOException("Invalid redirect");
          URL next = new URL(url, location);
          if (!redirectAllowed(url, next)) throw new IOException("Unsupported redirect");
          url = next;
          continue;
        }
        if (status != 200) throw new IOException("HTTP " + status);
        long length = c.getContentLengthLong();
        if (length > (manifest ? 32768 : MAX_APK)) throw new IOException("Too large");
        InputStream in = c.getInputStream();
        keep = true;
        return new Response(in, length, c::disconnect);
      } finally {
        if (!keep) c.disconnect();
      }
    }
    throw new IOException("Redirect limit");
  }

  static Release check(Transport transport, PublicKey key, long installed) throws IOException {
    IOException last = new IOException("No trusted update");
    Release older = null;
    for (Route route : checks()) {
      try (Response response = transport.open(route, true);
          ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
        byte[] block = new byte[2048];
        int n;
        long start = System.nanoTime();
        while ((n = response.in.read(block)) != -1) {
          if (bytes.size() + n > 32768 || expired(start, 15))
            throw new IOException("Update manifest too large or slow");
          bytes.write(block, 0, n);
        }
        Release r = new Release(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
        if (r.authentic(key)) {
          if (route.official || r.newer(installed)) return r;
          if (older == null || r.code > older.code) older = r;
          // Mirrors can cache a branch. Continue checking until an official response or newer
          // signed release is found. Never accept an unsigned newer manifest.
        } else if (route.official && r.signature.isEmpty() && !r.newer(installed)) {
          // Legacy official manifest (1.8.5 or earlier) only supports "no update", not download.
          if (older == null || r.code > older.code) older = r;
        } else {
          throw new IOException("Unverified manifest");
        }
      } catch (IOException | RuntimeException bad) {
        last = new IOException("Update route failed: " + route.name, bad);
      }
    }
    if (older != null) return older;
    throw last;
  }

  static boolean expired(long start, long seconds) {
    return System.nanoTime() - start > seconds * 1_000_000_000L;
  }

  static String download(Transport transport, Release r, PublicKey key, long installed,
      File part, Progress progress, Cancel cancel) throws IOException {
    if (!r.newer(installed) || !r.authentic(key)) throw new IOException("Untrusted update");
    IOException last = new IOException("No route available");
    for (Route route : assets(r)) {
      if (cancel.stopped()) throw new InterruptedIOException("Canceled");
      try {
        progress.show(route.name, 0, -1);
        try (Response response = transport.open(route, false);
            FileOutputStream out = new FileOutputStream(part)) {
          if (response.length > MAX_APK) throw new IOException("APK too large");
          MessageDigest hash = MessageDigest.getInstance("SHA-256");
          byte[] block = new byte[32768];
          long start = System.nanoTime();
          long count = 0, lastUI = 0;
          int n;
          while ((n = response.in.read(block)) != -1) {
            if (cancel.stopped()) throw new InterruptedIOException("Canceled");
            if (expired(start, 120) || count + n > MAX_APK) throw new IOException("APK too large or slow");
            out.write(block, 0, n);
            hash.update(block, 0, n);
            count += n;
            if (System.nanoTime() - lastUI > 200_000_000L) {
              progress.show(route.name, count, response.length);
              lastUI = System.nanoTime();
            }
          }
          if (cancel.stopped()) throw new InterruptedIOException("Canceled");
          if (count == 0 || (response.length >= 0 && count != response.length)
              || !Release.hex(hash.digest()).equals(r.sha256)) throw new IOException("APK checksum mismatch");
          out.getFD().sync();
        }
        return route.name;
      } catch (IOException | GeneralSecurityException | RuntimeException bad) {
        if (part.exists()) part.delete();
        if (cancel.stopped()) throw new InterruptedIOException("Canceled");
        last = new IOException("Download route failed: " + route.name, bad);
      }
    }
    throw last;
  }
}
