package cn.sky.bloom;
import java.nio.*;
import java.util.*;
/** Uses real virtual Show shells/layers, not a second Flight. */
final class FlightProjectionFrameCheck{
 static void chk(boolean v,String why){if(!v)throw new AssertionError(why);}
 static long hash(FloatBuffer f){long v=1;for(int i=0;i<f.limit();i++)v=v*31+Float.floatToIntBits(f.get(i));return v;}
 public static void main(String[] args){
  for(long at:new long[]{12000000,19000000}){
    FlightProjectionFrame baseline=null;
    for(int camera=0;camera<2;camera++){
      int[] dense=FlightArtRuntimeCheck.options();dense[Density.KEY]=6;dense[Density.CUSTOM_KEY]=40;dense[Density.FAR_KEY]=1;
      dense[Quality.KEY]=Quality.HIGH;dense[Presets.SMOKE]=2;dense[GiantShow.KEY]=4;dense[GiantShow.MODE]=5;dense[GiantShow.GAP]=0;
      Flight x=FlightArtRuntimeCheck.flight(dense,FlightArtRuntimeCheck.library());x.seekTo(at);x.yaw+=(float)(camera*1.7);
      FlightProjectionFrame frame=x.emitProjectionFrame(camera==0?.5625f:1.77f,x.defaultBudget);
      chk(frame.layerCount(3)<=23000&&frame.layerCount(2)<=30000&&frame.layerCount(0)<=MainArt.MAX_POINTS&&frame.count<=70000&&frame.smokeCount<=4096,"world cap");
      FloatBuffer far=FloatBuffer.allocate(70000*8);
      FlightObserverView.Pose distant=new FlightObserverView.Pose(0,-10000,1,0,.02,0,1);
      int all=frame.project(distant,1920,480,70000,far);
      chk(all<=frame.layerCount(0)+frame.layerCount(1)+frame.layerCount(2)+23000,"actual far view violates city cap");
      chk(frame.smokeCount>0&&frame.projectSmoke(distant,1920,480,4096,far)>0,"real smoke visible from common packet");
      try{frame.project(new FlightObserverView.Pose(0,-10000,1,0,.02,0,Double.MIN_VALUE),1920,480,70000,far);throw new AssertionError("underflow accepted");}catch(IllegalArgumentException ok){}
      if(camera==0)System.out.println("far projected="+all+" smoke="+frame.smokeCount);
      if(baseline==null)baseline=frame;
      else chk(baseline.worldHash()==frame.worldHash(),"producer view affects world geometry at "+at+" counts: "+baseline.count+"/"+frame.count+" city "+baseline.layerCount(3)+"/"+frame.layerCount(3));
    }
    System.out.println("dense "+at+" city="+baseline.layerCount(3)+" giant="+baseline.layerCount(2)+" all="+baseline.count+" smoke="+baseline.smokeCount);
  }
  int[] opt=FlightArtRuntimeCheck.options();opt[Density.KEY]=6;opt[Density.FAR_KEY]=1;opt[GiantShow.KEY]=4;opt[GiantShow.MODE]=5;opt[GiantShow.GAP]=0;
  Flight f=FlightArtRuntimeCheck.flight(opt,FlightArtRuntimeCheck.library());FlightArtRuntimeCheck.Counter audio=new FlightArtRuntimeCheck.Counter();f.show.sound=audio;
  FlightObserverView.Pose a=new FlightObserverView.Pose(-100,-200,20,0,.26,0,1),b=new FlightObserverView.Pose(50,220,100,.1,.38,.12,1.6);
  f.advanceTo(19000000L,0,0,0,0);FlightProjectionFrame snap=f.emitProjectionFrame(1,f.defaultBudget);
  chk(snap==f.emitProjectionFrame(.5625f,f.defaultBudget)&&snap.scene==f.snapshot()&&snap.city==f.artwork.cityClock.frame(),"same package");
  chk(snap.count<=70000&&snap.count>100&&snap.layerCount(0)>0&&snap.layerCount(1)>0&&snap.layerCount(2)>0&&snap.layerCount(3)>0,"missing actual source strokes: "+snap.layerCount(0)+"/"+snap.layerCount(1)+"/"+snap.layerCount(2)+"/"+snap.layerCount(3));
  int calls=audio.calls;long fired=f.show.city.fired,shells=f.show.totalShells;FloatBuffer main=FloatBuffer.allocate(70000*8),sub=FloatBuffer.allocate(70000*8);
  int n=snap.project(a,1080,1920,70000,main),m=snap.project(b,1920,1080,16000,sub);
  long ah=hash(main),bh=hash(sub);
  chk(n>0&&m>0&&ah!=bh&&f.show.totalShells==shells&&audio.calls==calls&&f.show.city.fired==fired,"independent views or side effects");
  f.advanceTo(20000000L,0,0,0,0);f.emitProjectionFrame(.5625f,f.defaultBudget);snap.project(a,1080,1920,70000,sub);
  chk(hash(sub)==ah&&hash(main)==ah,"old packet mutated");
  System.out.println("FlightProjectionFrameCheck PASS immutable stroke groups held/ordinary/giant/city "+snap.layerCount(0)+"/"+snap.layerCount(1)+"/"+snap.layerCount(2)+"/"+snap.layerCount(3)+" -> projections "+n+"/"+m+"; no secondary tick/RNG/audio.");
 }
}
