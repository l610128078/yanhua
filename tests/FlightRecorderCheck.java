package cn.sky.bloom;

/** Run independently of shared checks until the integration owner registers this entrypoint. */
public class FlightRecorderCheck {
  static int checks;
  static void check(boolean good,String name){checks++;if(!good)throw new AssertionError(name);}
  static void realtime(){
    FlightRecorderState s=new FlightRecorderState();long g=s.start(1080,1920,900,true);
    check(s.ready(g,20_000_000L),"real prepared");
    long start=24_000_000L;
    long[] times={0,368_429_000L,412_000_000L,800_000_000L,3_410_000_000L,28_000_000_000L,29_900_000_000L};
    for(int i=0;i<times.length;i++){
      check(s.due(g,start+times[i])==1,"slow real callback "+i);
      check(s.proposedPtsNs(g)==times[i],"actual EGL timestamp "+i);
      check(s.submitted(g,i),"single actual commit "+i);
      check(!s.submitted(g,i+1)&&s.due(g,start+times[i])==0,"no fabricated picture "+i);
      check(s.snapshot().durationUs()==times[i]/1000L,"real duration not frame count");
    }
    check(s.due(g,start+32_000_000_000L)==0&&s.snapshot().atLimit(),"no stale replay after deadline");
    check(s.requestStop(g,start+32_000_200_000L)&&s.saving(g),"real save");
    FlightRecorderState.Snapshot a=s.snapshot();
    check(a.realtime&&a.frames==times.length&&a.durationUs()==30_000_000L&&a.audioSamples(44100)==1_323_000,"shared end independent of fps");
    check(s.saved(g)&&!s.cancel(g),"published immutable");
    // Near-target rates exercise the fractional phase: 31 Hz must not collapse to 15.5.
    for(double hz:new double[]{30,30.01,30.9,31,32,40,50,59.94,60,90,120,144,240}){
      FlightRecorderState high=new FlightRecorderState();long h=high.start(1080,1920,900,true);
      check(high.ready(h,0),"high rate ready");
      long prev=-1;int frames=0;
      for(int n=0;n<hz*30;n++){
        long wall=(long)(n*1_000_000_000.0/hz);if(wall>=30_000_000_000L)break;
        int due=high.due(h,wall);check(due>=0&&due<=1,"one actual callback max");
        if(due==1){long pts=high.proposedPtsNs(h);check(pts==wall&&pts>prev,"PTS never snapped to grid");prev=pts;
          check(high.submitted(h,frames++),"high rate commit");}
      }
      check(frames<=900&&frames>=895,"reasonable target cap at "+hz+"Hz: "+frames);
      check(high.due(h,30_000_000_000L)==0&&high.snapshot().atLimit(),"stop at deadline");
    }
    // Small, repeatable frame cadence jitter plus near-simultaneous callbacks; stays
    // monotonic, uses real observations, no two emissions in a slot and no debt burst.
    for(int hz:new int[]{31,32,40,50,60,120}){
      FlightRecorderState j=new FlightRecorderState();long h=j.start(100,200,900,true);check(j.ready(h,0),"jitter ready");
      long tick=1_000_000_000L/hz,wall=0,slot=-1,prev=-1;int count=0;
      java.util.Random random=new java.util.Random(20261229L+hz);
      while(wall<30_000_000_000L){
        for(long now:new long[]{wall,wall+40_000L}){
          int due=j.due(h,now);check(due>=0&&due<=1,"jitter due");
          if(due==1){
            long actual=j.proposedPtsNs(h),bin=(actual+1000)*30/1_000_000_000L;
            check(actual==now&&bin>slot&&(prev<0||actual-prev>=1_000_000_000L/120),"one real picture in distinct slot without burst");
            check(j.submitted(h,count++),"jitter commit");prev=actual;slot=bin;
          }
        }
        wall+=tick+random.nextInt(1000001)-500000;
      }
      check(count>=885&&count<=900,"bounded target-stream jitter "+hz+"Hz: "+count);
    }
    FlightRecorderState m=new FlightRecorderState();long q=m.start(12,30,5400,true);
    check(m.ready(q,100)&&m.due(q,101)==1&&m.submitted(q,0),"manual start");
    check(m.due(q,1_000_000_101L)==1&&m.submitted(q,1),"manual second");
    check(m.requestStop(q,3_410_000_101L)&&m.snapshot().durationUs()==3_410_000&&m.saving(q),"manual real endpoint");
    check(m.snapshot().audioSamples(48_000)==163_680,"manual audio matches elapsed");
    check(m.cancel(q)&&!m.saved(q),"manual asynchronous cancel");
    long z=m.start(20,30,900,true);check(m.ready(z,0)&&m.requestStop(z,22)&&m.snapshot().phase==FlightRecorderState.Phase.CANCELLED,"zero frames non-success");
    long o=m.start(20,30,900,true);
    check(m.ready(o,0)&&m.due(o,0)==1&&m.submitted(o,0)&&m.due(o,31_000_000_000L)==0,"one real picture");
    check(m.requestStop(o,31_000_000_001L)&&!m.saving(o),"no 30s fake one-frame clip");
    long t=m.start(30,20,5400,true);check(m.ready(t,10)&&m.due(t,9)==-1&&m.snapshot().phase==FlightRecorderState.Phase.FAILED,"real rollback");
    t=m.start(30,20,5400,true);check(m.ready(t,10)&&m.due(t,Long.MAX_VALUE)==-1,"stalled without first observation");
    t=m.start(30,20,5400,true);check(m.ready(t,0)&&m.due(t,0)==1&&m.submitted(t,0),"180 start");
    check(m.due(t,9_123_456_789L)==1&&m.proposedPtsNs(t)==9_123_456_789L&&m.submitted(t,1),"9s stall no catch-up");
    check(m.due(t,Long.MAX_VALUE)==0&&m.snapshot().atLimit()&&m.snapshot().durationUs()==180_000_000L,"safe capped wall time");
    check(m.requestStop(t,Long.MAX_VALUE)&&m.saving(t)&&m.snapshot().audioSamples(44100)==180*44100,"180s exact audio endpoint");
  }
  public static void main(String[] args){
    realtime();
    FlightRecorderState s=new FlightRecorderState();
    check(s.start(0,100)==0,"invalid width");
    long g=s.start(720,1280);check(g>0,"start");
    check(s.snapshot().width==1080&&s.snapshot().height==1920,"portrait output");
    check(s.start(1280,720)==0,"double start");
    check(!s.ready(g+1,0),"stale ready");check(s.ready(g,1234),"ready");
    check(s.due(g,1234)==1,"first frame");
    check(!s.submitted(g,1),"out of order");check(s.submitted(g,0),"first commit");
    check(!s.submitted(g,0),"duplicate frame");
    check(s.due(g,1234+1_000_000)==0,"early display tick");
    check(FlightRecorderState.presentationNs(1)==33_333_333L,"PTS");
    // Ceiling maps integer ticks to the first due wall time; timestamps use floor.
    check(s.due(g,1234+33_333_333)==0,"strict tick due");
    check(s.due(g,1234+33_333_334)==1,"second due");
    check(s.submitted(g,1),"second commit");
    for(int i=2;i<900;i++){
      long ns=1234+(i*1_000_000_000L+29)/30;
      check(s.due(g,ns)==1,"tick "+i);
      check(s.submitted(g,i),"commit "+i);
      check(FlightRecorderState.presentationNs(i)>FlightRecorderState.presentationNs(i-1),"monotonic PTS");
    }
    check(s.snapshot().frames==900&&s.snapshot().durationUs()==30_000_000L,"30 seconds exact");
    check(s.requestStop(g),"stop");
    check(!s.requestStop(g),"repeat stop");check(!s.submitted(g,900),"no submit after stop");
    check(s.saving(g)&&s.saved(g),"saved");
    check(!s.cancel(g),"published cannot cancel");
    check(s.cleanupFailed(g)&&s.snapshot().phase==FlightRecorderState.Phase.SAVED&&
      !s.snapshot().reason.isEmpty(),"valid published file preserved but temp cleanup reported");
    long b=s.start(2000,1000);check(b!=g&&s.snapshot().width==1920,"next landscape");
    check(!s.fail(g,"stale error"),"stale generation");
    check(s.requestStop(b)&&s.snapshot().phase==FlightRecorderState.Phase.CANCELLED,"stop before prepare");
    check(s.cleanupFailed(b)&&s.snapshot().phase==FlightRecorderState.Phase.FAILED&&
      !s.snapshot().reason.isEmpty(),"constructor rollback failure cannot be clean cancellation");
    long c=s.start(1,1);check(s.ready(c,0),"ready square");
    check(s.due(c,33_333_334)==2,"bounded catch-up");
    check(s.submitted(c,0)&&s.submitted(c,1),"catch-up commits");
    check(s.due(c,200_000_000)==-1&&s.snapshot().phase==FlightRecorderState.Phase.FAILED,"overload fails rather than duplicate");
    long d=s.start(1,2);check(s.ready(d,1000),"clock start");
    check(s.due(d,999)==-1,"clock rollback");
    long e=s.start(2,1);check(s.ready(e,0),"saving start");
    check(s.due(e,0)==1&&s.submitted(e,0),"single frame");
    check(s.requestStop(e)&&s.saving(e),"saving");
    check(s.cancel(e)&&!s.saved(e),"cancel before publish");
    check(s.cleanupFailed(e)&&s.snapshot().phase==FlightRecorderState.Phase.FAILED,
      "cleanup failure does not masquerade as clean cancellation");
    long f=s.start(2,1);check(s.ready(f,0),"limit");
    for(int i=0;i<FlightRecorderState.MAX_FRAMES;i++){
      check(s.due(f,(i*1_000_000_000L+29)/30)==1,"limit due");
      check(s.submitted(f,i),"limit submit");
    }
    check(s.due(f,Long.MAX_VALUE)==0&&!s.submitted(f,FlightRecorderState.MAX_FRAMES),"limit cap");
    check(s.snapshot().durationUs()==180_000_000L,"limit duration");
    check(s.requestStop(f)&&s.saving(f)&&s.fail(f,"encoder"),"failure while saving");
    check(s.snapshot().phase==FlightRecorderState.Phase.FAILED,"failure terminal");
    long restart=s.start(120,240);
    String diagnostic=FlightRecorderState.startFailure(FlightRecorderState.StartStage.EGL_RECORDABLE_CONFIG,0x3009);
    check(diagnostic.equals("无法准备 1080p 录像 [EGL_RECORDABLE_CONFIG:0x3009]"),"fixed phase and numeric code");
    check(s.fail(restart,diagnostic)&&s.cleanupFailed(restart)&&s.snapshot().reason.startsWith(diagnostic),
      "start diagnostics survive cleanup failure");
    check(s.snapshot().reason.length()<100&&!s.snapshot().reason.contains("/"),"bounded non-sensitive diagnostic");
    long reset=s.start(240,120);
    check(reset>restart&&s.snapshot().reason.isEmpty(),"new generation clears diagnostic");
    FlightRecorderState quick=new FlightRecorderState();
    check(quick.start(128,72,0)==0&&quick.start(128,72,FlightRecorderState.MAX_FRAMES+1)==0,"invalid recording limit denied");
    long q=quick.start(128,72,900);check(quick.ready(q,100)&&quick.snapshot().limitFrames==900,"30s fixed limit");
    for(int i=0;i<899;i++)check(quick.due(q,100+(i*1_000_000_000L+29)/30)==1&&quick.submitted(q,i),"30s tick");
    check(quick.due(q,100+30_000_000_000L)==1&&quick.submitted(q,899),"catch-up stops at 900");
    check(quick.due(q,100+31_000_000_000L)==0&&!quick.submitted(q,900),"no 901st sample");
    check(quick.requestStop(q)&&quick.saving(q)&&quick.snapshot().durationUs()==30_000_000L,"exact stop");
    System.out.println("FlightRecorderCheck PASS "+checks+" assertions; 900 frame and duration bounds");
  }
}
