package cn.sky.bloom;
import java.util.Arrays;

final class TrailCheck {
  static void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
  static Show render(int length,int width,int quality,boolean legacy){
    int[] a=FlowerInfo.previewOptions(Arrays.copyOf(ArtMixCheck.settings(quality,2,0,0),legacy?48:49),3);
    a[5]=length;if(!legacy)a[Show.TRAIL_WIDTH_KEY]=width;
    a[6]=0;
    float[] pose=Show.upright(0,Show.elevation(a));
    Show s=new Show(a,pose,null);s.random.setSeed(207);
    s.frame(0,pose,1.9f,2.5f);s.next=Float.MAX_VALUE;
    require(s.shells.size()==1,"single preview");
    s.frame(s.shells.get(0).time+.8f,pose,1.9f,2.5f);
    require(s.points.limit()>0&&s.points.limit()/8<=70000,"bounded render");
    return s;
  }
  public static void main(String[] args){
    float last=0;
    for(int len=0;len<5;len++){
      int[] a=new int[49];a[5]=len;float n=Show.trailLength(a);
      require(n>last,"length levels increase");last=n;
    }
    require(Show.trailWidth(new int[48])==1&&Show.trailLength(new int[0])==1,"legacy settings");
    int[] invalid=new int[49];invalid[5]=99;invalid[48]=99;
    require(Show.trailWidth(invalid)==1&&Show.trailLength(invalid)==1,"invalid falls back");
    for(int q=0;q<3;q++){
      Show legacy=render(1,1,q,true),normal=render(1,1,q,false),thick=render(1,4,q,false),longer=render(4,4,q,false);
      require(normal.points.limit()==legacy.points.limit(),"default same count");
      for(int i=0;i<normal.points.limit();i++)require(normal.points.get(i)==legacy.points.get(i),"default same geometry and energy");
      require(normal.shells.get(0).n==thick.shells.get(0).n&&normal.maxTrail==thick.maxTrail,"width changed emission budget");
      int wider=0,heads=0,at=0;double energy=0,more=0;
      // A brighter/wider tail can make previously clipped faint fragments visible.
      // All original emitted centers must still occur, in the same order.
      for(int i=0;i<normal.points.limit();i+=8){
        while(at<thick.points.limit()&&(normal.points.get(i)!=thick.points.get(at)||normal.points.get(i+1)!=thick.points.get(at+1)
            ||Math.signum(normal.points.get(i+2))!=Math.signum(thick.points.get(at+2))))at+=8;
        require(at<thick.points.limit(),"original visible center missing");
        float a=normal.points.get(i+2),b=thick.points.get(at+2);
        if(a>0&&b>=a*2.5f)wider++;
        if(a==b)heads++;
        for(int j=3;j<6;j++){energy+=normal.points.get(i+j);more+=thick.points.get(at+j);}
        at+=8;
      }
      require(wider>20&&heads>20&&more>energy,"tail width and brightness change, heads remain");
      require(longer.tail>normal.tail*2&&longer.points.limit()>0,"long setting active and visible");
      require(longer.shells.get(0).life<=5.8f,"longer history bounded by ordinary lifetime");
      // Compare projected 2D geometry, not a claim about real device pixels.
      boolean changed=longer.points.limit()!=thick.points.limit();
      for(int i=0;!changed&&i<Math.min(longer.points.limit(),thick.points.limit());i+=8)
        changed=longer.points.get(i)!=thick.points.get(i)||longer.points.get(i+1)!=thick.points.get(i+1);
      require(changed,"longer history changes rendered geometry");
    }
    for(int q=0;q<3;q++){
      int[] a=Arrays.copyOf(ArtMixCheck.settings(q,6,4,5),49);
      a[5]=4;a[48]=4;a[Density.CUSTOM_KEY]=40;a[Density.FAR_KEY]=1;
      Show dense=new Show(a,Show.upright(0,.14),null);
      dense.random.setSeed(570);dense.cityRandom.setSeed(9173);
      int peak=0;
      for(int i=0;i<45;i++){
        int n=dense.frame(i*.4f,Show.upright(i*.12,.14),2.4f,1.9f);
        require(n<=70000&&dense.city.lastPoints<=CityLayer.MAX_POINTS,"max tail city budget");
        peak=Math.max(n,peak);
      }
      require(peak>100,"dense scene rendered");
      System.out.println("max tail city quality "+q+" peak "+peak);
    }
    System.out.println("PASS trail lengths, width, glow, default identical, unchanged head positions and bounded quality");
  }
}
