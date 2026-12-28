package cn.sky.bloom;

import java.util.Random;

/** Optional custom-art center placement in the fictional scene, independent of lens zoom. */
final class ArtDistance {
  static final int MODE=65,MIN=66,MAX=67,SIZE=68;
  static final int LOW=50,HIGH=3200,STEP=25,DEFAULT_MIN=200,DEFAULT_MAX=1200;
  static final int INHERIT=0,CIRCLE=1,FRONT=2;
  static final String[] directions={"跟随整体方位","360° 环绕","不环绕"};
  static int bounded(int n){return Math.max(LOW,Math.min(HIGH,n));}
  static boolean enabled(int[] a){return a.length>=SIZE&&a[MODE]==1;}
  static int min(int[] a){return a.length<SIZE?DEFAULT_MIN:Math.min(bounded(a[MIN]),bounded(a[MAX]));}
  static int max(int[] a){return a.length<SIZE?DEFAULT_MAX:Math.max(bounded(a[MIN]),bounded(a[MAX]));}
  static void normalize(int[] a){
    if(a.length<SIZE)return;
    int l=min(a),h=max(a);a[MIN]=l;a[MAX]=h;
    a[MODE]=enabled(a)?1:0;
  }
  static String label(int[] a){return enabled(a)?min(a)+"–"+max(a)+" 米":"自动 · 随普通编排";}
  static float choose(int[] a,Random random){
    if(!enabled(a))return Float.NaN;
    int l=min(a),h=max(a);return l==h?l:l+(h-l)*random.nextFloat();
  }
  static double angle(int[] a,SparkArt art,double heading,Random random){
    if(art.azimuth==INHERIT)return Double.NaN;
    int coverage=Observation.value(a,13,0,5);
    double span=art.azimuth==CIRCLE?360:coverage==0?67:coverage==1?90:180;
    double angle=heading+Math.toRadians(span)*(random.nextDouble()-.5);
    return Observation.bearing(a,heading,angle,art.azimuth==CIRCLE);
  }
  static double mainAngle(int[] a,SparkArt art,double heading,float x,float y){
    if(art.azimuth!=FRONT||Math.hypot(x,y)<.001)return Double.NaN;
    int coverage=Observation.value(a,13,0,5);
    double limit=Math.toRadians(coverage==0?33.5:coverage==1?45:90);
    double delta=Math.atan2(x,y)-heading;
    delta=Math.atan2(Math.sin(delta),Math.cos(delta));
    return heading+Math.max(-limit,Math.min(limit,delta));
  }
  static final class Position {
    final float x,y,z;
    Position(float x,float y,float z){this.x=x;this.y=y;this.z=z;}
  }
  static Position place(int[] a,double heading,float x,float y,float z,float target,double angle){
    if(!Float.isFinite(target)&&!Double.isFinite(angle))return new Position(x,y,z);
    double h=Math.hypot(x,y),d=Math.hypot(h,z);
    if(!Float.isFinite(target))target=(float)d;
    if(target<.001f)return new Position(x,y,z);
    if(!Double.isFinite(angle))angle=h<.001?heading:Math.atan2(x,y);
    double pitch=d<.001?Math.PI/4:Math.atan2(z,h);
    // Leave room above the fictional ground surface (including the changing
    // launch-origin offset). The viewing distance remains exactly the radius.
    double floor=(Observation.mode(a)==Observation.MOUNTAIN?27:0)-Observation.eye(a)+5;
    if(Math.sin(pitch)*target<floor)pitch=Math.asin(Math.max(-1,Math.min(1,floor/target)));
    double horizontal=Math.cos(pitch)*target;
    return new Position((float)(Math.sin(angle)*horizontal),(float)(Math.cos(angle)*horizontal),(float)(Math.sin(pitch)*target));
  }
  private ArtDistance(){}
}
