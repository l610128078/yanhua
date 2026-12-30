package cn.sky.bloom;

/** One startup check per launch, retained across Activity recreation. UI-thread only. */
final class LaunchNotice {
  static final String KEY="checkOnLaunch";
  static final boolean DEFAULT=true;
  static final long DURATION=5000;
  private boolean started;
  private Release pending,visible;
  private long deadline;
  private Runnable observer;

  void attach(Runnable observer){
    this.observer=observer;
    observer.run();
  }
  void detach(Runnable observer){
    if(this.observer==observer)this.observer=null;
  }

  boolean start(boolean enabled){
    if(started)return false;
    started=true;
    return enabled;
  }
  void offer(Release r,long installed,String installedName,boolean enabled){
    pending=enabled&&r!=null&&r.installable(installed,installedName)?r:null;
    if(observer!=null)observer.run();
  }
  Release show(boolean enabled,boolean idle,long now){
    if(!enabled){pending=null;dismiss();return null;}
    if(!idle||pending==null||visible!=null)return null;
    visible=pending;pending=null;deadline=now+DURATION;
    return visible;
  }
  Release accept(boolean enabled,long now){
    Release r=enabled&&now<deadline?visible:null;
    dismiss();
    return r;
  }
  // A notice on the previously selected channel must not survive a switch.
  boolean discardOtherChannel(boolean beta){
    if(pending!=null&&pending.beta()!=beta)pending=null;
    if(visible!=null&&visible.beta()!=beta){dismiss();return true;}
    return false;
  }
  void dismiss(){visible=null;}
}
