package cn.sky.bloom;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Original, prerecorded-style visual composition of a fictional fireworks bay.
 * Pure display data: no Android dependency, sensor, vehicle, navigation, or I/O.
 * The caller owns a single monotonic scene clock in microseconds; this class
 * never advances a second clock or plans effects from the viewer's position.
 */
final class FlightTimeline {
  static final long DURATION_US = 30_000_000L;
  static final long MAX_TIME_US = Long.MAX_VALUE - 2 * DURATION_US;
  static final long DEFAULT_RESUME_US = 2_000_000L;
  static final String NEAR = "region.near", WEST = "region.west",
      EAST = "region.east", FAR = "region.far", OVERVIEW = "region.overview";
  // Visual-style hints, not a renderer-specific flower number.
  static final int ARC = 1, BLOSSOM = 2, LAYER = 3, HERO = 4;

  interface RegionLookup {
    Region lookup(String id);
  }

  /** Immutable copy of a region of the fictional scene. Half extents are optional. */
  static final class Region {
    final String id;
    final double east, north, up, halfEast, halfNorth, halfUp;
    Region(String id, double east, double north, double up) {
      this(id, east, north, up, 0, 0, 0);
    }
    Region(String id, double east, double north, double up,
        double halfEast, double halfNorth, double halfUp) {
      if (id == null || id.isEmpty()) throw new IllegalArgumentException("region ID");
      coordinate(east); coordinate(north); coordinate(up);
      extent(halfEast); extent(halfNorth); extent(halfUp);
      coordinate(east - halfEast); coordinate(east + halfEast);
      coordinate(north - halfNorth); coordinate(north + halfNorth);
      coordinate(up - halfUp); coordinate(up + halfUp);
      this.id = id; this.east = east; this.north = north; this.up = up;
      this.halfEast = halfEast; this.halfNorth = halfNorth; this.halfUp = halfUp;
    }
  }

  /** Absolute display-space position; +east,+north,+up, fictional units, water=0. */
  static final class Point {
    final double east, north, up;
    Point(double east, double north, double up) {
      coordinate(east); coordinate(north); coordinate(up);
      this.east = east; this.north = north; this.up = up;
    }
  }

  /** Display orientation only, in radians; yaw is zero toward +north.
   * viewScale is the normalized projection factor before the aspect correction.
   * focusRegion is a descriptive shot label, not a tracking command.
   */
  static final class Pose {
    final double east, north, up, yaw, pitch, roll, viewScale;
    final String focusRegion;
    Pose(double east, double north, double up, double yaw, double pitch,
        double roll, double viewScale, String focusRegion) {
      coordinate(east); coordinate(north); coordinate(up);
      finite(yaw); finite(pitch); finite(roll); finite(viewScale);
      if (Math.abs(pitch) > Math.PI / 2 || viewScale <= 0 || viewScale > 8)
        throw new IllegalArgumentException("display orientation or scale");
      this.east = east; this.north = north; this.up = up;
      this.yaw = wrap(yaw); this.pitch = pitch; this.roll = wrap(roll);
      this.viewScale = viewScale; this.focusRegion = focusRegion;
    }
  }

  /** One immutable fictional firework display event. Times are absolute scene times.
   * The active interval is [startUs,endUs). No launch/device parameters are provided.
   */
  static final class Cue {
    final String id, regionId;
    final long cycle, seed, startUs, burstUs, endUs;
    final int slot, styleHint;
    final Point center;
    private Cue(long cycle, int slot, String regionId, long seed, long startUs,
        long burstUs, long endUs, int styleHint, Point center) {
      this.id = "cycle:" + cycle + "-slot:" + slot;
      this.cycle = cycle; this.slot = slot; this.regionId = regionId;
      this.seed = seed; this.startUs = startUs; this.burstUs = burstUs; this.endUs = endUs;
      this.styleHint = styleHint; this.center = center;
    }
    boolean activeAt(long timeUs) { return startUs <= timeUs && timeUs < endUs; }
  }

