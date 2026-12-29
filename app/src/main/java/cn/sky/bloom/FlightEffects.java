package cn.sky.bloom;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Original decorative overlays for the fictional FPV display only.
 * Pure Java: no camera hardware, sensor, real-world navigation, network,
 * external media, or physical pyrotechnic parameters. The existing renderer
 * owns the main flower and scene clock; this sampler only consumes visual
 * event snapshots and never schedules, delays or changes them.
 */
final class FlightEffects {
  static final int LOW=0, STANDARD=1, HIGH=2;
  static final int MAX_SOURCES=128;
  static final long MAX_LIFE_US=20_000_000L, MAX_TIME_US=Long.MAX_VALUE-MAX_LIFE_US;
  static final int GLINT=0, EMBER=1, HAZE=2;
  static final Color BLACK=new Color(0,0,0);
  private static final int GLINTS_PER_SOURCE=16, EMBERS_PER_SOURCE=12, PUFFS_PER_SOURCE=4;

  /** Absolute fictional world coordinates: east,north,up; the water plane is up=0. */
  static final class Point {
    final double east,north,up;
    Point(double east,double north,double up) {
      finite(east);finite(north);finite(up);
      if(Math.abs(east)>1_000_000||Math.abs(north)>1_000_000||Math.abs(up)>1_000_000)
        throw new IllegalArgumentException("display coordinate");
      this.east=east;this.north=north;this.up=up;
    }
  }
  /** Normalized display RGB channels, not a physical light or exposure unit. */
  static final class Color {
    final double r,g,b;
    Color(double r,double g,double b) {
      unit(r);unit(g);unit(b);this.r=r;this.g=g;this.b=b;
    }
    int rgb888() {
      return ((int)Math.round(r*255)<<16)|((int)Math.round(g*255)<<8)|(int)Math.round(b*255);
    }
  }

  /** Snapshot of one already existing virtual display event. Radius and energy
   * are abstract graphical size/brightness hints; no real-world parameters.
   * Cue identity/time/seed/center stay unchanged across visual quality levels.
   */
  static final class Source {
    final String id;
    final long seed,burstUs,endUs;
    final Point center;
    final int rgb;
    final double radius,energy;
    Source(String id,long seed,Point center,long burstUs,long endUs,
        double radius,int rgb,double energy) {
      if(id==null||id.isEmpty()||id.length()>192||center==null)
        throw new IllegalArgumentException("source ID or center");
      time(burstUs);time(endUs);
      if(endUs<=burstUs||endUs-burstUs>MAX_LIFE_US)
        throw new IllegalArgumentException("visual lifetime");
      finite(radius);unit(energy);
      // Bound decorative geometry and prevent degenerate near-light samples.
      if(radius<=0||radius>5000||center.up<0||Math.abs(center.east)>990_000
          ||Math.abs(center.north)>990_000||center.up>990_000||rgb<0||rgb>0xffffff)
        throw new IllegalArgumentException("virtual display size/color/position");
      this.id=id;this.seed=seed;this.center=center;this.burstUs=burstUs;this.endUs=endUs;
      this.radius=radius;this.rgb=rgb;this.energy=energy;
    }
  }

  /** Budget for *additional* overlays, never the main fireworks particle budget.
   * A lower quality or capped request yields a prefix/subset at identical time/view.
   */
  static final class Limits {
    final int quality,glints,embers,puffs;
    private Limits(int quality,int glints,int embers,int puffs) {
      this.quality=quality;this.glints=glints;this.embers=embers;this.puffs=puffs;
    }
    static Limits forQuality(int quality) {
      switch(quality){
        case LOW:return new Limits(quality,32,24,8);
        case STANDARD:return new Limits(quality,64,48,16);
        case HIGH:return new Limits(quality,112,80,28);
        default:throw new IllegalArgumentException("quality");
      }
    }
    Limits capped(int glints,int embers,int puffs) {
      if(glints<0||embers<0||puffs<0)throw new IllegalArgumentException("negative limit");
      return new Limits(quality,Math.min(this.glints,glints),
          Math.min(this.embers,embers),Math.min(this.puffs,puffs));
    }
    int total() { return glints+embers+puffs; }
  }

  /** Active visual-light snapshot. Emission is smoothly faded by authored
   * visual age; nearWeight only affects secondary near overlays. Reflection
   * still sees distant sources. Sorted by a deterministic screen-art priority.
   */
  static final class Light {
    final Source source;
    final double age,emission,nearWeight,distance,score;
    private Light(Source source,double age,double emission,double nearWeight,double distance) {
      this.source=source;this.age=age;this.emission=emission;
      this.nearWeight=nearWeight;this.distance=distance;
      this.score=emission*nearWeight;
    }
  }

