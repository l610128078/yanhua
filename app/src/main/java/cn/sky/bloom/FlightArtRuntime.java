package cn.sky.bloom;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Random;

/** One instance per recovered Flight. All calls are on its render thread. */
final class FlightArtRuntime {
  private final FlightArtBridge.Selection selection;
  private final long seed;
  private final int[] kinds;
  private final HashMap<String,FlightArtBridge.Work> works=new HashMap<>();
  private long cycle=-1,lastRound=-1;
  FlightCityTimeline cityClock;
  private long silenceUs=-1;
  void silenceThrough(long us){silenceUs=us;for(GiantShow s:show.giants)silenceGiant(s);}
  private void silenceGiant(GiantShow s){if(silenceUs<0)return;
    if(silenceUs>=Math.round((double)s.start*1e6))s.launched=true;
    if(silenceUs>=Math.round((double)s.burst*1e6))s.reported=true;
    if(silenceUs>=Math.round((double)s.burst*1e6)+800000)s.secondary=true;
  }
  private LayerShow show;
  enum MainRole { NONE, TEXT, IMAGE }
  private FlightWorld.Cue textCue,imageCue;

  /** Original finite event, even after retirement. Never reinsert it into World.
   * Flight owns the persistent shells and gates creation on us >= startUs. */
  FlightWorld.Cue mainCue(MainRole role){
    return role==MainRole.TEXT?textCue:role==MainRole.IMAGE?imageCue:null;
  }

  MainRole mainRole(FlightWorld.Cue cue){
    if(cue!=null){
      if(cue.equals(textCue))return MainRole.TEXT;
      if(cue.equals(imageCue))return MainRole.IMAGE;
    }
    return MainRole.NONE;
  }

  // Flight anchors its own shells. Only the two legacy layers submit absolute
  // coordinates. Translate those once at the shared point-buffer boundary.
  private static final class LayerShow extends Show {
    float east,north,up;
    int end,smokeEnd;
    boolean layer;FlightProjectionFrame.Builder capture;
    LayerShow(int[] o){super(o,Show.upright(0,0),null);}
    @Override void stroke(float x,float y,float z,float size,int color,float power,
                          float haze,float dx,float dy,float dz){
      if(layer){
        if(capture==null&&points.position()>=end)return;
        x-=east;y-=north;z-=up;
      }
      if(capture!=null)capture.add(x,y,z,size,color,power,haze,dx,dy,dz);
      if(!layer||points.position()<end)super.stroke(x,y,z,size,color,power,haze,dx,dy,dz);
    }
    @Override void cloud(float x,float y,float z,float size,int color,float opacity,float phase){
      if(layer){
        if(capture==null&&smokePoints.position()>=smokeEnd)return;
        x-=east;y-=north;z-=up;
      }
      if(capture!=null)capture.cloud(x,y,z,size,color,opacity,phase);
      if(!layer||smokePoints.position()<smokeEnd)super.cloud(x,y,z,size,color,opacity,phase);
    }
  }

  void partition(int group,int quota){if(show.capture!=null)show.capture.partition(group,quota);}
  private int layerRoom(){return show.capture==null?(show.end-show.points.position())/8:show.capture.layerRoom();}
  void capture(FlightProjectionFrame.Builder value){show.capture=value;show.flightCaptureAll=value!=null;}
  static Show newShow(int[] options){
    int[] o=options.clone();
    // FlightActivity copies density but may leave the virtual field at zero.
    if(o.length>Density.FAR_KEY && !Density.extended(o) && o[15]==0 && Density.level(o)>=5){
      for(int i=1;i<Show.FIELD.length;i++)if(Show.FIELD[i]==CityLayer.DEFAULT_RANGE)o[15]=i;
    }
    return new LayerShow(o);
  }

  FlightArtRuntime(FlightArtBridge.Selection selection,long seed){
    this.selection=selection;
    this.seed=seed;
    kinds=selection.giant.selectedKinds();
  }

