package cn.sky.bloom;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/** Host JVM geometry contract validation; not evidence of actual GLES rendering. */
final class FlightLandmarkMeshCheck {
  static int checks;
  static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
  static void reject(Runnable f,String m){
    checks++;
    try{f.run();}catch(IllegalArgumentException|UnsupportedOperationException expected){return;}
    throw new AssertionError(m);
  }
  static boolean close(double a,double b,double rel){return Math.abs(a-b)<=rel*Math.max(1,Math.abs(b));}

  static double verifyTriangles(FlightLandmarkMesh.Mesh mesh){
    float[] xyz=mesh.copyLocalPositions(),glow=mesh.copyTriangleEmissive();
    int[] rgb=mesh.copyTriangleRgb();
    check(xyz.length==mesh.vertexCount()*3&&xyz.length==rgb.length*9&&glow.length==rgb.length,
        "triangle/material cardinality "+mesh.id);
    double area=0;
    double[] ext={mesh.halfExtents.east,mesh.halfExtents.north,mesh.halfExtents.up};
    for(int i=0;i<rgb.length;i++){
      int off=i*9;
      check((rgb[i]&0xff000000)==0&&Float.isFinite(glow[i])&&glow[i]>=0&&glow[i]<=1,"valid color/emission");
      for(int j=0;j<9;j++)check(Float.isFinite(xyz[off+j])&&Math.abs(xyz[off+j])<=(float)ext[j%3],"bounded local vertex "+mesh.id);
      double ux=xyz[off+3]-(double)xyz[off],uy=xyz[off+4]-(double)xyz[off+1],uz=xyz[off+5]-(double)xyz[off+2];
      double vx=xyz[off+6]-(double)xyz[off],vy=xyz[off+7]-(double)xyz[off+1],vz=xyz[off+8]-(double)xyz[off+2];
      double nx=uy*vz-uz*vy,ny=uz*vx-ux*vz,nz=ux*vy-uy*vx;
      double norm=Math.sqrt(nx*nx+ny*ny+nz*nz);
      check(Double.isFinite(norm)&&norm>1e-8,"non-degenerate triangle "+mesh.id);
      area+=norm/2;
      if(mesh.backgroundSurface)check(nx==0&&ny==0&&nz>0,"one upward water surface");
      else{
        double px=(xyz[off]+(double)xyz[off+3]+xyz[off+6])/3;
        double py=(xyz[off+1]+(double)xyz[off+4]+xyz[off+7])/3;
        double pz=(xyz[off+2]+(double)xyz[off+5]+xyz[off+8])/3;
        check(nx*px+ny*py+nz*pz>0,"outward triangle "+mesh.id);
      }
    }
    double x=(float)ext[0],y=(float)ext[1],z=(float)ext[2];
    if(mesh.backgroundSurface)check(rgb.length==2&&close(area,4*x*y,1e-6),"single water plane coverage");
    else if(mesh.kind!=FlightWorld.Kind.PLATFORM)
      check(close(area,8*(x*y+x*z+y*z),3e-6),"facade coverage without stacked faces "+mesh.id);
    if(mesh.kind==FlightWorld.Kind.LIGHT){
      for(float e:glow)check(e>0,"existing light remains emissive");
    }
    return area;
  }

  static void sameMesh(FlightLandmarkMesh.Mesh a,FlightLandmarkMesh.Mesh b){
    check(a.id.equals(b.id)&&a.kind==b.kind&&a.anchor.equals(b.anchor)
        &&a.halfExtents.equals(b.halfExtents)&&a.heading==b.heading&&a.backgroundSurface==b.backgroundSurface,
        "same mesh identity");
    check(a.localBounds.min.equals(b.localBounds.min)&&a.localBounds.max.equals(b.localBounds.max),"bounds repeat");
    check(Arrays.equals(a.copyLocalPositions(),b.copyLocalPositions()),"positions repeat");
    check(Arrays.equals(a.copyTriangleRgb(),b.copyTriangleRgb()),"color repeat");
    check(Arrays.equals(a.copyTriangleEmissive(),b.copyTriangleEmissive()),"emissive repeat");
  }

