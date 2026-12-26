package cn.sky.bloom;

import java.util.*;

/** Original virtual New Year's Eve panorama: many independently timed neighborhood bursts.
 * No physical controls; distant miniature bursts use inexpensive world-space particles.
 */
final class CityLayer {
  static final int SECTORS = 24, PER_SECTOR = 16, MAX_EVENTS = 2400, MAX_POINTS = 16000;
  static final float DEFAULT_RANGE = 1200f;
  private static final int[] PALETTE = {0xff3826,0xffbe68,0xffe1ae,0xff9342,0xff5550,0xfff0d5,0x8ac9ff,0x82eaa0};
  final Show show;
  final Random random;
  final float bound, pace,factor;
  final int perSector,eventCap;
  final Site[] sites;
  long fired;
  int lastDirect;
  // Bound transient work on slower phones; the strongest visible reports
  // are kept when many bursts land in one frame.
  final Burst[] direct=new Burst[32];
  int directLimit;
  float frameSpan;

  final ArrayList<Burst> bursts = new ArrayList<>();
  final float[] haze = new float[SECTORS];
  final float[] flash = new float[SECTORS];
  float last = 0;
  int visible, visibleFar, lastPoints, lastAudio;

  private float rand() { return random.nextFloat(); }
  static float phaseFor(int sector){return sector*.13f;}

  private final class Site {
    final int sector;
    final double bearing;
    final float range, elevation, size;
    float next;
    Site(int sector, int index) {
      this.sector = sector;
      bearing = Observation.bearing(show.opt,show.heading,show.heading+(sector+.04+.92*rand())*Math.PI*2/SECTORS);
      // Independent clusters across near, middle and far districts, not a single ring.
      index%=PER_SECTOR;
      float fraction=index<8?.58f+.40f*rand():index<13?.25f+.39f*rand():.11f+.22f*rand();
      float desired=bound*fraction;
      if(factor>1 && bound>=1800){
        // Do not turn all added fireworks into imperceptible far pinpoints.
        // Preserve close/middle districts while extending the distant layer.
        float r=rand();
        desired=index<6?bound*(.51f+.46f*r):index<12?420+Math.min(1300,bound*.53f)*r:160+550*r;
      }
      range=Math.min(bound*.99f,Observation.range(show.opt,desired));
      float hscale = Math.min(1, bound / 800f);
      float pick = rand();
      // Relative observer coordinates allow low and slightly below-horizon sparks
      // when watching from an elevated city view (no fake altitude/GPS detection).
      elevation=hscale*(factor<=1?(pick<.59f?-22f+79f*rand():pick<.90f?45f+85f*rand():110f+130f*rand()):
          (pick<.45f?16+98*rand():pick<.78f?115+155*rand():260+270*rand()));
      float originalSize=hscale*(index<8?11f+28f*rand():index<13?11f+27f*rand():9f+22f*rand());
      size=Math.max(3.5f,originalSize*(factor<=1?1:range>900?Math.min(2.4f,1+range/1800f):1.18f));
      next = .15f + rand() * 2.5f;
    }
    void schedule(float now) {
      float pause = .66f + 1.52f * rand() + .45f * rand();
      // Many families set off only intermittently, others fire short volleys.
      if (rand() < .19f) pause *= .36f;
      if (rand() < .16f) pause += 1.65f;
      // The additional neighborhood sites carry their independent schedule;
      // brief citywide climaxes rise and subside without lockstep volleys.
      float climax=factor<=1?1:1-.16f*Math.max(0,(float)Math.sin(now*.43f+phaseFor(sector)));
      next=now+pause*pace*climax;
    }
  }

  final class Burst {
    final float x,y,z,range,distance,time,radius,life,transmission,phase;
    final int col, kind, n, sector, audioId;
    final float audioGain, speed;
    final boolean hazeSource, audible;
    final float[] stars; // xyz direction, individual lifetime multiplier, seed
    boolean audioPlayed;
    float emphasis;

