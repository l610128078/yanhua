package cn.sky.bloom;

import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;

import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.view.Surface;
import java.nio.*;

class Lens {
  EGLDisplay display;
  EGLContext context;
  EGLConfig config;
  EGLSurface screen, record;
  int camera, lights, clouds, gardenClouds, texture, width, height, vw, vh;
  final int cameraA,cameraMatrix,cameraOpening,cameraDetail;
  final ParticleLocations lightLocations,cloudLocations,gardenCloudLocations;
  // GL locations are immutable until relink. Each GL context owns its own copy.
  static final class ParticleLocations {
    final int a,rgb,delta,w,clip,fade;
    ParticleLocations(int program){
      a=glGetAttribLocation(program,"a");rgb=glGetAttribLocation(program,"rgb");
      delta=glGetAttribLocation(program,"delta");w=glGetUniformLocation(program,"w");
      clip=glGetUniformLocation(program,"clipLine");fade=glGetUniformLocation(program,"fade");
    }
  }
  float detail,reveal=1,brightness=1;
  private CinematicGlowLayer cinemaGlow,cinemaGlowVideo;
  final int cameraWidth,cameraHeight;
  float cameraFocal;
  static final int MASK_SIZE=160;
  int matte,restore,transform;
  final float[] warp=new float[9];
  SkyResult active,uploaded,groundSample;
  GroundPlane.View groundView;
  int skyFbo,skyTexture;
  long retryMaskAt;
  volatile int framingGeneration;
  long nextMask,lastSample;
  final ByteBuffer skyPixels=ByteBuffer.allocateDirect(MASK_SIZE*MASK_SIZE*4);
  final java.util.concurrent.ExecutorService skyWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
  static final class SkyResult {
    final float[] pose;final float fx,fy;final long time;final int generation;
    final ByteBuffer pixels;
    GroundPlane floor,previous;
    byte[] confidence;
    float[] previousPose;
    float previousX,previousY;
    SkyResult(ByteBuffer pixels,float[] pose,float fx,float fy,long time,int generation){this.pixels=pixels;this.pose=pose;this.fx=fx;this.fy=fy;this.time=time;this.generation=generation;}
    boolean matches(float[] r,float x,float y,long now){
      if(now-time>1200000000L||Math.abs(x/fx-1)>.30f||Math.abs(y/fy-1)>.30f)return false;
      float d=0;for(int i=0;i<9;i++)d=Math.max(d,Math.abs(pose[i]-r[i]));return d<.22f;
    }
  }
  volatile SkyResult skyResult;
  volatile boolean skyBusy,skyClosed;
  SurfaceTexture image;
  Surface input;
  float[] matrix = new float[16];
  float fx, fy;
  Framing frame;
  FloatBuffer quad = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();

  static int program(String v, String f) {
    int p = glCreateProgram();
    for (int type : new int[] {GL_VERTEX_SHADER, GL_FRAGMENT_SHADER}) {
      int id = glCreateShader(type);
      glShaderSource(id, type == GL_VERTEX_SHADER ? v : f);
      glCompileShader(id);
      glAttachShader(p, id);
      glDeleteShader(id);
    }
    glLinkProgram(p);
    int[] result = {0};
    glGetProgramiv(p, GL_LINK_STATUS, result, 0);
    if (result[0] == 0) throw new RuntimeException(glGetProgramInfoLog(p));
    return p;
  }

  static int cloudProgram(){
    return program(
      "attribute vec3 a;attribute vec3 rgb;attribute vec2 delta;uniform float w;varying vec3 c;varying vec2 v;void main(){gl_Position=vec4(a.xy,0.,1.);gl_PointSize=clamp(a.z*w,2.,400.);c=rgb;v=delta;}",
      "precision mediump float;varying vec3 c;varying vec2 v;uniform vec3 clipLine;void main(){if(dot(clipLine,vec3(gl_FragCoord.xy,1.))<0.)discard;vec2 d=2.*gl_PointCoord-1.;float r=dot(d,d);float noise=.71+.16*sin(d.x*7.+v.y*15.+sin(d.y*9.))+.11*cos(d.y*12.-v.y*8.+sin(d.x*8.))+.08*cos((d.x+d.y)*23.+v.y*19.);float a=max(0.,1.-r);gl_FragColor=vec4(c,v.x*a*a*noise);}");
  }

