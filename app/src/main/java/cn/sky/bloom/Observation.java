package cn.sky.bloom;

/** Synthetic observer relative to a virtual firing region; never uses GPS or altitude sensors. */
final class Observation {
  static final int KEY=25,GROUND=0,ROOF=1,MOUNTAIN=2,RIVER=3,CUSTOM=4;
  static final int GROUND_HEIGHT=26,ROOF_HEIGHT=27,MOUNTAIN_HEIGHT=28,RIVER_HEIGHT=29,CUSTOM_HEIGHT=30,CUSTOM_RANGE=31;
  static final String[] names={"地面","楼顶","山顶","江畔","自定义"};
  static final float[][] HEIGHTS={{1.5f,3,6,10},{30,60,90,120,180},{100,200,300,500,800},{1.5f,3,6,10},{1.5f,10,30,60,100,200,300,500,800}};
  static final int[] DEFAULT_HEIGHT={0,1,2,0,1};
  static final float[] RANGES={100,200,300,450,800,1200,1600};
  static int value(int[] o,int key,int fallback,int max){return o.length>key&&o[key]>=0&&o[key]<max?o[key]:fallback;}
  static int mode(int[] o){return value(o,KEY,GROUND,names.length);}
  static int heightKey(int[] o){return GROUND_HEIGHT+mode(o);}
  static float eye(int[] o){
    int m=mode(o);return HEIGHTS[m][value(o,GROUND_HEIGHT+m,DEFAULT_HEIGHT[m],HEIGHTS[m].length)];
  }
  static float mainRange(int[] o,float ordinary){
    return mode(o)==CUSTOM?RANGES[value(o,CUSTOM_RANGE,2,RANGES.length)]:ordinary;
  }
  static float relativeGround(int[] o,float x,float y,double heading){
    float terrain=0;
    if(mode(o)==MOUNTAIN){
      float range=(float)Math.hypot(x,y);
      // A deterministic virtual valley-floor height field, NOT a measured terrain map.
      terrain=(float)(18*Math.sin(x*.004)*Math.cos(y*.003)+9*Math.cos((x+y)*.008));
      terrain*=Math.min(1,range/100f);
    }
    return terrain-eye(o);
  }
  static double bearing(int[] o,double heading,double requested){
    return bearing(o,heading,requested,o.length>13&&o[13]>=3);
  }
  static double bearing(int[] o,double heading,double requested,boolean fullCircle){
    if(mode(o)!=RIVER||fullCircle)return requested;
    double delta=Math.atan2(Math.sin(requested-heading),Math.cos(requested-heading));
    // Partial panoramas stay across the water. An explicit full ring takes priority.
    return heading+delta*.25;
  }
  static float range(int[] o,float requested){
    return mode(o)==RIVER?Math.max(260,requested):Math.max(0,requested);
  }
  static String[] heights(int mode){
    String[] a=new String[HEIGHTS[mode].length];
    for(int i=0;i<a.length;i++)a[i]=(HEIGHTS[mode][i]==1.5f?"1.5":Integer.toString((int)HEIGHTS[mode][i]))+" 米";
    return a;
  }
  static String[] ranges(){
    String[] a=new String[RANGES.length];for(int i=0;i<a.length;i++)a[i]=(int)RANGES[i]+" 米";return a;
  }
  private Observation(){}
}
