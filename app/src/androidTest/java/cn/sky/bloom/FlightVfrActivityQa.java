package cn.sky.bloom;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import java.io.File;
import java.io.FileOutputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Disposable AOSP guest only. Actual UI and app-created virtual scene gallery clips. */
final class FlightVfrActivityQa {
  private static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
  private static void waitFor(BooleanSupplier ok,long millis,String why){
    long end=SystemClock.uptimeMillis()+millis;
    while(SystemClock.uptimeMillis()<end){if(ok.getAsBoolean())return;SystemClock.sleep(100);}
    throw new AssertionError(why);
  }
  // Diagnostic only: the acceptance conditions, real clock and timeouts stay exactly the same.
  private static String describe(FlightActivity f,long began,String label){
    FlightRecorderState.Snapshot t=f.recordingSnapshot();
    return "P0_ACTUAL_DIAG "+label+" elapsedMs="+(SystemClock.elapsedRealtime()-began)+
      " generation="+t.generation+" phase="+t.phase+" frames="+t.frames+" limit="+t.limitFrames+
      " size="+t.width+"x"+t.height+" starts="+f.successfulRecordingStarts+
      " replays="+f.replayCount+" rendered="+f.renderedFrames+" reason="+t.reason;
  }
  private static void observeUntil(FlightActivity f,long began,String label,BooleanSupplier ok,long maxMillis,Consumer<String> stage){
    long end=SystemClock.uptimeMillis()+maxMillis,last=-1;
    FlightRecorderState.Phase phase=null;
    for(;;){
      long time=SystemClock.uptimeMillis();FlightRecorderState.Snapshot t=f.recordingSnapshot();
      if(t.phase!=phase){phase=t.phase;last=time;stage.accept(describe(f,began,label));}
      else if(time-last>=1000){last=time;android.util.Log.i("SkyBloom",describe(f,began,label));}
      if(ok.getAsBoolean()){stage.accept(describe(f,began,label+": condition reached"));return;}
      if(time>=end)throw new AssertionError(label+" timeout "+describe(f,began,label));
      SystemClock.sleep(100);
    }
  }

