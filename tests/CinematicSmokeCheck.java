package cn.sky.bloom;

import java.util.Random;

final class CinematicSmokeCheck {
  private static int assertions;
  private static void check(boolean ok,String label){
    assertions++;
    if(!ok)throw new AssertionError(label);
  }
  private static int r(int x){return (x>>16)&255;}
  private static int b(int x){return x&255;}
  private static boolean same(CinematicSmoke.Sample a,CinematicSmoke.Sample b){
    return a.visible==b.visible&&a.radiusScale==b.radiusScale&&a.spreadScale==b.spreadScale
        &&a.driftX==b.driftX&&a.driftY==b.driftY&&a.lift==b.lift&&a.opacity==b.opacity
        &&a.rgb==b.rgb&&a.seed==b.seed;
  }
  private static CinematicSmoke.Puff puff(float age,float life,float seed,float windX,float windY){
    return new CinematicSmoke.Puff(age,life,3,5,8,seed,windX,windY,0x313540,.15f);
  }
  private static CinematicSmoke.Light light(int color,float x,float strength){
    return new CinematicSmoke.Light(x,5,8,color,strength,20);
  }

  public static void main(String[] ignored){
    CinematicSmoke.Puff old=puff(2,10,.42f,1,-1);
    CinematicSmoke.Light red=light(0xff2010,3,1),blue=light(0x1020ff,3,1);
    CinematicSmoke.Sample noStyle=CinematicSmoke.air(false,true,old,new CinematicSmoke.Light[]{blue},1,4096);
    check(noStyle.visible&&noStyle.rgb==old.neutralRgb&&noStyle.opacity==old.opacity,"legacy RGB/opacity");
    check(noStyle.radiusScale==1&&noStyle.spreadScale==1&&noStyle.driftX==0&&noStyle.driftY==0
        &&noStyle.lift==0&&noStyle.seed==old.seed,"legacy geometry/seed");
    check(!CinematicSmoke.air(true,false,old,null,0,1).visible,"smoke off");
    check(!CinematicSmoke.ground(true,true,false,old,null,0,1).visible,"ground-smoke off");
    check(CinematicSmoke.ground(true,true,true,old,null,0,1).visible,"ground smoke on");
    check(CinematicSmoke.groundGlow(false,true,.2f,1,.17f)==.17f,"legacy ground glow");
    check(CinematicSmoke.groundGlow(true,false,.2f,1,.17f)==0,"ground glow off independent");
    check(CinematicSmoke.groundGlow(true,true,.05f,1,.17f)>CinematicSmoke.groundGlow(true,true,.9f,1,.17f),"ground glow decay");
    check(CinematicSmoke.groundGlow(true,true,1,1,.17f)==0,"ground glow expiry");

    CinematicSmoke.Light[] redFrame={red}, blueFrame={blue};
    CinematicSmoke.Sample oldRed=CinematicSmoke.air(true,true,old,redFrame,1,1);
    CinematicSmoke.Sample oldBlue=CinematicSmoke.air(true,true,old,blueFrame,1,1);
    CinematicSmoke.Sample neutral=CinematicSmoke.air(true,true,old,null,0,1);
    check(r(oldRed.rgb)>b(oldRed.rgb)&&b(oldBlue.rgb)>r(oldBlue.rgb),"residual smoke re-lit red then blue");
    check(oldRed.rgb!=oldBlue.rgb&&oldBlue.rgb!=neutral.rgb&&neutral.rgb==old.neutralRgb,"no persistent tint");
    check(same(oldBlue,CinematicSmoke.air(true,true,old,blueFrame,1,1)),"same snapshot deterministic");
    check(oldRed.opacity==oldBlue.opacity&&oldRed.radiusScale==oldBlue.radiusScale,"light independent geometry/alpha");
    CinematicSmoke.Sample distant=CinematicSmoke.air(true,true,old,new CinematicSmoke.Light[]{light(0xff2010,200,1)},1,1);
    check(r(oldRed.rgb)>r(distant.rgb)&&r(distant.rgb)>=r(neutral.rgb),"near light stronger");
    CinematicSmoke.Light[] crowded=new CinematicSmoke.Light[25];
    for(int i=0;i<crowded.length;i++)crowded[i]=i%2==0?red:blue;
    CinematicSmoke.Sample both=CinematicSmoke.air(true,true,old,crowded,25,1);
    CinematicSmoke.Sample twelve=CinematicSmoke.air(true,true,old,crowded,12,1);
    check(same(both,twelve),"bounded existing active flashes");
    check(r(both.rgb)<255&&b(both.rgb)<255&&r(both.rgb)>r(neutral.rgb)&&b(both.rgb)>b(neutral.rgb),"overlap chroma no white clipping");

    check(!CinematicSmoke.air(true,true,puff(-1,10,.5f,0,0),null,0,1).visible,"before birth");
    check(!CinematicSmoke.air(true,true,puff(0,10,.5f,0,0),null,0,1).visible,"smooth entrance");
    check(!CinematicSmoke.air(true,true,puff(10,10,.5f,0,0),null,0,1).visible,"expired");
    check(!CinematicSmoke.air(true,true,puff(1,0,.5f,0,0),null,0,1).visible,"invalid lifetime");
    check(!CinematicSmoke.air(true,true,puff(Float.NaN,10,.5f,0,0),null,0,1).visible,"invalid age");
    check(!CinematicSmoke.air(true,true,puff(1,Float.POSITIVE_INFINITY,.5f,0,0),null,0,1).visible,"nonfinite life");
    float prevRadius=1;
    for(int i=1;i<100;i++){
      CinematicSmoke.Sample s=CinematicSmoke.air(true,true,puff(i/10f,10,.45f,1,-1),redFrame,1,1);
      check(s.radiusScale>=prevRadius&&s.radiusScale<=1.83f,"bounded expansion");
      prevRadius=s.radiusScale;
      check(s.opacity<=.15f&&s.opacity>=0,"alpha never above existing");
      check(Math.abs(s.driftX)<=.411f&&Math.abs(s.driftY)<=.411f&&s.lift>=0&&s.lift<=.48f,"bounded decorative offsets");
    }
    check(CinematicSmoke.air(true,true,puff(.01f,10,.5f,0,0),null,0,1).opacity<.001f,"soft entrance");
    check(CinematicSmoke.air(true,true,puff(9.99f,10,.5f,0,0),null,0,1).opacity<.001f,"soft exit");

    for(int n=1;n<=CinematicSmoke.BUFFER_CAPACITY;n++){
      float cap=CinematicSmoke.opacityCap(n);
      check(cap>=0&&cap<=CinematicSmoke.MAX_PUFF_ALPHA,"individual cap");
      double total=-Math.expm1(n*Math.log1p(-cap));
      check(total<=CinematicSmoke.MAX_OVERLAP_ALPHA+1e-6,"group composite bound");
    }
    check(CinematicSmoke.sampleCount(-1,20)==0&&CinematicSmoke.sampleCount(20,-1)==0,"negative budget");
    check(CinematicSmoke.sampleCount(5000,5000)==4096&&CinematicSmoke.sampleCount(20,3)==3
        &&CinematicSmoke.sampleCount(2,3)==2,"never grow puff or buffer counts");

    Random random=new Random(93024L);
    for(int i=0;i<5000;i++){
      float age=random.nextFloat()*9.99f,seed=random.nextFloat();
      CinematicSmoke.Puff p=puff(age,10,seed,random.nextFloat()*4-2,random.nextFloat()*4-2);
      int overlap=random.nextInt(4096)+1;
      CinematicSmoke.Sample a=CinematicSmoke.air(true,true,p,redFrame,1,overlap);
      CinematicSmoke.Sample z=CinematicSmoke.air(true,true,p,redFrame,1,overlap);
      check(same(a,z),"same seed/time");
      check(a.opacity>=0&&a.opacity<=CinematicSmoke.opacityCap(overlap),"bounded overlap output");
      check(Float.isFinite(a.radiusScale)&&Float.isFinite(a.driftX)&&Float.isFinite(a.driftY),"finite");
      check(a.rgb>=0&&a.rgb<=0xffffff,"valid RGB");
      check(p.age==age&&p.seed==seed&&p.x==3&&p.y==5&&p.z==8,"input unchanged");
    }
    CinematicSmoke.Light invalid=new CinematicSmoke.Light(Float.NaN,0,0,0xffffff,1,10);
    check(same(neutral,CinematicSmoke.air(true,true,old,new CinematicSmoke.Light[]{null,invalid},10,1)),"invalid lights ignored");
    check(same(neutral,CinematicSmoke.air(true,true,old,redFrame,-1,1)),"negative light count");
    System.out.println("CinematicSmokeCheck PASS: "+assertions+" assertions");
  }
}
