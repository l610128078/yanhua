package cn.sky.bloom;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;

/** Immutable bounded world-coordinate strokes from one real Flight draw. The camera consumer
 * has no reference to Flight, Show, audio, event cursors, recorder, or the producer's buffers. */
final class FlightProjectionFrame {
  private static final int CHUNK=256,STRIDE=10;
  static final int LIMIT=FlightArtBridge.MAX_RENDER_POINTS;
  static final class Builder {
    private final ArrayList<float[]> parts=new ArrayList<>();
    final float east,north,up,thickness,detail;
    private final int[] layers=new int[4];int group,layerStop=LIMIT;
    private int smokeN,smokeStop=4096;private final ArrayList<float[]> clouds=new ArrayList<>();
    int room(){return LIMIT-n;}int layerRoom(){return Math.max(0,Math.min(layerStop,LIMIT)-n);}
    void partition(int g,int quota){group=g;layerStop=n+Math.min(room(),Math.max(0,quota));}
    void smokeBudget(FlightQuality.Budget b){smokeStop=smokeN+b.smokePuffs(4096-smokeN);}
    void cloud(float x,float y,float z,float size,int rgb,float opacity,float phase){
      if(sealed)throw new IllegalStateException("sealed");
      if(smokeN>=smokeStop||opacity<.003f)return;
      if(smokeN%CHUNK==0)clouds.add(new float[7*CHUNK]);
      float[] a=clouds.get(smokeN/CHUNK);int i=(smokeN++%CHUNK)*7;
      a[i]=x+east;a[i+1]=y+north;a[i+2]=z+up;a[i+3]=size;a[i+4]=rgb;a[i+5]=opacity;a[i+6]=phase;
    }
    private int n;private boolean sealed;
    Builder(Flight f){east=f.east;north=f.north;up=f.altitude;thickness=f.show.thickness;detail=f.show.zoomDetail;}
    void add(float x,float y,float z,float size,int rgb,float power,float haze,float dx,float dy,float dz){
      if(sealed)throw new IllegalStateException("sealed");
      if(n>=layerStop||n>=LIMIT||power<.007f||z+up<0)return;
      layers[group]++;if(n%CHUNK==0)parts.add(new float[STRIDE*CHUNK]);
      float[] a=parts.get(n/CHUNK);int i=STRIDE*(n++%CHUNK);
      a[i]=x+east;a[i+1]=y+north;a[i+2]=z+up;a[i+3]=haze>0?-size:size;
      a[i+4]=rgb;a[i+5]=power;a[i+6]=dx;a[i+7]=dy;a[i+8]=dz;a[i+9]=haze;
    }
    FlightProjectionFrame seal(FlightWorld.Snapshot scene,FlightCityTimeline.Frame city,List<FlightEffects.Source> lights){
      if(sealed)throw new IllegalStateException("sealed");
      sealed=true;return new FlightProjectionFrame(scene,city,parts.toArray(new float[0][]),n,thickness,detail,layers,smokeN,clouds.toArray(new float[0][]),lights);
    }
  }
  final List<FlightEffects.Source> lights;
  final FlightWorld.Snapshot scene;final FlightCityTimeline.Frame city;final int count;
  private final float[][] parts;private final float thickness,detail;private final int[] layers;final int smokeCount;private final float[][] clouds;
  int layerCount(int i){return layers[i];}
  private FlightProjectionFrame(FlightWorld.Snapshot scene,FlightCityTimeline.Frame city,float[][] parts,int count,float thickness,float detail,int[] layers,int smokeCount,float[][] clouds,List<FlightEffects.Source> lights){
    this.scene=scene;this.city=city;this.parts=parts;this.count=count;this.thickness=thickness;this.detail=detail;this.layers=layers.clone();this.smokeCount=smokeCount;this.clouds=clouds;this.lights=Collections.unmodifiableList(lights);
  }
  long worldHash(){
    long v=1;for(int i=0;i<count;i++)for(int j=0;j<STRIDE;j++)v=31*v+Float.floatToIntBits(parts[i/CHUNK][i%CHUNK*STRIDE+j]);
    for(int i=0;i<smokeCount;i++)for(int j=0;j<7;j++)v=31*v+Float.floatToIntBits(clouds[i/CHUNK][i%CHUNK*7+j]);return v;
  }
  private static double focal(FlightObserverView.Pose camera,double aspect){
    double fx=camera.viewScale/Math.max(1,aspect),fy=fx*aspect;
    if(!Double.isFinite(fx)||!Double.isFinite(fy)||fx<Float.MIN_NORMAL||fy<Float.MIN_NORMAL)
      throw new IllegalArgumentException("unrepresentable projection scale");
    return fx;
  }
  int projectSmoke(FlightObserverView.Pose p,int w,int h,int limit,FloatBuffer dest){
    if(p==null||dest==null||w<1||h<1||limit<0)throw new IllegalArgumentException("smoke projection");
    double aspect=(double)w/h,fx=focal(p,aspect),fy=fx*aspect;
    float[] m=Show.upright(p.yaw,p.pitch);double cr=Math.cos(p.roll),sr=Math.sin(p.roll);
    for(int j=0;j<9;j+=3){float r=m[j],u=m[j+1];m[j]=(float)(cr*r+sr*u);m[j+1]=(float)(cr*u-sr*r);}
    dest.clear();int cap=Math.min(Math.min(limit,dest.remaining()/8),smokeCount);
    for(int q=0;q<cap;q++){
      int j=(int)((long)q*smokeCount/cap),i=(j%CHUNK)*7;float[] a=clouds[j/CHUNK];
      double x=a[i]-p.east,y=a[i+1]-p.north,z=a[i+2]-p.up,depth=-(m[2]*x+m[5]*y+m[8]*z);if(depth<5)continue;
      double sx=fx*(m[0]*x+m[3]*y+m[6]*z)/depth,sy=fy*(m[1]*x+m[4]*y+m[7]*z)/depth,r=Math.min(.9,a[i+3]*fx/depth);
      if(Math.abs(sx)>1+r||Math.abs(sy)>1+r)continue;float opacity=a[i+5];
      if(z<0&&m[8]>0)opacity*=Math.max(0,Math.min(1,(m[7]+sy/fy*m[8])*16));if(opacity<.003f)continue;
      int c=(int)a[i+4];dest.put((float)sx).put((float)sy).put((float)r).put(((c>>16)&255)/255f).put(((c>>8)&255)/255f).put((c&255)/255f).put(opacity).put(a[i+6]);
    }
    int visible=dest.position()/8;dest.flip();return visible;
  }
  /** Caller owns its own destination; independent main/inset projections share only this packet. */
  int project(FlightObserverView.Pose camera,int width,int height,int limit,FloatBuffer dest){
    if(camera==null||dest==null||width<=0||height<=0||limit<0)throw new IllegalArgumentException("projection");
    dest.clear();int cap=Math.min(Math.min(limit,dest.remaining()/8),count);
    if(cap==0){dest.flip();return 0;}
    double aspect=(double)width/height,fx=focal(camera,aspect),fy=fx*aspect;
    float[] m=Show.upright(camera.yaw,camera.pitch);double cr=Math.cos(camera.roll),sr=Math.sin(camera.roll);
    for(int k=0;k<9;k+=3){float right=m[k],up=m[k+1];m[k]=(float)(cr*right+sr*up);m[k+1]=(float)(cr*up-sr*right);}
    for(int sample=0;sample<cap;sample++){
      int keep=Math.min(cap,layers[0]);
      int idx=sample<keep?(int)((long)sample*layers[0]/keep):layers[0]+(int)((long)(sample-keep)*(count-layers[0])/(cap-keep)),i=(idx%CHUNK)*STRIDE;float[] a=parts[idx/CHUNK];
      double x=a[i]-camera.east,y=a[i+1]-camera.north,z=a[i+2]-camera.up;
      double depth=-(m[2]*x+m[5]*y+m[8]*z);if(depth<5)continue;
      float size=Math.abs(a[i+3]),v=a[i+5];if(a[i+9]==0){size*=thickness*(1-.22f*detail);v*=1+.19f*detail;}
      double px=fx*(m[0]*x+m[3]*y+m[6]*z)/depth,py=fy*(m[1]*x+m[4]*y+m[7]*z)/depth,r=size*Math.abs(fx)/depth;
      if(Math.abs(px)>1+r||Math.abs(py)>1+r)continue;
      v*=Math.min(1,(depth-5)/15);
      if(z<0&&m[8]>0)v*=Math.max(0,Math.min(1,(m[7]+py/fy*m[8])*16));
      if(v<.007f)continue;
      float f=v/255;int c=(int)a[i+4];dest.put((float)px).put((float)py).put((float)(a[i+3]<0?-r:r))
        .put(f*((c>>16)&255)).put(f*((c>>8)&255)).put(f*(c&255));
      float dx=a[i+6],dy=a[i+7],dz=a[i+8];
      if((dx==0&&dy==0&&dz==0)||size<=0){dest.put(0).put(0);continue;}
      double dd=m[2]*dx+m[5]*dy+m[8]*dz,sx=(m[0]*dx+m[3]*dy+m[6]*dz+px/fx*dd)/size,sy=-(m[1]*dx+m[4]*dy+m[7]*dz+py/fy*dd)/size;
      double scale=Math.min(1,3/Math.max(1e-6,Math.hypot(sx,sy)));dest.put((float)(sx*scale)).put((float)(sy*scale));
    }
    int visible=dest.position()/8;dest.flip();return visible;
  }
}
