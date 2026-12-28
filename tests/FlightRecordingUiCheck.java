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
    yes(s.observe(new FlightRecorderState.Snapshot(retry,RECORDING,1080,1920,0,FlightRecorderState.MAX_FRAMES,""))==s,
      "stale same-generation recording ignored");
    yes(s.observe(new FlightRecorderState.Snapshot(retry+1,RECORDING,1920,1080,FlightRecorderState.MAX_FRAMES+1,FlightRecorderState.MAX_FRAMES,""))==s,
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
  private static FlightRecorderState.Snapshot synthetic(long g,FlightRecorderState.Phase p,int frames,String why){
    return limited(g,p,frames,FlightRecorderState.MAX_FRAMES,why);
  }
  private static void finalizedFramesAndGenerationLimit(){
    FlightRecorderState.Phase[] frozen={STOPPING,SAVING,SAVED,CANCELLED,FAILED};
    for(FlightRecorderState.Phase from:frozen){
      for(int committed:new int[]{1,900,FlightRecorderState.MAX_FRAMES-1}){
        FlightRecordingUi.State s=FlightRecordingUi.initial(synthetic(5,from,committed,""),false);
        for(FlightRecorderState.Phase to:frozen){
          yes(s.observe(synthetic(5,to,committed+1,""))==s,"finalized frames cannot increase "+from+" -> "+to);
          yes(s.observe(synthetic(5,to,committed-1,""))==s,"finalized frames cannot decrease "+from+" -> "+to);
        }
      }
    }
    FlightRecordingUi.State s=FlightRecordingUi.initial(synthetic(7,RECORDING,899,""),true);
    s=s.observe(synthetic(7,STOPPING,900,""));
    yes(s.phase==STOPPING&&s.frames==900,"first stopping callback can include frames missed by UI poll");
    s=s.observe(synthetic(7,SAVING,900,""));
    yes(s.phase==SAVING&&s.frames==900&&s.view().durationUs==30_000_000L,"unchanged saving count accepted");
    s=s.observe(synthetic(7,SAVED,900,""));
    yes(s.phase==SAVED&&s.frames==900&&s.view().canStart,"unchanged saved count accepted");
    yes(s.observe(synthetic(7,SAVED,901,"录像资源清理未能确认"))==s,"mismatched warning cannot modify saved state");
    s=s.observe(synthetic(7,SAVED,900,"录像资源清理未能确认"));
    yes(s.frames==900&&s.view().statusText.contains("清理未确认"),"same-count saved cleanup warning accepted");
    yes(s.observe(synthetic(8,PREPARING,0,"")).frames==0,"new generation may reset finalized count");

    for(int n:new int[]{0,900}){
      FlightRecordingUi.State cancelled=FlightRecordingUi.initial(synthetic(9,CANCELLED,n,"已取消录制"),false);
      yes(cancelled.observe(synthetic(9,FAILED,n+1,"录像资源清理未能确认"))==cancelled,
        "mismatched cancelled cleanup callback rejected");
      s=cancelled.observe(synthetic(9,FAILED,n,"录像资源清理未能确认"));
      yes(s.phase==FAILED&&s.frames==n&&s.view().statusText.contains("清理未确认")&&s.view().canStart,
        "same-count cancelled cleanup failure remains visible");
    }

    long max=Long.MAX_VALUE;
    for(FlightRecorderState.Phase p:new FlightRecorderState.Phase[]{SAVED,CANCELLED,FAILED}){
      s=FlightRecordingUi.initial(synthetic(max,p,900,""),false);
      yes(!s.view().canStart,"max generation terminal cannot restart "+p);
      blocked(s,START);
      FlightRecordingUi.State previous=FlightRecordingUi.initial(synthetic(max-1,p,900,""),false);
      yes(previous.view().canStart&&previous.click(START).command!=null,"last available generation can start");
      s=previous.observe(synthetic(max,p,900,""));
      yes(s.generation==max&&!s.view().canStart,"max generation observed, start disabled");
      blocked(s,START);
    }
    s=FlightRecordingUi.initial(synthetic(max,RECORDING,30,""),false);
    yes(!s.view().canStart&&s.view().canSave&&s.view().canCancel,"max generation active clip can still finish");
    yes(s.click(SAVE).command!=null&&s.click(CANCEL).command!=null,"max generation save/cancel actions preserved");
  }
  private static FlightRecorderState.Snapshot limited(long g,FlightRecorderState.Phase p,int frames,int limit,String why){
    return new FlightRecorderState.Snapshot(g,p,1080,1920,frames,limit,why);
  }
  private static FlightRecordingUi.State startLimited(FlightRecorderState r,FlightRecordingUi.State s,int w,int h,int limit){
    FlightRecordingUi.Decision start=s.click(START);
    yes(start.command!=null&&start.command.generation==s.generation,"limited start command");
    blocked(start.state,START);
    long g=r.start(w,h,limit);
    yes(g>0&&r.snapshot().limitFrames==limit,"recorder chose explicit generation cap");
    s=start.state.observe(r.snapshot());
    yes(s.phase==PREPARING&&s.limitFrames==limit&&s.pending==null,"UI imports cap at preparing transition");
    yes(r.ready(g,1),"limited recording ready");
    s=s.observe(r.snapshot());
    yes(s.phase==RECORDING&&s.limitFrames==limit&&s.view().canCancel,"ready retains cap");
    return s;
  }
  private static void actualLimitsAndAutoStop(int w,int h,boolean cancelAtLimit){
    // Test the real recorder contract, not only synthesized snapshots: first a
    // 900-frame (30s) replay, then a 5400-frame (180s) ordinary generation.
    FlightRecorderState r=new FlightRecorderState();
    FlightRecordingUi.State s=FlightRecordingUi.initial(r.snapshot(),false);
    FlightRecorderState.Snapshot oldTerminal=null;
    for(int limit:new int[]{900,FlightRecorderState.MAX_FRAMES}){
      s=startLimited(r,s,w,h,limit);
      if(oldTerminal!=null)yes(s.observe(oldTerminal)==s&&s.progress(oldTerminal)==s,"old generation cap callback ignored");
      blocked(s,SAVE);yes(s.view().canCancel,"zero frames can still cancel");
      for(int i=0;i<limit-1;i++)s=tick(r,s,i);
      yes(s.frames==limit-1&&s.limitFrames==limit&&s.view().canSave&&s.view().canCancel,
        "899/5399 frame save allowed at "+limit);
      yes(!s.view().statusText.contains("时长上限"),"before limit is still recording");
      // Manual save request races with the last frame; do not emit a second
      // command, and do not encourage retry if the host rejects the stale save.
      FlightRecordingUi.Decision stop=s.click(SAVE);
      yes(stop.command!=null&&stop.command.generation==s.generation,"save accepted before cap");
      s=stop.state;
      blocked(s,SAVE);
      s=tick(r,s,limit-1);
      yes(s.limitFrames==limit&&s.frames==limit,"900/5400 final frame");
      yes(s.pending==stop.command&&!s.view().canSave&&s.view().statusText.contains("时长上限"),
        "pending save overrun cannot issue a duplicate or hide automatic stop status");
      blocked(s,SAVE);blocked(s,CANCEL);
      s=s.rejected(stop.command);
      yes(!s.view().canSave&&s.view().canCancel&&s.view().statusText.contains("时长上限"),
        "rejected late save leaves automatic stop and cancellation");
      yes(s.view().elapsedText.equals(limit==900?"00:30":"03:00")&&
        s.view().durationUs==limit*1_000_000L/30,"exact duration at this cap");
      blocked(s,SAVE);
      yes(!r.submitted(s.generation,limit),"recording state denies frame beyond cap");
      FlightRecordingUi.State initialized=FlightRecordingUi.initial(r.snapshot(),true);
      yes(initialized.limitFrames==limit&&!initialized.view().canSave&&initialized.view().canCancel&&
        initialized.view().statusText.contains("时长上限"),"initial at actual cap is safe");
      blocked(initialized,SAVE);
      hidden(s,true,"hide at generation cap");

      long g=s.generation;
      if(cancelAtLimit&&limit==900){
        FlightRecordingUi.Decision cancel=s.click(CANCEL);
        yes(cancel.command!=null&&cancel.command.generation==g,"cancel at cap available");
        s=cancel.state;blocked(s,CANCEL);
        yes(r.cancel(g),"real cap cancellation");
        FlightRecorderState.Snapshot cancelled=r.snapshot();
        yes(s.progress(cancelled)==s,"cancel terminal remains authoritative only");
        s=s.observe(cancelled);
        yes(s.phase==CANCELLED&&s.limitFrames==limit&&s.frames==limit&&s.view().canStart,"terminal cancellation cap retained");
        yes(r.cleanupFailed(g),"real cancellation cleanup failed");
        s=s.observe(r.snapshot());
        yes(s.phase==FAILED&&s.limitFrames==limit&&s.frames==limit&&s.view().statusText.contains("清理未确认"),
          "cancel cleanup failure preserves cap/count");
        yes(s.observe(cancelled)==s,"late cancellation cannot overwrite cleanup failure");
      }else{
        yes(r.requestStop(g),"recorder auto-stop");
        s=s.observe(r.snapshot());
        yes(s.phase==STOPPING&&s.limitFrames==limit&&!s.view().canSave&&s.view().canCancel,"stopping at cap");
        yes(r.saving(g),"save phase");
        s=s.observe(r.snapshot());
        yes(s.phase==SAVING&&s.frames==limit&&s.limitFrames==limit,"saving cap retained");
        yes(r.saved(g),"saved");
        FlightRecorderState.Snapshot saved=r.snapshot();
        yes(s.progress(saved)==s,"poll cannot claim save");
        s=s.observe(saved);
        yes(s.phase==SAVED&&s.limitFrames==limit&&s.frames==limit&&s.view().canStart,"saved cap retained");
        yes(r.cleanupFailed(g),"real saved cleanup warning");
        s=s.observe(r.snapshot());
        yes(s.phase==SAVED&&s.limitFrames==limit&&s.view().statusText.contains("清理未确认"),"saved cleanup warning at cap");
        yes(s.observe(saved).view().statusText.contains("清理未确认"),"stale saved cannot hide warning");
      }
      oldTerminal=r.snapshot();
    }
    s=startLimited(r,s,h,w,900);
    yes(s.limitFrames==900&&s.frames==0&&s.generation>oldTerminal.generation,"5400 → 900 cap reset");
    yes(s.observe(oldTerminal)==s,"stale old 5400 cap cannot overwrite new 900");
  }
  private static void malformedLimitsAndFixedGeneration(){
    FlightRecorderState r=new FlightRecorderState();
    FlightRecordingUi.State s=startLimited(r,FlightRecordingUi.initial(r.snapshot(),true),1080,1920,1);
    s=tick(r,s,0);
    yes(s.limitFrames==1&&s.frames==1&&!s.view().canSave&&s.view().canCancel,"valid minimum limit");
    blocked(s,SAVE);
    FlightRecorderState.Phase[] phases={PREPARING,RECORDING,STOPPING,SAVING,SAVED,CANCELLED,FAILED};
    for(FlightRecorderState.Phase p:phases){
      int n=p==PREPARING?0:1;
      FlightRecordingUi.State original=FlightRecordingUi.initial(limited(20,p,n,900,""),false);
      for(FlightRecorderState.Phase next:phases){
        yes(original.observe(limited(20,next,n,5400,""))==original,"same-generation cap cannot grow "+p+" -> "+next);
        yes(original.observe(limited(20,next,n,1,""))==original,"same-generation cap cannot shrink "+p+" -> "+next);
      }
      yes(original.progress(limited(20,RECORDING,n,5400,""))==original,"poll cannot mutate cap");
      yes(original.withHudHidden(true).limitFrames==900,"HUD visibility preserves cap");
    }
    FlightRecordingUi.State initial=FlightRecordingUi.initial(limited(20,RECORDING,899,900,""),false);
    for(FlightRecorderState.Snapshot malformed:new FlightRecorderState.Snapshot[]{
      limited(21,RECORDING,0,0,""),limited(21,RECORDING,0,-1,""),
      limited(21,RECORDING,0,FlightRecorderState.MAX_FRAMES+1,""),
      limited(21,RECORDING,901,900,""),limited(21,SAVED,900,899,"")}){
      boolean rejected=false;
      try{FlightRecordingUi.initial(malformed,false);}catch(IllegalArgumentException expected){rejected=true;}
      yes(rejected&&initial.observe(malformed)==initial,"invalid generation cap/count rejected");
    }
    yes(initial.progress(limited(20,RECORDING,900,901,""))==initial,"inconsistent cap plus new frame rejected");
    s=initial.observe(limited(20,STOPPING,900,900,""));
    yes(s.phase==STOPPING&&s.frames==900&&s.limitFrames==900,"first finalized snapshot can advance to valid cap");
    yes(s.observe(limited(20,SAVED,900,5400,""))==s,"terminal cap mismatch refused");
    s=s.observe(limited(20,CANCELLED,900,900,"已取消录制"));
    yes(s.phase==CANCELLED&&s.limitFrames==900,"same-cap cancellation accepted");
    yes(s.observe(limited(20,FAILED,900,5400,"录像资源清理未能确认"))==s,"mismatched cleanup cap denied");
    s=s.observe(limited(20,FAILED,900,900,"录像资源清理未能确认"));
    yes(s.phase==FAILED&&s.limitFrames==900&&s.view().statusText.contains("清理未确认"),"same-cap cleanup failure retained");
    s=s.observe(limited(21,PREPARING,0,5400,""));
    yes(s.limitFrames==5400&&s.frames==0,"new generation can change cap from 900 to 5400");
  }
  public static void main(String[] args){
    success(720,1280,FlightRecordingUi.Output.PORTRAIT);
    success(1280,720,FlightRecordingUi.Output.LANDSCAPE);
    cancellationAndFailure();maximumAndHidden();finalizedFramesAndGenerationLimit();
    actualLimitsAndAutoStop(1080,1920,false);actualLimitsAndAutoStop(1920,1080,true);
    malformedLimitsAndFixedGeneration();
    boolean rejected=false;
    try{FlightRecordingUi.initial(null,false);}catch(IllegalArgumentException expected){rejected=true;}
    yes(rejected,"bad initial snapshot rejected");
    System.out.println("FlightRecordingUiCheck PASS "+checks+" assertions; exact recorder state; both orientations, 900-frame clips, 5400-frame cap, hidden controls, duplicate requests and terminal rollback");
  }
}
