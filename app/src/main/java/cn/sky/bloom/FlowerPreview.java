package cn.sky.bloom;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import javax.microedition.khronos.opengles.GL10;
import javax.microedition.khronos.egl.EGLConfig;
import static android.opengl.GLES20.*;

/** Silent, isolated one-flower preview. Uses the same Show and light shader as the AR scene. */
final class FlowerPreview extends GLSurfaceView {
  private final Handler ui=new Handler(Looper.getMainLooper());
  private boolean attached,playing,enabled=true;
  private final Demo renderer;
  private final Runnable tick=new Runnable(){public void run(){
    if(!playing)return;requestRender();ui.postDelayed(this,33);
  }};
  FlowerPreview(Context c,int[] options,int flower){
    super(c);
    setEGLContextClientVersion(2);
    renderer=new Demo(FlowerInfo.previewOptions(options,flower),flower);
    setRenderer(renderer);
    setRenderMode(RENDERMODE_WHEN_DIRTY);
    setContentDescription("单朵烟花动态预览，自动循环");
  }
  @Override protected void onAttachedToWindow(){super.onAttachedToWindow();attached=true;if(enabled)start();}
  @Override protected void onDetachedFromWindow(){stop();attached=false;super.onDetachedFromWindow();}
  void suspend(){enabled=false;stop();}
  void resumePreview(){enabled=true;if(attached)start();}
  private void start(){
    if(playing)return;
    super.onResume();playing=true;ui.post(tick);
  }
  private void stop(){
    if(!playing)return;
    playing=false;ui.removeCallbacks(tick);super.onPause();
  }
  void replay(){queueEvent(()->renderer.reset());requestRender();}
  static final class Demo implements Renderer {
    final int[] options;final int id;
    Show show;float[] pose;float fx,fy,startAt,duration;
    long start;int program,width=1,height=1;
    Demo(int[] options,int id){this.options=options;this.id=id;}
    void reset(){
      pose=Show.upright(0,Show.elevation(options));
      show=new Show(options,pose,null);
      show.random.setSeed(6031L+id*11);
      fx=2.35f;fy=fx*width/Math.max(1f,height);
      show.frame(0,pose,fx,fy);
      show.next=Float.MAX_VALUE;
      Show.Shell h=show.shells.get(0);
      float fit=.88f*(float)Math.sqrt(Math.max(1,h.distance*h.distance-h.radius*h.radius))/Math.max(1,h.radius);
      fx=Math.min(fx,fit*Math.min(1f,height/(float)width));fy=fx*width/Math.max(1f,height);
      startAt=Math.max(0,h.time-.65f);
      duration=h.time-startAt+h.life+.35f;
      start=SystemClock.elapsedRealtimeNanos();
    }
    @Override public void onSurfaceCreated(GL10 gl,EGLConfig config){
      program=Lens.lightProgram();
      glClearColor(.016f,.028f,.068f,1);glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);
    }
    @Override public void onSurfaceChanged(GL10 gl,int w,int h){width=w;height=h;glViewport(0,0,w,h);reset();}
    @Override public void onDrawFrame(GL10 gl){
      if(show==null)reset();
      float time=(SystemClock.elapsedRealtimeNanos()-start)*1e-9f;
      if(time>=duration){reset();time=0;}
      int count=show.frame(startAt+time,pose,fx,fy);
      glClear(GL_COLOR_BUFFER_BIT);glUseProgram(program);
      glUniform1f(glGetUniformLocation(program,"w"),width*.5f);
      if(count>0){
        Lens.attr(program,"a",show.points,0,3,32);
        Lens.attr(program,"rgb",show.points,3,3,32);
        Lens.attr(program,"delta",show.points,6,2,32);
        glDrawArrays(GL_POINTS,0,count);
      }
    }
  }
}
