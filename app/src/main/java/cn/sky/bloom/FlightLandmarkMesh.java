package cn.sky.bloom;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable, original decorative mesh data for the fictional harbor display.
 * Uses FlightWorld identity, anchor, extents and coordinate convention directly.
 * Vertices are local east/north/up offsets, never camera-relative positions.
 * No camera, time, location, communication or equipment access.
 * Build/cache at scene or quality changes; never build per draw.
 */
final class FlightLandmarkMesh {
  private FlightLandmarkMesh() {}
  static final int MAX_TRIANGLES=12_000;
  enum Detail { LOW, MEDIUM, HIGH }

  static final class Bounds {
    final FlightWorld.Vec3 min,max;
    private Bounds(FlightWorld.Vec3 min,FlightWorld.Vec3 max){this.min=min;this.max=max;}
  }

  /**
   * Three consecutive vertices form one outward CCW triangle, with one packed
   * sRGB color and separate [0,1] emissive weight. SEA is an upward-only plane;
   * an existing background water pass must not redundantly draw it.
   */
  static final class Mesh {
    final String id;
    final FlightWorld.Kind kind;
    final FlightWorld.Vec3 anchor,halfExtents;
    final double heading; // untouched WORLD metadata; current scene headings are zero
    final Bounds localBounds;
    final boolean backgroundSurface;
    private final float[] xyz;
    private final int[] rgb;
    private final float[] emissive;

    private Mesh(FlightWorld.Landmark l,Builder b){
      id=l.id;kind=l.kind;anchor=l.center;halfExtents=l.halfExtents;
      heading=l.heading;backgroundSurface=kind==FlightWorld.Kind.SEA;
      xyz=Arrays.copyOf(b.xyz,b.count*9);
      rgb=Arrays.copyOf(b.rgb,b.count);emissive=Arrays.copyOf(b.glow,b.count);
      if(rgb.length==0)throw new IllegalStateException("empty mesh");
      double[] min={Float.MAX_VALUE,Float.MAX_VALUE,Float.MAX_VALUE};
      double[] max={-Float.MAX_VALUE,-Float.MAX_VALUE,-Float.MAX_VALUE};
      for(int i=0;i<xyz.length;i++){
        int a=i%3;
        if(Float.isNaN(xyz[i])||Float.isInfinite(xyz[i]))
          throw new IllegalStateException("non-finite mesh");
        min[a]=Math.min(min[a],xyz[i]);max[a]=Math.max(max[a],xyz[i]);
      }
      localBounds=new Bounds(new FlightWorld.Vec3(min[0],min[1],min[2]),
          new FlightWorld.Vec3(max[0],max[1],max[2]));
      // Same entire envelope at every tier. Quantize the expected bounds once
      // to the same float precision used by the local positions.
      double[] extents={halfExtents.east,halfExtents.north,halfExtents.up};
      for(int a=0;a<3;a++){
        double expected=(float)extents[a];
        if(min[a]!=-expected||max[a]!=expected)
          throw new IllegalStateException("mesh envelope differs from world: "+id);
      }
    }
    int triangleCount(){return rgb.length;}
    int vertexCount(){return xyz.length/3;}
    // Renderer makes its own static buffers; no mutable array escapes the mesh.
    float[] copyLocalPositions(){return xyz.clone();}
    int[] copyTriangleRgb(){return rgb.clone();}
    float[] copyTriangleEmissive(){return emissive.clone();}
  }

  static final class SceneMesh {
    final long seed;
    final Detail detail;
    final List<Mesh> meshes;
    final int triangleCount;
    private final Map<String,Mesh> byId;
    private SceneMesh(long seed,Detail detail,List<Mesh> parts,int count){
      this.seed=seed;this.detail=detail;triangleCount=count;
      meshes=Collections.unmodifiableList(new ArrayList<>(parts));
      Map<String,Mesh> index=new LinkedHashMap<>();
      for(Mesh m:meshes)if(index.put(m.id,m)!=null)throw new IllegalStateException("duplicate identity");
      byId=Collections.unmodifiableMap(index);
    }
    Mesh mesh(String id){return byId.get(id);}
  }

  static SceneMesh build(FlightWorld.Scene scene,Detail detail){
    return build(scene,detail,MAX_TRIANGLES);
  }
  /**
   * Highest tier <= requested that fits the hard total triangle budget.
   * No landmarks silently omitted. Below full LOW, reject so caller can retain
   * its current mesh (rather than unexpectedly removing the shoreline).
   */
  static SceneMesh build(FlightWorld.Scene scene,Detail requested,int triangleBudget){
    if(scene==null||requested==null||triangleBudget<1||triangleBudget>MAX_TRIANGLES
        ||scene.landmarks.size()>FlightWorld.MAX_LANDMARKS)
      throw new IllegalArgumentException("invalid mesh request");
    for(int tier=requested.ordinal();tier>=0;tier--){
      Detail d=Detail.values()[tier];
      ArrayList<Mesh> parts=new ArrayList<>();
      int total=0;boolean fit=true;
      for(FlightWorld.Landmark l:scene.landmarks){
        Mesh m=make(l,scene.seed,d);total+=m.triangleCount();
        if(total>triangleBudget){fit=false;break;}
        parts.add(m);
      }
      if(fit)return new SceneMesh(scene.seed,d,parts,total);
    }
    throw new IllegalArgumentException("mesh budget below full low detail scene");
  }

