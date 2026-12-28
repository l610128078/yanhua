package cn.sky.bloom;

/**
 * Stateless, opt-in display parameters for the existing virtual smoke layer.
 *
 * The caller keeps the existing world anchor, puff count, visibility masks, flash
 * list, clock and default rendering. No additional source or smoke simulation is
 * created here. When cinematic is false, all valid legacy attributes pass through.
 * During integration the renderer applies radiusScale and spreadScale to existing
 * puff geometry; drift/lift are small offsets in fractions of the original radius
 * (not a second wind simulation). Only the smoke layer receives the tinted RGB.
 */
final class CinematicSmoke {
  static final int BUFFER_CAPACITY = 4096;
  static final int MAX_LIGHTS = 12;
  static final float MAX_OVERLAP_ALPHA = .55f;
  static final float MAX_PUFF_ALPHA = .24f;

  static final class Puff {
    final float age, life, x, y, z, seed, windX, windY, opacity;
    final int neutralRgb;

    /**
     * Times use the existing visual clock. x/y/z are the existing puff's
     * virtual center; wind inputs are normalized cosmetic offsets in [-1,1].
     * neutralRgb is the unlit smoke color; opacity is the existing layer opacity.
     */
    Puff(float age, float life, float x, float y, float z, float seed,
         float windX, float windY, int neutralRgb, float opacity) {
      this.age=age; this.life=life; this.x=x; this.y=y; this.z=z;
      this.seed=seed; this.windX=windX; this.windY=windY;
      this.neutralRgb=neutralRgb & 0xffffff; this.opacity=opacity;
    }
  }

  /** Immutable observation of an existing visible flash, not a persistent light. */
  static final class Light {
    final float x, y, z, strength, radius;
    final int rgb;

    /** strength is a normalized current-frame display intensity, radius is visual falloff. */
    Light(float x, float y, float z, int rgb, float strength, float radius) {
      this.x=x; this.y=y; this.z=z; this.rgb=rgb & 0xffffff;
      this.strength=strength; this.radius=radius;
    }
  }

  static final class Sample {
    final boolean visible;
    final float radiusScale, spreadScale, driftX, driftY, lift, opacity, seed;
    final int rgb;

    private Sample(boolean visible, float radiusScale, float spreadScale,
                   float driftX, float driftY, float lift, float opacity,
                   int rgb, float seed) {
      this.visible=visible; this.radiusScale=radiusScale; this.spreadScale=spreadScale;
      this.driftX=driftX; this.driftY=driftY; this.lift=lift;
      this.opacity=opacity; this.rgb=rgb; this.seed=seed;
    }
  }

  private static final Sample HIDDEN = new Sample(false,1,1,0,0,0,0,0,0);

  private CinematicSmoke() {}

  /** Stable renderer cap. It can only reduce the existing requested puff count. */
  static int sampleCount(int requested, int remaining) {
    return Math.max(0,Math.min(BUFFER_CAPACITY,Math.min(requested,remaining)));
  }

  /**
   * Conservative composited opacity cap for the caller's overlap group.
   * Supply a count >= the maximum overlapping samples; when uncertain, use the
   * group's total scheduled samples. This is a CPU estimate, not a GPU measurement.
   */
  static float opacityCap(int overlapping) {
    int n=Math.max(1,Math.min(BUFFER_CAPACITY,overlapping));
    return Math.min(MAX_PUFF_ALPHA,(float)-Math.expm1(Math.log1p(-MAX_OVERLAP_ALPHA)/n));
  }

  /**
   * Formerly emitted puffs are re-lit using only the current active light
   * observations. For default style, provide the legacy already-tinted RGB
   * instead of neutralRgb and retain the old path unchanged.
   */
  static Sample air(boolean cinematic, boolean smokeEnabled, Puff p,
                    Light[] activeLights, int lightCount, int overlapping) {
    return sample(cinematic,smokeEnabled,false,p,activeLights,lightCount,overlapping);
  }

  /** Ground smoke is separately enabled by the existing ground-smoke setting. */
  static Sample ground(boolean cinematic, boolean smokeEnabled, boolean groundSmoke,
                       Puff p, Light[] activeLights, int lightCount, int overlapping) {
    return sample(cinematic,smokeEnabled && groundSmoke,true,p,activeLights,lightCount,overlapping);
  }