  /** Stable decorative instance. For GLINT/EMBER, strength is relative light
   * gain; for HAZE, it is an opacity. color is display RGB. Integrator maps
   * the absolute point relative to the current virtual eye and renders only
   * the accepted bounded subset. Identity does not depend on view or quality.
   */
  static final class Sample {
    final String sourceId;
    final int kind,index;
    final Point point;
    final double size,strength;
    final Color color;
    private Sample(String sourceId,int kind,int index,Point point,double size,
        double strength,Color color) {
      this.sourceId=sourceId;this.kind=kind;this.index=index;this.point=point;
      this.size=size;this.strength=strength;this.color=color;
    }
  }

  static final class Frame {
    final long timeUs;
    final Point eye;
    final Limits limits;
    /** Only apply to the virtual scene layer, never UI or real camera mode. */
    final double exposureGain;
    final List<Light> lights;
    final List<Sample> glints,embers,puffs;
    private Frame(long timeUs,Point eye,Limits limits,double exposureGain,
        List<Light> lights,List<Sample> glints,List<Sample> embers,List<Sample> puffs) {
      this.timeUs=timeUs;this.eye=eye;this.limits=limits;this.exposureGain=exposureGain;
      this.lights=Collections.unmodifiableList(lights);
      this.glints=Collections.unmodifiableList(glints);
      this.embers=Collections.unmodifiableList(embers);
      this.puffs=Collections.unmodifiableList(puffs);
    }
    int count(){return glints.size()+embers.size()+puffs.size();}
    /** Hue-preserving soft limiting for the existing virtual particle RGB.
     * Caller may use this instead of clipping each input channel separately.
     */
    Color limit(double r,double g,double b) { return toneMap(r,g,b,exposureGain); }
    /** Common multiplicative factor for a hot particle loop with no Color allocation. */
    double gainForPeak(double largestChannel) { return toneScale(largestChannel,exposureGain); }
  }

  static Frame sample(long timeUs,Point eye,List<Source> sources,Limits limits) {
    time(timeUs);
    if(eye==null||sources==null||limits==null||sources.size()>MAX_SOURCES)
      throw new IllegalArgumentException("frame inputs");
    ArrayList<Light> active=new ArrayList<>();
    Set<String> ids=new HashSet<>();
    for(Source source:sources){
      if(source==null||!ids.add(source.id))
        throw new IllegalArgumentException("duplicate or missing source");
      if(timeUs<source.burstUs||timeUs>=source.endUs||source.energy==0||source.rgb==0)continue;
      double age=(timeUs-source.burstUs)/(double)(source.endUs-source.burstUs);
      double distance=distance(source.center,eye);
      double ratio=distance/Math.max(1,source.radius);
      double near=1-smooth(1.5,5.2,ratio);
      double envelope=smooth(0,.055,age)*(1-smooth(.30,1,age));
      active.add(new Light(source,age,source.energy*envelope,near,distance));
    }
    // Stable sorting also makes the additive exposure sum independent of input order.
    Collections.sort(active,new Comparator<Light>(){
      @Override public int compare(Light a,Light b){
        int order=Double.compare(b.score,a.score);
        return order!=0?order:a.source.id.compareTo(b.source.id);
      }
    });
    double flash=0;
    for(Light light:active) {
      // A small smooth rise and fall is solely an animated graphic brightness hint.
      double pulse=smooth(0,.035,light.age)*(1-smooth(.055,.36,light.age));
      flash+=light.source.energy*light.nearWeight*pulse;
    }
    double gain=1/(1+.72*flash); // smooth bounded response even with many bright overlays
    ArrayList<Sample> glints=overlays(active,GLINT,limits.glints,GLINTS_PER_SOURCE,gain);
    ArrayList<Sample> embers=overlays(active,EMBER,limits.embers,EMBERS_PER_SOURCE,gain);
    ArrayList<Sample> puffs=overlays(active,HAZE,limits.puffs,PUFFS_PER_SOURCE,gain);
    return new Frame(timeUs,eye,limits,gain,active,glints,embers,puffs);
  }

  /** Common-channel compression, not individual RGB clipping. Inputs are
   * normalized or additive display channels (any finite nonnegative magnitude).
   * At high values all three channels use one ratio, so hue survives overload.
   */
  static Color toneMap(double r,double g,double b,double gain) {
    nonnegative(r);nonnegative(g);nonnegative(b);unit(gain);
    double peak=Math.max(r,Math.max(g,b));
    if(peak==0||gain==0)return BLACK;
    double mapped=mappedPeak(peak,gain);
    // Divide before multiplying, so even enormous finite input never overflows.
    return new Color(clamp((r/peak)*mapped),clamp((g/peak)*mapped),clamp((b/peak)*mapped));
  }

  /** Common factor for in-place display-channel adjustment without object allocation. */
  static double toneScale(double largestChannel,double gain) {
    nonnegative(largestChannel);unit(gain);
    if(largestChannel==0||largestChannel*gain<=.72)return gain;
    return mappedPeak(largestChannel,gain)/largestChannel;
  }
  private static double mappedPeak(double peak,double gain){
    double v=peak*gain,knee=.72,cap=.97;
    if(v<=knee)return v;
    double d=v-knee,width=cap-knee;
    return knee+width*(d/(d+width));
  }

