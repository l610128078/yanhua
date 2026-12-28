package cn.sky.bloom;

import java.util.*;
import java.io.*;

final class ArtMixCheck {
  static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
  static SparkArt art(boolean picture,int shift){
    SparkArt a=new SparkArt(800,picture);
    for(int i=0;i<a.rgb.length;i++){
      int j=i%40,k=i/40;
      a.x[i]=-.9f+1.8f*j/39;
      a.y[i]=-.45f+.9f*k/19;
      a.rgb[i]=(picture?((i+shift)%2==0?0xff0022:0x22ff00):0xffffff);
    }
    return a;
  }
  static boolean palette(int c){for(int v:Show.colors)if(c==v)return true;return false;}
  static int[] settings(int quality,int density,int coverage,int field){
    int[] o=Arrays.copyOf(DensityCheck.opts(density,coverage,field),48);
    o[0]=0;o[3]=0;o[6]=0;o[23]=quality;o[40]=GroundShow.BOTH;o[41]=-1;
    o[Observation.KEY]=Observation.GROUND;o[18]=0;
    return o;
  }
  public static void main(String[] args)throws Exception{
    SparkArt text=art(false,0),picture=art(true,0),second=art(false,1),third=art(true,1);
    SparkArt[] works={text,picture,second,third};
    ArtCollection migrated=ArtCollection.legacy(1,text,"新年快乐",picture);
    require(migrated.entries.size()==2&&migrated.activeCount()==1&&migrated.active()[0]==text,"legacy selection");
    migrated.add("第二份祝福",second);migrated.add("图片2",third);
    migrated.set(1,true);
    require(migrated.activeCount()==4,"types and works independently enabled together");
    ArtCollection restored=ArtCollection.read(migrated.bytes());
    require(restored.entries.size()==4&&restored.activeCount()==4,"persist all");
    for(int i=0;i<4;i++)require(Arrays.equals(migrated.entries.get(i).art.bytes(),restored.entries.get(i).art.bytes()),"points retained "+i);
    restored.enabled=false;require(restored.active()==null&&restored.entries.size()==4,"pause retains");
    restored.all();restored.set(1,false);require(restored.activeCount()==3,"individual disable");
    while(restored.entries.size()<ArtCollection.MAX)require(restored.add("作品",text),"add up to cap");
    require(!restored.add("超限",picture)&&restored.entries.size()==ArtCollection.MAX,"bounded store");
    try{ArtCollection.read(Arrays.copyOf(migrated.bytes(),30));throw new AssertionError("truncated");}catch(IOException good){}
    ArtMix mix=new ArtMix(new Random(12),5);
    Set<SparkArt> unique=Collections.newSetFromMap(new IdentityHashMap<>());
    int count=0;
    for(int i=0;i<20;i++){
      SparkArt a=mix.next(works);
      if(a!=null){unique.add(a);count++;}
    }
    require(count==4&&unique.size()==4,"one work per five slots, shuffled work rotation");
    Set<Integer> textColors=new HashSet<>(),stockColors=new HashSet<>(),directions=new HashSet<>(),bands=new HashSet<>();
    Set<SparkArt> used=Collections.newSetFromMap(new IdentityHashMap<>());
    int custom=0,stock=0,peak=0;
    for(int quality=0;quality<3;quality++){
      int[] o=settings(quality,5,4,5);
      Show s=new Show(o,Show.upright(0,Show.elevation(o)),null);
      s.random.setSeed(901+quality);s.artRandom.setSeed(117+quality);s.designs=works;
      Set<Show.Shell> seen=Collections.newSetFromMap(new IdentityHashMap<>());
      for(int wave=0;wave<5;wave++){
        float t=s.next;
        for(int n=0;n<8;n++){
          float at=t+n*.42f;
          double az=n*Math.PI/4;
          int points=s.frame(at,Show.upright(az,Math.toRadians(25)),2,2.8f);
          peak=Math.max(peak,points);
          require(points>=0&&points<=70000&&s.smokeCount<=4096,"hard budget");
          for(int j=0;j<points*8;j+=233)require(Float.isFinite(s.points.get(j)),"finite render");
          for(Show.Shell shell:s.shells)if(seen.add(shell)){
            require(Math.hypot(shell.x,shell.y)<=s.field+1,"field constraint");
            if(shell.design==null){stock++;stockColors.add(shell.col);require(palette(shell.col),"stock random palette");continue;}
            custom++;used.add(shell.design);
            double bearing=Math.atan2(shell.x,shell.y);
            directions.add((int)Math.floor((bearing+Math.PI)*4/Math.PI)%8);
            bands.add((int)Math.min(3,Math.hypot(shell.x,shell.y)/400));
            require(Math.abs(shell.radius-s.diameter*.5f*shell.scale*shell.design.sizeFactor())<.02,"world-space size bounded by physical slot");
            require(shell.n<=shell.design.rgb.length&&shell.n<=1200,"mixed LOD cap");
            if(shell.design.color){
              for(int i=0;i<shell.n;i++)require(shell.sparkColor(i)==shell.design.rgb[ArtMix.sourceIndex(shell.design,i,shell.n)],"image color preserved");
            }else{require(palette(shell.sparkColor(0)),"text tint");textColors.add(shell.col);}
          }
        }
      }
    }
    require(stock>custom*3&&custom>stock*.14,"stock and art proportion "+custom+"/"+stock);
    require(used.size()==works.length&&directions.size()==8&&bands.size()==4,"all works across directions and near/mid/far");
    require(textColors.size()>=4&&stockColors.size()>=4,"random text and stock colors");
    int[] fixed=settings(1,2,3,5);fixed[3]=3;
    Show nearFar=new Show(fixed,Show.upright(0,Show.elevation(fixed)),null);
    Show.Shell near=nearFar.new Shell(0,0,0,0,250,1,41,picture);
    Show.Shell far=nearFar.new Shell(0,0,0,0,1200,1,41,picture);
    require(Math.abs(near.radius-far.radius)<.01&&near.radius/near.distance>far.radius/far.distance*2,
        "same physical size projects smaller at distance");
    require(near.sparkColor(0)==Show.colors[2]&&far.sparkColor(0)==Show.colors[2],"explicit mono tint applies to images");
    int[] cityOpts=settings(2,5,4,5);
    cityOpts[Density.KEY]=6;cityOpts[Density.FAR_KEY]=1;cityOpts[Density.CUSTOM_KEY]=40;
    Show city=new Show(cityOpts,Show.upright(0,Math.toRadians(20)),null);
    city.designs=works;city.cityRandom.setSeed(111);city.cityArtRandom.setSeed(114);
    Set<SparkArt> cityWorks=Collections.newSetFromMap(new IdentityHashMap<>());
    Set<Integer> citySectors=new HashSet<>();
    int cityArt=0,cityStock=0;
    for(int i=0;i<12;i++){
      city.frame(i*.6f,Show.upright(i*Math.PI/6,Math.toRadians(15)),2,3);
      require(city.city.lastPoints<=23000,"city hard budget");
      for(CityLayer.Burst b:city.city.bursts){
        if(b.design==null){cityStock++;continue;}
        cityArt++;cityWorks.add(b.design);citySectors.add(b.sector);
        require(b.n<=64&&b.drawBudget()<=66,"city bounded LOD");
        if(b.design.color)require(b.sparkColor(0)==b.design.rgb[ArtMix.sourceIndex(b.design,0,b.n)],"city image color");
      }
    }
    require(cityArt>0&&cityStock>cityArt*15&&cityWorks.size()==4&&citySectors.size()>=18,"city-wide mixed distribution");
    GroundShow g=new GroundShow(city);
    Set<Integer> groundTints=new HashSet<>();
    for(int i=0;i<32;i++){
      g.stations[0].begin(0,i,0,0,false);groundTints.add(g.stations[0].tint);
    }
    require(groundTints.size()>=4,"same ground family randomly tinted");
    System.out.println("PASS catalog migration/24 works, shuffled mixture, 8 directions/4 depth bands, physical perspective, image colors, random text/air/ground, city and hard budgets; mixed "+custom+"/"+stock+" city "+cityArt+"/"+cityStock+" peak "+peak);
  }
}
