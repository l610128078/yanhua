package cn.sky.bloom;

import java.util.Arrays;

final class AscentCheck {
  static void ok(boolean test,String message){if(!test)throw new AssertionError(message);}
  static Show scene(int quality,int density,int factor){
    int[] o=Arrays.copyOf(ArtMixCheck.settings(quality,density,4,5),49);
    o[40]=GroundShow.ORIGINAL;o[Density.FAR_KEY]=1;o[Density.CUSTOM_KEY]=factor;
    o[6]=0;o[18]=1;
    Show s=new Show(o,Show.upright(0,.12),null);
    s.cityRandom.setSeed(9173);s.cityArtRandom.setSeed(168);
    s.designs=new SparkArt[]{ArtMixCheck.art(false,0),ArtMixCheck.art(true,0)};
    s.next=Float.MAX_VALUE;
    return s;
  }
  static void pose(Show s,float x,float y,float z){
    s.m=Show.upright(Math.atan2(x,y),Math.atan2(z,Math.hypot(x,y)));
    s.fx=2.4f;s.fy=1.9f;
  }
  static void checkCity(int quality){
    Show s=scene(quality,6,40);
    s.frame(.6f,s.origin,2.4f,1.9f);
    ok(s.city.bursts.size()>100,"test dense scheduled city");
    ok(s.smokeCount==0&&s.city.visible==0&&s.city.lastDirect==0,"no pre-burst smoke, reports, or existing flowers");
    for(float flash:s.city.flash)ok(flash==0,"no pre-burst sky light");
    int normal=0,art=0,far=0,near=0;
    for(CityLayer.Burst b:s.city.bursts){
      float mid=b.start+b.ascent*.6f;
      ok(b.rising(mid)&&!b.live(mid)&&b.rising(b.start)&&!b.rising(b.time),"one rising interval then burst");
      ok(b.launchZ(b.start)==b.groundZ&&Math.abs(b.launchZ(b.time)-b.z)<.001f
          && b.launchX(b.time)==b.x&&b.launchY(b.time)==b.y,"same world endpoint");
      ok(b.launchZ(mid)>b.groundZ&&b.launchZ(mid)<b.z,"moving precursor");
      pose(s,b.x,b.y,b.launchZ(mid));
      s.points.clear();b.renderLaunch(b.start-.01f,8);ok(s.points.position()==0,"before launch invisible");
      b.renderLaunch(mid,8);
      ok(s.points.position()>=8&&s.points.position()<=64,"each centred event actual luminous trace");
      ok(Math.abs(s.points.get(0))<.001f&&Math.abs(s.points.get(1))<.001f,"projected moving head");
      ok(s.points.get(3)>s.points.get(5)*2,"warm not premature white flash");
      s.points.clear();b.renderLaunch(b.time,8);ok(s.points.position()==0,"no stale launch at burst");
      pose(s,b.x,b.y,b.z);
      b.renderVisible(b.time+.05f);ok(s.points.position()>0,"corresponding actual burst");
      if(b.design==null)normal++;else art++;
      if(b.range>1800)far++;if(b.range<750)near++;
    }
    ok(normal>0&&art>0&&far>0&&near>0,"coverage includes close/far, stock and custom");
    System.out.printf("city Q%d: %d/%d ordinary/custom, %d far and %d near all individually emit rising trace then burst%n",quality,normal,art,far,near);
  }
  static void checkShell(int quality){
    int[] o=ArtMixCheck.settings(quality,5,4,5);o[40]=GroundShow.ORIGINAL;o[18]=0;
    Show s=new Show(o,Show.upright(0,.2),null);s.random.setSeed(33);
    s.next=Float.MAX_VALUE;
    for(float range:new float[]{250,1300})for(SparkArt art:new SparkArt[]{null,ArtMixCheck.art(false,0),ArtMixCheck.art(true,0)}){
      Show.Shell h=s.new Shell(0,0,0,0,range,.8f,1,art);
      float t=-h.delay*.35f;
      pose(s,h.launchX(t),h.launchY(t),h.launchZ(t));
      s.points.clear();h.draw(h.time+t);
      ok(s.points.position()>=16,"ordinary/custom near/far ascending points");
      ok(Math.abs(s.points.get(0))<.001f&&Math.abs(s.points.get(1))<.001f,"same moving head");
      ok(s.points.get(3)>s.points.get(5)*2,"golden trace");
      pose(s,h.x,h.y,h.z);s.points.clear();h.draw(h.time+.04f);
      ok(s.points.position()>0,"same shell bursts");
    }
  }
  static double sample(int quality,int factor){
    Show s=scene(quality,6,factor);
    long visible=0,burst=0;int count=0,peak=0;
    for(int i=0;i<160;i++){
      float at=i*.1f;
      int n=s.frame(at,Show.upright(i*.065,.13),2.4f,1.9f);
      ok(n<=70000&&s.city.lastPoints<=23000&&s.smokeCount<=4096,"point ceilings");
      ok(s.city.lastLaunchVisible<=s.city.lastLaunchPoints&&s.city.lastLaunchPoints<=s.city.lastPoints,"actual trace count bounded");
      if(i>50){visible+=s.city.lastLaunchVisible;burst+=s.city.visible;count++;}
      peak=Math.max(peak,n);
    }
    double mean=visible/(double)count;
    System.out.printf("city Q%d factor %d mean visible traces %.1f, bursts %.1f, peak %d%n",quality,factor,mean,burst/(double)count,peak);
    ok(mean>4&&burst>0,"continuous visible launches and flowers");
    return mean;
  }
  public static void main(String[] args){
    for(int quality=0;quality<3;quality++){
      checkCity(quality);checkShell(quality);
      double low=sample(quality,0),high=sample(quality,40);
      ok(high>low*1.8,"visible rising traces scale with city density");
    }
    System.out.println("PASS one rising path per ordinary/custom and city event, same endpoint, no early flash, density scaling and budgets");
  }
}
