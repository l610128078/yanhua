package cn.sky.bloom;
import java.nio.FloatBuffer;
import java.util.List;
/** Runtime cross-contract: authored scene/timeline, actual Show particles and virtual display view. */
final class FlightRuntimeCheck {
  static int checks;
  static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
  static int[] options(){return new int[]{0,1,1,0,1,1,0,0,0,0,0,2,2,4};}
  static void close(double a,double b,double epsilon,String what){check(Math.abs(a-b)<=epsilon,what+" "+a+" vs "+b);}
  static void samePose(Flight a,Flight b){close(a.east,b.east,1e-4,"east");close(a.north,b.north,1e-4,"north");close(a.altitude,b.altitude,1e-4,"up");close(a.yaw,b.yaw,1e-5,"yaw");close(a.pitch,b.pitch,1e-5,"pitch");close(a.bank,b.bank,1e-5,"roll");}
  static void anchors(Flight f){
    List<FlightWorld.Cue> cues=f.snapshot().activeCues;check(cues.size()==f.show.shells.size(),"one actual shell per world cue");
    for(FlightWorld.Cue c:cues){Show.Shell h=f.shell(c.id);check(h!=null,"stable real shell ID");
      close(h.x+f.east,c.center.east,1e-4,"absolute shell east");close(h.y+f.north,c.center.north,1e-4,"absolute shell north");close(h.z+f.altitude,c.center.up,1e-4,"absolute shell up");
      close(h.launchX(-h.delay)+f.east,c.ground.east,1e-4,"absolute launch east");close(h.launchY(-h.delay)+f.north,c.ground.north,1e-4,"absolute launch north");
      close(h.launchZ(-h.delay)+f.altitude,c.ground.up,1e-4,"absolute launch up");close(h.time,c.burstUs/1e6,1e-5,"burst time");
    }
  }
  static long particles(Flight f,float aspect){
    int n=f.render(aspect);check(n>=0&&n<=70000,"point bound");long hash=0xcbf29ce484222325L;FloatBuffer b=f.show.points.duplicate();
    while(b.hasRemaining()){float x=b.get();check(Float.isFinite(x),"finite particle");hash=(hash^Float.floatToIntBits(x))*0x100000001b3L;}
    return hash^n;
  }
  public static void main(String[] args){
    Flight a=new Flight(options()),b=new Flight(options());int visible=0,samples=0;long[] hashes=new long[31];
    for(int i=0;i<=900;i++){
      long t=i*1_000_000L/30;a.advanceTo(t,0,0,0,0);if(i>0)b.advanceTo((2L*i-1)*1_000_000L/60,0,0,0,0);b.advanceTo(t,0,0,0,0);
      samePose(a,b);check(a.timeUs()==t&&b.timeUs()==t,"exact shared world clock");check(a.snapshot().activeCues.equals(b.snapshot().activeCues),"same immutable cues");anchors(a);anchors(b);
      if(i%30==0){long h=particles(a,.5625f);check(h==particles(b,.5625f),"same actual portrait particles");hashes[i/30]=h;check(particles(a,16f/9)==particles(b,16f/9),"same actual landscape particles");}
      if(i%5==0){if(a.render(.5625f)>10)visible++;samples++;}
    }
    check(visible>=samples*.85,"authored 30s composition particle coverage "+visible+"/"+samples);
    check(a.snapshot().landmarks.equals(b.snapshot().landmarks),"immutable fixed landmarks");
    a.restart();for(int i=0;i<=900;i++){a.advanceTo(i*1_000_000L/30,0,0,0,0);if(i%30==0)check(particles(a,.5625f)==hashes[i/30],"explicit replay actual particle equality");}
    a=new Flight(options());b=new Flight(options());a.advanceTo(6_000_000,0,0,0,0);b.advanceTo(6_000_000,0,0,0,0);
    float x=a.east,y=a.north,z=a.altitude;a.select(Flight.MANUAL);a.advanceTo(a.timeUs(),0,0,0,0);
    close(a.east,x,0,"takeover no teleport");close(a.north,y,0,"takeover no teleport");close(a.altitude,z,0,"takeover no teleport");
    for(int i=1;i<=60;i++){long t=6_000_000+i*1_000_000L/30;a.advanceTo(t,.6f,.25f,.35f,.7f);b.advanceTo(t,0,0,0,0);check(a.snapshot().activeCues.equals(b.snapshot().activeCues),"manual same world schedule");anchors(a);}
    x=a.east;y=a.north;z=a.altitude;a.select(Flight.BAY);a.advanceTo(a.timeUs(),0,0,0,0);close(a.east,x,1e-4,"resume no teleport");close(a.north,y,1e-4,"resume no teleport");close(a.altitude,z,1e-4,"resume no teleport");
    for(int i=1;i<=60;i++){long t=8_000_000+i*1_000_000L/30;a.advanceTo(t,0,0,0,0);b.advanceTo(t,0,0,0,0);}
    samePose(a,b);check(a.snapshot().activeCues.equals(b.snapshot().activeCues),"resume same IDs");check(a.timeUs()==10_000_000,"resume no time reset");
    System.out.println("FlightRuntimeCheck PASS "+checks+" checks: 901 shared 30/60fps cue/pose/anchors, actual Show point replay both orientations, "+visible+"/"+samples+" visible portrait samples; manual and smooth resume");
  }
}
