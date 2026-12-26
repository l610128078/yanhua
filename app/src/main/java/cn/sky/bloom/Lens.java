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
  int camera, lights, clouds, texture, width, height, vw, vh;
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

  static int lightProgram(){
    int lights =
        program(
            "attribute vec3 a; attribute vec3 rgb; attribute vec2 delta; uniform float w; varying"
                + " mediump vec3 c; varying mediump vec2 axis; varying mediump float fog; void"
                + " main(){"
                + " gl_Position=vec4(a.xy,0.,1.);axis=delta;gl_PointSize=clamp(abs(a.z)*w*(1.+length(delta)),1.3,400.);c=rgb;fog=step(a.z,0.);}",
            "precision mediump float; varying mediump vec3 c;varying mediump vec2 axis; varying"
                + " mediump float fog; void main(){vec2"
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
    width = w;
    height = h;
    frame =
        new Framing(w, h, cw, ch, (rotation + 90 * opt[9]) % 360, focal, opt[8] == 1, opt[10] == 1);
    fx = frame.fx;
    fy = frame.fy;
    vh = 1280;
    vw = Math.max(320, Math.round(vh * frame.width / (float) frame.height / 16) * 16);
    if (vw > 1280) {
      vh = Math.round(1280f * frame.height / frame.width / 16) * 16;
      vw = 1280;
    }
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
            "attribute vec4 a;uniform mat4 m;varying vec2 uv;void"
                + " main(){gl_Position=vec4(a.xy,0.,1.);uv=(m*vec4(a.zw,0.,1.)).xy;}",
            "#extension GL_OES_EGL_image_external : require\n"
                + "precision mediump float;varying vec2 uv;uniform samplerExternalOES tex;void"
                + " main(){gl_FragColor=texture2D(tex,uv);}");
    lights=lightProgram();
    clouds=program(
      "attribute vec3 a;attribute vec3 rgb;attribute vec2 delta;uniform float w;varying vec3 c;varying vec2 v;void main(){gl_Position=vec4(a.xy,0.,1.);gl_PointSize=clamp(a.z*w,2.,400.);c=rgb;v=delta;}",
      "precision mediump float;varying vec3 c;varying vec2 v;void main(){vec2 d=2.*gl_PointCoord-1.;float r=dot(d,d);float noise=.72+.14*sin(d.x*10.+v.y*15.)*sin(d.y*13.-v.y*8.)+.14*cos((d.x+d.y)*16.);float a=max(0.,1.-r);gl_FragColor=vec4(c,v.x*a*a*noise);}");
    glGenTextures(1, tmp, 0);
    texture = tmp[0];
    int ext = GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
    glBindTexture(ext, texture);
    glTexParameteri(ext, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(ext, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(ext, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(ext, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    image = new SurfaceTexture(texture);
    image.setDefaultBufferSize(cw, ch);
    input = new Surface(image);
    quad.put(frame.corners);
    quad.flip();
  }

  static void attr(int p, String name, FloatBuffer b, int offset, int size, int stride) {
    int loc = glGetAttribLocation(p, name);
    b.position(offset);
    glEnableVertexAttribArray(loc);
    glVertexAttribPointer(loc, size, GL_FLOAT, false, stride, b);
  }

  void draw(boolean video, Show show, int n, long ns) {
    EGLSurface target = video ? record : screen;
    current(target);
    int w = video ? vw : frame.width;
    glClearColor(0, 0, 0, 1);
    glClear(GL_COLOR_BUFFER_BIT);
    glViewport(
        video ? 0 : (width - w) / 2,
        video ? 0 : (height - frame.height) / 2,
        w,
        video ? vh : frame.height);
    glDisable(GL_BLEND);
    glUseProgram(camera);
    glUniformMatrix4fv(glGetUniformLocation(camera, "m"), 1, false, matrix, 0);
    attr(camera, "a", quad, 0, 4, 16);
    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    if(show!=null&&show.smokeCount>0){
      glEnable(GL_BLEND);glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
      glUseProgram(clouds);
      glUniform1f(glGetUniformLocation(clouds,"w"),w*.5f);
      attr(clouds,"a",show.smokePoints,0,3,32);
      attr(clouds,"rgb",show.smokePoints,3,3,32);
      attr(clouds,"delta",show.smokePoints,6,2,32);
      glDrawArrays(GL_POINTS,0,show.smokeCount);
    }
    if (n > 0) {
      glEnable(GL_BLEND);
      glBlendFunc(GL_ONE, GL_ONE);
      glUseProgram(lights);
      glUniform1f(glGetUniformLocation(lights, "w"), w * .5f);
      attr(lights, "a", show.points, 0, 3, 32);
      attr(lights, "rgb", show.points, 3, 3, 32);
      attr(lights, "delta", show.points, 6, 2, 32);
      glDrawArrays(GL_POINTS, 0, n);
    }
    if (video) EGLExt.eglPresentationTimeANDROID(display, target, ns);
    if (!eglSwapBuffers(display, target)) throw new RuntimeException("显示中断");
  }

  void detach() {
    current(screen);
    if (record != null) {
      eglDestroySurface(display, record);
      record = null;
    }
  }

  void close() {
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
