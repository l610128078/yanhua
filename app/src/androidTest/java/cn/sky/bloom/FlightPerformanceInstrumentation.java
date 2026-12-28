package cn.sky.bloom;

import android.app.Instrumentation;
import android.content.Context;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.os.Bundle;
import android.os.Debug;
import android.os.PowerManager;
import android.os.SystemClock;
import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;

/**
 * Standalone registration target for the integrator's existing runner.
 * Measures the ACTUAL baseline virtual scene on a GLES pbuffer, with frame
 * pacing, render/submit wall time, and separate glFinish wait. The latter is
 * synchronization latency, NOT a GPU elapsed-query reading. The pure budget
 * model is fed these measurements, but the baseline renderer does not yet
 * apply new budgets. This is not a real-phone or 1080p encoder benchmark.
 */
public final class FlightPerformanceInstrumentation {
  private static final int FPS=30, FRAMES=120;
  private static final long PERIOD=1_000_000_000L/FPS;
  private static void require(boolean b,String reason){if(!b)throw new AssertionError(reason);}
  private static void glOk(String where){int e=glGetError();require(e==GL_NO_ERROR,where+" GL error "+e);}

  /** Call from instrumentation thread, only when it owns no EGL context. */
  public static void run(Instrumentation instrument)throws InterruptedException{
    String summary=run(instrument.getTargetContext());
    Bundle b=new Bundle();
    b.putString("stream","\n"+summary+"\nSKYBLOOM_FPV_PERF_INSTRUMENTED_PASS actual baseline GLES pbuffer metrics; adaptive budget not connected, GPU elapsed unknown, device/recording QA pending\n");
    instrument.sendStatus(0,b);
  }

  public static String run(Context context)throws InterruptedException{return run(context,FRAMES);}