  /**
   * Existing ground-glow sample is independently enabled and bounded. This
   * operates only on virtual foreground illumination, not camera exposure.
   * Existing age/lifetime and alpha are supplied by the ground display path.
   */
  static float groundGlow(boolean cinematic, boolean groundLight,
                          float age, float life, float baselineAlpha) {
    if(!groundLight || !active(age,life) || !finite(baselineAlpha))return 0;
    if(!cinematic)return unit(baselineAlpha);
    float u=age/life;
    float fade=(1f-smooth(u));
    return Math.min(MAX_PUFF_ALPHA,unit(baselineAlpha)*fade*fade);
  }

  private static Sample sample(boolean cinematic, boolean enabled, boolean ground,
                               Puff p, Light[] lights, int lightCount, int overlapping) {
    if(!enabled || p==null || !active(p.age,p.life) || !finite(p.x) ||
        !finite(p.y) || !finite(p.z) || !finite(p.seed) || !finite(p.opacity) ||
        p.opacity<=0)return HIDDEN;
    if(!cinematic)return new Sample(true,1,1,0,0,0,unit(p.opacity),p.neutralRgb,p.seed);
    float u=p.age/p.life;
    // A short entry ramp and tapered end avoid a discontinuous cloud edge.
    float envelope=smooth(u/.06f)*(1f-smooth((u-.64f)/.36f));
    float opacity=Math.min(opacityCap(overlapping),unit(p.opacity)*envelope);
    if(opacity<=0)return HIDDEN;
    double seed=p.seed-Math.floor(p.seed);
    float growth=smooth(u);
    float radiusScale=1f+(float)(.56+.26*seed)*growth;
    float spreadScale=1f+(ground?.38f:.52f)*growth;
    // Original anchor stays owned by Show. These are bounded shader-puff offsets.
    float wx=signedUnit(p.windX),wy=signedUnit(p.windY);
    float phase=(float)(seed*2*Math.PI);
    float driftX=growth*(.30f*wx+.11f*(float)Math.sin(phase+u*2));
    float driftY=growth*(.30f*wy+.11f*(float)Math.cos(phase+u*2));
    float lift=(ground?.36f:.48f)*growth;
    return new Sample(true,radiusScale,spreadScale,driftX,driftY,lift,opacity,
        shade(p,lights,lightCount),p.seed);
  }

  private static int shade(Puff p, Light[] lights, int lightCount) {
    double sum=0,r=0,g=0,b=0;
    int count=lights==null?0:Math.min(MAX_LIGHTS,Math.min(Math.max(0,lightCount),lights.length));
    for(int i=0;i<count;i++){
      Light l=lights[i];
      if(l==null||!finite(l.x)||!finite(l.y)||!finite(l.z)||!finite(l.radius)||
          !finite(l.strength)||l.radius<=0||l.strength<=0)continue;
      double dx=(double)l.x-p.x,dy=(double)l.y-p.y,dz=(double)l.z-p.z;
      double radius=Math.max(1,Math.min(100000,l.radius));
      double d2=(dx*dx+dy*dy+dz*dz)/(radius*radius);
      double weight=unit(l.strength)/(1+d2);
      sum+=weight;
      r+=weight*((l.rgb>>16)&255);g+=weight*((l.rgb>>8)&255);b+=weight*(l.rgb&255);
    }
    if(sum==0)return p.neutralRgb;
    // Soft bounded tint, never a frame-wide boost. Equal overlapping lights
    // mix their color instead of clipping three independently summed channels.
    double tint=.78*(-Math.expm1(-.9*sum));
    return mix((p.neutralRgb>>16)&255,r/sum,tint)<<16
        | mix((p.neutralRgb>>8)&255,g/sum,tint)<<8
        | mix(p.neutralRgb&255,b/sum,tint);
  }

  private static int mix(int base,double color,double amount) {
    return Math.max(0,Math.min(255,(int)Math.round(base+(color-base)*amount)));
  }
  private static boolean active(float age,float life) {
    return finite(age)&&finite(life)&&life>0&&age>=0&&age<life;
  }
  private static boolean finite(float x){return !Float.isNaN(x)&&!Float.isInfinite(x);}
  private static float signedUnit(float x){return finite(x)?Math.max(-1,Math.min(1,x)):0;}
  private static float unit(float x){return finite(x)?Math.max(0,Math.min(1,x)):0;}
  private static float smooth(float x){x=unit(x);return x*x*(3-2*x);}
}
