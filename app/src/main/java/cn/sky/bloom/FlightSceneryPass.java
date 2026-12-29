package cn.sky.bloom;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import static android.opengl.GLES20.*;

/** P1 decorative pass. GL-thread/context owned. The caller has already advanced and rendered
 * the ONE Flight into its existing Show point buffers. This class reads that instant; no step,
 * draw of the original particles, random consumption, sound, View, storage or hardware input.
 * No depth attachment or framebuffer swap is required (the recording target may be color-only). */
final class FlightSceneryPass {
  private static final int STRIDE=6, MAX_MARKS=220;
  private static final String SKY_V =
      "attribute vec2 corner; uniform vec3 rightDir,upDir,front; varying mediump vec3 ray;"
      +"void main(){ ray=front+corner.x*rightDir+corner.y*upDir; gl_Position=vec4(corner,0.,1.); }";
  private static final String SKY_F =
      "precision highp float; varying mediump vec3 ray; uniform vec3 eye;"
      +"uniform float t,phase; uniform int mode,lightCount; uniform vec4 lamp[4]; uniform vec3 tint[4];"
      +"uniform sampler2D grid; uniform vec3 gr,gu,gf;"
      +"void main(){vec3 d=normalize(ray);float edge=exp(-abs(d.z)*9.);"
      +"vec3 sky=vec3(.012,.021,.064)+vec3(.065,.087,.134)*edge;"
      +"if(d.z<0.){vec2 p=eye.xy+d.xy*eye.z/max(.012,-d.z);"
      +"float r=sin(p.y*1.6+sin(p.x*.36+t)+t*2.1)+.5*sin(dot(p,vec2(.42,3.7))-t*2.6);"
      +"sky=vec3(.008,.026,.059)+vec3(.032,.074,.12)*(edge+.24*smoothstep(-.8,1.4,r));"
      +"if(d.z<-.012&&mode==1){float rip=sin(p.x*.14+p.y*.07+phase*7.)+.5*sin(p.x*.04-p.y*.21-phase*11.);"
      +"float g=(.18+.82*smoothstep(-.75,1.05,rip))*smoothstep(.012,.12,-d.z);vec3 sum=vec3(0.);"
      +"for(int i=0;i<4;i++){if(i<lightCount){vec3 delta=(d-lamp[i].xyz+vec3(.022*rip,.013*rip,0.))*vec3(1.,1.,.64516);"
      +"float q=dot(delta,delta)/max(.00001,lamp[i].w*lamp[i].w);sum+=tint[i]*(g/(1.+q*q));}}"
      +"float pk=max(sum.r,max(sum.g,sum.b));if(pk>.72){float excess=pk-.72;sum*= (.72+.25*excess/(excess+.25))/pk;}sky+=sum;"
      +"}else if(d.z<-.012&&mode==2){float z=dot(d,gf);if(z>.001){"
      +"vec2 uv=.5+.5*vec2(dot(d,gr),-dot(d,gu))/z;if(all(greaterThanEqual(uv,vec2(0.)))&&all(lessThanEqual(uv,vec2(1.))))"
      +"sky+=texture2D(grid,uv).rgb;}}}gl_FragColor=vec4(sky,1.);}";
  private static final String MESH_V =
      "attribute vec3 pos,color;uniform vec3 eye,rightDir,upDir,front;uniform vec2 view;"
      +"varying mediump vec3 rgb;void main(){vec3 p=pos-eye;float z=dot(p,front);"
      +"gl_Position=vec4(dot(p,rightDir)*view.x,dot(p,upDir)*view.y,1.002*z-6.006,z);rgb=color;}";
  private static final String MESH_F =
      "precision mediump float;varying mediump vec3 rgb;void main(){gl_FragColor=vec4(rgb,1.);}";
  private static final String MARK_V =
      "attribute vec4 posSize;attribute vec4 rgba;uniform vec3 eye,rightDir,upDir,front;"
      +"uniform vec2 view;uniform float pixels,maxSize;varying mediump vec4 col;void main(){"
      +"vec3 p=posSize.xyz-eye;float z=dot(p,front);gl_Position=vec4(dot(p,rightDir)*view.x,"
      +"dot(p,upDir)*view.y,1.002*z-6.006,z);gl_PointSize=clamp(posSize.w*pixels/max(3.,z),1.25,maxSize);col=rgba;}";
  private static final String MARK_F =
      "precision mediump float;varying mediump vec4 col;uniform int haze;void main(){"
      +"vec2 d=gl_PointCoord*2.-1.;float rr=dot(d,d);if(rr>=1.)discard;"
      +"float w=1.-rr;float a=col.a*(haze==1?w*w:w*w*w);gl_FragColor=vec4(col.rgb*a,a);}";

