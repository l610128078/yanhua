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
  // At nadir the forward vector has no horizontal heading. Use the
  // horizontal screen-right axis there, including when changing view mode.
  static double heading(float[] pose){
    if(pose[8]>.94f || Math.hypot(pose[2],pose[5])<=.02)
      return Math.atan2(-pose[3],pose[0]);
    return Math.atan2(-pose[2],-pose[5]);
  }

  // Stabilize just the virtual camera around straight down. A small overtilt
  // must not reverse its vertical axis. Rotate the two columns together so
  // the basis stays orthonormal, retaining the phone's yaw and lateral roll.
  static float[] phone(float[] raw,float[] out){
    if(raw[8]<=.86f || raw[7]>=.14f)return raw;
    double down=Math.atan2(raw[8],raw[7]);
    double limit=Math.toRadians(86);
    double start=Math.toRadians(82);
    if(down<=start)return raw;
    double t=Math.min(1,(down-start)/(2*(limit-start)));
    double safe=start+(limit-start)*t*(2-t);
    double blend=Math.min(1,(raw[8]-.86)/.10);
    double delta=(down-safe)*blend*blend*(3-2*blend);
    float c=(float)Math.cos(delta),s=(float)Math.sin(delta);
    for(int i=0;i<9;i+=3){
      float up=raw[i+1],back=raw[i+2];
      out[i]=raw[i];out[i+1]=up*c+back*s;out[i+2]=back*c-up*s;
    }
    return out;
  }

  void capture(float[] pose){
    yaw=heading(pose);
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