  static void verifyScene(FlightWorld.Scene scene,FlightLandmarkMesh.SceneMesh part){
    check(part.seed==scene.seed&&part.meshes.size()==scene.landmarks.size(),"no omitted decoration");
    int sum=0,water=0,litDecor=0;
    Set<String> ids=new HashSet<>();
    EnumSet<FlightWorld.Kind> kinds=EnumSet.noneOf(FlightWorld.Kind.class);
    for(int i=0;i<part.meshes.size();i++){
      FlightLandmarkMesh.Mesh m=part.meshes.get(i);
      FlightWorld.Landmark l=scene.landmarks.get(i);
      check(ids.add(m.id)&&part.mesh(m.id)==m&&m.id.equals(l.id),"world order and ID");
      kinds.add(m.kind);
      check(m.kind==l.kind&&m.anchor==l.center&&m.halfExtents==l.halfExtents&&m.heading==l.heading,
          "uses actual world data, no second anchor");
      FlightWorld.Vec3 lo=m.localBounds.min,hi=m.localBounds.max;
      check(lo.east==-(float)l.halfExtents.east&&lo.north==-(float)l.halfExtents.north&&lo.up==-(float)l.halfExtents.up,
          "exact local minimum");
      check(hi.east==(float)l.halfExtents.east&&hi.north==(float)l.halfExtents.north&&hi.up==(float)l.halfExtents.up,
          "exact local maximum");
      check(m.backgroundSurface==(l.kind==FlightWorld.Kind.SEA),"surface classification");
      if(m.backgroundSurface)water++;
      if(m.kind==FlightWorld.Kind.BUILDING)
        for(float e:m.copyTriangleEmissive())if(e>0)litDecor++;
      verifyTriangles(m);sum+=m.triangleCount();
    }
    check(water==1&&kinds.equals(EnumSet.allOf(FlightWorld.Kind.class)),"all actual kinds");
    check(sum==part.triangleCount&&sum<=FlightLandmarkMesh.MAX_TRIANGLES,"bounded scene sum");
    check(part.mesh("unknown")==null,"missing ID lookup");
    if(part.detail==FlightLandmarkMesh.Detail.LOW)check(litDecor==0,"low plain facade");
    else check(litDecor>0,"window colors have bounded visual emission");
  }

  static void identityAndBudgets(){
    FlightWorld.Scene world=new FlightWorld.Scene(2027L);
    FlightLandmarkMesh.SceneMesh low=FlightLandmarkMesh.build(world,FlightLandmarkMesh.Detail.LOW);
    FlightLandmarkMesh.SceneMesh med=FlightLandmarkMesh.build(world,FlightLandmarkMesh.Detail.MEDIUM);
    FlightLandmarkMesh.SceneMesh high=FlightLandmarkMesh.build(world,FlightLandmarkMesh.Detail.HIGH);
    verifyScene(world,low);verifyScene(world,med);verifyScene(world,high);
    check(low.triangleCount<med.triangleCount&&med.triangleCount<high.triangleCount,"strict tier cost ordering");
    FlightLandmarkMesh.SceneMesh repeat=FlightLandmarkMesh.build(new FlightWorld.Scene(2027L),FlightLandmarkMesh.Detail.HIGH);
    for(int i=0;i<high.meshes.size();i++){
      FlightLandmarkMesh.Mesh h=high.meshes.get(i),l=low.meshes.get(i),m=med.meshes.get(i);
      sameMesh(h,repeat.meshes.get(i));
      check(l.id.equals(m.id)&&l.id.equals(h.id)&&l.anchor.equals(m.anchor)&&l.anchor.equals(h.anchor),"tier preserves ID/anchor");
      check(l.localBounds.min.equals(h.localBounds.min)&&l.localBounds.max.equals(h.localBounds.max)
          &&m.localBounds.min.equals(h.localBounds.min)&&m.localBounds.max.equals(h.localBounds.max),"tier preserves envelope");
      check(close(verifyTriangles(l),verifyTriangles(h),4e-6)&&close(verifyTriangles(m),verifyTriangles(h),4e-6),
          "tier preserves exterior surface area");
    }
    for(int threshold:new int[]{low.triangleCount,med.triangleCount,high.triangleCount}){
      FlightLandmarkMesh.SceneMesh fit=FlightLandmarkMesh.build(world,FlightLandmarkMesh.Detail.HIGH,threshold);
      check(fit.triangleCount==threshold&&fit.detail==(threshold==low.triangleCount?FlightLandmarkMesh.Detail.LOW:
          threshold==med.triangleCount?FlightLandmarkMesh.Detail.MEDIUM:FlightLandmarkMesh.Detail.HIGH),"exact tier budget");
    }
    FlightLandmarkMesh.SceneMesh underHigh=FlightLandmarkMesh.build(world,FlightLandmarkMesh.Detail.HIGH,high.triangleCount-1);
    FlightLandmarkMesh.SceneMesh underMed=FlightLandmarkMesh.build(world,FlightLandmarkMesh.Detail.HIGH,med.triangleCount-1);
    check(underHigh.detail==FlightLandmarkMesh.Detail.MEDIUM&&underMed.detail==FlightLandmarkMesh.Detail.LOW,
        "deterministic tier fallback no missing IDs");
    check(underHigh.meshes.size()==high.meshes.size()&&underMed.meshes.size()==high.meshes.size(),"budget preserves landmarks");
    check(FlightLandmarkMesh.build(world,FlightLandmarkMesh.Detail.LOW,high.triangleCount).detail==FlightLandmarkMesh.Detail.LOW,
        "budget never increases user-selected tier");
    reject(()->FlightLandmarkMesh.build(world,FlightLandmarkMesh.Detail.HIGH,low.triangleCount-1),"reject too-low budget");
    reject(()->FlightLandmarkMesh.build(world,FlightLandmarkMesh.Detail.HIGH,FlightLandmarkMesh.MAX_TRIANGLES+1),"reject hard cap");
    reject(()->FlightLandmarkMesh.build(world,FlightLandmarkMesh.Detail.LOW,0),"reject zero budget");
    reject(()->FlightLandmarkMesh.build(world,FlightLandmarkMesh.Detail.LOW,-1),"reject negative budget");
    reject(()->FlightLandmarkMesh.build(null,FlightLandmarkMesh.Detail.LOW),"reject missing scene");
    reject(()->FlightLandmarkMesh.build(world,null),"reject missing quality");
    System.out.println("LANDMARK_MESH_COUNTS "+low.triangleCount+"/"+med.triangleCount+"/"+high.triangleCount
        +" triangles, "+high.meshes.size()+" stable IDs");
  }