  private static boolean ui(Instrumentation i,BooleanSupplier b){
    AtomicReference<Boolean> val=new AtomicReference<>(false);
    i.runOnMainSync(()->val.set(b.getAsBoolean()));return val.get();
  }
  private static View recordView(View v){
    CharSequence d=v.getContentDescription();
    if(d!=null&&d.toString().equals("录制虚拟烟花；长按重播并录制30秒"))return v;
    if(v instanceof ViewGroup){
      ViewGroup g=(ViewGroup)v;
      for(int n=0;n<g.getChildCount();n++){View found=recordView(g.getChildAt(n));if(found!=null)return found;}
    }
    return null;
  }
  private static GLSurfaceView glView(View v){
    if(v instanceof GLSurfaceView)return (GLSurfaceView)v;
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int n=0;n<g.getChildCount();n++){
      GLSurfaceView found=glView(g.getChildAt(n));if(found!=null)return found;}}
    return null;
  }
  private static Set<Long> newRows(Context app,Set<Long> before){
    Set<Long> r=new HashSet<>(FlightRecordingInstrumentation.galleryRows(app));r.removeAll(before);return r;
  }
  private static Uri uri(long n){return ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,n);}
  private static void jpeg(File path,Bitmap bitmap)throws Exception{
    check(bitmap!=null,"missing screenshot/decoded frame");
    try{
      check(bitmap.getWidth()>0&&bitmap.getHeight()>0,"invalid bitmap");
      try(FileOutputStream stream=new FileOutputStream(path)){
        check(bitmap.compress(Bitmap.CompressFormat.JPEG,85,stream),"JPEG compression");
      }
    }finally{bitmap.recycle();}
    check(path.length()>0&&path.length()<8*1024*1024,"bounded screenshot artifact");
  }
  private static final class Witness implements FlightActivity.FrameWitness {
    final long[] worldUs=new long[901],observedNs=new long[901];int n;
    public synchronized void sample(long world,long now){
      check(n<worldUs.length,"witness overflow");worldUs[n]=world;observedNs[n]=now;n++;
    }
  }
  private static void validate(Context app,Uri row,boolean portrait,File output,String label,Witness witness,FlightRecorderState.Snapshot result,Consumer<String> stage)throws Exception{
    int w=portrait?1080:1920,h=portrait?1920:1080;
    try(Cursor c=app.getContentResolver().query(row,new String[]{MediaStore.Video.Media.IS_PENDING,MediaStore.Video.Media.RELATIVE_PATH,
        MediaStore.Video.Media.DISPLAY_NAME,MediaStore.Video.Media.MIME_TYPE,MediaStore.Video.Media.SIZE},null,null,null)){
      check(c!=null&&c.moveToFirst(),"saved row absent");
      check(c.getInt(0)==0,"gallery row still pending");
      check(c.getString(1).equals("Movies/SkyBloom/")||c.getString(1).equals("Movies/SkyBloom"),"unexpected gallery path");
      check(c.getString(2).startsWith("Sky_FPV_")&&"video/mp4".equals(c.getString(3))&&c.getLong(4)>0,"gallery metadata");
    }
    MediaExtractor ex=new MediaExtractor();
    int videoFrames=0,audioSamples=0;long first=-1,last=-1,afirst=-1,alast=-1;
    try{
      ex.setDataSource(app,row,null);
      check(ex.getTrackCount()==2,"expected exactly video and app SFX tracks");
      int video=FlightRecordingInstrumentation.findTrack(ex,"video/");
      int audio=FlightRecordingInstrumentation.findTrack(ex,"audio/");
      MediaFormat vf=ex.getTrackFormat(video),af=ex.getTrackFormat(audio);
      check(vf.getInteger(MediaFormat.KEY_WIDTH)==w&&vf.getInteger(MediaFormat.KEY_HEIGHT)==h,"gallery video dimensions");
      check("audio/mp4a-latm".equals(af.getString(MediaFormat.KEY_MIME))&&af.getInteger(MediaFormat.KEY_SAMPLE_RATE)==Mix.RATE
          &&af.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==2,"gallery AAC format");
      check("video/avc".equals(vf.getString(MediaFormat.KEY_MIME)),"AVC track format");
      check(vf.containsKey(MediaFormat.KEY_DURATION)&&Math.abs(vf.getLong(MediaFormat.KEY_DURATION)-result.durationUs())<=2_000,"video track tail differs from actual endpoint");
      check(af.containsKey(MediaFormat.KEY_DURATION)&&Math.abs(af.getLong(MediaFormat.KEY_DURATION)-result.durationUs())<=150_000,"audio track endpoint");
      ex.selectTrack(video);long maxGap=0,minGap=Long.MAX_VALUE;boolean[] thirds=new boolean[3];
      while(ex.getSampleTime()>=0){
        long t=ex.getSampleTime();if(first<0)first=t;
        check(t>last&&videoFrames<witness.n&&Math.abs(t-witness.worldUs[videoFrames])<=2000,"MP4 PTS differs from actual rendered scene "+videoFrames);
        if(last>=0){maxGap=Math.max(maxGap,t-last);minGap=Math.min(minGap,t-last);}
        check(t>=0&&t<result.durationUs(),"valid media timeline");
        thirds[(int)Math.min(2,t/10_000_000)]=true;videoFrames++;last=t;ex.advance();
      }
      check(result.realtime&&result.atLimit()&&result.durationUs()==30_000_000,"real content deadline");
      check(videoFrames>=3&&videoFrames<=900&&videoFrames==result.frames&&videoFrames==witness.n,"actual vs encoded sample count");
      check(first<=2_000&&last>=27_000_000&&thirds[0]&&thirds[1]&&thirds[2],"real pictures cover replay, not one extended still");
      long observedSpanUs=(witness.observedNs[witness.n-1]-witness.observedNs[0])/1000L;
      check(Math.abs(observedSpanUs-(last-first))<=500_000,"scene did not follow actual monotonic wall span");
      stage.accept("VFR observation "+label+" samples="+videoFrames+" avgFps="+(videoFrames/30.0)+" first/lastUs="+first+"/"+last
          +" min/maxGapUs="+minGap+"/"+maxGap+" videoEndUs="+vf.getLong(MediaFormat.KEY_DURATION)+" audioEndUs="+af.getLong(MediaFormat.KEY_DURATION)+" wallSpanUs="+observedSpanUs);
      ex.unselectTrack(video);ex.selectTrack(audio);ex.seekTo(0,MediaExtractor.SEEK_TO_CLOSEST_SYNC);
      while(ex.getSampleTime()>=0){long t=ex.getSampleTime();if(afirst<0)afirst=t;check(t>alast,"audio PTS");alast=t;audioSamples++;ex.advance();}
      check(audioSamples>0&&afirst>=0&&afirst<=120_000&&Math.abs((alast-afirst)+1024L*1_000_000L/Mix.RATE-30_000_000L)<150_000,"AAC sample timeline");
    }finally{ex.release();}
    MediaMetadataRetriever retriever=new MediaMetadataRetriever();
    long duration;
    try{
      retriever.setDataSource(app,row); String ms=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
      check(ms!=null,"missing MP4 duration");duration=Long.parseLong(ms);check(Math.abs(duration-30000)<=150,"container duration");
      long previousSignature=0;int distinctTransitions=0;
      for(int s:new int[]{2,7,18,28}){
        Bitmap b=retriever.getFrameAtTime(s*1_000_000L,MediaMetadataRetriever.OPTION_CLOSEST);
        check(b!=null&&b.getWidth()==w&&b.getHeight()==h,"actual gallery frame decode "+s);
        int peak=0,low=255;long signature=1;
        for(int y=5;y<h;y+=Math.max(1,h/20))for(int x=5;x<w;x+=Math.max(1,w/20)){
          int p=b.getPixel(x,y),v=Math.max((p>>>16)&255,Math.max((p>>>8)&255,p&255));peak=Math.max(peak,v);low=Math.min(low,v);signature=31*signature+p;}
        check(peak>35&&peak-low>12,"decoded virtual scene blank");
        if(s!=2&&signature!=previousSignature)distinctTransitions++;previousSignature=signature;
        jpeg(new File(output,label+"-decoded-"+s+".jpg"),b);
      }
      check(distinctTransitions>=2,"decoded virtual scene stays frozen");
    }finally{retriever.release();}
    // Framework playback open/advance (muted) plus independently decoded image samples.
    // There is no assertion that a third-party gallery UI or physical handset was tested.
    MediaPlayer player=new MediaPlayer();
    try{
      player.setDataSource(app,row);player.setVolume(0,0);player.prepare();
      check(Math.abs(player.getDuration()-30000)<=150,"framework playback duration");
      check(player.getVideoWidth()==w&&player.getVideoHeight()==h,"framework decoder video dimensions");
      player.start();waitFor(()->player.getCurrentPosition()>=1200,15000,"framework playback did not advance");
      player.pause();
    }finally{player.release();}
    stage.accept("actual Activity gallery "+label+": "+w+"x"+h+" frames="+videoFrames+" durationMs="+duration+
      " AAC samples="+audioSamples+" firstAudioUs="+afirst+" lastAudioUs="+alast+" framework playback advanced; actual UI/decoded screenshots retained");
  }
  private static void clip(Instrumentation i,Context app,boolean portrait,File out,Consumer<String> stage)throws Exception{
    String label=portrait?"portrait":"landscape";Set<Long> rows=FlightRecordingInstrumentation.galleryRows(app);
    Set<String> temp=FlightRecordingInstrumentation.artifacts(app);
    Intent intent=new Intent(app,FlightActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    FlightActivity f=(FlightActivity)i.startActivitySync(intent);
    Uri owned=null;Witness witness=new Witness();f.frameWitness=witness;
    try{
      i.runOnMainSync(()->f.setRequestedOrientation(portrait?ActivityInfo.SCREEN_ORIENTATION_PORTRAIT:ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
      waitFor(()->ui(i,()->{
        GLSurfaceView g=glView(f.findViewById(android.R.id.content));
        return f.hasWindowFocus()&&f.getResources().getConfiguration().orientation==(portrait?Configuration.ORIENTATION_PORTRAIT:Configuration.ORIENTATION_LANDSCAPE)
           &&g!=null&&g.getHeight()>0&&g.getWidth()>0&&(portrait?g.getHeight()>g.getWidth():g.getWidth()>g.getHeight());
      })&&f.renderedFrames>=3&&f.landmarkFrames>0&&f.particleFrames>0,60000,"actual orientation/scene failed");
      long began=SystemClock.elapsedRealtime();
      stage.accept("actual Activity UI long-press "+label+"; realtime observation, not scripted CFR");
      i.runOnMainSync(()->{View v=recordView(f.findViewById(android.R.id.content));check(v!=null&&v.isShown()&&v.isLongClickable()&&v.performLongClick(),"visible Activity long press failed");});
      observeUntil(f,began,label+" encoder prepare",()->f.successfulRecordingStarts>0&&f.replayCount>0&&f.recordingSnapshot().realtime&&f.recordingSnapshot().limitUs==30_000_000L,90000,stage);
      observeUntil(f,began,label+" four elapsed seconds or terminal",()->f.recordingSnapshot().durationUs()>=4_000_000L||!f.recordingSnapshot().busy(),120000,stage);
      check(f.recordingSnapshot().busy()&&f.recordingSnapshot().phase==FlightRecorderState.Phase.RECORDING,"recording failed before screenshot; "+describe(f,began,label));
      check(ui(i,f::hasWindowFocus),"virtual Activity is not active; do not capture");
      jpeg(new File(out,label+"-ui.jpg"),i.getUiAutomation().takeScreenshot());
      observeUntil(f,began,label+" actual finish/save",()->!f.recordingSnapshot().busy(),420000,stage);
      FlightRecorderState.Snapshot s=f.recordingSnapshot();
      check(s.phase==FlightRecorderState.Phase.SAVED&&s.realtime&&s.frames>=2&&s.limitUs==30_000_000&&s.atLimit(),"Activity terminal state "+describe(f,began,label));
      check(s.width==(portrait?1080:1920)&&s.height==(portrait?1920:1080),"Activity snapshot output dimensions");
      waitFor(()->ui(i,()->{View v=recordView(f.findViewById(android.R.id.content));return v instanceof android.widget.TextView&&"录制".contentEquals(((android.widget.TextView)v).getText());}),15000,"Activity did not return to record-idle UI");
      Set<Long> created=newRows(app,rows);
      check(created.size()==1,"expected one actual new gallery row");
      owned=uri(created.iterator().next());
      // No observation can append once the generation is SAVED. Read after the
      // instrumented callback's synchronized publication, not from estimated fps.
      synchronized(witness){check(witness.n==s.frames,"save and source count mismatch");}
      validate(app,owned,portrait,out,label,witness,s,stage);
      FlightSceneRecordingInstrumentation.verifyRealtimeAudio(app,owned,f.copyReplayAudioForTest(30*Mix.RATE),stage);
      // Disposable camera/mic-denied guest only. Preserve exact generated bytes for an
      // independent decode, before removing the owned synthetic gallery row.
      File mp4=new File(out,label+".mp4");
      try(java.io.InputStream in=app.getContentResolver().openInputStream(owned);FileOutputStream dst=new FileOutputStream(mp4)){
        check(in!=null,"no media stream");byte[] buffer=new byte[65536];int count;long bytes=0;
        while((count=in.read(buffer))!=-1){bytes+=count;check(bytes<=64L*1024*1024,"clip exceeds evidence bound");dst.write(buffer,0,count);}
      }
    }finally{
      f.frameWitness=null;i.runOnMainSync(f::finish);
      waitFor(()->ui(i,f::isDestroyed)&&!f.recordingSnapshot().busy(),30000,"Activity close/cleanup failed");
      if(owned!=null)check(app.getContentResolver().delete(owned,null,null)==1,"owned test row cleanup failed");
      // Fresh guest only: remove only additional generated Sky_FPV rows in app's album.
      for(Long n:newRows(app,rows))app.getContentResolver().delete(uri(n),null,null);
      waitFor(()->rows.equals(FlightRecordingInstrumentation.galleryRows(app))&&temp.equals(FlightRecordingInstrumentation.artifacts(app)),20000,"unexpected residual recorder resources");
    }
  }
  static String run(Instrumentation i,Context app,Consumer<String> stage)throws Exception{
    check(Build.FINGERPRINT.contains("generic")&&(Build.HARDWARE.contains("ranchu")||Build.HARDWARE.contains("goldfish")),"refuse outside disposable AOSP emulator");
    check("cn.sky.bloom".equals(app.getPackageName())&&Updates.installed(app).getLongVersionCode()==50,"unexpected APK");
    check(app.checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED
        &&app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED,"camera/mic permissions must stay denied");
    FlightRecordingInstrumentation.irregularFiles(app);
    stage.accept("VFR irregular known-time manual metadata/actual AVC/AAC checks passed, tail gaps 300/600ms");
    File out=new File(app.getFilesDir(),"p0vfr");check(!out.exists()&&out.mkdir(),"fresh evidence directory");
    clip(i,app,false,out,stage);clip(i,app,true,out,stage);
    return "\nSKYBLOOM_FPV_VFR_ACTIVITY_PASS actual long press, landscape and portrait 30s VFR gallery save, real scene times, AVC/AAC endpoints, SFX sync, playback, cleanup. Emulator only; no handset FPS claim.\n";
  }
}