  static int gardenCloudProgram(){
    return program(
      "attribute vec3 a;attribute vec3 rgb;attribute vec2 delta;uniform float w;varying vec3 c;varying vec2 v;void main(){gl_Position=vec4(a.xy,0.,1.);gl_PointSize=clamp(a.z*w,2.,400.);c=rgb;v=delta;}",
      "precision mediump float;varying vec3 c;varying vec2 v;uniform vec3 clipLine;uniform float fade;"
      +"float h(vec2 p){vec2 q=fract(p*vec2(.3183,.3679)+vec2(.13,.71));q+=dot(q,q.yx+19.19);return fract(q.x*q.y);}"
      +"float n(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h(i),h(i+vec2(1.,0.)),f.x),mix(h(i+vec2(0.,1.)),h(i+vec2(1.)),f.x),f.y);}"
      +"void main(){if(dot(clipLine,vec3(gl_FragCoord.xy,1.))<0.)discard;vec2 d=2.*gl_PointCoord-1.;"
      +"float r=dot(d,d);float seed=v.y;vec2 tex=d;float diffuse=0.;"
      +"if(v.y<0.){float encoded=-v.y-1.;float code=floor(encoded);float angle=clamp((fract(encoded)-.05)/.80,0.,1.)*3.14159265;"
      +"seed=mod(code,16.)*.34;diffuse=step(16.,code);vec2 axis=vec2(cos(angle),sin(angle));"
      +"float along=dot(d,axis),side=dot(d,vec2(-axis.y,axis.x));"
      +"float bend=(n(vec2(along*5.8+seed,seed*.57))-.5)*mix(.16,.13,diffuse);"
      +"float width=mix(.20,.48,diffuse)*(.63+.35*n(vec2(along*7.+seed,seed+2.1))+.14*(1.-min(1.,abs(along))));"
      +"tex=vec2(along,(side-bend)/width);r=dot(tex,tex);}"
      +"else{"
      // Mutually overlapping, irregular, translucent lobes with stable grain, not identical round dots.
      +"float theta=seed*3.713;vec2 ax=vec2(cos(theta),sin(theta));"
      +"tex=vec2(dot(d,ax),dot(d,vec2(-ax.y,ax.x)));"
      +"vec2 warp=vec2(n(tex*2.6+vec2(seed,1.9)),n(tex*2.8+vec2(4.8,seed)))-.5;"
      +"tex=(tex+warp*.46)*vec2(.86,1.03+.23*n(vec2(seed,3.4)));r=dot(tex,tex);}"
      +"vec2 q=tex*3.1+vec2(seed*.73,seed*.41);float coarse=n(q);float fine=n(q*2.07+vec2(4.1,1.7));"
      +"float turbulence=.66*coarse+.34*fine;float rim=1.-r+.49*(turbulence-.5);"
      +"float a=smoothstep(.02,.77,rim)*(1.-smoothstep(.68,1.,dot(d,d)));"
      +"float shade=clamp(.42+.68*turbulence+.12*d.y,.32,1.18);gl_FragColor=vec4(c*shade,v.x*a*a*fade*(1.-.24*diffuse));}");
  }
  static int lightProgram(){
    int lights =
        program(
            "attribute vec3 a; attribute vec3 rgb; attribute vec2 delta; uniform float w; varying"
                + " mediump vec3 c; varying mediump vec2 axis; varying mediump float fog; void"
                + " main(){"
                + " gl_Position=vec4(a.xy,0.,1.);float projected=abs(a.z)*w;float streak=length(delta);"
                // The enlarged raster footprint keeps subpixel streak cores visible.
                // Rescale the axis so the projected segment length, not its brightness, stays world-relative.
                + " float core=streak>0.0001?max(2.4,projected):projected;axis=delta*projected/max(core,0.0001);"
                + " gl_PointSize=clamp(core*(1.+length(axis)),1.3,400.);c=rgb;fog=step(a.z,0.);}",
            "precision mediump float; varying mediump vec3 c;varying mediump vec2 axis; varying"
                + " mediump float fog; uniform vec3 clipLine; void main(){if(dot(clipLine,vec3(gl_FragCoord.xy,1.))<0.)discard;vec2"
                + " d=(gl_PointCoord*2.-1.)*(1.+length(axis));float"
                + " h=clamp(dot(d,axis)/max(dot(axis,axis),.0002),-1.,1.);d-=axis*h;float"
                + " r=dot(d,d);float"
                + " l=mix(exp(-3.1*r),exp(-5.5*r),fog)*max(0.,1.-r);gl_FragColor=vec4(c*l,1.);}");
    return lights;
  }

