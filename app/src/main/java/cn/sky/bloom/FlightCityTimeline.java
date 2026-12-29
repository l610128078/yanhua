package cn.sky.bloom;

import java.util.*;

/**
 * FPV only. Owns no clock or projection: the sole Flight passes its absolute time.
 * Bounded index-addressed district events, independent of view rendering and presentation Hz.
 * A late seek reconstructs only the surviving horizon, never historical sound.
 */
final class FlightCityTimeline {
  private static final long START=150000L;
  static final class Event {
    final long id,startUs,burstUs;final float x,y,z,radius,life;final int color,kind;
    Event(long id,long start,CityLayer.Burst b){this.id=id;startUs=start;burstUs=start+Math.round(b.ascent*1000000f);
      x=b.x;y=b.y;z=b.z;radius=b.radius;life=b.life;color=b.col;kind=b.kind;}
  }
  static final class Frame {
    final long atUs;final List<Event> events;
    Frame(long at,Collection<Live> live){atUs=at;ArrayList<Event> a=new ArrayList<>(live.size());
      for(Live e:live)a.add(e.event);events=Collections.unmodifiableList(a);}
  }
  private static final class Live {
    final Event event;final CityLayer.Burst burst;
    Live(Event event,CityLayer.Burst burst){this.event=event;this.burst=burst;}
  }
  final CityLayer city;private final long seed,slotUs,lookback;
  private final int count,step;
  private final ArrayList<Live> live=new ArrayList<>();
  private final PriorityQueue<Live> due=new PriorityQueue<>((a,b)->{int c=Long.compare(a.event.burstUs,b.event.burstUs);return c!=0?c:Long.compare(a.event.id,b.event.id);});
  private long last=-1,next;private Frame frame;
  FlightCityTimeline(CityLayer c,long seed){
    city=c;this.seed=seed;count=CityLayer.SECTORS*city.perSector;int s=Math.max(1,count/3);
    while(gcd(s,count)!=1)s++;step=s;
    slotUs=Math.max(1,Math.round(1850000f*c.pace/count));
    lookback=(long)((4+Math.max(11,AudioTiming.travel(c.show.opt,1.2f*c.bound+500)+1))*1000000);
  }
  private static int gcd(int a,int b){while(b!=0){int v=a%b;a=b;b=v;}return a;}
  private static long mix(long v){v=(v^(v>>>30))*0xbf58476d1ce4e5b9L;v=(v^(v>>>27))*0x94d049bb133111ebL;return v^(v>>>31);}
  private static int mod(long v,int k){return (int)Math.floorMod(v,(long)k);}
  Frame frame(){if(frame==null)frame=new Frame(last,live);return frame;}
  void tick(Flight owner,long us,boolean historical){
    if(us==last)return;
    if(us<last)throw new IllegalArgumentException("backward city time; replay must reset");
    boolean seek=last<0||historical;long bottom=Math.max(0,us-lookback);
    long hi=us<START?-1:(us-START)/slotUs, floor=Math.max(0,Math.max((bottom-START)/slotUs,hi-city.eventCap+1));
    if(seek){live.clear();due.clear();next=floor;}
    int write=0;
    for(Live e:live)if(e.event.id>=floor&&us-e.event.burstUs<=(long)(e.burst.keep*1000000f)){live.set(write++,e);}
    if(write<live.size())live.subList(write,live.size()).clear();
    next=Math.max(next,floor);
    while(next<=hi){
      long id=next,key=mix(seed+id),bucket=START+id*slotUs,jitter=mod(key,(int)slotUs);
      if(jitter>us-bucket)break;
      long start=bucket+jitter;
      int ix=(int)(((id%count)*step+mod(mix(seed+id/count),count))%count);
      SparkArt art=null;SparkArt[] works=city.show.designs;
      if(works!=null&&works.length>0){long block=id/36;
        if(id%36==mod(mix(seed^block),36))art=works[(int)((block%works.length+mod(mix(seed+block/works.length),works.length))%works.length)];}
      CityLayer.Burst burst=city.flightBurst(ix,start,key,id,art);Event ev=new Event(id,start,burst);
      if(us-ev.burstUs<=(long)(burst.keep*1000000f)){
        Live l=new Live(ev,burst);live.add(l);if(!seek||ev.burstUs>us)due.add(l);
      }
      next++;
    }
    city.bursts.clear();Arrays.fill(city.flash,0);
    for(Live l:live){city.bursts.add(l.burst);long dt=us-l.event.burstUs;
      if(dt>=0&&dt<1500000)city.flash[l.burst.sector]=Math.min(1.15f,city.flash[l.burst.sector]+(float)Math.exp(-dt/200000.)*.10f*l.burst.transmission);}
    city.lastAudio=0;while(!due.isEmpty()&&due.peek().event.burstUs<=us){
      Live l=due.remove();if(!seek&&l.event.id>=floor&&l.event.burstUs>last)report(owner,l);}
    city.fired=next;city.last=(float)(us/1e6);last=us;frame=null;
  }
  private void report(Flight f,Live live){
    Show show=city.show;CityLayer.Burst b=live.burst;
    if(!b.audible||show.sound==null||show.volume<=0)return;
    FlightTimeline.Pose listener=f.cityListenerAt(live.event.burstUs);
    double dx=b.x-listener.east,dy=b.y-listener.north,dz=b.z-listener.up;
    float d=(float)Math.max(1,Math.sqrt(dx*dx+dy*dy+dz*dz));
    float pan=(float)Math.max(-.92,Math.min(.92,(dx*Math.cos(listener.yaw)-dy*Math.sin(listener.yaw))/d));
    float gain=(float)(show.volume*b.audioGain*b.transmission*.26*Math.min(1,Math.sqrt(360/d))/Math.sqrt(city.factor));
    int id=show.opt[0]==0&&b.audioId<=5?1+(int)(b.phase*5):b.audioId;
    int sample=Mix.field(show.opt)?b.audioId:Mix.ATTACK+id;
    show.audioCue(AudioTiming.at(show.opt,live.event.burstUs/1000000f,d),sample,gain,pan,b.speed);city.lastAudio++;
  }
}
