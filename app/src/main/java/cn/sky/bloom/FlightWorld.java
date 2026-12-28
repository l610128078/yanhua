package cn.sky.bloom;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Original, fictional display geometry and virtual fireworks data. No hardware or location input. */
final class FlightWorld {
  private FlightWorld() {}

  static final long SECOND_US=1_000_000L;
  static final long MAX_CUE_DURATION_US=20*SECOND_US;
  static final long MAX_LOOKAHEAD_US=60*SECOND_US;
  static final int MAX_CUES=128, MAX_LANDMARKS=120, MAX_RECENT_RETIRED=4096;
  // Bound display coordinates well inside finite float projection range.
  static final double MAX_COORD=1_000_000;

  static final class Vec3 {
    final double east,north,up;
    Vec3(double east,double north,double up){
      if(!finite(east)||!finite(north)||!finite(up))throw new IllegalArgumentException("non-finite point");
      this.east=east==0?0:east;this.north=north==0?0:north;this.up=up==0?0:up;
    }
    @Override public boolean equals(Object other){
      if(!(other instanceof Vec3))return false;
      Vec3 p=(Vec3)other;
      return east==p.east&&north==p.north&&up==p.up;
    }
    @Override public int hashCode(){
      int h=Double.valueOf(east).hashCode();h=31*h+Double.valueOf(north).hashCode();
      return 31*h+Double.valueOf(up).hashCode();
    }
    @Override public String toString(){return "("+east+","+north+","+up+")";}
  }

  static final Vec3 START_EYE=new Vec3(0,0,28);

  static boolean finite(double v){return !Double.isNaN(v)&&!Double.isInfinite(v);}
  private static Vec3 worldPoint(Vec3 p){
    if(p==null||Math.abs(p.east)>MAX_COORD||Math.abs(p.north)>MAX_COORD||Math.abs(p.up)>MAX_COORD)
      throw new IllegalArgumentException("point outside fictional display domain");
    return p;
  }
  /** Transform only for rendering; never write this difference back into a world anchor. */
  static Vec3 relative(Vec3 point,Vec3 eye){
    worldPoint(point);worldPoint(eye);
    return new Vec3(point.east-eye.east,point.north-eye.north,point.up-eye.up);
  }

  enum Kind { SEA, SHORE, BUILDING, BRIDGE_DECK, BRIDGE_PYLON, POST, LIGHT, PLATFORM }

  /** Box data (SEA is a plane with zero thickness); colors are synthesized RGB triples. */
  static final class Landmark {
    final String id;
    final Kind kind;
    final Vec3 center,halfExtents;
    final double heading,emissive;
    final int rgb;
    private Landmark(String id,Kind kind,Vec3 center,Vec3 halfExtents,double heading,int rgb,double emissive){
      this.id=id;this.kind=kind;this.center=center;this.halfExtents=halfExtents;
      this.heading=heading;this.rgb=rgb;this.emissive=emissive;
    }
    Vec3 relativeTo(Vec3 eye){return relative(center,eye);}
    double top(){return center.up+halfExtents.up;}
    @Override public boolean equals(Object other){
      if(!(other instanceof Landmark))return false;
      Landmark l=(Landmark)other;
      return id.equals(l.id)&&kind==l.kind&&center.equals(l.center)&&halfExtents.equals(l.halfExtents)
          &&heading==l.heading&&rgb==l.rgb&&emissive==l.emissive;
    }
    @Override public int hashCode(){return id.hashCode();}
  }

  /** Fixed virtual display region, not a physical firing location or trajectory. */
  static final class Region {
    final String id,platformId;
    final Vec3 center,ground;
    final double halfEast,halfNorth,halfUp;
    private Region(String id,Landmark platform,Vec3 center,double halfEast,double halfNorth,double halfUp){
      this.id=id;this.platformId=platform.id;this.center=center;
      this.ground=new Vec3(platform.center.east,platform.center.north,platform.top());
      this.halfEast=halfEast;this.halfNorth=halfNorth;this.halfUp=halfUp;
    }
    boolean contains(Vec3 p){
      return p!=null&&Math.abs(p.east-center.east)<=halfEast
          &&Math.abs(p.north-center.north)<=halfNorth&&Math.abs(p.up-center.up)<=halfUp;
    }
    @Override public boolean equals(Object other){
      if(!(other instanceof Region))return false;
      Region r=(Region)other;
      return id.equals(r.id)&&platformId.equals(r.platformId)&&center.equals(r.center)&&ground.equals(r.ground)
          &&halfEast==r.halfEast&&halfNorth==r.halfNorth&&halfUp==r.halfUp;
    }
    @Override public int hashCode(){return id.hashCode();}
  }