  static void immutableAndViewIndependent(){
    FlightWorld.Scene world=new FlightWorld.Scene(77);
    FlightLandmarkMesh.SceneMesh scene=FlightLandmarkMesh.build(world,FlightLandmarkMesh.Detail.HIGH);
    FlightLandmarkMesh.SceneMesh original=FlightLandmarkMesh.build(new FlightWorld.Scene(77),FlightLandmarkMesh.Detail.HIGH);
    reject(()->scene.meshes.clear(),"immutable scene list");
    FlightWorld.Vec3[] views={FlightWorld.START_EYE,new FlightWorld.Vec3(-400,-25,40),new FlightWorld.Vec3(110,480,210),
        new FlightWorld.Vec3(850,950,90),FlightWorld.START_EYE};
    for(FlightLandmarkMesh.Mesh mesh:scene.meshes){
      float[] xyz=mesh.copyLocalPositions(),e=mesh.copyTriangleEmissive();int[] rgb=mesh.copyTriangleRgb();
      xyz[0]=999999;e[0]=Float.NaN;rgb[0]=-1;
      sameMesh(mesh,original.mesh(mesh.id));
      for(FlightWorld.Vec3 eye:views){
        // Only the existing world relative transform changes between synthetic views.
        FlightWorld.Vec3 relative=FlightWorld.relative(mesh.anchor,eye);
        check(relative.equals(world.landmark(mesh.id).relativeTo(eye)),"relative adapter uses world anchor");
        sameMesh(mesh,original.mesh(mesh.id));
      }
    }
    FlightWorld.Scene varied=new FlightWorld.Scene(78);
    FlightLandmarkMesh.SceneMesh variedMesh=FlightLandmarkMesh.build(varied,FlightLandmarkMesh.Detail.HIGH);
    boolean difference=false;
    for(FlightLandmarkMesh.Mesh a:scene.meshes){
      FlightLandmarkMesh.Mesh b=variedMesh.mesh(a.id);
      check(b!=null&&b.kind==a.kind,"seed preserves identities");
      if(a.kind!=FlightWorld.Kind.BUILDING)check(a.anchor.equals(b.anchor),"seed preserves fixed anchors");
      if(!Arrays.equals(a.copyTriangleRgb(),b.copyTriangleRgb()))difference=true;
    }
    check(difference,"seed influences decoration palette");
  }

  static void seedBoundaries(){
    long[] seeds={0,1,-1,Long.MIN_VALUE,Long.MAX_VALUE,0x6d7a9b3cL};
    for(long seed:seeds){
      FlightWorld.Scene s=new FlightWorld.Scene(seed);
      FlightLandmarkMesh.SceneMesh m=FlightLandmarkMesh.build(s,FlightLandmarkMesh.Detail.HIGH);
      verifyScene(s,m);
      FlightLandmarkMesh.SceneMesh r=FlightLandmarkMesh.build(new FlightWorld.Scene(seed),FlightLandmarkMesh.Detail.HIGH);
      for(FlightLandmarkMesh.Mesh part:m.meshes)sameMesh(part,r.mesh(part.id));
    }
  }

  public static void main(String[] args){
    identityAndBudgets();immutableAndViewIndependent();seedBoundaries();
    System.out.println("FlightLandmarkMesh pure checks passed: "+checks+" assertions; fixed world IDs, geometry, tiers, views, strict budgets, immutable materials.");
  }
}