  static final class Frame {
    final long timeUs, cycle, localUs;
    final Pose pose;
    final List<Cue> active;
    private Frame(long timeUs, Pose pose, List<Cue> active) {
      this.timeUs = timeUs; cycle = timeUs / DURATION_US; localUs = timeUs % DURATION_US;
      this.pose = pose; this.active = active;
    }
  }

  /** One pure transition from a captured manual display pose back into presentation.
   * It uses the caller's existing scene time, leaves the cue stream untouched,
   * reaches the current timeline sample at the end, and rejects backwards use.
   */
  static final class Resume {
    private final FlightTimeline timeline;
    final Pose captured;
    final long startUs, durationUs;
    private Resume(FlightTimeline timeline, Pose captured, long startUs, long durationUs) {
      this.timeline = timeline; this.captured = captured;
      this.startUs = startUs; this.durationUs = durationUs;
    }
    Pose poseAt(long timeUs) {
      checkTime(timeUs);
      if (timeUs < startUs) throw new IllegalArgumentException("resume time before start");
      if (timeUs == startUs) return captured;
      long elapsedUs = timeUs - startUs;
      Pose target = timeline.poseAt(timeUs);
      if (elapsedUs >= durationUs) return target;
      return interpolate(captured, target, ease(elapsedUs / (double)durationUs));
    }
  }

  private static final String[] REGION_IDS = {NEAR, WEST, EAST, FAR, OVERVIEW};
  // Original beat table: close water view, lead near bloom, view two banks,
  // long hero shot, high overview, then a closed return composition.
  // Values describe fictional camera artwork, not a physical flight.
  private static final class Key {
    final long at;
    final double x,y,z,view;
    final int focus;
    Key(long ms,double x,double y,double z,int focus,double view) {
      this.at=ms*1000; this.x=x; this.y=y; this.z=z; this.focus=focus; this.view=view;
    }
  }
  private static final Key[] KEYS = {
      new Key(0,      0,   0,  28, 0, 1.35),
      new Key(3000,   0,  85,  28, 0, 1.28),
      new Key(5200, -15, 150,  78, 0, 1.16),
      new Key(7000,  20, 205, 113, 1, 1.28),
      new Key(10500, 40, 245, 120, 2, 1.28),
      new Key(14000, 60, 345, 135, 3, 1.34),
      new Key(16000, 85, 415, 150, 3, 1.25),
      new Key(18000,100, 490, 180, 3, 1.18),
      new Key(20000,120, 450, 240, 3, 1.22),
      new Key(23000, 45, 245, 320, 4, 1.16),
      new Key(27000,  0, 110, 120, 0, 1.25),
      new Key(30000,  0,   0,  28, 0, 1.35)
  };
  private static final class Slot {
    final long start,burst,end;
    final int region,style;
    final boolean centered;
    Slot(long startMs,long burstMs,long endMs,int region,int style,boolean centered) {
      this.start=startMs*1000; this.burst=burstMs*1000; this.end=endMs*1000;
      this.region=region; this.style=style; this.centered=centered;
    }
  }
  // Fixed, original animated display event times. Offset supporting effects only
  // within the supplied visual region; hero effects keep the exact region center.
  private static final Slot[] SLOTS = {
      new Slot(0,1000,3800,0,ARC,true),
      new Slot(2200,3900,7400,0,BLOSSOM,true),
      new Slot(4800,6600,10500,1,BLOSSOM,true),
      new Slot(6000,8300,12000,2,LAYER,false),
      new Slot(7000,9000,12500,1,ARC,false),
      new Slot(8100,10100,14200,2,BLOSSOM,true),
      new Slot(9400,11300,14500,1,LAYER,false),
      new Slot(10600,12400,15900,2,ARC,false),
      new Slot(12000,14200,18200,3,HERO,true),
      new Slot(14000,16000,19900,4,LAYER,false),
      new Slot(15500,17100,21500,3,HERO,true),
      new Slot(17200,19000,22900,1,LAYER,false),
      new Slot(17800,20000,23500,2,LAYER,false),
      new Slot(18700,20800,24900,4,LAYER,false),
      new Slot(20200,22000,25900,3,BLOSSOM,false),
      new Slot(21600,23000,26700,4,HERO,true),
      new Slot(23000,24900,28000,1,BLOSSOM,false),
      new Slot(23500,25300,28500,2,BLOSSOM,false),
      new Slot(25000,26600,30400,0,ARC,true),
      new Slot(27000,29000,32900,4,LAYER,false),
      new Slot(28400,30300,33200,0,BLOSSOM,true)
  };

