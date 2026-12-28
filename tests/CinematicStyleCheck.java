package cn.sky.bloom;

import java.nio.FloatBuffer;
import java.util.Arrays;

final class CinematicStyleCheck {
  static int checks;
  static void ok(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
  static int[] opts(boolean on,int color){
    int[] o=Arrays.copyOf(ArtMixCheck.settings(2,0,0,0),CinematicStyle.SIZE);
    o[0]=2;o[1]=0;o[2]=2;o[3]=color;o[6]=0;o[18]=0;o[40]=GroundShow.ORIGINAL;
    o[CinematicStyle.MODE]=on?1:0;o[CinematicStyle.PALETTE]=1;return o;
  }
  static Show make(int[] opt,SparkArt art){
    float[] pose=Show.upright(0,Show.elevation(opt));
    Show s=new Show(opt,pose,null);s.random.setSeed(781920);s.artRandom.setSeed(82);
    s.cityRandom.setSeed(218);s.next=Float.MAX_VALUE;
    s.previewDesign=art;s.shells.add(s.new Shell(0,0,0,0,450,1,art==null?2:41,art));return s;
  }
  static float[] points(Show s){float[] p=new float[s.points.limit()];for(int i=0;i<p.length;i++)p[i]=s.points.get(i);return p;}
  static void sameScene(Show a,Show b){
    Show.Shell x=a.shells.get(0),y=b.shells.get(0);
    ok(x.x==y.x&&x.y==y.y&&x.z==y.z&&x.time==y.time&&x.life==y.life&&
       x.radius==y.radius&&x.n==y.n&&Arrays.equals(x.star,y.star),"same world event and geometry");
  }
  static void comparison(){
    Show old=make(Arrays.copyOf(opts(false,0),ArtDistance.SIZE),null),disabled=make(opts(false,0),null),film=make(opts(true,0),null);
    sameScene(old,disabled);sameScene(old,film);int different=0,lit=0;
    float t=old.shells.get(0).time;
    for(int i=0;i<120;i++){
      float at=t-.5f+i*.025f;float[] pose=old.origin;
      int a=old.frame(at,pose,1.8f,2.7f),b=disabled.frame(at,pose,1.8f,2.7f),c=film.frame(at,pose,1.8f,2.7f);
      ok(a==b&&Arrays.equals(points(old),points(disabled)),"default bitwise old array equivalence");
      ok(c>=0&&c<=70000&&film.totalShells==old.totalShells,"display budget / events");
      if(c>100)lit++;
      if(!Arrays.equals(points(old),points(film)))different++;
    }
    ok(lit>40&&different>70,"ordinary actual CPU scene changed and visible");
    SparkArt art=ArtMixCheck.art(true,0);Show raw=make(opts(false,0),art),rawFilm=make(opts(true,0),art);
    float start=raw.shells.get(0).time;
    for(int i=0;i<40;i++){
      float at=start+i*.04f;raw.frame(at,raw.origin,1.8f,2.7f);rawFilm.frame(at,rawFilm.origin,1.8f,2.7f);
      ok(Arrays.equals(points(raw),points(rawFilm))&&!rawFilm.cinemaGlowAllowed(),"image actual raw point output unchanged");
    }
    CinematicStyle style=film.cinema;
    for(int color:new int[]{0x123456,0xff3344,0xaaffda})
      ok(style.color(color,.7f,true)==color&&style.cool(color,true)==color,"explicit palette unchanged");
  }
  static void smokeAndBudget(){
    CinematicStyle style=new CinematicStyle(opts(true,0));FloatBuffer f=FloatBuffer.allocate(4096*8);
    for(int i=0;i<300;i++)f.put(0).put(0).put(.1f).put(1).put(1).put(1).put(.17f).put(0);
    f.put(.95f).put(.95f).put(.02f).put(1).put(1).put(1).put(.17f).put(0);
    int kept=style.capSmoke(f,301,20,1.5f);
    float a=f.get(6),b=f.get((kept-1)*8+6);
    ok(kept==CinematicStyle.MAX_LOCAL_SMOKE+1&&style.keptGround==20&&a>.003f&&
       1-Math.pow(1-1.06*a,kept-1)<=.55001&&b>.1f,"local dense smoke thinned without vanishing or overbright overlap");
    FloatBuffer faint=FloatBuffer.allocate(8);faint.put(0).put(0).put(.1f).put(1).put(1).put(1).put(.002f).put(0);
    ok(style.capSmoke(faint,1,0,1)==1&&faint.get(6)==.002f,"positive faint smoke is preserved, never artificially raised");
    for(int i=0;i<60;i++)style.cost(Quality.HIGH,55_000_000L,55_000_000L+i*3000);
    ok(style.budget.stage>0&&style.budget.targetNs==CinematicStyle.REQUESTED_FRAME_NS,
        "a sustained 55ms callback cannot normalize its 55ms actual render cost");
    style.cost(Quality.HIGH,9_000_000L,1_000_000_000L);
    ok(style.budget.stage==0&&style.budget.streakNs==0,"pause/reset by idle gap");
    for(int i=0;i<60;i++)style.cost(Quality.HIGH,55_000_000L,55_000_000L);
    ok(style.budget.stage>0,"pressure reappears after resume");
    style.reset(Quality.HIGH);ok(style.budget.stage==0,"explicit reset");
  }
  // Matched reference from the previous accepted cinematic runtime acba5a2,
  // same seed/options/phase/pose. Quantized point totals and RGB sums guard
  // other long-tail families against a gold-willow-only sample adjustment.
  static void nonTargetRegression(){
    int[] types={5,12,14,24,33};
    int[][] counts={{8026,8057,4069,1508,237},{15252,15275,7003,2662,355},
        {15717,15746,2993,62,0},{15836,15755,10387,2994,108},{2232,2235,1027,378,50}};
    double[][] totals={{3076.0600757,2732.2986029,453.8387407,53.0466851,4.6747461},
        {4923.5888914,4476.1418686,698.5248561,94.8985602,6.6237624},
        {6205.5854397,5463.7248548,244.2753629,1.0451599,0},
        {6971.7060324,5770.9291154,930.9517906,76.2155947,1.8397745},
        {1250.8662905,1097.9886973,147.3852271,15.1884071,.9650044}};
    float[] phases={.17f,.31f,.69f,.86f,1.04f};
    for(int i=0;i<types.length;i++){
      int type=types[i];int[] o=opts(true,0);o[0]=type;
      Show shot=new Show(o,Show.upright(0,Show.elevation(o)),null);
      shot.random.setSeed(781920);shot.artRandom.setSeed(82);shot.cityRandom.setSeed(218);shot.next=Float.MAX_VALUE;
      Show.Shell shell=shot.new Shell(0,0,0,0,450,1,type);shot.shells.add(shell);
      ok(!shot.cinema.goldWillow(type,null)&&!shot.cinema.goldWillow(2,ArtMixCheck.art(true,0)),
          "gold sample correction scoped to ordinary ID2 only");
      for(int j=0;j<phases.length;j++){
        int actual=shot.frame(shell.time+phases[j]*shell.life,shot.origin,1.8f,2.7f);double sum=0;
        for(int k=0;k<shot.points.limit();k++)if(k%8>=3&&k%8<=5)sum+=shot.points.get(k);
        ok(actual==counts[i][j],"previous cinema mark count type "+type+" phase "+phases[j]);
        ok(Math.abs(sum-totals[i][j])<=Math.max(.01,totals[i][j]*.00002),
            "previous cinema RGB energy type "+type+" phase "+phases[j]+" old="+totals[i][j]+" actual="+sum);
      }
    }
  }
  static void primarySlots(){
    // Close view would have both old glow and core. They must not be
    // reintroduced on low/adaptively reduced cinematic quality.
    int[] lo=opts(true,0);lo[Quality.KEY]=Quality.LOW;
    Show low=new Show(lo,Show.upright(0,0),null);
    low.m=Show.upright(0,0);low.fx=low.fy=1.8f;
    low.cinemaHead(0,250,0,2.02f,0xffbe67,1.95f,0,0,0,true,true,
        CinematicSpark.GOLD_WILLOW,.31f,1,true);
    ok(low.points.position()/8==1,"close LOW gold willow keeps previous one-slot cinematic head");
    Show high=new Show(opts(true,0),Show.upright(0,0),null);
    high.m=Show.upright(0,0);high.fx=high.fy=1.8f;
    high.cinemaHead(0,250,0,2.02f,0xffbe67,1.95f,0,0,0,true,true,
        CinematicSpark.GOLD_WILLOW,.31f,1,true);
    int full=high.points.position()/8;
    ok(full==3,"close HIGH full stage uses original three head slots at most");
    for(int i=0;i<100;i++)high.cinema.cost(Quality.HIGH,60_000_000L,60_000_000L);
    ok(high.cinema.budget.stage==CinematicBudget.MINIMAL,"sustained cost reduces decorations");
    high.points.clear();
    high.cinemaHead(0,250,0,2.02f,0xffbe67,1.95f,0,0,0,true,true,
        CinematicSpark.GOLD_WILLOW,.31f,1,true);
    ok(high.points.position()/8==1,"close HIGH adaptive stage keeps only mandatory point");
  }
  static void fidelity(){
    ok(CinematicStyle.willowWeight(.10f,.69f)>.60f&&CinematicStyle.willowWeight(1,.31f)==1,
        "willow material cannot multiply away the already-fading old spark");
    ok(CinematicStyle.willowTail(.8f,.1f)>.55f&&CinematicStyle.willowWidth(2,.4f)>1.5f,
        "existing willow trail keeps readable material without extra samples");
    float original=1.95f,head=CinematicStyle.willowHeadStrength(original,3,true,true,Quality.HIGH);
    ok(head>original&&head<=original+1.08f+.17f+.0001f,"head replacement uses only old head/core/halo energy");
    ok(CinematicStyle.willowHeadStrength(original,1,true,true,Quality.STANDARD)==original,
        "one slot does not steal the unavailable decoration energy");
    ok(CinematicStyle.branchAccent(.31f)>1.3f&&CinematicStyle.branchAccent(.25f)==1&&CinematicStyle.branchAccent(.37f)==1,
        "narrow branch-local pulse, no extra lifetime");
    int selected=0;
    for(int i=0;i<1024;i++)if(CinematicStyle.relightBranch(i,.317f))selected++;
    ok(selected>70&&selected<220,"fixed sparse branch subset");
  }
  static void giant(){
    int[] a=opts(false,0),b=opts(true,0);
    for(int[] o:new int[][]{a,b}){o[GiantShow.KEY]=4;o[GiantShow.SIZE]=1;o[GiantShow.MODE]=0;o[GiantShow.SPARKS]=4;}
    float[] pose=Show.upright(0,GiantShow.PITCH);
    Show old=new Show(a,pose,null),film=new Show(b,pose,null);
    old.frame(0,pose,1.6f,1.9f);film.frame(0,pose,1.6f,1.9f);
    GiantShow g=old.giant,h=film.giant;
    ok(g.count==h.count&&Arrays.equals(g.coords,h.coords)&&g.burst==h.burst&&g.life==h.life,"giant baseline geometry and timing preserved");
    float[] originalHead=new float[3],cinemaHead=new float[3];int tracked=0;
    for(int i=0;i<g.count;i++){
      boolean visible=g.displayHead(i,g.burst+g.life*.31f,originalHead),same=h.displayHead(i,h.burst+h.life*.31f,cinemaHead);
      ok(visible==same&&(!visible||Arrays.equals(originalHead,cinemaHead)),"tracked branch world coordinate identical");
      if(visible&&CinematicStyle.relightBranch(i,g.seed[i]))tracked++;
    }
    ok(tracked>0&&!g.displayHead(0,g.burst+g.life,originalHead),"ROI references existing living branches only");
    int different=0;
    for(int i=1;i<100;i++){
      float t=g.burst+g.life*i/100f;
      int x=old.frame(t,pose,1.6f,1.9f),y=film.frame(t,pose,1.6f,1.9f);
      ok(x<=70000&&y<=70000&&old.totalShells==film.totalShells,"giant global budget, no extra event");
      if(!Arrays.equals(points(old),points(film)))different++;
    }
    ok(different>50,"giant actual CPU display changes");
  }
  public static void main(String[] args){comparison();smokeAndBudget();nonTargetRegression();primarySlots();fidelity();giant();System.out.println("PASS CinematicStyleCheck "+checks+" runtime assertions; legacy/palette/image/scene/giant/smoke/caps/pressure (CPU samples)");}
}
