package cn.sky.bloom;

import java.util.Locale;

/**
 * Immutable, Android-free presentation model for the fictional sky recorder.
 *
 * This is not a recorder. The host serializes these UI reductions, dispatches only
 * emitted commands after checking their generation, and feeds actual
 * FlightRecorderState snapshots back. All view overlays belong outside the
 * encoded scene. Only the integration owner wires this model to Activity/GL,
 * the recorder listener, and gallery saving.
 */
final class FlightRecordingUi {
  enum Action { START, SAVE, CANCEL }
  enum Output { NONE, PORTRAIT, LANDSCAPE }

  /** UI request identity, not a new recording generation. */
  static final class Command {
    final Action action;
    final long requestId, generation;
    private Command(Action action,long requestId,long generation){
      this.action=action;this.requestId=requestId;this.generation=generation;
    }
  }
  static final class Decision {
    final State state;
    final Command command; // null means do not dispatch anything
    private Decision(State state,Command command){this.state=state;this.command=command;}
  }

  static final class View {
    final boolean sceneHudVisible, recordingStripVisible, overlayInExport;
    final boolean canStart,canSave,canCancel,showElapsed,showStatus;
    final String statusText,elapsedText,resolutionText,primaryLabel;
    final long durationUs;
    final Output output;
    private View(State s){
      FlightRecorderState.Phase p=s.phase;
      boolean pending=s.pending!=null;
      boolean atLimit=p==FlightRecorderState.Phase.RECORDING&&s.atLimit;
      boolean enoughFrames=s.frames>=(s.realtime?2:1);
      // Hidden scene controls must never hide the save/cancel strip. Manual
      // observation remains possible on screen when the user has not hidden HUD.
      sceneHudVisible=!s.hudHidden;
      recordingStripVisible=true;
      overlayInExport=false; // host must actually exclude overlays from recording
      // The registered recorder also rejects start once its generation saturates.
      canStart=!pending&&!busy(p)&&s.sequence<Long.MAX_VALUE&&s.generation<Long.MAX_VALUE;
      canSave=!pending&&p==FlightRecorderState.Phase.RECORDING&&
        enoughFrames&&!atLimit&&s.sequence<Long.MAX_VALUE;
      canCancel=!pending&&busy(p)&&s.sequence<Long.MAX_VALUE;
      showElapsed=p!=FlightRecorderState.Phase.IDLE;
      showStatus=p!=FlightRecorderState.Phase.IDLE||pending||!s.requestError.isEmpty();
      durationUs=s.elapsedUs;
      long seconds=durationUs/1_000_000L;
      elapsedText=String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60);
      output=s.output;
      String fps=s.realtime?" · 目标 30 FPS":" · 30 FPS";
      resolutionText=output==Output.PORTRAIT?"1080 × 1920"+fps:
        output==Output.LANDSCAPE?"1920 × 1080"+fps:"";
      primaryLabel=p==FlightRecorderState.Phase.RECORDING&&!atLimit&&(!s.realtime||enoughFrames)?"保存录像":
        busy(p)?"请稍候":"开始录像";
      if(!s.requestError.isEmpty()) statusText=s.requestError;
      else if(atLimit&&(!pending||s.pending.action==Action.SAVE))
        statusText="已达录像时长上限，正在结束…";
      else if(pending) statusText=s.pending.action==Action.START?"正在请求录像…":
        s.pending.action==Action.SAVE?"正在请求保存…":"正在请求取消…";
      else switch(p){
        case IDLE:statusText="";break;
        case PREPARING:statusText="正在准备录像…";break;
        case RECORDING:statusText=s.realtime&&!enoughFrames?"等待足够的动态画面…":"正在录像";break;
        case STOPPING:statusText="正在结束录像…";break;
        case SAVING:statusText="正在保存到相册…";break;
        case SAVED:statusText=s.feedback.isEmpty()?"录像已保存":s.feedback;break;
        case CANCELLED:statusText=s.feedback;break;
        case FAILED:statusText=s.feedback;break;
        default:throw new AssertionError(p);
      }
    }
  }

  static final class State {
    final long generation,sequence;
    final FlightRecorderState.Phase phase;
    final int frames,limitFrames;
    final long elapsedUs,limitUs;
    final boolean realtime,atLimit;
    final Output output;
    final boolean hudHidden;
    final Command pending;
    private final String feedback,requestError;
    private State(long generation,FlightRecorderState.Phase phase,int frames,int limitFrames,long elapsedUs,long limitUs,boolean realtime,boolean atLimit,Output output,
                  boolean hidden,long sequence,Command pending,String feedback,String requestError){
      this.generation=generation;this.phase=phase;this.frames=frames;this.limitFrames=limitFrames;this.output=output;
      this.elapsedUs=elapsedUs;this.limitUs=limitUs;this.realtime=realtime;this.atLimit=atLimit;
      this.hudHidden=hidden;this.sequence=sequence;this.pending=pending;
      this.feedback=feedback;this.requestError=requestError;
    }
    View view(){return new View(this);}
    State withHudHidden(boolean hide){
      return hide==hudHidden?this:new State(generation,phase,frames,limitFrames,elapsedUs,limitUs,realtime,atLimit,output,hide,sequence,pending,feedback,requestError);
    }

    /** Pure click reducer. Install the returned state before dispatching its command. */
    Decision click(Action action){
      View v=view();
      boolean allowed=action==Action.START?v.canStart:action==Action.SAVE?v.canSave:action==Action.CANCEL&&v.canCancel;
      if(!allowed)return new Decision(this,null);
      Command next=new Command(action,sequence+1,generation);
      return new Decision(new State(generation,phase,frames,limitFrames,elapsedUs,limitUs,realtime,atLimit,output,hudHidden,next.requestId,next,feedback,""),next);
    }

    /**
     * Authoritative phase updates: recorder listener or reconciled command result.
     * Do not use terminal state from frame polling: cancellation can set a phase
     * before recorder cleanup has actually finished. Use progress() for polling.
     */
    State observe(FlightRecorderState.Snapshot snapshot){
      if(!valid(snapshot)||snapshot.generation<generation)return this;
      Output nextOutput=outputOf(snapshot);
      boolean nextGeneration=snapshot.generation>generation;
      // A recording may have advanced since the last UI poll; the first finalizing
      // callback is therefore allowed to report additional committed frames.
      // Once finalizing starts, however, the recorder never commits more frames
      // in this generation. An inconsistent later callback cannot alter duration,
      // even on a legitimate cancellation-to-cleanup-failure transition.
      // The recorder chooses the limit at start (e.g. replay 900; normal 5400).
      // Like output orientation, the frame cap is immutable within a generation.
      if(!nextGeneration&&(nextOutput!=output||snapshot.limitFrames!=limitFrames||snapshot.limitUs!=limitUs||
          snapshot.realtime!=realtime||snapshot.frames<frames||snapshot.durationUs()<elapsedUs||
          finalized(phase)&&(snapshot.frames!=frames||snapshot.durationUs()!=elapsedUs)||
          !forward(phase,snapshot.phase)))return this;
      String message=feedback(snapshot);
      // Cleanup warnings are sticky within an identical terminal phase, even
      // if an older listener snapshot arrives afterwards.
      if(!nextGeneration&&snapshot.phase==phase&&
         (phase==FlightRecorderState.Phase.SAVED||phase==FlightRecorderState.Phase.FAILED)&&
         !feedback.isEmpty()&&(message.isEmpty()||feedback.contains("清理未确认")))
        message=feedback;
      Command waiting=pending;
      if(waiting!=null&&(nextGeneration||
          waiting.action==Action.SAVE&&snapshot.phase!=FlightRecorderState.Phase.RECORDING||
          waiting.action==Action.CANCEL&&!busy(snapshot.phase))) waiting=null;
      String error=nextGeneration||snapshot.phase!=phase||snapshot.frames!=frames||snapshot.durationUs()!=elapsedUs?"":requestError;
      return new State(snapshot.generation,snapshot.phase,snapshot.frames,snapshot.limitFrames,snapshot.durationUs(),snapshot.limitUs,snapshot.realtime,snapshot.atLimit(),nextOutput,hudHidden,
          sequence,waiting,message,error);
    }

    /** Only refresh recorder-produced duration; don't use polling for phase transitions. */
    State progress(FlightRecorderState.Snapshot snapshot){
      if(!valid(snapshot)||phase!=FlightRecorderState.Phase.RECORDING||
          snapshot.phase!=phase||snapshot.generation!=generation)return this;
      return observe(snapshot);
    }

    /**
     * Explicit dispatch rejection, called only when the host knows this exact
     * request did not take effect. A stale rejection never unlocks a newer click.
     * Host reconciles an authoritative actual snapshot separately via observe().
     */
    State rejected(Command command){
      if(command==null||command!=pending)return this;
      String message=command.action==Action.START?"无法开始录像，请重试":
        command.action==Action.SAVE?"无法开始保存，请重试":"无法取消录像，请重试";
      // A save requested just before the final frame can lose the race to the
      // recorder's automatic stop. Releasing that exact request must not suggest
      // a manual retry once this generation's recorded frame limit is reached.
      if(command.action==Action.SAVE&&phase==FlightRecorderState.Phase.RECORDING&&atLimit)message="";
      return new State(generation,phase,frames,limitFrames,elapsedUs,limitUs,realtime,atLimit,output,hudHidden,sequence,null,feedback,message);
    }
  }

  static State initial(FlightRecorderState.Snapshot snapshot,boolean hideHud){
    if(!valid(snapshot))throw new IllegalArgumentException("recorder snapshot");
    return new State(snapshot.generation,snapshot.phase,snapshot.frames,snapshot.limitFrames,snapshot.durationUs(),snapshot.limitUs,snapshot.realtime,snapshot.atLimit(),outputOf(snapshot),hideHud,0,null,feedback(snapshot),"");
  }
  private static boolean busy(FlightRecorderState.Phase p){
    return p==FlightRecorderState.Phase.PREPARING||p==FlightRecorderState.Phase.RECORDING||
      p==FlightRecorderState.Phase.STOPPING||p==FlightRecorderState.Phase.SAVING;
  }
  private static boolean finalized(FlightRecorderState.Phase p){
    return p==FlightRecorderState.Phase.STOPPING||p==FlightRecorderState.Phase.SAVING||
      p==FlightRecorderState.Phase.SAVED||p==FlightRecorderState.Phase.CANCELLED||
      p==FlightRecorderState.Phase.FAILED;
  }
  private static Output outputOf(FlightRecorderState.Snapshot s){
    if(s.phase==FlightRecorderState.Phase.IDLE)return Output.NONE;
    return s.width>=s.height?Output.LANDSCAPE:Output.PORTRAIT;
  }
  private static boolean valid(FlightRecorderState.Snapshot s){
    if(s==null||s.phase==null||s.generation<0||s.limitFrames<1||
       s.limitFrames>FlightRecorderState.MAX_FRAMES||s.frames<0||s.frames>s.limitFrames||s.durationUs()<0)return false;
    if(s.realtime?s.durationUs()>s.limitUs:
        s.durationUs()!=(s.frames*1_000_000L+FlightRecorderState.FPS-1)/FlightRecorderState.FPS)return false;
    if(s.phase==FlightRecorderState.Phase.IDLE)return s.generation==0&&s.width==0&&s.height==0&&s.frames==0&&s.durationUs()==0&&!s.realtime;
    if(s.generation==0||!((s.width==1080&&s.height==1920)||(s.width==1920&&s.height==1080)))return false;
    if(s.phase==FlightRecorderState.Phase.PREPARING)return s.frames==0&&s.durationUs()==0;
    if(s.phase==FlightRecorderState.Phase.STOPPING||s.phase==FlightRecorderState.Phase.SAVING||
       s.phase==FlightRecorderState.Phase.SAVED)return s.frames>=(s.realtime?2:1);
    return true;
  }
  private static boolean forward(FlightRecorderState.Phase old,FlightRecorderState.Phase next){
    if(old==next)return true;
    switch(old){
      case IDLE:return false; // only a new generation starts
      case PREPARING:return next!=FlightRecorderState.Phase.IDLE;
      case RECORDING:return next!=FlightRecorderState.Phase.IDLE&&next!=FlightRecorderState.Phase.PREPARING;
      case STOPPING:return next==FlightRecorderState.Phase.SAVING||next==FlightRecorderState.Phase.SAVED||
        next==FlightRecorderState.Phase.CANCELLED||next==FlightRecorderState.Phase.FAILED;
      case SAVING:return next==FlightRecorderState.Phase.SAVED||next==FlightRecorderState.Phase.CANCELLED||
        next==FlightRecorderState.Phase.FAILED;
      case CANCELLED:return next==FlightRecorderState.Phase.FAILED; // cleanup may subsequently fail
      default:return false;
    }
  }
  /** Do not expose raw recorder/vendor diagnostics or paths in the view. */
  private static String feedback(FlightRecorderState.Snapshot s){
    if(s.phase==FlightRecorderState.Phase.SAVED)
      return s.reason==null||s.reason.isEmpty()?"":"录像已保存；资源清理未确认";
    if(s.phase==FlightRecorderState.Phase.CANCELLED)
      return "没有可保存的画面".equals(s.reason)?"没有可保存的画面":
        "没有足够的动态画面".equals(s.reason)?"没有足够的动态画面":"已取消录像";
    if(s.phase!=FlightRecorderState.Phase.FAILED)return "";
    String reason=s.reason==null?"":s.reason;
    if(reason.equals("录像资源清理未能确认")||
        reason.startsWith("无法准备 1080p 录像 [")&&reason.endsWith("；录像资源清理未能确认"))
      return "录像失败；资源清理未确认";
    if(reason.startsWith("无法准备 1080p 录像 ["))return "无法准备 1080p 录像，请重试";
    if(reason.equals("录像未能保持 30 帧/秒")||reason.equals("录像未能持续 30 帧/秒，已停止"))
      return "录像未能保持 30 帧/秒，已停止";
    if(reason.equals("录像画面或编码未能继续，已停止"))return "录像画面或编码未能继续，已停止";
    if(reason.equals("录制时钟异常")||reason.equals("没有可保存的画面"))return reason;
    if(reason.equals("录像表面已中断")||reason.equals("录制画面已中断"))return "录制画面已中断";
    if(reason.equals("导出或相册保存失败"))return "导出或相册保存失败，请重试";
    if(reason.equals("烟花音效无法导出"))return "烟花音效无法导出";
    return "录像失败，请重试";
  }
}