    Burst(Site site,float when) {
      time = when; sector = site.sector;
      double bearing = site.bearing + (rand() - .5) * .038;
      range = Math.min(bound * .99f, Observation.range(show.opt,site.range * (.91f + .13f * rand())));
      x = (float)Math.sin(bearing) * range;
      y = (float)Math.cos(bearing) * range;
      float altitude=site.elevation+(rand()-.5f)*Math.min(30f,bound*.035f)+1.5f;
      z=(show.opt.length>Observation.KEY?Math.max(4f,altitude):altitude)+Observation.relativeGround(show.opt,x,y,show.heading);
      distance = (float)Math.sqrt(x*x+y*y+z*z);
      float pick = rand();
      kind = pick < .18f ? 0 : pick < .68f ? 1 : pick < .88f ? 2 : 3;
      radius = site.size * (.62f + .76f * rand()) * (kind == 0 ? .48f : 1);
      life = (kind == 0 ? .80f + .58f*rand() : 1.68f + 1.16f*rand())
          * (.84f+.16f*show.tail);
      transmission=(float)Math.exp(-Math.max(0,distance-150)*(factor<=1?.00036f:.00025f));
      phase = rand();
      col = show.opt[3] == 0 ? PALETTE[random.nextInt(PALETTE.length)] : Show.colors[show.opt[3]-1];
      int base=kind==0?5:distance>bound*.64f?13:distance>bound*.30f?19:27;
      n=factor<=1?base:distance>900?Math.max(4,base/2):Math.max(6,(int)(base*.76f));
      hazeSource = kind != 0 && rand() < .13f;
      audible = rand() < (distance > bound*.55f ? .065f : .09f)/((factor<=1)?1:(float)Math.sqrt(factor));
      int flower = kind == 2 ? 2 : kind == 3 ? 4 : 1;
      if (show.opt[0] > 0 && show.opt[0] < Flowers.names.length) flower=show.opt[0];
      FlowerAudio.Cue cue = FlowerAudio.get(flower).burst[0];
      audioId = cue.id; audioGain = cue.gain; speed = cue.speed * (.9f + .17f*rand());
      stars = new float[n*5];
      for (int j=0;j<n;j++) {
        float h=rand()*2-1;
        double theta=rand()*Math.PI*2;
        float r=(float)Math.sqrt(Math.max(0,1-h*h));
        float scale=.50f+.50f*rand();
        int i=j*5;
        stars[i]=(float)Math.cos(theta)*r*scale;
        stars[i+1]=(float)Math.sin(theta)*r*scale;
        stars[i+2]=h*scale;
        stars[i+3]=.55f+.45f*rand();
        stars[i+4]=rand();
      }
    }
    float age(float now) { return now-time; }
    boolean live(float now) { float a=age(now); return a>=0 && a<life; }
    boolean far() { return range>bound*.55f; }
    boolean centerVisible(float[] pose,float fx,float fy,float margin) {
      float d=-(pose[2]*x+pose[5]*y+pose[8]*z);
      if (d<5) return false;
      float a=fx*(pose[0]*x+pose[3]*y+pose[6]*z)/d;
      float b=fy*(pose[1]*x+pose[4]*y+pose[7]*z)/d;
      return Math.abs(a)<1+margin && Math.abs(b)<1+margin;
    }
    boolean visible() {
      return centerVisible(show.m,show.fx,show.fy,.16f);
    }
    void render(float now) {
      float t=age(now);
      if(t<0 || t>=life || !visible())return;
      // Flashes begin only at the explosion time. Far stars use small, dim dots and
      // at most one cheap elongated tail; no stationary pre-ignition anchor.
      float f=1f-(float)Math.exp(-2.65f*t);
      float light=(float)Math.exp(-14*t)*transmission;
      if(t<.33f) {
        show.dot(x,y,z,Math.max(5,radius*1.46f),col,.55f*light,1);
        show.dot(x,y,z,Math.max(1.2f,radius*.16f),0xffe4b7,1.26f*light,0);
      }
      float fall=(kind==2?2.9f:1.7f)*t*t;
      float drift=(show.wind+.9f)*t*.38f;
      int step=Quality.cityStep(show.quality,distance,bound);
      if(factor>1&&distance>550&&show.loadPressure>.40f)step=Math.max(step,show.loadPressure>.72f?3:2);
      for(int j=0;j<n;j+=step) {
        int i=j*5;
        float a=t/(life*stars[i+3]);
        if(a>=1)continue;
        float seed=stars[i+4];
        float v=(float)Math.pow(1-a,.9f)*transmission*(.65f+.50f*seed);
        if(kind==3)v*=.24f+.76f*Math.abs((float)Math.sin(t*(18+seed*17)+seed*69));
        float vx=stars[i]*radius,vy=stars[i+1]*radius,vz=stars[i+2]*radius;
        float px=x+vx*f+drift*show.origin[0],py=y+vy*f+drift*show.origin[3],pz=z+vz*f-fall;
        int color = show.opt[3]==0 && j%7==0 ? 0xffe3aa : col;
        float spark=kind==0?1.45f:1.38f;
        float df=.052f*2.65f*(1-f);
        show.stroke(px,py,pz,spark,color,1.65f*v,0,vx*df,vy*df,vz*df-.12f*t);
        boolean tail=show.quality==Quality.HIGH?n>5&&j%2==0:
            show.quality==Quality.LOW?n>19&&j%3==0:n>13&&j%2==0;
        if(tail && t>.10f) {
          float previous=1-(float)Math.exp(-2.65f*Math.max(0,t-.11f*show.tail));
          show.stroke(x+vx*previous+drift*show.origin[0],y+vy*previous+drift*show.origin[3],
              z+vz*previous-fall, .82f, Realism.tailColor(color,.4f), .52f*v,0,vx*df,vy*df,vz*df);
        }
      }
    }
    void audio(float now) {
      if(audioPlayed||now<time)return;
      audioPlayed=true;
      if(show.sound==null||show.volume<=0||now-time>.20f)return;
      float depth=-(show.m[2]*x+show.m[5]*y+show.m[8]*z);
      float a=0,b=0,weight=0;
      if(depth>5){
        a=show.fx*(show.m[0]*x+show.m[3]*y+show.m[6]*z)/depth;
        b=show.fy*(show.m[1]*x+show.m[4]*y+show.m[7]*z)/depth;
        if(Math.abs(a)<=1 && Math.abs(b)<=1){
          weight=show.riseVisibility(b,z);
          if(show.horizon!=null)weight*=show.horizon.visibility(a,b,depth,show.eye);
        }
      }
      if(weight>.05f){
        emphasis=weight*transmission*Math.min(1,(float)Math.sqrt(460/distance))
            *(.75f+.25f*phase)*Math.min(1.25f,.72f+radius/55);
        int at=lastDirect;
        while(at>0&&direct[at-1].emphasis<emphasis){
          if(at<directLimit)direct[at]=direct[at-1];
          at--;
        }
        if(at<directLimit){
          direct[at]=this;
          lastDirect=Math.min(directLimit,lastDirect+1);
        }
      }else if(audible && lastAudio<(factor<=1?8:14)){
        // Keep a lower, diffuse bed for events outside the camera frustum.
        float gain=show.volume*audioGain*transmission*(.085f+.04f*phase)/(float)Math.sqrt(factor)
            *Math.min(1,(float)Math.sqrt(240/distance));
        show.audioCue(AudioTiming.at(show.opt,now,distance),audioId,gain,pan(),speed);
        lastAudio++;
      }
    }
    float pan(){
      float p=(show.m[0]*x+show.m[3]*y+show.m[6]*z)/distance;
      return Math.max(-.92f,Math.min(.92f,show.fx<0?-p:p));
    }
    void report(float now,float gain){
      float at=AudioTiming.at(show.opt,now,distance);
      // Preserve sub-frame ordering without putting the first impact before
      // the visual or stacking all simultaneous transients on one sample.
      float offset=(frameSpan-Math.min(frameSpan,now-time))*Math.min(1,.018f/Math.max(.001f,frameSpan));
      int id=show.opt[0]==0 && audioId<=5 ? 1+(int)(phase*5) : audioId;
      show.audioCue(at+offset,Mix.ATTACK+id,show.volume*audioGain*emphasis*gain,pan(),speed);
    }
    void smoke(float now) {
      float t=age(now),life=show.smokeMode==2?10f:6.5f;
      if(!hazeSource || t<0 || t>life)return;
      float decay=(float)Math.exp(-t/(show.smokeMode==2?5f:3f));
      float warmth=Math.min(1,.12f+flash[sector]*.9f+show.illumination*.44f);
      int red=100+(int)(warmth*117),green=84+(int)(warmth*77),blue=84+(int)(warmth*16);
      int color=red<<16|green<<8|blue;
      float drift=(show.wind+.9f)*t*.66f;
      float opacity=(show.smokeMode==2?.12f:.07f)*decay*transmission;
      show.cloud(x+drift*show.origin[0],y+drift*show.origin[3],z+t*.6f,
          radius*.66f+12+t*3f,color,opacity,phase);
      if(show.quality!=Quality.LOW&&show.loadPressure<.60f)show.cloud(x+radius*.36f+drift*show.origin[0],y-radius*.25f+drift*show.origin[3],z+t*.9f-4,
          radius*.73f+8+t*2.7f,color,opacity*.71f,1-phase);
    }
  }

