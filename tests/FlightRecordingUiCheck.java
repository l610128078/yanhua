package cn.sky.bloom;

import static cn.sky.bloom.FlightRecordingUi.Action.*;
import static cn.sky.bloom.FlightRecorderState.Phase.*;

/** Run independently against the exact registered recorder state; no Android or data files. */
public final class FlightRecordingUiCheck {
  private static int checks;
  private static void yes(boolean value,String name){
    checks++;if(!value)throw new AssertionError(name);
  }
  private static void hidden(FlightRecordingUi.State s,boolean hide,String name){
    FlightRecordingUi.View a=s.withHudHidden(hide).view();
    yes(a.sceneHudVisible!=hide&&a.recordingStripVisible&&!a.overlayInExport,name);
    yes(a.canStart==s.view().canStart&&a.canSave==s.view().canSave&&a.canCancel==s.view().canCancel,
        "hide cannot change action availability");
  }
  private static void blocked(FlightRecordingUi.State s,FlightRecordingUi.Action a){
    FlightRecordingUi.Decision d=s.click(a);
    yes(d.state==s&&d.command==null,"no duplicate or invalid "+a);
  }
  private static FlightRecordingUi.State begin(FlightRecorderState r,FlightRecordingUi.State s,int w,int h){
    FlightRecordingUi.Decision d=s.click(START);
    yes(d.command!=null&&d.command.action==START&&d.command.generation==s.generation,"start command carries old generation");
    s=d.state;blocked(s,START);blocked(s,SAVE);blocked(s,CANCEL);
    yes(s.observe(r.snapshot()).pending==d.command,"old state is not acceptance of new start");
    long token=r.start(w,h);yes(token>0,"recorder starts once");
    s=s.observe(r.snapshot());
    yes(s.phase==PREPARING&&s.generation==token&&s.pending==null,"authoritative preparing acknowledges start");
    yes(s.view().canCancel&&!s.view().canSave&&!s.view().canStart,"preparing cancel only");
    yes(s.rejected(d.command)==s,"late rejection cannot undo accepted request");
    yes(r.ready(token,1),"actual ready");
    s=s.observe(r.snapshot());
    yes(s.phase==RECORDING&&!s.view().canSave&&s.view().canCancel,"recording zero frames cannot save");
    return s;
  }
  private static FlightRecordingUi.State tick(FlightRecorderState r,FlightRecordingUi.State s,int frame){
    long ns=1+(frame*1_000_000_000L+29)/30;
    yes(r.due(s.generation,ns)==1,"tick "+frame);
    yes(r.submitted(s.generation,frame),"submitted "+frame);
    s=s.progress(r.snapshot());
    yes(s.frames==frame+1,"UI uses committed frames");
    return s;
  }
  private static void success(int w,int h,FlightRecordingUi.Output output){
    FlightRecorderState r=new FlightRecorderState();
    FlightRecordingUi.State s=FlightRecordingUi.initial(r.snapshot(),false);
    yes(s.view().canStart&&!s.view().showElapsed&&!s.view().showStatus,"idle");
    blocked(s,SAVE);blocked(s,CANCEL);hidden(s,true,"idle hidden HUD");
    s=begin(r,s,w,h);
    long g=s.generation;
    yes(s.view().output==output&&s.view().resolutionText.contains("30 FPS"),"locked orientation");
    for(int frame=0;frame<900;frame++){
      s=tick(r,s,frame);
      long expected=(frame+1)*1_000_000L/30;
      long seconds=expected/1_000_000L;
      yes(s.view().durationUs==((frame+1)*1_000_000L+29)/30,"exact frame duration");
      yes(s.view().elapsedText.equals(seconds<10?"00:0"+seconds:"00:"+seconds),"whole second display");
      if(frame%90==0)hidden(s,true,"recording hidden");
    }
    yes(s.view().elapsedText.equals("00:30")&&s.view().canSave,"30 seconds");
    FlightRecorderState.Snapshot old=r.snapshot();
    FlightRecordingUi.Decision d=s.withHudHidden(true).click(SAVE);
    yes(d.command.action==SAVE&&d.command.generation==g,"save command");
    s=d.state;blocked(s,SAVE);blocked(s,CANCEL);blocked(s,START);
    yes(s.observe(old).pending==d.command,"same recording snapshot doesn't clear save");
    yes(r.requestStop(g),"recorder stop");
    yes(s.progress(r.snapshot())==s,"poll cannot advance phase");
    s=s.observe(r.snapshot());
    yes(s.phase==STOPPING&&s.pending==null&&s.view().canCancel,"stopping callback");
    yes(s.observe(old)==s,"out-of-order recording snapshot");
    yes(r.saving(g),"recorder saving");s=s.observe(r.snapshot());
    yes(s.view().statusText.contains("正在保存")&&s.view().canCancel,"saving feedback");
    yes(r.saved(g),"recorder saved");FlightRecorderState.Snapshot clean=r.snapshot();
    yes(s.progress(clean)==s,"poll cannot announce premature saved");
    s=s.observe(clean);
    yes(s.view().statusText.equals("录像已保存")&&s.view().canStart&&!s.view().canCancel,"saved and ready");
    hidden(s,true,"saved HUD hidden");
    yes(r.cleanupFailed(g),"published cleanup warning");
    s=s.observe(r.snapshot());
    yes(s.phase==SAVED&&s.view().statusText.contains("清理未确认")&&s.view().canStart,"saved with warning");
    yes(s.observe(clean).view().statusText.contains("清理未确认"),"older clean notification cannot mask warning");
    s=begin(r,s,h,w);
    yes(s.generation>g&&s.view().output!=output&&s.frames==0,"new session resets output and duration");
    yes(s.observe(clean)==s,"old generation callback ignored");
  }
  private static void cancellationAndFailure(){
    FlightRecorderState r=new FlightRecorderState();FlightRecordingUi.State s=FlightRecordingUi.initial(r.snapshot(),false);
    FlightRecordingUi.Decision start=s.click(START);
    s=start.state.rejected(start.command);
    yes(s.view().canStart&&s.view().statusText.contains("无法开始"),"rejected start gives retry");
    FlightRecordingUi.Decision next=s.click(START);
    yes(next.command.requestId>start.command.requestId&&next.state.rejected(start.command)==next.state,
      "stale command rejection cannot release new pending action");
    s=next.state;long g=r.start(100,200);s=s.observe(r.snapshot());
    FlightRecordingUi.Decision cancel=s.click(CANCEL);
    s=cancel.state;blocked(s,CANCEL);
    yes(r.cancel(g),"recorder cancels preparing");
    FlightRecorderState.Snapshot cancelled=r.snapshot();
    yes(s.progress(cancelled)==s,"poll cannot announce cancelled before cleanup");
    s=s.observe(cancelled);
    yes(s.view().statusText.equals("已取消录像")&&s.view().canStart&&s.pending==null,"cancelled retry");
    yes(r.cleanupFailed(g),"cancellation cleanup failure");
    s=s.observe(r.snapshot());
    yes(s.phase==FAILED&&s.view().statusText.contains("清理未确认"),"cleanup failure replaces cancellation");
    yes(s.observe(cancelled)==s,"old cancellation not accepted over failure");
    s=begin(r,s,200,100);g=s.generation;
    FlightRecorderState.Snapshot old=r.snapshot();
    s=tick(r,s,0);
    yes(s.progress(old)==s,"older frame progress ignored");
    FlightRecordingUi.Decision stop=s.click(SAVE);s=stop.state;
    s=s.rejected(stop.command);
    yes(s.view().canSave&&s.view().statusText.contains("无法开始保存"),"rejected save allows safe retry");
    stop=s.click(SAVE);s=stop.state;
    yes(r.requestStop(g)&&r.saving(g),"go saving");
    s=s.observe(r.snapshot());
    FlightRecordingUi.Decision cancelSave=s.click(CANCEL);s=cancelSave.state;
    yes(s.rejected(stop.command)==s,"late save acknowledgement cannot release cancel");
    yes(r.cancel(g)&&!r.saved(g),"cancel save, not publish");
    s=s.observe(r.snapshot());
    yes(s.phase==CANCELLED&&s.view().canStart&&!s.view().canSave,"cancel save recovers");

    s=begin(r,s,100,200);g=s.generation;
    yes(r.fail(g,"/private/file and user information"),"arbitrary recorder failure fixture");
    s=s.observe(r.snapshot());
    yes(s.view().statusText.equals("录像失败，请重试")&&!s.view().statusText.contains("private"),"raw reason never displayed");
    yes(s.view().canStart,"failure retry");
    long retry=r.start(100,200);
    yes(r.fail(retry,FlightRecorderState.startFailure(FlightRecorderState.StartStage.EGL_CURRENT,42)),"diagnostic failure");
    s=s.observe(r.snapshot());
    yes(s.view().statusText.equals("无法准备 1080p 录像，请重试"),"friendly failure summary, no vendor diagnostic");
    yes(s.observe(new FlightRecorderState.Snapshot(retry,RECORDING,1080,1920,0,""))==s,
      "stale same-generation recording ignored");
    yes(s.observe(new FlightRecorderState.Snapshot(retry+1,RECORDING,1920,1080,FlightRecorderState.MAX_FRAMES+1,""))==s,
      "out-of-contract snapshot ignored");
    yes(s.observe(null)==s,"null callback ignored");
    blocked(s,null);
  }
  private static void maximumAndHidden(){
    FlightRecorderState r=new FlightRecorderState();
    FlightRecordingUi.State s=begin(r,FlightRecordingUi.initial(r.snapshot(),true),1280,720);
    for(int i=0;i<FlightRecorderState.MAX_FRAMES;i++)s=tick(r,s,i);
    yes(s.view().elapsedText.equals("03:00")&&s.view().durationUs==180_000_000L,"exact maximum");
    blocked(s,SAVE);yes(s.view().canCancel&&s.view().statusText.contains("时长上限"),"automatic stop remains cancellable");
    hidden(s,true,"maximum hidden");
    hidden(s,false,"maximum shown");
    yes(r.requestStop(s.generation),"auto stop");
    s=s.observe(r.snapshot());
    yes(!s.view().canSave&&s.view().canCancel,"automatic stop nonduplicated");
  }
  public static void main(String[] args){
    success(720,1280,FlightRecordingUi.Output.PORTRAIT);
    success(1280,720,FlightRecordingUi.Output.LANDSCAPE);
    cancellationAndFailure();maximumAndHidden();
    boolean rejected=false;
    try{FlightRecordingUi.initial(null,false);}catch(IllegalArgumentException expected){rejected=true;}
    yes(rejected,"bad initial snapshot rejected");
    System.out.println("FlightRecordingUiCheck PASS "+checks+" assertions; exact recorder state; both orientations, 900-frame clips, 5400-frame cap, hidden controls, duplicate requests and terminal rollback");
  }
}
