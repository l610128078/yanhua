package cn.sky.bloom;

class CityDensityCheck {
  static void ok(boolean v,String msg){if(!v)throw new AssertionError(msg);}
  static final class Muted extends Sound {
    int audibleCalls;
    @Override void play(float t,int id,float gain,float pan,float rate){if(gain>0)audibleCalls++;}
  }
  static boolean center(float x,float y,float z,float[] m){
    float d=-(m[2]*x+m[5]*y+m[8]*z);
    return d>5&&Math.abs(2.4f*(m[0]*x+m[3]*y+m[6]*z)/d)<1
        &&Math.abs(1.9f*(m[1]*x+m[4]*y+m[7]*z)/d)<1;
  }
  static final class Metrics {
    double total,far,low,covered;
    int samples,minimum=9999,peakPoints,peakCity,peakEvents;
    void print(String name) {
      System.out.printf("%s: visible %.1f, far %.1f, low %.1f, >=30 coverage %.1f%%, min %d, peak points %d (city %d), events %d%n",
          name,total/samples,far/samples,low/samples,100*covered/samples,minimum,peakPoints,peakCity,peakEvents);
    }
  }
  static Metrics sample(int density){
    int[] o=DensityCheck.opts(density,4,5);o[0]=0;o[3]=0;o[18]=0;o[6]=0;
    Muted mute=new Muted();
    Show show=new Show(o,Show.upright(0,.13),mute);
    show.random.setSeed(570);show.cityRandom.setSeed(9173);
    Metrics stats=new Metrics();
    for(int i=0;i<130;i++){
      float time=i*.16f;
      float[] scene=Show.upright(Math.PI/2*(i%4),Math.toRadians(new int[]{-8,3,19}[i%3]));
      int n=show.frame(time,scene,2.4f,1.9f);
      ok(n<=70000,"global particle budget");
      ok(show.smokeCount==0,"smoke off");
      stats.peakPoints=Math.max(stats.peakPoints,n);
      if(show.city!=null){
        ok(show.city.lastPoints<=CityLayer.MAX_POINTS,"city particles cap");
        ok(show.city.bursts.size()<=CityLayer.MAX_EVENTS,"city event cap");
        stats.peakCity=Math.max(stats.peakCity,show.city.lastPoints);
        stats.peakEvents=Math.max(stats.peakEvents,show.city.bursts.size());
        if(i==0)ok(show.city.lastPoints==0,"no city white anchors before any burst");
        for(CityLayer.Burst b:show.city.bursts)ok(b.range<=show.city.bound+.05,"city radius");
      }
      if(time<4.8)continue;
      for(int yaw=0;yaw<4;yaw++)for(int pitch:new int[]{-8,3,19}){
        float[] pose=Show.upright(yaw*Math.PI/2,Math.toRadians(pitch));
        int visible=0,far=0,low=0;
        for(Show.Shell b:show.shells)if(time>=b.time+.035&&time-b.time<b.life*.82f&&center(b.x,b.y,b.z,pose)){
          visible++;if(Math.hypot(b.x,b.y)>show.field*.55)far++;if(b.z<85)low++;
        }
        if(show.city!=null)for(CityLayer.Burst b:show.city.bursts)
          if(time>=b.time+.035&&time-b.time<b.life*.82f&&center(b.x,b.y,b.z,pose)){
            visible++;if(b.far())far++;if(b.z<85)low++;
          }
        stats.total+=visible;stats.far+=far;stats.low+=low;
        if(visible>=30)stats.covered++;
        stats.minimum=Math.min(stats.minimum,visible);
        stats.samples++;
      }
    }
    ok(mute.audibleCalls==0,"audio-off city must be silent");
    return stats;
  }
  static void checkWideSmoke(){
    int[] o=java.util.Arrays.copyOf(DensityCheck.opts(6,4,5),45);
    o[38]=25;o[39]=1;o[23]=1;
    float[] pose=Show.upright(0,-.11);
    for(int mode=1;mode<=2;mode++){
      o[18]=mode;
      Show s=new Show(o,pose,null);
      s.m=pose;s.fx=3*.70f;s.fy=1.38f*.70f;
      CityLayer city=new CityLayer(s,new java.util.Random(912));
      ok(s.field==1600&&city.bound==3200,"wide city fixture");
      for(int i=0;i<=480;i++)city.advance(i*.1f);
      city.smoke(48);
      ok(s.smokePoints.position()>0,"burst smoke retained");
      city.bursts.clear();
      s.smokePoints.clear();
      city.smoke(48);
      ok(s.smokePoints.position()==0,"fixed skyline haze without burst sources");
    }
    System.out.println("PASS 48s wide skyline, natural and dense smoke tied to bursts");
  }
  public static void main(String[] args){
    checkWideSmoke();
    Metrics previous=sample(5),city=sample(6);
    previous.print("Previous maximum");
    city.print("New Year's Eve city");
    ok(city.total/city.samples>previous.total/previous.samples*1.7,"meaningfully more simultaneous bursts");
    ok(city.far/city.samples>previous.far/previous.samples*1.6,"more distant bursts");
    ok(city.low/city.samples>previous.low/previous.samples*3,"horizon and below-observer accents");
    ok(city.covered/city.samples>.90,"near-continuous city coverage across viewpoints");
    ok(city.peakCity>300,"actual city light particles");
    int[] smoke=DensityCheck.opts(6,0,0);smoke[18]=2;smoke[6]=2;
    Show s=new Show(smoke,Show.upright(0,.03),new Sound());
    s.random.setSeed(31);s.cityRandom.setSeed(912);
    s.frame(0,Show.upright(0,.03),2.4f,1.9f);
    ok(s.smokeCount==0&&s.city.lastPoints==0,"no pre-burst city smoke or sparks");
    int peak=0;
    for(int i=1;i<85;i++){s.frame(i*.12f,Show.upright(0,.03),2.4f,1.9f);peak=Math.max(peak,s.smokeCount);}
    ok(peak>0&&peak<=4096,"city smoke appears and respects budget");
    ok(s.city.bound==CityLayer.DEFAULT_RANGE,"city background retains explicit fallback range");
    System.out.println("Full 360° independent city bursts, varying elevated view, bounded particles/audio, smoke only after bursts passed.");
  }
}
