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
  public static void main(String[] args){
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
