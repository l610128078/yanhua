package cn.sky.bloom;

final class CinematicBudgetCheck {
  static long checks;
  static final long TARGET=16_666_667L;
  static final long FAST=12_000_000L,SLOW=24_000_000L,NEUTRAL=17_000_000L;
  private static void ok(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
  private static CinematicBudget.State repeat(CinematicBudget.State s,boolean enabled,
        int quality,long duration,long target,int count){
    for(int i=0;i<count;i++)s=CinematicBudget.sample(s,enabled,quality,duration,target);
    return s;
  }
  public static void main(String[] args){
    for(int quality=Quality.LOW;quality<=Quality.HIGH;quality++){
      CinematicBudget.State s=CinematicBudget.reset(true,quality);
      ok(s.stage==0&&s.userQuality==quality,"initial tier");
      s=repeat(s,true,quality,999_000_000L,TARGET,1);ok(s.stage==0,"single stall");
      s=repeat(s,true,quality,NEUTRAL,TARGET,1);
      s=repeat(s,true,quality,SLOW,TARGET,24);ok(s.stage==0,"below overload duration");
      s=repeat(s,true,quality,SLOW,TARGET,1);ok(s.stage==1,"sustained overload");
      s=repeat(s,true,quality,SLOW,TARGET,25);ok(s.stage==2,"step two");
      s=repeat(s,true,quality,SLOW,TARGET,25);ok(s.stage==3,"step three");
      s=repeat(s,true,quality,SLOW,TARGET,100);ok(s.stage==3,"floor");
      s=repeat(s,true,quality,FAST,TARGET,208);ok(s.stage==3,"below recovery time");
      s=repeat(s,true,quality,FAST,TARGET,1);ok(s.stage==2,"recovery one step");
      s=repeat(s,true,quality,FAST,TARGET,209);ok(s.stage==1,"recovery second");
      s=repeat(s,true,quality,FAST,TARGET,209);ok(s.stage==0,"recovery full");
      for(int i=0;i<2000;i++){
        s=CinematicBudget.sample(s,true,quality,i%2==0?SLOW:FAST,TARGET);
        ok(s.stage==0&&s.userQuality==quality,"alternating noise doesn't flap");
      }
      s=repeat(s,true,quality,SLOW,TARGET,24);
      s=repeat(s,true,quality,NEUTRAL,TARGET,1);
      s=repeat(s,true,quality,SLOW,TARGET,24);ok(s.stage==0,"neutral breaks continuity");
      for(long bad:new long[]{0,-1,Long.MIN_VALUE,Long.MAX_VALUE,1_000_000_001L}){
        s=repeat(s,true,quality,bad,TARGET,1);
        s=repeat(s,true,quality,SLOW,TARGET,24);
        ok(s.stage==0,"bad sample breaks overload");
      }
      s=repeat(s,true,quality,SLOW,TARGET,1);ok(s.stage==1,"subsequent real streak");
      s=repeat(s,true,quality,FAST,TARGET,100);
      s=repeat(s,true,quality,FAST,33_333_333L,100);
      ok(s.stage==1,"changed frame target resets evidence");
      s=repeat(s,false,quality,SLOW,TARGET,1000);ok(s.stage==0&&!s.cinematic,"old style unchanged");
      s=repeat(s,true,quality,SLOW,TARGET,75);ok(s.stage==3,"degrades again");
      int nextQuality=(quality+1)%3;
      s=repeat(s,true,nextQuality,SLOW,TARGET,1);ok(s.stage==0&&s.userQuality==nextQuality,"new user tier respected");
    }
    CinematicBudget.State invalid=CinematicBudget.reset(true,99);
    ok(invalid.userQuality==Quality.STANDARD,"invalid tier fallback");
    long[] badTargets={0,-1,1_000_000L,Long.MAX_VALUE};
    for(long t:badTargets)ok(repeat(invalid,true,1,SLOW,t,100).stage==0,"invalid target ignored");

    CinematicBudget.State[] stages=new CinematicBudget.State[4];
    stages[0]=CinematicBudget.reset(true,Quality.HIGH);
    for(int i=1;i<4;i++)stages[i]=repeat(stages[i-1],true,Quality.HIGH,SLOW,TARGET,25);
    for(int cap=0;cap<=4096;cap++){
      int lastSmoke=cap,lastEmber=cap,lastTrail=cap,lastGlow=cap;
      for(int stage=0;stage<4;stage++){
        CinematicBudget.Limits l=CinematicBudget.limits(stages[stage],cap,cap,cap,cap);
        ok(l.smoke<=lastSmoke&&l.smoke>=0,"bounded monotone smoke");
        ok(l.decorativeEmbers<=lastEmber&&l.decorativeEmbers>=0,"bounded monotone embers");
        ok(l.extraTrailSamples<=lastTrail&&l.extraTrailSamples>=0,"bounded monotone extras");
        ok(l.extraGlowPasses<=lastGlow&&l.extraGlowPasses>=0,"bounded monotone glow");
        if(stage==0)ok(l.smoke==cap&&l.decorativeEmbers==cap&&l.extraTrailSamples==cap&&l.extraGlowPasses==cap,"baseline identity");
        lastSmoke=l.smoke;lastEmber=l.decorativeEmbers;lastTrail=l.extraTrailSamples;lastGlow=l.extraGlowPasses;
      }
    }
    for(int stage=0;stage<4;stage++){
      CinematicBudget.Limits l=CinematicBudget.limits(stages[stage],Integer.MAX_VALUE,-1,0,Integer.MAX_VALUE);
      ok(l.smoke>0&&l.decorativeEmbers==0&&l.extraTrailSamples==0,"extreme cap safe");
      for(int n=0;n<2048;n++){
        boolean a=CinematicBudget.keepOptional(n,l.emberStride);
        ok(a==(n%l.emberStride==0)&&a==CinematicBudget.keepOptional(n,l.emberStride),"stable selection");
      }
    }
    ok(!CinematicBudget.keepOptional(-1,1)&&!CinematicBudget.keepOptional(0,0),"invalid selector");
    // Test existing quality caps under changing measured pressure; event/primary
    // geometry is not an input or output of this pure display-only API.
    for(int quality=0;quality<3;quality++){
      CinematicBudget.State s=CinematicBudget.reset(true,quality);
      for(int frame=0;frame<240;frame++){
        s=CinematicBudget.sample(s,true,quality,frame<100?SLOW:FAST,TARGET);
        int cap=Quality.trailBudget(quality);
        CinematicBudget.Limits l=CinematicBudget.limits(s,256,512,cap,3);
        ok(l.extraTrailSamples<=cap&&s.userQuality==quality,"existing quality maximum and setting");
      }
    }
    System.out.println("CinematicBudgetCheck PASS, "+checks+" assertions (synthetic timing and caps; no device measurement)");
  }
}
