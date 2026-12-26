package cn.sky.bloom;

import java.util.Arrays;

final class TargetRangeCheck {
  static void check(boolean ok,String message){
    if(!ok)throw new AssertionError(message);
  }
  static Show scene(int[] o){
    float[] pose=Show.upright(0,Show.elevation(o));
    Show s=new Show(o,pose,null);
    s.random.setSeed(67);
    s.cityRandom.setSeed(67);
    s.frame(0,pose,2,1.5f);
    return s;
  }
  public static void main(String[] args){
    int count=0;
    for(int mode=0;mode<5;mode++){
      int[] o=Arrays.copyOf(ObservationCheck.opts(mode,1),40);
      for(int height=0;height<Observation.HEIGHTS[mode].length;height++){
        o[Observation.heightKey(o)]=height;
        for(int pitch=0;pitch<=3;pitch++){
          o[14]=pitch;
          for(int radius:new int[]{0,1}){
            o[15]=radius;
            Show s=scene(o);
            Show.Shell h=s.shells.get(0);
            double r=Math.hypot(h.x,h.y),actual=Math.toDegrees(Math.atan2(h.z,r));
            check(Math.abs(actual-Math.toDegrees(Show.elevation(o)))<.1,"guide "+mode+"/"+height+"/"+pitch);
            if(pitch>0&&!Show.adjusted(o))check(Math.abs(actual-(45+15*pitch))<.1,"fixed angle");
            if(mode==Observation.RIVER)check(r>=260,"opposite bank");
            if(mode==Observation.ROOF&&pitch>0)check(!Show.adjusted(o),"roof tilt");
            if(mode==Observation.MOUNTAIN&&height>=2&&pitch>0)
              check(actual<=0&&Show.adjusted(o),"below eye fallback");
            count++;
          }
        }
      }
    }
    for(int level:new int[]{5,6})for(int radius:new int[]{0,1})for(int extend:new int[]{0,1}){
      int[] o=Arrays.copyOf(ObservationCheck.opts(Observation.MOUNTAIN,1),40);
      o[15]=radius;o[Density.KEY]=level;o[Density.FAR_KEY]=extend;
      Show s=scene(o);
      check((s.city!=null)==(radius>0||extend==1),"city switch");
      if(radius>0)for(NearLayer.Station n:s.near.sites)check(n.range<=300,"ground radius");
      if(radius==0)check(s.shells.size()==1,"no extra district shells");
      if(s.city==null)continue;
      float max=0;
      for(int step=1;step<=20;step++){
        s.city.advance(step*.1f);
        for(CityLayer.Burst b:s.city.bursts)max=Math.max(max,b.range);
      }
      check(max>0&&max<=(extend==1?Density.farLimit(o):300),"city radius");
      check((max>300)==(extend==1),"independent extension");
    }
    System.out.println("PASS "+count+" target projections, both city levels and independent radius controls");
  }
}
