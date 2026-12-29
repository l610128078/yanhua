package cn.sky.bloom;
import java.util.*;
final class FlightCityTimelineCheck{
 static final class Audio extends Sound{
  final ArrayList<String> values=new ArrayList<>();
  @Override void play(float t,int id,float gain,float pan,float rate){values.add(id+":"+Float.floatToIntBits(t)+":"+Float.floatToIntBits(gain)+":"+Float.floatToIntBits(pan)+":"+Float.floatToIntBits(rate));}
 }
 static void chk(boolean b,String why){if(!b)throw new AssertionError(why);}
 static Flight make(){int[] o=FlightArtRuntimeCheck.options();o[Density.KEY]=6;o[Density.FAR_KEY]=1;return FlightArtRuntimeCheck.flight(o,FlightArtRuntimeCheck.library());}
 static long old(int fps){
  Flight f=make();CityLayer c=f.show.city; // unchanged ordinary scheduler as control
  for(int i=1;i<=fps*4;i++)c.advance(i/(float)fps);
  return c.fired;
 }
 static String identity(FlightCityTimeline.Frame x){
  StringBuilder b=new StringBuilder();
  for(FlightCityTimeline.Event e:x.events)b.append(e.id).append('/').append(e.startUs).append('/').append(e.burstUs).append('/').append(e.x).append('/').append(e.y).append('/').append(e.z).append('/').append(e.kind).append('/').append(e.color).append(';');
  return b.toString();
 }
 static long delta(int mode,int i){return mode==0?33333:mode==1?16667:new int[]{9000,47000,13000,39500,20000}[i%5];}
 public static void main(String[] args){
  Flight seek=make();Audio silent=new Audio();seek.show.sound=silent;seek.seekTo(1050000L);seek.render(1);
  chk(silent.values.isEmpty(),"50ms after first burst must not report past sounds");seek.advanceTo(2500000L,0,0,0,0);seek.render(1);
  Flight x=make(),y=make();x.select(Flight.MANUAL);y.select(Flight.MANUAL);x.advancePreviewTo(700000,0,0,0,1);y.advancePreviewTo(100000,0,0,0,1);
  chk(x.timeUs()==700000&&y.timeUs()==100000&&Math.abs(x.east-y.east)<1e-5&&Math.abs(x.north-y.north)<1e-5,"manual preview integrates at most 100ms but world clock retains stall");
  long before30=old(30),before60=old(60);System.out.println("legacy 4s scheduled 30/60="+before30+"/"+before60);
  String[] expected=new String[8];List<String> expectedAudio=null;int finalCount=0;
  for(int m=0;m<3;m++){
   Flight f=make();Audio a=new Audio();f.show.sound=a;long now=0;
   FlightCityTimeline clock=f.artwork.cityClock;int step=0;
   for(int s=0;s<8;s++){
    long target=(s+1)*1000000L;
    while(now<target){now=Math.min(target,now+delta(m,step++));f.advanceTo(now,0,0,0,0);}
    FlightCityTimeline.Frame snap=clock.frame();String all=identity(snap);
    if(m==0)expected[s]=all;else chk(expected[s].equals(all),"event IDs, times, geometry or color diverged at "+target);
    int calls=a.values.size();f.advanceTo(now,0,0,0,0);chk(clock.frame()==snap&&a.values.size()==calls,"duplicate tick");
    int n=snap.events.size();try{snap.events.clear();throw new AssertionError("mutable");}catch(UnsupportedOperationException ok){}
    chk(n<=f.show.city.eventCap,"bounded snapshot");
    if(s==7)finalCount=n;
   }
   if(m==0)expectedAudio=a.values;else chk(expectedAudio.equals(a.values),"time/id/gain/pan/rate not identical at "+m);
  }
  Flight stalled=make();Audio track=new Audio();stalled.show.sound=track;
  for(long t=0;t<8000000;){long next=t==3000000?3700000:Math.min(8000000,t+10000);stalled.advanceTo(next,0,0,0,0);t=next;}
  chk(expectedAudio.equals(track.values),"700ms real stall must retain original ordered calls/PTS without synthetic captures");
  List<String> routeTrack=null;
  for(int shape=0;shape<4;shape++){
    Flight routed=make();Audio ra=new Audio();routed.show.sound=ra;long cursor=0;int j=0;
    for(long stop:new long[]{3000000,7000000,15000000}){
      while(cursor<stop){
        long inc=(shape==3&&cursor==7000000)?700000:delta(shape==3?0:shape,j++);
        cursor=Math.min(stop,cursor+inc);routed.advanceTo(cursor,0,0,0,0);
      }
      if(stop==3000000)routed.select(Flight.ORBIT);if(stop==7000000)routed.select(Flight.BAY);
    }
    if(routeTrack==null)routeTrack=ra.values;
    else chk(routeTrack.equals(ra.values),"routed stall or framerate changed scheduled samples: "+ra.values.size());
  }
  System.out.println("routed 30/60/jitter/live700ms at 7s: "+routeTrack.size()+" identical full audio records");
  for(String value:expectedAudio)chk(Integer.parseInt(value.substring(0,value.indexOf(':')))>=Mix.ATTACK,"non-field short attack sample bank");
  int[] fo=FlightArtRuntimeCheck.options();fo[Density.KEY]=6;fo[Density.FAR_KEY]=1;fo[Mix.SOURCE]=1;
  Flight field=FlightArtRuntimeCheck.flight(fo,FlightArtRuntimeCheck.library());Audio fieldSound=new Audio();field.show.sound=fieldSound;
  for(int i=1;i<=240;i++)field.advanceTo(i*1000000L/30,0,0,0,0);
  java.util.HashSet<Integer> ids=new java.util.HashSet<>();for(CityLayer.Burst burst:field.show.city.bursts)ids.add(burst.audioId);
  chk(!fieldSound.values.isEmpty(),"field bank vacuous");
  for(String value:fieldSound.values)chk(ids.contains(Integer.parseInt(value.substring(0,value.indexOf(':')))),"wrong field sample bank");
  chk(finalCount>0&&!expectedAudio.isEmpty(),"vacuous");
  Flight jump=make();Audio hist=new Audio();jump.show.sound=hist;jump.seekTo(8000000);
  chk(identity(jump.artwork.cityClock.frame()).equals(expected[7])&&hist.values.isEmpty(),"seek or historical noise");
  jump.seekTo(3000000000L);chk(hist.values.isEmpty(),"large seek replayed history");jump.restart();
  chk(jump.artwork.cityClock.frame().events.isEmpty(),"replay retained old city");
  System.out.println("FlightCityTimelineCheck PASS 30/60/jitter: "+finalCount+" distinct live events at 8s, "+expectedAudio.size()+" identical city audio submissions. Late seek silent.");
 }
}
