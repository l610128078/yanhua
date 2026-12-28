package cn.sky.bloom;

/** Run independently of shared checks until the integration owner registers this entrypoint. */
public class FlightRecorderCheck {
  static int checks;
  static void check(boolean good,String name){checks++;if(!good)throw new AssertionError(name);}
  public static void main(String[] args){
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
