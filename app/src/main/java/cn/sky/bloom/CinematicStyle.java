package cn.sky.bloom;

import java.nio.FloatBuffer;
import java.util.Arrays;

/** The opt-in visual style owns no events, geometry, clocks or random stream. */
final class CinematicStyle {
  static final int MODE=68, PALETTE=69, SIZE=70;
  static final String[] names={"原版","电影化"};
  static final String[] paletteNames(){
    CinematicPalette[] p=CinematicPalette.values();String[] n=new String[p.length];
    for(int i=0;i<p.length;i++)n[i]=p[i].label;return n;
  }
  static boolean enabled(int[] opt){return opt.length>MODE&&opt[MODE]==1;}
  final boolean enabled;
  final CinematicPalette palette;
  final CinematicSpark.Frame spark=new CinematicSpark.Frame();
  final CinematicTrail.Sample trail=new CinematicTrail.Sample();
  final CinematicSmoke.Light[] lights=new CinematicSmoke.Light[CinematicSmoke.MAX_LIGHTS];
  static final int MAX_LOCAL_SMOKE=64;
  final int[] overlap=new int[16*16];
  int keptGround;
  int lightCount;
  CinematicBudget.State budget;
  CinematicStyle(int[] opt){
    enabled=enabled(opt);
    palette=CinematicPalette.fromId(opt.length>PALETTE?opt[PALETTE]:0);
    budget=CinematicBudget.reset(enabled,Quality.level(opt));
  }
  void reset(int quality){budget=CinematicBudget.reset(enabled,quality);}
  // Both the 30fps recorder and requested 33ms preview cadence define a
  // fixed mode budget. Achieved callbacks are observations, never targets:
  // a slow 55ms callback must not redefine its own allowable work as 55ms.
  static final long REQUESTED_FRAME_NS=1_000_000_000L/30;
  void cost(int quality,long frameNs,long callbackGapNs){
    if(!enabled)return;
    if(callbackGapNs<=0||callbackGapNs>500_000_000L){reset(quality);return;}
    budget=CinematicBudget.sample(budget,true,quality,frameNs,REQUESTED_FRAME_NS);
  }
  boolean ordinary(SparkArt art){return enabled&&art==null;}
  boolean goldWillow(int type,SparkArt art){return type==2&&ordinary(art);}
  int color(int rgb,float age,boolean explicit){
    return !enabled||explicit?rgb:palette.sample(rgb,age,false);
  }
  int cool(int rgb,boolean explicit){return explicit?rgb:palette==CinematicPalette.ORIGINAL?Realism.tailColor(rgb,1):palette.sample(rgb,1,false);}
  int slots(int existing,long ordinal,boolean glow,boolean core){
    // Select only among already reserved head decorations; never allocate beyond
    // the original per-star capacity. Body is always present.
    if(!enabled)return existing;
    CinematicBudget.Limits l=CinematicBudget.limits(budget,0,2,0,1);
    if(!CinematicBudget.keepOptional(ordinal,l.emberStride))return 1;
    return Math.min(existing,1+l.decorativeEmbers);
  }
  boolean glow(){return enabled&&budget.userQuality!=Quality.LOW&&CinematicBudget.limits(budget,0,0,0,1).extraGlowPasses>0;}
  float glowStrength(){return glow()?CinematicGlow.haloGain(1f,.44f):0f;}
  static CinematicTrail.Style trailStyle(int flower,boolean willow){
    if(flower==13||flower==14)return CinematicTrail.Style.SILVER_WATERFALL;
    if(flower==3)return CinematicTrail.Style.PEONY;
    if(flower==6)return CinematicTrail.Style.PALM;
    return willow?CinematicTrail.Style.WILLOW:CinematicTrail.Style.CHRYSANTHEMUM;
  }
  // Retain a substantial share of an already fading willow mark: the
  // optional temporal envelope must not erase the old tail a second time.
  static float willowWeight(float shaped,float age){
    float t=Math.max(0,Math.min(1,Float.isFinite(age)?age:0));
    float keep=.58f+.14f*t;
    return keep+(1-keep)*Math.max(0,Math.min(1,shaped));
  }
  static float willowTail(float original,float shaped){
    return .70f*original+.30f*shaped;
  }
  static float willowWidth(float original,float shaped){
    return .75f*original+.25f*shaped;
  }
  static float willowHeadStrength(float original,int slots,boolean glow,boolean core,int quality){
    if(quality<Quality.STANDARD||slots<=1)return original;
    // The replacement occupies at most the old head/body/core/halo slots.
    // Re-use their original brightness budget, not new emitted particles.
    float energy=original;
    if(core)energy+=original*(1.08f/1.95f);
    if(glow&&slots>=3)energy+=original*(.17f/1.95f);
    return energy;
  }
  static boolean relightBranch(int index,float seed){
    int bits=index*0x9e3779b9^Float.floatToIntBits(seed);
    bits^=bits>>>16;bits*=0x7feb352d;bits^=bits>>>15;
    return (bits&7)==0;
  }
  static float branchAccent(float age){
    // A narrow, smooth, low-amplitude visual accent on existing branch heads.
    // No new event, phase, lifetime, sample or geometry.
    float t=age<=.31f?(age-.26f)/.05f:(.36f-age)/.05f;
    t=Float.isFinite(t)?Math.max(0,Math.min(1,t)):0;
    return 1+.36f*t*t*(3-2*t);
  }
  static long id(float time,float seed,int ordinal){
    return ((long)Float.floatToIntBits(time)<<32)^(Float.floatToIntBits(seed)&0xffffffffL)^((long)ordinal*0x9e3779b9L);
  }
  private static int tile(float v){
    return Math.min(15,Math.max(0,(int)Math.floor((v+1)*8)));
  }
  /** Conservative local maximum overlap over the already projected puff rectangles.
   * Alpha compositing can never exceed the module cap even in a dense group.
   * Both targets reuse this same world-frame buffer. */
  int capSmoke(FloatBuffer buffer,int count,int ground,float verticalRatio){
    keptGround=ground;
    if(!enabled||count<=0)return count;
    Arrays.fill(overlap,0);
    float ratio=Float.isFinite(verticalRatio)?Math.max(1,Math.abs(verticalRatio)):1;
    // Stable order from the existing cloud generator, conservative rectangles.
    // Limit redundant local overlap before imposing the alpha cap: on an
    // RGB888 target hundreds of sub-byte contributions can quantize to zero.
    int kept=0;keptGround=0;
    for(int i=0;i<count;i++){
      int p=i*8;float x=buffer.get(p),y=buffer.get(p+1),r=Math.abs(buffer.get(p+2));
      int x0=tile(x-r),x1=tile(x+r),y0=tile(y-r*ratio),y1=tile(y+r*ratio);
      int max=0;for(int v=y0;v<=y1;v++)for(int u=x0;u<=x1;u++)max=Math.max(max,overlap[v*16+u]);
      if(max>=MAX_LOCAL_SMOKE||!(buffer.get(p+6)>0))continue;
      for(int v=y0;v<=y1;v++)for(int u=x0;u<=x1;u++)overlap[v*16+u]++;
      if(kept!=i)for(int k=0;k<8;k++)buffer.put(kept*8+k,buffer.get(p+k));
      if(i<ground)keptGround++;kept++;
    }
    for(int i=0;i<kept;i++){
      int p=i*8;float x=buffer.get(p),y=buffer.get(p+1),r=Math.abs(buffer.get(p+2));
      int x0=tile(x-r),x1=tile(x+r),y0=tile(y-r*ratio),y1=tile(y+r*ratio),max=1;
      for(int v=y0;v<=y1;v++)for(int u=x0;u<=x1;u++)max=Math.max(max,overlap[v*16+u]);
      // Cloud fragment noise is at most .71+.16+.11+.08=1.06.
      // Bound effective source alpha, not just the vertex attribute.
      buffer.put(p+6,Math.min(buffer.get(p+6),CinematicSmoke.opacityCap(max)/1.06f));
    }
    buffer.position(kept*8);
    return kept;
  }
}