  void bind(Flight f){
    show=(LayerShow)f.show;
    show.mixing=false; // Near works are supplied explicitly to Flight.create.
    // Resolve only the first authored HERO slots. No cursor, clock or audio
    // side effects. Replay keeps the same immutable timeline and scene.
    textCue=imageCue=null;
    FlightArtBridge.Work text=selection.mainText(),image=selection.mainImage();
    if(text==null && image==null)return;
    for(FlightTimeline.Cue t:f.timeline.cuesForCycle(0)){
      if(t.styleHint!=FlightTimeline.HERO)continue;
      if(text!=null && textCue==null)textCue=event(f,t,t.burstUs+text.seconds*1000000L);
      else if(image!=null && imageCue==null)imageCue=event(f,t,t.burstUs+image.seconds*1000000L);
      else break;
    }
    // Coincident HERO centers would stack both held designs. Keep a symmetric
    // baseline in the original region, independent of eye, aspect and time.
    if(textCue!=null && imageCue!=null && textCue.regionId.equals(imageCue.regionId)
        && textCue.center.equals(imageCue.center)){
      FlightWorld.Region r=f.scene.requireRegion(textCue.regionId);
      textCue=offset(f,textCue,r,-1);
      imageCue=offset(f,imageCue,r,1);
    }
  }

  private static FlightWorld.Cue offset(Flight f,FlightWorld.Cue c,FlightWorld.Region r,int side){
    return f.scene.cue(c.slotId,c.regionId,c.seed,c.startUs,c.burstUs,c.endUs,c.styleHint,
        new FlightWorld.Vec3(r.center.east+side*.98*r.halfEast,r.center.north,r.center.up-side*.75*r.halfUp));
  }

  void reset(Flight f){
    cycle=lastRound=-1;silenceUs=-1;
    works.clear();
    show.giants.clear();
    show.giant=null;
    show.cityArtRandom.setSeed(seed^0x43697479536c6f74L);
    show.designs=selection.copyMixDesigns();
    show.city=selection.city.enabled?new CityLayer(show,new Random(seed^0x43495459L)):null;
    cityClock=show.city==null?null:new FlightCityTimeline(show.city,seed^0x54574f56494557L);
  }

  // Slot selection is independent of visibility and FPS. Reconstruct just
  // the current and preceding authored cycles even after a very large seek.
  private void plan(Flight f,long index){
    FlightArtBridge.MixCursor cursor=selection.newCursor(seed+index,false);
    for(FlightTimeline.Cue t:f.timeline.cuesForCycle(index)){
      slots.add(t);
      FlightArtBridge.Work work;
      if(textCue!=null && textCue.slotId.equals(t.id))work=selection.mainText();
      else if(imageCue!=null && imageCue.slotId.equals(t.id))work=selection.mainImage();
      else work=cursor.nextSlot();
      if(work!=null)works.put(t.id,work);
    }
    cursor.close();
  }

  void collect(Flight f,long us,ArrayList<FlightWorld.Cue> incoming){
    if(!selection.ordinaryAllowed)return;
    if(selection.mainText()==null && selection.mainImage()==null && selection.mixedWorks().isEmpty()){
      for(FlightTimeline.Cue t:f.timeline.activeCues(us))add(f,t,us,incoming);
      return;
    }
    long index=us/FlightTimeline.DURATION_US;
    if(index!=cycle){
      cycle=index;works.clear();slots.clear();
      if(index>0)plan(f,index-1);
      plan(f,index);
    }
    for(FlightTimeline.Cue t:slots)if(t.startUs<=us)add(f,t,us,incoming);
  }

  private final ArrayList<FlightTimeline.Cue> slots=new ArrayList<>();
  private void add(Flight f,FlightTimeline.Cue t,long us,ArrayList<FlightWorld.Cue> out){
    FlightWorld.Cue main=textCue!=null && textCue.slotId.equals(t.id)?textCue:
        imageCue!=null && imageCue.slotId.equals(t.id)?imageCue:null;
    if(main!=null){
      if(main.activeAt(us))out.add(main);
      return;
    }
    FlightArtBridge.Work work=works.get(t.id);
    long end=work==null?t.endUs:t.burstUs+work.seconds*1000000L;
    if(us<end)out.add(event(f,t,end));
  }

  private static FlightWorld.Cue event(Flight f,FlightTimeline.Cue t,long end){
    return f.scene.cue(t.id,t.regionId,t.seed,t.startUs,t.burstUs,end,t.styleHint,
        new FlightWorld.Vec3(t.center.east,t.center.north,t.center.up));
  }

