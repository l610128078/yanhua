package cn.sky.bloom;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import static android.opengl.GLES20.*;

/** Optional fireworks-only linear light layer. Camera and smoke never enter these textures.
 * Render once per output target, using the same already prepared world-frame points.
 * Prefer half-float. RGBA8 fallback packs a bounded [0,4] linear light range;
 * this has less precision in faint tails and clips peaks beyond 4 before
 * the exposure shoulder, but never extracts or alters the camera layer. */
final class CinematicGlowLayer {
  private static final int HALF_FLOAT_OES=0x8d61;
  private final FloatBuffer quad=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
  private final int[] textures=new int[3],fbos=new int[3];
  private final int[] previous=new int[1],viewport=new int[4];
  private final float[] clear=new float[4];
  private int extract,blur,composite,width,height,lowW,lowH;
  private boolean unavailable;
  private float packedRange=1f;
  private String mode="direct";
  String mode(){return used?mode:unavailable?"direct:fbo-unsupported":"direct";}
  boolean used;
  CinematicGlowLayer(){quad.put(new float[]{-1,-1,1,-1,-1,1,1,1}).flip();}
  private static final String VERTEX="attribute vec2 a; varying vec2 uv; void main(){gl_Position=vec4(a,0.,1.);uv=a*.5+.5;}";
  // Same bounded curves as CinematicGlow, evaluated on the linear fireworks layer.
  private static final String EXTRACTION="vec3 selectLight(vec2 at){vec3 c=texture2D(tex,clamp(at,0.,1.)).rgb*packedRange;float p=max(c.r,max(c.g,c.b));float g=strength*smoothstep(.5,1.,p)/max(1.,p);return c*g;}";
  private static String gaussian(String sample){return sample+"(uv)*.40+("+sample+"(uv+stepUV)+"+sample+"(uv-stepUV))*.24+("+sample+"(uv+2.*stepUV)+"+sample+"(uv-2.*stepUV))*.06";}
  private static final String HEADER="precision mediump float; varying vec2 uv; uniform sampler2D tex; uniform vec2 stepUV; uniform float strength; uniform float packedRange;";
  private boolean ready(int w,int h){
    if(unavailable||w<2||h<2||w>2200||h>2200||(long)w*h>3_200_000L)return false;
    if(width==w&&height==h&&fbos[0]!=0)return true;
    if(extract==0){
      extract=Lens.program(VERTEX,HEADER+EXTRACTION+
          "void main(){gl_FragColor=vec4("+gaussian("selectLight")+",1.);}");
      blur=Lens.program(VERTEX,HEADER+
          "vec3 tap(vec2 at){return texture2D(tex,clamp(at,0.,1.)).rgb;}void main(){gl_FragColor=vec4("+gaussian("tap")+",1.);}");
      composite=Lens.program(VERTEX,"precision mediump float; varying vec2 uv; uniform sampler2D tex; uniform sampler2D halo; uniform float strength; uniform float packedRange; uniform vec3 clipLine;"
          +"void main(){if(dot(clipLine,vec3(gl_FragCoord.xy,1.))<0.)discard;vec3 c=texture2D(tex,uv).rgb*packedRange+texture2D(halo,uv).rgb;float p=max(c.r,max(c.g,c.b));"
          +"float knee=.85-.20*strength;float gain=1.;if(p>knee){float room=1.-knee;float excess=p-knee;gain=(knee+room*excess/(room+excess))/p;}"
          +"gl_FragColor=vec4(c*gain,1.);}");
    }
    String ext=glGetString(GL_EXTENSIONS);
    boolean half=ext!=null&&ext.contains("GL_OES_texture_half_float")&&
        ext.contains("GL_OES_texture_half_float_linear")&&ext.contains("GL_EXT_color_buffer_half_float");
    if(half&&allocate(w,h,HALF_FLOAT_OES)){packedRange=1;mode="half-float";return true;}
    if(allocate(w,h,GL_UNSIGNED_BYTE)){packedRange=4;mode="rgba8-scaled";return true;}
    unavailable=true;return false;
  }
  private boolean allocate(int w,int h,int format){
    releaseTargets();
    width=w;height=h;lowW=Math.max(1,(w+1)/2);lowH=Math.max(1,(h+1)/2);
    glGenTextures(3,textures,0);glGenFramebuffers(3,fbos,0);
    for(int i=0;i<3;i++){
      glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,textures[i]);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
      glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,i==0?w:lowW,i==0?h:lowH,0,GL_RGBA,format,null);
      glBindFramebuffer(GL_FRAMEBUFFER,fbos[i]);glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,textures[i],0);
      int status=glCheckFramebufferStatus(GL_FRAMEBUFFER),error=glGetError();
      if(status!=GL_FRAMEBUFFER_COMPLETE||error!=GL_NO_ERROR){releaseTargets();return false;}
    }
    return true;
  }
  private void pass(int id,int source,int target,float dx,float dy,float strength){
    glBindFramebuffer(GL_FRAMEBUFFER,target);glViewport(0,0,lowW,lowH);
    glDisable(GL_BLEND);glUseProgram(id);
    glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,source);
    glUniform1i(glGetUniformLocation(id,"tex"),0);
    glUniform2f(glGetUniformLocation(id,"stepUV"),dx,dy);
    glUniform1f(glGetUniformLocation(id,"strength"),strength);
    glUniform1f(glGetUniformLocation(id,"packedRange"),packedRange);
    Lens.drawQuad(glGetAttribLocation(id,"a"),quad,2,8);
  }
  boolean draw(int program,Lens.ParticleLocations loc,FloatBuffer points,int first,int count,
      int x,int y,int w,int h,HorizonMask mask,float brightness,float strength){
    used=false;
    if(unavailable||!(strength>0)||count<=0)return false;
    glGetIntegerv(GL_FRAMEBUFFER_BINDING,previous,0);int target=previous[0];
    glGetIntegerv(GL_VIEWPORT,viewport,0);glGetFloatv(GL_COLOR_CLEAR_VALUE,clear,0);
    glGetIntegerv(GL_ACTIVE_TEXTURE,previous,0);int active=previous[0];
    glActiveTexture(GL_TEXTURE0);glGetIntegerv(GL_TEXTURE_BINDING_2D,previous,0);int old0=previous[0];
    glActiveTexture(GL_TEXTURE1);glGetIntegerv(GL_TEXTURE_BINDING_2D,previous,0);int old1=previous[0];
    try{
      if(!ready(w,h))return false;
      glBindFramebuffer(GL_FRAMEBUFFER,fbos[0]);glViewport(0,0,w,h);
      glClearColor(0,0,0,0);glClear(GL_COLOR_BUFFER_BIT);
      glEnable(GL_BLEND);glBlendColor(0,0,0,brightness/packedRange);glBlendFunc(GL_CONSTANT_ALPHA,GL_ONE);
      glUseProgram(program);glUniform1f(loc.w,w*.5f);
      if(mask==null||!mask.manual)glUniform3f(loc.clip,0,0,0);
      else glUniform3f(loc.clip,2*mask.a/w,2*mask.b/h,mask.c-mask.a-mask.b);
      Lens.drawPointBuffer(loc,points,first,count);
      pass(extract,textures[0],fbos[1],2f/w,0,strength);
      pass(blur,textures[1],fbos[2],0,1f/lowH,strength);
      glBindFramebuffer(GL_FRAMEBUFFER,target);glViewport(x,y,w,h);
      glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);glUseProgram(composite);
      glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,textures[0]);glUniform1i(glGetUniformLocation(composite,"tex"),0);
      glActiveTexture(GL_TEXTURE1);glBindTexture(GL_TEXTURE_2D,textures[2]);glUniform1i(glGetUniformLocation(composite,"halo"),1);
      glUniform1f(glGetUniformLocation(composite,"strength"),strength);
      glUniform1f(glGetUniformLocation(composite,"packedRange"),packedRange);
      int clip=glGetUniformLocation(composite,"clipLine");
      if(mask==null||!mask.manual)glUniform3f(clip,0,0,0);
      else {float ax=2*mask.a/w,ay=2*mask.b/h;glUniform3f(clip,ax,ay,mask.c-mask.a-mask.b-x*ax-y*ay);}
      Lens.drawQuad(glGetAttribLocation(composite,"a"),quad,2,8);
      used=true;return true;
    }catch(RuntimeException failure){
      // Texture allocation/link failure must never prevent the base camera scene.
      unavailable=true;releaseTargets();return false;
    }finally{
      glBindFramebuffer(GL_FRAMEBUFFER,target);glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
      glClearColor(clear[0],clear[1],clear[2],clear[3]);
      glActiveTexture(GL_TEXTURE1);glBindTexture(GL_TEXTURE_2D,old1);
      glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,old0);
      glActiveTexture(active);
      glEnable(GL_BLEND);glBlendColor(0,0,0,brightness);glBlendFunc(GL_CONSTANT_ALPHA,GL_ONE);
    }
  }
  private void releaseTargets(){
    glDeleteFramebuffers(3,fbos,0);glDeleteTextures(3,textures,0);
    java.util.Arrays.fill(fbos,0);java.util.Arrays.fill(textures,0);width=height=0;
  }
  void close(){releaseTargets();if(extract!=0)glDeleteProgram(extract);if(blur!=0)glDeleteProgram(blur);
    if(composite!=0)glDeleteProgram(composite);extract=blur=composite=0;}
}
