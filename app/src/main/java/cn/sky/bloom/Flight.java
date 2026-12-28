package cn.sky.bloom;

/** Render-thread simulation. Coordinates are metres relative to the moving eye. */
final class Flight {
  static final int MANUAL=0, WEAVE=1, ORBIT=2, DIVE=3, BAY=4;
  final Show show;
  int mode=BAY;
  float east,north,pitch;
  float time,phase,yaw,altitude=28,forward,side,turn,climb,bank,next;
  int wave;

  Flight(int[] options){
    show=new Show(options,Show.upright(0,0),null);
    show.flight=true;
  }

  void select(int route){
    mode=route;
    phase=0;
  }

  static float clamp(float v,float limit){return Math.max(-limit,Math.min(limit,v));}

  static float ramp(float t,float a,float b){
    float u=Math.max(0,Math.min(1,(t-a)/(b-a)));
    return u*u*(3-2*u);
  }

  void step(float dt,float steering,float lift,float strafe,float thrust){
    phase+=dt;
    time+=dt;
    float look=0;
    if(mode==BAY){
      // Smooth transitions between the water run, climbing turn, lateral pass and dive.
      float t=phase%28;
      float rise=ramp(t,1,6),pass=ramp(t,6,9),dive=ramp(t,11,16);
      float pull=ramp(t,16,22),home=ramp(t,22,27);
      float target=28+235*rise-224*dive+323*pull-334*home;
      lift=clamp((target-altitude)/29,1);
      strafe=.96f*(pass-ramp(t,10,13));
      steering=.27f*(rise-pass)-.36f*(pass-dive)+.31f*(pull-home);
      thrust=1-.64f*(pass-dive)-.82f*(ramp(t,19,21)-ramp(t,22,24));
      look=-.77f*(ramp(t,19,21)-ramp(t,22,25));
    }else if(mode!=MANUAL){
      float wave=(float)Math.sin(phase*.85);
      steering=mode==ORBIT?.38f:mode==WEAVE?.49f*wave:.16f*wave;
      thrust=mode==ORBIT?.7f:1;
      strafe=0;
      float target=250+(mode==DIVE?115:32)*(float)Math.sin(phase*(mode==DIVE?.52:.65));
      lift=clamp((target-altitude)/62,1);
    }
    float ease=1-(float)Math.exp(-6*dt);
    forward+=(thrust*88-forward)*ease;
    side+=(strafe*58-side)*ease;
    turn+=(steering*1.65f-turn)*ease;
    climb+=(lift*65-climb)*ease;
    bank+=((-turn*.24f-side*.004f)-bank)*ease;
    yaw+=turn*dt;
    float dz=Math.max(20,Math.min(430,altitude+climb*dt))-altitude;
    altitude+=dz;
    pitch+=((climb*.007f+look)-pitch)*ease;
    float sin=(float)Math.sin(yaw),cos=(float)Math.cos(yaw);
    float dx=(forward*sin+side*cos)*dt,dy=(forward*cos-side*sin)*dt;
    east+=dx;north+=dy;
    for(int i=show.shells.size()-1;i>=0;i--){
      Show.Shell h=show.shells.get(i);
      if(time-h.time>5.8f){show.shells.remove(i);continue;}
      h.x-=dx;h.y-=dy;h.z-=dz;h.groundZ-=dz;
    }
    if(time>=next){
      // Alternate a nearby burst on the projected path with distant skyline lights.
      float lead=1.45f;
      double bearing=yaw+turn*lead*.5;
      spawn(bearing,Math.max(105,forward*lead),climb*lead+12+look*110,.76f,.24f);
      spawn(yaw+(wave%2==0?.52:-.52),275+show.rand()*135,show.rand()*140-50,1,.66f);
      if(wave++==0)spawn(yaw-.22,190,30,1,-.85f);
      next=time+1.06f;
    }
  }

  void spawn(double bearing,float range,float z,float scale,float delay){
    Show.Shell h=show.new Shell(time,0,0,bearing,range,scale);
    h.time=time+delay;
    h.up=true; // Fly among aerial bursts, with no ground launch sequence.
    h.z=Math.max(55-altitude,z);
    h.groundZ=-altitude;
    show.shells.add(h);
  }

  int render(float aspect){
    float[] pose=Show.upright(yaw,pitch);
    float c=(float)Math.cos(bank),s=(float)Math.sin(bank);
    for(int i=0;i<9;i+=3){
      float right=pose[i],up=pose[i+1];
      pose[i]=right*c+up*s;
      pose[i+1]=up*c-right*s;
    }
    show.m=pose;
    show.flightAltitude=altitude;
    float speed=(float)Math.sqrt(forward*forward+side*side+climb*climb);
    show.fx=(1.48f-.0034f*speed)/Math.max(1,aspect);
    show.fy=show.fx*aspect;
    show.points.clear();
    show.smokePoints.clear();
    show.maxTrail=show.quality==Quality.LOW?5:12;
    for(int i=show.shells.size()-1;i>=0;i--){
      Show.Shell h=show.shells.get(i);
      if(time<h.time)continue;
      h.distance=Math.max(1,(float)Math.sqrt(h.x*h.x+h.y*h.y+h.z*h.z));
      h.draw(time);
    }
    return show.finishFrame();
  }
}
