package cn.sky.bloom;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Independent synthetic tests: display logic/math only; actual GLES belongs to integration. */
final class FlightEffectsCheck {
  private static long assertions;
  private static final long DUR=4_000_000L, CLOCK=1_000_000L;
  private static final FlightEffects.Point EYE=point(0,0,32);
  static void check(boolean ok,String what){
    assertions++;
    if(!ok)throw new AssertionError(what);
  }
  static void near(double a,double b,double tol,String what){
    check(Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a-b)<=tol,what+" a="+a+" b="+b);
  }
  static void rejects(Runnable action,String what){
    assertions++;
    try{action.run();throw new AssertionError("accepted "+what);}
    catch(IllegalArgumentException expected){}
  }
  static FlightEffects.Point point(double x,double y,double z){return new FlightEffects.Point(x,y,z);}
  static FlightEffects.Source source(String id,long seed,FlightEffects.Point center,long at,long end,
      double radius,int rgb,double energy){
    return new FlightEffects.Source(id,seed,center,at,end,radius,rgb,energy);
  }
  static List<FlightEffects.Source> sources(int n){
    ArrayList<FlightEffects.Source> list=new ArrayList<>();
    for(int i=0;i<n;i++){
      double angle=i*1.6;
      list.add(source("cue-"+i,100+i,point(Math.cos(angle)*45,70+Math.sin(angle)*30,75+(i%4)*7),
          0,DUR,44+(i%3)*5,0xff9842^(i*12345 & 0xffffff),.5+(i%6)*.08));
    }
    return list;
  }
  static void color(FlightEffects.Color c,String what){
    check(Double.isFinite(c.r)&&Double.isFinite(c.g)&&Double.isFinite(c.b)
        &&c.r>=0&&c.r<=1&&c.g>=0&&c.g<=1&&c.b>=0&&c.b<=1,what+" color bound");
  }
  static void equalColor(FlightEffects.Color a,FlightEffects.Color b,double tolerance,String what){
    near(a.r,b.r,tolerance,what+" red");near(a.g,b.g,tolerance,what+" green");
    near(a.b,b.b,tolerance,what+" blue");
  }
  static void equalPoint(FlightEffects.Point a,FlightEffects.Point b,String what){
    near(a.east,b.east,0,what+" east");near(a.north,b.north,0,what+" north");
    near(a.up,b.up,0,what+" up");
  }
  static void sampleEqual(FlightEffects.Sample a,FlightEffects.Sample b){
    check(a.sourceId.equals(b.sourceId)&&a.kind==b.kind&&a.index==b.index,"sample identity");
    equalPoint(a.point,b.point,"sample position");
    near(a.size,b.size,0,"sample size");near(a.strength,b.strength,0,"sample strength");
    equalColor(a.color,b.color,0,"sample color");
  }
  static void prefix(List<FlightEffects.Sample> small,List<FlightEffects.Sample> large){
    check(small.size()<=large.size(),"nested budget size");
    for(int i=0;i<small.size();i++)sampleEqual(small.get(i),large.get(i));
  }
  static void equalLights(FlightEffects.Frame a,FlightEffects.Frame b){
    check(a.timeUs==b.timeUs&&a.lights.size()==b.lights.size(),"light set");
    near(a.exposureGain,b.exposureGain,0,"exposure");
    for(int i=0;i<a.lights.size();i++){
      FlightEffects.Light x=a.lights.get(i),y=b.lights.get(i);
      check(x.source.id.equals(y.source.id)&&x.source.seed==y.source.seed,"light identity");
      near(x.age,y.age,0,"light age");
      near(x.emission,y.emission,0,"light emission");
      near(x.nearWeight,y.nearWeight,0,"light near");
      near(x.distance,y.distance,0,"light distance");
    }
  }
  static void equalFrame(FlightEffects.Frame a,FlightEffects.Frame b){
    equalLights(a,b);
    check(a.count()==b.count(),"same count");
    prefix(a.glints,b.glints);prefix(a.embers,b.embers);prefix(a.puffs,b.puffs);
  }
  static void checkBudget(FlightEffects.Frame f){
    check(f.glints.size()<=f.limits.glints&&f.embers.size()<=f.limits.embers
        &&f.puffs.size()<=f.limits.puffs&&f.count()<=f.limits.total(),"global overlay budget");
    check(f.exposureGain>0&&f.exposureGain<=1,"exposure bound");
    Set<String> ids=new HashSet<>();
    for(List<FlightEffects.Sample> list:Arrays.asList(f.glints,f.embers,f.puffs)){
      for(FlightEffects.Sample s:list){
        check(ids.add(s.sourceId+"/"+s.kind+"/"+s.index),"duplicate overlay ID");
        color(s.color,"overlay");
        check(Double.isFinite(s.size)&&s.size>0&&Double.isFinite(s.strength)
            &&s.strength>=0&&s.strength<=1&&s.point.up>=0,"finite above virtual water");
      }
    }
  }
  static FlightEffects.Frame effect(long t,FlightEffects.Point p,List<FlightEffects.Source> s,int q){
    return FlightEffects.sample(t,p,s,FlightEffects.Limits.forQuality(q));
  }
  static void deterministicAndBudgets(){
    List<FlightEffects.Source> list=sources(18);
    List<FlightEffects.Source> reversed=new ArrayList<>(list);
    Collections.reverse(reversed);
    FlightEffects.Frame low=effect(CLOCK,EYE,list,0),middle=effect(CLOCK,EYE,list,1),
        high=effect(CLOCK,EYE,list,2),again=effect(CLOCK,EYE,reversed,2);
    equalLights(low,high);equalLights(middle,high);equalFrame(high,again);
    prefix(low.glints,middle.glints);prefix(middle.glints,high.glints);
    prefix(low.embers,middle.embers);prefix(middle.embers,high.embers);
    prefix(low.puffs,middle.puffs);prefix(middle.puffs,high.puffs);
    check(low.count()<middle.count()&&middle.count()<high.count(),"quality offers real extra overlays");
    checkBudget(low);checkBudget(middle);checkBudget(high);
    FlightEffects.Limits capped=FlightEffects.Limits.forQuality(2).capped(7,3,2);
    FlightEffects.Frame cap=FlightEffects.sample(CLOCK,EYE,list,capped);
    check(cap.count()<=12,"custom budget");
    prefix(cap.glints,high.glints);prefix(cap.embers,high.embers);prefix(cap.puffs,high.puffs);
    equalLights(cap,high);
    FlightEffects.Frame empty=FlightEffects.sample(CLOCK,EYE,list,capped.capped(0,0,0));
    check(empty.count()==0&&empty.lights.size()==high.lights.size(),"optional overlays disabled, main event inputs intact");
    equalLights(empty,high);
    try{high.glints.clear();throw new AssertionError("mutable sample output");}
    catch(UnsupportedOperationException expected){}
    try{high.lights.clear();throw new AssertionError("mutable light output");}
    catch(UnsupportedOperationException expected){}
    try{high.puffs.clear();throw new AssertionError("mutable puff output");}
    catch(UnsupportedOperationException expected){}

    List<FlightEffects.Source> one=Collections.singletonList(list.get(0));
    FlightEffects.Frame before=effect(CLOCK,EYE,one,2);
    FlightEffects.Frame moved=effect(CLOCK,point(3,-2,34),one,2);
    // Near/view weight may vary; virtual absolute positions and IDs must not.
    int shared=0;
    for(List<FlightEffects.Sample> seq:Arrays.asList(before.glints,before.embers,before.puffs)){
      List<FlightEffects.Sample> other=seq==before.glints?moved.glints:seq==before.embers?moved.embers:moved.puffs;
      for(FlightEffects.Sample a:seq)for(FlightEffects.Sample b:other)if(a.index==b.index&&a.kind==b.kind){
        equalPoint(a.point,b.point,"moving viewer never reanchors decorative world point");
        check(a.sourceId.equals(b.sourceId),"stable ID after observer moves");shared++;
      }
    }
    check(shared>15,"moving view compared visible decorations");
    List<FlightEffects.Source> different=Collections.singletonList(
        source(one.get(0).id,one.get(0).seed+1,one.get(0).center,0,DUR,one.get(0).radius,
            one.get(0).rgb,one.get(0).energy));
    FlightEffects.Frame changed=effect(CLOCK,EYE,different,2);
    check(!before.glints.isEmpty()&&!changed.glints.isEmpty(),"visible seed samples");
    check(before.glints.get(0).point.east!=changed.glints.get(0).point.east,"seed changes decorative geometry");
    equalPoint(one.get(0).center,different.get(0).center,"seed does not move primary cue");

    for(int i=0;i<=180;i++){
      long t30=(i*1_000_000L)/30,t60=(2L*i*1_000_000L)/60;
      check(t30==t60,"rational common timestamp");
      FlightEffects.Frame f=effect(t30,EYE,one,2);
      equalFrame(f,effect(t60,EYE,one,2));
      checkBudget(f);
    }
    System.out.println("Effects: 181 common 30/60fps samples, input order and seed determinism, anchored world positions, nested quality/custom budgets");
  }

  static void brightnessAndLifetime(){
    FlightEffects.Source bright=source("hero",45,point(0,75,80),100_000,4_100_000,50,0xff4400,1);
    List<FlightEffects.Source> one=Collections.singletonList(bright);
    FlightEffects.Frame before=effect(99_999,EYE,one,2),start=effect(100_000,EYE,one,2),
        inside=effect(340_000,EYE,one,2),after=effect(4_100_000,EYE,one,2);
    check(before.count()==0&&before.lights.isEmpty(),"no decorations before authored visual burst");
    check(start.lights.size()==1&&start.count()==0&&start.exposureGain==1,"burst onset continuous and no early flash");
    check(after.count()==0&&after.lights.isEmpty()&&after.exposureGain==1,"expiry retires decorations");
    check(inside.count()>0&&inside.exposureGain<1,"near flash gets limited smoothly");
    FlightEffects.Frame distant=effect(340_000,point(0,-1500,32),one,2);
    check(distant.count()==0&&distant.exposureGain==1&&distant.lights.size()==1,"far source not decoratively respawned");
    near(inside.lights.get(0).emission,distant.lights.get(0).emission,0,"source event unaffected by camera");
    near(effect(100_001,EYE,one,2).exposureGain,1,1e-8,"smooth onset");
    near(effect(4_099_999,EYE,one,2).exposureGain,1,1e-8,"smooth end");
    FlightEffects.Color limited=FlightEffects.toneMap(8,4,2,.9);
    color(limited,"high output");check(limited.r<.971,"soft peak cap");
    near(limited.r/limited.g,2,1e-10,"hue ratio red/green");
    near(limited.g/limited.b,2,1e-10,"hue ratio green/blue");
    double common=FlightEffects.toneScale(8,.9);
    near(8*common,limited.r,1e-12,"allocation-free tone red");
    near(4*common,limited.g,1e-12,"allocation-free tone green");
    near(2*common,limited.b,1e-12,"allocation-free tone blue");
    near(FlightEffects.toneScale(.3,.8),.8,0,"allocation-free dim gain");
    near(FlightEffects.toneScale(0,.8),.8,0,"allocation-free zero gain");
    near(inside.gainForPeak(8),FlightEffects.toneScale(8,inside.exposureGain),0,"frame tone scale");
    FlightEffects.Color dim=FlightEffects.toneMap(.3,.15,.03,.8);
    near(dim.r,.24,1e-12,"dim light linear below knee");
    near(dim.g,.12,1e-12,"dim green");
    FlightEffects.Color huge=FlightEffects.toneMap(Double.MAX_VALUE,Double.MAX_VALUE/2,0,1);
    color(huge,"finite extreme tone map");near(huge.r/huge.g,2,1e-10,"huge preserved hue");
    double last=-1;
    for(int i=0;i<=2000;i++){
      double current=FlightEffects.toneMap(i/20.0,0,0,1).r;
      check(current>=last&&current<=.97,"continuous monotone tone response");last=current;
    }
    near(FlightEffects.toneMap(.72-1e-6,.1,0,1).r,
        FlightEffects.toneMap(.72+1e-6,.1,0,1).r,2.1e-6,"knee has no step");
    FlightEffects.Source black=source("black",3,point(0,75,70),0,DUR,50,0,1);
    FlightEffects.Frame dark=effect(CLOCK,EYE,Collections.singletonList(black),2);
    check(dark.count()==0&&dark.lights.isEmpty()&&dark.exposureGain==1,"black gives no phantom flash");
    List<FlightEffects.Source> many=sources(FlightEffects.MAX_SOURCES);
    FlightEffects.Frame saturated=effect(CLOCK,EYE,many,2);
    checkBudget(saturated);
    check(saturated.glints.size()==saturated.limits.glints&&saturated.embers.size()==saturated.limits.embers
        &&saturated.puffs.size()==saturated.limits.puffs,"bounded saturation at 128 sources");
    List<FlightEffects.Source> crowded=new ArrayList<>();
    for(int i=0;i<128;i++) crowded.add(source("bright-"+i,i,point(1,1,32),0,DUR,40,0xffffff,1));
    FlightEffects.Frame crowdedFrame=effect(250_000,EYE,crowded,2);
    check(crowdedFrame.exposureGain>0&&crowdedFrame.exposureGain<.1,"soft limit many bright virtual sources");
    checkBudget(crowdedFrame);
    FlightEffects.Frame highAlt=effect(CLOCK,point(0,0,0),
        Collections.singletonList(source("low-art",2,point(0,0,1),0,DUR,500,0xffffff,1)),2);
    checkBudget(highAlt); // Below-water decorative candidates are clipped, not clamped together.
    System.out.println("Effects: no future/expired decor, smooth brightness and hue-safe peak cap, 128-source limits, virtual water clipping");
  }

  static FlightReflection.View view(double aspect){
    double fx=1.35/Math.max(1,aspect),fy=fx*aspect;
    // Fixed fictional look slightly below the horizon, no sensor or navigation.
    return new FlightReflection.View(1,0,0,0,.6,.8,0,.8,-.6,fx,fy);
  }
  static void reflection(){
    FlightEffects.Source light=source("reflected",2,point(0,80,90),0,DUR,35,0xff4400,1);
    FlightEffects.Frame e=effect(CLOCK,point(0,0,30),Collections.singletonList(light),2);
    FlightReflection.Settings off=FlightReflection.Settings.forQuality(2,FlightReflection.Mode.OFF);
    FlightReflection.Settings low=FlightReflection.Settings.forQuality(0,FlightReflection.Mode.GRID);
    FlightReflection.Settings middle=FlightReflection.Settings.forQuality(1,FlightReflection.Mode.GRID);
    FlightReflection.Settings high=FlightReflection.Settings.forQuality(2,FlightReflection.Mode.GRID);
    check(low.mode==FlightReflection.Mode.APPROX&&low.maxPixels==0,"low mode fallback");
    FlightReflection.Frame o=FlightReflection.sample(e,off),a=FlightReflection.sample(e,low),
        b=FlightReflection.sample(e,middle),c=FlightReflection.sample(e,high);
    check(o.lights.isEmpty()&&o.renderGrid(view(16.0/9))==null,"off no lights or grid");
    equalColor(o.sample(0,80,-120),FlightEffects.BLACK,0,"off black additive layer");
    check(a.lights.size()==1&&b.lights.size()==1&&c.lights.size()==1,"same mirrored source");
    check(a.renderGrid(view(16.0/9))==null,"approx no texture allocation");
    FlightReflection.Light l=a.lights.get(0);
    double length=Math.hypot(80,120);
    near(l.dx,0,1e-12,"mirror direction east");near(l.dy,80/length,1e-12,"mirror north");
    near(l.dz,-120/length,1e-12,"mirror below virtual water");
    FlightEffects.Color visible=a.sample(0,80,-120),above=a.sample(0,80,120),
        away=a.sample(0,-80,-120),edge=a.sample(0,1,-.001);
    color(visible,"sample reflected light");
    check(visible.r>0.005&&visible.r>away.r&&visible.r>visible.g&&visible.b==0,"reflected spot follows virtual direction and color");
    equalColor(above,FlightEffects.BLACK,0,"no reflection in sky");
    equalColor(edge,FlightEffects.BLACK,0,"horizon cutoff");
    equalColor(a.sample(0,80,-120),c.sample(0,80,-120),0,"quality only changes reflection sampling budget");

    for(double aspect:new double[]{9.0/16,16.0/9}){
      FlightReflection.View camera=view(aspect);
      FlightReflection.Grid grid=c.renderGrid(camera),smaller=b.renderGrid(camera);
      check(grid.pixelCount()<=high.maxPixels&&grid.width<=72&&grid.height<=72,"high grid bound");
      check(smaller.pixelCount()<=middle.maxPixels&&grid.pixelCount()>smaller.pixelCount(),"resolution quality");
      check(aspect>1?grid.width>grid.height:grid.width<grid.height,"orientation grid shape");
      float[] data=grid.rgbCopy();
      check(data.length==grid.pixelCount()*3,"packed RGB");
      for(int y=0;y<grid.height;y++)for(int x=0;x<grid.width;x++){
        double sx=(2*(x+.5)/grid.width-1)/camera.fx,
            sy=(1-2*(y+.5)/grid.height)/camera.fy;
        FlightEffects.Color exact=c.sample(sx,.8+.6*sy,-.6+.8*sy);
        FlightEffects.Color pix=grid.pixel(x,y);
        equalColor(exact,pix,1e-7,"grid vs angular sample");
        color(pix,"grid pixel");
      }
      check(Arrays.equals(data,c.renderGrid(camera).rgbCopy()),"same-time repeat grid deterministic");
      data[0]=Float.NaN;
      check(Float.isFinite(grid.rgbCopy()[0]),"grid data defensive copy");
      rejects(()->grid.pixel(-1,0),"invalid pixel");
    }
    FlightReflection.Settings reduced=high.capped(1,1);
    check(c.settings.mode==FlightReflection.Mode.GRID&&reduced.maxPixels==1,"no mutation of settings");
    FlightReflection.Grid single=FlightReflection.sample(e,reduced).renderGrid(view(9.0/16));
    check(single.width==1&&single.height==1,"extreme grid reduction");
    FlightReflection.Frame noPixels=FlightReflection.sample(e,high.capped(2,0));
    check(noPixels.settings.mode==FlightReflection.Mode.APPROX&&noPixels.renderGrid(view(1))==null,
        "zero pixel budget uses approximation");
    FlightReflection.Frame noLights=FlightReflection.sample(e,high.capped(0,1000));
    check(noLights.settings.mode==FlightReflection.Mode.OFF&&noLights.lights.isEmpty(),"zero light budget is off");
    FlightReflection.Frame dry=FlightReflection.sample(effect(CLOCK,point(0,0,0),
        Collections.singletonList(light),2),high);
    check(dry.lights.isEmpty(),"eye at water no invalid reflection");
    FlightReflection.Grid dryGrid=dry.renderGrid(view(9.0/16));
    for(float f:dryGrid.rgbCopy())check(f==0,"unlit water layer zero");
    float[] m={1,0,0,0,.6f,-.8f,0,.8f,.6f};
    FlightReflection.View viaShow=FlightReflection.View.fromShowBasis(m,1.35,1.35);
    check(c.renderGrid(viaShow).pixelCount()>0,"Show column projection adaptor");
    List<FlightEffects.Source> many=sources(35),reverse=new ArrayList<>(many);
    Collections.reverse(reverse);
    FlightReflection.Frame ranked=FlightReflection.sample(effect(CLOCK,EYE,many,2),high),
        reranked=FlightReflection.sample(effect(CLOCK,EYE,reverse,2),high),
        firstTwo=FlightReflection.sample(effect(CLOCK,EYE,many,2),high.capped(2,20));
    check(ranked.lights.size()==4&&firstTwo.lights.size()==2,"bounded four lights and cap");
    for(int i=0;i<4;i++){
      FlightReflection.Light x=ranked.lights.get(i),y=reranked.lights.get(i);
      check(x.sourceId.equals(y.sourceId),"source ranking deterministic across permutation");
      near(x.dx,y.dx,0,"same reflected ray");
      near(x.weight,y.weight,0,"same reflected weight");
      if(i<2)check(firstTwo.lights.get(i).sourceId.equals(x.sourceId),"nested reduced light count");
    }
    try{ranked.lights.clear();throw new AssertionError("mutable reflection plan");}
    catch(UnsupportedOperationException expected){}
    rejects(()->a.sample(0,0,0),"zero reflection ray");
    System.out.println("Reflection: OFF/approx/grid fallback, world-space mirror/color, portrait/landscape grids, exact angular samples and bounded 4-light selection");
  }

  static void validationAndFuzz(){
    List<FlightEffects.Source> one=sources(1);
    rejects(()->effect(-1,EYE,one,1),"negative time");
    rejects(()->effect(Long.MAX_VALUE,EYE,one,1),"overflow time");
    rejects(()->effect(CLOCK,null,one,1),"missing eye");
    rejects(()->effect(CLOCK,EYE,null,1),"missing sources");
    rejects(()->effect(CLOCK,EYE,sources(129),1),"too many sources");
    rejects(()->effect(CLOCK,EYE,Arrays.asList(one.get(0),one.get(0)),1),"duplicate cue ID");
    rejects(()->effect(CLOCK,EYE,Arrays.asList(one.get(0),null),1),"null cue");
    rejects(()->point(Double.NaN,0,0),"nonfinite position");
    rejects(()->source("bad",0,EYE,0,DUR,0,0xffffff,1),"zero graphic radius");
    rejects(()->source("bad",0,EYE,0,DUR,Double.POSITIVE_INFINITY,0xffffff,1),"nonfinite radius");
    rejects(()->source("bad",0,EYE,0,0,1,0xffffff,1),"zero lifetime");
    rejects(()->source("bad",0,EYE,0,21_000_000L,1,0xffffff,1),"oversize lifetime");
    rejects(()->source("bad",0,EYE,0,DUR,1,-1,1),"invalid color");
    rejects(()->source("bad",0,EYE,0,DUR,1,0xffffff,Double.NaN),"invalid energy");
    rejects(()->FlightEffects.toneMap(1,1,1,-1),"negative gain");
    rejects(()->FlightEffects.toneMap(Double.NaN,1,1,1),"invalid RGB");
    rejects(()->FlightEffects.Limits.forQuality(3),"invalid quality");
    rejects(()->FlightEffects.Limits.forQuality(1).capped(-1,1,1),"negative cap");
    rejects(()->FlightReflection.Settings.forQuality(3,FlightReflection.Mode.GRID),"invalid reflection quality");
    rejects(()->FlightReflection.Settings.forQuality(1,null),"invalid mode");
    rejects(()->FlightReflection.Settings.forQuality(1,FlightReflection.Mode.GRID).capped(-1,1),"invalid reflection light cap");
    rejects(()->new FlightReflection.View(1,0,0,1,0,0,0,1,0,1,1),"degenerate display view");
    rejects(()->new FlightReflection.View(1,0,0,0,0,1,0,1,0,0,1),"invalid projection");
    Random random=new Random(20261228L);
    for(int i=0;i<180;i++){
      List<FlightEffects.Source> input=sources(1+random.nextInt(48));
      long t=random.nextInt((int)DUR);
      FlightEffects.Point eye=point(random.nextInt(210)-105,random.nextInt(220)-110,random.nextInt(180));
      int quality=random.nextInt(3);
      FlightEffects.Frame f=effect(t,eye,input,quality);
      checkBudget(f);
      List<FlightEffects.Source> shuffled=new ArrayList<>(input);
      Collections.shuffle(shuffled,random);
      equalFrame(f,effect(t,eye,shuffled,quality));
      FlightReflection.Frame r=FlightReflection.sample(f,FlightReflection.Settings.forQuality(quality,
          FlightReflection.Mode.values()[random.nextInt(3)]));
      check(r.lights.size()<=4,"fuzz reflection budget");
      FlightEffects.Color c=r.sample(random.nextDouble()*2-1,random.nextDouble()*2-1,
          random.nextDouble()*2-1);
      color(c,"fuzz reflection");
    }
    System.out.println("Effects: invalid input rejected, 180 seeded mixed quality/time/view/source frames");
  }

  public static void main(String[] args){
    deterministicAndBudgets();brightnessAndLifetime();reflection();validationAndFuzz();
    System.out.println("FlightEffectsCheck passed "+assertions+" assertions");
  }
}
