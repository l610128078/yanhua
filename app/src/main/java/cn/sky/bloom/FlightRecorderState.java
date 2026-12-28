package cn.sky.bloom;

/** Thread-safe, Android-free contract for one virtual-scene recording generation. */
final class FlightRecorderState {
  static final int FPS=30, MAX_FRAMES=180*FPS, MAX_CATCH_UP=2;
  static final long SECOND_NS=1_000_000_000L;
  // Stable diagnostic identifiers; never concatenate vendor messages, paths or user data.
  enum StartStage { AUDIO_CLOCK, CACHE_FILE, CODEC_CREATE, CODEC_CONFIGURE, CODEC_SURFACE,
    CODEC_START, MUX_CREATE, EGL_CURRENT, EGL_CONFIG_ID, EGL_CONFIG_LIST, EGL_RECORDABLE_CONFIG,
    EGL_ENCODER_SURFACE, EGL_ATTACH_ENCODER, EGL_RESTORE_PREVIEW, GL_TEXTURE_LIMIT,
    GL_TEXTURE_ALLOC, GL_FBO_ALLOC, GL_SHADER, GL_INITIAL_STATE, STATE_READY }
  static String startFailure(StartStage stage,int code){
    return "无法准备 1080p 录像 ["+stage.name()+":0x"+Integer.toHexString(code)+"]";
  }
  enum Phase { IDLE, PREPARING, RECORDING, STOPPING, SAVING, SAVED, CANCELLED, FAILED }
  static final class Snapshot {
    final long generation; final Phase phase; final int width,height,frames,limitFrames; final String reason;
    Snapshot(long g,Phase p,int w,int h,int n,int limit,String r){
      generation=g;phase=p;width=w;height=h;frames=n;limitFrames=limit;reason=r;
    }
    long durationUs(){return (frames*1_000_000L+FPS-1)/FPS;}
    boolean busy(){return phase==Phase.PREPARING||phase==Phase.RECORDING||phase==Phase.STOPPING||phase==Phase.SAVING;}
  }
  private long generation,origin,lastClock;
  private Phase phase=Phase.IDLE;
  private int width,height,frames,limitFrames=MAX_FRAMES;
  private String reason="";
  synchronized Snapshot snapshot(){return new Snapshot(generation,phase,width,height,frames,limitFrames,reason);}
  synchronized long start(int displayWidth,int displayHeight){return start(displayWidth,displayHeight,MAX_FRAMES);}
  synchronized long start(int displayWidth,int displayHeight,int limit){
    if(displayWidth<=0||displayHeight<=0||limit<1||limit>MAX_FRAMES||snapshot().busy()||generation==Long.MAX_VALUE)return 0;
    limitFrames=limit;
    generation++;
    width=displayWidth>=displayHeight?1920:1080;
    height=width==1920?1080:1920;
    origin=lastClock=0;frames=0;reason="";phase=Phase.PREPARING;
    return generation;
  }
  synchronized boolean ready(long g,long clockNs){
    if(g!=generation||phase!=Phase.PREPARING||clockNs<0)return false;
    origin=lastClock=clockNs;phase=Phase.RECORDING;return true;
  }
  /** Number of newly rendered ticks, never synthetic duplicate frames; -1 means overrun/failure. */
  synchronized int due(long g,long nowNs){
    if(g!=generation||phase!=Phase.RECORDING)return 0;
    if(nowNs<lastClock){fail(g,"录制时钟异常");return -1;}
    lastClock=nowNs;
    long delta=nowNs-origin,seconds=delta/SECOND_NS;
    int target=seconds>=180?limitFrames:(int)Math.min(limitFrames,1+seconds*FPS+(delta%SECOND_NS)*FPS/SECOND_NS);
    int pending=Math.max(0,target-frames);
    if(pending>MAX_CATCH_UP){fail(g,"录像未能保持 30 帧/秒");return -1;}
    return pending;
  }
  /** Tick zero has timestamp zero. Subsequent ticks are exactly the 30Hz integer lattice. */
  static long presentationNs(int frame){
    if(frame<0||frame>=MAX_FRAMES)throw new IllegalArgumentException("frame index");
    return frame*SECOND_NS/FPS;
  }
  synchronized boolean submitted(long g,int frame){
    if(g!=generation||phase!=Phase.RECORDING||frame!=frames||frames>=limitFrames)return false;
    frames++;
    return true;
  }
  synchronized boolean requestStop(long g){
    if(g!=generation)return false;
    if(phase==Phase.PREPARING||phase==Phase.RECORDING&&frames==0){
      phase=Phase.CANCELLED; reason="没有可保存的画面"; return true;
    }
    if(phase!=Phase.RECORDING)return false;
    phase=Phase.STOPPING;return true;
  }
  synchronized boolean saving(long g){
    if(g!=generation||phase!=Phase.STOPPING||frames==0)return false;
    phase=Phase.SAVING;return true;
  }
  synchronized boolean saved(long g){
    if(g!=generation||phase!=Phase.SAVING)return false;
    phase=Phase.SAVED;return true;
  }
  synchronized boolean cancel(long g){
    if(g!=generation||!snapshot().busy())return false;
    phase=Phase.CANCELLED;reason="已取消录制";return true;
  }
  synchronized boolean fail(long g,String why){
    if(g!=generation||!snapshot().busy())return false;
    phase=Phase.FAILED;reason=why==null?"录像失败":why;return true;
  }
  /** Cleanup failure must not masquerade as a clean cancellation or successful save. */
  synchronized boolean cleanupFailed(long g){
    if(g!=generation||phase==Phase.IDLE)return false;
    if(phase!=Phase.SAVED)phase=Phase.FAILED;
    reason=reason.startsWith("无法准备 1080p 录像 [")?reason+"；录像资源清理未能确认":"录像资源清理未能确认";return true;
  }
  synchronized boolean is(long g,Phase expected){return g==generation&&phase==expected;}
}