  /** Choose round-robin over ranked sources. Each kind and index has a stable
   * seed, independent of render frame number and allowed budget.
   */
  private static ArrayList<Sample> overlays(List<Light> lights,int kind,int cap,int per,double gain) {
    ArrayList<Sample> out=new ArrayList<>(cap);
    for(int index=0;index<per&&out.size()<cap;index++){
      for(Light light:lights){
        if(out.size()>=cap)break;
        if(light.nearWeight<=0||light.emission<=0)continue;
        Sample s=overlay(light,kind,index,gain);
        if(s!=null)out.add(s);
      }
    }
    return out;
  }

  /** Procedural graphic accents, sampled from absolute authored visual age. */
  private static Sample overlay(Light light,int kind,int index,double gain) {
    Source s=light.source;
    double age=light.age;
    long h=mix(s.seed^mix(s.id.hashCode())^mix(kind*127L+index+1));
    double u=random(h),v=random(mix(h)),w=random(mix(h^0xd1b54a32d192ed03L));
    double angle=2*Math.PI*u,zDirection=2*v-1,flat=Math.sqrt(Math.max(0,1-zDirection*zDirection));
    double radius=s.radius,spread,dx,dy,dz,size,amount,white;
    if(kind==GLINT){
      spread=radius*(.64+.30*w)*(.55+.45*smooth(0,.38,age));
      dx=Math.cos(angle)*flat*spread;dy=Math.sin(angle)*flat*spread;dz=zDirection*spread;
      double twinkle=.74+.26*Math.sin(2*Math.PI*(3*age+w))*
          Math.sin(2*Math.PI*(3*age+w));
      amount=.66*light.emission*light.nearWeight*twinkle;
      size=radius*(.012+.006*w);white=.11;
    }else if(kind==EMBER){
      spread=radius*(.69+.23*w);
      dx=Math.cos(angle)*flat*spread;dy=Math.sin(angle)*flat*spread;
      // A stylized loose tail offset in the virtual display, not a particle physics model.
      dz=zDirection*spread-radius*(.13+.16*w)*age*age;
      amount=.39*s.energy*light.nearWeight*smooth(.12,.38,age)*(1-smooth(.57,1,age));
      size=radius*(.005+.004*w);white=.05;
    }else{
      spread=radius*(.21+.30*w)*(.45+.55*age);
      dx=Math.cos(angle)*flat*spread+radius*.11*age*Math.sin(6.28*w);
      dy=Math.sin(angle)*flat*spread+radius*.08*age*Math.cos(6.28*w);
      dz=zDirection*spread+radius*.08*age;
      amount=.075*s.energy*light.nearWeight*smooth(.05,.33,age)*(1-smooth(.56,1,age));
      size=radius*(.11+.08*age+.035*w);white=.55;
    }
    if(amount<.0005||s.center.up+dz<0)return null;
    Point p=new Point(s.center.east+dx,s.center.north+dy,s.center.up+dz);
    double r=((s.rgb>>>16)&255)/255.0,g=((s.rgb>>>8)&255)/255.0,b=(s.rgb&255)/255.0;
    // Black visual hints stay dark rather than gaining white particles.
    double peak=Math.max(r,Math.max(g,b));
    if(peak==0)return null;
    Color color=new Color(lerp(r,peak,white),lerp(g,peak,white),lerp(b,peak,white));
    // Colors carry hue; strength is separate. For glow, use the same global response
    // as the existing visual layer. For haze, opacity is bounded and subdued.
    return new Sample(s.id,kind,index,p,Math.max(.05,size),clamp(amount*gain),color);
  }

  static double distance(Point a,Point b) {
    return Math.hypot(Math.hypot(a.east-b.east,a.north-b.north),a.up-b.up);
  }
  static double smooth(double a,double b,double v) {
    double t=clamp((v-a)/(b-a));return t*t*(3-2*t);
  }
  static double clamp(double x){return Math.max(0,Math.min(1,x));}
  static double lerp(double a,double b,double t){return a+(b-a)*t;}
  static void finite(double x){if(!Double.isFinite(x))throw new IllegalArgumentException("nonfinite");}
  static void nonnegative(double x){finite(x);if(x<0)throw new IllegalArgumentException("negative");}
  static void unit(double x){finite(x);if(x<0||x>1)throw new IllegalArgumentException("unit range");}
  static void time(long t){if(t<0||t>MAX_TIME_US)throw new IllegalArgumentException("scene time");}
  private static long mix(long z){
    z=(z^(z>>>30))*0xbf58476d1ce4e5b9L;
    z=(z^(z>>>27))*0x94d049bb133111ebL;
    return z^(z>>>31);
  }
  private static double random(long h){return (h>>>11)*0x1.0p-53;}
  private FlightEffects(){}
}
