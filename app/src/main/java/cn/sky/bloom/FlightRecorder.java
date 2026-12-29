package cn.sky.bloom;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLSurfaceView;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.Surface;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import javax.microedition.khronos.egl.EGL10;
import static android.opengl.GLES20.*;
import static cn.sky.bloom.FlightRecorderState.StartStage.*;

/**
 * Virtual scene only. The host must call start/draw/stop/surfaceLost on its GL thread.
 * Scene.render() advances the same virtual world once (zero dt for frame zero),
 * renders to the currently bound FBO at the given aspect, and commits preview SFX.
 * It must not draw Android controls or issue EGL swaps. Between recording ticks
 * only the retained texture is previewed; the host must not also step the world.
 * No camera, external audio, real-flight interface, microphone, or imported music.
 */
final class FlightRecorder {
  interface Scene { void render(int width,int height,float dtSeconds) throws Exception; }
  /** Absolute media timestamp of this real observation, not an inferred frame-index clock. */
  interface TimedScene { void render(int width,int height,long sampleUs) throws Exception; }
  interface Listener { void changed(FlightRecorderState.Snapshot status,Uri galleryVideo); }
  interface Clock { long nowNs(); }
  /** Package-private deterministic test seam. Production uses a no-op. */
  interface PendingRowObserver { void inserted(Uri row,long generation); }
  private static final class CleanupFailure extends IOException {
    CleanupFailure(String what,Throwable cause){super(what,cause);}
  }
  private static final class StartFailure extends IOException {
    final FlightRecorderState.StartStage stage; final int code;
    StartFailure(FlightRecorderState.StartStage stage,int code,Throwable cause){
      super(stage.name(),cause);this.stage=stage;this.code=code;
    }
    String diagnostic(){return FlightRecorderState.startFailure(stage,code);}
  }
  private static int startCode(Throwable failure){
    if(failure instanceof MediaCodec.CodecException)return ((MediaCodec.CodecException)failure).getErrorCode();
    if(failure instanceof IllegalArgumentException)return 1;
    if(failure instanceof IllegalStateException)return 2;
    if(failure instanceof IOException)return 3;
    if(failure instanceof SecurityException)return 4;
    return 5;
  }
  private static StartFailure at(FlightRecorderState.StartStage stage,Throwable failure){
    if(failure instanceof StartFailure)return (StartFailure)failure;
    return new StartFailure(stage,startCode(failure),failure);
  }
  private static StartFailure diagnostic(Throwable cause,FlightRecorderState.StartStage fallback){
    for(int i=0;cause!=null&&i<4;i++,cause=cause.getCause())
      if(cause instanceof StartFailure)return (StartFailure)cause;
    return new StartFailure(fallback,0,null);
  }
  private static StartFailure eglFailure(FlightRecorderState.StartStage stage){
    return new StartFailure(stage,EGL14.eglGetError(),null);
  }
  private static StartFailure glFailure(FlightRecorderState.StartStage stage,int code){
    return new StartFailure(stage,code,null);
  }
  private static final int RECORDABLE_ANDROID=0x3142;
  private static final long STALL_NS=8_000_000_000L, MAX_AUDIO_ENCODE_NS=120_000_000_000L;
  private static final int BIT_RATE=8_500_000, MAX_SAMPLE=16*1024*1024;
  private final Context context;
  private final Handler ui=new Handler(Looper.getMainLooper());
  private final Listener listener;
  private final Clock clock;
  private final PendingRowObserver pendingObserver;
  private final FlightRecorderState state=new FlightRecorderState();
  private Active active;
  private final StringBuilder startEvidence=new StringBuilder(400);
  // Non-GL finalization exclusively owns the detached video while this is true.
  private boolean finalizing;

  FlightRecorder(Context context,Listener listener){this(context,listener,SystemClock::elapsedRealtimeNanos);}
  FlightRecorder(Context context,Listener listener,Clock clock){this(context,listener,clock,(row,generation)->{});}
  FlightRecorder(Context context,Listener listener,Clock clock,PendingRowObserver observer){
    this.context=context.getApplicationContext();this.listener=listener;this.clock=clock;
    this.pendingObserver=observer==null?(row,generation)->{}:observer;
  }
  FlightRecorderState.Snapshot snapshot(){return state.snapshot();}
  // Called only inside the synchronous real source callback. This reads the existing
  // proposal (not a new time sample, estimate, conversion or encoder submission).
  synchronized long proposedRealtimePtsNs(long generation){return state.proposedPtsNs(generation);}
  synchronized boolean rendering(){return active!=null;}
  synchronized String startEvidence(){return startEvidence.toString();}
  private static void evidence(StringBuilder out,String field){
    if(out.length()+field.length()+1<=640){if(out.length()>0)out.append(' ');out.append(field);}
  }
  private static String safeCodecName(String name){
    return name!=null&&name.length()<=96&&name.matches("[A-Za-z0-9_.-]+")?name:"unavailable";
  }
  private void notice(Uri uri){
    notice(state.snapshot(),uri);
  }
  private void notice(FlightRecorderState.Snapshot snap,Uri uri){
    if(listener!=null)ui.post(()->listener.changed(snap,uri));
  }

  /** Set before GLSurfaceView.setRenderer. A non-recordable fallback keeps preview usable. */
  static GLSurfaceView.EGLConfigChooser configChooser(){
    return (egl,display)->{
      final int renderable=0x3040,es2=4,window=0x0004;
      int[][] candidates={
        {EGL10.EGL_RED_SIZE,8,EGL10.EGL_GREEN_SIZE,8,EGL10.EGL_BLUE_SIZE,8,EGL10.EGL_ALPHA_SIZE,8,
          EGL10.EGL_SURFACE_TYPE,window,renderable,es2,RECORDABLE_ANDROID,1,EGL10.EGL_NONE},
        {EGL10.EGL_RED_SIZE,8,EGL10.EGL_GREEN_SIZE,8,EGL10.EGL_BLUE_SIZE,8,
          EGL10.EGL_SURFACE_TYPE,window,renderable,es2,RECORDABLE_ANDROID,1,EGL10.EGL_NONE},
        {EGL10.EGL_RED_SIZE,8,EGL10.EGL_GREEN_SIZE,8,EGL10.EGL_BLUE_SIZE,8,
          EGL10.EGL_SURFACE_TYPE,window,renderable,es2,EGL10.EGL_NONE},
        {EGL10.EGL_RED_SIZE,5,EGL10.EGL_GREEN_SIZE,6,EGL10.EGL_BLUE_SIZE,5,
          EGL10.EGL_SURFACE_TYPE,window,renderable,es2,EGL10.EGL_NONE}
      };
      for(int[] attrs:candidates){
        int[] count=new int[1];
        if(!egl.eglChooseConfig(display,attrs,null,0,count)||count[0]<=0)continue;
        javax.microedition.khronos.egl.EGLConfig[] cfg=new javax.microedition.khronos.egl.EGLConfig[1];
        if(egl.eglChooseConfig(display,attrs,cfg,1,count)&&count[0]>0&&cfg[0]!=null)return cfg[0];
      }
      throw new IllegalArgumentException("No GLES2 preview configuration");
    };
  }

