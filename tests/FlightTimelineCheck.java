package cn.sky.bloom;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Independent pure-Java check; integration registers this entrypoint in check.sh. */
final class FlightTimelineCheck {
  private static final long PERIOD=FlightTimeline.DURATION_US, SEED=0x736b79626c6f6f6dL;
  static void check(boolean ok,String what) {
    if (!ok) throw new AssertionError(what);
  }
  static void rejects(Runnable action,String what) {
    try { action.run(); throw new AssertionError("accepted "+what); }
    catch (IllegalArgumentException expected) { }
  }
  static void near(double a,double b,double tolerance,String what) {
    check(Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a-b)<=tolerance,
        what+" expected="+a+" actual="+b);
  }
  static FlightTimeline.Region region(String id,double x,double y,double z,double a,double b,double c) {
    return new FlightTimeline.Region(id,x,y,z,a,b,c);
  }
  // Exact agreed fixture for WORLD's fictional display-space region contract.
  static Map<String,FlightTimeline.Region> lookup() {
    Map<String,FlightTimeline.Region> result=new LinkedHashMap<>();
    result.put(FlightTimeline.NEAR,region(FlightTimeline.NEAR,-55,170,95,40,42,34));
    result.put(FlightTimeline.WEST,region(FlightTimeline.WEST,-160,330,145,60,55,60));
    result.put(FlightTimeline.EAST,region(FlightTimeline.EAST,155,345,145,60,55,60));
    result.put(FlightTimeline.FAR,region(FlightTimeline.FAR,0,570,200,76,66,75));
    result.put(FlightTimeline.OVERVIEW,region(FlightTimeline.OVERVIEW,0,430,250,95,90,80));
    return result;
  }
  static void poseEqual(FlightTimeline.Pose a,FlightTimeline.Pose b,double tolerance,String msg) {
    near(a.east,b.east,tolerance,msg+" east");near(a.north,b.north,tolerance,msg+" north");
    near(a.up,b.up,tolerance,msg+" up");near(FlightTimeline.angleDelta(a.yaw,b.yaw),0,tolerance,msg+" yaw");
    near(a.pitch,b.pitch,tolerance,msg+" pitch");
    near(FlightTimeline.angleDelta(a.roll,b.roll),0,tolerance,msg+" roll");
    near(a.viewScale,b.viewScale,tolerance,msg+" scale");
    check(java.util.Objects.equals(a.focusRegion,b.focusRegion),msg+" focus tag");
  }
  static void cueEqual(FlightTimeline.Cue a,FlightTimeline.Cue b) {
    check(a.id.equals(b.id)&&a.cycle==b.cycle&&a.slot==b.slot&&a.seed==b.seed
        &&a.startUs==b.startUs&&a.burstUs==b.burstUs&&a.endUs==b.endUs
        &&a.regionId.equals(b.regionId)&&a.styleHint==b.styleHint,"cue fields "+a.id);
    near(a.center.east,b.center.east,0,a.id+" center east");
    near(a.center.north,b.center.north,0,a.id+" center north");
    near(a.center.up,b.center.up,0,a.id+" center up");
  }
  static void cueListEqual(List<FlightTimeline.Cue> a,List<FlightTimeline.Cue> b) {
    check(a.size()==b.size(),"cue list size");
    for(int i=0;i<a.size();i++) cueEqual(a.get(i),b.get(i));
  }
  static long frameTime(int frame,int fps) { return ((long)frame*1_000_000L)/fps; }
  static boolean has(List<FlightTimeline.Cue> list,String id) {
    for(FlightTimeline.Cue c:list)if(c.id.equals(id))return true;
    return false;
  }
  static List<FlightTimeline.Cue> collect(FlightTimeline timeline,int fps,int seconds) {
    List<FlightTimeline.Cue> found=new ArrayList<>();
    Set<String> ids=new HashSet<>();
    long prev=-1;
    for(int frame=0;frame<=seconds*fps;frame++){
      long now=frameTime(frame,fps);
      for(FlightTimeline.Cue c:timeline.newlyActiveCues(prev,now)){
        check(ids.add(c.id),"duplicate scheduled ID "+c.id);
        check(prev<c.startUs&&c.startUs<=now&&now<c.endUs,"active frame semantics");
        found.add(c);
      }
      prev=now;
    }
    return found;
  }

  static void timeAndCues(FlightTimeline a,Map<String,FlightTimeline.Region> map) {
    FlightTimeline b=new FlightTimeline(SEED,map::get);
    int common=0;
    for(int i=0;i<=30*60;i+=2){
      long t30=frameTime(i/2,30),t60=frameTime(i,60);
      check(t30==t60,"rational frame partition");
      FlightTimeline.Frame x=a.frameAt(t30),y=b.frameAt(t60);
      check(x.timeUs==y.timeUs&&x.cycle==y.cycle&&x.localUs==y.localUs,"absolute time/cycle");
      poseEqual(x.pose,y.pose,0,"30/60fps common sample "+i);
      cueListEqual(x.active,y.active);
      common++;
    }
    List<FlightTimeline.Cue> thirty=collect(a,30,90),sixty=collect(b,60,90);
    cueListEqual(thirty,sixty);
    check(thirty.size()==a.cueCountPerCycle()*3+1,"all cycle events + first of next");
    System.out.println("Timeline: "+common+" exact shared 30/60fps pose+cue snapshots, "
        +thirty.size()+" ordered starts across 90 seconds");

    List<FlightTimeline.Cue> first=a.cuesForCycle(0),second=a.cuesForCycle(1);
    long prior=-1;int nseed=0,offsets=0;
    FlightTimeline changed=new FlightTimeline(SEED+1,map::get);
    Set<String> all=new HashSet<>();
    for(int i=0;i<first.size();i++) {
      FlightTimeline.Cue c=first.get(i),d=second.get(i),other=changed.cuesForCycle(0).get(i);
      check(all.add(c.id)&&all.add(d.id),"unique cycle/slot IDs");
      check(c.startUs>=prior&&c.startUs<c.burstUs&&c.burstUs<c.endUs,"chronological cue "+c.id);
      check(c.startUs<PERIOD&&c.endUs-c.startUs<PERIOD,"bounded visual life");
      check(d.startUs-c.startUs==PERIOD&&d.burstUs-c.burstUs==PERIOD
          &&d.endUs-c.endUs==PERIOD&&d.seed!=c.seed,"cycle timing + seed");
      check(other.id.equals(c.id)&&other.startUs==c.startUs&&other.burstUs==c.burstUs
          &&other.regionId.equals(c.regionId)&&other.styleHint==c.styleHint,"seed does not change choreography");
      check(other.seed!=c.seed,"seed derivation changes");
      FlightTimeline.Region r=map.get(c.regionId);
      check(r!=null&&Math.abs(c.center.east-r.east)<=r.halfEast
          &&Math.abs(c.center.north-r.north)<=r.halfNorth
          &&Math.abs(c.center.up-r.up)<=r.halfUp,"cue outside region");
      if(c.styleHint==FlightTimeline.HERO){
        near(c.center.east,r.east,0,"hero fixed center east");
        near(c.center.north,r.north,0,"hero fixed center north");
        near(c.center.up,r.up,0,"hero fixed center up");
      }
      if(c.center.east!=other.center.east||c.center.north!=other.center.north||c.center.up!=other.center.up)
        offsets++;
      prior=c.startUs;nseed++;

      check(has(a.activeCues(c.startUs),c.id),"start inclusive");
      check(c.startUs==0||!has(a.activeCues(c.startUs-1),c.id),"before start excluded");
      check(has(a.activeCues(c.endUs-1),c.id)&&!has(a.activeCues(c.endUs),c.id),"end exclusive");
      check(has(a.newlyActiveCues(c.startUs-1,c.startUs),c.id),"new start exactly once");
      check(!has(a.newlyActiveCues(c.startUs,c.startUs+1),c.id),"already reported");
    }
    check(nseed==a.cueCountPerCycle()&&offsets>0,"nonzero supporting region offsets");
    check(a.newlyActiveCues(PERIOD,PERIOD).isEmpty(),"zero elapsed frame");
    check(has(a.activeCues(PERIOD),"cycle:0-slot:20")
        &&has(a.activeCues(PERIOD),"cycle:1-slot:0"),"seam preserves older cue and new cycle");
    check(!has(a.activeCues(PERIOD+3_200_000),"cycle:0-slot:20"),"old cycle retired");
    long farTime=100_000L*PERIOD+2_000_000;
    List<FlightTimeline.Cue> late=a.newlyActiveCues(-1,farTime);
    cueListEqual(late,a.activeCues(farTime));
    check(late.size()<=a.cueCountPerCycle()*2,"large jump bounded");
    check(a.activeCues(FlightTimeline.MAX_TIME_US).size()<=a.cueCountPerCycle()*2,
        "upper long timestamp safe");
    rejects(()->a.frameAt(-1),"negative scene time");
    rejects(()->a.frameAt(Long.MAX_VALUE),"overflow time");
    rejects(()->a.cuesForCycle(-1),"negative cycle");
    rejects(()->a.cuesForCycle(Long.MAX_VALUE),"overflow cycle");
    rejects(()->a.newlyActiveCues(1,0),"backwards clock");
    rejects(()->a.newlyActiveCues(-2,0),"bad initial sentinel");
    try{first.clear();throw new AssertionError("mutable cycle cue list");}
    catch(UnsupportedOperationException expected){}
    try{a.activeCues(0).clear();throw new AssertionError("mutable active cue list");}
    catch(UnsupportedOperationException expected){}
    long[] marks=a.markerTimesUs();marks[0]=42;
    check(a.markerTimesUs()[0]==0,"mutable marker array");
    System.out.println("Timeline: 21 slots per cycle, deterministic seeds, [start,end), seam retention, bounded skip and immutable snapshots");
  }

  /** Independent mathematical display projection following Show.upright / stroke.
   * This is a composition check, not a claim about actual device/GLES rendering.
   */
  static double[] projected(FlightTimeline.Pose p,double x,double y,double z,double aspect) {
    double de=x-p.east,dn=y-p.north,du=z-p.up;
    double s=Math.sin(p.yaw),c=Math.cos(p.yaw),v=Math.sin(p.pitch),u=Math.cos(p.pitch);
    double right=c*de-s*dn,up=-s*v*de-c*v*dn+u*du,depth=s*u*de+c*u*dn+v*du;
    double cr=Math.cos(p.roll),sr=Math.sin(p.roll),rx=right*cr+up*sr,uy=up*cr-right*sr;
    double fx=p.viewScale/Math.max(1,aspect),fy=fx*aspect;
    return new double[]{fx*rx/depth,fy*uy/depth,depth};
  }
  static void framingAndContinuity(FlightTimeline timeline,Map<String,FlightTimeline.Region> map){
    long[] markerTimes=timeline.markerTimesUs();
    double[] aspects={9.0/16,16.0/9};
    int framing=0;
    for(long mark:markerTimes){
      FlightTimeline.Pose p=timeline.poseAt(mark);
      FlightTimeline.Region r=map.get(p.focusRegion);
      check(r!=null,"marker focus available");
      for(double aspect:aspects){
        double[] projected=projected(p,r.east,r.north,r.up,aspect);
        check(projected[2]>5,"marker positive display depth "+mark);
        near(projected[0],0,1e-8,"marker horizontal");
        near(projected[1],0,1e-8,"marker vertical");
        framing++;
      }
      if(mark>0){
        FlightTimeline.Pose before=timeline.poseAt(mark-1000),after=timeline.poseAt(mark+1000);
        check(Math.hypot(before.east-after.east,before.north-after.north)<.01
            &&Math.abs(before.up-after.up)<.01,"beat continuity "+mark);
        check(Math.abs(FlightTimeline.angleDelta(before.yaw,after.yaw))<.001
            &&Math.abs(before.pitch-after.pitch)<.001,"display angle continuity "+mark);
      }
    }
    poseEqual(timeline.poseAt(0),timeline.poseAt(PERIOD),0,"closed loop");
    poseEqual(timeline.poseAt(PERIOD),timeline.poseAt(PERIOD*2),0,"closed repeat");
    // Representative active, actually bloomed cue center within picture at each
    // chosen authored shot; not simply counting that some particle exists.
    int[] slots={0,1,2,5,8,10,15,18};
    long[] shots={1_500_000,5_200_000,7_000_000,10_500_000,16_000_000,
        18_000_000,23_000_000,27_000_000};
    List<FlightTimeline.Cue> cues=timeline.cuesForCycle(0);
    for(int i=0;i<slots.length;i++){
      FlightTimeline.Cue cue=cues.get(slots[i]);
      long at=shots[i];
      check(cue.burstUs<=at&&at<cue.endUs,"selected cue bloomed at authored beat");
      for(double aspect:aspects){
        double[] v=projected(timeline.poseAt(at),cue.center.east,cue.center.north,cue.center.up,aspect);
        check(v[2]>5&&Math.abs(v[0])<=.8&&Math.abs(v[1])<=.8,
            "bloom center outside picture: "+cue.id+" "+Arrays.toString(v));
        framing++;
      }
    }
    System.out.println("Timeline: "+framing+" portrait/landscape geometric center checks (not device/GLES proof)");
  }
  static void resumeAndValidation(FlightTimeline timeline,Map<String,FlightTimeline.Region> map) {
    long start=9_500_000,duration=FlightTimeline.DEFAULT_RESUME_US;
    FlightTimeline.Pose captured=new FlightTimeline.Pose(85,202,119,
        Math.PI-.03,.1,-.02,1.5,null);
    FlightTimeline.Resume resume=timeline.resumeFrom(captured,start,duration);
    poseEqual(resume.poseAt(start),captured,0,"resume initial exact captured pose");
    FlightTimeline.Pose firstMs=resume.poseAt(start+1000);
    check(Math.hypot(firstMs.east-captured.east,firstMs.north-captured.north)<.001
        &&Math.abs(FlightTimeline.angleDelta(captured.yaw,firstMs.yaw))<.001,"resume no first-frame jump");
    for(long t=start;t<=start+duration;t+=37_000){
      FlightTimeline.Pose p=resume.poseAt(t);
      check(Double.isFinite(p.east)&&Double.isFinite(p.north)&&Double.isFinite(p.up)
          &&Double.isFinite(p.pitch)&&Double.isFinite(p.yaw),"valid blended frame");
      cueListEqual(timeline.activeCues(t),timeline.frameAt(t).active);
    }
    poseEqual(resume.poseAt(start+duration),timeline.poseAt(start+duration),0,"resume final exact timeline pose");
    poseEqual(resume.poseAt(start+duration+1),timeline.poseAt(start+duration+1),0,"resume stays current");
    FlightTimeline.Pose almost=resume.poseAt(start+duration-1000);
    FlightTimeline.Pose direct=timeline.poseAt(start+duration-1000);
    near(almost.east,direct.east,.001,"resume approaches current target");
    near(almost.north,direct.north,.001,"resume approaches current target");
    near(FlightTimeline.angleDelta(almost.yaw,direct.yaw),0,.001,"resume angle short arc");
    near(FlightTimeline.angleDelta(Math.PI-.01,-Math.PI+.01),.02,1e-10,"short angular interpolation wrap");
    rejects(()->resume.poseAt(start-1),"resume backwards");
    rejects(()->timeline.resumeFrom(captured,start,0),"zero resume duration");
    rejects(()->timeline.resumeFrom(null,start,duration),"null manual pose");
    // Pause and reattach are no elapsed scene time; no event state is mutated.
    poseEqual(timeline.poseAt(7000000),timeline.poseAt(7000000),0,"paused repeated sample");
    cueListEqual(timeline.activeCues(7000000),timeline.activeCues(7000000));
    Map<String,FlightTimeline.Region> duplicate=lookup();
    FlightTimeline snapshot=new FlightTimeline(SEED,duplicate::get);
    duplicate.clear();
    poseEqual(snapshot.poseAt(5200000),timeline.poseAt(5200000),0,"lookup frozen");
    cueListEqual(snapshot.cuesForCycle(0),timeline.cuesForCycle(0));
    rejects(()->new FlightTimeline(SEED,null),"missing lookup");
    rejects(()->new FlightTimeline(SEED,id->null),"missing region");
    rejects(()->new FlightTimeline(SEED,id->map.get(FlightTimeline.NEAR)),"wrong region ID");
    rejects(()->region("test",Double.NaN,0,0,0,0,0),"invalid center");
    rejects(()->region("test",0,0,0,-1,0,0),"invalid bounds");
    rejects(()->new FlightTimeline.Pose(0,0,0,0,Double.NaN,0,1,null),"invalid pose");
    rejects(()->new FlightTimeline.Pose(0,0,0,0,0,0,0,null),"invalid view scale");
    System.out.println("Timeline: resume/pause, latest scene time, angle wrap, region freeze and invalid input checks");
  }

  public static void main(String[] args){
    Map<String,FlightTimeline.Region> map=lookup();
    FlightTimeline timeline=new FlightTimeline(SEED,map::get);
    timeAndCues(timeline,map);
    framingAndContinuity(timeline,map);
    resumeAndValidation(timeline,map);
    System.out.println("FlightTimeline deterministic scenic composition checks passed");
  }
}
