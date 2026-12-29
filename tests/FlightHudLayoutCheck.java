package cn.sky.bloom;

import java.util.Random;

/** Synthetic window/layout invariants; no device or rendered-screen claim. */
final class FlightHudLayoutCheck {
  private static int assertions;
  private static void check(boolean ok,String what){
    assertions++;
    if(!ok)throw new AssertionError(what);
  }
  private static FlightHudLayout make(int w,int h,int l,int t,int r,int b,float f,
      FlightHudLayout.Hand hand,boolean hud,boolean recording){
    return FlightHudLayout.of(w,h,l,t,r,b,f,hand,hud,recording);
  }
  private static FlightHudLayout.Rect[] controls(FlightHudLayout layout){
    return new FlightHudLayout.Rect[]{layout.exit,layout.route,layout.hudToggle,
        layout.leftPad,layout.rightPad,layout.record,layout.recordStatus};
  }
  private static void verify(FlightHudLayout layout){
    FlightHudLayout.Rect[] all=controls(layout);
    for(int i=0;i<all.length;i++){
      FlightHudLayout.Rect a=all[i];
      check(a.width()>=0&&a.height()>=0,"ordered rectangle");
      check(a.within(layout.safe),"within actual safe rectangle");
      if(!a.isEmpty()){
        check(a.height()>=FlightHudLayout.MIN_TOUCH_DP,"minimum height");
        check(a.width()>=FlightHudLayout.MIN_TOUCH_DP,"minimum width");
        check(a.contains(a.left,a.top)&&!a.contains(a.right,a.top)&&!a.contains(a.left,a.bottom),
            "half-open boundaries");
      }
      for(int j=i+1;j<all.length;j++)check(!a.overlaps(all[j]),"disjoint overlay bounds");
    }
    check(layout.leftPad.isEmpty()==layout.rightPad.isEmpty(),"paired pad visibility");
    if(!layout.leftPad.isEmpty()){
      check(layout.leftPad.width()==layout.leftPad.height(),"left square");
      check(layout.rightPad.width()==layout.leftPad.width()&&
          layout.rightPad.height()==layout.leftPad.height(),"same pad size");
      check(layout.leftPad.width()>=FlightHudLayout.MIN_PAD_DP&&
          layout.leftPad.width()<=FlightHudLayout.MAX_PAD_DP,"bounded pad size");
      check(layout.leftPad.right<=layout.rightPad.left,"stable left/right ownership");
      check(layout.leftPad.bottom==layout.rightPad.bottom,"same bottom baseline");
    }
  }
  private static void visibility(FlightHudLayout visible,FlightHudLayout noRecord,
      FlightHudLayout noHud,FlightHudLayout hidden){
    check(noRecord.leftPad.same(visible.leftPad)&&noRecord.rightPad.same(visible.rightPad),
        "record strip toggle preserves pad geometry");
    check(noRecord.route.same(visible.route)&&noRecord.exit.same(visible.exit)&&
        noRecord.hudToggle.same(visible.hudToggle),"record toggle preserves other controls");
    check(noRecord.record.isEmpty()&&noRecord.recordStatus.isEmpty(),"record strip hidden");
    check(noHud.leftPad.isEmpty()&&noHud.rightPad.isEmpty()&&noHud.route.isEmpty(),
        "HUD hidden but no orphan pad");
    check(noHud.exit.same(visible.exit)&&noHud.hudToggle.same(visible.hudToggle),
        "restore/exit retained");
    check(noHud.record.same(visible.record)&&noHud.recordStatus.same(visible.recordStatus),
        "HUD toggle preserves record strip");
    check(hidden.hudToggle.same(visible.hudToggle)&&hidden.exit.same(visible.exit),
        "both hidden keeps safe restore controls");
    check(!noRecord.padsChangedFrom(visible),"no unnecessary input reset");
    check(noHud.padsChangedFrom(visible)==!visible.leftPad.isEmpty(),"real pad change detected");
  }
  private static void scenario(int w,int h,int l,int t,int r,int b,float scale,boolean full) {
    FlightHudLayout left=make(w,h,l,t,r,b,scale,FlightHudLayout.Hand.LEFT,true,true);
    FlightHudLayout right=make(w,h,l,t,r,b,scale,FlightHudLayout.Hand.RIGHT,true,true);
    verify(left);verify(right);
    if(full){
      check(!left.constrained&&!right.constrained,"normal phone/tablet fits all required controls");
      check(!left.exit.isEmpty()&&!left.route.isEmpty()&&!left.hudToggle.isEmpty()&&
          !left.leftPad.isEmpty()&&!left.record.isEmpty(),"required normal controls present");
    }
    check(left.leftPad.same(right.leftPad)&&left.rightPad.same(right.rightPad),
        "hand preference does not move pads");
    if(!left.record.isEmpty()&&!right.record.isEmpty()){
      check(left.record.left<=right.record.left,"one-hand recording target moves toward preference");
      check(left.record.top==right.record.top,"mirrored recording height");
    }
    FlightHudLayout noRecord=make(w,h,l,t,r,b,scale,FlightHudLayout.Hand.LEFT,true,false);
    FlightHudLayout noHud=make(w,h,l,t,r,b,scale,FlightHudLayout.Hand.LEFT,false,true);
    FlightHudLayout hidden=make(w,h,l,t,r,b,scale,FlightHudLayout.Hand.LEFT,false,false);
    verify(noRecord);verify(noHud);verify(hidden);
    visibility(left,noRecord,noHud,hidden);
  }
  public static void main(String[] args){
    scenario(360,800,0,36,0,28,1,true);           // portrait phone
    scenario(320,640,8,28,4,34,2,true);           // narrow phone, large text
    scenario(800,360,42,0,18,24,1,true);          // landscape cutout
    scenario(1200,800,10,28,80,20,1.6f,true);     // tablet, asymmetric inset
    scenario(800,1200,0,20,0,28,2,true);          // portrait tablet
    scenario(480,240,24,0,12,0,2,true);           // short split-screen
    scenario(160,350,0,0,0,0,1,false);           // constrained split
    scenario(100,90,0,0,0,0,1,false);
    scenario(0,0,0,0,0,0,Float.NaN,false);
    scenario(320,640,200,800,200,800,-1,false);   // impossible safe rect
    scenario(320,640,-1,-1,-1,-1,Float.POSITIVE_INFINITY,true);
    scenario(Integer.MAX_VALUE,Integer.MAX_VALUE,0,0,0,0,2,true);
    scenario(Integer.MAX_VALUE,Integer.MAX_VALUE,Integer.MAX_VALUE-70,Integer.MAX_VALUE-200,
        0,0,2,false);
    FlightHudLayout small=make(47,48,0,0,0,0,1,null,true,true);
    check(small.exit.isEmpty()&&small.hudToggle.isEmpty()&&small.record.isEmpty(),
        "cannot expose undersized targets");
    FlightHudLayout portrait=make(360,800,0,0,0,0,1,null,true,true);
    FlightHudLayout landscape=make(800,360,0,0,0,0,1,null,true,true);
    check(landscape.padsChangedFrom(portrait),"orientation change invalidates old pad geometry");
    // Same seed yields reproducible window configurations. No real device data.
    Random random=new Random(93L);
    for(int i=0;i<12000;i++){
      int w=random.nextInt(1500),h=random.nextInt(1500);
      int l=random.nextInt(151),t=random.nextInt(151),r=random.nextInt(151),b=random.nextInt(151);
      float fs=.5f+random.nextFloat()*3;
      scenario(w,h,l,t,r,b,fs,false);
    }
    System.out.println("Flight HUD safe layout passed ("+assertions+" assertions; 12013 scenarios)");
  }
}