  /**
   * Start only with a current GL context. audioSeconds is the elapsed sample
   * timeline of previewSound at the current world time (worldTime-audioOffset).
   * The host must retain that Sound and its selection until stop, or cancel when
   * changing it; null means a deliberately muted preview and silent AAC.
   */
  synchronized long start(int displayWidth,int displayHeight,Mix previewSound,float audioSeconds){
    return start(displayWidth,displayHeight,previewSound,audioSeconds,FlightRecorderState.MAX_FRAMES);
  }
  synchronized long start(int displayWidth,int displayHeight,Mix previewSound,float audioSeconds,int limitFrames){
    return startInternal(displayWidth,displayHeight,previewSound,audioSeconds,limitFrames,false);
  }
  synchronized long startRealtime(int width,int height,Mix sound,float audioSeconds,int seconds){
    if(seconds<1||seconds>180)return 0;
    return startInternal(width,height,sound,audioSeconds,seconds*FlightRecorderState.FPS,true);
  }
  private long startInternal(int displayWidth,int displayHeight,Mix previewSound,float audioSeconds,int limitFrames,boolean realtime){
    if(active!=null||finalizing)return 0;
    long token=state.start(displayWidth,displayHeight,limitFrames,realtime);
    if(token==0)return 0;
    startEvidence.setLength(0);
    notice(null);
    Video video=null;Target target=null;
    FlightRecorderState.StartStage stage=AUDIO_CLOCK;
    try{
      if(previewSound!=null&&(!Float.isFinite(audioSeconds)||audioSeconds<0||
          (double)audioSeconds*Mix.RATE>Integer.MAX_VALUE-Mix.RATE*181L))
        throw new StartFailure(AUDIO_CLOCK,1,null);
      int audioOrigin=previewSound==null?0:Math.round(audioSeconds*Mix.RATE);
      FlightRecorderState.Snapshot snap=state.snapshot();
      stage=EGL_CURRENT;
      if(EGL14.EGL_NO_DISPLAY.equals(EGL14.eglGetCurrentDisplay())||
          EGL14.EGL_NO_CONTEXT.equals(EGL14.eglGetCurrentContext())||
          EGL14.EGL_NO_SURFACE.equals(EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW)))
        throw eglFailure(EGL_CURRENT);
      stage=CACHE_FILE;video=new Video(context,snap.width,snap.height,startEvidence);
      stage=EGL_CURRENT;target=new Target(video.surface,snap.width,snap.height,startEvidence);
      stage=STATE_READY;
      active=new Active(token,video,target,previewSound,audioOrigin);
      if(!state.ready(token,clock.nowNs()))throw new StartFailure(STATE_READY,1,null);
      notice(null);
      return token;
    }catch(Exception failure){
      // A failed constructor may already have attempted cleanup before the
      // resource became visible to its caller. Carry that failure out explicitly.
      boolean clean=!(failure instanceof CleanupFailure);
      clean=closeTarget(target)&&clean;
      if(video!=null)clean=video.discard()&&clean;
      active=null;String why=diagnostic(failure,stage).diagnostic();
      android.util.Log.w("SkyFlightRecorder",why+" "+startEvidence); // fixed stage + numeric code, no vendor message or path
      state.fail(token,why);
      if(!clean)state.cleanupFailed(token);
      notice(null);
      return 0;
    }
  }

  /** True when the recorder drew the preview; false permits normal host rendering. */
  synchronized boolean draw(int screenWidth,int screenHeight,Scene scene){
    return drawInternal(screenWidth,screenHeight,scene,null);
  }
  synchronized boolean drawRealtime(int screenWidth,int screenHeight,TimedScene scene){
    return drawInternal(screenWidth,screenHeight,null,scene);
  }
  private boolean drawInternal(int screenWidth,int screenHeight,Scene scene,TimedScene real){
    Active a=active;
    if(a==null)return false;
    if(!state.is(a.token,FlightRecorderState.Phase.RECORDING)){
      abortActive(a);return false;
    }
    boolean painted=false;
    try{
      boolean realtime=state.snapshot().realtime;
      if(screenWidth<=0||screenHeight<=0||(realtime?real==null:scene==null))throw new IOException("invalid render target");
      int due=state.due(a.token,clock.nowNs());
      if(due<0){abortActive(a);return false;}
      for(int i=0;i<due;i++){
        if(!state.is(a.token,FlightRecorderState.Phase.RECORDING)){abortActive(a);return false;}
        int frame=state.snapshot().frames;
        long ptsNs=realtime?state.proposedPtsNs(a.token):FlightRecorderState.presentationNs(frame);
        a.target.draw(scene,real,frame==0?0f:1f/FlightRecorderState.FPS,ptsNs/1000L);
        a.target.submit(1_000_000_000L+ptsNs);
        a.video.submitted(ptsNs/1000L);
        if(!state.submitted(a.token,frame)){abortActive(a);return false;}
        a.video.drain(false,()->!state.is(a.token,FlightRecorderState.Phase.RECORDING));
        a.hasFrame=true;
      }
      if(a.hasFrame){a.target.preview(screenWidth,screenHeight);painted=true;}
      FlightRecorderState.Snapshot snap=state.snapshot();
      if(snap.atLimit())stop();
      return painted;
    }catch(Exception|AssertionError failure){
      state.fail(a.token,"录像画面或编码未能继续，已停止");
      abortActive(a);return false;
    }
  }

  /** Explicit stop saves only committed frames. A stop before frame zero produces no file. */
  synchronized void stop(){
    Active a=active;
    if(a==null)return;
    if(!state.requestStop(a.token,clock.nowNs())||!state.is(a.token,FlightRecorderState.Phase.STOPPING)){
      abortActive(a);return;
    }
    // No encoder surface may remain current when codec ownership moves to the worker.
    if(!closeTarget(a.target)){
      state.fail(a.token,"录像表面已中断");abortActive(a);return;
    }
    active=null;
    final Mix audio;
    final FlightRecorderState.Snapshot snap=state.snapshot();
    try{
      audio=copyAudio(a.preview,a.audioOrigin,snap.audioSamples(Mix.RATE));
    }catch(Exception failure){
      state.fail(a.token,"烟花音效无法导出");
      if(!a.video.discard())state.cleanupFailed(a.token);
      notice(null);return;
    }
    if(!state.saving(a.token)){
      if(!a.video.discard())state.cleanupFailed(a.token);
      notice(null);return;
    }
    finalizing=true;notice(null);
    try{new Thread(()->finish(a,snap,audio),"SkyFlightSave").start();}
    catch(RuntimeException failure){
      finalizing=false;state.fail(a.token,"无法启动保存");
      if(!a.video.discard())state.cleanupFailed(a.token);
      notice(null);
    }
  }

  /** UI-safe cancellation request. Host queues discard() before pausing its GL thread. */
  void cancel(){state.cancel(state.snapshot().generation);}
  /** GL thread: cancellation is not a save, even if some frames were committed. */
  synchronized void discard(){
    Active a=active;
    if(a!=null){state.cancel(a.token);abortActive(a);}
    else state.cancel(state.snapshot().generation);
  }
  /** GL thread before GLSurfaceView.onPause; also safe to reconcile a lost old context. */
  synchronized void surfaceLost(){
    Active a=active;
    if(a!=null){state.fail(a.token,"录制画面已中断");abortActive(a);}
    // An already detached, explicitly stopped clip may finish saving off-thread.
  }
  private void abortActive(Active a){
    if(active==a)active=null;
    boolean clean=closeTarget(a.target);
    clean=a.video.discard()&&clean;
    if(!clean)state.cleanupFailed(a.token);
    notice(null);
  }
  private static boolean closeTarget(Target target){
    if(target==null)return true;
    try{return target.close();}catch(RuntimeException denied){return false;}
  }
  private static boolean delete(File file){
    if(file==null)return true;
    try{return !file.exists()||file.delete()||!file.exists();}
    catch(RuntimeException denied){return false;}
  }
  private static final class Active {
    final long token;final Video video;final Target target;final Mix preview;final int audioOrigin;
    boolean hasFrame;
    Active(long token,Video video,Target target,Mix preview,int origin){
      this.token=token;this.video=video;this.target=target;this.preview=preview;audioOrigin=origin;
    }
  }

  /** Clone only scheduled app SFX overlapping the clip; leave live audio cursor untouched.
   * Sample arrays are read-only after Sound construction. Copy each Hit, including tail and delays.
   */
  static Mix copyAudio(Mix source,int origin,int sampleCount)throws IOException{
    if(origin<0||sampleCount<0||origin>Integer.MAX_VALUE-sampleCount)throw new IOException("audio range");
    Mix dst=new Mix();
    if(source==null||sampleCount==0)return dst;
    long end=(long)origin+sampleCount;
    synchronized(source){
      dst.recorded=source.recorded;
      System.arraycopy(source.samples,0,dst.samples,0,dst.samples.length);
      for(Mix.Hit hit:source.events){
        if(hit.end<=origin||hit.start>=end)continue;
        if(hit.id<0||hit.id>=dst.samples.length||dst.samples[hit.id]==null||hit.start>hit.end||
            hit.leftDelay<0||hit.rightDelay<0||!Float.isFinite(hit.speed)||hit.speed<=0||
            !Float.isFinite(hit.left)||!Float.isFinite(hit.right))
          throw new IOException("invalid SFX event");
        Mix.Hit h=new Mix.Hit();
        h.start=hit.start-origin;h.end=hit.end-origin;h.id=hit.id;
        h.leftDelay=hit.leftDelay;h.rightDelay=hit.rightDelay;
        h.speed=hit.speed;h.left=hit.left;h.right=hit.right;
        dst.events.add(h);
      }
    }
    dst.first=0;
    return dst;
  }

  private interface Cancel { boolean cancelled(); }
  private static void ensure(Cancel cancel)throws IOException{if(cancel.cancelled())throw new IOException("cancelled");}

  private void finish(Active a,FlightRecorderState.Snapshot snap,Mix audio){
    Uri uri=null;File audioFile=null;
    Cancel cancelled=()->!state.is(a.token,FlightRecorderState.Phase.SAVING);
    try{
      ensure(cancelled);
      a.video.finish(snap.frames,cancelled);
      ensure(cancelled);
      audioFile=File.createTempFile("fpv-sfx-",".mp4",context.getCacheDir());
      encodeAudio(audio,audioFile,snap.audioSamples(Mix.RATE),cancelled);
      // Publish only the exact row from this task and only after mux validation.
      uri=saveToGallery(a.video.file,audioFile,snap,cancelled);
    }catch(Exception failure){
      state.fail(a.token,"导出或相册保存失败");
      if(failure instanceof CleanupFailure)state.cleanupFailed(a.token);
    }finally{
      boolean clean=delete(audioFile);
      clean=a.video.discard()&&clean;
      synchronized(this){
        if(!clean)state.cleanupFailed(a.token);
        FlightRecorderState.Snapshot result=state.snapshot();
        finalizing=false;
        // The snapshot is captured before a new generation can begin.
        notice(result,uri);
      }
    }
  }

  private static boolean safeStop(MediaMuxer m){
    if(m==null)return true;
    try{m.stop();return true;}catch(RuntimeException denied){return false;}
  }
  private static boolean safeRelease(MediaMuxer m){
    if(m==null)return true;
    try{m.release();return true;}catch(RuntimeException denied){return false;}
  }
  private static boolean safeRelease(MediaCodec c,boolean running){
    if(c==null)return true;
    boolean good=true;
    if(running)try{c.stop();}catch(RuntimeException denied){good=false;}
    // Always attempt release even if stop failed, and never silently drop a release failure.
    try{c.release();}catch(RuntimeException denied){good=false;}
    return good;
  }
  private static boolean safeRelease(Surface s){
    if(s==null)return true;
    try{s.release();return true;}catch(RuntimeException denied){return false;}
  }

  /** Isolated video-only muxer, retaining the same AVC surface-encoder approach as Movie.
   * Separate ownership avoids Movie's warm playback worker and lets cancellation/PTS be validated.
   */
  private static final class Video {
    final File file;
    MediaCodec codec;
    MediaMuxer mux;
    Surface surface;
    final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
    boolean started,codecRunning,closed,closeOk=true;int track=-1,samples;long base=-1,last=-1;
    // Bounded at 180 seconds x 30 target. Associate asynchronous output with actual EGL inputs.
    final long[] expectedPtsUs=new long[FlightRecorderState.MAX_FRAMES];int submitted;
    void submitted(long ptsUs)throws IOException{
      if(submitted>=expectedPtsUs.length||ptsUs<0||(submitted>0&&ptsUs<=expectedPtsUs[submitted-1]))
        throw new IOException("invalid input PTS");
      expectedPtsUs[submitted++]=ptsUs;
    }
    Video(Context c,int w,int h,StringBuilder evidence)throws Exception{
      try{file=File.createTempFile("fpv-video-",".mp4",c.getCacheDir());}
      catch(Exception failure){throw at(CACHE_FILE,failure);}
      try{
        prepareCodec(w,h,evidence);
        try{mux=new MediaMuxer(file.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);}
        catch(Exception failure){throw at(MUX_CREATE,failure);}
      }catch(Exception failure){
        if(!discard())throw new CleanupFailure("video constructor rollback",failure);
        throw failure;
      }
    }
    private static MediaFormat format(int w,int h,boolean explicitBFrames){
      MediaFormat f=MediaFormat.createVideoFormat("video/avc",w,h);
      f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
      f.setInteger(MediaFormat.KEY_BIT_RATE,BIT_RATE);
      f.setInteger(MediaFormat.KEY_FRAME_RATE,FlightRecorderState.FPS);
      f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
      // Optional key may be rejected by some encoders; retry the exact same
      // format without it only after a configuration failure (default zero).
      // Actual output still must pass strict ordered frame/PTS checks.
      if(explicitBFrames)f.setInteger(MediaFormat.KEY_MAX_B_FRAMES,0);
      return f;
    }
    private static boolean supports(MediaCodecInfo info,int w,int h){
      try{
        MediaCodecInfo.CodecCapabilities caps=info.getCapabilitiesForType("video/avc");
        boolean surfaceInput=false;
        for(int color:caps.colorFormats)if(color==MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)surfaceInput=true;
        return surfaceInput&&caps.getVideoCapabilities().areSizeAndRateSupported(w,h,FlightRecorderState.FPS);
      }catch(RuntimeException ignored){return false;}
    }
    private void setupCodec(int w,int h,boolean explicitBFrames)throws StartFailure{
      FlightRecorderState.StartStage phase=CODEC_CONFIGURE;
      try{
        codec.configure(format(w,h,explicitBFrames),null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
        phase=CODEC_SURFACE;surface=codec.createInputSurface();
        phase=CODEC_START;codec.start();codecRunning=true;
      }catch(Exception failure){throw at(phase,failure);}
    }
    private void setupWithOptionalRetry(int w,int h,StringBuilder report)throws Exception{
      try{setupCodec(w,h,true);evidence(report,"B=0");}
      catch(StartFailure failure){
        if(failure.stage!=CODEC_CONFIGURE)throw failure;
        String name=codec.getName();
        rollbackCodec(failure);
        evidence(report,"B-default");
        try{codec=MediaCodec.createByCodecName(name);}
        catch(Exception creation){throw at(CODEC_CREATE,creation);}
        setupCodec(w,h,false);
      }
      MediaCodecInfo info=codec.getCodecInfo();
      evidence(report,"AVC="+safeCodecName(codec.getCanonicalName()));
      evidence(report,"L30="+supports(info,1920,1080));
      evidence(report,"P30="+supports(info,1080,1920));
    }
    private void prepareCodec(int w,int h,StringBuilder report)throws Exception{
      StartFailure first;
      java.util.HashSet<String> attempted=new java.util.HashSet<>();
      FlightRecorderState.StartStage phase=CODEC_CREATE;
      try{
        codec=MediaCodec.createEncoderByType("video/avc");
        attempted.add(codec.getCanonicalName());
        phase=CODEC_CONFIGURE;setupWithOptionalRetry(w,h,report);return;
      }catch(CleanupFailure failure){throw failure;}
      catch(Exception failure){
        first=at(phase,failure);evidence(report,"initial="+first.stage.name()+":"+Integer.toHexString(first.code));
        rollbackCodec(first);
      }
      // Transparent fallback only to a different canonical supported AVC
      // surface codec at identical dimensions, FPS, bitrate and strict PTS.
      int attempts=0;
      try{
        for(MediaCodecInfo info:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()){
          if(attempts>=4)break;
          if(!info.isEncoder()||info.isAlias()||!supports(info,w,h)||!attempted.add(info.getCanonicalName()))continue;
          attempts++;phase=CODEC_CREATE;
          try{
            codec=MediaCodec.createByCodecName(info.getName());phase=CODEC_CONFIGURE;
            setupWithOptionalRetry(w,h,report);
            evidence(report,"alternate="+attempts);
            return;
          }catch(CleanupFailure failure){throw failure;}
          catch(Exception failure){
            StartFailure retry=at(phase,failure);
            rollbackCodec(retry);
            evidence(report,"retry="+retry.stage.name()+":"+Integer.toHexString(retry.code));
          }
        }
      }catch(CleanupFailure failure){throw failure;}
      catch(Exception ignored){/* retain original, bounded diagnostic */}
      throw first;
    }
    private void rollbackCodec(StartFailure failure)throws CleanupFailure{
      boolean good=safeRelease(codec,codecRunning);codec=null;codecRunning=false;
      good=safeRelease(surface)&&good;surface=null;
      if(!good){closeOk=false;throw new CleanupFailure("encoder setup rollback",failure);}
    }
    void drain(boolean end,Cancel cancel)throws Exception{
      if(end)codec.signalEndOfInputStream();
      long deadline=SystemClock.elapsedRealtimeNanos()+STALL_NS;
      int iterations=0;
      while(true){
        ensure(cancel);
        if(!end&&iterations++>=256)return;
        if(end&&SystemClock.elapsedRealtimeNanos()>deadline)throw new IOException("video drain timeout");
        int id=codec.dequeueOutputBuffer(info,end?10000:0);
        if(id==MediaCodec.INFO_TRY_AGAIN_LATER){if(!end)return;continue;}
        if(id==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
          if(started)throw new IOException("video format changed twice");
          track=mux.addTrack(codec.getOutputFormat());mux.start();started=true;continue;
        }
        if(id<0)continue;
        boolean eos=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
        try{
          if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
            if(!started||info.presentationTimeUs<0)throw new IOException("video track invalid");
            if(base<0)base=info.presentationTimeUs;
            long pts=info.presentationTimeUs-base;
            if(samples>=submitted||pts<=last||Math.abs(pts-expectedPtsUs[samples])>2000)
              throw new IOException("video PTS mismatch");
            ByteBuffer buf=codec.getOutputBuffer(id);
            if(buf==null)throw new IOException("video sample missing");
            buf.position(info.offset);buf.limit(info.offset+info.size);
            info.presentationTimeUs=pts;
            mux.writeSampleData(track,buf,info);last=pts;samples++;
          }
        }finally{codec.releaseOutputBuffer(id,false);}
        if(eos){if(!end)throw new IOException("unexpected video EOS");return;}
      }
    }
    void finish(int count,Cancel cancel)throws Exception{
      Exception cause=null;
      try{
        drain(true,cancel);
        if(!started||samples!=count||submitted!=count||samples==0)throw new IOException("missing encoded video frames");
        mux.stop();started=false;
      }catch(Exception failure){cause=failure;}
      finally{
        if(!close())throw new CleanupFailure("video finalization cleanup",cause);
      }
      if(cause!=null)throw cause;
    }
    boolean close(){
      if(closed)return closeOk;
      closed=true;boolean good=closeOk;closeOk=false;
      if(started)good=safeStop(mux)&&good;
      started=false;
      good=safeRelease(mux)&&good;mux=null;
      good=safeRelease(codec,codecRunning)&&good;codec=null;codecRunning=false;
      good=safeRelease(surface)&&good;surface=null;
      closeOk=good;return good;
    }
    boolean discard(){
      boolean released=close();
      return delete(file)&&released;
    }
  }

  /** Render source once into an exact-size color FBO, then blit that texture to both targets. */
  private static final class Target {
    final int w,h;
    final EGLDisplay display;
    final EGLContext ctx;
    EGLSurface record=EGL14.EGL_NO_SURFACE;
    int texture,framebuffer,program,corner,uv,sampler;
    boolean closed,closeOk=true;
    private final FloatBuffer vertices=ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder())
        .asFloatBuffer();
    Target(Surface codecSurface,int w,int h,StringBuilder report)throws Exception{
      this.w=w;this.h=h;
      display=EGL14.eglGetCurrentDisplay();ctx=EGL14.eglGetCurrentContext();
      if(display.equals(EGL14.EGL_NO_DISPLAY)||ctx.equals(EGL14.EGL_NO_CONTEXT))
        throw eglFailure(EGL_CURRENT);
      vertices.put(new float[]{-1,-1,0,0,1,-1,1,0,-1,1,0,1,1,1,1,1}).rewind();
      FlightRecorderState.StartStage phase=EGL_CONFIG_ID;
      try{
        EGLSurface draw=EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW),read=EGL14.eglGetCurrentSurface(EGL14.EGL_READ);
        if(draw.equals(EGL14.EGL_NO_SURFACE)||read.equals(EGL14.EGL_NO_SURFACE))throw eglFailure(EGL_CURRENT);
        int[] cfgId={0},n={0},limit={0};
        // Use the actual current surface's config ID; eglQueryContext's
        // config query is unreliable in some ANGLE/guest EGL implementations.
        if(!EGL14.eglQuerySurface(display,draw,EGL14.EGL_CONFIG_ID,cfgId,0)){
          EGL14.eglGetError(); // reset failed query before the context fallback
          if(!EGL14.eglQueryContext(display,ctx,EGL14.EGL_CONFIG_ID,cfgId,0))throw eglFailure(EGL_CONFIG_ID);
        }
        // Select from configurations explicitly advertised as recordable; do
        // not rely on EGL_RECORDABLE_ANDROID being individually queryable.
        // Match the exact preview config ID (no different color layout and no
        // nonrecordable fallback even for a driver reporting multiple configs).
        phase=EGL_CONFIG_LIST;
        int[] attrs={EGL14.EGL_SURFACE_TYPE,EGL14.EGL_WINDOW_BIT,EGL14.EGL_RENDERABLE_TYPE,
            EGL14.EGL_OPENGL_ES2_BIT,RECORDABLE_ANDROID,1,EGL14.EGL_NONE};
        if(!EGL14.eglChooseConfig(display,attrs,0,null,0,0,n,0)||n[0]<=0||n[0]>4096)
          throw eglFailure(EGL_CONFIG_LIST);
        EGLConfig[] configs=new EGLConfig[n[0]];
        if(!EGL14.eglChooseConfig(display,attrs,0,configs,0,configs.length,n,0))
          throw eglFailure(EGL_CONFIG_LIST);
        phase=EGL_RECORDABLE_CONFIG;
        EGLConfig match=null;int[] id={0};
        for(int i=0;i<Math.min(n[0],configs.length);i++){
          if(configs[i]!=null&&EGL14.eglGetConfigAttrib(display,configs[i],EGL14.EGL_CONFIG_ID,id,0)&&id[0]==cfgId[0]){
            match=configs[i];break;
          }
        }
        if(match==null)throw new StartFailure(EGL_RECORDABLE_CONFIG,cfgId[0],null);
        evidence(report,"EGLConfig="+cfgId[0]+":recordable/window/ES2");
        phase=EGL_ENCODER_SURFACE;
        record=EGL14.eglCreateWindowSurface(display,match,codecSurface,new int[]{EGL14.EGL_NONE},0);
        if(record==null||record.equals(EGL14.EGL_NO_SURFACE))throw eglFailure(EGL_ENCODER_SURFACE);
        int[] rw={0},rh={0};
        if(!EGL14.eglQuerySurface(display,record,EGL14.EGL_WIDTH,rw,0)||
            !EGL14.eglQuerySurface(display,record,EGL14.EGL_HEIGHT,rh,0))throw eglFailure(EGL_ENCODER_SURFACE);
        evidence(report,"EGLSize="+rw[0]+"x"+rh[0]);
        if(rw[0]!=w||rh[0]!=h)throw new StartFailure(EGL_ENCODER_SURFACE,0,null);
        // Confirm real encoder compatibility before accepting the generation.
        phase=EGL_ATTACH_ENCODER;
        if(!EGL14.eglMakeCurrent(display,record,record,ctx))throw eglFailure(EGL_ATTACH_ENCODER);
        phase=EGL_RESTORE_PREVIEW;
        if(!EGL14.eglMakeCurrent(display,draw,read,ctx))throw eglFailure(EGL_RESTORE_PREVIEW);
        phase=GL_TEXTURE_LIMIT;
        glGetIntegerv(GL_MAX_TEXTURE_SIZE,limit,0);
        evidence(report,"maxTex="+limit[0]);
        if(limit[0]<Math.max(w,h))throw glFailure(GL_TEXTURE_LIMIT,limit[0]);
        int[] ids={0};
        phase=GL_TEXTURE_ALLOC;
        glGenTextures(1,ids,0);texture=ids[0];
        if(texture==0)throw glFailure(GL_TEXTURE_ALLOC,glGetError());
        glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,texture);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,null);
        int error=glGetError();if(error!=GL_NO_ERROR)throw glFailure(GL_TEXTURE_ALLOC,error);
        phase=GL_FBO_ALLOC;
        glGenFramebuffers(1,ids,0);framebuffer=ids[0];
        if(framebuffer==0)throw glFailure(GL_FBO_ALLOC,glGetError());
        glBindFramebuffer(GL_FRAMEBUFFER,framebuffer);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,texture,0);
        int status=glCheckFramebufferStatus(GL_FRAMEBUFFER);
        evidence(report,"FBO=0x"+Integer.toHexString(status));
        if(status!=GL_FRAMEBUFFER_COMPLETE)throw glFailure(GL_FBO_ALLOC,status);
        phase=GL_SHADER;
        program=program("attribute vec2 p;attribute vec2 u;varying vec2 v;void main(){v=u;gl_Position=vec4(p,0.,1.);}",
            "precision mediump float;uniform sampler2D tex;varying vec2 v;void main(){gl_FragColor=texture2D(tex,v);}");
        corner=glGetAttribLocation(program,"p");uv=glGetAttribLocation(program,"u");
        sampler=glGetUniformLocation(program,"tex");
        if(corner<0||uv<0||sampler<0)throw glFailure(GL_SHADER,glGetError());
        phase=GL_INITIAL_STATE;
        glBindFramebuffer(GL_FRAMEBUFFER,0);glBindTexture(GL_TEXTURE_2D,0);
        error=glGetError();evidence(report,"GL=0x"+Integer.toHexString(error));
        if(error!=GL_NO_ERROR)throw glFailure(GL_INITIAL_STATE,error);
      }catch(Exception failure){
        StartFailure detail=at(phase,failure);
        if(!closeTarget(this))throw new CleanupFailure("EGL constructor rollback",detail);
        throw detail;
      }
    }
    private static int shader(int type,String source)throws IOException{
      int sh=glCreateShader(type);if(sh==0)throw new IOException("GL shader");
      int[] ok={0};glShaderSource(sh,source);glCompileShader(sh);glGetShaderiv(sh,GL_COMPILE_STATUS,ok,0);
      if(ok[0]!=1){glDeleteShader(sh);throw new IOException("GL shader compile");}
      return sh;
    }
    private static int program(String vertex,String fragment)throws IOException{
      int v=0,f=0,p=0;boolean ok=false;int[] status={0};
      try{
        v=shader(GL_VERTEX_SHADER,vertex);f=shader(GL_FRAGMENT_SHADER,fragment);
        p=glCreateProgram();glAttachShader(p,v);glAttachShader(p,f);glLinkProgram(p);
        glGetProgramiv(p,GL_LINK_STATUS,status,0);ok=status[0]==1;
        if(!ok)throw new IOException("GL shader link");return p;
      }finally{if(v!=0)glDeleteShader(v);if(f!=0)glDeleteShader(f);if(!ok&&p!=0)glDeleteProgram(p);}
    }
    private static void checkGl()throws IOException{if(glGetError()!=GL_NO_ERROR)throw new IOException("GL rendering failed");}
    private void checkContext()throws IOException{
      if(closed||!ctx.equals(EGL14.eglGetCurrentContext())||!display.equals(EGL14.eglGetCurrentDisplay()))
        throw new IOException("GL recording context lost");
    }
    void draw(Scene scene,TimedScene real,float dt,long ptsUs)throws Exception{
      checkContext();glBindFramebuffer(GL_FRAMEBUFFER,framebuffer);glViewport(0,0,w,h);
      glDisable(GL_SCISSOR_TEST);glColorMask(true,true,true,true);
      glClearColor(0,0,0,1);glClear(GL_COLOR_BUFFER_BIT);
      try{
        glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);if(real!=null)real.render(w,h,ptsUs);else scene.render(w,h,dt);
        int[] bound={0};glGetIntegerv(GL_FRAMEBUFFER_BINDING,bound,0);
        if(bound[0]!=framebuffer)throw new IOException("scene left recording framebuffer");
        checkGl();
      }finally{glBindFramebuffer(GL_FRAMEBUFFER,0);}
    }
    private void blit(int sw,int sh,boolean fit)throws IOException{
      glBindFramebuffer(GL_FRAMEBUFFER,0);glViewport(0,0,sw,sh);
      glDisable(GL_SCISSOR_TEST);glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);
      glColorMask(true,true,true,true);
      glDisable(GL_BLEND);glClearColor(0,0,0,1);glClear(GL_COLOR_BUFFER_BIT);
      if(fit){
        double scale=Math.min(sw/(double)w,sh/(double)h);
        int ww=Math.max(1,(int)Math.floor(w*scale)),hh=Math.max(1,(int)Math.floor(h*scale));
        glViewport((sw-ww)/2,(sh-hh)/2,ww,hh);
      }
      glUseProgram(program);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,texture);
      glUniform1i(sampler,0);glBindBuffer(GL_ARRAY_BUFFER,0);
      vertices.position(0);glEnableVertexAttribArray(corner);glVertexAttribPointer(corner,2,GL_FLOAT,false,16,vertices);
      vertices.position(2);glEnableVertexAttribArray(uv);glVertexAttribPointer(uv,2,GL_FLOAT,false,16,vertices);
      glDrawArrays(GL_TRIANGLE_STRIP,0,4);
      glDisableVertexAttribArray(corner);glDisableVertexAttribArray(uv);
      glBindTexture(GL_TEXTURE_2D,0);glViewport(0,0,sw,sh);
      glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);checkGl();
    }
    void submit(long ptsNs)throws IOException{
      checkContext();
      EGLSurface draw=EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW),read=EGL14.eglGetCurrentSurface(EGL14.EGL_READ);
      if(draw.equals(EGL14.EGL_NO_SURFACE)||read.equals(EGL14.EGL_NO_SURFACE))throw new IOException("preview surface lost");
      try{
        if(!EGL14.eglMakeCurrent(display,record,record,ctx))throw new IOException("cannot attach encoder");
        blit(w,h,false);
        if(!EGLExt.eglPresentationTimeANDROID(display,record,ptsNs)||!EGL14.eglSwapBuffers(display,record))
          throw new IOException("encoder surface rejected frame");
      }finally{
        if(!EGL14.eglMakeCurrent(display,draw,read,ctx)){
          // Do not leave the codec surface current on the render thread.
          EGL14.eglMakeCurrent(display,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_CONTEXT);
          throw new IOException("cannot restore preview surface");
        }
      }
    }
    void preview(int sw,int sh)throws IOException{checkContext();blit(sw,sh,true);}
    /** No deletion of unrelated GL names if a different/new context is already current. */
    boolean close(){
      if(closed)return closeOk;closed=true;closeOk=false;boolean good=true;
      if(display.equals(EGL14.eglGetCurrentDisplay())&&ctx.equals(EGL14.eglGetCurrentContext())){
        glBindFramebuffer(GL_FRAMEBUFFER,0);
        if(framebuffer!=0)glDeleteFramebuffers(1,new int[]{framebuffer},0);
        if(texture!=0)glDeleteTextures(1,new int[]{texture},0);
        if(program!=0)glDeleteProgram(program);
      }
      if(record!=null&&!record.equals(EGL14.EGL_NO_SURFACE)){
        if(record.equals(EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW))||
            record.equals(EGL14.eglGetCurrentSurface(EGL14.EGL_READ))){
          good=EGL14.eglMakeCurrent(display,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_CONTEXT);
        }
        good=EGL14.eglDestroySurface(display,record)&&good;
      }
      record=EGL14.EGL_NO_SURFACE;texture=framebuffer=program=0;closeOk=good;return good;
    }
  }

  /** Reuse the app's existing Mix waveform/event generator; no mic or music. */
  private static void encodeAudio(Mix audio,File file,int frames,Cancel cancel)throws Exception{
    if(frames<=0)throw new IOException("empty audio timeline");
    MediaCodec codec=null;MediaMuxer mux=null;boolean started=false,codecRunning=false;Exception cause=null;
    try{
      MediaFormat f=MediaFormat.createAudioFormat("audio/mp4a-latm",Mix.RATE,2);
      f.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);
      f.setInteger(MediaFormat.KEY_BIT_RATE,192000);
      codec=MediaCodec.createEncoderByType("audio/mp4a-latm");
      codec.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start();codecRunning=true;
      mux=new MediaMuxer(file.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
      MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
      short[] pcm=new short[2048];int pos=0,track=-1,samples=0;
      boolean sentEos=false,receivedEos=false;
      audio.first=0;
      long now=SystemClock.elapsedRealtimeNanos(),progress=now,deadline=now+MAX_AUDIO_ENCODE_NS;
      while(!receivedEos){
        ensure(cancel);
        now=SystemClock.elapsedRealtimeNanos();
        if(now>deadline||now-progress>STALL_NS)throw new IOException("AAC timeout");
        int in=sentEos?-1:codec.dequeueInputBuffer(5000);
        if(in>=0){
          ByteBuffer buf=codec.getInputBuffer(in);
          if(buf==null)throw new IOException("AAC input missing");
          buf.clear();buf.order(ByteOrder.nativeOrder());
          int n=Math.min(1024,Math.min(frames-pos,buf.remaining()/4));
          if(n==0&&pos<frames)throw new IOException("AAC buffer too small");
          if(n>0){audio.render(pos,n,pcm);buf.asShortBuffer().put(pcm,0,n*2);}
          sentEos=pos==frames;
          codec.queueInputBuffer(in,0,n*4,(long)pos*1_000_000L/Mix.RATE,sentEos?MediaCodec.BUFFER_FLAG_END_OF_STREAM:0);
          pos+=n;progress=SystemClock.elapsedRealtimeNanos();
        }
        int out=codec.dequeueOutputBuffer(info,sentEos?10000:0);
        if(out==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
          if(started)throw new IOException("AAC format changed twice");
          track=mux.addTrack(codec.getOutputFormat());mux.start();started=true;
          progress=SystemClock.elapsedRealtimeNanos();
        }else if(out>=0){
          try{
            if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
              if(!started)throw new IOException("AAC track missing");
              ByteBuffer buf=codec.getOutputBuffer(out);if(buf==null)throw new IOException("AAC sample missing");
              buf.position(info.offset);buf.limit(info.offset+info.size);
              mux.writeSampleData(track,buf,info);samples++;
            }
            receivedEos=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
          }finally{codec.releaseOutputBuffer(out,false);}
          progress=SystemClock.elapsedRealtimeNanos();
        }
      }
      if(!started||samples==0||pos!=frames)throw new IOException("incomplete AAC");
      mux.stop();started=false;
    }catch(Exception failure){cause=failure;}
    finally{
      boolean clean=!started||safeStop(mux);
      clean=safeRelease(mux)&&clean;
      clean=safeRelease(codec,codecRunning)&&clean;
      if(!clean)throw new CleanupFailure("AAC cleanup",cause);
    }
    if(cause!=null)throw cause;
  }

  private static int findTrack(MediaExtractor e,String prefix)throws IOException{
    for(int i=0;i<e.getTrackCount();i++){
      String mime=e.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
      if(mime!=null&&mime.startsWith(prefix))return i;
    }
    throw new IOException("missing "+prefix+" track");
  }

  private Uri saveToGallery(File videoFile,File audioFile,FlightRecorderState.Snapshot snap,
      Cancel cancel)throws Exception{
    ContentResolver cr=context.getContentResolver();Uri row=null;boolean published=false;
    MediaExtractor video=new MediaExtractor(),audio=new MediaExtractor();
    try{
      ensure(cancel);video.setDataSource(videoFile.getPath());audio.setDataSource(audioFile.getPath());
      int vTrack=findTrack(video,"video/"),aTrack=findTrack(audio,"audio/");
      MediaFormat vf=video.getTrackFormat(vTrack),af=audio.getTrackFormat(aTrack);
      if(vf.getInteger(MediaFormat.KEY_WIDTH)!=snap.width||vf.getInteger(MediaFormat.KEY_HEIGHT)!=snap.height)
        throw new IOException("video dimensions mismatch");
      video.selectTrack(vTrack);audio.selectTrack(aTrack);
      ContentValues values=new ContentValues();
      values.put(MediaStore.Video.Media.DISPLAY_NAME,"Sky_FPV_"+System.currentTimeMillis()+".mp4");
      values.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");
      values.put(MediaStore.Video.Media.RELATIVE_PATH,"Movies/SkyBloom");
      values.put(MediaStore.Video.Media.IS_PENDING,1);
      ensure(cancel);row=cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values);
      if(row==null)throw new IOException("gallery insert failed");
      pendingObserver.inserted(row,snap.generation);
      ensure(cancel);
      try(ParcelFileDescriptor fd=cr.openFileDescriptor(row,"rw")){
        if(fd==null)throw new IOException("gallery descriptor missing");
        MediaMuxer mux=null;boolean started=false;Exception cause=null;
        try{
          mux=new MediaMuxer(fd.getFileDescriptor(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
          int v=mux.addTrack(vf),a=mux.addTrack(af);
          mux.start();started=true;
          ByteBuffer data=ByteBuffer.allocateDirect(1<<20);
          MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
          int vn=0,an=0;long lastVideo=-1,lastAudio=-1;
          while(video.getSampleTime()>=0||audio.getSampleTime()>=0){
            ensure(cancel);
            boolean isVideo=audio.getSampleTime()<0||video.getSampleTime()>=0&&video.getSampleTime()<=audio.getSampleTime();
            MediaExtractor src=isVideo?video:audio;
            long size=src.getSampleSize(),pts=src.getSampleTime();
            if(size<=0||size>MAX_SAMPLE||(src.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_ENCRYPTED)!=0)
              throw new IOException("invalid encoded sample");
            if(isVideo?pts<=lastVideo:pts<=lastAudio)throw new IOException("non-monotonic mux PTS");
            if(size>data.capacity())data=ByteBuffer.allocateDirect((int)size);
            data.clear();int n=src.readSampleData(data,0);
            if(n!=size)throw new IOException("truncated encoded sample");
            data.position(0);data.limit(n);
            info.set(0,n,pts,src.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC);
            mux.writeSampleData(isVideo?v:a,data,info);
            if(isVideo){vn++;lastVideo=pts;}else{an++;lastAudio=pts;}
            src.advance();
          }
          if(vn!=snap.frames||an==0)throw new IOException("incomplete final mux");
          if(snap.realtime){
            // Android MP4 muxer otherwise estimates the last picture's duration from the
            // previous VFR interval. This zero-byte endpoint is not a duplicated picture.
            long endUs=snap.durationUs();
            if(lastVideo>=endUs)throw new IOException("invalid video endpoint");
            data.clear();info.set(0,0,endUs,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
            mux.writeSampleData(v,data,info);
          }
          mux.stop();started=false;
        }catch(Exception failure){cause=failure;}
        finally{
          boolean clean=!started||safeStop(mux);
          clean=safeRelease(mux)&&clean;
          if(!clean)throw new CleanupFailure("gallery mux cleanup",cause);
        }
        if(cause!=null)throw cause;
      }
      // Cancellation and publication share the state lock. Once IS_PENDING is cleared
      // successfully, cancellation of this generation is no longer permitted.
      synchronized(state){
        ensure(cancel);values.clear();values.put(MediaStore.Video.Media.IS_PENDING,0);
        if(cr.update(row,values,null,null)!=1)throw new IOException("gallery finalization failed");
        if(!state.saved(snap.generation))throw new IOException("recording generation changed");
        published=true;
      }
      return row;
    }finally{
      // A release failure after successful gallery commit does not invalidate the
      // saved file; it does need to be visible in the recording result.
      try{video.release();}catch(RuntimeException denied){state.cleanupFailed(snap.generation);}
      try{audio.release();}catch(RuntimeException denied){state.cleanupFailed(snap.generation);}
      if(!published&&row!=null){
        boolean cleaned=false;
        try{cleaned=cr.delete(row,null,null)>0;
          if(!cleaned)try(android.database.Cursor cursor=cr.query(row,new String[]{MediaStore.Video.Media._ID},null,null,null)){
            cleaned=cursor!=null&&!cursor.moveToFirst();
          }
        }catch(RuntimeException denied){}
        if(!cleaned)state.cleanupFailed(snap.generation);
      }
    }
  }
}
