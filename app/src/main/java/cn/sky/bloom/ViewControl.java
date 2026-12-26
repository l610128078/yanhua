package cn.sky.bloom;

/** Virtual view only; real camera frames and sensor sampling remain independent. */
final class ViewControl {
  static final int KEY=22, PHONE=0, DRAG=1;
  static final double LIMIT_UP=Math.toRadians(89.5),LIMIT_DOWN=Math.toRadians(-80);
  private double yaw,pitch;
  private boolean initialized;

  static int mode(int[] options) {
    return options.length>KEY&&options[KEY]==DRAG?DRAG:PHONE;
  }
  boolean initialized(){return initialized;}
  void reset(){initialized=false;}
  void capture(float[] pose){
    yaw=Math.hypot(pose[2],pose[5])>.02
        ? Math.atan2(-pose[2],-pose[5]) : Math.atan2(-pose[3],pose[0]);
    pitch=clamp(Math.asin(Math.max(-1,Math.min(1,-pose[8]))));
    initialized=true;
  }
  private static double clamp(double angle){return Math.max(LIMIT_DOWN,Math.min(LIMIT_UP,angle));}
  void drag(float dx,float dy,int width,int height,float zoom){
    if(!initialized||width<=0||height<=0||!Float.isFinite(dx)||!Float.isFinite(dy))return;
    double scale=1/Math.max(.7,zoom);
    yaw=Math.IEEEremainder(yaw+dx/width*Math.toRadians(100)*scale,2*Math.PI);
    pitch=clamp(pitch-dy/height*Math.toRadians(100)*scale);
  }
  float[] matrix(){return Show.upright(yaw,pitch);}

  /** Slop distinguishes swipes from launch taps; any multi-touch sequence is zoom only. */
  static final class Gesture {
    private float x,y,startX,startY;
    private long start;
    private boolean active,dragging,multi;
    void begin(float px,float py,long now){x=startX=px;y=startY=py;start=now;active=true;dragging=false;multi=false;}
    void multiple(){multi=true;}
    void clear(){active=false;dragging=false;multi=false;}
    float[] move(float px,float py,float slop) {
      if(!active||multi)return null;
      if(!dragging){
        if(Math.hypot(px-startX,py-startY)<=slop)return null;
        dragging=true;
      }
      float[] d={px-x,py-y};x=px;y=py;return d;
    }
    boolean finish(float px,float py,float slop,long now){
      boolean tap=active&&!multi&&!dragging&&Math.hypot(px-startX,py-startY)<=slop&&now-start<500;
      clear();return tap;
    }
  }
}
