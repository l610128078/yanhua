package cn.sky.bloom;

import java.nio.*;

/** Bounded, deterministic virtual plume lighting and camera-space depth composition.
 * No changes to the ordinary or FPV renderer are required. */
final class GardenAtmosphere {
  static final int LIGHT_CAP=16, BANDS=6;
  final float[] lx=new float[LIGHT_CAP],ly=new float[LIGHT_CAP],lz=new float[LIGHT_CAP],
      power=new float[LIGHT_CAP],range=new float[LIGHT_CAP];
  final int[] color=new int[LIGHT_CAP];
  int count;
  float adaptation;
  void reset(){count=0;adaptation=0;}
  /** Analytic, C1 attack and release. No mutable inter-frame exposure state:
   * preview, recording, random seeks and repeat draws get the same result. */
  static float smooth(float t){t=sat(t);return t*t*(3-2*t);}
  static float pulse(float age){
    if(age<=0||age>=2.4f)return 0;
    return smooth(age/.075f)*(float)Math.exp(-age*3.1f)*smooth((2.4f-age)/.4f);
  }
  float exposure(){return 1f/(1f+.24f*adaptation/(1f+adaptation));}
  static float clamp(float a,float lo,float hi){return Math.max(lo,Math.min(hi,a));}
  static float sat(float a){return clamp(a,0,1);}
  // Negative seed marks garden-only elongated or veil smoke; the existing
  // eight-float particle stream, ordinary cloud shader and depth bins stay intact.
  /** Cover the virtual chord using contiguous smaller sections. This
   * bounds the rasterized segment extent without changing its trajectory. */
  static int filamentSections(float dx,float dy,float coreWidth){
    float ratio=(float)Math.hypot(dx,dy)/Math.max(.0001f,coreWidth);
    return Math.max(1,Math.min(4,(int)Math.ceil(ratio/9f)));
  }
  static int hotColor(int rgb,float white){
    white=sat(white);
    int r=Math.round((rgb>>16&255)*(1-white)+255*white);
    int g=Math.round((rgb>>8&255)*(1-white)+255*white);
    int b=Math.round((rgb&255)*(1-white)+255*white);
    return r<<16|g<<8|b;
  }
  static float smokeSeed(int shape,float seed,float dx,float dy){
    if(shape==0)return Math.max(0,seed);
    float angle=(float)Math.atan2(dy,dx);
    if(angle<0)angle+=(float)Math.PI;
    if(angle>=(float)Math.PI)angle-=(float)Math.PI;
    float idx=(float)Math.floor((seed-(float)Math.floor(seed))*16);
    return -(1+(shape-1)*16+idx+.05f+.80f*angle/(float)Math.PI);
  }
  static int smokeShape(float seed){return seed>=0?0:1+(int)((-seed-1)/16);}

