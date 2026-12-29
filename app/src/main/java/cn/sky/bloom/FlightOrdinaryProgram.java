package cn.sky.bloom;
import java.util.*;
/** The actual ordinary-wave generator, hosted on Flight's existing Show, no second world or clock.
 * Deterministic one-minute virtual chapters retain still-live shells across boundaries. A late
 * display seek reconstructs only overlapping chapters and never replays past sounds. */
final class FlightOrdinaryProgram {
 static final long CHAPTER=60_000_000L,HISTORY=45_000_000L;
 static final class Shot{
  final String id;final float east,north,up,groundE,groundN,groundU;
  final Show.Shell h;final long startUs,burstUs,endUs;
  Shot(long chapter,int wave,int ix,Show.Shell shell,Show show){
   h=shell;east=h.x;north=h.y;up=h.z+show.eye;groundE=h.launchX(-h.delay);groundN=h.launchY(-h.delay);groundU=h.groundZ+show.eye;
   burstUs=Math.round(h.time*1e6d);startUs=Math.round((h.time-h.delay)*1e6d);
   endUs=burstUs+(long)(1e6*Math.max(Math.max(show.smokeMode==0?5.8:show.smokeLife(),h.design==null?0:h.life*1.04+.05),AudioTiming.travel(show.opt,h.distance)+h.audioProfile.lastDelay+.25));
   id="program:"+chapter+":"+wave+":"+ix;h.worldCue=true;
  }
  void reanchor(Flight f,boolean historical){
   h.x=east-f.east;h.y=north-f.north;h.z=up-f.altitude;h.flightGroundX=groundE-f.east;h.flightGroundY=groundN-f.north;h.groundZ=groundU-f.altitude;
   h.distance=Math.max(1,(float)Math.sqrt(h.x*h.x+h.y*h.y+h.z*h.z));
   if(historical){
    if(f.timeUs()>=startUs)h.up=true;
    if(f.timeUs()>=burstUs){h.mainAudio=true;h.mainAudioAnchor=h.time;}
    if(f.timeUs()>=burstUs+Math.round(Flowers.splitTime(h.type)*1e6))h.secondaryAudio=true;
   }
  }
 }
 final ArrayList<Shot> shots=new ArrayList<>();final long seed;final Show show;
 private final Random rng=new Random();private final ArrayList<Show.Shell> keep=new ArrayList<>();
 private long chapter=-1,number;private int audio;boolean silentSpecial;
 FlightOrdinaryProgram(Show show,long seed){this.show=show;this.seed=seed;}
 void reset(){silentSpecial=false;chapter=-1;shots.clear();number=0;audio=0;show.newYear=null;show.ground=null;}
 private void begin(long n){
   long key=seed+n*0x9e3779b97f4a7c15L;rng.setSeed(key);show.artRandom.setSeed(key^0x415254L);show.artMix.source=null;
   if(show.bag!=null){show.bag.left=0;show.bag.last=0;}
   audio=0;number=n*100000;chapter=n;show.wave=0;show.next=(float)(n*(CHAPTER/1e6));
 }
 void tick(Flight f,boolean historical){
  silentSpecial=historical;Show s=show;long now=f.timeUs(),end=now/CHAPTER;
  if(GiantShow.solo(s.opt)||GroundShow.mode(s.opt)==GroundShow.ONLY||Presets.newYear(s.opt)||s.opt[0]==Flowers.CUSTOM&&Flowers.mask(s.opt)==0)return;
  long start=Math.max(0,now-HISTORY)/CHAPTER;
  if(chapter<start){shots.clear();begin(start);}
  Random prior=s.random;int priorSound=s.soundIndex;long priorNumber=s.totalShells;
  keep.clear();keep.addAll(s.shells);s.shells.clear();s.random=rng;
  try{
   for(;;){
    s.soundIndex=audio;s.totalShells=number;
    int guard=0;long stop=chapter==end?now:(chapter+1)*CHAPTER-1;
    while(Math.round(s.next*1e6d)<=stop&&guard++<96){
     int wave=s.wave;float when=s.next;s.planOrdinaryWave(when);
     for(int i=0;i<s.shells.size();i++){Shot q=new Shot(chapter,wave,i,s.shells.get(i),s);if(q.endUs>now)shots.add(q);}
     s.shells.clear();
     // Precision floor only at extreme representable float display times; never infinite-loop.
     if(s.next<=when){s.next=Math.nextUp(when);break;}
    }
    audio=s.soundIndex;number=s.totalShells;if(chapter==end)break;begin(chapter+1);
   }
  }finally{s.random=prior;s.soundIndex=priorSound;s.totalShells=priorNumber;s.shells.clear();s.shells.addAll(keep);keep.clear();}
  for(int i=shots.size()-1;i>=0;i--)if(shots.get(i).endUs<=now)shots.remove(i);
  for(Shot q:shots){q.reanchor(f,historical);if(q.startUs<=now)s.shells.add(q.h);}
 }
}
