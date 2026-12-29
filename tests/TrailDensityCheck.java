package cn.sky.bloom;

import java.util.Arrays;

final class TrailDensityCheck {
  static void ok(boolean b,String m){if(!b)throw new AssertionError(m);}
  static int[] options(int quality,int density,int ascent){
    int[] a=Arrays.copyOf(ArtMixCheck.settings(quality,2,0,0),53);
    a[49]=density;a[50]=a[51]=1;a[52]=ascent;a[6]=0;
    return FlowerInfo.previewOptions(a,3);
  }
  static float[] rendered(int[] a,boolean rise){
    float[] pose=Show.upright(0,Show.elevation(a));
    Show s=new Show(a,pose,null);s.random.setSeed(207);
    s.frame(0,pose,1.9f,2.5f);s.next=Float.MAX_VALUE;Show.Shell h=s.shells.get(0);
    float t=rise?-h.delay*.30f:.8f;
    if(rise)pose=Show.upright(Math.atan2(h.launchX(t),h.launchY(t)),Math.atan2(h.launchZ(t),Math.hypot(h.launchX(t),h.launchY(t))));
    int n=s.frame(h.time+t,pose,1.9f,2.5f);
    ok(n>0&&n<=70000&&s.shells.size()==1,"actual single shell stays visible");
    float[] out=new float[n*8];s.points.get(out);return out;
  }
  static void sameGeometry(float[] base,float[] colored){
    ok(base.length==colored.length,"color does not change point budget");
    for(int i=0;i<base.length;i++)if(i%8<3||i%8>5)ok(base[i]==colored[i],"color does not change projected geometry");
  }
  static int[] colorOptions(int mode,int color){
    int[] a=Arrays.copyOf(options(1,2,2),Show.ASCENT_COLOR_KEY+1);
    a[Show.ASCENT_COLOR_KEY]=mode;a[3]=color;a[Show.ASCENT_RATIO_KEY]=4;
    return a;
  }
  static void colorCheck(){
    int[] legacy=colorOptions(Show.ASCENT_ORIGINAL,2),random=colorOptions(Show.ASCENT_RANDOM,2),follow=colorOptions(Show.ASCENT_FOLLOW,2);
    int[] old=Arrays.copyOf(legacy,Show.ASCENT_COLOR_KEY),bad=colorOptions(99,2);
    float[] base=rendered(legacy,true),r=rendered(random,true),f=rendered(follow,true);
    ok(Arrays.equals(base,rendered(old,true))&&Arrays.equals(base,rendered(bad,true)),"unchanged legacy/default invalid ascent");
    sameGeometry(base,r);sameGeometry(base,f);
    ok(!Arrays.equals(base,f)&&!Arrays.equals(base,r),"actual follow and random colors visible");
    for(int i=0;i<f.length;i+=8)ok(f[i+5]>f[i+3],"fixed ice-blue upcoming bloom yields blue ascent");
    ok(Arrays.equals(rendered(legacy,false),rendered(random,false))&&Arrays.equals(rendered(legacy,false),rendered(follow,false)),"burst points unchanged by ascent tint mode");
    java.util.HashSet<Integer> palette=new java.util.HashSet<>();
    for(int i=0;i<200;i++)palette.add(Show.randomAscentColor(i));
    ok(palette.size()==Show.colors.length,"random per-event palette coverage");
    float[] pose=Show.upright(0,.2);
    for(int mode:new int[]{Show.ASCENT_ORIGINAL,Show.ASCENT_RANDOM,Show.ASCENT_FOLLOW}){
      int[] colorful=colorOptions(mode,0);Show s=new Show(colorful,pose,null);s.random.setSeed(18);
      SparkArt image=ArtMixCheck.art(true,0);int[] saved=image.rgb.clone();
      Show.Shell work=s.new Shell(0,0,0,0,300,1,41,image),regular=s.new Shell(4,0,0,0,300,1,41,ArtMixCheck.art(false,0));
      if(mode==Show.ASCENT_FOLLOW){boolean found=false;
        for(int i=0;i<work.n;i++)if(work.sparkColor(i)==work.ascentColor)found=true;
        ok(found&&regular.ascentColor==regular.col,"image sample belongs to actual art; text follows its selected color");}
      ok(Arrays.equals(saved,image.rgb),"image source colors preserved");
      Show.Shell next=s.new Shell(7,0,0,0,300,1,1);
      if(mode==Show.ASCENT_RANDOM){int tint=next.ascentTint(0xffad58);
        ok(ArtMixCheck.palette(tint)&&next.ascentTint(0xff8742)==tint,"one random color is stable over launch and glow");}
      if(mode==Show.ASCENT_FOLLOW)ok(next.ascentColor==next.col,"colorful shell follows its own assigned color");
      int[] giant=colorOptions(mode,2);giant[GiantShow.KEY]=22;giant[GiantShow.COLOR]=3;
      Show g=new Show(giant,Show.upright(0,GiantShow.PITCH),null);
      g.frame(0,g.origin,1.9f,2.5f);ok(g.giant!=null,"giant fixture initialized");
      if(mode==Show.ASCENT_FOLLOW)ok(g.giant.ascentColor==g.giant.color(0,0),"giant follows its actual configured burst color");
      int[] city=Arrays.copyOf(ArtMixCheck.settings(1,6,4,5),Show.ASCENT_COLOR_KEY+1);
      city[Show.ASCENT_COLOR_KEY]=mode;city[3]=2;city[38]=40;city[39]=1;
      Show c=new Show(city,pose,null);c.random.setSeed(570);c.cityRandom.setSeed(9173);
      c.frame(.6f,pose,2.4f,1.9f);ok(c.city!=null&&!c.city.bursts.isEmpty(),"city fixture initialized");
      if(mode==Show.ASCENT_FOLLOW)for(CityLayer.Burst b:c.city.bursts)ok(b.ascentColor==b.col,"city follows assigned burst color");
      int[] demo=colorOptions(mode,2);demo[40]=GroundShow.ORIGINAL;
      Show o=new Show(demo,pose,null);Opening intro=new Opening(o);
      ok(intro.first!=null&&intro.first.ascentTint(0xffb054)==(mode==Show.ASCENT_ORIGINAL?0xffb054:intro.first.ascentColor),"intro follows same persistent virtual shell tint");
      ok(Observation.value(NewYear.preview(demo,NewYear.BASE+4),Show.ASCENT_COLOR_KEY,0,3)==mode,"festival preview retains ascent tint");
      IntensityPreset.apply(city,IntensityPreset.HOT);ok(city[Show.ASCENT_COLOR_KEY]==mode,"preset keeps personal color mode");
    }
    System.out.println("PASS ascent color modes, old default, actual projected hue, immutable burst and image colors, giant/city/intro/festival choices");
  }
  public static void main(String[] args){
    colorCheck();
    for(int q=0;q<3;q++){
      int[] normal=options(q,2,2),legacy=Arrays.copyOf(normal,49);
      int[] invalid=normal.clone();invalid[49]=invalid[50]=invalid[51]=invalid[52]=99;
      for(boolean rise:new boolean[]{false,true}){
        float[] base=rendered(normal,rise);
        ok(Arrays.equals(base,rendered(legacy,rise))&&Arrays.equals(base,rendered(invalid,rise)),"default and invalid settings identical");
        int[] other=normal.clone();if(rise){other[49]=4;other[5]=4;other[48]=4;}else{other[50]=4;other[51]=4;other[52]=4;}
        ok(Arrays.equals(base,rendered(other,rise)),"separate ascent and burst settings");
      }
      int lowRise=rendered(options(q,2,0),true).length,highRise=rendered(options(q,2,4),true).length;
      int lowBurst=rendered(options(q,0,2),false).length,highBurst=rendered(options(q,4,2),false).length;
      ok(highRise>lowRise&&highBurst>lowBurst,"actual density changes on all quality levels");
      int[] longRise=normal.clone();longRise[50]=4;longRise[51]=4;
      ok(!Arrays.equals(rendered(normal,true),rendered(longRise,true)),"ascent length and width change real points");
      int[] dense=Arrays.copyOf(ArtMixCheck.settings(q,6,4,5),53);
      dense[49]=dense[50]=dense[51]=dense[52]=dense[48]=dense[5]=4;dense[38]=40;dense[39]=1;
      Show s=new Show(dense,Show.upright(0,.14),null);s.random.setSeed(570);s.cityRandom.setSeed(9173);
      int peak=0;
      for(int i=0;i<65;i++){int n=s.frame(i*.24f,Show.upright(i*.11,.14),2.4f,1.9f);
        ok(n<=70000&&s.city.lastPoints<=23000&&s.smokeCount<=4096,"all max remains bounded");peak=Math.max(peak,n);}
      IntensityPreset.apply(dense,IntensityPreset.HOT);ok(dense[49]==4&&dense[50]==4&&dense[51]==4&&dense[52]==4,"preset keeps personal trail controls");
      System.out.printf("Q%d ascent %d→%d burst %d→%d max scene peak %d%n",q,lowRise/8,highRise/8,lowBurst/8,highBurst/8,peak);
    }
    System.out.println("PASS separated rise/burst control, old defaults, actual point density, independent preset and caps");
  }
}