  private final long sceneSeed;
  private final Region[] regions;
  private final Pose[] keys;
  FlightTimeline(long sceneSeed, RegionLookup lookup) {
    if (lookup == null) throw new IllegalArgumentException("region lookup");
    this.sceneSeed = sceneSeed;
    regions = new Region[REGION_IDS.length];
    for (int i=0;i<regions.length;i++) {
      Region r=lookup.lookup(REGION_IDS[i]);
      if (r == null || !REGION_IDS[i].equals(r.id))
        throw new IllegalArgumentException("missing region " + REGION_IDS[i]);
      // A one-time copy means later view/lookup changes cannot change the composition.
      regions[i]=new Region(r.id,r.east,r.north,r.up,r.halfEast,r.halfNorth,r.halfUp);
    }
    keys = new Pose[KEYS.length];
    for (int i=0;i<KEYS.length;i++) {
      Key k=KEYS[i]; Region r=regions[k.focus];
      double de=r.east-k.x,dn=r.north-k.y,du=r.up-k.z;
      double flat=Math.hypot(de,dn);
      if (Math.hypot(flat,du)<5) throw new IllegalArgumentException("focus coincides with key");
      double yaw=flat<1e-8 ? 0 : Math.atan2(de,dn);
      double pitch=Math.atan2(du,flat);
      keys[i]=new Pose(k.x,k.y,k.z,yaw,pitch,0,k.view,r.id);
    }
  }

  long[] markerTimesUs() {
    long[] marks=new long[KEYS.length];
    for (int i=0;i<KEYS.length;i++) marks[i]=KEYS[i].at;
    return marks;
  }
  int cueCountPerCycle() { return SLOTS.length; }

  Pose poseAt(long timeUs) {
    checkTime(timeUs);
    long local=timeUs % DURATION_US;
    for (int i=1;i<KEYS.length;i++) {
      if (local==KEYS[i-1].at) return keys[i-1];
      if (local < KEYS[i].at) {
        double f=(local-KEYS[i-1].at)/(double)(KEYS[i].at-KEYS[i-1].at);
        return interpolate(keys[i-1],keys[i],ease(f));
      }
    }
    throw new AssertionError("invalid key table");
  }

  Frame frameAt(long timeUs) {
    return new Frame(timeUs, poseAt(timeUs), activeCues(timeUs));
  }

  /** Entire authored cycle, including tails that cross its end, in start/ID order. */
  List<Cue> cuesForCycle(long cycle) {
    checkCycle(cycle);
    ArrayList<Cue> result=new ArrayList<>(SLOTS.length);
    for (int i=0;i<SLOTS.length;i++) result.add(cue(cycle,i));
    return Collections.unmodifiableList(result);
  }

  /** Ordered immutable active snapshot. At most the previous + current cycle,
   * because each cue's visual lifetime is shorter than one cycle. No prior
   * imaginary cycle exists at time zero. Large seeks allocate a fixed bound.
   */
  List<Cue> activeCues(long timeUs) {
    checkTime(timeUs);
    long cycle=timeUs/DURATION_US;
    ArrayList<Cue> result=new ArrayList<>();
    for (long c=Math.max(0,cycle-1);c<=cycle;c++) {
      for (int i=0;i<SLOTS.length;i++) {
        Slot s=SLOTS[i]; long base=c*DURATION_US;
        if (base+s.start<=timeUs && timeUs<base+s.end)
          result.add(cue(c,i));
      }
    }
    return Collections.unmodifiableList(result);
  }

