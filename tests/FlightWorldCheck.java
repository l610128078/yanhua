package cn.sky.bloom;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pure JVM checks. Actual GLES decoration and Show integration must be tested on the combination branch. */
final class FlightWorldCheck {
  static final long S=FlightWorld.SECOND_US;
  static int checks;

  static void check(boolean condition,String message){
    checks++;if(!condition)throw new AssertionError(message);
  }
  static void reject(Runnable work,String message){
    checks++;
    try{work.run();}catch(IllegalArgumentException|UnsupportedOperationException expected){return;}
    throw new AssertionError(message);
  }
  static FlightWorld.Vec3 p(double e,double n,double u){return new FlightWorld.Vec3(e,n,u);}

  static void geometry(){
    FlightWorld.Scene scene=new FlightWorld.Scene(2027), same=new FlightWorld.Scene(2027),
        varied=new FlightWorld.Scene(2028);
    check(scene.landmarks.equals(same.landmarks),"same seed geometry");
    check(scene.regions.equals(same.regions),"same seed regions");
    check(scene.regions.equals(varied.regions),"palette change must not shift display regions");
    check(!scene.landmarks.equals(varied.landmarks),"decorative seed variation");
    check(scene.landmarks.size()<=FlightWorld.MAX_LANDMARKS,"static geometry budget");
    check(scene.regions.size()==5,"regions");
    Set<String> ids=new HashSet<>();
    for(FlightWorld.Landmark l:scene.landmarks){
      check(ids.add(l.id),"unique landmark id");
      check(scene.landmark(l.id)==l,"stable landmark lookup");
      FlightWorld.Landmark other=varied.landmark(l.id);
      check(other!=null&&other.kind==l.kind,"stable seeded identity");
      if(l.kind!=FlightWorld.Kind.BUILDING)check(other.center.equals(l.center),"fixed scene location");
      check(l.halfExtents.east>0&&l.halfExtents.north>0&&l.halfExtents.up>=0,"valid geometry extents");
      check(l.emissive>=0&&l.emissive<=1,"bounded glow");
    }
    check(scene.landmark("sea").center.up==0&&scene.landmark("sea").halfExtents.up==0,"water datum");
    check(scene.landmark("shore.west").center.east<0&&scene.landmark("shore.east").center.east>0,"opposing banks");
    check(scene.landmark("bridge.deck").center.equals(p(0,460,16)),"fixed bridge deck");
    check(scene.landmark("bridge.pylon.west").center.east==-105&&scene.landmark("bridge.pylon.east").center.east==105,
        "fixed bridge pylons");
    String[] regionIds={"region.near","region.west","region.east","region.far","region.overview"};
    FlightWorld.Vec3[] centers={p(-55,170,95),p(-160,330,145),p(155,345,145),p(0,570,200),p(0,430,250)};
    for(int i=0;i<regionIds.length;i++){
      FlightWorld.Region r=scene.requireRegion(regionIds[i]);
      check(r.center.equals(centers[i]),"shared timeline geometry");
      FlightWorld.Landmark platform=scene.landmark(r.platformId);
      check(platform!=null&&platform.kind==FlightWorld.Kind.PLATFORM,"fixed platform reference");
      check(r.ground.equals(p(platform.center.east,platform.center.north,platform.top())),"platform top datum");
      check(scene.region(r.id)==r,"stable region lookup");
      check(r.contains(p(r.center.east-r.halfEast,r.center.north-r.halfNorth,r.center.up-r.halfUp)),"lower inclusive bounds");
      check(r.contains(p(r.center.east+r.halfEast,r.center.north+r.halfNorth,r.center.up+r.halfUp)),"upper inclusive bounds");
      check(!r.contains(p(r.center.east-r.halfEast-.0001,r.center.north,r.center.up)),"left rejection");
      check(!r.contains(p(r.center.east+r.halfEast+.0001,r.center.north,r.center.up)),"right rejection");
      check(!r.contains(p(r.center.east,r.center.north+r.halfNorth+.0001,r.center.up)),"north rejection");
      check(!r.contains(p(r.center.east,r.center.north,r.center.up-r.halfUp-.0001)),"height rejection");
    }
    check(scene.region("unknown")==null&&scene.landmark("unknown")==null,"missing lookups");
    reject(()->scene.requireRegion("unknown"),"unknown region accepted");
    reject(()->scene.landmarks.clear(),"mutable landmarks");
    reject(()->scene.regions.clear(),"mutable regions");
  }

  static FlightWorld.Cue cue(FlightWorld.Scene scene,String id,long start){
    return scene.cue(id,"region.near",77,start,start+S,start+5*S,0);
  }

