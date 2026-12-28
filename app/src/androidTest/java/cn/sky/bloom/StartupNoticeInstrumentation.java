package cn.sky.bloom;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/**
 * Runs the actual Main lifecycle, update check, banner timer and details UI
 * in the target app. Only the transport/trust fixture is substituted; the
 * synthetic signature is generated for this run, never published or trusted
 * by the production reader. No production endpoint, asset or installer.
 */
public final class StartupNoticeInstrumentation extends Instrumentation {
  private volatile Main main;
  private volatile Options options;
  private volatile Probe probe;
  private int checks;
  private Context app;

  static final class Probe implements Updates.Reader {
    final AtomicInteger calls=new AtomicInteger(), manifests=new AtomicInteger(), assets=new AtomicInteger();
    final AtomicInteger completed=new AtomicInteger();
    final CountDownLatch gate;
    final KeyPair key;
    final byte[] signed;
    Probe(boolean blocked) throws Exception {
      gate=new CountDownLatch(blocked?1:0);
      KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA");
      generator.initialize(2048);key=generator.generateKeyPair();
      String sha=Release.digest("fixture only, no APK".getBytes(StandardCharsets.UTF_8));
      String properties="versionCode=35\nversionName=1.14.2\nnotes=仅限隔离验收\nsha256="+sha+"\n";
      Release unsigned=new Release(properties);
      Signature signer=Signature.getInstance("SHA256withRSA");
      signer.initSign(key.getPrivate());signer.update(unsigned.signingBytes());
      signed=(properties+"signature="+Base64.getEncoder().encodeToString(signer.sign())+"\n").getBytes(StandardCharsets.UTF_8);
    }
    @Override public Release read(Context context) throws IOException {
      calls.incrementAndGet();
      try{
        if(!gate.await(90,TimeUnit.SECONDS))throw new IOException("Fixture not released");
        Release r=UpdateNetwork.check((route,isManifest)->{
          if(!isManifest){assets.incrementAndGet();throw new IOException("No APK during notice check");}
          manifests.incrementAndGet();
          return new UpdateNetwork.Response(new ByteArrayInputStream(signed),signed.length,()->{});
        },key.getPublic(),Updates.installed(context).getLongVersionCode());
        completed.incrementAndGet();return r;
      }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}
    }
  }

  @Override public void onCreate(Bundle args){super.onCreate(args);start();}
  @Override public Activity newActivity(ClassLoader loader,String className,Intent intent)
      throws InstantiationException,IllegalAccessException,ClassNotFoundException {
    Activity a=super.newActivity(loader,className,intent);
    if(a instanceof Main){
      Main m=(Main)a;
      // Instance-only seam; the production constructor still uses Updates.read.
      m.startupReader=probe;main=m;
    }else if(a instanceof Options)options=(Options)a;
    return a;
  }

  private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
  private boolean ui(BooleanSupplier condition){
    AtomicReference<Boolean> result=new AtomicReference<>(false);
    AtomicReference<Throwable> failure=new AtomicReference<>();
    runOnMainSync(()->{try{result.set(condition.getAsBoolean());}catch(Throwable e){failure.set(e);}});
    if(failure.get()!=null)throw new AssertionError("UI check failed",failure.get());
    return result.get();
  }
  private void await(BooleanSupplier condition,long timeout,String message){
    long until=SystemClock.uptimeMillis()+timeout;
    while(SystemClock.uptimeMillis()<until){
      if(condition.getAsBoolean())return;
      SystemClock.sleep(40);
    }
    throw new AssertionError(message);
  }
  private boolean focused(Main m){return ui(()->m!=null&&m.resumed&&m.hasWindowFocus());}
  private boolean visible(Main m){return ui(()->m!=null&&m.strip!=null&&m.strip.isShown()&&m.strip.getVisibility()==View.VISIBLE);}
  private boolean textInTree(AccessibilityNodeInfo n,String expected){
    if(n==null)return false;
    try{
      if(n.getText()!=null&&n.getText().toString().contains(expected))return true;
      for(int i=0;i<n.getChildCount();i++)if(textInTree(n.getChild(i),expected))return true;
      return false;
    }finally{n.recycle();}
  }
  private boolean windowText(String text){return textInTree(getUiAutomation().getRootInActiveWindow(),text);}
  private Main launch(Probe p){
    probe=p;main=null;
    Intent intent=new Intent(app,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
    Main m=(Main)startActivitySync(intent);
    await(()->focused(m),20000,"Main did not gain focus");
    return m;
  }
  private void finishMain(Main m){
    runOnMainSync(m::finish);
    await(()->ui(m::isDestroyed),20000,"Main was not destroyed");
    waitForIdleSync();
  }
  private void noDownload(Probe p,String stage){
    require(!Updates.downloading.get(),stage+": downloader started unexpectedly");
    require(p.assets.get()==0,stage+": APK route opened");
    File[] files=UpdateFileProvider.directory(app).listFiles();
    require(files==null||files.length==0,stage+": unexpected APK or partial in cache");
  }
  private void pass(String message){checks++;Bundle status=new Bundle();status.putString("stream","\nPASS "+message+"\n");sendStatus(0,status);}

  @Override public void onStart(){
    Bundle report=new Bundle();
    try{
      app=getTargetContext().getApplicationContext();
      require("cn.sky.bloom".equals(app.getPackageName()),"Expected normal application id, not review APK");
      require(Updates.installed(app).getLongVersionCode()==34,"Expected candidate version 34");
      // Isolate the update flow from the separate first-run show. This is
      // an existing local preference in a disposable emulator install.
      require(app.getSharedPreferences("show",0).edit().putBoolean(Opening.SEEN,true)
          .putBoolean(Opening.REPLAY,false).commit(),"Disable first-run demo for this fixture");
      require(app.getSharedPreferences("updates",0).edit().remove(LaunchNotice.KEY).commit(),"Reset preference");
      Probe first=new Probe(true);
      Main initial=launch(first);
      await(()->first.calls.get()==1,10000,"Default-enabled startup did not read");
      LaunchNotice original=initial.updates;
      runOnMainSync(initial::recreate);
      await(()->main!=null&&main!=initial&&focused(main),25000,"Activity recreation did not complete");
      Main recreated=main;
      require(recreated.updates==original,"Launch state was not retained");
      require(first.calls.get()==1,"Recreation triggered a duplicate check");
      pass("default-on real Activity start and retained in-flight request");
      first.gate.countDown();
      await(()->visible(recreated),25000,"Signed newer fixture did not reach top strip");
      long seen=SystemClock.uptimeMillis();
      SystemClock.sleep(4100);
      require(visible(recreated),"Banner disappeared before five seconds");
      await(()->!visible(recreated),1900,"Banner failed to disappear after five seconds");
      long elapsed=SystemClock.uptimeMillis()-seen;
      require(elapsed>=4100&&elapsed<=6300,"Banner duration out of bounds: "+elapsed);
      require(first.calls.get()==1&&first.manifests.get()==1&&first.completed.get()==1,"Expected single authenticated response");
      noDownload(first,"timeout");
      pass("newer signed response, ~5-second dismissal with no download");
      runOnMainSync(recreated::recreate);
      await(()->main!=null&&main!=recreated&&focused(main),25000,"Second recreation failed");
      Main afterTimeout=main;
      SystemClock.sleep(800);
      require(first.calls.get()==1&&!visible(afterTimeout),"Dismissed notice repeated after recreation");
      pass("no repeated notice after dismissal and recreation");
      finishMain(afterTimeout);

      Probe tapped=new Probe(false);
      Main next=launch(tapped);
      await(()->visible(next),25000,"Fresh launch did not show banner");
      require(tapped.calls.get()==1,"New genuine launch must check once");
      runOnMainSync(()->require(next.strip.getChildAt(1).performClick(),"Update button click failed"));
      await(()->windowText("直接下载"),8000,"Tap did not open update details");
      require(windowText("稍后"),"Update details lack defer action");
      noDownload(tapped,"details only");
      pass("explicit banner click opens details, not download or install");
      sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
      finishMain(next);

      require(app.getSharedPreferences("updates",0).edit().putBoolean(LaunchNotice.KEY,false).commit(),"Disable preference");
      Probe disabled=new Probe(false);
      Main off=launch(disabled);
      SystemClock.sleep(1200);
      require(disabled.calls.get()==0&&!visible(off),"Opt-out triggered a check or banner");
      noDownload(disabled,"opt-out");
      pass("disabled startup requests nothing");
      options=null;
      runOnMainSync(()->off.settings.performClick());
      await(()->options!=null&&ui(()->options.hasWindowFocus()),20000,"Settings did not open");
      Options settings=options;
      runOnMainSync(()->Updates.check(settings,true,disabled));
      await(()->windowText("直接下载"),10000,"Manual check blocked by startup opt-out");
      require(disabled.calls.get()==1&&disabled.manifests.get()==1,"Manual check did not read exactly once");
      noDownload(disabled,"manual check details");
      pass("manual checking still works while startup is disabled");
      sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
      runOnMainSync(settings::finish);
      await(()->focused(off),15000,"Return from settings failed");
      finishMain(off);

      require(app.getSharedPreferences("updates",0).edit().putBoolean(LaunchNotice.KEY,true).commit(),"Enable preference");
      Probe recording=new Probe(true);
      Main rec=launch(recording);
      await(()->recording.calls.get()==1,10000,"Recording fixture did not start");
      await(()->ui(()->rec.shutter.isEnabled()||rec.cameraFailed),20000,"Camera state did not settle");
      // Drive the same UI state transition as Session's recording callback;
      // this test does not claim to capture an actual Camera2 recording.
      runOnMainSync(()->rec.style(true));
      recording.gate.countDown();
      await(()->recording.completed.get()==1,10000,"Recording fixture not delivered");
      SystemClock.sleep(500);
      require(ui(()->rec.recording)&&!visible(rec),"Banner disrupted recording UI");
      runOnMainSync(()->{rec.style(false);rec.showUpdateIfIdle();});
      await(()->visible(rec),20000,"Pending notice did not appear once idle");
      noDownload(recording,"recording and idle transition");
      pass("recording-state suppression and idle retry without automatic download");
      finishMain(rec);
      report.putString("stream","\nSKYBLOOM_STARTUP_INSTRUMENTED_PASS "+checks+"/7\n");
      require(checks==7,"Expected seven independent checks");
      finish(Activity.RESULT_OK,report);
    }catch(Throwable error){
      report.putString("stream","\nSKYBLOOM_STARTUP_INSTRUMENTED_FAIL "+android.util.Log.getStackTraceString(error)+"\n");
      finish(Activity.RESULT_CANCELED,report);
    }
  }
}
