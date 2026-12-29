package cn.sky.bloom;

/**
 * Original blue-and-gold digital flower library. All values are normalized
 * visual data for existing renderer slots, not physical pyrotechnics.
 *
 * IDs intentionally do not occupy the legacy 1..48 flower mask, 49..54
 * random groups, 100 custom mix, or 1001+ giant preview namespace. The
 * integrator must add an independent eight-bit selection field; never alias
 * these IDs through Flowers.bit() or increase its saved 48-bit mask.
 *
 * No event scheduling, shared RNG consumption, device, audio, settings
 * mutation, per-point heap allocation, or additional particle creation.
 */
final class BlueFireworks {
  static final int FIRST = 201, LAST = 208, FULL_MASK = 0xff;
  static final int DEEP_PETALS = 201, BLUE_GOLD_CROWN = 202,
      HALO = 203, STARFALL = 204, FAN = 205, TRIPLE = 206,
      SECOND_LIGHT = 207, CONSTELLATION = 208;

  static final int ORIGINAL = 0, FIXED = 1, RANDOM = 2, IMAGE = 3;
  private static final double TAU = 2.0 * Math.PI;
  private static final double GOLDEN_ANGLE = 2.399963229728653;

  static final class Style {
    final int id;
    final String name, description;
    final boolean longTail;
    final float tailScale, lifeScale;
    private Style(int id, String name, String description, boolean longTail,
                  float tailScale, float lifeScale) {
      this.id=id; this.name=name; this.description=description;
      this.longTail=longTail; this.tailScale=tailScale; this.lifeScale=lifeScale;
    }
  }

  private static final Style[] STYLES = {
      new Style(DEEP_PETALS, "深蓝重瓣", "深浅蓝交替的双层立体花球，亮芯细密，外瓣渐次展开。", false, .64f, 1f),
      new Style(BLUE_GOLD_CROWN, "蓝芯鎏金冠", "冰蓝内芯、钴蓝中层和下垂的金色外冠，蓝金分层。", true, 1.18f, 1f),
      new Style(HALO, "蓝金光环", "两道互成倾角的蓝金光环，包围中央深蓝星团。", false, .72f, .95f),
      new Style(STARFALL, "苍蓝星瀑", "蓝色星点从展开的弧形冠缘向下形成细密的光瀑。", true, 1.18f, 1f),
      new Style(FAN, "蓝金开屏", "高低交错的蓝金双扇，细光丝从中央向两翼舒展。", true, 1.05f, .95f),
      new Style(TRIPLE, "三叠蓝华", "三层同心立体花瓣依次点亮，钴蓝向冰蓝渐变，边缘点缀金光。", false, .85f, 1f),
      new Style(SECOND_LIGHT, "蓝海二绽", "深蓝主花先铺开，外层金色星点稍后在同一轮绽放中点亮。", false, .85f, 1f),
      new Style(CONSTELLATION, "星穹蓝钻", "蓝色大轮的内外分布七组立体星簇，金色亮点相间。", false, .75f, .95f)
  };

  static Style style(int id) {
    return isBlue(id) ? STYLES[id-FIRST] : null;
  }

  static boolean isBlue(int id) { return id >= FIRST && id <= LAST; }
  static int mask(int input) { return input & FULL_MASK; }
  static int bit(int id) { return isBlue(id) ? 1 << (id-FIRST) : 0; }

  /** Caller-owned independent selection. A zero mask disables this family. */
  static int pick(int selected, long seed, long eventOrdinal) {
    int bits=mask(selected), count=Integer.bitCount(bits);
    if(count==0)return 0;
    // Shuffle each cycle by a deterministic affine permutation, with a
    // coprime stride. No mutable RNG and no change to legacy mix behavior.
    long cycle=Math.floorDiv(eventOrdinal,(long)count);
    int position=(int)Math.floorMod(eventOrdinal,(long)count);
    int origin=(int)Long.remainderUnsigned(hash(seed ^ cycle),count);
    int stride=1+(int)Long.remainderUnsigned(hash(seed+cycle+0x61c8864680b583ebL),count);
    while(gcd(stride,count)!=1)stride=stride%count+1;
    int ordinal=(origin+position*stride)%count;
    while(ordinal-->0)bits&=bits-1;
    return FIRST+Integer.numberOfTrailingZeros(bits);
  }

  private static int gcd(int a,int b) {
    while(b!=0){int t=a%b;a=b;b=t;}return a;
  }

  /**
   * Strict upper count, not a new minimum. The existing compositor decides
   * its head and trail slots first. Keep legacy per-frame / quality cap
   * authoritative and retain head-only at low budget.
   */
  static int heads(int existingCount, int availablePointSlots) {
    return Math.max(0,Math.min(existingCount,availablePointSlots));
  }
  static int trails(int actualHeads,int existingSamples,int availablePointSlots) {
    if(actualHeads<=0||availablePointSlots<actualHeads)return 0;
    return Math.max(0,Math.min(existingSamples,availablePointSlots/actualHeads-1));
  }

