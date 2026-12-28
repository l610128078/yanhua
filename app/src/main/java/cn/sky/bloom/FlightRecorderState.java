package cn.sky.bloom;

/** Thread-safe, Android-free contract for one virtual-scene recording generation. */
final class FlightRecorderState {
  static final int FPS=30, MAX_FRAMES=180*FPS, MAX_CATCH_UP=2;
  static final long SECOND_NS=1_000_000_000L;
  enum Phase { IDLE, PREPARING, RECORDING, STOPPING, SAVING, SAVED, CANCELLED, FAILED }
  static final class Snapshot {
    final long generation; final Phase phase; final int width,height,frames; final String reason;
    Snapshot(long g,Phase p,int w,int h,int n,String r){
      generation=g;phase=p;width=w;height=h;frames=n;reason=r;
    }
    long durationUs(){return (frames*1_000_000L+FPS-1)/FPS;}
    boolean busy(){return phase==Phase.PREPARING||phase==Phase.RECORDING||phase==Phase.STOPPING||phase==Phase.SAVING;}
  }
  private long generation,origin,lastClock;
  private Phase phase=Phase.IDLE;
  private int width,height,frames;
  private String reason="";
  synchronized Snapshot snapshot(){return new Snapshot(generation,phase,width,height,frames,reason);}
  synchronized long start(int displayWidth,int displayHeight){
    if(displayWidth<=0||displayHeight<=0||snapshot().busy()||generation==Long.MAX_VALUE)return 0;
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
    int target=seconds>=180?MAX_FRAMES:(int)Math.min(MAX_FRAMES,1+seconds*FPS+(delta%SECOND_NS)*FPS/SECOND_NS);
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
    if(g!=generation||phase!=Phase.RECORDING||frame!=frames||frames>=MAX_FRAMES)return false;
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
    reason="临时录像文件未能清理";return true;
  }
  synchronized boolean is(long g,Phase expected){return g==generation&&phase==expected;}
}
