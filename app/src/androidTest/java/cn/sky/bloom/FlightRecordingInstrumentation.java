package cn.sky.bloom;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import static android.opengl.GLES20.*;

/**
 * Standalone, genuine codec/MediaStore file gate for the isolated recorder.
 * Uses an offscreen synthetic virtual scene and deterministic clock (not a
 * physical-device realtime/FPV visual test). Integration owner registers this
 * instrumentation or invokes runSynthetic(Context) from a background test thread.
 */
public final class FlightRecordingInstrumentation extends Instrumentation {
  @Override public void onCreate(Bundle args){super.onCreate(args);start();}
  @Override public void onStart(){
    Bundle out=new Bundle();
    try{out.putString("stream",runSynthetic(getTargetContext()));finish(Activity.RESULT_OK,out);}
    catch(Throwable t){out.putString("stream","\nFPV recorder file test FAILED: "+t.getClass().getSimpleName()+" "+t.getMessage()+"\n");finish(Activity.RESULT_CANCELED,out);}
  }
  private static void check(boolean b,String why){if(!b)throw new AssertionError(why);}

  static final class Gl implements AutoCloseable {
    final EGLDisplay display;
    EGLContext context=EGL14.EGL_NO_CONTEXT;
    EGLSurface surface=EGL14.EGL_NO_SURFACE;
    Gl()throws IOException{
      display=EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
      if(display.equals(EGL14.EGL_NO_DISPLAY)||!EGL14.eglInitialize(display,new int[1],0,new int[1],0))
        throw new IOException("test EGL initialize");
      try{
        int[] attrs={EGL14.EGL_RED_SIZE,8,EGL14.EGL_GREEN_SIZE,8,EGL14.EGL_BLUE_SIZE,8,
          EGL14.EGL_SURFACE_TYPE,EGL14.EGL_WINDOW_BIT|EGL14.EGL_PBUFFER_BIT,
          EGL14.EGL_RENDERABLE_TYPE,EGL14.EGL_OPENGL_ES2_BIT,0x3142,1,EGL14.EGL_NONE};
        EGLConfig[] cfg=new EGLConfig[1];int[] n={0};
        check(EGL14.eglChooseConfig(display,attrs,0,cfg,0,1,n,0)&&n[0]>0,"recordable test EGL config");
        context=EGL14.eglCreateContext(display,cfg[0],EGL14.EGL_NO_CONTEXT,
          new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION,2,EGL14.EGL_NONE},0);
        surface=EGL14.eglCreatePbufferSurface(display,cfg[0],
          new int[]{EGL14.EGL_WIDTH,128,EGL14.EGL_HEIGHT,128,EGL14.EGL_NONE},0);
        check(!context.equals(EGL14.EGL_NO_CONTEXT)&&!surface.equals(EGL14.EGL_NO_SURFACE)&&
          EGL14.eglMakeCurrent(display,surface,surface,context),"recordable test EGL surface");
      }catch(RuntimeException|AssertionError e){close();throw e;}
    }
    @Override public void close(){
      EGL14.eglMakeCurrent(display,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_CONTEXT);
      if(!surface.equals(EGL14.EGL_NO_SURFACE))EGL14.eglDestroySurface(display,surface);
      if(!context.equals(EGL14.EGL_NO_CONTEXT))EGL14.eglDestroyContext(display,context);
      EGL14.eglTerminate(display);
    }
  }
  private static Mix cue(int atSample){
    Mix mix=new Mix();
    short[] pulse=new short[2048];
    for(int i=0;i<pulse.length;i++)pulse[i]=(short)(18000*Math.sin(i*Math.PI*1800/Mix.RATE));
    mix.samples[0]=pulse;
    mix.add(atSample/(float)Mix.RATE,0,.8f,0,1);
    return mix;
  }
  private static void audioSlice()throws Exception{
    Mix source=cue(Mix.RATE);
    source.add(1.10f,0,.5f,0,1);
    source.add(5f,0,.5f,0,1);
    source.first=1;
    Mix result=FlightRecorder.copyAudio(source,Mix.RATE+500,Mix.RATE);
    check(source.first==1&&source.events.size()==3,"live audio cursor preserved");
    check(result.events.size()==2&&result.events.get(0).start==-500&&result.events.get(0).end>0,
      "overlapping SFX retained and future excluded");
    check(result.first==0&&result.events.get(0)!=source.events.get(0),"independent event cursor and hit");
    short[] a=new short[2048];result.render(0,1024,a);
    int max=0;for(short x:a)max=Math.max(max,Math.abs((int)x));
    check(max>1000,"pre-start SFX tail not silenced");
  }
  private static final class Result {
    Uri uri;FlightRecorderState.Snapshot snapshot;String startEvidence;long preparationUs,firstFrameUs;
    Result(FlightRecorderState.Snapshot snap,Uri row){snapshot=snap;uri=row;}
  }
  private static Result record(Context app,boolean portrait,int frames,boolean sound)throws Exception{
    AtomicLong clock=new AtomicLong(1000);CountDownLatch done=new CountDownLatch(1);
    AtomicReference<Result> output=new AtomicReference<>();String evidence;long preparationUs=0,firstFrameUs=0;
    try(Gl gl=new Gl()){
      FlightRecorder recorder=new FlightRecorder(app,(s,row)->{
        if(s.phase==FlightRecorderState.Phase.SAVED||s.phase==FlightRecorderState.Phase.CANCELLED||
          s.phase==FlightRecorderState.Phase.FAILED){output.set(new Result(s,row));done.countDown();}
      },clock::get);
      int sw=portrait?72:128,sh=portrait?128:72;
      int anchor=frames>=900?90:12;
      long prep=SystemClock.elapsedRealtimeNanos();
      long g=recorder.start(sw,sh,sound?cue((int)((long)anchor*Mix.RATE/30)):null,0);
      preparationUs=(SystemClock.elapsedRealtimeNanos()-prep)/1000;
      evidence=recorder.startEvidence();
      check(g>0,"1080p start: "+recorder.snapshot().reason+" "+evidence);
      check(recorder.snapshot().frames==0&&evidence.contains("warm=ok"),"actual pre-ready warmup without encoder frame: "+evidence);
      check(evidence.contains("AVC=")&&evidence.contains("EGLSize="+(portrait?"1080x1920":"1920x1080"))&&
          evidence.contains("FBO=0x8cd5")&&evidence.contains("GL=0x0"),"exact encoder EGL/FBO evidence: "+evidence);
      int[] i={0};
      try{
        for(int frame=0;frame<frames;frame++){
          clock.set(1000+(frame*1_000_000_000L+29)/30);
          long firstStart=frame==0?SystemClock.elapsedRealtimeNanos():0;
          boolean drew=recorder.draw(sw,sh,(w,h,dt)->{
            check(w==(portrait?1080:1920)&&h==(portrait?1920:1080),"scene target size");
            int k=i[0]++;
            check(dt==(k==0?0f:1f/30),"single virtual tick");
            boolean flash=k==anchor||k==anchor+1;
            glClearColor(flash?0.92f:.015f,flash?.10f:.065f,flash?.08f:.25f+(k%30)*.004f,1);
            glClear(GL_COLOR_BUFFER_BIT);
          });
          if(frame==0)firstFrameUs=(SystemClock.elapsedRealtimeNanos()-firstStart)/1000;
          check(drew,"committed frame "+frame+": "+recorder.snapshot().reason);
          check(i[0]==frame+1,"no duplicate scene render");
          // Additional display refresh is a retained-texture preview, not another simulation.
          check(recorder.draw(sw,sh,(w,h,dt)->{throw new AssertionError("second scene render");}),"retained preview");
        }
        check(recorder.snapshot().frames==frames,"all frames committed");recorder.stop();
        check(!recorder.rendering(),"codec surface detached before worker");
        check(done.await(150,TimeUnit.SECONDS),"file save awaiting terminal state");
      }catch(Exception|AssertionError failure){
        if(recorder.rendering())recorder.discard();
        recorder.cancel();
        if(done.getCount()!=0)done.await(20,TimeUnit.SECONDS);
        Result orphan=output.get();
        if(orphan!=null&&orphan.uri!=null)app.getContentResolver().delete(orphan.uri,null,null);
        throw failure;
      }finally{if(recorder.rendering())recorder.discard();if(done.getCount()!=0)recorder.cancel();}
    }
    Result result=output.get();
    check(result!=null&&result.snapshot.phase==FlightRecorderState.Phase.SAVED&&result.uri!=null,
      "file save "+(result==null?"no result":result.snapshot.reason));
    result.startEvidence=evidence;result.preparationUs=preparationUs;result.firstFrameUs=firstFrameUs;
    return result;
  }
  static int findTrack(MediaExtractor ex,String prefix)throws IOException{
    for(int i=0;i<ex.getTrackCount();i++){
      String mime=ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
      if(mime!=null&&mime.startsWith(prefix))return i;
    }
    throw new IOException("missing "+prefix);
  }
  private static void validateVideo(Context app,Result result,boolean portrait,int frames,int anchor)throws Exception{
    Uri row=result.uri;
    try(Cursor c=app.getContentResolver().query(row,new String[]{MediaStore.Video.Media.IS_PENDING,
        MediaStore.Video.Media.RELATIVE_PATH},null,null,null)){
      check(c!=null&&c.moveToFirst()&&c.getInt(0)==0,"published gallery file");
      check("Movies/SkyBloom/".equals(c.getString(1))||"Movies/SkyBloom".equals(c.getString(1)),"gallery folder");
    }
    MediaExtractor ex=new MediaExtractor();
    try{
      ex.setDataSource(app,row,null);check(ex.getTrackCount()==2,"video and AAC only");
      int track=findTrack(ex,"video/");
      MediaFormat f=ex.getTrackFormat(track);
      check(f.getInteger(MediaFormat.KEY_WIDTH)==(portrait?1080:1920)&&
        f.getInteger(MediaFormat.KEY_HEIGHT)==(portrait?1920:1080),"exact 1080p video dimensions");
      ex.selectTrack(track);int n=0;long first=-1,prev=-1;
      while(ex.getSampleTime()>=0){
        long t=ex.getSampleTime();
        if(first<0)first=t;
        check(t>prev&&Math.abs(t-first-(long)n*1_000_000L/30)<=2000,"file frame timestamp "+n);
        prev=t;n++;ex.advance();
      }
      check(n==frames,"actual file number of video samples");
      check(Math.abs(prev-first+33333-(long)frames*1_000_000L/30)<=2000,"file video duration");
    }finally{ex.release();}
    MediaMetadataRetriever md=new MediaMetadataRetriever();
    Bitmap flash=null,dark=null;
    try{
      md.setDataSource(app,row);
      flash=md.getFrameAtTime((anchor+1)*1_000_000L/30,MediaMetadataRetriever.OPTION_CLOSEST);
      dark=md.getFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST);
      check(flash!=null&&dark!=null,"decode actual playback frames");
      int a=flash.getPixel(flash.getWidth()/2,flash.getHeight()/2),b=dark.getPixel(dark.getWidth()/2,dark.getHeight()/2);
      check(((a>>16)&255)>120&&((a>>16)&255)>(a&255)+70,"flash actually encoded");
      check((b&255)>((b>>16)&255)+20,"background actually encoded");
    }finally{if(flash!=null)flash.recycle();if(dark!=null)dark.recycle();md.release();}
  }
  private static void validateAudio(Context app,Uri uri,int frames,int anchor,boolean sound)throws Exception{
    MediaExtractor ex=new MediaExtractor();MediaCodec decoder=null;
    try{
      ex.setDataSource(app,uri,null);
      int track=findTrack(ex,"audio/");
      MediaFormat f=ex.getTrackFormat(track);
      check(f.getInteger(MediaFormat.KEY_SAMPLE_RATE)==Mix.RATE,"AAC sample rate");
      check(f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==2,"stereo AAC");
      ex.selectTrack(track);
      decoder=MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
      decoder.configure(f,null,null,0);decoder.start();
      MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
      boolean fedEos=false,gotEos=false;int peak=0;long onset=-1,pcmFrames=0;
      final long until=SystemClock.elapsedRealtime()+30_000;
      while(!gotEos){
        check(SystemClock.elapsedRealtime()<until,"AAC decode timeout");
        int in=fedEos?-1:decoder.dequeueInputBuffer(5000);
        if(in>=0){
          ByteBuffer buf=decoder.getInputBuffer(in);check(buf!=null,"AAC input");
          buf.clear();int n=ex.readSampleData(buf,0);
          if(n<0){fedEos=true;decoder.queueInputBuffer(in,0,0,(long)frames*1_000_000L/30,MediaCodec.BUFFER_FLAG_END_OF_STREAM);}
          else{decoder.queueInputBuffer(in,0,n,ex.getSampleTime(),0);ex.advance();}
        }
        int id=decoder.dequeueOutputBuffer(info,5000);
        if(id==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
          MediaFormat output=decoder.getOutputFormat();
          if(output.containsKey(MediaFormat.KEY_PCM_ENCODING))
            check(output.getInteger(MediaFormat.KEY_PCM_ENCODING)==android.media.AudioFormat.ENCODING_PCM_16BIT,"PCM16 decode");
          check(output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==2&&output.getInteger(MediaFormat.KEY_SAMPLE_RATE)==Mix.RATE,"PCM layout");
        }else if(id>=0){
          try{
            if(info.size>0){
              ByteBuffer b=decoder.getOutputBuffer(id);check(b!=null,"PCM output");
              b.order(ByteOrder.nativeOrder());b.position(info.offset);b.limit(info.offset+info.size);
              int localFrame=0;
              while(b.remaining()>=4){
                int max=Math.max(Math.abs((int)b.getShort()),Math.abs((int)b.getShort()));
                peak=Math.max(peak,max);
                if(max>1500&&onset<0)onset=info.presentationTimeUs+(long)localFrame*1_000_000L/Mix.RATE;
                localFrame++;
              }
              pcmFrames+=localFrame;
            }
            gotEos=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
          }finally{decoder.releaseOutputBuffer(id,false);}
        }
      }
      check(Math.abs(pcmFrames-(long)frames*Mix.RATE/30)<=3*1024,"AAC duration including codec padding");
      if(sound){
        check(peak>1500&&onset>=0,"actual app SFX track audible");
        check(Math.abs(onset-(long)anchor*1_000_000L/30)<=85_000,"AAC/video flash cue synchronization");
      }else check(peak<200&&onset==-1,"muted AAC contains no sound");
    }finally{
      if(decoder!=null){try{decoder.stop();}catch(RuntimeException ignored){}decoder.release();}
      ex.release();
    }
  }
  static Set<String> artifacts(Context app){
    Set<String> names=new HashSet<>();
    File[] files=app.getCacheDir().listFiles();
    if(files!=null)for(File f:files)if(f.getName().startsWith("fpv-video-")||f.getName().startsWith("fpv-sfx-"))
      names.add(f.getName());
    return names;
  }
  static Set<Long> galleryRows(Context app){
    Set<Long> ids=new HashSet<>();
    try(Cursor c=app.getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        new String[]{MediaStore.Video.Media._ID},MediaStore.Video.Media.DISPLAY_NAME+" LIKE ? AND "+
        MediaStore.Video.Media.RELATIVE_PATH+" IN (?,?)",new String[]{"Sky_FPV_%","Movies/SkyBloom/","Movies/SkyBloom"},null)){
      check(c!=null,"gallery rows query");while(c.moveToNext())ids.add(c.getLong(0));
    }
    return ids;
  }
  private static void abortTests(Context app)throws Exception{
    Set<String> before=artifacts(app);Set<Long> rows=galleryRows(app);
    AtomicLong clock=new AtomicLong(9);
    try(Gl gl=new Gl()){
      FlightRecorder rec=new FlightRecorder(app,null,clock::get);
      check(rec.start(128,72,null,0)>0,"cancel start; phase="+rec.snapshot().phase+" reason="+rec.snapshot().reason+" evidence="+rec.startEvidence());
      check(rec.draw(128,72,(w,h,dt)->{glClearColor(.1f,.2f,.3f,1);glClear(GL_COLOR_BUFFER_BIT);}),"cancel first frame");
      rec.cancel();rec.discard();
      check(!rec.rendering()&&rec.snapshot().phase==FlightRecorderState.Phase.CANCELLED,"cancel terminal");
      check(rec.start(72,128,null,0)>0,"surface test start; phase="+rec.snapshot().phase+" reason="+rec.snapshot().reason+" evidence="+rec.startEvidence());
      rec.surfaceLost();
      check(!rec.rendering()&&rec.snapshot().phase==FlightRecorderState.Phase.FAILED,"loss terminal");
      check(rec.start(72,128,null,0)>0,"failure test start; phase="+rec.snapshot().phase+" reason="+rec.snapshot().reason+" evidence="+rec.startEvidence());
      check(!rec.draw(72,128,(w,h,dt)->{throw new IOException("synthetic render failure");}),"failure draw rejected");
      check(!rec.rendering()&&rec.snapshot().phase==FlightRecorderState.Phase.FAILED,"failure releases resources");
    }
    check(before.equals(artifacts(app)),"no staged temporary files after cancellation/failure");
    check(rows.equals(galleryRows(app)),"no gallery row inserted on cancellation/failure");
  }
  /** Cancel or fail at the exact pending-row commit boundary, not before gallery insert. */
  private static void pendingRollback(Context app,boolean injectedFailure)throws Exception{
    Set<String> before=artifacts(app);Set<Long> oldRows=galleryRows(app);
    AtomicLong clock=new AtomicLong(109);
    AtomicReference<FlightRecorder> owner=new AtomicReference<>();
    AtomicReference<Uri> pending=new AtomicReference<>();
    AtomicBoolean sawPending=new AtomicBoolean(false);
    AtomicReference<Result> outcome=new AtomicReference<>();
    CountDownLatch done=new CountDownLatch(1);
    try(Gl gl=new Gl()){
      FlightRecorder recorder=new FlightRecorder(app,(snapshot,row)->{
        if(snapshot.phase==FlightRecorderState.Phase.SAVED||snapshot.phase==FlightRecorderState.Phase.CANCELLED||
            snapshot.phase==FlightRecorderState.Phase.FAILED){
          outcome.set(new Result(snapshot,row));done.countDown();
        }
      },clock::get,(row,generation)->{
        pending.set(row);
        try(Cursor c=app.getContentResolver().query(row,new String[]{MediaStore.Video.Media.IS_PENDING},null,null,null)){
          if(c==null||!c.moveToFirst()||c.getInt(0)!=1)throw new IllegalStateException("pending row not observable");
          sawPending.set(true);
        }
        if(injectedFailure)throw new IllegalStateException("synthetic gallery copy failure after pending insert");
        owner.get().cancel(); // Real cancellation token, worker must remove this exact owned row.
      });
      owner.set(recorder);
      try{
        check(recorder.start(72,128,null,0)>0,"pending rollback start");
        for(int i=0;i<15;i++){
          clock.set(109+(i*1_000_000_000L+29)/30);
          check(recorder.draw(72,128,(w,h,dt)->{
            glClearColor(.02f,.08f,.1f,1);glClear(GL_COLOR_BUFFER_BIT);
          }),"pending rollback frame");
        }
        recorder.stop();
        check(done.await(150,TimeUnit.SECONDS),"pending rollback timeout");
      }catch(Exception|AssertionError failure){
        if(recorder.rendering())recorder.discard();
        recorder.cancel();
        if(done.getCount()!=0)done.await(20,TimeUnit.SECONDS);
        Result orphan=outcome.get();
        if(orphan!=null&&orphan.uri!=null)app.getContentResolver().delete(orphan.uri,null,null);
        throw failure;
      }finally{
        if(recorder.rendering())recorder.discard();
        if(done.getCount()!=0)recorder.cancel();
      }
    }
    Uri exact=pending.get();Result result=outcome.get();
    check(exact!=null&&sawPending.get(),"verified MediaStore row was pending before fault/cancel");
    try{
      check(result!=null&&result.uri==null,"pending row must never publish");
      check(result.snapshot.phase==(injectedFailure?FlightRecorderState.Phase.FAILED:FlightRecorderState.Phase.CANCELLED),
        "terminal pending rollback state "+result.snapshot.reason);
      try(Cursor c=app.getContentResolver().query(exact,new String[]{MediaStore.Video.Media._ID},null,null,null)){
        check(c!=null&&!c.moveToFirst(),"exact pending row deleted");
      }
      check(before.equals(artifacts(app))&&oldRows.equals(galleryRows(app)),"no pending rows or staged files after rollback");
    }finally{
      // A failing test may clean only its own verified insert, never any pre-existing media.
      if(result!=null&&result.uri!=null)app.getContentResolver().delete(result.uri,null,null);
      try(Cursor c=app.getContentResolver().query(exact,new String[]{MediaStore.Video.Media._ID},null,null,null)){
        if(c!=null&&c.moveToFirst())app.getContentResolver().delete(exact,null,null);
      }
    }
  }
  private static void startDiagnostic(Context app){
    Set<String> before=artifacts(app);
    Set<Long> rows=galleryRows(app);
    check(EGL14.EGL_NO_CONTEXT.equals(EGL14.eglGetCurrentContext()),"fixture has no current GL context");
    FlightRecorder rec=new FlightRecorder(app,null,()->0L);
    check(rec.start(128,72,null,0)==0&&!rec.rendering(),"invalid start fails without frames");
    FlightRecorderState.Snapshot snap=rec.snapshot();
    check(snap.phase==FlightRecorderState.Phase.FAILED&&
      snap.reason.matches("无法准备 1080p 录像 \\[EGL_CURRENT:0x[0-9a-f]{1,8}\\]"),
      "bounded EGL failure stage: "+snap.reason);
    check(before.equals(artifacts(app))&&rows.equals(galleryRows(app)),"failed GL preflight leaves no staged files");
  }
  static String runSynthetic(Context app)throws Exception{
    check(android.os.Looper.myLooper()!=android.os.Looper.getMainLooper(),"run off main thread");
    Set<String> before=artifacts(app);Set<Long> rows=galleryRows(app);startDiagnostic(app);audioSlice();
    StringBuilder evidence=new StringBuilder();
    for(boolean portrait:new boolean[]{false,true}){
      Result result=record(app,portrait,900,true);
      try{validateVideo(app,result,portrait,900,90);validateAudio(app,result.uri,900,90,true);
        evidence.append("SKYBLOOM_FPV_RECORDER_CODEC_EGL ").append(result.startEvidence).append("\n");
        evidence.append("SKYBLOOM_FPV_FIRST_FRAME_WALL_US ").append(portrait?"portrait":"landscape").append(" preparation=").append(result.preparationUs).append(" firstRealDraw=").append(result.firstFrameUs).append(" scripted recorder clock; NOT realtime FPS\n");}
      finally{app.getContentResolver().delete(result.uri,null,null);}
    }
    Result muted=record(app,true,30,false);
    try{validateVideo(app,muted,true,30,12);validateAudio(app,muted.uri,30,12,false);}
    finally{app.getContentResolver().delete(muted.uri,null,null);}
    abortTests(app);
    pendingRollback(app,false);
    pendingRollback(app,true);
    check(before.equals(artifacts(app))&&rows.equals(galleryRows(app)),"only synthetic files, cleaned after gate");
    return "\n"+evidence+"SKYBLOOM_FPV_RECORDER_SYNTHETIC_FILES_PASS 1920x1080+1080x1920 900 frames each / 30s; actual file decode, AAC sync, muted track, cancellation and MediaStore cleanup including both cancel and failure after an actual pending-row insert. NOT real FPV view or handset FPS.\n";
  }
}