  SparkArt design(FlightWorld.Cue cue){
    MainRole role=mainRole(cue);
    if(role!=MainRole.NONE)return selection.copyMain(role==MainRole.IMAGE);
    if(cue==null || (textCue!=null && textCue.slotId.equals(cue.slotId))
        || (imageCue!=null && imageCue.slotId.equals(cue.slotId)))return null;
    FlightArtBridge.Work work=works.get(cue.slotId);
    return work==null?null:work.copyForExistingRenderer();
  }

  private void giants(float now){
    FlightArtBridge.GiantSelection g=selection.giant;
    float first=g.mixed?3.5f:0;
    if(!g.active || now<first)return;
    for(int i=show.giants.size()-1;i>=0;i--)
      if(show.giants.get(i).finishTime()<now)show.giants.remove(i);
    long round=(long)((now-first)/g.interval);
    int batch=g.simultaneous?kinds.length:1;
    // Keep auto framing fixed across rotation, detail changes and replay.
    float fx=show.fx,fy=show.fy;
    try{
      show.fx=show.fy=1;
      for(long r=Math.max(lastRound+1,round-3);r<=round;r++){
        float start=r==0?first:first+r*g.interval;
        if(now-start>13.5f)continue;
        for(int i=0;i<batch;i++){
          int kind=kinds[g.simultaneous?i:(int)Math.floorMod(r,kinds.length)];
          GiantShow shell=new GiantShow(show,start,kind,i,batch);
          if(now>shell.finishTime())continue;
          shell.launched=now-start>.15f;
          shell.reported=now-shell.burst>.15f;
          shell.secondary=now-shell.burst>.95f;
          silenceGiant(shell);show.giants.add(shell);
        }
      }
      lastRound=round;
    }finally{show.fx=fx;show.fy=fy;}
    for(GiantShow shell:show.giants)shell.draw(now);
  }

  void draw(Flight f,FlightQuality.Budget budget){
    boolean special=f.ordinary!=null&&!GiantShow.solo(show.opt)&&(GroundShow.active(show.opt)||Presets.newYear(show.opt)||NewYear.selection(show.opt)!=0);
    if(!selection.giant.active && show.city==null&&!special)return;
    float now=f.time;
    int room=show.capture==null?show.points.remaining()/8:show.capture.room();
    FlightArtBridge.FrameBudget b=selection.budget(budget.preset,room,0,
        selection.giant.active && (!selection.giant.mixed || now>=3.5f)?64000:0,
        show.city==null?0:23000);
    show.east=f.east;show.north=f.north;show.up=f.altitude-show.eye;
    show.layer=true;
    try{
      if(show.capture!=null)show.capture.smokeBudget(budget);
      show.smokeEnd=show.smokePoints.position()+8*budget.smokePuffs(show.smokePoints.remaining()/8);
      if(special){
        Sound original=show.sound;show.end=show.points.limit();partition(1,room);
        if(f.ordinary.silentSpecial)show.sound=null;
        try {
          if(GroundShow.active(show.opt)){if(show.ground==null)show.ground=new GroundShow(show);show.ground.frame(now);}
          if(GroundShow.mode(show.opt)!=GroundShow.ONLY&&(Presets.newYear(show.opt)||NewYear.selection(show.opt)!=0)){
            if(show.newYear==null)show.newYear=new NewYear(show);
            if(Presets.newYear(show.opt))show.newYear.frame(now);else show.newYear.selectedFrame(now);
          }
        }finally{show.sound=original;f.ordinary.silentSpecial=false;}
      }
      show.end=show.points.position()+8*b.giant;
      partition(2,b.giant);giants(now);
      CityLayer city=show.city;
      if(city!=null){
        partition(3,b.city);
        // Already advanced by the world owner; presentation never schedules city events.
        int start=show.points.position();
        show.end=start+8*b.city;
        // CityLayer.lights culls from the static observer. Use its existing
        // burst renderers and let Show project from the moving eye instead.
        int far=0;
        for(CityLayer.Burst burst:city.bursts){
          if(layerRoom()<=0)break;
          if(burst.rising(now))burst.renderLaunch(now,layerRoom());
        }
        for(CityLayer.Burst burst:city.bursts){
          if(layerRoom()<=0)break;
          if(!burst.live(now))continue;
          if(burst.far() && far++%budget.farDecorationStride!=0)continue;
          if(burst.drawBudget()<=layerRoom())burst.renderVisible(now);
        }
        city.lastPoints=(show.points.position()-start)/8;
        city.smoke(now);
      }
    }finally{show.layer=false;}
  }
}
