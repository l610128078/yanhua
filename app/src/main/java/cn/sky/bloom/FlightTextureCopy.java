package cn.sky.bloom;

import android.opengl.EGL14;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import static android.opengl.GLES20.*;

/** Reusable full-image GL copy for the fictional scene. No timing or encoder operations. */
final class FlightTextureCopy {
  static final String VERTEX="attribute vec2 p;attribute vec2 u;varying vec2 v;void main(){v=u;gl_Position=vec4(p,0.,1.);}";
  static final String FRAGMENT="precision mediump float;uniform sampler2D tex;varying vec2 v;void main(){gl_FragColor=texture2D(tex,v);}";
  static FloatBuffer vertices(){
    FloatBuffer v=ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
    v.put(new float[]{-1,-1,0,0,1,-1,1,0,-1,1,0,1,1,1,1,1}).rewind();return v;
  }
  static void check()throws IOException{if(glGetError()!=GL_NO_ERROR)throw new IOException("GL texture copy failed");}
  /** The caller binds a color target first. Opaque full-viewport quad overwrites every pixel;
   * only actual letterbox bars need the previous black clear. */
  static void draw(int tex,int program,int corner,int uv,int sampler,FloatBuffer v,int w,int h,int sw,int sh,boolean fit)throws IOException{
    draw(tex,program,corner,uv,sampler,v,w,h,sw,sh,fit,false);
  }
  static void draw(int tex,int program,int corner,int uv,int sampler,FloatBuffer v,int w,int h,int sw,int sh,boolean fit,boolean encoderB)throws IOException{
    boolean nearest=encoderB&&!fit&&w==sw&&h==sh;
    glViewport(0,0,sw,sh);glDisable(GL_SCISSOR_TEST);glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);
    glColorMask(true,true,true,true);glDisable(GL_BLEND);glClearColor(0,0,0,1);
    int ww=sw,hh=sh;
    if(fit){
      double scale=Math.min(sw/(double)w,sh/(double)h);
      ww=Math.max(1,(int)Math.floor(w*scale));hh=Math.max(1,(int)Math.floor(h*scale));
    }
    if(ww!=sw||hh!=sh){glClear(GL_COLOR_BUFFER_BIT);glViewport((sw-ww)/2,(sh-hh)/2,ww,hh);}
    glUseProgram(program);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,tex);
    glUniform1i(sampler,0);glBindBuffer(GL_ARRAY_BUFFER,0);
    // Enter cleanup scope before any enable/pointer setup can fail. Caller owns idle arrays.
    try{
      if(nearest){
        FpvAbTrace.applied();
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
      }
      v.position(0);glEnableVertexAttribArray(corner);glVertexAttribPointer(corner,2,GL_FLOAT,false,16,v);
      v.position(2);glEnableVertexAttribArray(uv);glVertexAttribPointer(uv,2,GL_FLOAT,false,16,v);
      glDrawArrays(GL_TRIANGLE_STRIP,0,4);
    }finally{
      if(nearest){
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
      }
      glDisableVertexAttribArray(corner);glDisableVertexAttribArray(uv);
    }
    glBindTexture(GL_TEXTURE_2D,0);glViewport(0,0,sw,sh);
    glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);check();
  }
  private static int value(int name){int[] v={0};glGetIntegerv(name,v,0);return v[0];}
  private static void enable(int name,boolean on){if(on)glEnable(name);else glDisable(name);}
  private static boolean arraysIdle(int corner,int uv)throws IOException{
    int[] a={0};glGetVertexAttribiv(corner,GL_VERTEX_ATTRIB_ARRAY_ENABLED,a,0);boolean idle=a[0]==0;
    glGetVertexAttribiv(uv,GL_VERTEX_ATTRIB_ARRAY_ENABLED,a,0);idle&=a[0]==0;check();return idle;
  }
  /** Pre-ready only: touch the already allocated color FBO, then exercise the very same
   * reusable shader/vertex/texture path into a 1x1 disposable FBO. Read one actual pixel
   * to complete the warm-up before ready; no encoder surface, swap, PTS, scene or audio.
   * Optional failures may fall back after clean GL restoration; a dirty rollback fails start.
   */
  static boolean warm(int sourceFbo,int sourceTex,int program,int corner,int uv,int sampler,
      FloatBuffer v,int w,int h)throws IOException{
    EGLDisplay ownerDisplay=EGL14.eglGetCurrentDisplay();EGLContext ownerContext=EGL14.eglGetCurrentContext();
    EGLSurface ownerDraw=EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW),ownerRead=EGL14.eglGetCurrentSurface(EGL14.EGL_READ);
    if(ownerDisplay.equals(EGL14.EGL_NO_DISPLAY)||ownerContext.equals(EGL14.EGL_NO_CONTEXT)||
        ownerDraw.equals(EGL14.EGL_NO_SURFACE)||ownerRead.equals(EGL14.EGL_NO_SURFACE))
      throw new IOException("warm requires owning EGL context");
    if(!arraysIdle(corner,uv))return false; // Do not disturb enabled borrowed arrays.
    // Contract: owning context with idle arrays; no arbitrary disabled attribute descriptor restoration.
    int prevFbo=value(GL_FRAMEBUFFER_BINDING),prevProgram=value(GL_CURRENT_PROGRAM),prevActive=value(GL_ACTIVE_TEXTURE);
    // GL defers deletion of the current program. Switching away can finalize that
    // deletion; a subsequent restore would be invalid. Skip before any state mutation.
    if(prevProgram!=0){int[] deleted={0};glGetProgramiv(prevProgram,GL_DELETE_STATUS,deleted,0);check();if(deleted[0]!=0)return false;}
    int prevBuffer=value(GL_ARRAY_BUFFER_BINDING),position=v.position();int[] viewport=new int[4];glGetIntegerv(GL_VIEWPORT,viewport,0);
    float[] clear=new float[4];glGetFloatv(GL_COLOR_CLEAR_VALUE,clear,0);
    boolean[] mask=new boolean[4];glGetBooleanv(GL_COLOR_WRITEMASK,mask,0);
    boolean blend=glIsEnabled(GL_BLEND),depth=glIsEnabled(GL_DEPTH_TEST),cull=glIsEnabled(GL_CULL_FACE),scissor=glIsEnabled(GL_SCISSOR_TEST);
    int srcRgb=value(GL_BLEND_SRC_RGB),dstRgb=value(GL_BLEND_DST_RGB),srcAlpha=value(GL_BLEND_SRC_ALPHA),dstAlpha=value(GL_BLEND_DST_ALPHA);
    glActiveTexture(GL_TEXTURE0);int prevTex=value(GL_TEXTURE_BINDING_2D);
    int[] id={0};int scratchTex=0,scratchFbo=0;boolean warmed=false;
    try{
      glBindFramebuffer(GL_FRAMEBUFFER,sourceFbo);glViewport(0,0,w,h);
      glDisable(GL_SCISSOR_TEST);glColorMask(true,true,true,true);
      glClearColor(.125f,.25f,.5f,1);glClear(GL_COLOR_BUFFER_BIT);
      glGenTextures(1,id,0);scratchTex=id[0];if(scratchTex==0)throw new IOException("warm texture");
      glBindTexture(GL_TEXTURE_2D,scratchTex);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
      glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,1,1,0,GL_RGBA,GL_UNSIGNED_BYTE,null);
      glGenFramebuffers(1,id,0);scratchFbo=id[0];if(scratchFbo==0)throw new IOException("warm framebuffer");
      glBindFramebuffer(GL_FRAMEBUFFER,scratchFbo);
      glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,scratchTex,0);
      if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)throw new IOException("warm FBO");
      draw(sourceTex,program,corner,uv,sampler,v,w,h,1,1,false);
      ByteBuffer pixel=ByteBuffer.allocateDirect(4);glReadPixels(0,0,1,1,GL_RGBA,GL_UNSIGNED_BYTE,pixel);check();
      warmed=Math.abs((pixel.get(0)&255)-32)<=1&&Math.abs((pixel.get(1)&255)-64)<=1&&
          Math.abs((pixel.get(2)&255)-128)<=1&&(pixel.get(3)&255)==255;
    }catch(IOException|RuntimeException optional){
      // Drain finite pending errors before restoration; if restoration is not clean, throw below.
      for(int n=0;n<8&&glGetError()!=GL_NO_ERROR;n++){}
    }finally{
      // Never delete GL names or report clean fallback in a different/lost context.
      if(!ownerDisplay.equals(EGL14.eglGetCurrentDisplay())||!ownerContext.equals(EGL14.eglGetCurrentContext())||
          !ownerDraw.equals(EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW))||!ownerRead.equals(EGL14.eglGetCurrentSurface(EGL14.EGL_READ)))
        throw new IOException("warm owning EGL context changed");
      glBindFramebuffer(GL_FRAMEBUFFER,prevFbo);
      if(scratchFbo!=0)glDeleteFramebuffers(1,new int[]{scratchFbo},0);
      if(scratchTex!=0)glDeleteTextures(1,new int[]{scratchTex},0);
      glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,prevTex);glActiveTexture(prevActive);
      glBindBuffer(GL_ARRAY_BUFFER,prevBuffer);glUseProgram(prevProgram);v.position(position);
      glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);glClearColor(clear[0],clear[1],clear[2],clear[3]);
      glColorMask(mask[0],mask[1],mask[2],mask[3]);glBlendFuncSeparate(srcRgb,dstRgb,srcAlpha,dstAlpha);
      enable(GL_BLEND,blend);enable(GL_DEPTH_TEST,depth);enable(GL_CULL_FACE,cull);enable(GL_SCISSOR_TEST,scissor);
      if(!arraysIdle(corner,uv))throw new IOException("warm client arrays not idle after restoration");
      check(); // No silent failure if the owning context/state cannot be restored.
    }
    return warmed;
  }
  private FlightTextureCopy(){}
}