  private static Mesh make(FlightWorld.Landmark l,long seed,Detail d){
    if(l==null||l.id==null||l.kind==null||l.center==null||l.halfExtents==null
        ||l.halfExtents.east<=0||l.halfExtents.north<=0||l.halfExtents.up<0
        ||(l.kind==FlightWorld.Kind.SEA?l.halfExtents.up!=0:l.halfExtents.up==0)
        ||l.halfExtents.east>FlightWorld.MAX_COORD||l.halfExtents.north>FlightWorld.MAX_COORD
        ||l.halfExtents.up>FlightWorld.MAX_COORD||!FlightWorld.finite(l.heading)
        ||!FlightWorld.finite(l.emissive)||l.emissive<0||l.emissive>1||(l.rgb&0xff000000)!=0)
      throw new IllegalArgumentException("invalid world landmark");
    Builder b=new Builder();
    double x=l.halfExtents.east,y=l.halfExtents.north,z=l.halfExtents.up;
    if(l.kind==FlightWorld.Kind.SEA){
      face(b,new Face(p(-x,-y,0),p(2*x,0,0),p(0,2*y,0)),l.rgb,(float)l.emissive);
    }else if(l.kind==FlightWorld.Kind.PLATFORM){
      platform(b,x,y,z,l.rgb,(float)l.emissive,d);
    }else box(b,l,seed,d,x,y,z);
    return new Mesh(l,b);
  }
  private static double[] p(double x,double y,double z){return new double[]{x,y,z};}
  private static final class Face {
    final double[] origin,u,v;
    Face(double[] origin,double[] u,double[] v){this.origin=origin;this.u=u;this.v=v;}
    double[] at(double a,double b){
      return p(origin[0]+a*u[0]+b*v[0],origin[1]+a*u[1]+b*v[1],origin[2]+a*u[2]+b*v[2]);
    }
  }
  private static void rect(Builder b,Face f,double u0,double v0,double u1,double v1,int color,float e){
    b.quad(f.at(u0,v0),f.at(u1,v0),f.at(u1,v1),f.at(u0,v1),color,e);
  }
  private static void face(Builder b,Face f,int color,float e){rect(b,f,0,0,1,1,color,e);}