  static void viewAndLifetime(){
    FlightWorld.Scene scene=new FlightWorld.Scene(77);
    FlightWorld.World world=new FlightWorld.World(scene);
    FlightWorld.Cue c=cue(scene,"demo",0);
    FlightWorld.Cue future=scene.cue("future","region.east",99,2*S,3*S,6*S,4);
    FlightWorld.Snapshot initial=world.advanceTo(0,Arrays.asList(future,c));
    check(initial.activeCues.equals(Collections.singletonList(c))&&initial.scheduledCount==2,"active and pending");
    check(world.advanceTo(0,Arrays.asList(c,c,future)).scheduledCount==2,"equal time idempotence");
    check(world.snapshot().activeCues.get(0)==c,"persistent object identity");
    check(initial.landmarks==scene.landmarks&&initial.regions==scene.regions,"immutable shared geometry");
    check(c.id.equals("0:demo")&&c.slotId.equals("demo"),"canonical timeless slot identifier");
    check(c.center.equals(p(-55,170,95))&&c.ground.equals(p(-55,170,4)),"world display and platform coordinates");
    check(!c.burstAt(S-1)&&c.burstAt(S),"exact burst boundary");
    check(c.ageAfterBurstSeconds(S/2)==-.5&&c.ageAfterBurstSeconds(S)==0,"absolute event phase");
    FlightWorld.Vec3[] eyes={FlightWorld.START_EYE,p(10,8,34),p(-310,470,25),p(400,800,300),p(-800,-500,120),FlightWorld.START_EYE};
    FlightWorld.Vec3 firstRelative=c.centerRelativeTo(eyes[0]);
    FlightWorld.Vec3 bridgeRelative=scene.landmark("bridge.deck").relativeTo(eyes[0]);
    for(FlightWorld.Vec3 eye:eyes){
      FlightWorld.Vec3 relative=c.centerRelativeTo(eye),ground=c.groundRelativeTo(eye);
      FlightWorld.Vec3 bridge=scene.landmark("bridge.deck").relativeTo(eye);
      check(relative.equals(p(c.center.east-eye.east,c.center.north-eye.north,c.center.up-eye.up)),"relative now");
      check(ground.up==4-eye.up,"deck altitude relative to eye");
      check(bridge.equals(p(-eye.east,460-eye.north,16-eye.up)),"static decor parallax");
      // For a virtual view facing north then south, projected depth reverses; data itself never changes.
      double northDepth=relative.north,southDepth=-relative.north;
      check(northDepth==-southDepth&&world.snapshot().activeCues.get(0)==c,"view rotation independent of scene");
    }
    check(c.centerRelativeTo(eyes[5]).equals(firstRelative),"revisit returns exact relative center");
    check(scene.landmark("bridge.deck").relativeTo(eyes[5]).equals(bridgeRelative),"revisit returns exact bridge");
    check(world.advanceTo(2*S).activeCues.equals(Arrays.asList(c,future)),"future cue activates without resubmission");
    check(world.advanceTo(5*S-1).activeCues.contains(c),"last active instant");
    check(world.advanceTo(5*S,Collections.singletonList(c)).activeCues.equals(Collections.singletonList(future)),"expired stale cue not replayed");
    check(world.advanceTo(6*S).activeCues.isEmpty()&&world.snapshot().scheduledCount==0,"expired cues retired");
    check(initial.activeCues.equals(Collections.singletonList(c))&&initial.elapsedUs==0,"old snapshot unchanged");
    reject(()->initial.activeCues.clear(),"mutable active snapshot");
    check(world.advanceTo(6*S).scheduledCount==0,"zero delta after retirement");
    FlightWorld.Cue next=cue(scene,"demo",7*S);
    check(!next.id.equals(c.id),"loop slot gets a new time-bound id");
    check(world.advanceTo(7*S,Collections.singletonList(next)).activeCues.equals(Collections.singletonList(next)),"next loop new event");
    FlightWorld.Cue revived=scene.cue("demo","region.near",77,0,S,9*S,0);
    reject(()->world.advanceTo(8*S,Collections.singletonList(revived)),"retired identity with extended lifetime revived");
    check(world.elapsedUs()==7*S&&world.snapshot().activeCues.equals(Collections.singletonList(next)),"revival rejection atomic");
    check(world.advanceTo(20*S,Collections.singletonList(revived)).activeCues.isEmpty(),"stale extended cue beyond lifetime bound ignored");
  }

