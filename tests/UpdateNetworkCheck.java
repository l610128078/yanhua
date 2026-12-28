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
    return signed(key,hash,99,"9.9.9");
  }
  static String signed(KeyPair key,String hash,int code,String name)throws Exception {
    String text = unsigned(hash).replace("versionCode=99","versionCode="+code).replace("versionName=9.9.9","versionName="+name);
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
    if (found.code != 99 || attempted.size() != UpdateNetwork.checks().length) throw new AssertionError("manifest fallback");
    if (!attempted.get(1).contains("cdn.jsdelivr.net/gh/") || !attempted.get(2).contains("fastly.jsdelivr.net/gh/"))
      throw new AssertionError("wrong fallback routing");
    String stableOld=signed(key,Release.digest(apk),97,"9.9.7");
    String stableNew=signed(key,Release.digest(apk),100,"9.9.10");
    String betaNew=signed(key,Release.digest(apk),101,"9.9.11-beta.1");
    Release beta=new Release(betaNew);
    if(!beta.beta()||!beta.authentic(key.getPublic())||!beta.apk().equals("SkyBloom-9.9.11-beta.1.apk"))
      throw new AssertionError("beta identity must be signed");
    reject(new Release(betaNew.replace("-beta.1","")).authentic(key.getPublic()),"beta suffix tampering");
    attempted.clear();
    Release stable=UpdateNetwork.check((route,manifest)->{
      attempted.add(route.url);
      String data=route.official?(route.url.contains("api.github.com")?stableNew:stableOld):valid;
      return response(data.getBytes(StandardCharsets.UTF_8),-1);
    },key.getPublic(),97);
    if(stable.code!=100||attempted.stream().anyMatch(u->u.contains("update-beta.properties")))
      throw new AssertionError("stable off: stale official or beta network");
    attempted.clear();
    Release opt=UpdateNetwork.check((route,manifest)->{
      attempted.add(route.url);
      return response((route.beta?betaNew:stableNew).getBytes(StandardCharsets.UTF_8),-1);
    },key.getPublic(),100,true);
    if(!opt.beta()||opt.code!=101||attempted.stream().filter(u->u.contains("update-beta.properties")).count()!=5)
      throw new AssertionError("opt-in beta selection");
    Release optStable=UpdateNetwork.check((route,manifest)->
        response((route.beta?betaNew:stableNew).getBytes(StandardCharsets.UTF_8),-1),
        key.getPublic(),101,true);
    if(optStable.newer(101))throw new AssertionError("equal beta is not a downgrade or update");
    // A signed test manifest intentionally placed on a stable route must never cross channels.
    try {
      UpdateNetwork.check((route,manifest)->response(betaNew.getBytes(StandardCharsets.UTF_8),-1),
          key.getPublic(),100,false);
      throw new AssertionError("beta leak into stable channel");
    } catch(IOException expected) {}
    Release fall=UpdateNetwork.check((route,manifest)->response(stableNew.getBytes(StandardCharsets.UTF_8),-1),
        key.getPublic(),97,true);
    if(fall.beta()||fall.code!=100)throw new AssertionError("wrong-channel stable on beta route");
    String unsignedBeta="versionCode=101\nversionName=9.9.11-beta.1\nnotes=fixture\n";
    Release noUnsigned=UpdateNetwork.check((route,manifest)->
        response((route.beta?unsignedBeta:stableNew).getBytes(StandardCharsets.UTF_8),-1),
        key.getPublic(),101,true);
    if(noUnsigned.beta()||noUnsigned.code!=100)throw new AssertionError("unsigned beta accepted");
    String stableLater=signed(key,Release.digest(apk),102,"9.9.12");
    Release preferStable=UpdateNetwork.check((route,manifest)->response((route.beta?betaNew:stableLater).getBytes(StandardCharsets.UTF_8),-1),
        key.getPublic(),101,true);
    if(preferStable.beta()||preferStable.code!=102)throw new AssertionError("later stable supersedes beta");
    long start=System.nanoTime();
    Release bounded=UpdateNetwork.checkLive((route,manifest)->{
      if(route.url.contains("fastly")&&route.beta)return response(betaNew.getBytes(StandardCharsets.UTF_8),-1);
      if(route.url.contains("api.github.com")&&!route.beta)return response(stableNew.getBytes(StandardCharsets.UTF_8),-1);
      try {Thread.sleep(5000);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}
      throw new IOException("fixture timeout");
    },key.getPublic(),97,true,500);
    long ms=(System.nanoTime()-start)/1_000_000;
    if(!bounded.beta()||bounded.code!=101||ms>2000)throw new AssertionError("bounded parallel route selection: "+ms);
    if(!UpdateNetwork.assets(beta)[1].url.contains("@v9.9.11-beta.1/")||
       !UpdateNetwork.assets(beta)[4].url.contains("/v9.9.11-beta.1/downloads/"))
      throw new AssertionError("beta assets must be immutable tag routes");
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
    System.out.println("PASS signed update channels, default-off isolation, opt-in, stale official and newest trusted CDN, bounded parallel deadline, immutable tags, existing tamper/redirect/download/downgrade checks.");
  }
}
