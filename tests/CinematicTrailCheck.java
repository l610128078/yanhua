package cn.sky.bloom;

import java.util.Random;

final class CinematicTrailCheck {
  static int checks;
  static void ok(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
  static void near(double a,double b,double eps,String m){ok(Math.abs(a-b)<=eps,m+": "+a+" != "+b);}
  static CinematicTrail.Sample sample(boolean on,CinematicTrail.Style s,float u,double phase,long id,
      float width,float light,int rgb,int cold,boolean preserve,float wx,float wy,float max){
    CinematicTrail.Sample out=new CinematicTrail.Sample();
    CinematicTrail.sample(on,s,u,phase,id,width,light,rgb,cold,preserve,wx,wy,max,out);
    return out;
  }
  static void same(CinematicTrail.Sample a,CinematicTrail.Sample b,String m){
    ok(a.width==b.width&&a.intensity==b.intensity&&a.rgb==b.rgb&&a.offsetX==b.offsetX&&a.offsetY==b.offsetY,m);
  }

  static void material(){
    int rgb=0xfff3a54f,cold=0x00a44c26;
    for(CinematicTrail.Style s:CinematicTrail.Style.values()){
      float lastWidth=Float.MAX_VALUE;
      double lastDrift=-1;
      for(int i=0;i<=1000;i++){
        float u=i/1000f;
        CinematicTrail.Sample legacy=sample(false,s,u,4.2,207,2.25f,1.9f,rgb,cold,false,.3f,-.4f,6);
        ok(legacy.width==2.25f&&legacy.intensity==1.9f&&legacy.rgb==rgb&&legacy.offsetX==0&&legacy.offsetY==0,
            "disabled exact material passthrough");
        CinematicTrail.Sample a=sample(true,s,u,4.2,207,2.25f,1.9f,rgb,cold,false,.3f,-.4f,6);
        ok(a.width>0&&a.width<=lastWidth&&a.intensity>=0&&a.intensity<=1.9f,"taper / attenuation");
        lastWidth=a.width;
        double d=Math.hypot(a.offsetX,a.offsetY);
        ok(d+1e-6>=lastDrift&&d<=6,"old tail drifts more with cap");lastDrift=d;
        ok(a.offsetX>=0&&a.offsetY<=0&&(a.rgb>>>24)==(rgb>>>24),"wind direction and alpha");
        CinematicTrail.Sample original=sample(true,s,u,4.2,207,2.25f,1.9f,rgb,cold,true,.3f,-.4f,6);
        ok(original.rgb==rgb,"fixed/image color preserved");
        if(i==0)same(legacy,a,"head unchanged");
        if(i==1000)ok(a.intensity==0&&a.rgb!=rgb,"oldest endpoint gently extinct and cooled");
      }
      CinematicTrail.Sample noWind=sample(true,s,.8f,3,4,2,1,rgb,cold,false,0,0,9);
      ok(noWind.offsetX==0&&noWind.offsetY==0,"zero wind");
    }
    // Material identity under a quality change: exactly the same historical coordinate.
    for(int i=0;i<=12;i++){
      float l=i/12f,h=(2*i)/24f;
      same(sample(true,CinematicTrail.Style.WILLOW,l,9-l,44,1.5f,3,rgb,cold,false,.5f,.8f,4),
           sample(true,CinematicTrail.Style.WILLOW,h,9-h,44,1.5f,3,rgb,cold,false,.5f,.8f,4),
           "shared history samples agree across density");
    }
  }

  static void historyAndProfiles(){
    for(CinematicTrail.Style s:CinematicTrail.Style.values()){
      for(int count=0;count<=128;count++){
        float previous=-1;
        float span=CinematicTrail.historySpan(s,1,.7f,true);
        ok(span>=0&&span<=.7f&&span<=1.28f,"history never predates phase");
        for(int k=0;k<=count;k++){
          float off=CinematicTrail.historyOffset(span,k,count);
          ok(off>=previous&&off<=span,"history monotonic / bounded");previous=off;
        }
      }
      ok(CinematicTrail.historySpan(s,1,3,false)==1&&CinematicTrail.historySpan(s,1,.1f,false)==1,"disabled exact legacy span regardless of history (legacy guards retained)");
      ok(CinematicTrail.historySpan(s,1,0,true)==0,"empty history");
      for(int count=1;count<=64;count++){
        near(CinematicTrail.historyOffset(.9f,count,count),.9,1e-6,"last sample");
      }
    }
    ok(CinematicTrail.historySpan(CinematicTrail.Style.WILLOW,1,3,true)>
       CinematicTrail.historySpan(CinematicTrail.Style.PEONY,1,3,true),"willow longer than peony");
    ok(CinematicTrail.historySpan(CinematicTrail.Style.CHRYSANTHEMUM,1,3,true)>
       CinematicTrail.historySpan(CinematicTrail.Style.PEONY,1,3,true),"chrysanthemum longer than peony");
    CinematicTrail.Sample palm=sample(true,CinematicTrail.Style.PALM,.85f,8,4,2,2,0xd2ac55,0x9b4524,false,1,0,4);
    CinematicTrail.Sample silver=sample(true,CinematicTrail.Style.SILVER_WATERFALL,.85f,8,4,2,2,0xd2ac55,0x9b4524,false,1,0,4);
    ok(palm.width>silver.width,"thicker palm branch and fine silver trail");
    CinematicTrail.Sample willow=sample(true,CinematicTrail.Style.WILLOW,.85f,8,4,2,2,0xd2ac55,0x9b4524,false,1,0,4);
    ok(willow.offsetX>palm.offsetX,"older willow strands drift farther");
    Random random=new Random(93);
    for(int i=0;i<10000;i++){
      int requested=random.nextInt(140)-10,remaining=random.nextInt(140)-10;
      int n=CinematicTrail.sampleCount(requested,remaining);
      ok(n>=0&&n==Math.max(0,Math.min(requested,remaining)),"budget exact");
    }
  }

  // One immutable synthetic on-screen curve, same seed and pose. Compare prior
  // displayed history to the new material. The current head and cue coordinate
  // are identical; older positions move smoothly within the visual drift allowance.
  static void sampleCurve(CinematicTrail.Style s){
    Random random=new Random(207);
    double phase=random.nextDouble()*Math.PI*2;float now=.9f,configured=.55f;
    int rgb=0xffcf68,cold=0xce6330;
    float span=CinematicTrail.historySpan(s,configured,now,true);
    double lastX=0,lastY=0,lastEmission=now;
    int n=96;
    for(int i=0;i<=n;i++){
      float u=i/(float)n;
      double oldAt=now-CinematicTrail.historyOffset(configured,i,n),at=now-CinematicTrail.historyOffset(span,i,n);
      double oldX=18*Math.sin(oldAt+phase),oldY=14*Math.cos(oldAt+phase);
      double x=18*Math.sin(at+phase),y=14*Math.cos(at+phase);
      CinematicTrail.Sample a=sample(true,s,u,at,207,2.2f,1.8f,rgb,cold,false,.55f,-.44f,.7f);
      CinematicTrail.Sample b=sample(false,s,u,oldAt,207,2.2f,1.8f,rgb,cold,false,.55f,-.44f,.7f);
      double dx=x+a.offsetX,dy=y+a.offsetY;
      ok(at>=0&&at<=lastEmission+1e-7,"same already existing visual phase");
      ok(Math.hypot(a.offsetX,a.offsetY)<=.7,"only bounded trail decoration");
      if(i==0){near(dx,oldX,1e-7,"fixed head x");near(dy,oldY,1e-7,"fixed head y");same(a,b,"head material identical");}
      else ok(Math.hypot(dx-lastX,dy-lastY)<.30,"continuous history sample path");
      lastX=dx;lastY=dy;lastEmission=at;
      if(i==n)ok(a.intensity==0,"soft endpoint");
    }
    // Smooth opacity for adjacent fractional/time samples, without any skipped segment.
    CinematicTrail.Sample a=sample(true,s,.83f,.71,207,2.2f,1.8f,rgb,cold,false,.55f,-.44f,.7f);
    CinematicTrail.Sample b=sample(true,s,.8301f,.7101,207,2.2f,1.8f,rgb,cold,false,.55f,-.44f,.7f);
    near(a.intensity,b.intensity,.006,"no flicker jump");
    near(a.width,b.width,.006,"no width jump");
  }

  static void invalid(){
    CinematicTrail.Sample out=new CinematicTrail.Sample();
    CinematicTrail.sample(true,null,Float.NaN,Double.NaN,4,Float.NaN,Float.POSITIVE_INFINITY,
        0x123456,0xabcd12,false,Float.POSITIVE_INFINITY,Float.NaN,Float.MAX_VALUE,out);
    ok(out.width==0&&out.intensity==0&&out.rgb==0x123456&&out.offsetX==0&&out.offsetY==0,"invalid safe");
    for(int i=0;i<1000;i++){
      float u=i*.001f;
      CinematicTrail.sample(true,null,u,Double.MAX_VALUE,Long.MIN_VALUE,Float.MAX_VALUE,Float.MAX_VALUE,
          -1,0,false,Float.MAX_VALUE,-Float.MAX_VALUE,Float.MAX_VALUE,out);
      ok(Float.isFinite(out.width)&&Float.isFinite(out.intensity)&&Float.isFinite(out.offsetX)&&Float.isFinite(out.offsetY),
          "finite extreme caller values");
    }
    ok(CinematicTrail.historySpan(null,Float.NaN,1,true)==0,"invalid span");
    ok(CinematicTrail.historyOffset(-1,3,6)==0&&CinematicTrail.historyOffset(1,3,0)==0,"invalid count/offset");
    ok(CinematicTrail.sampleCount(Integer.MAX_VALUE,0)==0,"no history budget");
    boolean thrown=false;
    try{CinematicTrail.sample(false,null,0,0,0,1,1,0,0,true,0,0,0,null);}catch(IllegalArgumentException e){thrown=true;}
    ok(thrown,"explicit bad reuse buffer");
  }

  public static void main(String[] args){
    material();historyAndProfiles();
    sampleCurve(CinematicTrail.Style.WILLOW);
    sampleCurve(CinematicTrail.Style.GIANT_CROWN);
    sampleCurve(CinematicTrail.Style.ASCENT);
    invalid();
    System.out.println("PASS CinematicTrailCheck: "+checks+" assertions (synthetic digital visual material, head/cue unchanged, continuity, LOD and budget)");
  }
}