  /** Pure data, generated once per scene. Seed changes decorative colors/heights, not stage geometry IDs. */
  static final class Scene {
    final long seed;
    final List<Landmark> landmarks;
    final List<Region> regions;
    private final Map<String,Landmark> landmarkById;
    private final Map<String,Region> regionById;

    Scene(long seed){
      this.seed=seed;
      LinkedHashMap<String,Landmark> l=new LinkedHashMap<>();
      // Fictional harbor, centered on the water; east/north/up coordinates are scene units.
      add(l,"sea",Kind.SEA,0,300,0,320,550,0,0x081931,0);
      add(l,"shore.west",Kind.SHORE,-400,300,3,80,550,3,0x172338,0);
      add(l,"shore.east",Kind.SHORE,400,300,3,80,550,3,0x19253b,0);
      for(int side=-1;side<=1;side+=2){
        String bank=side<0?"west":"east";
        for(int i=0;i<12;i++){
          String id="shore."+bank+".lamp."+i;
          double n=-195+91*i;
          add(l,id+".post",Kind.POST,side*327,n,9,0.45,0.45,3,0x294055,0);
          add(l,id,Kind.LIGHT,side*327,n,12.35,0.85,0.85,0.35,
              palette(seed,id,0xffb669,0xffdb94,0xc8dded),.82);
        }
        for(int i=0;i<5;i++){
          String id="shore."+bank+".building."+i;
          double n=35+170*i, halfHeight=12+variation(seed,id)*14;
          add(l,id,Kind.BUILDING,side*(370+(i%2)*23),n,6+halfHeight,18+(i%3)*5,20,halfHeight,
              palette(seed,id,0x273145,0x263c51,0x313b52),0);
        }
      }
      add(l,"bridge.deck",Kind.BRIDGE_DECK,0,460,16,320,5,1.6,0x24384d,0);
      for(int sign=-1;sign<=1;sign+=2){
        String side=sign<0?"west":"east";
        add(l,"bridge.pylon."+side,Kind.BRIDGE_PYLON,sign*105,460,16,2.8,3.2,16,0x32485c,0);
        add(l,"bridge.pylon."+side+".cap",Kind.LIGHT,sign*105,460,32.4,1.4,1.4,.4,0xf9bd88,.8);
      }
      for(int i=0;i<13;i++){
        double e=-300+50*i;
        add(l,"bridge.light."+i,Kind.LIGHT,e,460,18.1,.8,1.2,.5,0xf5b871,.85);
      }
      Landmark near=platform(l,"near",-55,170), west=platform(l,"west",-160,330),
          east=platform(l,"east",155,345), far=platform(l,"far",0,570);
      LinkedHashMap<String,Region> r=new LinkedHashMap<>();
      put(r,new Region("region.near",near,new Vec3(-55,170,95),40,42,34));
      put(r,new Region("region.west",west,new Vec3(-160,330,145),60,55,60));
      put(r,new Region("region.east",east,new Vec3(155,345,145),60,55,60));
      put(r,new Region("region.far",far,new Vec3(0,570,200),76,66,75));
      put(r,new Region("region.overview",far,new Vec3(0,430,250),95,90,80));
      if(l.size()>MAX_LANDMARKS)throw new IllegalStateException("landmark budget");
      landmarkById=Collections.unmodifiableMap(l);regionById=Collections.unmodifiableMap(r);
      landmarks=immutable(l.values());regions=immutable(r.values());
    }

    Landmark landmark(String id){return landmarkById.get(id);}
    Region region(String id){return regionById.get(id);}
    Region requireRegion(String id){
      Region r=region(id);if(r==null)throw new IllegalArgumentException("unknown display region");return r;
    }

    Cue cue(String slotId,String regionId,long seed,long startUs,long burstUs,long endUs,int styleHint){
      return cue(slotId,regionId,seed,startUs,burstUs,endUs,styleHint,requireRegion(regionId).center);
    }
    Cue cue(String slotId,String regionId,long seed,long startUs,long burstUs,long endUs,int styleHint,Vec3 center){
      Region r=requireRegion(regionId);
      if(!r.contains(worldPoint(center)))throw new IllegalArgumentException("display point outside region");
      return new Cue(slotId,r,seed,startUs,burstUs,endUs,styleHint,center);
    }

    private void validate(Cue cue){
      if(cue==null)throw new IllegalArgumentException("null cue");
      Region r=requireRegion(cue.regionId);
      if(!r.ground.equals(cue.ground)||!r.contains(cue.center))throw new IllegalArgumentException("cue not in scene");
    }

