package cn.sky.bloom;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

// DIAGNOSTIC BRANCH ONLY. Per-camera-session, never held by a global or a preference.
final class ArSaveWindow {
  final AtomicInteger inFlight = new AtomicInteger();
  volatile Arm observation; // Test-only selector pinned before each save; null is the candidate.
  void enter(){inFlight.incrementAndGet();}
  void leave(){inFlight.decrementAndGet();}
  boolean skip(boolean active, Arm arm, int mode, boolean ready, boolean movie, boolean show,
               boolean demo, boolean opening, boolean calibrating){
    return active && (arm==null || arm.gated) && mode==HorizonMask.AUTO && ready
        && !movie && !show && !demo && !opening && !calibrating;
  }
  static final class Arm {
    final boolean gated;
    final AtomicLong frames=new AtomicLong(),swaps=new AtomicLong(),reads=new AtomicLong(),
        starts=new AtomicLong(),ends=new AtomicLong(),readWallNs=new AtomicLong(),workerCpuNs=new AtomicLong();
    volatile long firstStamp,lastStamp,saveEnterNs,saveExitNs;
    Arm(boolean gated){this.gated=gated;}
    void accepted(long stamp){if(frames.getAndIncrement()==0)firstStamp=stamp;lastStamp=stamp;}
  }
}