  static void invalidAndCapacity(){
    FlightWorld.Scene scene=new FlightWorld.Scene(9);
    FlightWorld.World world=new FlightWorld.World(scene);
    FlightWorld.Cue valid=cue(scene,"one",0);
    world.advanceTo(0,Collections.singletonList(valid));
    reject(()->p(Double.NaN,0,0),"NaN point accepted");
    reject(()->p(0,Double.POSITIVE_INFINITY,0),"infinite point accepted");
    reject(()->FlightWorld.relative(valid.center,p(FlightWorld.MAX_COORD+1,0,0)),"unbounded view accepted");
    reject(()->scene.cue("id","not-a-region",0,0,S,2*S,0),"unknown region accepted");
    reject(()->scene.cue("id","region.east",0,0,S,2*S,0,p(-999,0,20)),"out-of-region anchor accepted");
    reject(()->scene.cue("id","region.near",0,0,S,2*S,0,null),"null center accepted");
    reject(()->scene.cue("bad id","region.near",0,0,S,2*S,0),"invalid ID accepted");
    reject(()->scene.cue("id","region.near",0,-1,S,2*S,0),"negative begin accepted");
    reject(()->scene.cue("id","region.near",0,S,S-1,2*S,0),"inverted burst accepted");
    reject(()->scene.cue("id","region.near",0,0,S,S,0),"zero postburst duration accepted");
    reject(()->scene.cue("id","region.near",0,0,S,FlightWorld.MAX_CUE_DURATION_US+1,0),"unbounded lifetime accepted");
    reject(()->scene.cue("id","region.near",0,0,S,2*S,-1),"invalid style accepted");
    FlightWorld.Cue conflict=scene.cue("one","region.east",77,0,S,5*S,0);
    FlightWorld.Cue future=cue(scene,"future",2*S);
    reject(()->world.advanceTo(S,Arrays.asList(future,conflict)),"conflicting cue identity accepted");
    check(world.elapsedUs()==0&&world.snapshot().scheduledCount==1&&world.snapshot().activeCues.get(0)==valid,
        "conflict leaves old state and time intact");
    reject(()->world.advanceTo(-1),"clock regression accepted");
    reject(()->world.advanceTo(S,null),"null schedule accepted");
    reject(()->world.advanceTo(S,Arrays.asList(future,null)),"null event accepted");
    check(world.elapsedUs()==0&&world.snapshot().scheduledCount==1,"malformed batch atomic");
    reject(()->world.advanceTo(0,Collections.singletonList(cue(scene,"too-far",FlightWorld.MAX_LOOKAHEAD_US+1))),"far future accepted");
    check(world.advanceTo(0,Collections.singletonList(cue(scene,"boundary",FlightWorld.MAX_LOOKAHEAD_US))).scheduledCount==2,
        "lookahead boundary");
    FlightWorld.World bounded=new FlightWorld.World(scene);
    List<FlightWorld.Cue> full=new ArrayList<>();
    for(int i=0;i<FlightWorld.MAX_CUES;i++)full.add(cue(scene,"many-"+i,0));
    check(bounded.advanceTo(0,full).activeCues.size()==FlightWorld.MAX_CUES,"exact event budget");
    reject(()->bounded.advanceTo(S,Collections.singletonList(cue(scene,"overflow",S))),"live event budget ignored");
    check(bounded.elapsedUs()==0&&bounded.snapshot().scheduledCount==FlightWorld.MAX_CUES,"budget rejection atomic");
    full.add(cue(scene,"extra",0));
    reject(()->bounded.advanceTo(0,full),"input budget ignored");
    check(bounded.advanceTo(5*S).scheduledCount==0,"expired capacity reclaimed");
    FlightWorld.World retired=new FlightWorld.World(scene);
    // Invalid high-frequency schedule cannot grow the recent identity window without a bound.
    int batches=FlightWorld.MAX_RECENT_RETIRED/FlightWorld.MAX_CUES;
    for(int i=0;i<batches;i++){
      long start=2L*i;List<FlightWorld.Cue> burst=new ArrayList<>();
      for(int j=0;j<FlightWorld.MAX_CUES;j++)burst.add(scene.cue("slot-"+j,"region.near",0,start,start,start+1,0));
      retired.advanceTo(start,burst);
    }
    long boundary=2L*batches;
    retired.advanceTo(boundary);
    check(retired.recentRetiredCount()==FlightWorld.MAX_RECENT_RETIRED,"recent retirement budget exact boundary");
    FlightWorld.Cue excess=scene.cue("extra","region.near",0,boundary,boundary,boundary+1,0);
    retired.advanceTo(boundary,Collections.singletonList(excess));
    reject(()->retired.advanceTo(boundary+1),"recent retired identity budget ignored");
    check(retired.elapsedUs()==boundary&&retired.snapshot().activeCues.size()==1,"recent budget rejection atomic");
    check(retired.advanceTo(FlightWorld.MAX_CUE_DURATION_US+boundary+1).scheduledCount==0&&retired.recentRetiredCount()==0,
        "recent identity budget releases after maximum legal lifetime");
    FlightWorld.Clock clock=new FlightWorld.Clock();
    check(clock.advanceTo(0)==0&&clock.advanceTo(S)==S,"clock equal/forward");
    reject(()->clock.advanceTo(S-1),"clock allowed backwards");
    check(clock.elapsedUs()==S,"clock stays intact");
    FlightWorld.Cue limit=scene.cue("limit","region.far",0,Long.MAX_VALUE-2*S,Long.MAX_VALUE-S,Long.MAX_VALUE,0);
    FlightWorld.World farTime=new FlightWorld.World(scene);
    check(farTime.advanceTo(Long.MAX_VALUE-2*S,Collections.singletonList(limit)).activeCues.size()==1,"large valid elapsed time");
    check(farTime.advanceTo(Long.MAX_VALUE).scheduledCount==0,"last timestamp expiry without overflow");
  }

