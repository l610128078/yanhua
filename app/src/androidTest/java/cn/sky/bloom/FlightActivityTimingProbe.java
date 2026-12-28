package cn.sky.bloom;

import android.app.Instrumentation;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** One strict wall-clock Activity replay attempt, diagnostic only. No screenshots/media exported. */
final class FlightActivityTimingProbe {
  private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
  private static void waitFor(BooleanSupplier ok,long millis,String why){
    long end=SystemClock.uptimeMillis()+millis;
    while(SystemClock.uptimeMillis()<end){if(ok.getAsBoolean())return;SystemClock.sleep(100);}
    throw new AssertionError(why);
  }
  private static boolean ui(Instrumentation i,BooleanSupplier b){
    AtomicReference<Boolean> val=new AtomicReference<>(false);
    i.runOnMainSync(()->val.set(b.getAsBoolean()));return val.get();
  }
  private static View recordView(View v){
    CharSequence d=v.getContentDescription();
    if(d!=null&&d.toString().equals("录制虚拟烟花；长按重播并录制30秒"))return v;
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int n=0;n<g.getChildCount();n++){View found=recordView(g.getChildAt(n));if(found!=null)return found;}}
    return null;
  }
  private static GLSurfaceView glView(View v){
    if(v instanceof GLSurfaceView)return (GLSurfaceView)v;
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int n=0;n<g.getChildCount();n++){GLSurfaceView found=glView(g.getChildAt(n));if(found!=null)return found;}}
    return null;
  }
  private static Set<Long> newRows(Context app,Set<Long> before){Set<Long> r=new HashSet<>(FlightRecordingInstrumentation.galleryRows(app));r.removeAll(before);return r;}
  private static Uri uri(long n){return ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,n);}
  private static String snapshot(FlightActivity f){
    FlightRecorderState.Snapshot s=f.recordingSnapshot();
    return "phase="+s.phase+" frames="+s.frames+"/"+s.limitFrames+" output="+s.width+"x"+s.height+" starts="+f.successfulRecordingStarts+" replays="+f.replayCount+" reason="+s.reason;
  }
  private static void verifyUnexpectedSuccess(Context app,Uri row)throws Exception{
    MediaExtractor ex=new MediaExtractor();
    try{ex.setDataSource(app,row,null);int t=FlightRecordingInstrumentation.findTrack(ex,"video/");MediaFormat f=ex.getTrackFormat(t);
      check(f.getInteger(MediaFormat.KEY_WIDTH)==1920&&f.getInteger(MediaFormat.KEY_HEIGHT)==1080,"strict output dimensions");ex.selectTrack(t);
      int n=0;long first=-1,last=-1;while(ex.getSampleTime()>=0){long p=ex.getSampleTime();if(first<0)first=p;check(p>last&&Math.abs(p-first-(long)n*1_000_000/30)<=2000,"strict file PTS");n++;last=p;ex.advance();}
      check(n==900&&Math.abs(last-first+33333-30_000_000)<=2000,"strict 900/30s output");
    }finally{ex.release();}
  }
  static String run(Instrumentation i,Context app,Consumer<String> stage)throws Exception{
    check(Build.FINGERPRINT.contains("generic")&&(Build.HARDWARE.contains("ranchu")||Build.HARDWARE.contains("goldfish")),"disposable emulator only");
    check("cn.sky.bloom".equals(app.getPackageName())&&Updates.installed(app).getLongVersionCode()==50,"exact candidate code50");
    check(app.checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED&&app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED,"no camera/mic");
    int[] options=Options.load(app);check(Quality.level(options)==Quality.STANDARD&&options[6]==2,"same fresh STANDARD quality/volume as actual QA");
    Set<Long> rows=FlightRecordingInstrumentation.galleryRows(app);Set<String> files=FlightRecordingInstrumentation.artifacts(app);
    FlightActivity f=(FlightActivity)i.startActivitySync(new Intent(app,FlightActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    boolean dumped=false;
    try{
      i.runOnMainSync(()->f.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
      waitFor(()->ui(i,()->{
        GLSurfaceView g=glView(f.findViewById(android.R.id.content));
        return f.hasWindowFocus()&&f.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE&&g!=null&&g.getWidth()>g.getHeight()&&g.getHeight()>0;
      })&&f.renderedFrames>=3&&f.landmarkFrames>0&&f.particleFrames>0,60000,"landscape scene ready");
      stage.accept("P0_TIMING_PRIMARY actual STANDARD, volume2, strict 1080p/30fps/900, no synthetic clock or glFinish; no retry");
      P0FrameTiming.arm();
      i.runOnMainSync(()->{View v=recordView(f.findViewById(android.R.id.content));check(v!=null&&v.isShown()&&v.isLongClickable()&&v.performLongClick(),"actual visible long press");});
      waitFor(()->f.successfulRecordingStarts>0||f.recordingSnapshot().phase==FlightRecorderState.Phase.FAILED,90000,"encoder prep timeout");
      stage.accept("P0_TIMING_STATE after prepare "+snapshot(f));
      waitFor(()->!f.recordingSnapshot().busy(),420000,"strict terminal timeout");
      long until=SystemClock.uptimeMillis()+5000;
      while(!P0FrameTiming.finished()&&SystemClock.uptimeMillis()<until)SystemClock.sleep(20);
      P0FrameTiming.finish();P0FrameTiming.dump(stage);dumped=true;
      stage.accept("P0_TIMING_TERMINAL "+snapshot(f));
      FlightRecorderState.Snapshot s=f.recordingSnapshot();
      check(s.phase==FlightRecorderState.Phase.SAVED&&s.frames==900&&s.limitFrames==900&&s.width==1920&&s.height==1080,
          "strict actual Activity timing outcome "+snapshot(f));
      Set<Long> created=newRows(app,rows);check(created.size()==1,"one owned gallery row");verifyUnexpectedSuccess(app,uri(created.iterator().next()));
      return "\nSKYBLOOM_P0_ACTIVITY_TIMING_PASS strict actual landscape 900 frames/30s; diagnostic only.\n";
    }finally{
      if(!dumped){P0FrameTiming.finish();P0FrameTiming.dump(stage);stage.accept("P0_TIMING_TERMINAL "+snapshot(f));}
      i.runOnMainSync(f::finish);
      waitFor(()->ui(i,f::isDestroyed)&&!f.recordingSnapshot().busy(),30000,"Activity cleanup");
      for(Long n:newRows(app,rows))app.getContentResolver().delete(uri(n),null,null);
      waitFor(()->rows.equals(FlightRecordingInstrumentation.galleryRows(app))&&files.equals(FlightRecordingInstrumentation.artifacts(app)),20000,"no owned residual files");
    }
  }
}