  /** Visual-only analytic transport for a passive plume: initial filament
   * inertia decays into the local air velocity. Continuous across timestamps. */
  static float transport(float age,float initial,float ambient,float tau){
    float t=Math.max(0,age),d=Math.max(.10f,tau);
    return ambient*t+(initial-ambient)*d*(float)(-Math.expm1(-t/d));
  }
  /** Residual smoke is released into air at a fixed world point, not
   * constrained to the following luminous filament. A short impulse
   * damps rapidly; only ambient wind/weak buoyancy keeps moving it. */
  static float retainedSmoke(float age,float releaseVelocity,float ambientVelocity){
    return transport(age,clamp(releaseVelocity,-.20f,.20f),ambientVelocity,.34f);
  }
  static float transportVelocity(float age,float initial,float ambient,float tau){
    return ambient+(initial-ambient)*(float)Math.exp(-Math.max(0,age)/Math.max(.10f,tau));
  }
  void light(float x,float y,float z,float age,float radius,int rgb,float gain){
    if(age<0||age>=2.4f)return;
    float env=pulse(age);
    adaptation+=Math.max(0,gain)*env;
    register(x,y,z,radius,rgb,Math.max(0,gain)*env);
  }
  /** Moving light from visible virtual colored filaments; independent of flash exposure. */
  void glow(float x,float y,float z,float age,float life,float radius,int rgb,float gain){
    if(age<=0||age>=life)return;
    float e=Math.max(0,gain)*smooth(age/.16f)*smooth((life-age)/.85f);
    register(x,y,z,radius,rgb,e);
  }
  private void register(float x,float y,float z,float radius,int rgb,float e){
    if(e<.003f)return;
    int i=count;
    if(i==LIGHT_CAP){
      i=0;for(int j=1;j<count;j++)if(power[j]<power[i])i=j;
      if(power[i]>=e)return;
    }else count++;
    lx[i]=x;ly[i]=y;lz[i]=z;range[i]=Math.max(.15f,radius);color[i]=rgb;power[i]=e;
  }
  /** Local colored scatter dominates over pigment only while nearby virtual sources light it.
   * Chromatic sources tint the cloud; broad white flashes retain underlying pigment.
   * No whole-screen color filter; opposite colors combine by irradiance. */
  int shade(int rgb,float x,float y,float z,float fold){
    float r=0,g=0,b=0;
    for(int i=0;i<count;i++){
      float dx=x-lx[i],dy=y-ly[i],dz=z-lz[i];
      float dist=(dx*dx+dy*dy+dz*dz*1.8f)/(range[i]*range[i]);
      float gain=power[i]/((1+dist)*(1+dist));
      r+=gain*((color[i]>>16&255)/255f);g+=gain*((color[i]>>8&255)/255f);b+=gain*((color[i]&255)/255f);
    }
    float base=.36f+.38f*sat(fold);
    float peak=Math.max(r,Math.max(g,b));
    float minimum=Math.min(r,Math.min(g,b));
    float energy=peak*exposure();
    float response=energy/(.50f+energy);
    float chroma=peak>0?(peak-minimum)/peak:0;
    float shift=response*chroma*.88f;
    float scale=peak>0?1/peak:0;
    int rr=channel((rgb>>16)&255,base,r*scale,response,shift);
    int gg=channel((rgb>>8)&255,base,g*scale,response,shift);
    int bb=channel(rgb&255,base,b*scale,response,shift);
    return rr<<16|gg<<8|bb;
  }
  private static int channel(int c,float base,float spectrum,float response,float shift){
    float pigment=(c*.80f+112*.20f)*base*(1-shift);
    float scattered=255*spectrum*response*(.45f+.35f*c/255f);
    return Math.min(255,Math.round(pigment+scattered));
  }
  static final class Layers {
    final float[] particleDepth=new float[70000],smokeDepth=new float[4096];
    final FloatBuffer sparks=buffer(70000),clouds=buffer(4096);
    final int[] sparkStart=new int[BANDS],sparkCount=new int[BANDS],
      cloudStart=new int[BANDS],cloudCount=new int[BANDS];
    final int[] write=new int[BANDS];
    int firstSpark,firstCloud,bandCount=BANDS;
    boolean active;
    static FloatBuffer buffer(int n){return ByteBuffer.allocateDirect(n*32).order(ByteOrder.nativeOrder()).asFloatBuffer();}
    void begin(int firstSpark,int firstCloud,int quality){
      this.firstSpark=firstSpark;this.firstCloud=firstCloud;
      bandCount=quality==Quality.LOW?3:quality==Quality.HIGH?6:5;active=true;
    }
    int bin(float depth,float low,float high){
      if(high-low<.01f)return 0;
      // farthest first, nearest last.
      return Math.max(0,Math.min(bandCount-1,(int)((high-depth)/(high-low)*bandCount)));
    }
    void pack(FloatBuffer p,int n,FloatBuffer c,int m){
      float low=Float.POSITIVE_INFINITY,high=Float.NEGATIVE_INFINITY;
      for(int i=firstSpark;i<n;i++){low=Math.min(low,particleDepth[i]);high=Math.max(high,particleDepth[i]);}
      for(int i=firstCloud;i<m;i++){low=Math.min(low,smokeDepth[i]);high=Math.max(high,smokeDepth[i]);}
      sort(p,firstSpark,n,particleDepth,sparks,sparkStart,sparkCount,low,high);
      sort(c,firstCloud,m,smokeDepth,clouds,cloudStart,cloudCount,low,high);
    }
    void sort(FloatBuffer src,int first,int end,float[] depths,FloatBuffer dst,int[] start,int[] n,float low,float high){
      java.util.Arrays.fill(n,0);java.util.Arrays.fill(start,0);
      for(int i=first;i<end;i++)n[bin(depths[i],low,high)]++;
      for(int j=1;j<bandCount;j++)start[j]=start[j-1]+n[j-1];
      System.arraycopy(start,0,write,0,BANDS);
      dst.clear();
      for(int i=first;i<end;i++){
        int q=write[bin(depths[i],low,high)]++*8;
        for(int k=0;k<8;k++)dst.put(q+k,src.get(i*8+k));
      }
      dst.limit((end-first)*8);dst.position(0);
    }
  }
}
