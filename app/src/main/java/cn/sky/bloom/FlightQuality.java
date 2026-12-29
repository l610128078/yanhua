package cn.sky.bloom;

/**
 * FPV-only rendering budget and measurements. No scene time, camera pose, cue,
 * sound or encoder state is owned here. The render thread calls observe()
 * with measured wall-frame interval, CPU submit time and (when available)
 * actual GPU elapsed query. Never synthesize a GPU measurement from FPS.
 */
final class FlightQuality {
  static final int LOW=0, STANDARD=1, HIGH=2, MAX_STAGE=5;
  static final long UNKNOWN=-1L;
  static final int THERMAL_UNKNOWN=-1, THERMAL_MODERATE=2, THERMAL_SEVERE=3;
  private static final long WINDOW_NS=1_000_000_000L, GAP_NS=750_000_000L;
  private static final long MAX_MEASURE_NS=10_000_000_000L, THERMAL_FRESH_NS=3_000_000_000L;
  private static final int DOWN_WINDOWS=2, UP_WINDOWS=8;

  /** Only optional rendering complexity changes. All budgets retain visible
   * cue timing, primary sparks/outline, stable centers, and output dimensions. */
  static final class Budget {
    final int preset, stage, reflectionEveryFrames, smokePercent,
        farDecorationStride, trailPercent, renderScalePercent;
    private Budget(int preset,int stage,int reflection,int smoke,int far,int trail,int scale){
      this.preset=preset;this.stage=stage;reflectionEveryFrames=reflection;
      smokePercent=smoke;farDecorationStride=far;trailPercent=trail;
      renderScalePercent=scale;
    }
    // If the user disabled reflection, caller must honor that setting too.
    boolean refreshReflection(long frame){
      return frame>=0&&frame%reflectionEveryFrames==0;
    }
    int smokePuffs(int requested){return scaled(requested,smokePercent);}
    int trailSamples(int requested){return scaled(requested,trailPercent);}
    private static int scaled(int n,int pc){
      if(n<0)throw new IllegalArgumentException("negative sample count");
      return n==0?0:Math.max(1,(int)(((long)n*pc+99)/100));
    }
    /** Use stable optional decoration index, NOT a time-varying random sample.
     * Primary, nearby and legibility-critical points must be tagged protected. */
    boolean keepFarDecoration(int stableIndex,boolean protectedPoint){
      return protectedPoint||Math.floorMod(stableIndex,farDecorationStride)==0;
    }
    /** Internal render target only; keep the parent output/encoder resolution.
     * Apply to width and height together and preserve aspect in projection. */
    int internalEdge(int edge){
      if(edge<=0)throw new IllegalArgumentException("invalid edge");
      return Math.max(1,(int)((long)edge*renderScalePercent/100));
    }
  }

  /** Snapshot on demand (not per rendered frame). Missing metrics retain -1,
   * not a fictional zero. estimatedMissedFrames is inferred from frame
   * intervals and target period, not a compositor/MediaCodec drop count. */
  static final class Metrics {
    final long sampleCount, intervalCount, cpuCount, gpuCount, estimatedMissedFrames,
        peakIntervalNs, peakCpuNs, peakGpuNs, firstJavaHeapBytes, lastJavaHeapBytes, peakJavaHeapBytes,
        firstNativeHeapBytes, lastNativeHeapBytes, peakNativeHeapBytes;
    final double meanIntervalNs, meanCpuNs, meanGpuNs;
    final int thermalSampleCount,lastThermalStatus,peakThermalStatus;
    Metrics(FlightQuality q){
      sampleCount=q.sampleCount;intervalCount=q.intervalCount;cpuCount=q.cpuCount;gpuCount=q.gpuCount;
      estimatedMissedFrames=q.estimatedMissedFrames;
      peakIntervalNs=q.peakIntervalNs;peakCpuNs=q.peakCpuNs;peakGpuNs=q.peakGpuNs;
      meanIntervalNs=mean(q.intervalSum,q.intervalCount);
      meanCpuNs=mean(q.cpuSum,q.cpuCount);meanGpuNs=mean(q.gpuSum,q.gpuCount);
      firstJavaHeapBytes=q.firstJavaHeapBytes;lastJavaHeapBytes=q.lastJavaHeapBytes;peakJavaHeapBytes=q.peakJavaHeapBytes;
      firstNativeHeapBytes=q.firstNativeHeapBytes;lastNativeHeapBytes=q.lastNativeHeapBytes;peakNativeHeapBytes=q.peakNativeHeapBytes;
      lastThermalStatus=q.lastThermalStatus;peakThermalStatus=q.peakThermalStatus;
      thermalSampleCount=q.thermalSampleCount;
    }
    private static double mean(double sum,long count){return count==0?-1:sum/count;}
  }

