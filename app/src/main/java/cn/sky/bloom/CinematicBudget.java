package cn.sky.bloom;

/**
 * Pure render-budget hint for the ordinary camera's optional cinematic layers.
 * Never feeds back into Show time, event creation, projection, flower identity,
 * primary marks, art pixels, recording size, or persisted Quality options.
 * The caller measures completed active frames; paused/idle gaps must call reset.
 */
final class CinematicBudget {
  static final int FULL=0, REDUCED=1, LEAN=2, MINIMAL=3;
  private static final long OVER_NS=600_000_000L, UNDER_NS=2_500_000_000L;
  private static final long MAX_FRAME_NS=1_000_000_000L, MAX_EVIDENCE_NS=100_000_000L;

  /** Immutable observation state; pass the latest result to sample on one render thread. */
  static final class State {
    final boolean cinematic;
    final int userQuality, stage;
    final long targetNs, streakNs;
    final int streak, samples;
    private State(boolean cinematic,int userQuality,int stage,long targetNs,
                  long streakNs,int streak,int samples) {
      this.cinematic=cinematic;this.userQuality=userQuality;this.stage=stage;
      this.targetNs=targetNs;this.streakNs=streakNs;this.streak=streak;this.samples=samples;
    }
  }

  static State reset(boolean cinematic,int quality) {
    return new State(cinematic,validQuality(quality),FULL,0,0,0,0);
  }
  private static int validQuality(int quality) {
    return quality>=Quality.LOW&&quality<=Quality.HIGH?quality:Quality.STANDARD;
  }
  private static boolean validTarget(long targetNs) {
    return targetNs>=4_000_000L&&targetNs<=100_000_000L;
  }
  /**
   * frameNs is a measured completed active render frame's elapsed cost, not
   * a requested FPS, simulation clock delta, idle gap or inferred device rating.
   * targetNs is the frame budget of the actual rendering mode (e.g. 16.67 ms).
   * Mode/tier changes clear previous pressure; invalid samples clear streaks.
   * Crossing the outer thresholds continuously and long enough changes only
   * one stage; the neutral band cancels streaks. A single stall cannot switch.
   */
  static State sample(State previous,boolean cinematic,int quality,long frameNs,long targetNs) {
    int q=validQuality(quality);
    State s=previous==null||previous.cinematic!=cinematic||previous.userQuality!=q
        ?reset(cinematic,q):previous;
    if(!cinematic)return s;
    if(!validTarget(targetNs)||frameNs<=0||frameNs>MAX_FRAME_NS)
      return new State(true,q,s.stage,0,0,0,0);
    // Drop accumulated evidence on target change (e.g. capture mode switched).
    boolean same=s.targetNs==targetNs;
    // Multiplication is safe under the validated upper bounds; no FP rounding.
    int direction=frameNs*100>targetNs*120?1:frameNs*100<targetNs*82?-1:0;
    if(direction==0||direction>0&&s.stage==MINIMAL||direction<0&&s.stage==FULL)
      return new State(true,q,s.stage,targetNs,0,0,0);
    boolean continuing=same&&s.streak==direction;
    long evidence=(continuing?s.streakNs:0)+Math.min(frameNs,MAX_EVIDENCE_NS);
    // Once the sample-count gate is satisfied, only elapsed evidence matters.
    // Saturating before addition keeps arbitrarily long valid streaks bounded.
    int minimumSamples=direction>0?8:30;
    int count=continuing?Math.min(s.samples,minimumSamples-1)+1:1;
    boolean transition=evidence>=(direction>0?OVER_NS:UNDER_NS)&&count>=minimumSamples;
    if(transition)return new State(true,q,s.stage+direction,targetNs,0,0,0);
    return new State(true,q,s.stage,targetNs,evidence,direction,count);
  }

  /**
   * Limits for optional NEW cinematic work only, each at or below the cap
   * provided by the existing user quality setting. Primary geometry/trails
   * must remain in their normal draw path, never passed as optional extras.
   * Default/disabled callers must bypass new effects and the hints entirely;
   * identity caps below additionally make accidental use a no-op.
   */
  static final class Limits {
    final int smoke,decorativeEmbers,extraTrailSamples,extraGlowPasses;
    final int smokeStride,emberStride,extraTrailStride;
    private Limits(int smoke,int decorativeEmbers,int extraTrailSamples,
                   int extraGlowPasses,int smokeStride,int emberStride,int extraTrailStride) {
      this.smoke=smoke;this.decorativeEmbers=decorativeEmbers;this.extraTrailSamples=extraTrailSamples;
      this.extraGlowPasses=extraGlowPasses;this.smokeStride=smokeStride;
      this.emberStride=emberStride;this.extraTrailStride=extraTrailStride;
    }
  }
  /** All caps already account for the user tier. Never raise one of them. */
  static Limits limits(State state,int smokeCap,int emberCap,int extraTrailCap,int glowCap) {
    int stage=state==null||!state.cinematic?FULL:state.stage;
    int smokeStride=stage==FULL?1:stage==REDUCED?2:stage==LEAN?3:4;
    int emberStride=stage<=REDUCED?1:stage==LEAN?2:4;
    int trailStride=stage<=LEAN?1:2;
    // Reduce smoke first, then decorative extras, finally optional glow passes.
    // Ceil avoids erasing a sparse decoration set just because it has one item.
    return new Limits(ceilDiv(smokeCap,smokeStride),ceilDiv(emberCap,emberStride),
        ceilDiv(extraTrailCap,trailStride),stage==MINIMAL?0:Math.max(0,glowCap),
        smokeStride,emberStride,trailStride);
  }
  private static int ceilDiv(int cap,int divisor) {
    int n=Math.max(0,cap);return n/divisor+(n%divisor==0?0:1);
  }
  /**
   * Stable optional selection: use a decoration's fixed ordinal (not the
   * current filtered array index or RNG). Respect the corresponding hard cap
   * as well. The same stage and ordinal always select identically.
   */
  static boolean keepOptional(long ordinal,int stride) {
    return ordinal>=0&&stride>0&&ordinal%stride==0;
  }
  private CinematicBudget(){}
}
