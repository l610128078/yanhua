package cn.sky.bloom;

/** Recording-only camera move. All time is derived from the movie clock. */
final class Opening {
  static final int KEY=45, SAVE=46;
  static final String SEEN="openingDemoSeen", REPLAY="openingDemoRequested";
  static final float EXIT=.42f;
  static boolean autoPlay(boolean seen,boolean replay){return !seen||replay;}
  static int[] demoOptions(int[] saved){
    int[] o=saved.clone();
    IntensityPreset.apply(o,IntensityPreset.HOT);
    o[0]=0;o[3]=0;o[5]=2;o[11]=3;o[14]=0;o[18]=1;
    o[Density.CUSTOM_KEY]=40;o[Density.FAR_KEY]=1;
    o[Presets.MIC]=0;o[GroundShow.MODE]=GroundShow.BOTH;
    o[GroundShow.MASK]=-1;o[GroundShow.PATTERN]=5;
    o[GroundEffects.DENSITY]=2;o[AudioTiming.KEY]=AudioTiming.SYNC;
    o[KEY]=1;o[SAVE]=0;if(o.length>GiantShow.KEY)o[GiantShow.KEY]=0;
    return o;
  }
  static boolean writeFrame(int[] o,float reveal){
    return GiantShow.solo(o)||o[KEY]==0||o[SAVE]==1||reveal>=1;
  }
  static int sampleOffset(long ns){
    return (int)Math.round(ns*(Mix.RATE/1e9));
  }
  static final float FUSE=1.52f, RELEASE=.87f;
  final Show s;
  final Show.Shell first;
  final float burst;
  float aspect,unit,reveal;
  boolean lit,lifted;
  int ticks;
  Opening(Show show){
    s=show;
    first=GroundShow.mode(s.opt)==GroundShow.ONLY?null:s.featured(0);
    burst=FUSE+(first==null?0:first.delay);
    s.audioOffset=-burst;
    if(first!=null){
      first.time=0;
      first.up=true; // the close tracking shot owns the lift sound
      s.shells.add(first);
      s.next=RELEASE;s.maxTrail=36;
      // Build the city before the flash. Its events can then enter in small
      // groups during the reveal instead of all landing on one frame.
      if(s.cityMode)s.city=new CityLayer(s,s.cityRandom);
    }
  }
  // The main district takes a few seconds to climb. Bridge that gap with
  // staggered pairs already in flight when the first flower opens.
  void showcase(){
    for(int i=0;i<7;i++){
      float range=new float[]{420,585,285,490,370,610,310}[i];
      float altitude=new float[]{305,152,480,390,135,285,420}[i];
      for(int side=-1;side<=1;side+=2){
        Show.Shell pair=s.new Shell(0,side*(83+noise(i+90)*72),altitude-s.height,
          s.heading,range,.37f+.26f*noise(i+side+41));
        pair.time=.58f+i*.57f+(side>0?.16f:0);
        pair.up=true;
        s.shells.add(pair);
      }
    }
  }
  // The cinematic camera is independent of the phone pose until the reveal.
  // Coach the actual viewing angle early, so the first flower remains visible.
  // The guide is a preview-only UI, not part of the particles or movie.
  static final float GUIDE_AFTER=4.5f;
  double guideDifference(float[] actual){
    double target=Math.toDegrees(Math.atan2(first.z,Math.hypot(first.x,first.y)));
    double pitch=Math.toDegrees(Math.asin(Math.max(-1,Math.min(1,-actual[8]))));
    return target-pitch;
  }
  boolean aboveView(float[] actual,float fy){
    // Use the actual vertical field of view at the current zoom. A viewer
    // who already sees the main flower does not get another instruction.
    double half=Math.toDegrees(Math.atan(1/Math.max(.001,Math.abs(fy))));
    double depth=-(actual[2]*first.x+actual[5]*first.y+actual[8]*first.z);
    double up=actual[1]*first.x+actual[4]*first.y+actual[7]*first.z;
    return guideDifference(actual)>Math.max(7,half-3)
        && (depth<=0 || fy*up/depth>1);
  }
  String guideText(float now,float[] actual,float fy,boolean dragging){
    if(first==null||!Float.isFinite(now)||now<0)return "";
    if(now>=burst){
      if(now<burst+.24f||now>=burst+GUIDE_AFTER||!aboveView(actual,fy))return "";
      return dragging?"↑ 烟花在上方，向上滑动视角":"↑ 烟花在上方，抬高一点手机";
    }
    double diff=guideDifference(actual);
    if(Math.abs(diff)<=7)return now<FUSE?"保持这个角度，烟花就要升空了":"保持这个角度，等它绽放";
    if(dragging){
      if(diff>0)return now<FUSE?"准备好，向上滑动视角":"跟着火光，向上滑动";
      return "稍微向下滑动，跟住火光";
    }
    if(diff>0)return now<FUSE?"准备好，慢慢抬起手机":"跟着火光，向上看";
    return "稍微压低手机，跟住火光";
  }
  float guideAlpha(float now,float[] actual,float fy,boolean dragging){
    if(guideText(now,actual,fy,dragging).isEmpty())return 0;
    if(now<burst)return Math.min(smooth((now+.04f)/.20f),smooth((burst-now)/.30f));
    return Math.min(smooth((now-burst-.24f)/.22f),smooth((burst+GUIDE_AFTER-now)/.35f));
  }

