package cn.sky.bloom;
import java.util.*;
/** GL-thread owner of view roles only; no simulation or separate audio. */
final class FlightDualPresentation {
  final FlightDualViewBudget rate=new FlightDualViewBudget();
  FlightDualView state;FlightSharedScene bridge;FlightDualLayers gl;
  private final int[] options;private final ArtCollection library;
  private long generation=1,sequence,input;private int lastMode=-1;
  private FlightDualView.Orientation orientation=FlightDualView.Orientation.PORTRAIT;
  boolean hideWhenLow;FlightObserverView.Style style=FlightObserverView.Style.DEFAULT;private boolean shown,effective,presented,active=true;FlightDualRecordingUi.Bounds rect;
  private final FlightDualRecordingUi recordingUi=new FlightDualRecordingUi();
  private FlightDualRecordingUi.Binding binding;
  private FlightDualRecordingUi.Output choice=FlightDualRecordingUi.Output.MAIN_ONLY;
  private Object receipt;private FlightDualRecordingUi.Binding receiptBinding;
  private long revision;boolean lastEncodedInset;long lastEncodedPts=-1;
  void choose(boolean both){
    choice=both?FlightDualRecordingUi.Output.MAIN_AND_INSET:FlightDualRecordingUi.Output.MAIN_ONLY;
    if(binding!=null&&binding.output!=choice){binding=recordingUi.select(binding,choice);clearCache();}
  }
  void invalidateBinding(){revision++;if(binding!=null)binding=recordingUi.presentationChanged(binding);}
  void finishGeneration(long g){if(g>0&&recordingUi.stopped(g)){binding=null;receiptBinding=null;}}
  void beginSample(long g){if(binding==null||binding.generation!=g){binding=recordingUi.recording(g,choice);clearCache();}}
  private int ow,oh;private Object cachedWorld;
  private FlightObserverView.Pose cachedObserver;
  private FlightDualView.Snapshot cachedReceipt;
  long actualDraws,actualComposites,mainSamples;boolean reuse,latestMainObserver;
  FlightDualPresentation(int[] o,ArtCollection lib){options=o.clone();library=lib;}
  static double angle(double v){return Math.atan2(Math.sin(v),Math.cos(v));}
  static FlightDualView.Pose pose(Flight f){
    return f.displayedPose();
  }
  static FlightObserverView.Pose obs(FlightDualView.Pose p){return new FlightObserverView.Pose(p.east,p.north,p.up,p.yaw,p.pitch,p.roll,p.viewScale);}
  static FlightDualView.Pose dual(FlightObserverView.Pose p){return new FlightDualView.Pose(p.east,p.north,p.up,p.yaw,p.pitch,p.roll,p.viewScale);}
  boolean observer(){return state!=null&&state.snapshot().primary==FlightDualView.View.OBSERVER;}
  void recreateWorld(){invalidateBinding();generation++;bridge=null;clearCache();}
  void viewport(int w,int h){
    FlightDualView.Orientation next=w>=h?FlightDualView.Orientation.LANDSCAPE:FlightDualView.Orientation.PORTRAIT;
    if(orientation!=next){invalidateBinding();orientation=next;clearCache();if(state!=null)state.setPresentation(state.snapshot().epoch,active,next);}
  }
  void foreground(boolean yes){invalidateBinding();active=yes;clearCache();if(state!=null)state.setPresentation(state.snapshot().epoch,yes,orientation);}
  void inset(FlightDualRecordingUi.Bounds bounds,int w,int h){
    boolean same=rect==null?bounds==null:bounds!=null&&rect.left==bounds.left&&rect.top==bounds.top&&rect.right==bounds.right&&rect.bottom==bounds.bottom;
    // Placement is presentation state, not an image generation. Invalidate old recording
    // receipts, never the cache/rate clock: REUSE stretches the last clean texture into
    // the new box. Its allocation changes only when poll() next authorizes DRAW.
    if(!same)invalidateBinding();
    boolean yes=bounds!=null;
    if(yes!=shown){shown=yes;clearCache();if(!yes)effective(false);}
    rect=bounds;ow=w;oh=h;if(!shown&&gl!=null)gl.releaseInset();
  }
  boolean visiblyPresented(){return effective&&presented&&gl!=null&&gl.valid;}
  private void effective(boolean value){
    if(effective==value)return;
    effective=value;presented=false;invalidateBinding();cachedWorld=null;cachedObserver=null;cachedReceipt=null;receiptBinding=null;
    if(!value&&gl!=null)gl.releaseInset();
    if(state!=null)state.setPipVisible(state.snapshot().epoch,++input,value);
  }
  void clearCache(){presented=false;rate.invalidate();cachedWorld=null;cachedObserver=null;cachedReceipt=null;if(gl!=null)gl.valid=false;}
  void release(){if(gl!=null){gl.close();gl=null;}clearCache();}
  boolean swap(){if(state==null||!shown||!visiblyPresented())return false;boolean ok=state.swap(state.snapshot().epoch,++input);if(ok){invalidateBinding();clearCache();}return ok;}
  void turn(double x,double y){
    if(!observer())return;FlightDualView.Snapshot s=state.snapshot();FlightDualView.Pose p=s.observerPose;
    state.freeObserverPose(s.epoch,++input,new FlightDualView.Pose(p.east,p.north,p.up,angle(p.yaw+x),
      Math.max(-1.52,Math.min(1.52,p.pitch+y)),p.roll,p.viewScale));
  }
  private FlightDualView.Snapshot frame(Flight f,boolean recording,long recGen){
    if(bridge==null)bridge=new FlightSharedScene(f.scene,options,library);
    FlightSharedScene.Frame frame=bridge.publish(f.snapshot());ArrayList<String> ids=new ArrayList<>(frame.events.size());for(FlightWorld.Cue c:frame.events)ids.add(c.id);
    if(f.ordinary!=null)for(FlightOrdinaryProgram.Shot q:f.ordinary.shots)if(q.startUs<=f.timeUs())ids.add(q.id);
    FlightDualView.SharedFrame stamp=new FlightDualView.SharedFrame("bay",generation,++sequence,f.timeUs(),ids,generation,true,recGen,recording);
    FlightDualView.Pose fpv=pose(f);
    if(state==null)state=new FlightDualView(stamp,new FlightDualView.FpvState(FlightDualView.FpvMode.PRESET,""+f.mode,fpv),new FlightDualView.Pose(0,-450,12,0,.23,0,1.15),effective,orientation);
    else{
      FlightDualView.Snapshot s=state.snapshot();
      if(s.primary==FlightDualView.View.FPV){
        if(f.mode==Flight.MANUAL)state.manualFpvPose(s.epoch,++input,fpv);
        else if(f.mode!=lastMode||s.fpv.mode!=FlightDualView.FpvMode.PRESET)state.selectPreset(s.epoch,++input,""+f.mode);
      }
      s=state.snapshot();if(!state.publishFrame(s.epoch,stamp,s.fpv.mode==FlightDualView.FpvMode.PRESET?fpv:null,null))throw new IllegalStateException("stale virtual frame");
    }
    lastMode=f.mode;return state.snapshot();
  }
  /** Host calls once per real scene sample, even when one projected inset comes from cache. */
  int draw(Flight f,FlightSceneRenderer main,int w,int h,FlightQuality quality,boolean reflect,boolean recording,long recGen,long nowNs){
    FlightQuality.Budget budget=quality.budget();mainSamples++;
    if(!shown&&!observer()){latestMainObserver=false;receipt=f.snapshot();return main.draw(f,w,h,budget,reflect);}
    FlightDualViewBudget.Action a=rate.poll(quality,shown,hideWhenLow,ow,oh,nowNs);reuse=a==FlightDualViewBudget.Action.REUSE;
    effective(a!=FlightDualViewBudget.Action.SKIP);
    FlightDualView.Snapshot s=frame(f,recording,recGen);latestMainObserver=s.primary==FlightDualView.View.OBSERVER;
    if(a==FlightDualViewBudget.Action.SKIP&&gl!=null&&gl.valid){gl.releaseInset();cachedWorld=null;}
    if(a==FlightDualViewBudget.Action.SKIP&&!latestMainObserver){receipt=f.snapshot();return main.draw(f,w,h,budget,reflect);}
    if(gl==null)gl=new FlightDualLayers(f.scene);
    boolean sample=a==FlightDualViewBudget.Action.DRAW;FlightProjectionFrame packet=sample||latestMainObserver?f.emitProjectionFrame(w/(float)h,budget):null;
    FlightObserverView.Pose cam=obs(s.observerPose),target=obs(pose(f));
    receipt=f.snapshot();int n;
    if(latestMainObserver){
      FlightObserverView.Frame dot=FlightObserverView.project(cam,target,FlightObserverView.Mode.FREE,w,h,f.timeUs(),style);
      n=gl.view(packet,true,dot.pose,dot,w,h,FlightProjectionFrame.LIMIT,budget,reflect);main.lastDrawBudget=budget;
    }else if(sample)n=main.prepared(f,w,h,budget,reflect);else n=main.draw(f,w,h,budget,reflect);
    if(sample){
      int sw=rate.width(),sh=rate.height();FlightObserverView.Frame dot=latestMainObserver?null:FlightObserverView.project(cam,target,FlightObserverView.Mode.CENTERED_INSET,sw,sh,f.timeUs(),style);
      gl.update(packet,!latestMainObserver,dot==null?target:dot.pose,dot,sw,sh,Math.min(36000,Math.max(2400,sw*sh/6)),budget,reflect);
      actualDraws++;receiptBinding=binding;cachedWorld=f.scene;cachedObserver=dot==null?null:dot.pose;cachedReceipt=s;
    }
    return n;
  }
  // Executed inside TimedScene after one clean main render and before the existing encoder submit.
  // A lower-rate inset is tagged only with the binding that drew it; never revive an old receipt.
  void encodeComposition(Flight f,int w,int h,long ns){
    if(binding==null||receipt==null)throw new IllegalStateException("missing producer receipt");
    FlightDualRecordingUi.View role=latestMainObserver?FlightDualRecordingUi.View.OBSERVER:FlightDualRecordingUi.View.FPV;
    FlightDualRecordingUi.Inset in=effective&&shown&&rect!=null&&gl!=null&&gl.valid&&cachedWorld==f.scene&&receiptBinding==binding?
      new FlightDualRecordingUi.Inset(binding,f.scene,latestMainObserver?FlightDualRecordingUi.View.FPV:FlightDualRecordingUi.View.OBSERVER,rect,gl):null;
    FlightDualRecordingUi.Plan p=recordingUi.take(new FlightDualRecordingUi.Presented(binding,f.scene,f.snapshot(),ns,role,receipt,in));
    if(p==null)throw new IllegalStateException("stale recording sample");
    lastEncodedPts=p.ptsNs;lastEncodedInset=p.inset!=null;
    if(lastEncodedInset)gl.composite(w,h,rect);
  }
  void composite(Flight f,int w,int h){
    if(!effective||!shown||rect==null||gl==null||!gl.valid||cachedWorld!=f.scene)return;
    gl.composite(w,h,rect);actualComposites++;
    presentedPreview();
  }
  void presentedPreview(){
    if(!effective||gl==null||!gl.valid||cachedWorld==null)return;presented=true;
    if(cachedObserver!=null&&cachedReceipt!=null){state.presentedObserverInset(cachedReceipt,dual(cachedObserver));cachedReceipt=null;}
  }
}
