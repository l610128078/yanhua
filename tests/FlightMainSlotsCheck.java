package cn.sky.bloom;
import java.util.Arrays;
import java.util.Random;
import cn.sky.bloom.FlightArtRuntime.MainRole;

/** Integration checks against two real Flight slots. Never extends a world cue. */
final class FlightMainSlotsCheck {
 static int checks;
 static void need(boolean v,String label){checks++;if(!v)throw new AssertionError(label);}
 static void step(Flight f,long t){f.advanceTo(t,0,0,0,0);}
 static Show.Shell[] slots(Flight f)throws Exception{
  java.lang.reflect.Field field=Flight.class.getDeclaredField("mainSlots");
  field.setAccessible(true);return (Show.Shell[])field.get(f);
 }
 static void checkFactory(){
  int[] o=FlightArtRuntimeCheck.options();Flight f=new Flight(o);Show s=f.show;
  SparkArt art=new SparkArt(64,false);
  Random rng=s.random, oracle=new Random(1234);rng.setSeed(1234);
  s.soundIndex=4; long before=s.totalShells;
  for(boolean historical:new boolean[]{true,false}){
   Show.Shell h=s.flightMainShell(7,1,10,0,100,.9f,art,historical);
   need(h.persistent && s.random==rng && s.soundIndex==4,"isolated object & sound");
   if(!historical)before++;
   need(s.totalShells==before && rng.nextLong()==oracle.nextLong(),"normal once; historical zero");
  }
  // Fail after shell numbering and RNG consumption, not just at factory preconditions.
  int saved=s.opt[3]; s.opt[3]=Integer.MAX_VALUE;
  try{s.flightMainShell(7,1,10,0,100,.9f,art,false);throw new AssertionError("expected bad palette");}
  catch(IndexOutOfBoundsException expected){}finally{s.opt[3]=saved;}
  need(s.totalShells==before && s.random==rng && s.soundIndex==4 && rng.nextLong()==oracle.nextLong(),"exception rollback");
 }
 public static void main(String[] args)throws Exception{
  checkFactory();
  for(int mode=0;mode<2;mode++){
    int[] o=FlightArtRuntimeCheck.options();
    if(mode==0)o[GiantShow.KEY]=4;else o[GroundShow.MODE]=GroundShow.ONLY;
    Flight only=FlightArtRuntimeCheck.flight(o,FlightArtRuntimeCheck.library());
    step(only,90000000L);only.render(.5625f);
    need(slots(only)[0]==null&&slots(only)[1]==null,"solo giant/ground excludes held artwork even on late seek");
  }
  for(int mask=0;mask<4;mask++){
   int[] o=FlightArtRuntimeCheck.options();ArtCollection works=FlightArtRuntimeCheck.library();
   works.main(0,(mask&1)!=0);works.main(1,(mask&2)!=0);
   Flight f=FlightArtRuntimeCheck.flight(o,works);FlightArtRuntimeCheck.Counter sound=new FlightArtRuntimeCheck.Counter();f.show.sound=sound;
   Show.Shell[] remembered=new Show.Shell[2];long last=0;
   java.util.TreeSet<Long> times=new java.util.TreeSet<>();
   for(MainRole role:new MainRole[]{MainRole.TEXT,MainRole.IMAGE}){
    FlightWorld.Cue c=f.artwork.mainCue(role);
    if(c!=null)for(long t:new long[]{c.startUs-1,c.startUs,c.burstUs,c.endUs-1,c.endUs,c.endUs+1})times.add(t);
   }
   times.add(3000000000L);for(long t:times){
    step(f,t);last=t;
    for(int i=0;i<2;i++){
     FlightWorld.Cue c=f.artwork.mainCue(i==0?MainRole.TEXT:MainRole.IMAGE);
     Show.Shell h=slots(f)[i];
     if(c==null||t<c.startUs){need(h==null,"premature/absent");continue;}
     need(h!=null && h.persistent,"held");
     if(remembered[i]==null)remembered[i]=h;else need(h==remembered[i],"one object");
     need((f.shell(c.id)!=null)==(t<c.endUs),"finite world cue");
     need(Math.abs(h.x+f.east-c.center.east)<.0002 && Math.abs(h.y+f.north-c.center.north)<.0002,"anchored");
     if(t>=c.endUs)need(!f.show.shells.contains(h),"not a repeated world event");
    }
    int n=f.render(.5625f),calls=sound.calls;f.select(Flight.WEAVE);f.render(1.77f);need(calls==sound.calls&&n<=70000,"rotate no echo, budget");
   }
   f.restart();need(slots(f)[0]==null && slots(f)[1]==null,"replay clears slots");step(f,last);
   for(int i=0;i<2;i++)if(remembered[i]!=null){
    Show.Shell h=slots(f)[i];need(h!=remembered[i] && Arrays.equals(h.star,remembered[i].star),"late seek geometry");
    need(h.mainAudio && h.secondaryAudio && h.up,"silent history");
   }
  }
  Flight f=FlightArtRuntimeCheck.flight(FlightArtRuntimeCheck.options(),FlightArtRuntimeCheck.library());
  for(int epoch=0;epoch<2;epoch++){
   f.restart();FlightArtRuntimeCheck.Counter audio=new FlightArtRuntimeCheck.Counter();f.show.sound=audio;
   for(int i=0;i<956;i++){long us=i*33333L;step(f,us);f.render(1.77f);int calls=audio.calls;
    f.select(i%2==0?Flight.WEAVE:Flight.BAY);f.render(.5625f);step(f,us);if(i==560)f.beginAudioAtCurrentTime();f.render(1.77f);
    need(audio.calls==calls,"repeating view/audio");}
   need(audio.calls>0,"nonvacuous sound");System.out.println("epoch="+epoch+" soundCalls="+audio.calls);
  }
  System.out.println("FlightMainSlotsCheck PASS "+checks);
 }
}