  /** Newly begun cues that are still active at 'now', not an unbounded historical
   * replay. For an ordinary frame use the START-open/END-closed interval
   * (previousUs, nowUs] and keep already-created IDs through their endUs.
   * For a large skip or reattach reconcile all activeCues(nowUs) instead.
   * previousUs == -1 is the initial observation; equal timestamps yield none.
   */
  List<Cue> newlyActiveCues(long previousUs,long nowUs) {
    checkTime(nowUs);
    if (previousUs< -1 || previousUs>nowUs)
      throw new IllegalArgumentException("invalid scene clock interval");
    if (previousUs==nowUs) return Collections.emptyList();
    ArrayList<Cue> result=new ArrayList<>();
    for (Cue c:activeCues(nowUs)) if (c.startUs>previousUs) result.add(c);
    return Collections.unmodifiableList(result);
  }

  Resume resumeFrom(Pose captured,long timeUs,long durationUs) {
    if (captured==null) throw new IllegalArgumentException("captured pose");
    checkTime(timeUs);
    if (durationUs<=0 || durationUs>DURATION_US)
      throw new IllegalArgumentException("resume duration");
    return new Resume(this,captured,timeUs,durationUs);
  }

  private Cue cue(long cycle,int slot) {
    Slot s=SLOTS[slot]; long base=cycle*DURATION_US;
    long seed=mix(sceneSeed ^ mix(cycle + 0x9e3779b97f4a7c15L) ^ mix(slot + 17L));
    Region r=regions[s.region];
    double a=s.centered?0:symmetric(seed)*.35;
    double b=s.centered?0:symmetric(mix(seed))* .35;
    double c=s.centered?0:symmetric(mix(seed^0xd1b54a32d192ed03L))*.25;
    return new Cue(cycle,slot,r.id,seed,base+s.start,base+s.burst,base+s.end,
        s.style,new Point(r.east+a*r.halfEast,r.north+b*r.halfNorth,r.up+c*r.halfUp));
  }

  private static Pose interpolate(Pose a,Pose b,double w) {
    if (w<=0) return a;
    if (w>=1) return b;
    return new Pose(lerp(a.east,b.east,w),lerp(a.north,b.north,w),lerp(a.up,b.up,w),
        a.yaw+angleDelta(a.yaw,b.yaw)*w,lerp(a.pitch,b.pitch,w),
        a.roll+angleDelta(a.roll,b.roll)*w,lerp(a.viewScale,b.viewScale,w),
        w<.5?a.focusRegion:b.focusRegion);
  }
  static double angleDelta(double from,double to) { return wrap(wrap(to)-wrap(from)); }
  private static double wrap(double v) {
    double w=v%(2*Math.PI);
    if (w>Math.PI) w-=2*Math.PI; else if (w<=-Math.PI) w+=2*Math.PI;
    return w==0?0:w;
  }
  private static double lerp(double a,double b,double w) { return a+(b-a)*w; }
  private static double ease(double t) {
    // Quintic gives zero first/second derivative at shot beats and resume ends.
    return t*t*t*(10+t*(-15+6*t));
  }
  private static long mix(long z) {
    z=(z^(z>>>30))*0xbf58476d1ce4e5b9L;
    z=(z^(z>>>27))*0x94d049bb133111ebL;
    return z^(z>>>31);
  }
  private static double symmetric(long seed) { return (seed>>>11)*0x1.0p-53*2-1; }
  private static void finite(double v) {
    if (!Double.isFinite(v)) throw new IllegalArgumentException("non-finite value");
  }
  private static void coordinate(double v) {
    finite(v); if (Math.abs(v)>1_000_000) throw new IllegalArgumentException("display coordinate");
  }
  private static void extent(double v) {
    finite(v); if (v<0 || v>1_000_000) throw new IllegalArgumentException("display extent");
  }
  private static void checkTime(long timeUs) {
    if (timeUs<0 || timeUs>MAX_TIME_US) throw new IllegalArgumentException("scene time");
  }
  private static void checkCycle(long cycle) {
    if (cycle<0 || cycle>MAX_TIME_US/DURATION_US)
      throw new IllegalArgumentException("cycle");
  }
}
