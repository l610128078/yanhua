package cn.sky.bloom;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Pure display-space approximation of the fictional bay's reflected event
 * glows. The world-water surface is the plane up=0; sources are the already
 * existing virtual scene event centers. This is a stylized low-resolution
 * highlight layer, not a photograph or exact mirror of each flower. No GL,
 * external textures, real-world camera/position data, or I/O.
 */
final class FlightReflection {
  static final int MAX_LIGHTS=4, MAX_GRID_EDGE=72, MAX_GRID_PIXELS=MAX_GRID_EDGE*MAX_GRID_EDGE;
  enum Mode { OFF, APPROX, GRID }

  static final class Settings {
    final int quality,maxLights,maxGridEdge,maxPixels;
    final Mode mode;
    private Settings(int quality,Mode mode,int maxLights,int maxGridEdge,int maxPixels) {
      this.quality=quality;this.mode=mode;this.maxLights=maxLights;
      this.maxGridEdge=maxGridEdge;this.maxPixels=maxPixels;
    }
    /** Low quality never allocates a reflection grid; optional approximation
     * is the bounded source-light list. Off means no added water light.
     */
    static Settings forQuality(int quality,Mode requested) {
      if(quality<FlightEffects.LOW||quality>FlightEffects.HIGH||requested==null)
        throw new IllegalArgumentException("quality or mode");
      if(requested==Mode.OFF)return new Settings(quality,Mode.OFF,0,0,0);
      if(quality==FlightEffects.LOW||requested==Mode.APPROX)
        return new Settings(quality,Mode.APPROX,MAX_LIGHTS,0,0);
      int edge=quality==FlightEffects.STANDARD?48:MAX_GRID_EDGE;
      return new Settings(quality,Mode.GRID,MAX_LIGHTS,edge,edge*edge);
    }
    /** Integration may only reduce cost, never promote a user's chosen mode. */
    Settings capped(int lights,int pixels) {
      if(lights<0||pixels<0)throw new IllegalArgumentException("reflection cap");
      int l=Math.min(lights,maxLights),p=Math.min(pixels,maxPixels);
      if(l==0||mode==Mode.OFF)return new Settings(quality,Mode.OFF,0,0,0);
      if(mode==Mode.APPROX||p==0)return new Settings(quality,Mode.APPROX,l,0,0);
      return new Settings(quality,Mode.GRID,l,maxGridEdge,p);
    }
  }

  /** World-facing unit ray in the renderer's fictional scene, not a real heading. */
  private static final class Ray {
    final double x,y,z;
    Ray(double x,double y,double z) {
      FlightEffects.finite(x);FlightEffects.finite(y);FlightEffects.finite(z);
      double peak=Math.max(Math.abs(x),Math.max(Math.abs(y),Math.abs(z)));
      if(peak==0)throw new IllegalArgumentException("zero display ray");
      double a=x/peak,b=y/peak,c=z/peak;
      double length=Math.sqrt(a*a+b*b+c*c);
      this.x=a/length;this.y=b/length;this.z=c/length;
    }
    double dot(Ray other){return x*other.x+y*other.y+z*other.z;}
  }

  /** Display-only projection basis compatible with Show.m / show.fx / show.fy. */
  static final class View {
    private final Ray right,up,front;
    final double fx,fy;
    View(double rx,double ry,double rz,double ux,double uy,double uz,
        double fxDir,double fyDir,double fzDir,double fx,double fy) {
      right=new Ray(rx,ry,rz);up=new Ray(ux,uy,uz);front=new Ray(fxDir,fyDir,fzDir);
      FlightEffects.finite(fx);FlightEffects.finite(fy);
      if(fx<.05||fx>8||fy<.05||fy>8||fy/fx<.25||fy/fx>4
          ||Math.abs(right.dot(up))>.003||Math.abs(right.dot(front))>.003
          ||Math.abs(up.dot(front))>.003)
        throw new IllegalArgumentException("display projection basis");
      this.fx=fx;this.fy=fy;
    }
    static View fromShowBasis(float[] m,double fx,double fy) {
      if(m==null||m.length!=9)throw new IllegalArgumentException("display basis length");
      return new View(m[0],m[3],m[6],m[1],m[4],m[7],-m[2],-m[5],-m[8],fx,fy);
    }
    private Ray ray(double x,double y) {
      return new Ray(front.x+right.x*x/fx+up.x*y/fy,
          front.y+right.y*x/fx+up.y*y/fy,
          front.z+right.z*x/fx+up.z*y/fy);
    }
  }

