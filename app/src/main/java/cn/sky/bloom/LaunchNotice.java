package cn.sky.bloom;

/** One startup check per main activity. All transitions run on the UI thread. */
final class LaunchNotice {
  static final String KEY="checkOnLaunch";
  static final boolean DEFAULT=true;
  static final long DURATION=5000;
  private boolean started;
  private Release pending,visible;
  private long deadline;

  boolean start(boolean enabled){
    if(started)return false;
    started=true;
    return enabled;
  }
  void offer(Release r,long installed,boolean enabled){
    pending=enabled&&r!=null&&r.newer(installed)?r:null;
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
  void dismiss(){visible=null;}
}
