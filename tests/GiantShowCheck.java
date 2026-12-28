package cn.sky.bloom;

import java.util.Arrays;
import java.util.HashSet;
final class GiantShowCheck {
  static void ok(boolean yes,String message){if(!yes)throw new AssertionError(message);}
  static int[] options(int quality,int kind,int size,int ratio){
    int[] o=Arrays.copyOf(ArtMixCheck.settings(quality,6,4,5),56);
    o[49]=2;o[50]=o[51]=1;o[52]=2;o[53]=ratio;o[54]=kind;o[55]=size;
    o[6]=0;o[18]=2;o[38]=40;o[39]=1;o[45]=1;
    return o;
  }
  static float energy(Show s){float e=0;for(int i=0;i<s.points.limit();i+=8)e+=s.points.get(i+3)+s.points.get(i+4)+s.points.get(i+5);return e;}
  static long digest(Show s){long d=1;for(int i=0;i<s.points.limit();i+=29)d=d*31+Float.floatToIntBits(s.points.get(i));return d;}
  static void testOne(int quality,int type,int size,float fx,float fy){
    int[] o=options(quality,type,size,0),saved=o.clone();
    float[] pose=Show.upright(0,GiantShow.PITCH);
    Show s=new Show(o,pose,null);s.designs=new SparkArt[]{ArtMixCheck.art(true,0)};s.setMainArt(ArtMixCheck.art(false,0),ArtMixCheck.art(true,0));
    s.frame(0,pose,fx,fy);GiantShow g=s.giant;
    ok(g!=null&&s.totalShells==1&&s.shells.isEmpty()&&s.city==null&&s.ground==null&&!s.mainArt.launched,"one isolated show including conflicting ordinary options");
    // Even with ordinary ratio at 0, giant visible ascent follows a fixed world position.
    float t=g.start+1.9f;float[] mid=Show.upright(0,Math.atan2(g.rise(t),g.y));
    ok(s.frame(t,mid,fx,fy)>0&&s.smokeCount==0&&!g.reported,"only actual rise before flower");
    int peak=s.frame(g.burst+2.3f,pose,fx,fy);
    float lit=energy(s);ok(peak>g.count*.55f&&peak<=70000&&lit>50&&s.smokeCount<=4096,"flower visible substantial and bounded");
    float maxX=0,maxY=0;for(int i=0;i<s.points.limit();i+=8){maxX=Math.max(maxX,Math.abs(s.points.get(i)));maxY=Math.max(maxY,Math.abs(s.points.get(i+1)));}
    ok(Math.max(maxX,maxY)>.42f&&maxX<1.08f&&maxY<1.08f,"large framing");
    int actual=peak;int wide=s.frame(g.burst+2.3f,pose,fx*.55f,fy*.55f);
    ok(actual>=wide*.88f,"almost all points in original viewport");
    long a=digest(s);s.frame(g.burst+2.3f,Show.upright(Math.PI,0),fx,fy);
    ok(s.points.limit()==0,"not locked to screen");
    s.frame(g.burst+2.3f,pose,fx*.55f,fy*.55f);ok(digest(s)==a,"same world coordinates on return");
    s.frame(g.endTime()+1,pose,fx,fy);s.frame(g.endTime()+80,pose,fx,fy);
    ok(s.points.limit()==0&&s.totalShells==1&&s.giant==g,"never repeat after end");
    ok(Arrays.equals(saved,o),"ordinary preferences not changed");
    ok(Opening.writeFrame(o,0),"single show doesn't lose rise in recording");
    ok(!GiantShow.active(Opening.demoOptions(o))&&!GiantShow.active(FlowerInfo.previewOptions(o,1))&&!GiantShow.active(GroundShow.preview(o,0)),"normal preview/demo independent");
  }
  static void ratio(){
    int[][] ranges={options(1,0,1,0),options(1,0,1,2),options(1,0,1,4)};
    float[] p=Show.upright(0,.14);Show[] z=new Show[3];
    for(int i=0;i<3;i++){z[i]=new Show(ranges[i],p,null);z[i].random.setSeed(570);z[i].cityRandom.setSeed(9173);z[i].frame(.6f,p,2.4f,1.9f);}
    int[] traced=new int[3];int n=z[0].city.bursts.size();ok(n>100,"dense ratio fixture");
    for(int i=0;i<n;i++){
      CityLayer.Burst a=z[0].city.bursts.get(i);
      for(int j=0;j<3;j++){CityLayer.Burst b=z[j].city.bursts.get(i);
        ok(a.x==b.x&&a.y==b.y&&a.z==b.z&&a.time==b.time,"ratio leaves city schedule and location untouched");
        if(b.visibleAscent)traced[j]++;
      }
    }
    ok(traced[0]==0&&traced[2]==n&&traced[1]>n*.36&&traced[1]<n*.64,"ratio scales actual events");
    int m=z[0].shells.size();int[] shells=new int[3];for(int i=0;i<m;i++)for(int j=0;j<3;j++){
      Show.Shell a=z[0].shells.get(i),b=z[j].shells.get(i);
      ok(a.x==b.x&&a.y==b.y&&a.time==b.time,"ratio leaves ordinary timing/position untouched");if(b.visibleAscent)shells[j]++;
    }
    ok(shells[0]==0&&shells[2]==m&&shells[1]>m*.30&&shells[1]<m*.70,"ordinary ratio");
    System.out.printf("ratio 0/50/100 city %s, shells %s%n",Arrays.toString(traced),Arrays.toString(shells));
  }
  public static void main(String[] args){
    ratio();HashSet<Long> signatures=new HashSet<>();
    for(int kind=1;kind<GiantShow.names.length;kind++){
      for(int quality=0;quality<3;quality++){
        testOne(quality,kind,1,2.4f,1.15f);
        testOne(quality,kind,2,1.2f,2.5f);
      }
      int[] o=options(1,kind,1,4);float[] p=Show.upright(0,GiantShow.PITCH);Show s=new Show(o,p,null);
      s.frame(0,p,2.4f,1.9f);s.frame(s.giant.burst+2.6f,p,2.4f,1.9f);
      signatures.add(digest(s));System.out.println("giant visual "+GiantShow.names[kind]+" points="+s.points.limit()/8);
    }
    ok(signatures.size()==GiantShow.names.length-1,"all distinct visuals");
    int[] opts=options(2,4,2,4);opts[5]=opts[48]=opts[49]=opts[50]=opts[51]=opts[52]=4;
    Show s=new Show(opts,Show.upright(0,GiantShow.PITCH),null);for(int f=0;f<70;f++)ok(s.frame(f*.2f,s.origin,2.4f,1.9f)<=70000,"max quality max trails bounded");
    System.out.println("PASS "+(GiantShow.names.length-1)+" giant profiles, 3 qualities, 2 orientations, one event, frame fit, ratio control, world anchoring, completion");
  }
}