  private int preset,stage,targetFps;
  private boolean adaptive=true;
  private Budget budget;
  private long targetPeriodNs,lastNs=UNKNOWN,windowNs,windowMeasuredNs,windowIntervalNs;
  private long lastThermalNs=UNKNOWN;
  private int windowSamples,badSamples,goodSamples,windowIntervals,windowThermal,
      badWindows,goodWindows;
  private double windowIntervalSum;
  private long sampleCount,intervalCount,cpuCount,gpuCount,estimatedMissedFrames;
  private double intervalSum,cpuSum,gpuSum;
  private long peakIntervalNs=UNKNOWN,peakCpuNs=UNKNOWN,peakGpuNs=UNKNOWN;
  private long firstJavaHeapBytes=UNKNOWN,lastJavaHeapBytes=UNKNOWN,peakJavaHeapBytes=UNKNOWN,
      firstNativeHeapBytes=UNKNOWN,lastNativeHeapBytes=UNKNOWN,peakNativeHeapBytes=UNKNOWN;
  private int thermalSampleCount,lastThermalStatus=THERMAL_UNKNOWN,
      peakThermalStatus=THERMAL_UNKNOWN;

  FlightQuality(int preset,int targetFps){
    checkPreset(preset);checkRate(targetFps);
    this.preset=preset;this.targetFps=targetFps;targetPeriodNs=1_000_000_000L/targetFps;
    budget=makeBudget(preset,0);
  }

  private static void checkPreset(int p){
    if(p<LOW||p>HIGH)throw new IllegalArgumentException("unknown preset");
  }
  private static void checkRate(int fps){
    if(fps<15||fps>120)throw new IllegalArgumentException("invalid target FPS");
  }
  Budget budget(){return budget;}
  Metrics metrics(){return new Metrics(this);}
  int targetFps(){return targetFps;}
  boolean adaptive(){return adaptive;}

  /** A user preset is always the maximum; changing it retains the current
   * adaptation stage so a requested increase does not erase load history's cap. */
  void setPreset(int p){
    checkPreset(p);
    if(p==preset)return;
    preset=p;budget=makeBudget(p,stage);resetTiming();
  }
  void setTargetFps(int fps){
    checkRate(fps);
    if(fps==targetFps)return;
    targetFps=fps;targetPeriodNs=1_000_000_000L/fps;resetTiming();
  }
  void setAdaptive(boolean enabled){
    if(adaptive==enabled)return;
    adaptive=enabled;stage=0;budget=makeBudget(preset,stage);resetTiming();
  }

  /** Call on visibility/surface/pause/clock discontinuity, NOT on every cue.
   * Keep the selected budget and historical metric totals; reset only decision
   * windows and time baseline so background time is never counted as dropped. */
  void resetTiming(){lastNs=UNKNOWN;lastThermalNs=UNKNOWN;resetStreaks();}
  private void clearWindow(){
    windowNs=windowMeasuredNs=windowIntervalNs=0;windowSamples=badSamples=goodSamples=windowIntervals=0;
    windowIntervalSum=0;windowThermal=THERMAL_UNKNOWN;
  }
  private void resetStreaks(){clearWindow();badWindows=goodWindows=0;}

