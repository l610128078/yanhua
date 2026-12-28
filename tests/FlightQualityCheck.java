package cn.sky.bloom;

import java.util.Random;

/** Pure deterministic contract tests, no real-device performance claim. */
final class FlightQualityCheck {
  private static final long MS=1_000_000L,U=FlightQuality.UNKNOWN;
  private static int checks;
  private static void require(boolean ok,String why){
    checks++;if(!ok)throw new AssertionError(why);
  }
  private static void rejected(Runnable r){
    boolean rejected=false;
    try{r.run();}catch(IllegalArgumentException expected){rejected=true;}
    require(rejected,"invalid input accepted");
  }
  static final class Driver {
    long t;final FlightQuality q;
    Driver(int preset,int fps){
      q=new FlightQuality(preset,fps);
      q.observe(0,U,U,U,U,U,-1);
    }
    void frame(long delta,long interval,long cpu,long gpu,int heat){
      t+=delta;q.observe(t,interval,cpu,gpu,U,U,heat);
    }
    void badWindow(){
      for(int i=0;i<20;i++)frame(50*MS,50*MS,42*MS,30*MS,-1);
    }
    void healthyWindow(int heat){
      for(int i=0;i<60;i++)frame(16_666_667L,16_666_667L,5*MS,U,i==0?heat:-1);
    }
  }
  private static void sameExcept(FlightQuality.Budget before,FlightQuality.Budget after,int stage){
    require(after.stage==stage,"stage order "+after.stage+" != "+stage);
    require(after.reflectionEveryFrames==(stage==1?2*before.reflectionEveryFrames:before.reflectionEveryFrames),"reflection order");
    require(stage==2?after.smokePercent<before.smokePercent:after.smokePercent==before.smokePercent,"smoke order");
    require(after.farDecorationStride==before.farDecorationStride+(stage==3?1:0),"far order");
    require(stage==4?after.trailPercent<before.trailPercent:after.trailPercent==before.trailPercent,"trail order");
    require(stage==5?after.renderScalePercent<before.renderScalePercent:after.renderScalePercent==before.renderScalePercent,"scale order");
  }
  public static void main(String[] args){
    for(int p=FlightQuality.LOW;p<=FlightQuality.HIGH;p++){
      Driver d=new Driver(p,60);
      FlightQuality.Budget initial=d.q.budget();
      require(initial.preset==p&&initial.stage==0,"initial preset");
      // A single pressure window is not sufficient. Exactly two down windows.
      for(int stage=1;stage<=FlightQuality.MAX_STAGE;stage++){
        FlightQuality.Budget before=d.q.budget();
        d.badWindow();require(d.q.budget()==before,"premature degrade");
        d.badWindow();sameExcept(before,d.q.budget(),stage);
        require(d.q.budget().reflectionEveryFrames>=initial.reflectionEveryFrames
            &&d.q.budget().smokePercent<=initial.smokePercent
            &&d.q.budget().farDecorationStride>=initial.farDecorationStride
            &&d.q.budget().trailPercent<=initial.trailPercent
            &&d.q.budget().renderScalePercent<=initial.renderScalePercent,"exceeded preset");
      }
      for(int i=0;i<5;i++)d.badWindow();
      require(d.q.budget().stage==5,"stage cap");
      // 8 healthy windows to go up one stage. Neutral windows break recovery.
      for(int i=0;i<7;i++)d.healthyWindow(-1);
      require(d.q.budget().stage==5,"premature recover");
      d.healthyWindow(-1);require(d.q.budget().stage==4,"recover step");
      for(int stage=3;stage>=0;stage--){
        for(int i=0;i<8;i++)d.healthyWindow(-1);
        require(d.q.budget().stage==stage,"single recovery step");
      }
      require(d.q.budget().preset==p,"preset changed");
      // A far stride may never cull protected/hero sparks. Deterministic selection
      // by stable sample index independent of timestamps or camera state.
      for(int i=0;i<800;i++){
        require(initial.keepFarDecoration(i,true),"hero was thinned");
        require(initial.keepFarDecoration(i,false)==initial.keepFarDecoration(i,false),"unstable");
      }
      require(initial.trailSamples(0)==0&&initial.smokePuffs(0)==0,"disabled effect toggled");
      require(initial.trailSamples(1)==1&&initial.smokePuffs(1)==1,"no surviving sample");
      require(initial.internalEdge(1080)<=1080&&initial.internalEdge(1920)<=1920,"render scale oversize");
      require(initial.refreshReflection(0)&&!initial.refreshReflection(-1),"frame cadence");
      require(initial.trailSamples(Integer.MAX_VALUE)<=Integer.MAX_VALUE,"sample overflow");
    }
    Driver alternating=new Driver(FlightQuality.HIGH,60);
    for(int i=0;i<100;i++){
      long interval=i%2==0?34*MS:16_666_667L;
      alternating.frame(interval,interval,5*MS,U,-1);
    }
    require(alternating.q.budget().stage==1,"alternating overloaded frames never adapted");
    Driver spike=new Driver(FlightQuality.STANDARD,60);
    for(int k=0;k<5;k++){
      spike.frame(100*MS,100*MS,90*MS,U,-1);
      spike.healthyWindow(-1);
    }
    require(spike.q.budget().stage==0,"single spikes caused churn");

    Driver hot=new Driver(FlightQuality.HIGH,60);
    // Thermal sensor sampled sparsely in Android; retain recent real status,
    // but let stale readings expire rather than treating unknown as cool.
    hot.healthyWindow(FlightQuality.THERMAL_SEVERE);
    hot.healthyWindow(FlightQuality.THERMAL_SEVERE);
    require(hot.q.budget().stage==1,"sustained sparse thermal pressure ignored");
    for(int i=0;i<16;i++)hot.healthyWindow(FlightQuality.THERMAL_MODERATE);
    require(hot.q.budget().stage==1,"restored while thermally constrained");
    for(int i=0;i<11;i++)hot.healthyWindow(-1);
    require(hot.q.budget().stage==0,"stale thermal reading prevented recovery");
    require(hot.q.metrics().peakThermalStatus==FlightQuality.THERMAL_SEVERE,"thermal peak");
    require(hot.q.metrics().lastThermalStatus==FlightQuality.THERMAL_MODERATE,"missing overwrote observed thermal");

    Driver thirty=new Driver(FlightQuality.STANDARD,30);
    Driver sixty=new Driver(FlightQuality.STANDARD,60);
    for(int i=0;i<66;i++){
      thirty.frame(33_333_334L,33_333_334L,8*MS,U,-1);
      sixty.frame(33_333_334L,33_333_334L,8*MS,U,-1);
    }
    require(thirty.q.budget().stage==0&&sixty.q.budget().stage==1,"target FPS not respected");
    // Measurements can be collected without changing user-chosen render budget.
    sixty.q.setAdaptive(false);
    for(int i=0;i<10;i++)sixty.badWindow();
    require(sixty.q.budget().stage==0,"user-disabled adaptation");
    require(sixty.q.metrics().estimatedMissedFrames>0,"no drop measurement");
    sixty.q.setAdaptive(true);sixty.frame(50*MS,50*MS,42*MS,30*MS,-1);sixty.badWindow();
    require(sixty.q.budget().stage==0,"disabled history leaked into decisions");
    sixty.badWindow();require(sixty.q.budget().stage==1,"adaptation not restored");
    sixty.q.setPreset(FlightQuality.LOW);require(sixty.q.budget().stage==1&&sixty.q.budget().preset==0,"preset ceiling lost");
    sixty.q.setTargetFps(30);
    require(sixty.q.targetFps()==30&&sixty.q.budget().stage==1,"target reset budget");
    long before=sixty.q.metrics().estimatedMissedFrames;
    sixty.q.resetTiming();
    sixty.frame(9_000*MS,9_000*MS,5*MS,U,-1);
    require(sixty.q.metrics().estimatedMissedFrames==before,"background counted as drop");
    require(sixty.q.budget().stage==1,"background changed stage");

    FlightQuality q=new FlightQuality(1,30);
    require(q.metrics().gpuCount==0&&q.metrics().meanGpuNs==-1&&q.metrics().peakGpuNs==-1
        &&q.metrics().lastJavaHeapBytes==-1&&q.metrics().lastThermalStatus==-1,"invented metrics");
    q.observe(1,U,2*MS,U,100,200,0);
    q.observe(33_333_335L,33_333_334L,8*MS,10*MS,120,190,2);
    FlightQuality.Metrics m=q.metrics();
    require(m.sampleCount==2&&m.intervalCount==1&&m.cpuCount==2&&m.gpuCount==1
        &&m.meanGpuNs==10*MS&&m.peakGpuNs==10*MS&&m.meanCpuNs==5*MS,"separate timing metrics");
    require(m.firstJavaHeapBytes==100&&m.lastJavaHeapBytes==120&&m.peakJavaHeapBytes==120&&m.firstNativeHeapBytes==200&&m.lastNativeHeapBytes==190
        &&m.peakNativeHeapBytes==200&&m.thermalSampleCount==2,"memory/thermal metrics");
    require(!q.observe(33_333_335L,33_333_334L,8*MS,10*MS,120,190,2),"duplicate changed budget");
    require(q.metrics().sampleCount==2,"duplicate metrics");
    rejected(()->q.observe(1,33_333_334L,8*MS,10*MS,0,0,0));
    rejected(()->q.observe(90*MS,0,8*MS,10*MS,0,0,0));
    rejected(()->q.observe(90*MS,33_333_334L,-2,10*MS,0,0,0));
    rejected(()->q.observe(90*MS,33_333_334L,8*MS,10*MS,0,0,10));
    rejected(()->q.setPreset(-2));rejected(()->q.setTargetFps(0));
    rejected(()->q.budget().trailSamples(-1));rejected(()->q.budget().internalEdge(0));
    require(q.metrics().sampleCount==2&&q.budget().stage==0,"rejected sample changed state");
    // No valid interval means no recovery even with a long sequence of absent readings.
    Driver unknown=new Driver(2,60);unknown.badWindow();unknown.badWindow();
    for(int i=0;i<1000;i++)unknown.frame(16_666_667L,U,U,U,-1);
    require(unknown.q.budget().stage==1,"unknown samples incorrectly recovered");

    // Deterministic randomized long run; budgets never leave user tier.
    Random random=new Random(992);
    Driver stress=new Driver(2,60);
    for(int i=0;i<50000;i++){
      long n=(14+random.nextInt(40))*MS;
      if(i%5000==0)stress.q.setPreset(random.nextInt(3));
      stress.frame(n,n,(2+random.nextInt(10))*MS,U,-1);
      FlightQuality.Budget b=stress.q.budget();
      require(b.stage>=0&&b.stage<=5&&b.renderScalePercent>=55&&b.renderScalePercent<=100
          &&b.keepFarDecoration(i,true),"out-of-bounds long run");
    }
    System.out.println("PASS FPV adaptive order, 2/8-window hysteresis, sparse thermal freshness, preset and FPS ceilings, timing/drop/heap metrics, lifecycle gap and 50k-sample run ("+checks+" assertions; host simulation only)");
  }
}
