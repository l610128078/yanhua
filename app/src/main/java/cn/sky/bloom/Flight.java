package cn.sky.bloom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Fictional scenic camera; a single monotonic display clock and immutable scene anchors. */
final class Flight {
  static final int MANUAL=0,WEAVE=1,ORBIT=2,DIVE=3,BAY=4;
  static final long DEFAULT_SEED=0x536b794261795630L,RESUME_US=2_000_000L;
  final Show show;
  final FlightWorld.Scene scene;
  final FlightTimeline timeline;
  final FlightArtRuntime artwork;FlightOrdinaryProgram ordinary;
  final FlightQuality.Budget defaultBudget;
  private final Show.Shell[] mainSlots=new Show.Shell[2];
  private static final FlightArtRuntime.MainRole[] MAIN_ROLES={FlightArtRuntime.MainRole.TEXT,FlightArtRuntime.MainRole.IMAGE};
  private FlightProjectionFrame emitted;
  private float glanceYaw,glancePitch,comfort=1;
  private FlightWorld.World world;
  private FlightWorld.Snapshot snapshot;
  private final LinkedHashMap<String,Show.Shell> active=new LinkedHashMap<>();
  private final ArrayList<FlightWorld.Cue> incoming=new ArrayList<>();
  private final ArrayList<String> retired=new ArrayList<>();
  private FlightTimeline.Pose transition;
  private FlightTimeline.Resume resume;
  private long transitionStart,clockUs;
  private double stepRemainder;
  int mode=BAY;
  float east,north,pitch,time,phase,yaw,altitude=28,forward,side,turn,climb,bank,viewScale=1.35f;
  Flight(int[] options){this(options,DEFAULT_SEED);}
  Flight(int[] options,long seed){this(options,seed,null);}
  Flight(int[] options,long seed,FlightArtBridge.Selection selection){
    show=selection==null?new Show(options,Show.upright(0,0),null):FlightArtRuntime.newShow(options);show.flight=true;
    defaultBudget=new FlightQuality(Quality.level(options),30).budget();
    artwork=selection==null?null:new FlightArtRuntime(selection,seed);
    scene=new FlightWorld.Scene(seed);
    timeline=new FlightTimeline(seed,id->{FlightWorld.Region r=scene.requireRegion(id);
      return new FlightTimeline.Region(r.id,r.center.east,r.center.north,r.center.up,r.halfEast,r.halfNorth,r.halfUp);});
    if(artwork!=null)artwork.bind(this);
    restart();
  }
  void useOrdinaryProgram(){
    if(ordinary==null){ordinary=new FlightOrdinaryProgram(show,scene.seed);restart();}
  }
  /** Only explicit replay resets the clock; route selection and takeover never do. */
  void restart(){
    clockUs=0;stepRemainder=0;time=phase=0;mode=BAY;transition=null;resume=null;transitionStart=0;
    forward=side=turn=climb=0;world=new FlightWorld.World(scene);active.clear();show.shells.clear();
    emitted=null;mainSlots[0]=mainSlots[1]=null;show.totalShells=0;show.soundIndex=0;show.points.clear();show.smokePoints.clear();
    if(ordinary!=null)ordinary.reset();setViewOffset(0,0,1);if(artwork!=null)artwork.reset(this);
    apply(timeline.poseAt(0));syncCues(false);
  }
  long timeUs(){return clockUs;}
  FlightWorld.Snapshot snapshot(){return snapshot;}
  Show.Shell shell(String id){return active.get(id);}
  FlightWorld.Vec3 eye(){return new FlightWorld.Vec3(east,north,altitude);}
  FlightTimeline.Pose pose(){return new FlightTimeline.Pose(east,north,altitude,yaw,pitch,bank,viewScale,null);}
  void select(int route){
    if(route<MANUAL||route>BAY||mode==route)return;
    mode=route;phase=0;forward=side=turn=climb=0;transition=null;resume=null;
    if(route==BAY)resume=timeline.resumeFrom(pose(),clockUs,RESUME_US);
    else if(route!=MANUAL){transition=pose();transitionStart=clockUs;}
  }
  static float clamp(float v,float limit){return Math.max(-limit,Math.min(limit,v));}
  static float ramp(float t,float a,float b){float u=Math.max(0,Math.min(1,(t-a)/(b-a)));return u*u*(3-2*u);}
  private static double limit(double x,double lo,double hi){return Math.max(lo,Math.min(hi,x));}
  private static double ease(double u){u=limit(u,0,1);return u*u*u*(10+u*(-15+6*u));}
  private static double lerp(double a,double b,double u){return a+(b-a)*u;}
  void step(float dt,float steering,float lift,float strafe,float thrust){
    if(!Float.isFinite(dt)||dt<0||dt>1)throw new IllegalArgumentException("display delta");
    double micros=dt==1f/30?1000000.0/30:dt==1f/60?1000000.0/60:dt*1e6;
    double sum=stepRemainder+micros;long add=(long)Math.floor(sum+1e-7);stepRemainder=sum-add;
    advanceTo(clockUs+add,steering,lift,strafe,thrust);
  }
  void advanceTo(long targetUs,float steering,float lift,float strafe,float thrust){
    advanceWorld(targetUs,steering,lift,strafe,thrust,false,1f);
  }
  // Explicit history reconstruction, distinct from dropped live presentation frames.
  void seekTo(long targetUs){advanceWorld(targetUs,0,0,0,0,true,0);}
  void advancePreviewTo(long targetUs,float steering,float lift,float strafe,float thrust){
    advanceWorld(targetUs,steering,lift,strafe,thrust,false,.1f);
  }
  private void advanceWorld(long targetUs,float steering,float lift,float strafe,float thrust,boolean historical,float manualLimit){
    if(targetUs<clockUs||targetUs>FlightTimeline.MAX_TIME_US)throw new IllegalArgumentException("display time");
    if(!Float.isFinite(steering)||!Float.isFinite(lift)||!Float.isFinite(strafe)||!Float.isFinite(thrust))throw new IllegalArgumentException("display gesture");
    float dt=(float)Math.min(manualLimit,(targetUs-clockUs)/1e6);clockUs=targetUs;time=(float)(targetUs/1e6);phase+=dt;
    if(mode==MANUAL)manual(dt,clamp(steering,1),clamp(lift,1),clamp(strafe,1),clamp(thrust,1));
    else{
      FlightTimeline.Pose target=routePose(mode,targetUs);
      if(resume!=null){target=resume.poseAt(targetUs);if(targetUs-resume.startUs>=resume.durationUs)resume=null;}
      else if(transition!=null){double w=ease((targetUs-transitionStart)/(double)RESUME_US);target=blend(transition,target,w);if(targetUs-transitionStart>=RESUME_US)transition=null;}
      apply(target);
    }
    syncCues(historical);
  }
  private void manual(float dt,float steering,float lift,float strafe,float thrust){
    float e=1-(float)Math.exp(-6*dt);forward+=(thrust*88-forward)*e;side+=(strafe*58-side)*e;
    turn+=(steering*1.65f-turn)*e;climb+=(lift*65-climb)*e;bank+=((-turn*.24f-side*.004f)-bank)*e;
    yaw+=turn*dt;altitude=(float)limit(altitude+climb*dt,20,430);pitch+=((climb*.007f)-pitch)*e;
    float sin=(float)Math.sin(yaw),cos=(float)Math.cos(yaw);
    // Bounds of the fictional stage, entirely inside the graphic scene.
    east=(float)limit(east+(forward*sin+side*cos)*dt,-650,650);
    north=(float)limit(north+(forward*cos-side*sin)*dt,-300,1050);
    viewScale=(float)limit(1.48-.0034*Math.sqrt(forward*forward+side*side+climb*climb),.92,1.48);
  }
  /** Alternate authored visual perspectives share the same scenic timeline and event stream. */
  private FlightTimeline.Pose routePose(int route,long at){
    FlightTimeline.Pose p=timeline.poseAt(at);if(route==BAY)return p;
    double u=2*Math.PI*(at%FlightTimeline.DURATION_US)/FlightTimeline.DURATION_US;
    double cos=Math.cos(p.yaw),sin=Math.sin(p.yaw),cp=Math.cos(p.pitch);
    double fx=p.east+170*cp*sin,fy=p.north+170*cp*cos,fz=p.up+170*Math.sin(p.pitch);
    double x=p.east,y=p.north,z=p.up,roll=0;
    if(route==WEAVE){double offset=34*Math.sin(u*3);x+=offset*cos;y-=offset*sin;z+=12*Math.sin(u*2);roll=.10*Math.sin(u*3);}
    else if(route==ORBIT){double angle=.55*Math.sin(u),dx=x-fx,dy=y-fy;x=fx+dx*Math.cos(angle)-dy*Math.sin(angle);y=fy+dx*Math.sin(angle)+dy*Math.cos(angle);z+=18*Math.sin(u*2);roll=.08*Math.sin(u);}
    else if(route==DIVE){z+=62*Math.sin(u*2);x+=12*Math.sin(u*2)*cos;y-=12*Math.sin(u*2)*sin;}
    x=limit(x,-650,650);y=limit(y,-300,1050);z=limit(z,20,430);
    double dx=fx-x,dy=fy-y,dz=fz-z;
    return new FlightTimeline.Pose(x,y,z,Math.atan2(dx,dy),Math.atan2(dz,Math.hypot(dx,dy)),roll,p.viewScale,p.focusRegion);
  }
  private static FlightTimeline.Pose blend(FlightTimeline.Pose a,FlightTimeline.Pose b,double w){
    return new FlightTimeline.Pose(lerp(a.east,b.east,w),lerp(a.north,b.north,w),lerp(a.up,b.up,w),a.yaw+FlightTimeline.angleDelta(a.yaw,b.yaw)*w,
        lerp(a.pitch,b.pitch,w),a.roll+FlightTimeline.angleDelta(a.roll,b.roll)*w,lerp(a.viewScale,b.viewScale,w),b.focusRegion);
  }
  private void apply(FlightTimeline.Pose p){east=(float)p.east;north=(float)p.north;altitude=(float)p.up;yaw=(float)p.yaw;pitch=(float)p.pitch;bank=(float)p.roll;viewScale=(float)p.viewScale;}
  FlightTimeline.Pose cityListenerAt(long us){
    if(mode==MANUAL)return pose();
    if(resume!=null)return resume.poseAt(us);
    if(transition!=null)return blend(transition,routePose(mode,us),ease(limit((us-transitionStart)/(double)RESUME_US,0,1)));
    return routePose(mode,us);
  }
  private void syncCues(boolean historical){
    if(artwork!=null&&artwork.cityClock!=null)artwork.cityClock.tick(this,clockUs,historical);
    incoming.clear();if(artwork!=null)artwork.collect(this,clockUs,incoming);
    else for(FlightTimeline.Cue t:timeline.activeCues(clockUs))incoming.add(scene.cue(t.id,t.regionId,t.seed,t.startUs,t.burstUs,t.endUs,t.styleHint,new FlightWorld.Vec3(t.center.east,t.center.north,t.center.up)));
    if(ordinary!=null&&artwork!=null)incoming.removeIf(c->artwork.mainRole(c)==FlightArtRuntime.MainRole.NONE);
    snapshot=world.advanceTo(clockUs,incoming);retired.clear();
    for(Map.Entry<String,Show.Shell> e:active.entrySet()){boolean live=false;for(FlightWorld.Cue c:snapshot.activeCues)if(c.id.equals(e.getKey())){live=true;break;}if(!live)retired.add(e.getKey());}
    for(String id:retired)active.remove(id);show.shells.clear();
    for(FlightWorld.Cue cue:snapshot.activeCues){
      Show.Shell h=active.get(cue.id);
      if(h==null){
        FlightArtRuntime.MainRole role=artwork==null?FlightArtRuntime.MainRole.NONE:artwork.mainRole(cue);
        h=create(cue,role!=FlightArtRuntime.MainRole.NONE,false);
        if(role!=FlightArtRuntime.MainRole.NONE)mainSlots[role==FlightArtRuntime.MainRole.TEXT?0:1]=h;
        active.put(cue.id,h);
      }
      anchor(h,cue);show.shells.add(h);
    }
    if(ordinary!=null)ordinary.tick(this,historical);
    if(historical){
      for(FlightWorld.Cue c:snapshot.activeCues){
        Show.Shell h=active.get(c.id);if(clockUs>=c.startUs)h.up=true;
        if(clockUs>=c.burstUs){h.mainAudio=true;h.mainAudioAnchor=h.time;}
        if(clockUs>=c.burstUs+Math.round(Flowers.splitTime(h.type)*1e6))h.secondaryAudio=true;
      }
      if(artwork!=null)artwork.silenceThrough(clockUs);
    }
    if(artwork!=null)for(int i=0;i<2;i++){
      FlightWorld.Cue c=artwork.mainCue(MAIN_ROLES[i]);
      if(c==null||clockUs<c.endUs)continue;
      Show.Shell h=mainSlots[i];
      if(h==null){h=create(c,true,true);mainSlots[i]=h;}
      h.up=h.mainAudio=h.secondaryAudio=true;h.mainAudioAnchor=h.time;
      anchor(h,c);
    }
  }
  private static int flower(FlightWorld.Cue c){
    int[] choices;switch(c.styleHint){case FlightTimeline.ARC:choices=new int[]{2,14,17};break;case FlightTimeline.BLOSSOM:choices=new int[]{1,4,6,7};break;case FlightTimeline.LAYER:choices=new int[]{8,10,18,21};break;default:choices=new int[]{7,12,22,24};}
    return choices[(int)Math.floorMod(c.seed,choices.length)];
  }
  private Show.Shell create(FlightWorld.Cue c,boolean persistent,boolean historical){
    if(!persistent){show.random.setSeed(c.seed);show.soundIndex=0;}
    double bearing=Math.atan2(c.center.east,c.center.north);float range=(float)Math.max(50,Math.hypot(c.center.east,c.center.north));
    float scale=c.styleHint==FlightTimeline.HERO?.88f:c.styleHint==FlightTimeline.LAYER?.67f:.49f;
    float level=(float)c.center.up-show.height+1.5f;
    SparkArt work=artwork==null?null:artwork.design(c);
    Show.Shell h=persistent?show.flightMainShell(c.seed,(float)(c.startUs/1e6),level,bearing,range,scale,work,historical):show.new Shell((float)(c.startUs/1e6),0,level,bearing,range,scale,work==null?flower(c):41,work);
    h.worldCue=true;h.time=(float)(c.burstUs/1e6);h.delay=(c.burstUs-c.startUs)/1e6f;
    float desired=(c.endUs-c.burstUs)/1e6f*.83f;
    if(work==null&&h.life>0){float factor=desired/h.life;for(int j=3;j<h.star.length;j+=5)h.star[j]*=factor;h.life=desired;}
    if(clockUs-c.startUs>150_000)h.up=true;
    if(clockUs-c.burstUs>150_000){h.mainAudio=true;h.mainAudioAnchor=h.time;}
    if(clockUs-c.burstUs>Math.round(Flowers.splitTime(h.type)*1e6)+150_000)h.secondaryAudio=true;
    return h;
  }
  private void anchor(Show.Shell h,FlightWorld.Cue c){
    h.x=(float)(c.center.east-east);h.y=(float)(c.center.north-north);h.z=(float)(c.center.up-altitude);
    h.flightGroundX=(float)(c.ground.east-east);h.flightGroundY=(float)(c.ground.north-north);
    h.groundZ=(float)(c.ground.up-altitude);h.distance=Math.max(1,(float)Math.sqrt(h.x*h.x+h.y*h.y+h.z*h.z));
  }
  void beginAudioAtCurrentTime(){
    if(ordinary!=null)for(FlightOrdinaryProgram.Shot q:ordinary.shots)q.reanchor(this,true);
    for(FlightWorld.Cue c:snapshot.activeCues){Show.Shell h=active.get(c.id);if(clockUs>c.startUs)h.up=true;if(clockUs>c.burstUs){h.mainAudio=true;h.mainAudioAnchor=h.time;}if(clockUs>c.burstUs+Math.round(Flowers.splitTime(h.type)*1e6))h.secondaryAudio=true;}
  }
  FlightDualView.Pose displayedPose(){
    return new FlightDualView.Pose(east,north,altitude,Math.atan2(Math.sin(yaw+glanceYaw),Math.cos(yaw+glanceYaw)),
      clamp(pitch+glancePitch,1.52f),Math.atan2(Math.sin(bank*comfort),Math.cos(bank*comfort)),viewScale);
  }
  void freezeManual(){forward=side=turn=climb=0;}
  void setViewOffset(float lookX,float lookY,float comfortScale){
    // These offsets exist only in the displayed basis. The world, route and audio do not advance here.
    glanceYaw=clamp(lookX,1)*.85f;glancePitch=clamp(lookY,1)*.50f;comfort=Math.max(.1f,Math.min(1,comfortScale));
  }
  void effectSources(ArrayList<FlightEffects.Source> out){
    out.clear();
    if(ordinary!=null)for(FlightOrdinaryProgram.Shot q:ordinary.shots){
      if(q.burstUs>clockUs||q.endUs<=clockUs||q.up<0)continue;
      Show.Shell h=q.h;out.add(new FlightEffects.Source(q.id,q.id.hashCode(),new FlightEffects.Point(q.east,q.north,q.up),q.burstUs,Math.min(q.endUs,q.burstUs+FlightEffects.MAX_LIFE_US),
        Math.min(5000,Math.max(1,h.radius)),h.col&0xffffff,Math.min(1,Math.max(.1,h.scale))));
      if(out.size()>=110)break;
    }
    for(FlightWorld.Cue c:snapshot.activeCues){
      Show.Shell shell=active.get(c.id);
      if(shell==null||c.endUs<=c.burstUs||c.burstUs>clockUs||c.endUs<=clockUs)continue;
      out.add(new FlightEffects.Source(c.id,c.seed,new FlightEffects.Point(c.center.east,c.center.north,c.center.up),
        c.burstUs,c.endUs,Math.min(5000,Math.max(1,shell.radius)),shell.col&0xffffff,Math.min(1,Math.max(.1,shell.scale))));
    }
  }
  // Only the world owner emits (once per world snapshot). Additional cameras call packet.project.
  // The ordinary P1/no-inset path does not allocate or project this packet.
  FlightProjectionFrame emitProjectionFrame(float aspect,FlightQuality.Budget budget){
    if(artwork==null)throw new IllegalStateException("FPV scene adapter required");
    if(emitted!=null&&emitted.scene.elapsedUs==clockUs)return emitted;
    FlightProjectionFrame.Builder b=new FlightProjectionFrame.Builder(this);
    artwork.capture(b);try{render(aspect,budget);}finally{artwork.capture(null);}
    ArrayList<FlightEffects.Source> lights=new ArrayList<>();effectSources(lights);
    emitted=b.seal(snapshot,artwork.cityClock==null?null:artwork.cityClock.frame(),lights);
    return emitted;
  }
  int render(float aspect){return render(aspect,defaultBudget);}
  int render(float aspect,FlightQuality.Budget budget){
    if(!Float.isFinite(aspect)||aspect<=0)throw new IllegalArgumentException("display aspect");
    float[] pose=Show.upright(yaw+glanceYaw,clamp(pitch+glancePitch,1.52f));float c=(float)Math.cos(bank*comfort),s=(float)Math.sin(bank*comfort);
    for(int i=0;i<9;i+=3){float r=pose[i],u=pose[i+1];pose[i]=r*c+u*s;pose[i+1]=u*c-r*s;}
    show.m=pose;show.flightAltitude=altitude;show.fx=viewScale/Math.max(1,aspect);show.fy=show.fx*aspect;
    show.points.clear();show.smokePoints.clear();show.maxTrail=Math.max(1,budget.trailSamples(show.quality==Quality.LOW?5:12));
    // Reserve an equal bounded share for each present primary before lower-priority decor.
    int bound=show.points.limit(),count=(mainSlots[0]==null?0:1)+(mainSlots[1]==null?0:1);
    if(count!=0){
      int per=Math.min(MainArt.MAX_POINTS,Quality.trailBudget(budget.preset))/count;
      try{for(Show.Shell h:mainSlots)if(h!=null){
        if(artwork!=null)artwork.partition(0,per);
        show.points.limit(Math.min(bound,show.points.position()+per*8));
        h.draw(time);
      }}finally{show.points.limit(bound);}
    }
    if(artwork!=null)artwork.partition(1,FlightProjectionFrame.LIMIT);
    for(Show.Shell h:show.shells)if(!h.persistent){if(ordinary!=null&&show.smokeMode>0)show.drawSmoke(h,time);h.draw(time);}
    if(artwork!=null)artwork.draw(this,budget);
    return show.finishFrame();
  }
}