  CityLayer(Show show,Random random) {
    this.show=show;
    this.random=random;
    factor=Density.cityFactor(show.opt);
    bound=show.opt.length>Density.FAR_KEY
        ? (Density.extended(show.opt)?Density.farLimit(show.opt):show.field)
        : factor<=1?(show.field>0?show.field:DEFAULT_RANGE):Density.farLimit(show.opt);
    perSector=Math.max(PER_SECTOR,Math.round(PER_SECTOR*factor));
    eventCap=factor<=1?MAX_EVENTS:Math.min(6400,Math.round(MAX_EVENTS*factor*.72f));
    sites=new Site[SECTORS*perSector];
    pace=new float[]{1.30f,1f,.84f}[show.opt[4]];
    for(int sector=0;sector<SECTORS;sector++)
      for(int i=0;i<perSector;i++)sites[sector*perSector+i]=new Site(sector,i);
  }

  void advance(float now) {
    float elapsed=Math.max(0,Math.min(10,now-last));
    last=now;
    float fall=(float)Math.exp(-elapsed/(show.smokeMode==2?5f:3f));
    float blink=(float)Math.exp(-elapsed*5);
    for(int i=0;i<SECTORS;i++){haze[i]*=fall;flash[i]*=blink;}
    for (Iterator<Burst> it=bursts.iterator();it.hasNext();) {
      Burst b=it.next();
      float keep=b.life;
      if(b.audible)keep=Math.max(keep,AudioTiming.travel(show.opt,b.distance)+.7f);
      if(b.hazeSource && show.smokeMode>0)keep=Math.max(keep,show.smokeMode==2?10f:6.5f);
      if(b.age(now)>keep)it.remove();
    }
    for(Site site:sites)if(now>=site.next){
      if(bursts.size()<eventCap){
        // Do not backfill many old bursts when the render loop stalls.
        float when=Math.max(site.next,now-.19f);
        Burst b=new Burst(site,when);
        bursts.add(b);fired++;
        if(show.smokeMode>0){
          haze[site.sector]=Math.min(1.35f,haze[site.sector]+.025f*b.transmission);
          flash[site.sector]=Math.min(1.15f,flash[site.sector]+.10f*b.transmission);
        }
      }
      site.schedule(now);
    }
    lastAudio=lastDirect=0;
    frameSpan=Math.min(.2f,elapsed);
    directLimit=Math.min(direct.length,Math.max(3,Math.round(elapsed*(show.quality==Quality.LOW?180:320))));
    for(Burst b:bursts)b.audio(now);
    float gain=.32f/(float)Math.sqrt(Math.max(1,lastDirect/(float)Math.max(1,elapsed*95)));
    for(int i=0;i<lastDirect;i++){
      direct[i].report(now,gain);
      direct[i]=null;
    }
    lastAudio+=lastDirect;
  }

