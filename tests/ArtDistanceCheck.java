package cn.sky.bloom;
import java.io.*;
import java.util.*;

final class ArtDistanceCheck {
  static int count;
  static void check(boolean v,String m){count++;if(!v)throw new AssertionError(m);}
  static int[] settings(int coverage,int observer,int lo,int hi,boolean enabled){
    int[] o=Arrays.copyOf(ArtMixCheck.settings(1,5,coverage,5),ArtDistance.SIZE);
    o[Observation.KEY]=observer;o[ArtDistance.MODE]=enabled?1:0;o[ArtDistance.MIN]=lo;o[ArtDistance.MAX]=hi;
    return o;
  }
  static Show show(int[] o){
    Show s=new Show(o,Show.upright(0,Show.elevation(o)),null);
    s.random.setSeed(278);s.artRangeRandom.setSeed(749);s.cityArtRangeRandom.setSeed(357);
    s.artExtraRandom.setSeed(35);s.cityArtExtraRandom.setSeed(711);
    s.artRandom.setSeed(17);s.cityArtRandom.setSeed(92);
    return s;
  }
  static void range(float x,float y,float z,int lo,int hi){
    double d=Math.sqrt(x*x+y*y+z*z);
    check(d>=lo-.002&&d<=hi+.002,"distance out of range "+d);
  }
  static double azimuth(float x,float y,double heading){
    double v=Math.atan2(x,y)-heading;return Math.atan2(Math.sin(v),Math.cos(v));
  }
  static void same(Show.Shell a,Show.Shell b){
    check(a.x==b.x&&a.y==b.y&&a.z==b.z&&a.radius==b.radius&&a.time==b.time&&a.n==b.n&&a.type==b.type&&a.col==b.col&&Arrays.equals(a.star,b.star),"ordinary shell sequence changed");
  }
  static byte[] v3(SparkArt art)throws Exception{
    ByteArrayOutputStream buf=new ByteArrayOutputStream();DataOutputStream d=new DataOutputStream(buf);
    d.writeInt(ArtCollection.MAGIC_V3);d.writeBoolean(true);d.writeByte(1);
    d.writeUTF("旧作品");d.writeBoolean(true);d.writeByte(8);d.writeBoolean(true);
    byte[] data=art.bytes();d.writeInt(data.length);d.write(data);return buf.toByteArray();
  }
  public static void main(String[] args)throws Exception{
    SparkArt text=ArtMixCheck.art(false,0),picture=ArtMixCheck.art(true,0);
    SparkArt full=text.withAzimuth(ArtDistance.CIRCLE),front=picture.withAzimuth(ArtDistance.FRONT);
    ArtCollection migrated=ArtCollection.read(v3(text));
    check(migrated.main(false).azimuth==ArtDistance.INHERIT&&migrated.main(false).seconds==8,"v3 migrated with existing main role");
    check(ArtCollection.read(MainArtCheck.oldCatalog(text,picture)).entries.get(1).azimuth==0,"v2 migrates to inherited mode");
    ArtCollection library=new ArtCollection();library.add("文字",text);library.add("图片",picture);
    library.azimuth(0,1);library.azimuth(1,2);library.duration(0,9);library.main(1,true);library.set(0,false);
    ArtCollection copy=ArtCollection.read(library.bytes());
    check(copy.entries.get(0).art.azimuth==1&&copy.entries.get(0).seconds==9&&!copy.entries.get(0).enabled,"first work settings independently persist");
    check(copy.main(true).azimuth==2&&copy.active()[0].azimuth==2,"second work setting retained in main and mix");
    byte[] bad=library.bytes(); // malformed azimuth in first record
    // For label 文字, two-byte length + six UTF8 bytes: header 6, then label, enabled, duration, main, azimuth.
    bad[17]=42;
    try{ArtCollection.read(bad);throw new AssertionError("invalid azimuth accepted");}catch(IOException good){count++;}
    int[] invalid=settings(0,0,9999,-900,true);ArtDistance.normalize(invalid);
    check(ArtDistance.min(invalid)==50&&ArtDistance.max(invalid)==3200,"bounds and reversal");
    invalid[ArtDistance.MODE]=99;ArtDistance.normalize(invalid);check(!ArtDistance.enabled(invalid),"invalid mode off");
    check(Float.isNaN(ArtDistance.choose(new int[48],new Random(1))),"legacy arrays automatic");

    // Every non-custom shell is exactly unchanged, including its random star
    // sequence, even when the preceding artwork shifts range and point count.
    for(int observer=0;observer<Observation.names.length;observer++)for(int coverage:new int[]{0,1,2,3,4}){
      Show legacy=show(settings(coverage,observer,100,100,false)),near=show(settings(coverage,observer,100,100,true)),far=show(settings(coverage,observer,2200,2600,true));
      for(int i=0;i<12;i++){
        float requested=i%2==0?300:1200;
        Show.Shell old=legacy.new Shell(i,0,0,.5,requested,1,41,text),
            a=near.new Shell(i,0,0,.5,requested,1,41,text),b=far.new Shell(i,0,0,.5,requested,1,41,text);
        range(a.x,a.y,a.z,100,100);range(b.x,b.y,b.z,2200,2600);
        check(a.radius==old.radius&&b.radius==old.radius&&a.radius/a.distance>b.radius/b.distance,"same physical artwork projected differently");
        check(a.z>a.groundZ&&b.z>b.groundZ,"virtual center above launch surface");
        Show.Shell stock=legacy.new Shell(i,0,0,.5,requested,1,2);
        same(stock,near.new Shell(i,0,0,.5,requested,1,2));
        same(stock,far.new Shell(i,0,0,.5,requested,1,2));
      }
    }
    Show a=show(settings(0,0,100,100,false)),b=show(settings(0,0,1800,1800,true));
    for(int i=0;i<30;i++){
      a.new Shell(i,0,0,.3,300,1,41,text);b.new Shell(i,0,0,.3,300,1,41,text);
      same(a.new Shell(i,0,0,.3,300,1,2),b.new Shell(i,0,0,.3,300,1,2));
    }
    for(int coverage:new int[]{0,1,2,3,4}){
      Show s=show(settings(coverage,Observation.RIVER,200,1700,true));int behind=0;Set<Integer> bins=new HashSet<>();
      for(int i=0;i<100;i++){
        Show.Shell around=s.new Shell(0,0,0,.2,600,.5f,41,full),forward=s.new Shell(0,0,0,Math.PI,600,.5f,41,front);
        range(around.x,around.y,around.z,200,1700);range(forward.x,forward.y,forward.z,200,1700);
        double d=azimuth(around.x,around.y,s.heading);
        if(Math.abs(d)>Math.PI/2)behind++;bins.add((int)Math.floor((d+Math.PI)*4/Math.PI));
        check(Math.abs(azimuth(forward.x,forward.y,s.heading))<=Math.PI/2+.001,"front work excludes rear");
      }
      check(behind>25&&bins.size()==8,"full-circle artwork independent of overall coverage");
    }
    // City layer selects the actual mixed works, not the global camera setting.
    for(int coverage:new int[]{0,4}){
      Show s=show(settings(coverage,0,120,140,true));s.designs=new SparkArt[]{full,front};
      CityLayer city=new CityLayer(s,new Random(64));int normal=0,circle=0,forward=0,rear=0;
      s.m=s.origin;s.fx=1.8f;s.fy=2.7f;city.advance(3);
      for(CityLayer.Burst d:city.bursts){
        if(d.design==null){normal++;continue;}
        range(d.x,d.y,d.z,120,140);
        if(d.design.azimuth==1){circle++;if(Math.abs(azimuth(d.x,d.y,s.heading))>Math.PI/2)rear++;}
        else{forward++;check(Math.abs(azimuth(d.x,d.y,s.heading))<=Math.PI/2+.002,"forward city custom");}
      }
      check(normal>100&&circle>=4&&forward>=4&&Math.abs(circle-forward)<=1&&rear>0,"opposing works mixed in city");
      Show original=show(settings(coverage,0,120,140,false));original.designs=new SparkArt[]{text,picture};
      original.m=original.origin;original.fx=s.fx;original.fy=s.fy;CityLayer old=new CityLayer(original,new Random(64));old.advance(3);
      check(old.bursts.size()==city.bursts.size(),"same city schedule");
      for(int i=0;i<old.bursts.size();i++){
        CityLayer.Burst q=old.bursts.get(i),r=city.bursts.get(i);
        check((q.design==null)==(r.design==null),"same city mix slot");
        if(q.design==null)check(q.x==r.x&&q.y==r.y&&q.z==r.z&&q.time==r.time&&q.radius==r.radius&&q.col==r.col&&Arrays.equals(q.stars,r.stars),"ordinary city burst unchanged");
      }
    }
    for(float[] lens:new float[][]{{1.8f,2.7f},{2.7f,1.8f},{1.8f,1.8f}}){
      Show s=show(settings(4,0,400,450,true));s.next=Float.MAX_VALUE;s.setMainArt(full,front);
      s.frame(0,s.origin,lens[0],lens[1]);Show.Shell t=s.mainArt.textShell,p=s.mainArt.pictureShell;
      check(t!=null&&p!=null&&t.persistent&&p.persistent,"main works scheduled");
      range(t.x,t.y,t.z,400,450);range(p.x,p.y,p.z,400,450);
      float[] coordinates={t.x,t.y,t.z,p.x,p.y,p.z};
      s.frame(Math.max(t.time,p.time)+3,Show.upright(Math.PI,.2),lens[0]*1.2f,lens[1]*1.2f);
      check(Arrays.equals(coordinates,new float[]{t.x,t.y,t.z,p.x,p.y,p.z}),"rotation/zoom never relocates main");
    }
    Show preview=show(settings(4,0,50,50,true));preview.previewDesign=full;
    Show.Shell sample=preview.new Shell(0,0,0,0,500,1,41,full);
    check(sample.distance>100&&sample.n==full.rgb.length,"isolated preview still fitted, not range-changed");
    System.out.println("PASS custom distance and per-work azimuth: "+count+" assertions; migration, geometry, mixed city, persistent main, ordinary sequence, preview.");
  }
}