  private static void box(Builder b,FlightWorld.Landmark l,long seed,Detail d,double x,double y,double z){
    // Facades wind outward; each v axis points up.
    Face[] sides={
      new Face(p(-x,-y,-z),p(2*x,0,0),p(0,0,2*z)),
      new Face(p(x,-y,-z),p(0,2*y,0),p(0,0,2*z)),
      new Face(p(x,y,-z),p(-2*x,0,0),p(0,0,2*z)),
      new Face(p(-x,y,-z),p(0,-2*y,0),p(0,0,2*z))
    };
    double[] tone={.82,.67,.92,.74};
    float glow=(float)l.emissive;
    for(int i=0;i<4;i++){
      int color=shade(l.rgb,tone[i]);
      if(l.kind==FlightWorld.Kind.BUILDING&&d!=Detail.LOW)
        windows(b,sides[i],color,seed,l.id,i,d);
      else if((l.kind==FlightWorld.Kind.BRIDGE_DECK||l.kind==FlightWorld.Kind.SHORE||
          l.kind==FlightWorld.Kind.BRIDGE_PYLON)&&d!=Detail.LOW)
        trim(b,sides[i],color,glow,d);
      else face(b,sides[i],color,glow);
    }
    Face top=new Face(p(-x,-y,z),p(2*x,0,0),p(0,2*y,0));
    if(l.kind==FlightWorld.Kind.BRIDGE_DECK&&d!=Detail.LOW){
      // Original stylized promenade with bright edges; no overlay polygons.
      double[] edge={0,.13,.22,.78,.87,1};
      for(int i=0;i<edge.length-1;i++)
        rect(b,top,0,edge[i],1,edge[i+1],shade(l.rgb,i%2==0?1.16:.77),0);
    }else if(l.kind==FlightWorld.Kind.SHORE&&d!=Detail.LOW){
      double t=l.center.east<0?.86:.14;
      rect(b,top,0,0,t,1,shade(l.rgb,l.center.east<0?1.02:1.34),0);
      rect(b,top,t,0,1,1,shade(l.rgb,l.center.east<0?1.34:1.02),0);
    }else face(b,top,shade(l.rgb,1.16),glow);
    face(b,new Face(p(-x,y,-z),p(2*x,0,0),p(0,-2*y,0)),shade(l.rgb,.54),glow);
  }
  private static void trim(Builder b,Face f,int color,float glow,Detail d){
    if(d==Detail.MEDIUM){
      rect(b,f,0,0,1,.8,color,glow);
      rect(b,f,0,.8,1,1,shade(color,1.28),glow);
    }else{
      rect(b,f,0,0,1,.16,shade(color,.67),glow);
      rect(b,f,0,.16,1,.83,color,glow);
      rect(b,f,0,.83,1,1,shade(color,1.28),glow);
    }
  }
  private static void windows(Builder b,Face f,int color,long seed,String id,int side,Detail d){
    // Subdivide the facade (no overlapping coplanar quads).
    int cols=d==Detail.HIGH?3:2,rows=d==Detail.HIGH?4:2;
    for(int v=0;v<rows;v++)for(int u=0;u<cols;u++){
      double u0=u/(double)cols,u1=(u+1)/(double)cols;
      double v0=v/(double)rows,v1=(v+1)/(double)rows;
      double a=u0+(u1-u0)*.27,c=u1-(u1-u0)*.27;
      double e=v0+(v1-v0)*.29,g=v1-(v1-v0)*.29;
      long key=mix(seed^id.hashCode()^((long)side<<36)^((long)cols<<32)^((long)v<<16)^u);
      boolean lit=(key&7)<3;
      int tint=lit?((key&8)==0?0x96734e:0x577a92):shade(color,.56);
      rect(b,f,u0,v0,a,v1,color,0);rect(b,f,c,v0,u1,v1,color,0);
      rect(b,f,a,v0,c,e,color,0);rect(b,f,a,g,c,v1,color,0);
      rect(b,f,a,e,c,g,tint,lit?.34f:0);
    }
  }
  /** Original abstract barge silhouette: clipped corners, dark base, flat display deck. */
  private static void platform(Builder b,double x,double y,double z,int rgb,float e,Detail d){
    double[][] ring={
      p(-.72*x,-y,z),p(.72*x,-y,z),p(x,-.68*y,z),p(x,.68*y,z),
      p(.72*x,y,z),p(-.72*x,y,z),p(-x,.68*y,z),p(-x,-.68*y,z)
    };
    double[][] base=new double[ring.length][],inner=new double[ring.length][];
    for(int i=0;i<ring.length;i++){
      double[] r=ring[i];base[i]=p(r[0]*.84,r[1]*.84,-z);inner[i]=p(r[0]*.72,r[1]*.72,z);
    }
    for(int i=0;i<ring.length;i++){
      int j=(i+1)%ring.length;
      b.quad(base[i],base[j],ring[j],ring[i],shade(rgb,i%2==0?.64:.83),e);
      b.triangle(p(0,0,-z),base[j],base[i],shade(rgb,.46),e);
      if(d==Detail.LOW)b.triangle(p(0,0,z),ring[i],ring[j],shade(rgb,1.15),e);
      else{
        b.quad(ring[i],ring[j],inner[j],inner[i],shade(rgb,d==Detail.HIGH?1.36:1.18),e);
        b.triangle(p(0,0,z),inner[i],inner[j],shade(rgb,.86),e);
      }
    }
  }
  private static long mix(long x){
    x=(x^(x>>>30))*0xbf58476d1ce4e5b9L;
    x=(x^(x>>>27))*0x94d049bb133111ebL;
    return x^(x>>>31);
  }
  private static int channel(int c,double factor){return Math.min(255,Math.max(0,(int)Math.round(c*factor)));}
  private static int shade(int rgb,double factor){
    return (channel((rgb>>>16)&255,factor)<<16)|(channel((rgb>>>8)&255,factor)<<8)|channel(rgb&255,factor);
  }
  private static final class Builder {
    float[] xyz=new float[32*9],glow=new float[32];
    int[] rgb=new int[32];int count;
    void triangle(double[] a,double[] b,double[] c,int color,float emissive){
      if(count>=MAX_TRIANGLES)throw new IllegalStateException("landmark triangle budget");
      if(count==rgb.length){
        int size=Math.min(MAX_TRIANGLES,rgb.length*2);
        xyz=Arrays.copyOf(xyz,size*9);rgb=Arrays.copyOf(rgb,size);glow=Arrays.copyOf(glow,size);
      }
      for(int i=0;i<3;i++){xyz[count*9+i]=(float)a[i];xyz[count*9+3+i]=(float)b[i];xyz[count*9+6+i]=(float)c[i];}
      rgb[count]=color;glow[count]=emissive;count++;
    }
    void quad(double[] a,double[] b,double[] c,double[] d,int rgb,float emissive){
      triangle(a,b,c,rgb,emissive);triangle(a,c,d,rgb,emissive);
    }
  }
}
