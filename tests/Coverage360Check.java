package cn.sky.bloom;

import java.util.Arrays;

/** World-space coverage and actual projected frames, including the river exception. */
final class Coverage360Check {
  static void check(boolean v,String msg){if(!v)throw new AssertionError(msg);}
  static int sector(float x,float y,int count){
    return Math.floorMod((int)Math.round(Math.atan2(x,y)*count/(2*Math.PI)),count);
  }
  static int count(boolean[] a){int n=0;for(boolean b:a)if(b)n++;return n;}
  static int[] opts(int mode,int density,int coverage,int field){
    int[] a=Arrays.copyOf(DensityCheck.opts(density,coverage,field),47);
    a[Observation.KEY]=mode;a[Observation.CUSTOM_HEIGHT]=1;a[Observation.CUSTOM_RANGE]=3;
    a[Observation.ROOF_HEIGHT]=1;a[Observation.MOUNTAIN_HEIGHT]=2;
    a[Density.FAR_KEY]=1;a[Density.CUSTOM_KEY]=30;a[Quality.KEY]=1;
    a[GroundEffects.ENABLE]=1;a[GroundEffects.DENSITY]=2;
    a[GroundShow.MASK]=-1;a[18]=0;
    return a;
  }
  static Show make(int[] a){
    Show s=new Show(a,Show.upright(0,.2),null);
    s.random.setSeed(371);s.cityRandom.setSeed(81);
    s.frame(0,Show.upright(0,.2),2.4f,1.9f);return s;
  }
  public static void main(String[] args){
    for(int mode=0;mode<5;mode++)for(int cov=3;cov<=4;cov++){
      Show s=make(opts(mode,2,cov,5));
      boolean[] seen=new boolean[12];boolean head=false;
      for(Show.Shell b:s.shells){
        if(Math.hypot(b.x,b.y)<1)head=true;
        else seen[sector(b.x,b.y,12)]=true;
      }
      check(count(seen)==12,"missing district "+mode+"/"+cov+" "+count(seen));
      check(cov!=4||head,"missing overhead "+mode);
      Show ring=make(opts(mode,2,cov,0));
      boolean[] eight=new boolean[8];
      for(Show.Shell b:ring.shells)if(Math.hypot(b.x,b.y)>1)eight[sector(b.x,b.y,8)]=true;
      check(count(eight)==8,"no-field ring "+mode);
      Show sparse=make(opts(mode,0,cov,0));sparse.shells.clear();
      boolean[] sparseSectors=new boolean[12];
      for(int w=0;w<12;w++){
        sparse.wave=w;sparse.sparse(w*5,5);
        for(Show.Shell b:sparse.shells)if(Math.hypot(b.x,b.y)>1)sparseSectors[sector(b.x,b.y,12)]=true;
        sparse.shells.clear();
      }
      check(count(sparseSectors)==12,"sparse uneven "+mode);
    }
    for(int mode=0;mode<5;mode++){
      int[] thematic=opts(mode,2,4,0);
      Presets.apply(thematic,5);thematic[13]=4;thematic[15]=0;
      Show motif=make(thematic);boolean[] quadrants=new boolean[4];boolean overhead=false;
      for(Show.Shell b:motif.shells)if(Math.hypot(b.x,b.y)<1)overhead=true;
      else quadrants[sector(b.x,b.y,4)]=true;
      check(count(quadrants)==4&&overhead,"full ring thematic stage "+mode);
    }
    int[] river=opts(Observation.RIVER,2,2,5);Show front=make(river);
    for(Show.Shell b:front.shells)check(b.y>=0,"partial river must stay across bank");
    int[] ground=opts(Observation.RIVER,2,0,5);ground[GroundShow.MODE]=GroundShow.ONLY;ground[GroundShow.PATTERN]=4;
    Show g=make(ground);g.frame(.2f,Show.upright(0,0),2.4f,1.9f);
    boolean[] ring=new boolean[10];
    for(GroundShow.Station st:g.ground.stations)if(st.start>=0)ring[sector(st.x,st.y,10)]=true;
    check(count(ring)==10,"ground ring compressed");
    for(int cov=3;cov<=4;cov++){
      int[] a=opts(Observation.RIVER,6,cov,5);
      Show s=make(a);
      int[] peak=new int[12];boolean[] city=new boolean[12];
      for(int i=1;i<=144;i++){
        int k=i%12;float t=i*.12f;
        int n=s.frame(t,Show.upright(k*Math.PI/6,.24),2.4f,1.9f);
        if(t>4)peak[k]=Math.max(peak[k],n);
        for(CityLayer.Burst b:s.city.bursts)if(b.live(t))city[sector(b.x,b.y,12)]=true;
      }
      check(count(city)==12,"city coverage");
      for(int n:peak)check(n>400,"actual camera view empty: "+Arrays.toString(peak));
      System.out.println("River full-circle projected peaks "+Arrays.toString(peak));
    }
    System.out.println("PASS 5 observation locations × 2 circle modes; 12 sectors, 8 no-field positions, sparse rotation, ground ring and city projections");
  }
}