  /** Reuse one object for a whole geometry loop; copy scalar data to the
   * renderer's existing star records. Layer and delay are visual-only. */
  static final class Point {
    float right,up,depth,delay,weight;
    int layer;
    private void set(double x,double y,double z,int layer,float delay,float weight) {
      double m=Math.sqrt(x*x+y*y+z*z);
      double f=m>1.0?1.0/m:1.0;
      right=(float)(x*f); up=(float)(y*f); depth=(float)(z*f);
      this.layer=layer;this.delay=delay;this.weight=weight;
    }
  }

  /**
   * Geometry in the same right/up/depth basis as Flowers.shape. Deterministic
   * for eventSeed, index and existing slot count. No draw-time motion; the
   * existing Shell owns time, world transform, distance, scale and trails.
   */
  static boolean geometry(int id,int index,int count,long eventSeed,Point out) {
    if(!isBlue(id)||out==null||count<=0||index<0||index>=count)return false;
    int layers=(id==CONSTELLATION?8:(id==TRIPLE||id==BLUE_GOLD_CROWN||id==HALO?3:2));
    int layer=index%layers, k=index/layers, n=1+(count-1-layer)/layers;
    double phase=TAU*unit(eventSeed ^ 0x7f4a7c159e3779b9L);
    double jitter=unit(eventSeed+index*0x9e3779b97f4a7c15L)-.5;
    double az=k*GOLDEN_ANGLE+phase+layer*.71+jitter*.08;
    double h=1.0-2.0*(k+.5)/n, rr=Math.sqrt(Math.max(0,1-h*h));
    double x=rr*Math.cos(az),y=rr*Math.sin(az),z=h,r;
    float delay=0,weight=1;
    switch(id) {
      case DEEP_PETALS:
        r=layer==0?(.87+.09*Math.cos(8*az+phase)):(.49+.07*Math.cos(6*az-phase));
        x*=r;y*=r;z*=r;
        delay=layer==0?.035f:0;weight=layer==0?.91f:1;
        break;
      case BLUE_GOLD_CROWN:
        r=layer==0?.96:layer==1?.66:.36;
        x*=r;z*=r;
        y=layer==0?(y*.78+.18)*r:y*r;
        delay=layer==0?.055f:layer==1?.025f:0;
        weight=layer==0?.90f:1;
        break;
      case HALO:
        if(layer<2) {
          double a=TAU*(k+.5)/n+phase, tilt=layer==0?.41:-.41;
          r=layer==0?.96:.77;
          double c=Math.cos(a)*r,s=Math.sin(a)*r;
          x=c;y=s*Math.cos(tilt);z=s*Math.sin(tilt);
          // Opposite roll as well as opposite tilt, for a 3D silhouette.
          double roll=layer==0?.20:-.20;
          double q=x;x=q*Math.cos(roll)-y*Math.sin(roll);
          y=q*Math.sin(roll)+y*Math.cos(roll);
          delay=layer==0?.035f:.08f;
        }else{x*=.30;y*=.30;z*=.30;}
        weight=layer==2?1:.88f;
        break;
      case STARFALL:
        // Staggered, downward-biased arc; normal Shell long-tail path
        // supplies the motion and falling light, not this geometry helper.
        int strands=Math.min(n,layer==0?31:19), strand=k%strands;
        double a=(2.0*(strand+.5)/strands-1.0)*(layer==0?1.42:1.20);
        double down=unit(eventSeed+index*37L);
        r=layer==0?.92:.67;
        x=Math.sin(a)*r*(1-.07*down)+jitter*.023;
        y=Math.cos(a)*r*.52-.08-down*(layer==0?.56:.68);
        z=.24*Math.sin(a*2)+jitter*.06;
        delay=layer==1?.07f:0;weight=layer==0?.90f:.86f;
        break;
      case FAN:
        // Separate high and low visual arcs. Index maps monotonically
        // across each fan so reduced density still retains both wings.
        int rays=Math.min(n,layer==0?23:15), ray=k%rays;
        double fan=(2.0*(ray+.5)/rays-1.0)*(layer==0?1.24:1.10);
        int perRay=1+(n-1-ray)/rays;
        double along=(k/rays+.5)/perRay;
        r=(layer==0?.99:.70)*(.32+.68*along);
        x=Math.sin(fan)*r+jitter*.009;y=Math.cos(fan)*r-.10;
        z=(layer==0?.11:-.15)*Math.sin(fan*2)*r+jitter*.025;
        delay=layer==0?.03f:0;weight=layer==0?.92f:1;
        break;
      case TRIPLE:
        r=layer==0?.96:layer==1?.64:.32;
        x*=r;y*=r;z*=r;
        delay=layer==0?.12f:layer==1?.055f:0;
        weight=layer==0?.88f:layer==1?.94f:1;
        break;
      case SECOND_LIGHT:
        r=layer==0?.70:.97;
        x*=r;y*=r;z*=r;
        delay=layer==0?0:.27f;
        weight=layer==0?.92f:1;
        break;
      case CONSTELLATION:
        if(layer==0) {x*=.96;y*=.96;z*=.96;weight=.86f;}
        else {
          int c=layer-1;
          double ch=1.0-2.0*(c+.5)/7.0,cr=Math.sqrt(1-ch*ch);
          double ca=c*GOLDEN_ANGLE+phase;
          x=.63*cr*Math.cos(ca)+.17*x;
          y=.63*cr*Math.sin(ca)+.17*y;
          z=.63*ch+.17*z;
          delay=.04f+.018f*c;weight=.94f;
        }
        break;
      default:return false;
    }
    out.set(x,y,z,layer,delay,weight);return true;
  }