  static float smooth(float t){
    t=Math.max(0,Math.min(1,t));
    return t*t*(3-2*t);
  }
  static float sin(float x){return (float)Math.sin(x);}
  static float cos(float x){return (float)Math.cos(x);}
  static float noise(int i){
    int x=(i+1)*0x45d9f3b;
    x=(x^(x>>>16))*0x45d9f3b;
    return (x>>>8)/16777216f;
  }
  void cue(float t,int id,float gain,float pan,float rate){
    if(s.volume>0&&s.sound!=null)s.sound.play(t,id,gain*s.volume,pan,rate);
  }
  // Macro pass uses the same soft, additive GL sprites as the show. Sizes
  // are fractions of the short edge; preserve circular sparks in both orientations.
  void light(float x,float y,float size,int rgb,float power){
    float px=x*unit,py=y*unit*aspect;
    if(power<.004f||Math.abs(px)>1+size*unit||Math.abs(py)>1+size*unit*aspect||s.points.remaining()<8)return;
    float k=power/255;
    s.points.put(px).put(py).put(size*unit).put((rgb>>16&255)*k)
      .put((rgb>>8&255)*k).put((rgb&255)*k).put(0).put(0);
  }
  void glow(float x,float y,float strength){
    light(x,y,.93f,0xff5413,.14f*strength);
    light(x,y,.34f,0xff760e,.58f*strength);
    light(x,y,.139f,0xffb028,1.45f*strength);
    light(x,y,.055f,0xfff8df,2*strength);
  }
  float bend(float u){return .19f*sin(2*u)+.053f*sin(4.8f*u);}
  // Out-of-focus lights slide behind the close subject and drop below the
  // frame as the viewpoint climbs. Keep them dim even on a black night.
  void distanceLights(float now){
    float lift=Math.max(0,now-FUSE);
    if(lift>1)return;
    for(int i=0;i<100;i++){
      float depth=.36f+.61f*noise(i+123);
      float x=(noise(i+816)-.5f)*9-depth*(Math.min(now,FUSE)*.62f);
      float y=(noise(i+600)-.41f)*1.6f+sin(1.8f*x)*.26f-8*lift*lift*depth;
      float diameter=(.07f+noise(i+70)*.4f)*depth;
      float intensity=(.026f+.13f*noise(55+i))*depth*(1-lift);
      int color=i%4==0?0x678ac7:i%7==0?0xcd4325:0xffb86c;
      light(x,y,diameter,color,intensity);
      light(x,y,diameter*1.9f,color,intensity*.28f);
    }
  }
  void fuse(float t){
    float u=3.7f*t/FUSE, end=3.7f-u;
    float x=-.27f+.27f*smooth(t/FUSE),y=-.08f+.045f*sin(u*3);
    // Braided fibres rotate around the curved core and darken behind the burn.
    for(int i=-84;i<=210;i++){
      float q=i*.008f;
      if(q>end)break;
      float v=u+q, depth=1/(1+.23f*q);
      float life=q<0?(float)Math.exp(9*q):1;
      for(int j=0;j<9;j++){
        float angle=j*.69813f+v*38, face=cos(angle);
        if(face<-.52f)continue;
        float edge=sin(angle)*(.048f+.004f*noise(i*7+j));
        float a=x+(q-.28f*edge)*depth,b=y+(bend(v)-bend(u)+edge)*depth;
        float warm=(.143f+.52f*(float)Math.exp(-q*4))*(.58f+.42f*face)*(.55f+.45f*noise((int)(v*125)+j*99));
        light(a,b,.034f*depth,q<0?0xff4908:0xd49757,q<0?life*.19f:warm);
      }
    }
    for(int i=0;i<184;i++){
      float seed=noise(i),age=(t+seed*.38f)%.38f;
      float a=noise(i+437)*6.283f,speed=.36f+4.2f*noise(i+94);
      float vz=noise(i+900)-.5f,drag=age/(1+age*(2+vz));
      float vx=cos(a)*speed-1.42f,vy=sin(a)*speed+.83f;
      float fade=(1-age/.38f)*(1-age/.38f);
      for(int j=0;j<4;j++){
        float k=drag-j*.0017f;
        if(k<0)break;
        light(x+vx*k,y+vy*k-3.8f*k*k,(.008f+.023f*seed)*(1+vz*k),
          age<.072f?0xffe395:0xff680d,fade*(1.7f-j*.37f));
      }
    }
    if(s.smokeMode>0)for(int i=0;i<22;i++){
      float age=(t+i*.042f)%.92f;
      float w=x-age*.83f+.1f*sin(i*18+age*4);
      float h=y+age*.86f+.07f*sin(i*33+age*7);
      s.smokePoints.put(w*unit).put(h*unit*aspect).put(unit*(.13f+age*.5f))
        .put(.53f).put(.46f).put(.39f).put(.094f*(1-age)).put(noise(i));
    }
    glow(x,y,1+.18f*sin(t*106)+.12f*sin(t*39));
    light(x+end,y+bend(3.7f)-bend(u),.82f,0xff9545,.65f*smooth((t-1.36f)/.16f));
  }
  void ascent(float t){
    float q=t-first.delay,u=t/first.delay;
    float sx=first.launchX(q),sy=first.launchY(q),sz=first.launchZ(q);
    float h=(sz-first.groundZ)/Math.max(1,first.z-first.groundZ);
    float pull=smooth((u-.61f)/.39f);
    float x=(.082f*sin(6*h)+.013f*sin(13*t))*(1-pull);
    float y=(-.08f+.39f*smooth(t/.43f)-.10f*h)*(1-pull);
    float zoom=(2.1f-1.55f*pull)/(1+.15f*h);
    light(x,y,1.65f,first.ascentTint(0xffb054),1.4f*(float)Math.exp(-t*17));
    // Project the shell's previous world positions relative to its moving head.
    for(int i=0;i<380;i++){
      float age=t-((int)(t*400)-i)*.0025f;
      if(age>t)break;
      float dx=first.launchX(q-age)-sx,dy=first.launchY(q-age)-sy;
      float side=dx*first.basis[0]+dy*first.basis[3];
      float depth=1/(1+age*1.7f);
      float a=x+side*.018f*zoom*depth;
      float b=y+(first.launchZ(q-age)-sz)*.016f*zoom*depth;
      float fade=(1-age)*(1-age);
      float seed=noise((int)(t*400)-i+47),v=age*(.13f+seed*.54f);
      float w=a+sin(32*(t-age))*age*.034f;
      if(i%9==0)light(w,b,.12f+v*.9f,first.ascentTint(0xff6221),.065f*fade);
      light(w,b,.025f+seed*.022f,first.ascentTint(0xff8124),fade*(.12f+.36f*seed));
      float phase=(float)Math.floor((t-age)*180)*2.39996f;
      light(a+v*cos(phase),b+v*sin(phase),.011f+.023f*seed,first.ascentTint(seed>.6f?0xffde8c:0xff671b),fade*seed*1.38f);
      if(s.smokeMode>0&&i%15==0&&s.smokePoints.remaining()>=8){
        s.smokePoints.put(w*unit).put(b*unit*aspect).put(unit*(.16f+age*.5f))
          .put(.55f).put(.43f).put(.34f).put(.11f*fade).put(seed);
      }
    }
    float strength=(1+.11f*sin(t*83))*(1-.62f*pull);
    if(s.ascentColorMode==Show.ASCENT_ORIGINAL)glow(x,y,strength);
    else{
      light(x,y,.93f,first.ascentColor,.14f*strength);
      light(x,y,.34f,first.ascentColor,.58f*strength);
      light(x,y,.139f,first.ascentColor,1.45f*strength);
      light(x,y,.055f,0xfff8df,2*strength);
    }
  }
  float[] follow(float[] pose,float blend){
    double yaw=ViewControl.heading(pose),a=Math.atan2(first.x,first.y);
    if(Math.hypot(first.x,first.y)<.01)a=s.heading;
    double p=Math.atan2(first.z,Math.hypot(first.x,first.y));
    double target=Math.asin(Math.max(-1,Math.min(1,-pose[8])));
    double turn=Math.atan2(Math.sin(yaw-a),Math.cos(yaw-a));
    float[] m=Show.upright(a+turn*blend,p+(target-p)*blend);
    double roll=Math.atan2(pose[6],pose[7])*blend;
    float c=(float)Math.cos(roll),v=(float)Math.sin(roll);
    for(int i=0;i<9;i+=3){
      float r=m[i],up=m[i+1];
      m[i]=c*r+v*up;m[i+1]=c*up-v*r;
    }
    return m;
  }
  int frame(float now,float[] pose,float fx,float fy,HorizonMask mask){
    float t=now-burst;
    aspect=Math.abs(fy/fx);unit=Math.min(1,1/aspect);
    // No separately recorded fuse or whistle: leave these silent in field mode.
    if(Mix.field(s.opt)){
      lit=true;
      if(now>=FUSE&&!lifted){
        lifted=true;
        if(first!=null)cue(now,FieldAudio.POP,.68f,0,1);
      }
      ticks=99;
    }
    if(!lit){
      lit=true;
      cue(now,18,.49f,-.19f,.82f);
      cue(now,19,.28f,-.1f,1.14f);
      cue(now+1.235f,21,.19f,0,1.13f);
    }
    if(now>=FUSE&&!lifted){
      lifted=true;
      if(first!=null){
        cue(now,12,.84f,0,.93f);
        cue(now,first.audioProfile.lift,.67f,0,first.audioProfile.liftRate);
        cue(now+.14f,20,.27f,0,1.04f);
      }else cue(now,21,.36f,0,1);
    }
    if(t<0){
      s.horizon=null;s.points.clear();s.smokePoints.clear();
      distanceLights(now);
      if(now<FUSE)fuse(now);
      else{
        float flight=now-FUSE;
        if(flight>=.51f+ticks*.91f){
          cue(now,18,.21f*(1-flight/first.delay),.09f*sin(flight*5),.88f+.07f*ticks);
          ticks=(int)((flight-.51f)/.91f)+1;
        }
        ascent(flight);
      }
      return s.finishFrame();
    }
    reveal=smooth(t/(first==null?.36f:RELEASE));
    if(first!=null&&t<RELEASE){
      float[] tracked=follow(pose,reveal);
      float lens=1+(1-reveal)*(Math.min(6f,first.distance/first.radius*1.8f)/Math.max(Math.abs(fx),fy)-1);
      s.horizon=null;
      int count=s.frame(t,tracked,fx*lens,fy*lens);
      if(t<.32f&&count<70000){
        s.points.limit(s.points.capacity()).position(count*8);
        light(0,0,2.9f,0xffe4b5,.85f*(float)Math.exp(-16*t));
        count=s.points.position()/8;
        s.points.flip();
      }
      return count;
    }
    s.horizon=mask;
    return s.frame(t,pose,fx,fy);
  }
}