    /** Stateless sample of an explicitly supplied schedule; persistent rendering uses World below. */
    Snapshot snapshot(long elapsedUs,Collection<Cue> schedule){
      return new World(this).advanceTo(elapsedUs,schedule);
    }
  }

  private static <T> List<T> immutable(Collection<T> values){
    return Collections.unmodifiableList(new ArrayList<>(values));
  }
  private static void put(Map<String,Region> r,Region region){
    if(r.put(region.id,region)!=null)throw new IllegalStateException("duplicate region");
  }
  private static Landmark add(Map<String,Landmark> l,String id,Kind kind,double x,double y,double z,
      double hx,double hy,double hz,int rgb,double emissive){
    if(hx<=0||hy<=0||hz<0||emissive<0||emissive>1)throw new IllegalArgumentException("invalid decoration");
    Landmark landmark=new Landmark(id,kind,new Vec3(x,y,z),new Vec3(hx,hy,hz),0,rgb,emissive);
    if(l.put(id,landmark)!=null)throw new IllegalStateException("duplicate landmark");
    return landmark;
  }
  private static Landmark platform(Map<String,Landmark> l,String id,double e,double n){
    String prefix="platform."+id;
    Landmark p=add(l,prefix,Kind.PLATFORM,e,n,3,14,8,1,0x2c4057,0);
    for(int i=0;i<4;i++){
      double dx=(i%2==0?-1:1)*12,dy=(i<2?-1:1)*6;
      add(l,prefix+".light."+i,Kind.LIGHT,e+dx,n+dy,4.5,.6,.6,.5,0x70cef1,.9);
    }
    return p;
  }
  // Identity-keyed variation: adding a decoration never shifts other existing ids' colors.
  private static long mix(long v){
    v=(v^(v>>>30))*0xbf58476d1ce4e5b9L;
    v=(v^(v>>>27))*0x94d049bb133111ebL;
    return v^(v>>>31);
  }
  private static double variation(long seed,String id){return (mix(seed^id.hashCode())>>>11)*0x1.0p-53;}
  private static int palette(long seed,String id,int a,int b,int c){
    double v=variation(seed,id);return v<1.0/3?a:v<2.0/3?b:c;
  }

  /** One virtual, immutable visual event supplied by the timeline (all times absolute scene time). */
  static final class Cue {
    // Prefixing the scene timestamp gives a stable, non-reused identity even when a slot loops.
    final String id,slotId,regionId,platformId;
    final long seed,startUs,burstUs,endUs;
    final int styleHint;
    final Vec3 center,ground;
    private Cue(String slotId,Region r,long seed,long startUs,long burstUs,long endUs,int styleHint,Vec3 center){
      if(slotId==null||!slotId.matches("[a-zA-Z0-9._:/-]{1,80}"))throw new IllegalArgumentException("invalid cue id");
      if(startUs<0||burstUs<startUs||endUs<=burstUs||endUs-startUs>MAX_CUE_DURATION_US)
        throw new IllegalArgumentException("invalid cue lifetime");
      if(styleHint<0||styleHint>1024)throw new IllegalArgumentException("invalid style hint");
      this.slotId=slotId;id=startUs+":"+slotId;regionId=r.id;platformId=r.platformId;
      this.seed=seed;this.startUs=startUs;this.burstUs=burstUs;this.endUs=endUs;
      this.styleHint=styleHint;this.center=center;ground=r.ground;
    }
    boolean activeAt(long elapsedUs){return startUs<=elapsedUs&&elapsedUs<endUs;}
    boolean burstAt(long elapsedUs){return burstUs<=elapsedUs&&elapsedUs<endUs;}
    double ageAfterBurstSeconds(long elapsedUs){
      if(elapsedUs<0)throw new IllegalArgumentException("negative scene time");
      return (elapsedUs-burstUs)/(double)SECOND_US;
    }
    Vec3 centerRelativeTo(Vec3 eye){return relative(center,eye);}
    Vec3 groundRelativeTo(Vec3 eye){return relative(ground,eye);}
    @Override public boolean equals(Object other){
      if(!(other instanceof Cue))return false;
      Cue c=(Cue)other;
      return id.equals(c.id)&&regionId.equals(c.regionId)&&platformId.equals(c.platformId)&&seed==c.seed
          &&startUs==c.startUs&&burstUs==c.burstUs&&endUs==c.endUs&&styleHint==c.styleHint
          &&center.equals(c.center)&&ground.equals(c.ground);
    }
    @Override public int hashCode(){return id.hashCode();}
  }