  private static ByteBuffer bytes(int n){return ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder());}
  private static int u(int p,String key){return glGetUniformLocation(p,key);}
  private static int a(int p,String key){return glGetAttribLocation(p,key);}
  // All mutable caches in this pass belong to one GL view. No mutable Flight reaches
  // the second camera: it receives only one owner's captured sources and one real pose.
  private static final class Eye {
    float east,north,altitude,fx,fy,time;long timeUs;float[] m;
    void legacy(Flight f){east=f.east;north=f.north;altitude=f.altitude;fx=f.show.fx;fy=f.show.fy;m=f.show.m;time=f.time;timeUs=f.timeUs();}
    void projection(FlightProjectionFrame frame,FlightObserverView.Pose p,int w,int h){
      east=(float)p.east;north=(float)p.north;altitude=(float)p.up;timeUs=frame.scene.elapsedUs;time=timeUs/1000000f;
      double aspect=w/(double)h;fx=(float)(p.viewScale/Math.max(1,aspect));fy=(float)(fx*aspect);
      m=Show.upright(p.yaw,p.pitch);double cr=Math.cos(p.roll),sr=Math.sin(p.roll);
      for(int i=0;i<9;i+=3){float r=m[i],u=m[i+1];m[i]=(float)(r*cr+u*sr);m[i+1]=(float)(u*cr-r*sr);}
    }
  }
  private final Eye eyeView=new Eye();
  private static final class Camera {
    final int eye,right,up,front,view;
    Camera(int p){eye=u(p,"eye");right=u(p,"rightDir");up=u(p,"upDir");front=u(p,"front");view=u(p,"view");}
    void bind(Eye f){
      float[] m=f.m;
      glUniform3f(eye,f.east,f.north,f.altitude);
      glUniform3f(right,m[0],m[3],m[6]);glUniform3f(up,m[1],m[4],m[7]);
      glUniform3f(front,-m[2],-m[5],-m[8]);glUniform2f(view,f.fx,f.fy);
    }
  }
  private final FlightWorld.Scene scene;
  private final int sky,tri,mark,corner,skyEye,sr,su,sf,st,phase,sm,sl,lamps,tints,gridSampler,gr,gu,gf;
  private final int pos,color,posSize,rgba,pixels,maxSize,haze;
  private final Camera triCam,markCam;
  private final int[] tex=new int[1];
  private final FloatBuffer quad=bytes(32).asFloatBuffer();
  private final FloatBuffer marks=bytes(MAX_MARKS*8*4).asFloatBuffer();
  private final ByteBuffer texels=bytes(FlightReflection.MAX_GRID_PIXELS*4);
  private final ArrayList<FlightEffects.Source> sources=new ArrayList<>();
  private final float[] directions=new float[16],colors=new float[12],gridBasis=new float[9];
  private final LandBatch[] lod=new LandBatch[3];
  private final float maxPoint;
  private long frame,lastGridTime=-1;
  private int texW,texH,lastGridQ=-1,lastGridLimit=-1,gridW,gridH;
  private float gridFx,gridFy,gridEast,gridNorth,gridAlt;
  private boolean closed;
  int lastTriangles,lastGlints,lastEmbers,lastPuffs,lastReflectionLights,lastReflectionPixels,lastDetail;
  int lastLandmarks,reflectionUpdates;
  long lastTimeUs;
  float lastExposureGain=1;

  FlightSceneryPass(FlightWorld.Scene scene){
    if(scene==null)throw new IllegalArgumentException("missing virtual scene");
    this.scene=scene;quad.put(new float[]{-1,-1,1,-1,-1,1,1,1}).flip();
    int s=0,m=0,k=0;
    try{
      s=Lens.program(SKY_V,SKY_F);m=Lens.program(MESH_V,MESH_F);k=Lens.program(MARK_V,MARK_F);
      glGenTextures(1,tex,0);
      if(tex[0]==0)throw new IllegalStateException("reflection texture");
      glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,tex[0]);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
      texels.putInt(0).flip();
      glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,1,1,0,GL_RGBA,GL_UNSIGNED_BYTE,texels);
      glBindTexture(GL_TEXTURE_2D,0);
    }catch(RuntimeException ex){
      if(tex[0]!=0)glDeleteTextures(1,tex,0);if(k!=0)glDeleteProgram(k);
      if(m!=0)glDeleteProgram(m);if(s!=0)glDeleteProgram(s);throw ex;
    }
    sky=s;tri=m;mark=k;
    corner=a(sky,"corner");skyEye=u(sky,"eye");sr=u(sky,"rightDir");su=u(sky,"upDir");sf=u(sky,"front");
    st=u(sky,"t");phase=u(sky,"phase");sm=u(sky,"mode");sl=u(sky,"lightCount");
    lamps=u(sky,"lamp[0]");tints=u(sky,"tint[0]");gridSampler=u(sky,"grid");
    gr=u(sky,"gr");gu=u(sky,"gu");gf=u(sky,"gf");
    pos=a(tri,"pos");color=a(tri,"color");triCam=new Camera(tri);
    posSize=a(mark,"posSize");rgba=a(mark,"rgba");pixels=u(mark,"pixels");
    maxSize=u(mark,"maxSize");haze=u(mark,"haze");markCam=new Camera(mark);
    float[] limits=new float[2];glGetFloatv(GL_ALIASED_POINT_SIZE_RANGE,limits,0);maxPoint=Math.max(1,Math.min(80,limits[1]));
  }

  // Mesh geometry is static in world space. Buffer once per used tier, reorder only the compact
  // indices of bounded landmarks for painter's order (record FBO need not have depth storage).
  private static final class Part {
    final double x,y,z;final int layer;final String id;final short[] indices;
    double depth;
    Part(FlightLandmarkMesh.Mesh m,int start){
      x=m.anchor.east;y=m.anchor.north;z=m.anchor.up;id=m.id;layer=m.kind==FlightWorld.Kind.SHORE?0:1;
      indices=new short[m.vertexCount()];for(int i=0;i<indices.length;i++)indices[i]=(short)(start+i);
    }
  }
  private static final Comparator<Part> FAR_FIRST=(a,b)->{
    int l=Integer.compare(a.layer,b.layer);if(l!=0)return l;
    int z=Double.compare(b.depth,a.depth);return z!=0?z:a.id.compareTo(b.id);
  };
  private static final class LandBatch{
    final int[] vbo=new int[1]; final Part[] parts;final ShortBuffer order;
    final int tris; private boolean ordered;
    LandBatch(FlightLandmarkMesh.SceneMesh mesh){
      int vertices=0,partsN=0;
      for(FlightLandmarkMesh.Mesh part:mesh.meshes)if(!part.backgroundSurface){vertices+=part.vertexCount();partsN++;}
      if(vertices>65535||vertices>FlightLandmarkMesh.MAX_TRIANGLES*3)throw new IllegalArgumentException("mesh exceeds index budget");
      FloatBuffer data=bytes(vertices*STRIDE*4).asFloatBuffer();parts=new Part[partsN];int j=0;
      for(FlightLandmarkMesh.Mesh part:mesh.meshes){
        if(part.backgroundSurface)continue;
        parts[j++]=new Part(part,data.position()/STRIDE);
        float[] xyz=part.copyLocalPositions(),e=part.copyTriangleEmissive();int[] rgb=part.copyTriangleRgb();
        double c=Math.cos(part.heading),s=Math.sin(part.heading);
        for(int v=0;v<part.vertexCount();v++){
          int i=v*3,t=v/3;float lx=xyz[i],ly=xyz[i+1];
          data.put((float)(part.anchor.east+c*lx+s*ly)).put((float)(part.anchor.north-s*lx+c*ly)).put((float)(part.anchor.up+xyz[i+2]));
          int col=rgb[t];float lit=(.87f+.23f*e[t])/255f;
          data.put(((col>>16)&255)*lit).put(((col>>8)&255)*lit).put((col&255)*lit);
        }
      }
      data.flip();order=bytes(vertices*2).asShortBuffer();tris=vertices/3;
      glGenBuffers(1,vbo,0);if(vbo[0]==0)throw new IllegalStateException("landmark VBO");
      glBindBuffer(GL_ARRAY_BUFFER,vbo[0]);glBufferData(GL_ARRAY_BUFFER,data.remaining()*4,data,GL_STATIC_DRAW);
      glBindBuffer(GL_ARRAY_BUFFER,0);
    }
    void draw(Eye f,int p,int c){
      float[] m=f.m;
      boolean dirty=!ordered;
      for(int i=0;i<parts.length;i++){
        Part x=parts[i];x.depth=-(x.x-f.east)*m[2]-(x.y-f.north)*m[5]-(x.z-f.altitude)*m[8];
        if(i>0&&FAR_FIRST.compare(parts[i-1],x)>0)dirty=true;
      }
      if(dirty){
        Arrays.sort(parts,FAR_FIRST);order.clear();for(Part x:parts)order.put(x.indices);order.flip();ordered=true;
      }
      glBindBuffer(GL_ARRAY_BUFFER,vbo[0]);glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,0);
      glFrontFace(GL_CCW);glCullFace(GL_BACK);glEnable(GL_CULL_FACE);
      try{
        glEnableVertexAttribArray(p);glVertexAttribPointer(p,3,GL_FLOAT,false,STRIDE*4,0);
        glEnableVertexAttribArray(c);glVertexAttribPointer(c,3,GL_FLOAT,false,STRIDE*4,12);
        glDrawElements(GL_TRIANGLES,tris*3,GL_UNSIGNED_SHORT,order);
      }finally{
        glDisableVertexAttribArray(p);glDisableVertexAttribArray(c);glDisable(GL_CULL_FACE);glBindBuffer(GL_ARRAY_BUFFER,0);
      }
    }
    void release(){if(vbo[0]!=0){glDeleteBuffers(1,vbo,0);vbo[0]=0;}}
  }

  int draw(Flight f,int width,int height,FlightQuality.Budget budget,boolean reflectionEnabled){
    if(closed||f==null||f.scene!=scene||budget==null||width<=0||height<=0)throw new IllegalStateException("invalid scenery draw");
    eyeView.legacy(f);f.effectSources(sources);
    return drawEye(eyeView,width,height,budget,reflectionEnabled,sources);
  }
  int draw(FlightProjectionFrame packet,FlightObserverView.Pose pose,int width,int height,FlightQuality.Budget budget,boolean reflect){
    if(closed||packet.scene.scene!=scene||width<=0||height<=0)throw new IllegalStateException("invalid projected scenery");
    eyeView.projection(packet,pose,width,height);return drawEye(eyeView,width,height,budget,reflect,packet.lights);
  }
  private int drawEye(Eye f,int width,int height,FlightQuality.Budget budget,boolean reflectionEnabled,List<FlightEffects.Source> effects){
    int q=budget.preset;lastTimeUs=f.timeUs;
    FlightEffects.Limits std=FlightEffects.Limits.forQuality(q);
    FlightEffects.Limits limits=std.capped(budget.trailSamples(std.glints),budget.trailSamples(std.embers),budget.smokePuffs(std.puffs));
    FlightEffects.Frame fx=FlightEffects.sample(lastTimeUs,new FlightEffects.Point(f.east,f.north,f.altitude),effects,limits);
    lastExposureGain=(float)fx.exposureGain;
    FlightReflection.Mode mode=!reflectionEnabled?FlightReflection.Mode.OFF:FlightReflection.Mode.GRID;
    // Outside the reference grid projection domain, keep the real camera basis and use a direct
    // world-ray approximation. Never clamp the projection or dimensions of the main composition.
    double ratio=f.fy/(double)f.fx;
    if(reflectionEnabled&&(ratio<.25||ratio>4||f.fx<.05||f.fx>8||f.fy<.05||f.fy>8))
      mode=FlightReflection.Mode.APPROX;
    FlightReflection.Settings rs=FlightReflection.Settings.forQuality(q,mode);
    if(rs.mode==FlightReflection.Mode.GRID){
      int edge=budget.internalEdge(rs.maxGridEdge);
      rs=rs.capped(FlightReflection.MAX_LIGHTS,edge*edge);
    }
    FlightReflection.Frame refl=FlightReflection.sample(fx,rs);
    int detail=q;if(budget.stage>=3)detail=Math.max(0,detail-1);
    lastDetail=detail;
    if(lod[detail]==null)lod[detail]=new LandBatch(FlightLandmarkMesh.build(scene,
        detail==0?FlightLandmarkMesh.Detail.LOW:detail==1?FlightLandmarkMesh.Detail.MEDIUM:FlightLandmarkMesh.Detail.HIGH));
    glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);glDisable(GL_BLEND);
    try{
      drawSky(f,refl,budget);
      glUseProgram(tri);triCam.bind(f);lod[detail].draw(f,pos,color);
      lastTriangles=lod[detail].tris;lastLandmarks=lod[detail].parts.length;
      drawMarks(f,fx,budget,height);
      frame=(frame+1)&Long.MAX_VALUE;return lastLandmarks;
    }finally{
      glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,0);
      glBindBuffer(GL_ARRAY_BUFFER,0);glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,0);
      glDisable(GL_CULL_FACE);glDisable(GL_DEPTH_TEST);glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);
    }
  }

  private void drawSky(Eye f,FlightReflection.Frame rf,FlightQuality.Budget budget){
    float[] m=f.m;int q=budget.preset;
    glUseProgram(sky);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,tex[0]);glUniform1i(gridSampler,0);
    glUniform3f(skyEye,f.east,f.north,f.altitude);glUniform3f(sr,m[0]/f.fx,m[3]/f.fx,m[6]/f.fx);
    glUniform3f(su,m[1]/f.fy,m[4]/f.fy,m[7]/f.fy);glUniform3f(sf,-m[2],-m[5],-m[8]);
    glUniform1f(st,f.time);glUniform1f(phase,(float)((rf.timeUs%24_000_000L)*(2*Math.PI/24_000_000.0)));
    int mode=0;lastReflectionLights=rf.lights.size();lastReflectionPixels=0;
    if(!rf.lights.isEmpty()&&rf.settings.mode==FlightReflection.Mode.GRID){
      boolean invalid=lastGridTime<0||rf.timeUs<lastGridTime||rf.timeUs-lastGridTime>200000||lastGridQ!=q||
          lastGridLimit!=rf.settings.maxPixels||gridFx!=f.fx||gridFy!=f.fy||
          Math.abs(f.east-gridEast)+Math.abs(f.north-gridNorth)+Math.abs(f.altitude-gridAlt)>6;
      if(invalid||budget.refreshReflection(frame)){
        FlightReflection.Grid g=rf.renderGrid(FlightReflection.View.fromShowBasis(m,f.fx,f.fy));
        float[] rgb=g.rgbCopy();texels.clear();
        for(int i=0;i<rgb.length;i+=3){
          texels.put((byte)Math.round(255*rgb[i])).put((byte)Math.round(255*rgb[i+1])).put((byte)Math.round(255*rgb[i+2])).put((byte)255);
        }
        texels.flip();if(texW!=g.width||texH!=g.height){
          glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,g.width,g.height,0,GL_RGBA,GL_UNSIGNED_BYTE,texels);texW=g.width;texH=g.height;
        }else glTexSubImage2D(GL_TEXTURE_2D,0,0,0,g.width,g.height,GL_RGBA,GL_UNSIGNED_BYTE,texels);
        System.arraycopy(m,0,gridBasis,0,9);gridFx=f.fx;gridFy=f.fy;
        gridEast=f.east;gridNorth=f.north;gridAlt=f.altitude;
        lastGridTime=rf.timeUs;lastGridQ=q;lastGridLimit=rf.settings.maxPixels;gridW=g.width;gridH=g.height;reflectionUpdates++;
      }
      glUniform3f(gr,gridBasis[0]*gridFx,gridBasis[3]*gridFx,gridBasis[6]*gridFx);
      glUniform3f(gu,gridBasis[1]*gridFy,gridBasis[4]*gridFy,gridBasis[7]*gridFy);
      glUniform3f(gf,-gridBasis[2],-gridBasis[5],-gridBasis[8]);mode=2;lastReflectionPixels=gridW*gridH;
    }else{
      lastGridTime=-1;
      if(!rf.lights.isEmpty()){
        mode=1;int j=0;for(FlightReflection.Light l:rf.lights){
          directions[j*4]=(float)l.dx;directions[j*4+1]=(float)l.dy;directions[j*4+2]=(float)l.dz;directions[j*4+3]=(float)l.spread;
          colors[j*3]=(float)l.tint.r;colors[j*3+1]=(float)l.tint.g;colors[j*3+2]=(float)l.tint.b;j++;
        }
        glUniform4fv(lamps,j,directions,0);glUniform3fv(tints,j,colors,0);
      }
    }
    glUniform1i(sm,mode);glUniform1i(sl,lastReflectionLights);Lens.drawQuad(corner,quad,2,8);
  }

  private int pack(List<FlightEffects.Sample> s,FlightQuality.Budget b){
    int n=0;for(FlightEffects.Sample v:s){
      // Only optional decoration samples can be thinned; don't drop the primary event itself.
      if(!b.keepFarDecoration(v.index,v.index==0))continue;
      marks.put((float)v.point.east).put((float)v.point.north).put((float)v.point.up).put((float)v.size);
      marks.put((float)v.color.r).put((float)v.color.g).put((float)v.color.b).put((float)v.strength);n++;
    }return n;
  }
  private void drawMarks(Eye f,FlightEffects.Frame fx,FlightQuality.Budget b,int height){
    marks.clear();lastPuffs=pack(fx.puffs,b);lastEmbers=pack(fx.embers,b);lastGlints=pack(fx.glints,b);marks.flip();
    int additive=lastEmbers+lastGlints;if(additive+lastPuffs==0)return;
    glBindBuffer(GL_ARRAY_BUFFER,0);glUseProgram(mark);markCam.bind(f);
    glUniform1f(pixels,Math.max(1,height*f.fy*.5f));glUniform1f(maxSize,maxPoint);glEnable(GL_BLEND);
    try{
      marks.position(0);glEnableVertexAttribArray(posSize);glVertexAttribPointer(posSize,4,GL_FLOAT,false,32,marks);
      marks.position(4);glEnableVertexAttribArray(rgba);glVertexAttribPointer(rgba,4,GL_FLOAT,false,32,marks);
      if(lastPuffs>0){glUniform1i(haze,1);glBlendFunc(GL_ONE,GL_ONE_MINUS_SRC_ALPHA);glDrawArrays(GL_POINTS,0,lastPuffs);}
      if(additive>0){glUniform1i(haze,0);glBlendFunc(GL_ONE,GL_ONE);glDrawArrays(GL_POINTS,lastPuffs,additive);}
    }finally{glDisableVertexAttribArray(posSize);glDisableVertexAttribArray(rgba);}
  }
  /** Must be called on its owning GL context before that context is torn down. */
  void release(){
    if(closed)return;closed=true;
    for(LandBatch b:lod)if(b!=null)b.release();glDeleteTextures(1,tex,0);
    glDeleteProgram(mark);glDeleteProgram(tri);glDeleteProgram(sky);
  }
}
