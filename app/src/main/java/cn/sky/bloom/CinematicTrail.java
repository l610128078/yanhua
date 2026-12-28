package cn.sky.bloom;

/**
 * Optional material for fictional on-screen trails. The renderer still owns each existing
 * trajectory, event clock, user length/width/density, culling and point budget.
 * Values here only affect sampled history; no new particles or events are created.
 */
final class CinematicTrail {
  private CinematicTrail() {}

  /** Select using existing flower semantics, not the camera distance or quality tier. */
  enum Style {
    GENERAL(1.00f,.40f,.60f,.65f,.34f),
    CHRYSANTHEMUM(1.12f,.22f,.48f,.62f,.26f),
    PEONY(.82f,.38f,.48f,.40f,.18f),
    WILLOW(1.28f,.29f,.82f,.82f,.54f),
    SILVER_WATERFALL(1.18f,.16f,.68f,.68f,.36f),
    PALM(1.05f,.54f,.42f,.34f,.20f),
    GIANT_CROWN(1.22f,.37f,.74f,.76f,.48f),
    ASCENT(1.04f,.43f,.56f,.48f,.18f);

    final float historyScale, tailWidth, cooling, breakup, drift;
    Style(float historyScale,float tailWidth,float cooling,float breakup,float drift){
      this.historyScale=historyScale;
      this.tailWidth=tailWidth;
      this.cooling=cooling;
      this.breakup=breakup;
      this.drift=drift;
    }
  }

  /** Reuse one instance on the render thread. All fields are overwritten on every call. */
  static final class Sample {
    float width, intensity, offsetX, offsetY;
    int rgb;
  }

  private static float nonnegative(float x){return Float.isFinite(x)&&x>0?x:0;}
  private static float unit(float x){return Math.max(0,Math.min(1,Float.isFinite(x)?x:0));}
  private static float smooth(float u){return u*u*(3-2*u);}
  private static Style style(Style s){return s==null?Style.GENERAL:s;}

  /**
   * Choose the displayed history window, in the caller's existing visual time units.
   * available is how much history belongs to this same visual stroke/phase. Never
   * sample before it existed in enabled mode (including a child phase or separate
   * ascent stroke). Disabled mode returns the configured legacy value: keep
   * its original path/time guards and exact sampling loop unchanged.
   */
  static float historySpan(Style style,float configured,float available,boolean enabled){
    double span=nonnegative(configured);
    if(!enabled)return (float)span;
    return (float)Math.min(span*style(style).historyScale,nonnegative(available));
  }

  /**
   * Same budget contract for ascent and ordinary/giant trails. This helper never
   * adds samples; existing quality/density selects requested, and remaining is the
   * caller's already-reserved budget for history ONLY (the head remains separate).
   */
  static int sampleCount(int requested,int remaining){
    return Math.max(0,Math.min(requested,remaining));
  }

  /** Monotonic history offset; call each existing path at the returned past visual time. */
  static float historyOffset(float span,int index,int count){
    if(count<=0||index<=0)return 0;
    return nonnegative(span)*(Math.min(index,count)/(float)count);
  }

  /**
   * Material of an existing path sample. fraction=0 is the current visible head;
   * fraction=1 is the oldest sampled tail point. Pass the existing per-sample
   * width/intensity/RGB and stable individual ID; emissionPhase is a continuous,
   * dimensionless animation coordinate of that historical sample, never a frame
   * counter or sample index. Cooling is towards the caller's chosen palette color
   * and preserveRgb opts out (e.g. fixed-color or image content).
   *
   * Wind is an artistic local 2D direction in the existing stroke render basis,
   * independent of camera motion. Project only after applying the offset so
   * a view change does not move a world-anchored virtual stroke. Its components are normalized to a vector no longer than one;
   * maxDrift is the renderer's small bounded visual displacement allowance in
   * matching display coordinates. Add offset to history only, never to the head.
   * The legacy material and coordinate offset are unchanged when disabled.
   */
  static void sample(boolean enabled,Style style,float fraction,double emissionPhase,long stableId,
                     float width,float intensity,int rgb,int coolRgb,boolean preserveRgb,
                     float windX,float windY,float maxDrift,Sample out){
    if(out==null)throw new IllegalArgumentException("sample output");
    out.width=nonnegative(width);
    out.intensity=nonnegative(intensity);
    out.rgb=rgb;
    out.offsetX=out.offsetY=0;
    float u=unit(fraction);
    if(!enabled||u==0)return;

    Style s=style(style);
    float t=smooth(u);
    // Multiply existing per-sample width: keep head/core untouched; taper continuously.
    out.width*=1-(1-s.tailWidth)*t;
    // Soft gaps only on older pieces, no sample-index-dependent skipping or popping.
    float old=smooth(unit((u-.51f)/.49f));
    double phase=Double.isFinite(emissionPhase)?Math.max(-1e6,Math.min(1e6,emissionPhase)):0;
    int hash=(int)(stableId^(stableId>>>32));
    hash^=hash>>>16;hash*=0x7feb352d;hash^=hash>>>15;hash*=0x846ca68b;hash^=hash>>>16;
    double angle=(hash&0xffff)* (2*Math.PI/65536.0);
    float pulse=(float)(.5+.5*Math.sin(phase*8.0+angle));
    // At the oldest endpoint opacity reaches zero continuously. Breaks are
    // soft attenuation, not new emissions or discontinuous visibility switches.
    out.intensity*=(1-t)*(1-s.breakup*old*pulse*pulse);
    if(!preserveRgb)out.rgb=blend(rgb,coolRgb,s.cooling*t);

    if(!Float.isFinite(windX)||!Float.isFinite(windY))return;
    double norm=Math.max(1,Math.hypot((double)windX,(double)windY));
    double amount=nonnegative(maxDrift)*((double)u*u)*s.drift;
    out.offsetX=(float)(amount*(windX/norm));
    out.offsetY=(float)(amount*(windY/norm));
  }

  private static int blend(int a,int b,float u){
    // RGB-only color blend; preserve the source high byte (if the caller uses alpha).
    int r=Math.round((a>>>16&255)*(1-u)+(b>>>16&255)*u);
    int g=Math.round((a>>>8&255)*(1-u)+(b>>>8&255)*u);
    int bl=Math.round((a&255)*(1-u)+(b&255)*u);
    return (a&0xff000000)|(r<<16)|(g<<8)|bl;
  }
}