  /** Source-only uniform data for the approximate renderer. Direction points
   * directly from the virtual eye to the virtual mirror center below water.
   * tint already includes the virtual-scene exposure/strength. It must be
   * interpreted against a downward scene ray (not reflected upward again).
   */
  static final class Light {
    final String sourceId;
    final double dx,dy,dz,spread,weight;
    final FlightEffects.Color tint;
    private Light(String sourceId,Ray ray,double spread,double weight,FlightEffects.Color tint) {
      this.sourceId=sourceId;this.dx=ray.x;this.dy=ray.y;this.dz=ray.z;
      this.spread=spread;this.weight=weight;this.tint=tint;
    }
  }

  /** Optional immutable additive RGB texture. Row zero corresponds to screen
   * top (positive NDC y); upload with matching texture orientation. */
  static final class Grid {
    final int width,height;
    private final float[] rgb;
    private Grid(int width,int height,float[] rgb) {
      this.width=width;this.height=height;this.rgb=rgb;
    }
    float[] rgbCopy(){return rgb.clone();}
    FlightEffects.Color pixel(int x,int y) {
      if(x<0||y<0||x>=width||y>=height)throw new IllegalArgumentException("pixel");
      int i=(y*width+x)*3;
      return new FlightEffects.Color(rgb[i],rgb[i+1],rgb[i+2]);
    }
    int pixelCount(){return width*height;}
  }

  static final class Frame {
    final long timeUs;
    final FlightEffects.Point eye;
    final Settings settings;
    final List<Light> lights;
    private Frame(long timeUs,FlightEffects.Point eye,Settings settings,List<Light> lights) {
      this.timeUs=timeUs;this.eye=eye;this.settings=settings;
      this.lights=Collections.unmodifiableList(lights);
    }

    /** Same analytic water highlight used to build the optional reference grid.
     * In OFF mode (or no lit sources), returns zero additive light.
     */
    FlightEffects.Color sample(double dx,double dy,double dz) {
      double[] rgb=new double[3];
      sampleLinear(new Ray(dx,dy,dz),rgb);
      return FlightEffects.toneMap(rgb[0],rgb[1],rgb[2],1);
    }

    private void sampleLinear(Ray d,double[] rgb) {
      rgb[0]=rgb[1]=rgb[2]=0;
      if(lights.isEmpty()||eye.up<=0||d.z>=-.012)return;
      double down=-d.z;
      // Anchored by a virtual water intersection, never by screen-pixel noise.
      double hit=eye.up/down,x=eye.east+d.x*hit,y=eye.north+d.y*hit;
      // Pure decorative wave phase. Integral multiples give a closed periodic phase,
      // bounded even when a long synthetic scene clock runs for hours.
      double phase=2*Math.PI*((timeUs%24_000_000L)/24_000_000.0);
      double ripple=Math.sin(x*.14+y*.07+phase*7)
          +.5*Math.sin(x*.04-y*.21-phase*11);
      double glint=.18+.82*FlightEffects.smooth(-.75,1.05,ripple);
      double horizon=FlightEffects.smooth(.012,.12,down);
      double red=0,green=0,blue=0;
      for(Light light:lights){
        // A soft, elongated reflected glow, not an exact mirror of individual sparks.
        double ex=d.x-light.dx+.022*ripple,ey=d.y-light.dy+.013*ripple,
            ez=(d.z-light.dz)/1.55;
        double q=(ex*ex+ey*ey+ez*ez)/(light.spread*light.spread);
        double lobe=1/(1+q*q);
        double f=lobe*glint*horizon;
        red+=light.tint.r*f;green+=light.tint.g*f;blue+=light.tint.b*f;
      }
      // The light tint already includes frame exposure; callers limit the combined
      // additive highlights with unit gain so exposure is not applied twice.
      rgb[0]=red;rgb[1]=green;rgb[2]=blue;
    }