  void current(EGLSurface s) {
    if (!eglMakeCurrent(display, s, s, context)) throw new RuntimeException("EGL");
  }

  EGLSurface window(Surface s) {
    EGLSurface e = eglCreateWindowSurface(display, config, s, new int[] {EGL_NONE}, 0);
    if (e == EGL_NO_SURFACE) throw new RuntimeException("Surface");
    return e;
  }

  Lens(Surface out, int w, int h, int cw, int ch, int rotation, float focal, int[] opt) {
    cameraWidth=cw;cameraHeight=ch;cameraFocal=focal;
    width=w;height=h;
    configureFrame(w,h,rotation,opt);
    display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    int[] tmp = new int[2];
    eglInitialize(display, tmp, 0, tmp, 1);
    EGLConfig[] list = new EGLConfig[1];
    eglChooseConfig(
        display,
        new int[] {
          EGL_RED_SIZE,
          8,
          EGL_GREEN_SIZE,
          8,
          EGL_BLUE_SIZE,
          8,
          EGL_RENDERABLE_TYPE,
          4,
          EGL_SURFACE_TYPE,
          EGL_WINDOW_BIT,
          0x3142,
          1,
          EGL_NONE
        },
        0,
        list,
        0,
        1,
        tmp,
        0);
    config = list[0];
    context =
        eglCreateContext(
            display,
            config,
            EGL_NO_CONTEXT,
            new int[] {EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE},
            0);
    screen = window(out);
    current(screen);
    camera =
        program(
            "attribute vec4 a;uniform mat4 m;varying vec2 uv;varying mediump vec2 screenXY;void"
                + " main(){screenXY=a.xy;gl_Position=vec4(a.xy,0.,1.);uv=(m*vec4(a.zw,0.,1.)).xy;}",
            "#extension GL_OES_EGL_image_external : require\n"
                + "precision mediump float;varying vec2 uv;uniform samplerExternalOES tex;uniform vec3 detail;uniform float opening,restore;uniform sampler2D matte;uniform mat3 warp;varying mediump vec2 screenXY;"
                + " float gap(vec3 a,vec3 b){vec3 d=abs(a-b);return max(d.r,max(d.g,d.b));}"
                + " void guide(vec2 at,vec3 rgb,inout float best,inout float alpha){"
                + " vec4 v=texture2D(matte,at);float cost=gap(v.rgb,rgb)+.025;"
                + " if(cost<best&&cost<.135){best=cost;alpha=v.a;}}"
                + " void main(){vec4 p=texture2D(tex,uv);float opacity=1.;"
                + " if(restore>0.){vec3 q=warp*vec3(screenXY,1.);vec2 st=q.xy/max(.001,q.z);"
                + " if(q.z<=0.||max(abs(st.x),abs(st.y))>1.)discard;"
                + " vec2 pos=.5+.5*st;vec4 ref=texture2D(matte,pos);"
                // Refine a moving silhouette against this frame. Only use a
                // neighbour if its RGB match clearly beats the centre sample.
                + " float initial=gap(ref.rgb,p.rgb);"
                + " if(initial>.035){float best=initial;float a=ref.a;"
                + " vec2 dx=vec2(1.25/160.0,0.);"
                + " guide(pos+dx,p.rgb,best,a);guide(pos-dx,p.rgb,best,a);"
                + " guide(pos+dx.yx,p.rgb,best,a);guide(pos-dx.yx,p.rgb,best,a);"
                + " ref.a=mix(ref.a,a,smoothstep(.005,.07,initial-best));}"
                + " float peak=max(ref.r,max(ref.g,ref.b));vec3 d=abs(p.rgb-ref.rgb);"
                + " float tol=mix(.018,.095,smoothstep(.03,.65,peak));"
                + " float stable=1.-smoothstep(tol,tol*2.+.012,max(d.r,max(d.g,d.b)));"
                // Fully covered pixels must stay opaque even on textured walls
                // and lit windows. Only soften the uncertain silhouette edge.
                + " float core=smoothstep(.29,.70,ref.a);"
                + " float edgeAlpha=smoothstep(.12,.59,ref.a)*(.55+.45*stable);"
                + " float leaf=smoothstep(.036,.070,p.g-max(p.r,p.b));"
                + " float twig=smoothstep(.13,.26,ref.g-p.g)*smoothstep(.24,.56,ref.g);"
                + " opacity=max(max(core,edgeAlpha),max(leaf,twig));"
                // Ground has alpha 180/255. Restore it over aerial particles,
                // but leave it visible underneath the verified ground pass.
                + " if(restore>1.5)opacity*=smoothstep(.74,.94,ref.a);"
                + " else if(ref.a>.66)opacity=1.;"
                + " if(opacity<.002)discard;}if(detail.z>0.){"
                + " vec2 x=vec2(detail.x,0.),y=vec2(0.,detail.y);"
                + " vec3 avg=.25*(texture2D(tex,uv+x).rgb+texture2D(tex,uv-x).rgb"
                + " +texture2D(tex,uv+y).rgb+texture2D(tex,uv-y).rgb);"
                + " float edge=dot(p.rgb-avg,vec3(.299,.587,.114));"
                + " float gain=smoothstep(.018,.07,abs(edge))*smoothstep(.04,.22,dot(p.rgb,vec3(.299,.587,.114)));"
                + " p.rgb=clamp(p.rgb+clamp(.32*edge,-.026,.026)*gain*detail.z,0.,1.);}"
                + " if(opening<1.){float radial=length(screenXY)*.34;"
                + " p.rgb*=smoothstep(radial,radial+.52,opening);}gl_FragColor=vec4(p.rgb,opacity);}");
    lights=lightProgram();
    clouds=cloudProgram();gardenClouds=gardenCloudProgram();
    cameraA=glGetAttribLocation(camera,"a");cameraMatrix=glGetUniformLocation(camera,"m");
    cameraOpening=glGetUniformLocation(camera,"opening");cameraDetail=glGetUniformLocation(camera,"detail");
    lightLocations=new ParticleLocations(lights);cloudLocations=new ParticleLocations(clouds);gardenCloudLocations=new ParticleLocations(gardenClouds);
    glGenTextures(1, tmp, 0);
    texture = tmp[0];
    int ext = GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
    glBindTexture(ext, texture);
    glTexParameteri(ext, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(ext, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(ext, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(ext, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    glUseProgram(camera);
    restore=glGetUniformLocation(camera,"restore");transform=glGetUniformLocation(camera,"warp");
    glUniform1i(glGetUniformLocation(camera,"matte"),1);
    glActiveTexture(GL_TEXTURE1);
    glGenTextures(1,tmp,0);matte=tmp[0];glBindTexture(GL_TEXTURE_2D,matte);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,MASK_SIZE,MASK_SIZE,0,GL_RGBA,GL_UNSIGNED_BYTE,null);
    glActiveTexture(GL_TEXTURE0);
    image = new SurfaceTexture(texture);
    image.setDefaultBufferSize(cw, ch);
    input = new Surface(image);
  }

  void configureFrame(int w,int h,int rotation,int[] opt){
    framingGeneration++;skyResult=null;active=null;uploaded=null;nextMask=0;
    frame=new Framing(w,h,cameraWidth,cameraHeight,(rotation+90*opt[9])%360,cameraFocal,opt[8]==1,opt[10]==1);
    fx=frame.fx;fy=frame.fy;
    int[] size=ScreenLayout.recordSize(frame.width,frame.height,Quality.recordingEdge(Quality.level(opt)));
    vw=size[0];vh=size[1];
    quad.clear();quad.put(frame.corners);quad.flip();
  }

  void resizeScreen(int w,int h,int rotation,int[] opt,boolean recording){
    if(w<=0||h<=0)return;
    width=w;height=h;
    // Keep video projection and dimensions unchanged during a resize. The
    // onscreen viewport is fitted to the new window without stretching.
    if(!recording)configureFrame(w,h,rotation,opt);
  }

  HorizonMask horizon(int[] options,float[] physical,float horizontal,float vertical,long now){
    active=null;groundSample=null;groundView=null;
    int mode=HorizonMask.mode(options);
    boolean needGround=!GiantShow.solo(options)&&(GroundShow.active(options)||GroundEffects.enabled(options));
    final boolean gardenGuard=Presets.garden(options);
    HorizonMask manual=mode==HorizonMask.MANUAL?HorizonMask.manual(physical,horizontal,vertical,HorizonMask.offset(options)):null;
    if(mode!=HorizonMask.AUTO&&!needGround)return manual;
    SkyResult old=skyResult;
    if(old!=null&&old.generation!=framingGeneration)old=null;
    boolean moving=false;
    if(old!=null){
      float motion=Math.max(Math.abs(horizontal/old.fx-1),Math.abs(vertical/old.fy-1));
      for(int i=0;i<9;i++)motion=Math.max(motion,Math.abs(old.pose[i]-physical[i]));
      moving=motion>.035f;
    }
    if(now>=retryMaskAt&&!skyClosed&&!skyBusy&&(now>=nextMask||moving&&now-lastSample>=50000000L)){
      lastSample=now;
      int quality=Quality.level(options);
      nextMask=now+(quality==Quality.LOW?150000000L:quality==Quality.HIGH?66000000L:92000000L);
      try{
        current(screen);
        if(skyFbo==0){
          int[] ids=new int[1];
          glGenTextures(1,ids,0);skyTexture=ids[0];glBindTexture(GL_TEXTURE_2D,skyTexture);
          glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
          glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
          glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,MASK_SIZE,MASK_SIZE,0,GL_RGBA,GL_UNSIGNED_BYTE,null);
          glGenFramebuffers(1,ids,0);skyFbo=ids[0];glBindFramebuffer(GL_FRAMEBUFFER,skyFbo);
          glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,skyTexture,0);
          if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)throw new RuntimeException("sky FBO");
        }else glBindFramebuffer(GL_FRAMEBUFFER,skyFbo);
        glViewport(0,0,MASK_SIZE,MASK_SIZE);glDisable(GL_BLEND);
        glActiveTexture(GL_TEXTURE0);glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,texture);
        glUseProgram(camera);glUniform1f(restore,0);glUniform1f(cameraOpening,1);glUniform3f(cameraDetail,0,0,0);glUniformMatrix4fv(cameraMatrix,1,false,matrix,0);
        drawQuad(cameraA,quad,4,16);
        skyPixels.clear();glReadPixels(0,0,MASK_SIZE,MASK_SIZE,GL_RGBA,GL_UNSIGNED_BYTE,skyPixels);
        final byte[] tiny=new byte[MASK_SIZE*MASK_SIZE*4];skyPixels.position(0);skyPixels.get(tiny);
        final float[] sampled=physical.clone();
        final int generation=framingGeneration;
        final SkyResult prior=old;
        skyBusy=true;
        skyWorker.execute(()->{
          try{
            boolean featureless=Foreground.featurelessLowLight(tiny,MASK_SIZE)||gardenGuard&&Foreground.gardenAmbiguousLowLight(tiny,MASK_SIZE);
            ByteBuffer pixels=featureless?null:Foreground.estimate(tiny,MASK_SIZE,sampled[6]*Math.signum(horizontal),sampled[7]);
            boolean related=prior!=null&&prior.pixels!=null&&now-prior.time<320000000L&&prior.matches(sampled,horizontal,vertical,now);
            float[] alignment=new float[9];
            if(related)Foreground.warp(alignment,prior.pose,prior.fx,prior.fy,sampled,horizontal,vertical);
            byte[] confidence=pixels==null?null:Foreground.stabilize(pixels,MASK_SIZE,
                related?prior.pixels:null,related?prior.confidence:null,alignment);
            GroundPlane floor=needGround?GroundPlane.sample(tiny,pixels,MASK_SIZE,sampled,horizontal,vertical):null;
            if(floor!=null)floor.mark(pixels);
            // Bridge one missed sample without extending the old timestamp.
            if(pixels==null&&!featureless&&related&&now-prior.time<215000000L){
              // Drop station permissions immediately, even when keeping an
              // aerial mask through a single inconclusive camera sample.
              SkyResult held=new SkyResult(prior.pixels,prior.pose,prior.fx,prior.fy,prior.time,generation);
              held.confidence=prior.confidence;
              if(!skyClosed&&generation==framingGeneration)skyResult=held;
              return;
            }
            SkyResult result=new SkyResult(pixels,sampled,horizontal,vertical,now,generation);
            result.confidence=confidence;result.floor=floor;
            if(floor!=null&&related&&prior.floor!=null){
              result.previous=prior.floor;result.previousPose=prior.pose;
              result.previousX=prior.fx;result.previousY=prior.fy;
            }
            if(!skyClosed&&generation==framingGeneration)skyResult=result;
          }catch(RuntimeException e){android.util.Log.w("Sky","Skyline estimate skipped",e);}
          finally{skyBusy=false;}
        });
      }catch(RuntimeException e){
        // Rebuild a failed sampling target instead of losing AUTO until restart.
        retryMaskAt=now+500000000L;skyBusy=false;
        if(skyFbo!=0)glDeleteFramebuffers(1,new int[]{skyFbo},0);
        if(skyTexture!=0)glDeleteTextures(1,new int[]{skyTexture},0);
        skyFbo=skyTexture=0;
        android.util.Log.w("Sky","Skyline sampling will retry",e);
      }
      finally{glBindFramebuffer(GL_FRAMEBUFFER,0);}
    }
    SkyResult latest=skyResult;
    if(latest!=null&&latest.pixels!=null&&latest.generation==framingGeneration&&now-latest.time<560000000L&&latest.matches(physical,horizontal,vertical,now)){
      if(mode==HorizonMask.AUTO)active=latest;
      Foreground.warp(warp,latest.pose,latest.fx,latest.fy,physical,horizontal,vertical);
      if(needGround&&latest.previous!=null&&now-latest.time<240000000L){
        float[] priorWarp=new float[9];
        Foreground.warp(priorWarp,latest.previousPose,latest.previousX,latest.previousY,physical,horizontal,vertical);
        groundSample=latest;
        groundView=new GroundPlane.View(latest.floor,warp,latest.previous,priorWarp);
      }
    }
    return manual;
  }

  Foreground.View foreground(){return active==null?null:new Foreground.View(active.pixels,MASK_SIZE,warp);}

  private static void attr(int loc, FloatBuffer b, int offset, int size, int stride) {
    b.position(offset);
    glEnableVertexAttribArray(loc);
    glVertexAttribPointer(loc, size, GL_FLOAT, false, stride, b);
  }

  // Each draw explicitly owns its vertex-array state. Keep the rendering
  // contract identical across camera, preview and the alternate EGL surface.
  static void drawQuad(int loc, FloatBuffer buffer, int size, int stride) {
    glBindBuffer(GL_ARRAY_BUFFER,0);
    try {
      attr(loc,buffer,0,size,stride);
      glDrawArrays(GL_TRIANGLE_STRIP,0,4);
    } finally {
      glDisableVertexAttribArray(loc);
    }
  }

  static void drawPointBuffer(ParticleLocations locations, FloatBuffer buffer, int first, int count) {
    glBindBuffer(GL_ARRAY_BUFFER,0);
    try {
      attr(locations.a,buffer,0,3,32);
      attr(locations.rgb,buffer,3,3,32);
      attr(locations.delta,buffer,6,2,32);
      glDrawArrays(GL_POINTS,first,count);
    } finally {
      glDisableVertexAttribArray(locations.a);
      glDisableVertexAttribArray(locations.rgb);
      glDisableVertexAttribArray(locations.delta);
    }
  }

  void clip(int location,HorizonMask mask,boolean video,int w,int h){
    if(mask==null||!mask.manual){glUniform3f(location,0,0,0);return;}
    int left=video?0:(width-w)/2,bottom=video?0:(height-h)/2;
    float x=2*mask.a/w,y=2*mask.b/h;
    glUniform3f(location,x,y,mask.c-mask.a-mask.b-left*x-bottom*y);
  }

  void draw(boolean video, Show show, int n, long ns) {
    EGLSurface target = video ? record : screen;
    current(target);
    int[] fit=ScreenLayout.fit(width,height,frame.width,frame.height);
    int w = video ? vw : fit[0], h=video?vh:fit[1];
    glClearColor(0, 0, 0, 1);
    glClear(GL_COLOR_BUFFER_BIT);
    glViewport(
        video ? 0 : (width - w) / 2,
        video ? 0 : (height - h) / 2,
        w,
        h);
    glDisable(GL_BLEND);
    glUseProgram(camera);
    glUniform1f(restore,0);glUniform1f(cameraOpening,reveal);
    glUniform3f(cameraDetail,1f/cameraWidth,1f/cameraHeight,detail);
    glActiveTexture(GL_TEXTURE0);glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,texture);
    glUniformMatrix4fv(cameraMatrix, 1, false, matrix, 0);
    drawQuad(cameraA,quad,4,16);
    if(show!=null){
      int gp=show.groundPoints,gs=show.groundSmoke;
      if(n>gp||show.smokeCount>gs){
        particles(show,gp,n-gp,gs,show.smokeCount-gs,false,video,w,h);
        if(active!=null&&reveal>0)restoreCamera(active,false);
      }
      if(gp>0||gs>0){
        particles(show,0,gp,0,gs,true,video,w,h);
        if(groundSample!=null)restoreCamera(groundSample,true);
      }
    }
    if (video) EGLExt.eglPresentationTimeANDROID(display, target, ns);
    if (!eglSwapBuffers(display, target)) throw new RuntimeException("显示中断");
  }

  void particles(Show show,int first,int n,int smokeStart,int smoke,boolean ground,boolean video,int w,int h){
    if(!ground&&show.gardenActive()){
      GardenAtmosphere.Layers g=show.gardenLayers;
      particlesLegacy(show,first,g.firstSpark-first,smokeStart,g.firstCloud-smokeStart,false,video,w,h);
      glUseProgram(gardenClouds);clip(gardenCloudLocations.clip,show.horizon,video,w,h);
      glUseProgram(lights);clip(lightLocations.clip,show.horizon,video,w,h);
      gardenDraw(g,gardenClouds,gardenCloudLocations,lights,lightLocations,w,brightness);
      return;
    }
    particlesLegacy(show,first,n,smokeStart,smoke,ground,video,w,h);
  }
  static void gardenDraw(GardenAtmosphere.Layers g,int clouds,ParticleLocations cl,int lights,ParticleLocations ll,int w,float brightness){
    glEnable(GL_BLEND);
    for(int band=0;band<g.bandCount;band++){
      if(g.cloudCount[band]>0){
        glUseProgram(clouds);glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
        glUniform1f(cl.w,w*.5f);glUniform1f(cl.fade,brightness);drawPointBuffer(cl,g.clouds,g.cloudStart[band],g.cloudCount[band]);
      }
      if(g.sparkCount[band]>0){
        glUseProgram(lights);glBlendColor(0,0,0,brightness);glBlendFunc(GL_CONSTANT_ALPHA,GL_ONE);
        glUniform1f(ll.w,w*.5f);drawPointBuffer(ll,g.sparks,g.sparkStart[band],g.sparkCount[band]);
      }
    }
  }
  void particlesLegacy(Show show,int first,int n,int smokeStart,int smoke,boolean ground,boolean video,int w,int h){
    if(smoke>0){
      // Demo-only fade: preview has no second draw on an encoder surface.
      if(brightness<1)for(int i=6+smokeStart*8;i<(smokeStart+smoke)*8;i+=8)
        show.smokePoints.put(i,show.smokePoints.get(i)*brightness);
      glEnable(GL_BLEND);glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
      glUseProgram(clouds);
      clip(cloudLocations.clip,ground?null:show.horizon,video,w,h);
      glUniform1f(cloudLocations.w,w*.5f);
      drawPointBuffer(cloudLocations,show.smokePoints,smokeStart,smoke);
    }
    if (n > 0) {
      if(show.cinemaGlowAllowed()&&show.cinema.glow()){
        if(video&&cinemaGlowVideo==null)cinemaGlowVideo=new CinematicGlowLayer();
        if(!video&&cinemaGlow==null)cinemaGlow=new CinematicGlowLayer();
        CinematicGlowLayer layer=video?cinemaGlowVideo:cinemaGlow;
        if(layer.draw(lights,lightLocations,show.points,first,n,
            video?0:(width-w)/2,video?0:(height-h)/2,w,h,ground?null:show.horizon,
            brightness,show.cinema.glowStrength()))return;
      }
      glEnable(GL_BLEND);
      glBlendColor(0,0,0,brightness);
      glBlendFunc(GL_CONSTANT_ALPHA, GL_ONE);
      glUseProgram(lights);
      clip(lightLocations.clip,ground?null:show.horizon,video,w,h);
      glUniform1f(lightLocations.w, w * .5f);
      drawPointBuffer(lightLocations,show.points,first,n);
    }
  }

  void restoreCamera(SkyResult sample,boolean ground){
      glUseProgram(camera);
      if(sample!=uploaded){
        glActiveTexture(GL_TEXTURE1);glBindTexture(GL_TEXTURE_2D,matte);
        glTexSubImage2D(GL_TEXTURE_2D,0,0,0,MASK_SIZE,MASK_SIZE,GL_RGBA,GL_UNSIGNED_BYTE,sample.pixels);
        glActiveTexture(GL_TEXTURE0);uploaded=sample;
      }
      glEnable(GL_BLEND);glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
      glUniformMatrix3fv(transform,1,false,warp,0);glUniform1f(restore,ground?2:1);
      drawQuad(cameraA,quad,4,16);
      glUniform1f(restore,0);
    }

  boolean cinematicGlowUsed(boolean video){
    CinematicGlowLayer layer=video?cinemaGlowVideo:cinemaGlow;
    return layer!=null&&layer.used;
  }
  String cinematicGlowMode(boolean video){
    CinematicGlowLayer layer=video?cinemaGlowVideo:cinemaGlow;
    return layer==null?"direct:not-requested":layer.mode();
  }
  void detach() {
    current(screen);
    if (record != null) {
      eglDestroySurface(display, record);
      record = null;
    }
  }

  void close() {
    if(cinemaGlow!=null){cinemaGlow.close();cinemaGlow=null;}
    if(cinemaGlowVideo!=null){cinemaGlowVideo.close();cinemaGlowVideo=null;}
    skyClosed=true;skyWorker.shutdownNow();
    input.release();
    image.release();
    eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    if (record != null) eglDestroySurface(display, record);
    eglDestroySurface(display, screen);
    eglDestroyContext(display, context);
    eglReleaseThread();
    eglTerminate(display);
  }
}
