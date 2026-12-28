package cn.sky.bloom;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;
import static android.opengl.GLES20.*;

/** Actual RGBA pixel equality for narrowly scoped rendering optimizations. */
final class FlightTextureCopyInstrumentation {
  private static final String OLD_FRAGMENT=
      "precision highp float; varying mediump vec3 ray; uniform vec3 eye,lightDir[4],tint[4];"
      +"uniform float clockTime;"
      +"void main(){"
      +"vec3 d=normalize(ray);float edge=exp(-abs(d.z)*9.);"
      +"vec3 sky=vec3(.012,.021,.064)+vec3(.065,.087,.134)*edge;"
      +"if(d.z<0.){"
      +" vec2 p=eye.xy+d.xy*eye.z/max(.012,-d.z);"
      +" float ripple=sin(p.y*1.6+sin(p.x*.36+clockTime)+clockTime*2.1)"
      +"   +.5*sin(dot(p,vec2(.42,3.7))-clockTime*2.6);"
      +" float glint=smoothstep(-.8,1.4,ripple);"
      +" sky=vec3(.008,.026,.059)+vec3(.032,.074,.12)*(edge+.24*glint);"
      +" vec3 mirror=normalize(vec3(d.xy,-d.z+.05*ripple));"
      +" for(int i=0;i<4;i++){"
      +"   vec3 delta=mirror-lightDir[i];"
      +"   float spread=dot(delta.xy,delta.xy)*34.+delta.z*delta.z*6.;"
      +"   sky+=tint[i]*(.07+.76*glint)/(1.+spread*spread);"
      +" }"
      +"}gl_FragColor=vec4(sky,1.);}";
  private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
  private static byte[] pixels(int width,int height){
    ByteBuffer b=ByteBuffer.allocateDirect(width*height*4);glReadPixels(0,0,width,height,GL_RGBA,GL_UNSIGNED_BYTE,b);
    check(glGetError()==GL_NO_ERROR,"GL readback");byte[] out=new byte[width*height*4];b.position(0);b.get(out);return out;
  }
  private static int texture(int w,int h){
    int[] names={0};glGenTextures(1,names,0);check(names[0]!=0,"texture name");glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,names[0]);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
    ByteBuffer data=ByteBuffer.allocateDirect(w*h*4);
    for(int y=0;y<h;y++)for(int x=0;x<w;x++){data.put((byte)(x*7+13));data.put((byte)(y*9+17));data.put((byte)(x*11+y*13+23));data.put((byte)(255-(x+y)%80));}
    data.rewind();glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,data);check(glGetError()==GL_NO_ERROR,"texture upload");return names[0];
  }
  private static void fill(float r,float g,float b,float a){
    glDisable(GL_SCISSOR_TEST);glColorMask(true,true,true,true);glClearColor(r,g,b,a);glClear(GL_COLOR_BUFFER_BIT);
  }
  private static void compareCopy(int program,FloatBuffer vertices,int sourceW,int sourceH,int width,int height,boolean fit)throws IOException{
    int tex=texture(sourceW,sourceH);
    try{
      int p=glGetAttribLocation(program,"p"),u=glGetAttribLocation(program,"u"),s=glGetUniformLocation(program,"tex");
      glBindFramebuffer(GL_FRAMEBUFFER,0);
      // Old algorithm clears black before its copy. Reference preclear then call same shader/copy.
      fill(0,0,0,1);FlightTextureCopy.draw(tex,program,p,u,s,vertices,sourceW,sourceH,width,height,fit);
      byte[] old=pixels(width,height);
      // Arbitrary unrelated target contents must be completely overwritten, including letterbox bars.
      fill(.8f,.1f,.7f,.5f);FlightTextureCopy.draw(tex,program,p,u,s,vertices,sourceW,sourceH,width,height,fit);
      byte[] actual=pixels(width,height);check(Arrays.equals(old,actual),"non-clearing full cover or letterbox RGBA differs");
      if(fit&&sourceW*height!=sourceH*width)
        check((actual[0]&255)==0&&(actual[1]&255)==0&&(actual[2]&255)==0,"letterbox black");
      ForegroundInstrumented.assertVertexArraysIdle("copy equivalence");
    }finally{glDeleteTextures(1,new int[]{tex},0);}
  }
  private static int value(int name){int[] v={0};glGetIntegerv(name,v,0);return v[0];}
  private static void warmRestoration(int program,FloatBuffer vertices)throws IOException{
    int source=texture(64,48),p=glGetAttribLocation(program,"p"),u=glGetAttribLocation(program,"u"),s=glGetUniformLocation(program,"tex");
    int[] ids={0};glGenFramebuffers(1,ids,0);int sourceFbo=ids[0];
    try{
      glBindFramebuffer(GL_FRAMEBUFFER,sourceFbo);glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,source,0);
      check(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE,"warm fixture source FBO");
      glBindFramebuffer(GL_FRAMEBUFFER,0);glViewport(3,4,99,100);glUseProgram(program);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,source);
      glActiveTexture(GL_TEXTURE1);glEnable(GL_BLEND);glBlendFuncSeparate(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA,GL_ONE,GL_ONE_MINUS_SRC_ALPHA);
      glEnable(GL_SCISSOR_TEST);glDisable(GL_DEPTH_TEST);glEnable(GL_CULL_FACE);glColorMask(true,false,true,false);glClearColor(.25f,.5f,.75f,1);
      vertices.position(5);
      check(FlightTextureCopy.warm(sourceFbo,source,program,p,u,s,vertices,64,48),"actual pre-ready warm pixel");
      int[] viewport=new int[4];glGetIntegerv(GL_VIEWPORT,viewport,0);
      check(Arrays.equals(viewport,new int[]{3,4,99,100})&&value(GL_FRAMEBUFFER_BINDING)==0&&value(GL_CURRENT_PROGRAM)==program&&value(GL_ACTIVE_TEXTURE)==GL_TEXTURE1&&vertices.position()==5,"warm restore context state");
      check(glIsEnabled(GL_BLEND)&&glIsEnabled(GL_SCISSOR_TEST)&&!glIsEnabled(GL_DEPTH_TEST)&&glIsEnabled(GL_CULL_FACE),"warm restore enable flags");
      boolean[] mask=new boolean[4];glGetBooleanv(GL_COLOR_WRITEMASK,mask,0);float[] clear=new float[4];glGetFloatv(GL_COLOR_CLEAR_VALUE,clear,0);
      check(Arrays.equals(mask,new boolean[]{true,false,true,false})&&Arrays.equals(clear,new float[]{.25f,.5f,.75f,1}),"warm restore clear/mask");
      check(value(GL_BLEND_SRC_RGB)==GL_SRC_ALPHA&&value(GL_BLEND_DST_RGB)==GL_ONE_MINUS_SRC_ALPHA,"warm restore blending");
      glActiveTexture(GL_TEXTURE0);check(value(GL_TEXTURE_BINDING_2D)==source,"warm restore borrowed texture");glActiveTexture(GL_TEXTURE1);
      ForegroundInstrumented.assertVertexArraysIdle("warm state restoration");
      // Direct buffer deliberately limited to one float. Setup of second attribute cannot
      // reach glDrawArrays: position(2) throws (or first pointer setup may reject earlier).
      // Exercise optional-failure catch + known-idle arrays rollback without an invalid draw.
      FloatBuffer limited=FlightTextureCopy.vertices();limited.limit(1);
      check(!FlightTextureCopy.warm(sourceFbo,source,program,p,u,s,limited,64,48),"optional pointer setup failure must fall back");
      check(limited.position()==0&&limited.limit()==1&&value(GL_ACTIVE_TEXTURE)==GL_TEXTURE1&&value(GL_FRAMEBUFFER_BINDING)==0&&value(GL_CURRENT_PROGRAM)==program,"optional rollback restore owning state");
      glGetIntegerv(GL_VIEWPORT,viewport,0);glGetBooleanv(GL_COLOR_WRITEMASK,mask,0);glGetFloatv(GL_COLOR_CLEAR_VALUE,clear,0);
      check(Arrays.equals(viewport,new int[]{3,4,99,100})&&Arrays.equals(mask,new boolean[]{true,false,true,false})&&Arrays.equals(clear,new float[]{.25f,.5f,.75f,1}),"optional rollback viewport/mask/clear");
      check(glIsEnabled(GL_BLEND)&&glIsEnabled(GL_SCISSOR_TEST)&&!glIsEnabled(GL_DEPTH_TEST)&&glIsEnabled(GL_CULL_FACE)&&value(GL_BLEND_SRC_RGB)==GL_SRC_ALPHA&&value(GL_BLEND_DST_RGB)==GL_ONE_MINUS_SRC_ALPHA,"optional rollback blend/enable");
      glActiveTexture(GL_TEXTURE0);check(value(GL_TEXTURE_BINDING_2D)==source,"optional rollback borrowed texture");
      ForegroundInstrumented.assertVertexArraysIdle("optional warm failure state restoration");
      // A current program marked for deletion survives until switching away. Warmup
      // must not switch away or mutate this borrowed, non-restorable program.
      int borrowed=Lens.program(FlightTextureCopy.VERTEX,FlightTextureCopy.FRAGMENT);
      glUseProgram(borrowed);glDeleteProgram(borrowed);
      int[] deleted={0};glGetProgramiv(borrowed,GL_DELETE_STATUS,deleted,0);
      check(deleted[0]!=0&&value(GL_CURRENT_PROGRAM)==borrowed,"fixture borrowed program deletion-pending");
      try{
        check(!FlightTextureCopy.warm(sourceFbo,source,program,p,u,s,vertices,64,48),"skip warm before deletion-pending program mutation");
        check(value(GL_CURRENT_PROGRAM)==borrowed&&glGetError()==GL_NO_ERROR,"borrowed deletion-pending current program unchanged");
      }finally{glUseProgram(program);}
      ForegroundInstrumented.assertVertexArraysIdle("borrowed program skip");
    }finally{
      glBindFramebuffer(GL_FRAMEBUFFER,0);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,0);
      glDisable(GL_SCISSOR_TEST);glDisable(GL_CULL_FACE);glColorMask(true,true,true,true);glViewport(0,0,128,128);
      glDeleteFramebuffers(1,new int[]{sourceFbo},0);glDeleteTextures(1,new int[]{source},0);
    }
  }
  private static byte[] sky(int program,int lights,FloatBuffer q,boolean old,int variation){
    glBindFramebuffer(GL_FRAMEBUFFER,0);glViewport(0,0,128,128);glDisable(GL_BLEND);fill(.9f,.1f,.7f,1);glUseProgram(program);
    int corner=glGetAttribLocation(program,"corner");
    glUniform3f(glGetUniformLocation(program,"rightDir"),1.15f,0,0);
    glUniform3f(glGetUniformLocation(program,"upDir"),0,.27f,1.2f);
    glUniform3f(glGetUniformLocation(program,"front"),0,1,-.32f);
    glUniform3f(glGetUniformLocation(program,"eye"),15+variation*50,220-variation*25,28+variation*40);
    glUniform1f(glGetUniformLocation(program,"clockTime"),variation*4.6f);
    float[] dirs={-.2f,.75f,.62f,.5f,.72f,.4f,-.35f,.83f,.43f,.13f,.66f,.74f};
    float[] tint=new float[12];for(int i=0;i<lights;i++){tint[i*3]=.15f+i*.08f;tint[i*3+1]=.25f-i*.03f;tint[i*3+2]=.09f+i*.06f;}
    glUniform3fv(glGetUniformLocation(program,"lightDir[0]"),4,dirs,0);glUniform3fv(glGetUniformLocation(program,"tint[0]"),4,tint,0);
    if(!old)glUniform1i(glGetUniformLocation(program,"lightCount"),lights);
    Lens.drawQuad(corner,q,2,8);ForegroundInstrumented.assertVertexArraysIdle("reflection RGBA");
    return pixels(128,128);
  }
  // Readback exists only in this isolated instrumentation gate, never in the recorder.
  private static void filterPair(int program,int w,int h)throws IOException{
    int src=texture(w,h),dest=0;int[] fb={0};
    try{
      int[] id={0};glGenTextures(1,id,0);dest=id[0];glBindTexture(GL_TEXTURE_2D,dest);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
      glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
      glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,null);
      glGenFramebuffers(1,fb,0);glBindFramebuffer(GL_FRAMEBUFFER,fb[0]);
      glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,dest,0);
      check(fb[0]!=0&&glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE,"filter probe FBO");
      int p=glGetAttribLocation(program,"p"),u=glGetAttribLocation(program,"u"),sampler=glGetUniformLocation(program,"tex");
      FloatBuffer quad=FlightTextureCopy.vertices();
      ByteBuffer reference=ByteBuffer.allocateDirect(w*h*4),candidate=ByteBuffer.allocateDirect(w*h*4);
      for(int i=0;i<2;i++){
        fill(i,0,1-i,1);
        FlightTextureCopy.draw(src,program,p,u,sampler,quad,w,h,w,h,false,i==1);
        glReadPixels(0,0,w,h,GL_RGBA,GL_UNSIGNED_BYTE,i==0?reference:candidate);
        glBindTexture(GL_TEXTURE_2D,src);
        for(int key:new int[]{GL_TEXTURE_MIN_FILTER,GL_TEXTURE_MAG_FILTER}){
          glGetTexParameteriv(GL_TEXTURE_2D,key,id,0);
          check(id[0]==GL_LINEAR,"filter state not restored");
        }
        glBindTexture(GL_TEXTURE_2D,0);
        check(glGetError()==GL_NO_ERROR,"filter probe GL");
        ForegroundInstrumented.assertVertexArraysIdle("filter probe");
      }
      reference.rewind();candidate.rewind();
      check(reference.get(0)!=reference.get(4),"missing high frequency texture");
      if(!reference.equals(candidate)){
        for(int j=0;j<w*h*4;j++)if(reference.get(j)!=candidate.get(j))
          throw new AssertionError("P0AB RGBA mismatch "+w+"x"+h+" byte="+j+" A="+(reference.get(j)&255)+" B="+(candidate.get(j)&255));
        throw new AssertionError("P0AB RGBA mismatch");
      }
    }finally{
      glBindFramebuffer(GL_FRAMEBUFFER,0);glDeleteFramebuffers(1,fb,0);
      glDeleteTextures(2,new int[]{src,dest},0);
    }
  }
  static String run()throws Exception{
    try(FlightRecordingInstrumentation.Gl gl=new FlightRecordingInstrumentation.Gl()){
      int copy=Lens.program(FlightTextureCopy.VERTEX,FlightTextureCopy.FRAGMENT);
      int old=Lens.program(BaySky.VERTEX,OLD_FRAGMENT),now=Lens.program(BaySky.VERTEX,BaySky.FRAGMENT);
      try{
        filterPair(copy,1920,1080);filterPair(copy,1080,1920);
        FloatBuffer v=FlightTextureCopy.vertices();
        compareCopy(copy,v,32,24,128,128,false);compareCopy(copy,v,32,24,128,128,true);
        compareCopy(copy,v,24,32,128,128,true);compareCopy(copy,v,32,32,128,128,true);
        compareCopy(copy,v,32,24,127,113,false);warmRestoration(copy,v);
        FloatBuffer q=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();q.put(new float[]{-1,-1,1,-1,-1,1,1,1}).rewind();
        for(int vary=0;vary<3;vary++)for(int n=0;n<=4;n++)
          check(Arrays.equals(sky(old,n,q,true,vary),sky(now,n,q,false,vary)),"old/new BaySky exact RGBA lights="+n+" variation="+vary);
      }finally{glDeleteProgram(copy);glDeleteProgram(old);glDeleteProgram(now);}
    }
    return "\nSKYBLOOM_FPV_COPY_PIXEL_EQUIVALENCE_PASS 5 full-cover/letterbox variants exact RGBA, actual 1x1 warm readback+GL state restoration and deterministic optional setup rollback/deletion-pending program skip, 15 exact old/new reflection RGBA variants 0-4 active lights. No encoder presentation or frame in warmup. P0AB full 1080p L/P LINEAR vs NEAREST RGBA exact and restored.\n";
  }
}