    /** Bounded low-resolution CPU reference layer; APPROX/OFF need no texture.
     * An integrator can update only at FlightQuality's suggested cadence, and
     * render the uniform-only approximation on low-quality devices.
     */
    Grid renderGrid(View view) {
      if(view==null)throw new IllegalArgumentException("view");
      if(settings.mode!=Mode.GRID)return null;
      int edge=settings.maxGridEdge,w,h;
      double aspect=view.fy/view.fx;
      if(aspect>=1){w=edge;h=Math.max(1,(int)Math.round(edge/aspect));}
      else{h=edge;w=Math.max(1,(int)Math.round(edge*aspect));}
      if(w*h>settings.maxPixels){
        double factor=Math.sqrt(settings.maxPixels/(double)(w*h));
        w=Math.max(1,(int)Math.floor(w*factor));h=Math.max(1,(int)Math.floor(h*factor));
      }
      while(w*h>settings.maxPixels){if(w>=h&&w>1)w--;else if(h>1)h--;else break;}
      if(w<1||h<1||w*h>settings.maxPixels||w*h>MAX_GRID_PIXELS||w>MAX_GRID_EDGE||h>MAX_GRID_EDGE)
        throw new AssertionError("reflection grid budget");
      float[] rgb=new float[w*h*3];
      if(!lights.isEmpty()){
        double[] linear=new double[3];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
          double sx=2*(x+.5)/w-1,sy=1-2*(y+.5)/h;
          sampleLinear(view.ray(sx,sy),linear);
          double peak=Math.max(linear[0],Math.max(linear[1],linear[2]));
          double gain=FlightEffects.toneScale(peak,1);
          int i=(y*w+x)*3;
          rgb[i]=(float)FlightEffects.clamp(linear[0]*gain);
          rgb[i+1]=(float)FlightEffects.clamp(linear[1]*gain);
          rgb[i+2]=(float)FlightEffects.clamp(linear[2]*gain);
        }
      }
      return new Grid(w,h,rgb);
    }
  }

  /** Picks at most four useful virtual reflected centers in deterministic
   * order based on brightness and mirror-distance, independent of source list
   * order. No source/cue world data or clock is changed.
   */
  static Frame sample(FlightEffects.Frame effects,Settings settings) {
    if(effects==null||settings==null)throw new IllegalArgumentException("reflection frame");
    ArrayList<Light> candidates=new ArrayList<>();
    if(settings.mode!=Mode.OFF&&settings.maxLights>0&&effects.eye.up>0) {
      for(FlightEffects.Light source:effects.lights){
        FlightEffects.Source s=source.source;
        if(source.emission<=0)continue;
        // Mirrored fictional absolute center across water plane: (x,y,-z).
        double x=s.center.east-effects.eye.east,y=s.center.north-effects.eye.north,
            z=-s.center.up-effects.eye.up;
        double distance=Math.hypot(Math.hypot(x,y),z);
        double weight=.46*source.emission*effects.exposureGain/(1+distance/900);
        if(weight<=0)continue;
        double spread=Math.max(.045,Math.min(.52,Math.atan2(s.radius,Math.max(1,distance))));
        FlightEffects.Color tint=new FlightEffects.Color(((s.rgb>>>16)&255)/255.0*weight,
            ((s.rgb>>>8)&255)/255.0*weight,(s.rgb&255)/255.0*weight);
        candidates.add(new Light(s.id,new Ray(x,y,z),spread,weight,tint));
      }
      Collections.sort(candidates,new Comparator<Light>(){
        @Override public int compare(Light a,Light b){
          int priority=Double.compare(b.weight,a.weight);
          return priority!=0?priority:a.sourceId.compareTo(b.sourceId);
        }
      });
      if(candidates.size()>settings.maxLights)
        candidates.subList(settings.maxLights,candidates.size()).clear();
    }
    return new Frame(effects.timeUs,effects.eye,settings,candidates);
  }
  private FlightReflection(){}
}
