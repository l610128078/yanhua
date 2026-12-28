package cn.sky.bloom;

/**
 * Optional display-only layering for an existing virtual spark.
 * The scene owns the position, size, colour and timing. No event scheduling,
 * physical model, random-stream consumption, or extra persistent particle
 * pool is introduced. Reuse one Frame and provide already reserved slots.
 * Offsets are fractions of the caller's existing display radius, not world
 * positions. The same seed and inputs give the same frame at any update rate.
 */
final class CinematicSpark {
  static final int GENERIC=0,GOLD_WILLOW=1,GOLD_CROWN=2;
  static final int LOW=0,STANDARD=1,HIGH=2;
  static final int BODY=0,CORE=1,HALO=2,DUST=3,MAX_LAYERS=4;
  static final float END_PHASE=1.24f;
  private static final float MAX_SIZE=4096f,MAX_GAIN=8f,MIN_GAIN=.007f;
  private CinematicSpark(){}

  /** Fixed reusable scratch storage. Only indices [0,count) are valid. */
  static final class Frame {
    int count;
    final int[] layer=new int[MAX_LAYERS],color=new int[MAX_LAYERS];
    final float[] size=new float[MAX_LAYERS],gain=new float[MAX_LAYERS],
        alpha=new float[MAX_LAYERS],offsetX=new float[MAX_LAYERS],
        offsetY=new float[MAX_LAYERS];
    private void add(int kind,int rgb,float radius,float strength,float x,float y){
      if(count==MAX_LAYERS||strength<MIN_GAIN||radius<=0)return;
      int i=count++;
      layer[i]=kind;color[i]=rgb&0xffffff;size[i]=Math.min(MAX_SIZE,radius);
      gain[i]=Math.min(MAX_GAIN,strength);
      // For a future alpha-blended pass only. Additive Show.stroke consumes
      // gain directly; do not multiply by alpha again.
      alpha[i]=clamp(strength,0,1);offsetX[i]=x;offsetY[i]=y;
    }
  }

  /**
   * phase is normalized existing spark display life; after 1 only optional
   * dust is visible until END_PHASE. sourceGain is the scene's existing
   * current additive strength; dustGain is an optional bounded reference
   * brightness supplied by the caller. The scene must reserve its existing
   * primary stars and trails before offering optional decoration slots.
   * preserveRgb protects raw artwork: one unchanged point, no decorations.
   * Return only instantaneous display samples within available slots.
   */
  static int sample(Frame out,boolean cinematic,boolean preserveRgb,int family,int quality,
      int available,float phase,float sourceSize,int rgb,float sourceGain,float dustGain,long seed){
    if(out==null)throw new NullPointerException("out");
    out.count=0;
    if(available<=0||!Float.isFinite(phase)||phase<0||phase>=END_PHASE
        ||!Float.isFinite(sourceSize)||sourceSize<=0||sourceSize>MAX_SIZE)return 0;
    int budget=Math.min(MAX_LAYERS,available);
    boolean alive=phase<1;
    float input=boundedGain(sourceGain);
    if(!cinematic||preserveRgb||quality<STANDARD||quality>HIGH){
      if(alive)out.add(BODY,rgb,sourceSize,input,0,0);
      return out.count;
    }
    if(alive&&input>=MIN_GAIN){
      // Primary is retained. Split adequately bright heads only; one slot
      // gives the exact original point. Head energy does not exceed input.
      if(budget<2||input<.055f)out.add(BODY,rgb,sourceSize,input,0,0);
      else{
        boolean halo=budget>=3&&quality==HIGH&&input>=.14f;
        float haloGain=halo?input*.075f:0,coreGain=input*.36f;
        float bodyGain=input-coreGain-haloGain,cool=smooth(phase);
        int warm=family==GOLD_WILLOW||family==GOLD_CROWN?0xffecb8:0xffffff;
        int coreRgb=mix(rgb,warm,.68f-.30f*cool);
        out.add(BODY,rgb,sourceSize*1.08f,bodyGain,0,0);
        out.add(CORE,coreRgb,sourceSize*(.43f+.08f*cool),coreGain,0,0);
        if(halo)out.add(HALO,rgb,sourceSize*2.10f,haloGain,0,0);
      }
    }
    // Stateless bounded decoration sampled from the existing spark. Stable
    // selection cannot change with update rate or consuming another RNG.
    if(out.count<budget&&(family==GOLD_WILLOW||family==GOLD_CROWN)
        &&unit(seed^0x72a834e5b135a2cdL)<(family==GOLD_WILLOW?.56:.39)){
      float t=(phase-.68f)/(END_PHASE-.68f);
      if(t>0&&t<1){
        float envelope=smooth(Math.min(1,t*4))*(1-smooth(t));
        double angle=unit(seed^0x1af109bfe1106a93L)*Math.PI*2;
        float pulse=.78f+.22f*(float)Math.sin(t*22+angle);
        float strength=boundedGain(dustGain)*.085f*envelope*pulse;
        float drift=.22f+1.35f*smooth(t);
        float x=(float)Math.cos(angle)*drift,y=(float)Math.sin(angle)*drift+.38f*t*t;
        int dustRgb=mix(rgb,0xc89242,.18f+.52f*t);
        out.add(DUST,dustRgb,sourceSize*(.24f-.10f*t),strength,x,y);
      }
    }
    return out.count;
  }
  private static float boundedGain(float v){return Float.isFinite(v)?clamp(v,0,MAX_GAIN):0;}
  private static float clamp(float v,float lo,float hi){return Math.max(lo,Math.min(hi,v));}
  private static float smooth(float v){v=clamp(v,0,1);return v*v*(3-2*v);}
  private static int mix(int a,int b,float amount){
    float k=clamp(amount,0,1);
    int r=Math.round(((a>>>16)&255)*(1-k)+((b>>>16)&255)*k);
    int g=Math.round(((a>>>8)&255)*(1-k)+((b>>>8)&255)*k);
    int z=Math.round((a&255)*(1-k)+(b&255)*k);
    return (r<<16)|(g<<8)|z;
  }
  private static double unit(long value){
    value=(value^(value>>>30))*0xbf58476d1ce4e5b9L;
    value=(value^(value>>>27))*0x94d049bb133111ebL;
    return ((value^(value>>>31))>>>11)*0x1.0p-53;
  }
}