  static List<FlightWorld.Cue> schedule(FlightWorld.Scene scene){
    List<FlightWorld.Cue> all=new ArrayList<>();
    String[] regions={"region.near","region.west","region.east","region.far","region.overview"};
    for(int i=0;i<100;i++){
      long start=i*970_000L;
      all.add(scene.cue("loop-"+i,regions[i%5],1000+i,start,start+1_200_000,end(start),i%12));
    }
    return all;
  }
  static long end(long start){return start+4_250_000L;}
  static List<List<String>> sampleWithFrames(FlightWorld.Scene scene,List<FlightWorld.Cue> schedule,int fps){
    FlightWorld.World w=new FlightWorld.World(scene);
    List<List<String>> checkpoints=new ArrayList<>();
    for(int i=0;i<=100*fps;i++){
      long now=i*S/fps;List<FlightWorld.Cue> incoming=new ArrayList<>();
      for(FlightWorld.Cue c:schedule)if(c.endUs>now&&c.startUs<=now+2*S)incoming.add(c);
      FlightWorld.Snapshot sample=w.advanceTo(now,incoming);
      check(sample.scheduledCount<=FlightWorld.MAX_CUES,"schedule bounded");
      if(i%fps==0){
        ArrayList<String> signature=new ArrayList<>();
        for(FlightWorld.Cue c:sample.activeCues)signature.add(c.id+"|"+c.center+"|"+c.ageAfterBurstSeconds(now));
        checkpoints.add(signature);
      }
    }
    return checkpoints;
  }
  static void frameAndLongRun(){
    FlightWorld.Scene scene=new FlightWorld.Scene(222);
    List<FlightWorld.Cue> schedule=schedule(scene);
    List<List<String>> at30=sampleWithFrames(scene,schedule,30), at60=sampleWithFrames(scene,schedule,60);
    check(at30.size()==101&&at30.equals(at60),"30/60 Hz absolute timestamps and visual event identity agree");
    FlightWorld.World w=new FlightWorld.World(scene);
    // Same repeating slot name over a long fictional viewing session; no unbounded retired-id registry.
    for(int i=0;i<10_000;i++){
      long start=i*6*S;
      FlightWorld.Cue c=cue(scene,"repeated-slot",start);
      FlightWorld.Snapshot s=w.advanceTo(start,Collections.singletonList(c));
      check(s.scheduledCount==1&&s.activeCues.get(0).id.equals(start+":repeated-slot"),"long session unique time-bound identity");
      check(w.recentRetiredCount()<=4,"retired identities bounded by short lifetime window");
    }
    check(w.advanceTo(60_000*S).scheduledCount==0,"long session retires final cue");
    // Stateless snapshot also filters old cues on a jump instead of recreating missed effects.
    FlightWorld.Snapshot jump=scene.snapshot(1000*S,schedule);
    check(jump.activeCues.isEmpty()&&jump.scheduledCount==0,"large observation jump cannot revive expired events");
  }

  public static void main(String[] args){
    geometry();viewAndLifetime();invalidAndCapacity();frameAndLongRun();
    System.out.println("FlightWorld pure checks passed: "+checks+" assertions; 101 matching 30/60 FPS timestamps, 10000 cue lifetimes");
  }
}
