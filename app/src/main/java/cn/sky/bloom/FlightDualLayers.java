package cn.sky.bloom;
import java.nio.*;
import static android.opengl.GLES20.*;

/** GL-thread disposable clean scene passes. No Activity view pixels or world stepping here. */
final class FlightDualLayers {
  private final FlightSceneryPass observerScenery,fpvScenery;
  private final int smokeProgram,program,copy,corner,sampler;
  private final Lens.ParticleLocations loc,smokeLoc;
  private final FloatBuffer particles,smoke,marker,quad;
  private final int[] tex={0},fb={0};
  private final State state=new State();
  /** The current target may be recorder-owned. Keep all state touched by these passes;
   * project renderers enter with vertex arrays idle and release their own arrays in finally. */
  private static final class State{
    int fbo,program,active,texture0,array,element,src,dst,as,ad,e1,e2,pack,unpack,front,face;
    final int[] t=new int[1],vp=new int[4],sc=new int[4];final float[] clear=new float[4];final boolean[] mask=new boolean[4];
    boolean blend,depth,cull,scissor;
    int get(int name){glGetIntegerv(name,t,0);return t[0];}
    void save(){
      front=get(GL_FRONT_FACE);face=get(GL_CULL_FACE_MODE);fbo=get(GL_FRAMEBUFFER_BINDING);program=get(GL_CURRENT_PROGRAM);active=get(GL_ACTIVE_TEXTURE);
      glActiveTexture(GL_TEXTURE0);texture0=get(GL_TEXTURE_BINDING_2D);
      array=get(GL_ARRAY_BUFFER_BINDING);element=get(GL_ELEMENT_ARRAY_BUFFER_BINDING);pack=get(GL_PACK_ALIGNMENT);unpack=get(GL_UNPACK_ALIGNMENT);
      glGetIntegerv(GL_VIEWPORT,vp,0);glGetIntegerv(GL_SCISSOR_BOX,sc,0);glGetFloatv(GL_COLOR_CLEAR_VALUE,clear,0);glGetBooleanv(GL_COLOR_WRITEMASK,mask,0);
      src=get(GL_BLEND_SRC_RGB);dst=get(GL_BLEND_DST_RGB);as=get(GL_BLEND_SRC_ALPHA);ad=get(GL_BLEND_DST_ALPHA);
      e1=get(GL_BLEND_EQUATION_RGB);e2=get(GL_BLEND_EQUATION_ALPHA);
      blend=glIsEnabled(GL_BLEND);depth=glIsEnabled(GL_DEPTH_TEST);cull=glIsEnabled(GL_CULL_FACE);scissor=glIsEnabled(GL_SCISSOR_TEST);
    }
    void enable(int x,boolean b){if(b)glEnable(x);else glDisable(x);}
    void restore(){
      glFrontFace(front);glCullFace(face);glBindFramebuffer(GL_FRAMEBUFFER,fbo);glUseProgram(program);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,texture0);glActiveTexture(active);
      glBindBuffer(GL_ARRAY_BUFFER,array);glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,element);
      glPixelStorei(GL_PACK_ALIGNMENT,pack);glPixelStorei(GL_UNPACK_ALIGNMENT,unpack);
      glViewport(vp[0],vp[1],vp[2],vp[3]);glScissor(sc[0],sc[1],sc[2],sc[3]);
      glClearColor(clear[0],clear[1],clear[2],clear[3]);glColorMask(mask[0],mask[1],mask[2],mask[3]);
      glBlendFuncSeparate(src,dst,as,ad);glBlendEquationSeparate(e1,e2);enable(GL_BLEND,blend);enable(GL_DEPTH_TEST,depth);enable(GL_CULL_FACE,cull);enable(GL_SCISSOR_TEST,scissor);
    }
  }
  private int width,height;boolean valid;long draws,composites,allocations;int lastCount;
  static FloatBuffer floats(int n){return ByteBuffer.allocateDirect(n*4).order(ByteOrder.nativeOrder()).asFloatBuffer();}
  static int smokeProgram(){return Lens.program("attribute vec3 a;attribute vec3 rgb;attribute vec2 delta;uniform float w;varying vec3 c;varying vec2 v;void main(){gl_Position=vec4(a.xy,0.,1.);gl_PointSize=clamp(a.z*w,2.,400.);c=rgb;v=delta;}",
      "precision mediump float;varying vec3 c;varying vec2 v;void main(){vec2 d=gl_PointCoord*2.-1.;float a=max(0.,1.-dot(d,d));float n=.71+.16*sin(d.x*7.+v.y*15.+sin(d.y*9.))+.11*cos(d.y*12.-v.y*8.);gl_FragColor=vec4(c,v.x*a*a*n);}");}
  FlightDualLayers(FlightWorld.Scene s){
    observerScenery=new FlightSceneryPass(s);fpvScenery=new FlightSceneryPass(s);
    smokeProgram=smokeProgram();
    smokeLoc=new Lens.ParticleLocations(smokeProgram);smoke=floats(4096*8);
    program=Lens.lightProgram();loc=new Lens.ParticleLocations(program);particles=floats(FlightProjectionFrame.LIMIT*8);marker=floats(8);quad=floats(8);
    quad.put(new float[]{-1,-1,1,-1,-1,1,1,1}).flip();
    copy=Lens.program("attribute vec2 p;varying vec2 uv;void main(){uv=(p+1.)*.5;gl_Position=vec4(p,0.,1.);}",
      "precision mediump float;varying vec2 uv;uniform sampler2D tex;void main(){gl_FragColor=texture2D(tex,uv);}");
    corner=glGetAttribLocation(copy,"p");sampler=glGetUniformLocation(copy,"tex");
  }
  private void target(int w,int h){
    if(w==width&&h==height&&fb[0]!=0)return;
    releaseInset();glGenTextures(1,tex,0);glBindTexture(GL_TEXTURE_2D,tex[0]);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,null);
    glGenFramebuffers(1,fb,0);glBindFramebuffer(GL_FRAMEBUFFER,fb[0]);glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,tex[0],0);
    if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE){releaseInset();throw new IllegalStateException("dual virtual offscreen target");}
    glBindTexture(GL_TEXTURE_2D,0);width=w;height=h;allocations++;
  }
  int view(FlightProjectionFrame frame,boolean observer,FlightObserverView.Pose camera,FlightObserverView.Frame point,
      int w,int h,int maxPoints,FlightQuality.Budget budget,boolean reflect){
    glViewport(0,0,w,h);glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);glDisable(GL_SCISSOR_TEST);
    glColorMask(true,true,true,true);glClearColor(.016f,.028f,.068f,1);glClear(GL_COLOR_BUFFER_BIT);
    (observer?observerScenery:fpvScenery).draw(frame,camera,w,h,budget,reflect);
    int puffs=frame.projectSmoke(camera,w,h,budget.smokePuffs(4096),smoke);
    if(puffs>0){glEnable(GL_BLEND);glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);glUseProgram(smokeProgram);glUniform1f(smokeLoc.w,w*.5f);Lens.drawPointBuffer(smokeLoc,smoke,0,puffs);}
    int n=frame.project(camera,w,h,maxPoints,particles);glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);glUseProgram(program);
    glUniform1f(loc.w,w*.5f);if(n>0)Lens.drawPointBuffer(loc,particles,0,n);
    if(point!=null&&(point.visible||point.hint)){
      int rgb=point.rgb;float v=(float)point.alpha/255;
      marker.clear();marker.put((float)point.x).put((float)point.y).put((float)(Math.max(2,point.radiusPx)*4/w))
        .put(((rgb>>16)&255)*v).put(((rgb>>8)&255)*v).put((rgb&255)*v).put(0).put(0).flip();
      Lens.drawPointBuffer(loc,marker,0,1);
    }
    lastCount=n;return n;
  }
  void update(FlightProjectionFrame frame,boolean observer,FlightObserverView.Pose camera,FlightObserverView.Frame point,
       int w,int h,int maxPoints,FlightQuality.Budget budget,boolean reflect){
    state.save();valid=false;
    try{target(w,h);glBindFramebuffer(GL_FRAMEBUFFER,fb[0]);view(frame,observer,camera,point,w,h,maxPoints,budget,reflect);valid=true;draws++;}
    finally{state.restore();}
  }
  void composite(int w,int h,FlightDualRecordingUi.Bounds rect){
    if(!valid||rect==null)return;
    int x=Math.round(rect.left*w),y=Math.round((1-rect.bottom)*h),rw=Math.max(1,Math.round(rect.right*w)-x),
      rh=Math.max(1,Math.round((1-rect.top)*h)-y);
    state.save();try{glColorMask(true,true,true,true);glDisable(GL_BLEND);glDisable(GL_SCISSOR_TEST);glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);glViewport(x,y,rw,rh);
    glUseProgram(copy);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,tex[0]);glUniform1i(sampler,0);
    Lens.drawQuad(corner,quad,2,8);composites++;}finally{state.restore();}
  }
  void releaseInset(){valid=false;if(fb[0]!=0)glDeleteFramebuffers(1,fb,0);if(tex[0]!=0)glDeleteTextures(1,tex,0);fb[0]=tex[0]=width=height=0;}
  void close(){releaseInset();observerScenery.release();fpvScenery.release();glDeleteProgram(copy);glDeleteProgram(program);glDeleteProgram(smokeProgram);}
}