  /**
   * Artistic source colour only when the independent library requests
   * ORIGINAL. FIXED, RANDOM and IMAGE preserve the caller's resolved
   * colour exactly (including high bits). RANDOM is picked per shell by
   * the original engine; never randomize each point or each frame.
   */
  static int color(int id,int layer,float age,int mode,int resolvedRgb) {
    if(!isBlue(id)||mode!=ORIGINAL)return resolvedRgb;
    int a,b;
    switch(id) {
      case DEEP_PETALS: a=layer==0?0x3279ff:0x9deaff;b=layer==0?0x224fc5:0x398bff;break;
      case BLUE_GOLD_CROWN: a=layer==0?0xffd28b:layer==1?0x2e70ff:0xa7eeff;
        b=layer==0?0xd58a36:layer==1?0x2750cf:0x408dff;break;
      case HALO: a=layer==0?0x559aff:layer==1?0xffce81:0x9decff;
        b=layer==0?0x294acb:layer==1?0xd78631:0x3679da;break;
      case STARFALL: a=layer==0?0x408fff:0x9deaff;b=layer==0?0x2343ab:0x386dd0;break;
      case FAN: a=layer==0?0x4c91ff:0xffd28a;b=layer==0?0x3250ba:0xc98b3f;break;
      case TRIPLE: a=layer==0?0x3679ff:layer==1?0x62c4ff:0xd3f5ff;
        b=layer==0?0x2847bb:layer==1?0x386eda:0x6dadec;break;
      case SECOND_LIGHT: a=layer==0?0x427cff:0xffdf9b;b=layer==0?0x2c4fca:0xd48c3c;break;
      case CONSTELLATION: a=layer==0?0x478dff:layer%3==0?0xffd69d:0xa4eaff;
        b=layer==0?0x244dc7:layer%3==0?0xc98941:0x3b79da;break;
      default:return resolvedRgb;
    }
    float t=unit(age);t=t*t*(3-2*t);
    return (resolvedRgb&0xff000000)|blend(a,b,t);
  }

  /** Delay/fade for existing head/trail samples; no lifetime extension,
   * intensity multiplier <=1, no secondary extra points. */
  static float emphasis(Point point,float age) {
    if(point==null||!Float.isFinite(age)||age<0||age>=1||age<point.delay)return 0;
    float p=(age-point.delay)/(1-point.delay);
    float entrance=unit(p/.055f);
    float fade=1f-unit((p-.83f)/.17f);
    return point.weight*entrance*fade;
  }

  private static int blend(int a,int b,float t) {
    int r=Math.round(((a>>>16)&255)*(1-t)+((b>>>16)&255)*t);
    int g=Math.round(((a>>>8)&255)*(1-t)+((b>>>8)&255)*t);
    int bl=Math.round((a&255)*(1-t)+(b&255)*t);
    return (r<<16)|(g<<8)|bl;
  }
  private static float unit(float v) {return Float.isFinite(v)?Math.max(0,Math.min(1,v)):0;}
  private static long hash(long z) {
    z=(z^(z>>>30))*0xbf58476d1ce4e5b9L;
    z=(z^(z>>>27))*0x94d049bb133111ebL;
    return z^(z>>>31);
  }
  private static double unit(long seed) {return (hash(seed)>>>11)*0x1.0p-53;}

  /** Original blue-gold show concept, not a reproduction of external
   * choreography. A renderer may deliberately select these stages from
   * the existing event budget, never use the table to create extra events.
   * Rhythm is expressed only as normalized visual phase, not real timing. */
  static final class Cue {
    final int id;
    final float phase,lateral,relativeScale;
    private Cue(int id,float phase,float lateral,float relativeScale) {
      this.id=id;this.phase=phase;this.lateral=lateral;this.relativeScale=relativeScale;
    }
  }
  private static final Cue[] GALA = {
      new Cue(FAN,.05f,-.76f,.53f),new Cue(FAN,.05f,.76f,.53f),
      new Cue(DEEP_PETALS,.18f,0,.76f),new Cue(HALO,.30f,-.48f,.68f),
      new Cue(HALO,.30f,.48f,.68f),new Cue(STARFALL,.43f,0,.88f),
      new Cue(CONSTELLATION,.57f,-.67f,.64f),new Cue(CONSTELLATION,.57f,.67f,.64f),
      new Cue(TRIPLE,.69f,0,.90f),new Cue(SECOND_LIGHT,.79f,0,.92f),
      new Cue(BLUE_GOLD_CROWN,.88f,0,1f)
  };
  static int cueCount(){return GALA.length;}
  static Cue cue(int index){return index>=0&&index<GALA.length?GALA[index]:null;}
  private BlueFireworks(){}
}
