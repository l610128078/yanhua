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
    final boolean realtime; final long elapsedUs,limitUs;
    Snapshot(long g,Phase p,int w,int h,int n,int limit,String r){
      this(g,p,w,h,n,limit,r,false,(n*1_000_000L+FPS-1)/FPS);
    }
    Snapshot(long g,Phase p,int w,int h,int n,int limit,String r,boolean real,long elapsed){
      generation=g;phase=p;width=w;height=h;frames=n;limitFrames=limit;reason=r;
      realtime=real;elapsedUs=elapsed;limitUs=limit*1_000_000L/FPS;
    }
    long durationUs(){return elapsedUs;}
    boolean atLimit(){return realtime?elapsedUs>=limitUs:frames>=limitFrames;}
    int audioSamples(int rate){return (int)((realtime?elapsedUs*rate/1_000_000L:(long)frames*rate/FPS));}
    boolean busy(){return phase==Phase.PREPARING||phase==Phase.RECORDING||phase==Phase.STOPPING||phase==Phase.SAVING;}
  }
  private long generation,origin,lastClock,mediaStart,lastSampleNs,proposalNs,elapsedNs,lastSlot;
  private boolean realtime;
  private Phase phase=Phase.IDLE;
  private int width,height,frames,limitFrames=MAX_FRAMES;
  private String reason="";
  synchronized Snapshot snapshot(){
    return new Snapshot(generation,phase,width,height,frames,limitFrames,reason,realtime,
        realtime?elapsedNs/1000L:(frames*1_000_000L+FPS-1)/FPS);
  }
  synchronized long start(int displayWidth,int displayHeight){return start(displayWidth,displayHeight,MAX_FRAMES);}
  synchronized long start(int displayWidth,int displayHeight,int limit){
    return start(displayWidth,displayHeight,limit,false);
  }
  synchronized long start(int displayWidth,int displayHeight,int limit,boolean real){
    if(displayWidth<=0||displayHeight<=0||limit<1||limit>MAX_FRAMES||snapshot().busy()||generation==Long.MAX_VALUE)return 0;
    limitFrames=limit;realtime=real;mediaStart=lastSampleNs=proposalNs=lastSlot=-1;elapsedNs=0;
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
    if(realtime){
      proposalNs=-1;
      // The first actual picture anchors both the content clock and EGL PTS zero.
      // Preparation/first-render latency is not a fabricated still image.
      if(mediaStart<0){
        if(nowNs-origin>=limitNs()){fail(g,"没有可保存的画面");return -1;}
        mediaStart=nowNs;
      }
      elapsedNs=Math.min(nowNs-mediaStart,limitNs());
      if(elapsedNs>=limitNs()||frames>=limitFrames)return 0;
      // Absolute slots set the long-run rate; never demand a full period since the
      // previous observation as well (that halves a capable 31 Hz input). Only reject
      // a near-coincident pair straddling a boundary. Unspent slots never accumulate.
      long slot=(elapsedNs+1000L)*FPS/SECOND_NS;
      if(slot>=limitFrames||slot<=lastSlot||(lastSampleNs>=0&&elapsedNs-lastSampleNs<SECOND_NS/(4*FPS)))return 0;
      proposalNs=elapsedNs;return 1;
    }
    long delta=nowNs-origin,seconds=delta/SECOND_NS;
    int target=seconds>=180?limitFrames:(int)Math.min(limitFrames,1+seconds*FPS+(delta%SECOND_NS)*FPS/SECOND_NS);
    int pending=Math.max(0,target-frames);
    if(pending>MAX_CATCH_UP){fail(g,"录像未能保持 30 帧/秒");return -1;}
    return pending;
  }
  private long limitNs(){return limitFrames*SECOND_NS/FPS;}
  synchronized long proposedPtsNs(long g){
    if(!realtime||g!=generation||phase!=Phase.RECORDING||proposalNs<0)throw new IllegalStateException("no sample due");
    return proposalNs;
  }
  /** Tick zero has timestamp zero. Subsequent ticks are exactly the 30Hz integer lattice. */
  static long presentationNs(int frame){
    if(frame<0||frame>=MAX_FRAMES)throw new IllegalArgumentException("frame index");
    return frame*SECOND_NS/FPS;
  }
  synchronized boolean submitted(long g,int frame){
    if(g!=generation||phase!=Phase.RECORDING||frame!=frames||frames>=limitFrames)return false;
    if(realtime){
      if(proposalNs<0||proposalNs<=lastSampleNs)return false;
      lastSampleNs=proposalNs;lastSlot=(proposalNs+1000L)*FPS/SECOND_NS;proposalNs=-1;
    }
    frames++;
    return true;
  }
  synchronized boolean requestStop(long g){return requestStop(g,lastClock);}
  synchronized boolean requestStop(long g,long nowNs){
    if(g!=generation)return false;
    if(realtime&&phase==Phase.RECORDING){
      if(nowNs<lastClock){fail(g,"录制时钟异常");return false;}
      lastClock=nowNs;
      if(frames<2){phase=Phase.CANCELLED;reason="没有足够的动态画面";return true;}
      // A true stop timestamp, bounded by the requested real recording window.
      // The final real picture remains on screen until that endpoint.
      elapsedNs=Math.min(limitNs(),Math.max((lastSampleNs/1000L+1L)*1000L,nowNs-mediaStart));
    }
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