  void smoke(float now) {
    if(show.smokeMode==0)return;
    // Modest broad, warm, uneven horizon glow only when actual neighborhood
    // bursts have seeded smoke. No screen-locked haze or light before bursts.
    for(int i=0;i<SECTORS;i++)if(haze[i]>.01f){
      double a=show.heading+(i+.42)*Math.PI*2/SECTORS;
      float h=haze[i],light=Math.min(1,flash[i]+show.illumination*.26f);
      float x=(float)Math.sin(a)*bound*.78f,y=(float)Math.cos(a)*bound*.78f;
      int r=99+(int)(light*123),g=82+(int)(light*78),b=72+(int)(light*20);
      int color=r<<16|g<<8|b;
      float strength=(show.smokeMode==2?.30f:.16f)*h;
      float drift=show.wind*2;
      show.cloud(x+drift*show.origin[0],y+drift*show.origin[3],8+Observation.relativeGround(show.opt,x,y,show.heading)+1.5f,bound*.115f,color,strength,(i*.137f)%1);
      if(show.quality!=Quality.LOW&&show.loadPressure<.60f)show.cloud(x*.91f,y*.91f,bound*.045f+Observation.relativeGround(show.opt,x,y,show.heading)+1.5f,bound*.085f,color,strength*.62f,(i*.293f)%1);
    }
    for(Burst b:bursts)b.smoke(now);
  }

  void lights(float now) {
    int start=show.points.position()/8;
    int budget=factor<=1?(show.quality==Quality.LOW?9000:MAX_POINTS):(show.quality==Quality.LOW?12000:23000);
    visible=0;visibleFar=0;
    for(Burst b:bursts)if(b.live(now) && b.visible()){
      visible++;if(b.far())visibleFar++;
      // Reserve enough of the original 70k-point budget for detailed foreground
      // flowers. A single low-cost burst can contribute at most 42 points.
      if(show.points.position()/8-start+45<=budget)b.render(now);
      else if(factor>1&&show.points.position()/8-start<budget&&now-b.time<.45f)show.dot(b.x,b.y,b.z,1.4f,b.col,.62f*b.transmission,0);
    }
    lastPoints=show.points.position()/8-start;
  }
}