  /** Absolute monotonic nanoseconds. Unknown duration/heap/thermal = -1.
   * CPU/GPU may be zero for a genuine quantized timer value. Duplicates are
   * ignored, descending or malformed inputs throw before mutation. No per-frame
   * allocation; returns true ONLY when the budget changes. */
  boolean observe(long timestampNs,long frameIntervalNs,long cpuSubmitNs,long gpuElapsedNs,
      long javaHeapBytes,long nativeHeapBytes,int thermalStatus){
    if(timestampNs<0||frameIntervalNs==0||!duration(frameIntervalNs)
        ||!duration(cpuSubmitNs)||!duration(gpuElapsedNs)
        ||javaHeapBytes<UNKNOWN||nativeHeapBytes<UNKNOWN||thermalStatus<-1||thermalStatus>6
        ||(lastNs!=UNKNOWN&&timestampNs<lastNs))
      throw new IllegalArgumentException("invalid performance sample");
    if(lastNs==timestampNs)return false;
    long delta=lastNs==UNKNOWN?0:timestampNs-lastNs;
    lastNs=timestampNs;
    boolean discontinuity=delta==0||delta>GAP_NS||frameIntervalNs>GAP_NS;
    sampleCount++;
    if(!discontinuity&&frameIntervalNs>0){
      intervalCount++;intervalSum+=frameIntervalNs;peakIntervalNs=Math.max(peakIntervalNs,frameIntervalNs);
      long inferred=Math.max(0,Math.round((double)frameIntervalNs/targetPeriodNs)-1);
      estimatedMissedFrames=saturatingAdd(estimatedMissedFrames,inferred);
    }
    if(cpuSubmitNs>=0){cpuCount++;cpuSum+=cpuSubmitNs;peakCpuNs=Math.max(peakCpuNs,cpuSubmitNs);}
    if(gpuElapsedNs>=0){gpuCount++;gpuSum+=gpuElapsedNs;peakGpuNs=Math.max(peakGpuNs,gpuElapsedNs);}
    if(javaHeapBytes>=0){if(firstJavaHeapBytes<0)firstJavaHeapBytes=javaHeapBytes;lastJavaHeapBytes=javaHeapBytes;peakJavaHeapBytes=Math.max(peakJavaHeapBytes,javaHeapBytes);}
    if(nativeHeapBytes>=0){if(firstNativeHeapBytes<0)firstNativeHeapBytes=nativeHeapBytes;lastNativeHeapBytes=nativeHeapBytes;peakNativeHeapBytes=Math.max(peakNativeHeapBytes,nativeHeapBytes);}
    // UNKNOWN indicates no reading on this sample, not a cold device.
    if(thermalStatus>=0){
      lastThermalStatus=thermalStatus;lastThermalNs=timestampNs;peakThermalStatus=Math.max(peakThermalStatus,thermalStatus);
      if(thermalSampleCount<Integer.MAX_VALUE)thermalSampleCount++;
    }
    if(discontinuity){if(thermalStatus<0)lastThermalNs=UNKNOWN;resetStreaks();return false;}
    if(!adaptive)return false;
    windowNs+=delta;
    // No readings -> neutral, never infer recovery from absent data.
    int recentThermal=lastThermalNs>=0&&timestampNs-lastThermalNs<=THERMAL_FRESH_NS
        ?lastThermalStatus:THERMAL_UNKNOWN;
    boolean have=frameIntervalNs>0||cpuSubmitNs>=0||gpuElapsedNs>=0||recentThermal>=THERMAL_SEVERE;
    if(have){
      windowSamples++;windowMeasuredNs+=delta;
      boolean bad=recentThermal>=THERMAL_SEVERE
          ||frameIntervalNs>targetPeriodNs*1.20
          ||cpuSubmitNs>targetPeriodNs*.95
          ||gpuElapsedNs>targetPeriodNs*.95;
      boolean good=recentThermal<THERMAL_MODERATE
          &&frameIntervalNs>0&&frameIntervalNs<=targetPeriodNs*1.08
          &&(cpuSubmitNs<0||cpuSubmitNs<=targetPeriodNs*.80)
          &&(gpuElapsedNs<0||gpuElapsedNs<=targetPeriodNs*.80);
      if(bad)badSamples++;
      if(good&&!bad)goodSamples++;
      if(frameIntervalNs>0){windowIntervals++;windowIntervalSum+=frameIntervalNs;windowIntervalNs+=delta;}
      windowThermal=Math.max(windowThermal,recentThermal);
    }
    if(windowNs<WINDOW_NS)return false;
    double average=windowIntervals==0?-1:windowIntervalSum/windowIntervals;
    boolean pressure=windowSamples>=3&&windowMeasuredNs>=windowNs/2&&(badSamples*4L>=windowSamples
        ||average>targetPeriodNs*1.12);
    boolean recovery=!pressure&&windowSamples>=3&&windowIntervalNs>=windowNs*8/10
        &&goodSamples*10L>=windowSamples*9L
        &&average>0&&average<=targetPeriodNs*1.08&&windowThermal<THERMAL_MODERATE;
    clearWindow();
    if(pressure){badWindows++;goodWindows=0;}
    else if(recovery){goodWindows++;badWindows=0;}
    else{badWindows=goodWindows=0;}
    // At most one transition per decision window. Hot/slow measurements are
    // visual QoS signals, not a guarantee against thermal throttling.
    int next=stage;
    if(badWindows>=DOWN_WINDOWS){next=Math.min(MAX_STAGE,stage+1);badWindows=0;}
    else if(goodWindows>=UP_WINDOWS){next=Math.max(0,stage-1);goodWindows=0;}
    if(next==stage)return false;
    stage=next;budget=makeBudget(preset,stage);resetStreaks();return true;
  }

  private static boolean duration(long n){return n>=UNKNOWN&&n<=MAX_MEASURE_NS;}
  private static long saturatingAdd(long a,long b){return Long.MAX_VALUE-a<b?Long.MAX_VALUE:a+b;}
  private static Budget makeBudget(int p,int s){
    int[] reflection={4,2,1},smoke={45,75,100},far={3,2,1},trail={50,75,100},scale={75,90,100};
    int r=reflection[p],m=smoke[p],f=far[p],t=trail[p],z=scale[p];
    if(s>=1)r*=2;                   // 1: cheaper optional reflection cadence
    if(s>=2)m=Math.max(15,m*60/100);  // 2: smoke detail (not cue duration)
    if(s>=3)f=Math.min(6,f+1);        // 3: stable far-decoration subset
    if(s>=4)t=Math.max(20,t*60/100);  // 4: trails, keep at least one if requested
    if(s>=5)z=Math.max(55,z*80/100);  // 5: internal rendering scale only
    return new Budget(p,s,r,m,f,t,z);
  }
}
