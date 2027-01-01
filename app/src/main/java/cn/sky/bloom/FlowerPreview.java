package cn.sky.bloom;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import javax.microedition.khronos.opengles.GL10;
import javax.microedition.khronos.egl.EGLConfig;
import static android.opengl.GLES20.*;

/** Isolated one-flower preview. The optional audition shares the scene timing and shader. */
final class FlowerPreview extends GLSurfaceView {
  private final Handler ui=new Handler(Looper.getMainLooper());
  private volatile boolean attached,playing,enabled=true;
  private final Context app;
  private final int volume;
  private final Demo renderer;
  private final Runnable tick=new Runnable(){public void run(){
    if(!playing)return;requestRender();ui.postDelayed(this,33);
  }};
  FlowerPreview(Context c,int[] options,int flower,SparkArt art){
    super(c);
    app=c.getApplicationContext();volume=options[6];
    setEGLContextClientVersion(2);
    renderer=new Demo(NewYear.previewID(flower)?NewYear.preview(options,flower):GiantShow.previewID(flower)?GiantShow.preview(options,flower):flower<0?GroundShow.preview(options,-flower-1):FlowerInfo.previewOptions(options,flower),flower,volume);
    renderer.art=art;
    if(art!=null)renderer.options[10]=0;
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
    playing=false;ui.removeCallbacks(tick);renderer.stopAudio();super.onPause();
  }
  void replay(){queueEvent(()->renderer.reset(null));requestRender();}
  void stopAudio(){renderer.stopAudio();}
  void listen(){
    if(volume==0){android.widget.Toast.makeText(getContext(),"烟花音效已关闭，可先在设置里开启。",android.widget.Toast.LENGTH_SHORT).show();return;}
    queueEvent(()->{
      if(!playing||!attached||!enabled)return;
      Sound audio=null;
      try{
        audio=new Sound(app,renderer.options);
        if(!playing||!attached||!enabled){audio.close();return;}
        audio.prepare();audio.awaitReady(250);
        if(!playing||!attached||!enabled){audio.close();return;}
        renderer.reset(audio);
      }catch(Exception e){if(audio!=null)audio.close();android.util.Log.w("Sky","花型试听不可用",e);}
    });
    requestRender();
  }
  static final class Demo implements Renderer {
    SparkArt art;
    final int[] options;final int id,volume;
    volatile Sound audition;
    Show show;float[] pose;float fx,fy,startAt,duration;
    long start;int program,width=1,height=1;
    Lens.ParticleLocations locations,cloudLocations;int cloudProgram;
    Demo(int[] options,int id,int volume){this.options=options;this.id=id;this.volume=volume;}
    synchronized void stopAudio(){Sound old=audition;audition=null;if(old!=null)old.close();}
    synchronized void reset(Sound audio){
      stopAudio();
      options[6]=audio==null?0:volume;
      audition=audio;
      pose=Show.upright(0,Show.elevation(options));
      show=new Show(options,pose,null);
      if(art!=null)show.previewDesign=art;
      show.random.setSeed(6031L+id*11);
      fx=2.35f;fy=fx*width/Math.max(1f,height);
      if(NewYear.previewID(id)){
        show.sound=audio;startAt=0;duration=NewYear.duration[id-NewYear.BASE];
        start=SystemClock.elapsedRealtimeNanos();if(audio!=null)audio.startAt(start);return;
      }
      if(GiantShow.previewID(id)){
        show.sound=audio;show.frame(0,pose,fx,fy);startAt=0;duration=show.giant.endTime()+.35f;
        start=SystemClock.elapsedRealtimeNanos();if(audio!=null)audio.startAt(start);return;
      }
      if(id<0){
        fx=Math.min(3f,4.3f*height/Math.max(1f,width));fy=fx*width/Math.max(1f,height);
        show.sound=audio;startAt=0;duration=4.5f;
        start=SystemClock.elapsedRealtimeNanos();
        if(audio!=null)audio.startAt(start);
        return;
      }
      show.frame(0,pose,fx,fy);
      show.next=Float.MAX_VALUE;
      Show.Shell h=show.shells.get(0);
      float fit=.88f*(float)Math.sqrt(Math.max(1,h.distance*h.distance-h.radius*h.radius))/Math.max(1,h.radius);
      fx=Math.min(fx,fit*Math.min(1f,height/(float)width));fy=fx*width/Math.max(1f,height);
      startAt=Math.max(0,h.time-.65f);
      duration=h.time-startAt+h.life+.35f;
      if(audio!=null){
        show.sound=audio;show.audioOffset=startAt;
        duration=Math.max(duration,h.time-startAt+AudioTiming.travel(options,h.distance)+h.audioProfile.lastDelay+3.5f);
      }
      start=SystemClock.elapsedRealtimeNanos();
      if(audio!=null)audio.startAt(start);
    }
    CinematicGlowLayer cinemaGlow;
    long lastFrame;
    @Override public void onSurfaceCreated(GL10 gl,EGLConfig config){
      cinemaGlow=null;lastFrame=0;
      program=Lens.lightProgram();locations=new Lens.ParticleLocations(program);
      if(NewYear.previewID(id)&&id-NewYear.BASE>=NewYear.RAINBOW_FIRST){cloudProgram=Lens.gardenCloudProgram();cloudLocations=new Lens.ParticleLocations(cloudProgram);}
      glClearColor(.016f,.028f,.068f,1);glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);
    }
    @Override public void onSurfaceChanged(GL10 gl,int w,int h){width=w;height=h;glViewport(0,0,w,h);reset(null);}
    @Override public void onDrawFrame(GL10 gl){
      if(show==null)reset(null);
      long frameStart=SystemClock.elapsedRealtimeNanos();
      long delta=frameStart-lastFrame;lastFrame=frameStart;
      float time=(frameStart-start)*1e-9f;
      if(time>=duration){reset(null);time=0;}
      int count=show.frame(startAt+time,pose,fx,fy);
      glClear(GL_COLOR_BUFFER_BIT);
      if(show.gardenActive()&&cloudLocations!=null){
        glUseProgram(cloudProgram);glUniform3f(cloudLocations.clip,0,0,1);
        glUseProgram(program);glUniform3f(locations.clip,0,0,1);
        Lens.gardenDraw(show.gardenLayers,cloudProgram,cloudLocations,program,locations,width,1);
      }else{
      if(cloudLocations!=null&&show.smokeCount>0){
        glUseProgram(cloudProgram);glUniform1f(cloudLocations.w,width*.5f);
        glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
        Lens.drawPointBuffer(cloudLocations,show.smokePoints,0,show.smokeCount);
        glBlendFunc(GL_ONE,GL_ONE);
      }
      glUseProgram(program);
      glUniform1f(locations.w,width*.5f);
      if(count>0){
        boolean composited=false;
        if(show.cinemaGlowAllowed()&&show.cinema.glow()){
          if(cinemaGlow==null)cinemaGlow=new CinematicGlowLayer();
          composited=cinemaGlow.draw(program,locations,show.points,0,count,0,0,width,height,null,1,show.cinema.glowStrength());
        }
        if(!composited){glUseProgram(program);glUniform1f(locations.w,width*.5f);Lens.drawPointBuffer(locations,show.points,0,count);}
      }
      }
      if(show.cinema.enabled){
        show.reportCinematicCost(SystemClock.elapsedRealtimeNanos()-frameStart,delta);
      }
      Sound audio=audition;if(audio!=null)audio.commitFrame(time);
    }
  }
}