  /** Optional manually scheduled longer diagnostic (up to ten minutes per orientation).
   * Default CI remains the short smoke; lab or device owner chooses frame count. */
  public static String run(Context context,int frames)throws InterruptedException{
    require(frames>=FRAMES&&frames<=18_000,"invalid diagnostic frame count");
    require(eglGetCurrentContext().equals(EGL_NO_CONTEXT),"performance harness must own its EGL context");
    EGLDisplay display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
    require(!display.equals(EGL_NO_DISPLAY),"EGL display unavailable");
    int[] version=new int[2];
    require(eglInitialize(display,version,0,version,1),"EGL initialization");
    EGLContext glContext=EGL_NO_CONTEXT;
    try{
      require(eglBindAPI(EGL_OPENGL_ES_API),"EGL bind ES");
      int[] attrs={EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_PBUFFER_BIT,
          EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_NONE};
      EGLConfig[] configs=new EGLConfig[1];int[] count=new int[1];
      require(eglChooseConfig(display,attrs,0,configs,0,1,count,0)&&count[0]>0,"pbuffer configuration");
      glContext=eglCreateContext(display,configs[0],EGL_NO_CONTEXT,
          new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
      require(!glContext.equals(EGL_NO_CONTEXT),"GLES2 context");
      // Draw both orientations as independent sessions; record rather than
      // assert minimum frame speed or heat level on unknown CI hardware.
      String landscape=measure(context,display,configs[0],glContext,640,360,frames);
      String portrait=measure(context,display,configs[0],glContext,360,640,frames);
      return landscape+"\n"+portrait;
    }finally{
      eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
      if(!glContext.equals(EGL_NO_CONTEXT))eglDestroyContext(display,glContext);
      eglTerminate(display);
      EGL14.eglReleaseThread();
    }
  }

  private static String measure(Context context,EGLDisplay display,EGLConfig config,
      EGLContext glContext,int width,int height,int frames)throws InterruptedException{
    EGLSurface surface=eglCreatePbufferSurface(display,config,
        new int[]{EGL_WIDTH,width,EGL_HEIGHT,height,EGL_NONE},0);
    require(!surface.equals(EGL_NO_SURFACE),"pbuffer not allocated");
    int program=0;
    try{
      require(eglMakeCurrent(display,surface,surface,glContext),"makeCurrent");
      int[] actualW=new int[1],actualH=new int[1];
      require(eglQuerySurface(display,surface,EGL_WIDTH,actualW,0)
          &&eglQuerySurface(display,surface,EGL_HEIGHT,actualH,0)
          &&actualW[0]==width&&actualH[0]==height,"pbuffer size");
      int[] options=Options.def.clone();
      options[6]=0; // Explicitly muted; no microphone, camera or media import.
      options[Quality.KEY]=Quality.STANDARD;
      Flight flight=new Flight(options);
      flight.show.random.setSeed(731);
      FlightQuality budgetModel=new FlightQuality(FlightQuality.STANDARD,FPS);
      PowerManager power=(PowerManager)context.getSystemService(Context.POWER_SERVICE);
      program=Lens.lightProgram();
      BaySky bay=new BaySky();
      Lens.ParticleLocations locations=new Lens.ParticleLocations(program);
      glViewport(0,0,width,height);glClearColor(.016f,.028f,.068f,1);
      glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);
      glOk("setup");
      // No device classification assumption: the same harness can run in an emulator
      // or on a phone. Report exact dimensions, elapsed metrics, thermal/heap availability.
      long previous=-1,syncSum=0,syncPeak=0,maxJava=0,maxNative=0;
      int visibleFrames=0,budgetChanges=0,peakPoints=0;
      Runtime runtime=Runtime.getRuntime();
      for(int frame=0;frame<frames;frame++){
        long begin=SystemClock.elapsedRealtimeNanos();
        long interval=previous<0?FlightQuality.UNKNOWN:begin-previous;
        previous=begin;
        // Fixed fictional time step keeps the scene identical despite actual
        // timing variations. Measured wall interval does not drive the scene.
        flight.step(1f/FPS,0,0,0,0);
        int points=flight.render(width/(float)height);
        glClear(GL_COLOR_BUFFER_BIT);
        bay.draw(flight);
        glUseProgram(program);
        glUniform1f(locations.w,width*.5f);
        if(points>0){
          Lens.attr(locations.a,flight.show.points,0,3,32);
          Lens.attr(locations.rgb,flight.show.points,3,3,32);
          Lens.attr(locations.delta,flight.show.points,6,2,32);
          glDrawArrays(GL_POINTS,0,points);
          visibleFrames++;peakPoints=Math.max(peakPoints,points);
        }
        long submitted=SystemClock.elapsedRealtimeNanos();
        glFinish();
        long completed=SystemClock.elapsedRealtimeNanos();
        long sync=completed-submitted;
        syncSum+=sync;syncPeak=Math.max(syncPeak,sync);
        glOk("draw");
        int thermal=FlightQuality.THERMAL_UNKNOWN;
        long javaHeap=FlightQuality.UNKNOWN,nativeHeap=FlightQuality.UNKNOWN;
        if(frame%FPS==0||frame==frames-1){
          javaHeap=runtime.totalMemory()-runtime.freeMemory();
          nativeHeap=Debug.getNativeHeapAllocatedSize();
          maxJava=Math.max(maxJava,javaHeap);maxNative=Math.max(maxNative,nativeHeap);
          if(power!=null)try{thermal=power.getCurrentThermalStatus();}catch(RuntimeException unavailable){
            thermal=FlightQuality.THERMAL_UNKNOWN;
          }
        }
        // glFinish wait is printed separately and must NEVER populate gpuElapsedNs.
        if(budgetModel.observe(begin,interval,submitted-begin,FlightQuality.UNKNOWN,javaHeap,nativeHeap,thermal))
          budgetChanges++;
        long wait=PERIOD-(SystemClock.elapsedRealtimeNanos()-begin);
        if(wait>0)TimeUnit.NANOSECONDS.sleep(wait);
      }
      // Exercise readback outside timing sample (alpha clear/draw output proves a real target).
      ByteBuffer pixel=ByteBuffer.allocateDirect(4);glReadPixels(width/2,height/2,1,1,GL_RGBA,GL_UNSIGNED_BYTE,pixel);
      glOk("readback");
      require((pixel.get(3)&255)>0&&visibleFrames>0&&peakPoints<=70000,"actual rendered scene");
      FlightQuality.Metrics m=budgetModel.metrics();
      require(m.sampleCount==frames&&m.cpuCount==frames&&m.intervalCount>0&&m.gpuCount==0,
          "measurement accounting");
      require(m.lastJavaHeapBytes>0&&m.peakJavaHeapBytes==maxJava&&m.firstJavaHeapBytes>0
          &&m.lastNativeHeapBytes>=0&&m.peakNativeHeapBytes==maxNative&&m.firstNativeHeapBytes>=0,"heap accounting");
      require(m.peakThermalStatus>=-1&&m.peakThermalStatus<=6,"thermal reading");
      return String.format(Locale.ROOT,
          "FPV diagnostic pbuffer=%dx%d target=%dfps frames=%d particleFrames=%d peakPoints=%d intervalMs(mean/peak)=%.2f/%.2f cpuSubmitWallMs(mean/peak)=%.2f/%.2f glFinishWaitMs(mean/peak)=%.2f/%.2f gpuElapsed=UNAVAILABLE estimatedMissed=%d javaHeap(first/last/peak)=%d/%d/%d nativeHeap(first/last/peak)=%d/%d/%d thermalSamples=%d thermalPeak=%d observedBudgetChanges=%d stage=%d (not applied)",
          width,height,FPS,frames,visibleFrames,peakPoints,m.meanIntervalNs/1e6,m.peakIntervalNs/1e6,
          m.meanCpuNs/1e6,m.peakCpuNs/1e6,syncSum/(frames*1e6),syncPeak/1e6,
          m.estimatedMissedFrames,m.firstJavaHeapBytes,m.lastJavaHeapBytes,m.peakJavaHeapBytes,
          m.firstNativeHeapBytes,m.lastNativeHeapBytes,m.peakNativeHeapBytes,
          m.thermalSampleCount,m.peakThermalStatus,budgetChanges,budgetModel.budget().stage);
    }finally{
      if(program!=0)glDeleteProgram(program);
      eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
      eglDestroySurface(display,surface);
    }
  }
}