  /** Monotonic virtual time. Use elapsed timestamps supplied by the owner, not per-frame float sums. */
  static final class Clock {
    private long elapsedUs;
    long elapsedUs(){return elapsedUs;}
    long advanceTo(long nowUs){
      if(nowUs<elapsedUs)throw new IllegalArgumentException("scene time moved backwards");
      elapsedUs=nowUs;return nowUs;
    }
  }

  private static final Comparator<Cue> CUE_ORDER=Comparator.comparingLong((Cue c)->c.startUs).thenComparing(c->c.id);

  /** Immutable render snapshot. Landmarks/regions are shared safely; live cue objects never mutate. */
  static final class Snapshot {
    final Scene scene;
    final long elapsedUs;
    final List<Landmark> landmarks;
    final List<Region> regions;
    final List<Cue> activeCues;
    final int scheduledCount;
    private Snapshot(Scene scene,long elapsedUs,Collection<Cue> scheduled){
      this.scene=scene;this.elapsedUs=elapsedUs;landmarks=scene.landmarks;regions=scene.regions;
      ArrayList<Cue> active=new ArrayList<>();
      for(Cue c:scheduled)if(c.activeAt(elapsedUs))active.add(c);
      active.sort(CUE_ORDER);activeCues=immutable(active);scheduledCount=scheduled.size();
    }
  }

  /** Render-owner state: retains absolute cues through view/route changes and retires expired cues. */
  static final class World {
    final Scene scene;
    private final Clock clock=new Clock();
    private Map<String,Cue> scheduled=Collections.emptyMap();
    // Keep identities only for the bounded interval in which a conflicting longer cue could revive them.
    // Once their maximum legal lifetime has elapsed, the timestamp in the id makes revival impossible.
    private Map<String,Long> recentRetired=Collections.emptyMap();
    World(Scene scene){if(scene==null)throw new IllegalArgumentException("scene missing");this.scene=scene;}
    long elapsedUs(){return clock.elapsedUs();}
    int recentRetiredCount(){return recentRetired.size();}
    Snapshot snapshot(){return new Snapshot(scene,clock.elapsedUs(),scheduled.values());}
    Snapshot advanceTo(long nowUs){return advanceTo(nowUs,Collections.emptyList());}

    /** Atomic input: repeated identical cues are idempotent, conflicting ids reject the whole update. */
    Snapshot advanceTo(long nowUs,Collection<Cue> incoming){
      if(nowUs<clock.elapsedUs()||incoming==null||incoming.size()>MAX_CUES)
        throw new IllegalArgumentException("invalid scene update");
      LinkedHashMap<String,Cue> merged=new LinkedHashMap<>(scheduled);
      LinkedHashMap<String,Long> retired=new LinkedHashMap<>();
      for(Map.Entry<String,Long> entry:recentRetired.entrySet())
        if(nowUs-entry.getValue()<MAX_CUE_DURATION_US)retired.put(entry.getKey(),entry.getValue());
      for(Cue c:scheduled.values())if(c.endUs<=nowUs)rememberRetired(retired,c,nowUs);
      int seen=0;
      for(Cue c:incoming){
        if(++seen>MAX_CUES)throw new IllegalArgumentException("cue input budget");
        scene.validate(c);
        if(retired.containsKey(c.id)&&c.endUs>nowUs)throw new IllegalArgumentException("retired cue revival");
        Cue previous=merged.get(c.id);
        if(previous!=null){
          if(!previous.equals(c))throw new IllegalArgumentException("conflicting cue identity");
        }else merged.put(c.id,c);
      }
      LinkedHashMap<String,Cue> live=new LinkedHashMap<>();
      for(Cue c:merged.values()){
        if(c.endUs<=nowUs){rememberRetired(retired,c,nowUs);continue;}
        if(c.startUs>nowUs&&c.startUs-nowUs>MAX_LOOKAHEAD_US)throw new IllegalArgumentException("cue lookahead budget");
        if(live.size()>=MAX_CUES)throw new IllegalArgumentException("cue concurrency budget");
        live.put(c.id,c);
      }
      clock.advanceTo(nowUs);scheduled=Collections.unmodifiableMap(live);
      recentRetired=Collections.unmodifiableMap(retired);
      return snapshot();
    }

    private static void rememberRetired(Map<String,Long> retired,Cue c,long nowUs){
      if(nowUs-c.startUs>=MAX_CUE_DURATION_US||retired.containsKey(c.id))return;
      if(retired.size()>=MAX_RECENT_RETIRED)throw new IllegalArgumentException("retired cue budget");
      retired.put(c.id,c.startUs);
    }
  }
}
