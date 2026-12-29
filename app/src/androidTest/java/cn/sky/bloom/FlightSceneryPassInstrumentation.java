package cn.sky.bloom;

import android.app.Instrumentation;
import java.nio.ByteBuffer;
import static android.opengl.GLES20.*;

/** Real isolated 128 x 128 EGL render target, synthetic project scene only. Not a phone benchmark. */
final class FlightSceneryPassInstrumentation {
  private static void check(boolean yes,String reason){if(!yes)throw new AssertionError("scenery: "+reason);}
  private static byte[] draw(FlightSceneryPass pass,Flight f,FlightQuality.Budget b,boolean reflection){
    glViewport(0,0,128,128);glClearColor(0,0,0,1);glClear(GL_COLOR_BUFFER_BIT);
    int n=pass.draw(f,128,128,b,reflection);
    check(n==f.scene.landmarks.size()-1,"exact non-water landmark count");
    ForegroundInstrumented.assertVertexArraysIdle("P1 scenery pass");
    ByteBuffer p=ByteBuffer.allocateDirect(128*128*4);glReadPixels(0,0,128,128,GL_RGBA,GL_UNSIGNED_BYTE,p);
    check(glGetError()==GL_NO_ERROR,"GLES drawing or readback");
    byte[] dst=new byte[p.capacity()];p.get(dst);return dst;
  }
  private static int delta(byte[] a,byte[] b,int pixel){
    int o=pixel*4;return Math.abs((a[o]&255)-(b[o]&255))+Math.abs((a[o+1]&255)-(b[o+1]&255))+Math.abs((a[o+2]&255)-(b[o+2]&255));
  }
  static String run(Instrumentation instrumentation)throws Exception{
    int[] opt=Options.def.clone();opt[11]=3;opt[Quality.KEY]=Quality.HIGH;
    int[] water=new int[2];int markPx=0,lowTriangles,highTriangles;
    try(FlightRecordingInstrumentation.Gl gl=new FlightRecordingInstrumentation.Gl()){
      Flight f=new Flight(opt);f.select(Flight.MANUAL);f.advanceTo(1_600_000L,0,0,0,0);
      FlightWorld.Cue cue=f.snapshot().activeCues.get(0);Show.Shell shell=f.shell(cue.id);
      int original=shell.col;shell.col=0xff2222;
      f.east=(float)cue.center.east;f.north=(float)cue.center.north-140;f.altitude=28;f.yaw=f.bank=0;f.pitch=-.35f;f.viewScale=1.35f;
      f.advanceTo(f.timeUs(),0,0,0,0);f.render(1);
      long before=f.timeUs();int cueCount=f.snapshot().activeCues.size();long generated=f.show.totalShells;
      FlightQuality lo=new FlightQuality(FlightQuality.LOW,30),hi=new FlightQuality(FlightQuality.HIGH,30);
      FlightSceneryPass pass=new FlightSceneryPass(f.scene);
      try{
        lowTriangles=highTriangles=0;
        for(int i=0;i<2;i++){
          FlightQuality.Budget b=(i==0?lo:hi).budget();
          byte[] off=draw(pass,f,b,false);
          check(pass.lastReflectionLights==0&&pass.lastReflectionPixels==0,"OFF has no reflected light");
          byte[] on=draw(pass,f,b,true);
          check(pass.lastReflectionLights>0&&pass.lastReflectionLights<=4,"selected actual reflection light list");
          if(i==0){lowTriangles=pass.lastTriangles;check(pass.lastReflectionPixels==0,"low uniform approximation");}
          else{highTriangles=pass.lastTriangles;check(pass.lastReflectionPixels>0&&pass.lastReflectionPixels<=72*72,"bounded high grid");}
          float[] m=f.show.m;
          for(int p=0;p<128*128;p++)if(delta(on,off,p)>=3){
            double x=2*((p%128+.5)/128)-1,y=2*((p/128+.5)/128)-1;
            double rayZ=-m[8]+x*m[6]/f.show.fx+y*m[7]/f.show.fy;
            check(rayZ<.002,"reflection leaked above horizon");water[i]++;
          }
          check(water[i]>=5,"reflection contributes real water pixels tier="+i+" count="+water[i]);
        }
        check(highTriangles>lowTriangles&&highTriangles<=FlightLandmarkMesh.MAX_TRIANGLES,"real LOD geometry budgets");
        f.pitch=(float)Math.atan2(cue.center.up-f.altitude,140);f.render(1);
        byte[] red=draw(pass,f,hi.budget(),false);
        check(pass.lastGlints>0&&pass.lastEmbers>0&&pass.lastPuffs>0,"active near highlights/embers/haze");
        check(pass.lastGlints+pass.lastEmbers+pass.lastPuffs<=220,"overlay budget");
        shell.col=0x1166ff;byte[] blue=draw(pass,f,hi.budget(),false);
        for(int p=0;p<128*128;p++)if(delta(red,blue,p)>=3)markPx++;
        check(markPx>0,"near-layer source hue changes actual pixels without base particles/water lights");
        // Grid projection validation has a bounded aspect range. On e.g. an unusually thin
        // multiwindow use analytic light rather than mutating the world's camera/lens values.
        f.render(8f);float fx=f.show.fx,fy=f.show.fy;
        pass.draw(f,128,16,hi.budget(),true);
        check(pass.lastReflectionPixels==0&&pass.lastReflectionLights>0&&f.show.fx==fx&&f.show.fy==fy,"wide aspect fallback");
        check(f.timeUs()==before&&f.snapshot().activeCues.size()==cueCount&&f.show.totalShells==generated,"decoration changed world or clock");
        check(glGetError()==GL_NO_ERROR,"wide-aspect draw");
      }finally{shell.col=original;pass.release();pass.release();}
      check(glGetError()==GL_NO_ERROR,"resource release");
    }
    return "\nSKYBLOOM_P1_SCENERY_PASS real GLES2 water pixels low/grid="+water[0]+"/"+water[1]+
        ", near hue pixels="+markPx+", mesh triangles low/high="+lowTriangles+"/"+highTriangles+
        "; synthetic harbor, no handset performance claim.\n";
  }
  private FlightSceneryPassInstrumentation(){}
}
