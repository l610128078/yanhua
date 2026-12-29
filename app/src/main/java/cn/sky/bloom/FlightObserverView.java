package cn.sky.bloom;

/** Pure virtual observer projection. The caller owns time, swap epochs and
 * visibility. Skip this call entirely for a hidden observer inset. */
final class FlightObserverView {
  private FlightObserverView(){}
  enum Mode { CENTERED_INSET, FREE, AUTO }

  static final class Pose {
    final double east,north,up,yaw,pitch,roll,viewScale;
    Pose(double east,double north,double up,double yaw,double pitch,double roll,double viewScale){
      if(!(Math.abs(east)<=1e6 && Math.abs(north)<=1e6 && Math.abs(up)<=1e6
          && Math.abs(yaw)<=Math.PI && Math.abs(pitch)<=Math.PI/2 && Math.abs(roll)<=Math.PI
          && viewScale>0 && viewScale<=8))throw new IllegalArgumentException("virtual pose");
      this.east=east;this.north=north;this.up=up;
      this.yaw=yaw;this.pitch=pitch;this.roll=roll;this.viewScale=viewScale;
    }
  }

  static final class Style {
    static final Style DEFAULT=new Style(0xffdc80,1200000L,false);
    final int rgb;
    final long periodUs;
    final boolean hints;
    Style(int rgb,long periodUs,boolean hints){
      if((rgb&0xff000000)!=0 || periodUs<=0)throw new IllegalArgumentException("marker style");
      this.rgb=rgb;this.periodUs=periodUs;this.hints=hints;
    }
  }

  /** Pass the actual presented pose to the swap owner. Coordinates are NDC
   * (+right,+up). A hint is a separate edge indicator, never a visible dot. */
  static final class Frame {
    final Pose pose;
    final long timeUs;
    final boolean visible,hint;
    final int rgb;
    final double x,y,radiusPx,alpha;
    Frame(Pose pose,long timeUs,boolean visible,boolean hint,int rgb,
          double x,double y,double radiusPx,double alpha){
      this.pose=pose;this.timeUs=timeUs;this.visible=visible;this.hint=hint;
      this.rgb=rgb;this.x=x;this.y=y;this.radiusPx=radiusPx;this.alpha=alpha;
    }
  }

  // AUTO uses the independent camera pose provided by the caller. No local
  // animation clock or hidden follow state. Promotion always starts in FREE.
  static Frame project(Pose observer,Pose target,Mode mode,int width,int height,long timeUs,Style style){
    if(observer==null||target==null||mode==null||style==null||width<=0||height<=0||timeUs<0)
      throw new IllegalArgumentException("observer frame");
    double e=target.east-observer.east,n=target.north-observer.north,u=target.up-observer.up;
    double horizontal=Math.hypot(e,n),distance=Math.hypot(horizontal,u);
    Pose p=observer;
    if(mode==Mode.CENTERED_INSET && distance>0){
      double yaw=horizontal==0?p.yaw:Math.atan2(e,n);
      p=new Pose(p.east,p.north,p.up,yaw,Math.atan2(u,horizontal),p.roll,p.viewScale);
    }
    double sy=Math.sin(p.yaw),cy=Math.cos(p.yaw),sp=Math.sin(p.pitch),cp=Math.cos(p.pitch);
    double sr=Math.sin(p.roll),cr=Math.cos(p.roll);
    double forward=sy*e+cy*n,right=cy*e-sy*n,vertical=cp*u-sp*forward;
    double depth=cp*forward+sp*u;
    double focal=Math.min(width,height)*.5*p.viewScale;
    double x=(cr*right+sr*vertical)*(2*focal/width);
    double y=(cr*vertical-sr*right)*(2*focal/height);
    if(mode==Mode.CENTERED_INSET){x=y=0;depth=distance;}
    boolean visible=depth>=5 && Math.abs(x)<=depth && Math.abs(y)<=depth;
    double pulse=.65+.35*Math.cos(2*Math.PI*((timeUs%style.periodUs)/(double)style.periodUs));
    if(visible){
      double radius=Math.min(12,Math.max(1.5,2*focal/depth));
      return new Frame(p,timeUs,true,false,style.rgb,x/depth,y/depth,radius,pulse);
    }
    // Behind the camera retain the turn direction instead of mirroring it.
    double edge=Math.max(Math.abs(x),Math.abs(y));
    if(style.hints && mode!=Mode.CENTERED_INSET && distance>=5 && edge>1e-10)
      return new Frame(p,timeUs,false,true,style.rgb,.9*x/edge,.9*y/edge,0,.45*pulse);
    return new Frame(p,timeUs,false,false,style.rgb,0,0,0,0);
  }
}
