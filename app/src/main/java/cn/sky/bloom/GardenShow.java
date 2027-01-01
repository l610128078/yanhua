package cn.sky.bloom;

import java.util.ArrayList;
import static cn.sky.bloom.NewYear.rnd;
import static cn.sky.bloom.NewYear.sat;
import static cn.sky.bloom.NewYear.sin;
import static cn.sky.bloom.NewYear.cos;
import static cn.sky.bloom.GardenAtmosphere.hotColor;

/**
 * A 16.83 second world-anchored display. Everything, including the smoke
 * release position, is sampled from absolute scene time. No frame integration.
 * The 22 s rainbow show and the five standalone previews are independent.
 */
final class GardenShow {
  static final int PEARL=0xfff5d6, ICE=0xaedaff, LEAF=0xb3f859, GOLD=0xffcc45,
      AMBER=0xff883a, CORAL=0xff5343, ROSE=0xff548f, IRIS=0xae76fa, BLUE=0x638dff,
      MINT=0x76e6c6, SILVER=0xe6f4ff;
  static final int[] COLORS={CORAL,AMBER,GOLD,IRIS,ROSE,BLUE,CORAL,MINT,GOLD,ROSE};
  // Maximum time of the last emission plus its fade, including loop carry.
  static final float SMOKE_LIFE=6.09f, PLUME_END=8.6f, SPARK_END=3.17f;
  final NewYear h;
  final GardenAtmosphere air;
  final float wind;
  final int quality;
  final ArrayList<Bouquet> flowers=new ArrayList<>();
  final Ray ray=new Ray();

  // One row is a short volley. Horizontal bearings are intentionally
  // asymmetric. Adjacent launches share a beat but never a single apex.
  void volley(float time,int palette,float spread,float... bearings){
    for(int i=0;i<bearings.length;i++){
      int id=4711+flowers.size()*1009;
      float x=bearings[i], side=x<0?-1:1;
      float depth=.31f*(rnd(id)-.5f)-.10f*Math.abs(x);
      boolean edge=Math.abs(x)>.69f;
      boolean white=(edge&&rnd(id+3)<(time>13?.68f:.30f))||i==palette%5&&rnd(id+1)>.69f;
      int color=white?(rnd(id+11)<.5f?PEARL:SILVER):COLORS[(palette+i*3)%COLORS.length];
      float y=-.50f+.52f*rnd(id+2)+depth*.38f;
      if(i==0)y+=.11f;
      float size=spread*(.80f+.38f*rnd(id+6))*(edge?1.16f:1);
      float sign=rnd(id+7)<(edge?.28f:.13f)?-side:side;
      flowers.add(new Bouquet(id,time+.056f*i+rnd(id+8)*.12f,x,y,depth,
          sign*size*(.18f+.16f*rnd(id+12)),size*(.15f+.22f*rnd(id+13)),color,white));
    }
  }

  // A second, deeper row opens over the gaps between the near volleys.
  // A lower ascent brings the ember phase into the bottom of the frame.
  void spill(float at,float x,float y,float vx,int color){
    int id=4711+flowers.size()*1009;
    flowers.add(new Bouquet(id,at,x,y,.03f+.17f*rnd(id),vx,.11f+.12f*rnd(id+1),color,
        color==PEARL||color==SILVER));
  }

  GardenShow(NewYear host){
    h=host;air=h.garden;wind=h.s.wind/h.unit;quality=h.s.quality;
    volley(.76f,0,.69f,-.15f,.32f,-.72f,.77f);
    volley(1.13f,1,.75f,.47f,-.48f,.04f,-.87f,.92f);
    volley(1.86f,5,.94f,-.75f,.65f,.87f,-.28f,.16f);
    volley(2.56f,3,.92f,.23f,-.54f,.44f,-.95f,.77f);
    volley(2.94f,6,.92f,-.35f,.07f,-.72f,.88f);
    volley(3.68f,1,.92f,.37f,-.11f,-.62f,.76f,-.93f);
    volley(4.48f,0,1.03f,-.82f,.90f,-.49f,.57f,.18f,-.06f);
    volley(5.17f,3,.93f,.57f,-.71f,.87f,-.28f,.03f);
    volley(5.75f,6,.87f,-.39f,.14f,-.94f,.79f);
    volley(6.48f,7,.93f,.22f,-.69f,.52f,-.14f,.94f);
    volley(7.26f,4,.95f,-.56f,.67f,-.88f,.35f,-.07f);
    volley(8.28f,2,.96f,.09f,-.43f,.83f,-.71f);
    volley(8.88f,3,.98f,-.24f,.41f,-.94f,.90f,.62f);
    volley(9.57f,0,.91f,.29f,-.58f,.83f,-.11f);
    volley(10.35f,5,.87f,-.33f,.10f,.71f,-.88f,.46f);
    volley(11.20f,2,1.09f,.89f,-.85f,.20f,-.47f,.52f);
    volley(11.81f,6,.81f,-.05f,.34f,-.72f,.85f);
    volley(12.63f,4,.91f,.26f,-.15f,.72f,-.57f,-.93f);
    volley(13.48f,0,1.02f,-.67f,.81f,-.32f,.49f,.06f);
    volley(14.11f,8,.94f,.57f,-.51f,-.92f,.88f);
    volley(14.83f,6,.96f,-.09f,.27f,-.62f,.76f,-.83f);
    volley(15.37f,2,1.01f,-.45f,.63f,-.77f,.93f,.42f);
    volley(15.94f,5,.91f,.72f,-.66f,.86f,-.95f);
    volley(16.29f,1,.82f,-.84f,.49f,-.35f,.90f);
    spill(.57f,.07f,-.20f,.12f,GOLD);
    spill(.91f,-.63f,-.31f,-.16f,AMBER);
    spill(1.36f,.39f,-.24f,.09f,CORAL);
    spill(1.61f,-.16f,-.09f,-.12f,LEAF);
    spill(2.12f,.01f,-.34f,-.13f,AMBER);
    spill(2.53f,-.61f,-.07f,-.17f,CORAL);
    spill(2.89f,.42f,.02f,.18f,MINT);
    spill(3.13f,-.26f,-.25f,.12f,GOLD);
    spill(3.49f,.18f,-.36f,-.08f,CORAL);
    spill(3.86f,.63f,-.21f,.21f,SILVER);
    spill(4.10f,.01f,-.02f,-.11f,AMBER);
    spill(4.41f,-.39f,.10f,-.17f,PEARL);
    spill(4.63f,.36f,.02f,.12f,CORAL);
    spill(4.99f,-.12f,-.19f,-.10f,GOLD);
    spill(5.19f,-.60f,-.18f,-.15f,CORAL);
    spill(5.37f,.15f,-.20f,-.07f,GOLD);
    spill(5.59f,.81f,-.09f,.26f,PEARL);
    spill(5.72f,.02f,-.34f,-.11f,ROSE);
    spill(5.94f,-.56f,.17f,-.19f,SILVER);
    spill(6.10f,.09f,-.07f,.11f,BLUE);
    spill(6.44f,-.20f,-.12f,-.09f,AMBER);
    spill(6.79f,.42f,-.15f,.17f,ROSE);
    spill(7.14f,-.45f,-.22f,-.12f,GOLD);
    spill(7.31f,.22f,-.09f,-.16f,CORAL);
    spill(7.83f,-.24f,.04f,.15f,IRIS);
    spill(8.28f,.46f,-.25f,.28f,SILVER);
    spill(8.61f,.18f,-.05f,-.11f,AMBER);
    spill(8.89f,-.49f,.08f,-.21f,PEARL);
    spill(9.03f,-.11f,-.21f,-.11f,CORAL);
    spill(9.24f,.27f,-.18f,-.07f,CORAL);
    spill(9.45f,.01f,-.28f,.11f,GOLD);
    spill(9.72f,.57f,-.24f,.25f,SILVER);
    spill(9.89f,-.22f,.05f,-.11f,AMBER);
    spill(10.29f,.15f,.02f,.13f,IRIS);
    spill(10.65f,-.15f,-.20f,.10f,GOLD);
    spill(10.97f,-.62f,-.07f,-.21f,CORAL);
    spill(11.33f,.54f,.01f,.12f,ROSE);
    spill(11.53f,-.13f,.13f,-.07f,BLUE);
    spill(11.97f,.23f,-.26f,.14f,CORAL);
    spill(12.32f,-.31f,-.04f,-.19f,PEARL);
    spill(12.73f,.07f,-.25f,-.08f,AMBER);
    spill(13.17f,-.37f,.09f,.14f,CORAL);
    spill(13.41f,.18f,-.22f,-.13f,GOLD);
    spill(13.76f,-.13f,.02f,-.10f,BLUE);
    spill(14.14f,-.39f,.03f,-.20f,CORAL);
    spill(14.36f,.21f,-.15f,.14f,PEARL);
    spill(14.48f,-.15f,.16f,.05f,ROSE);
    spill(14.57f,.01f,-.23f,-.13f,AMBER);
    spill(14.98f,.53f,-.08f,.15f,LEAF);
    spill(15.17f,-.39f,-.10f,-.08f,CORAL);
    spill(15.34f,-.10f,.04f,.07f,CORAL);
    spill(15.42f,.11f,-.18f,-.04f,GOLD);
    spill(15.59f,.25f,-.04f,.19f,SILVER);
    spill(15.87f,-.24f,-.28f,-.19f,GOLD);
    spill(16.03f,.41f,-.33f,-.14f,CORAL);
    spill(16.27f,.13f,-.19f,-.08f,PEARL);
    spill(16.43f,-.43f,-.20f,-.12f,BLUE);
    spill(4.83f,.33f,-.24f,.16f,CORAL);
    spill(5.27f,-.23f,-.35f,-.13f,AMBER);
    spill(5.85f,.59f,-.26f,.21f,GOLD);
    spill(8.48f,.34f,-.08f,-.17f,AMBER);
    spill(9.07f,-.52f,-.33f,-.10f,ROSE);
    spill(14.77f,-.13f,-.32f,.12f,GOLD);
    spill(15.10f,-.32f,-.22f,-.13f,AMBER);
    spill(15.33f,.63f,-.35f,.16f,PEARL);
    spill(15.71f,.19f,-.38f,-.06f,AMBER);
    spill(3.65f,.32f,-.27f,.27f,GOLD);
    spill(5.68f,-.17f,-.36f,.15f,CORAL);
    spill(5.74f,.70f,-.44f,.23f,PEARL);
    spill(8.77f,-.02f,-.39f,-.07f,AMBER);
    spill(9.21f,.56f,-.38f,.14f,GOLD);
    spill(13.16f,-.23f,-.47f,-.09f,CORAL);
    spill(14.76f,.37f,-.31f,.13f,GOLD);
    spill(15.24f,-.52f,-.24f,-.17f,SILVER);
    spill(15.67f,.08f,-.04f,.10f,AMBER);
    spill(16.11f,-.15f,-.34f,.16f,ROSE);
  }

  static final class Bouquet {
    final int id,color;
    final float at,x,y,z,vx,vy;
    final boolean white;
    Bouquet(int id,float at,float x,float y,float z,float vx,float vy,int color,boolean white){
      this.id=id;this.at=at;this.x=x;this.y=y;this.z=z;
      this.vx=vx;this.vy=vy;this.color=color;this.white=white;
    }
  }

  // Integrate constant gravity and linear drag analytically. Stable sample
  // IDs let a falling star and the smoke it left behind share the same arc.
  static final class Ray {
    float vx,vy,drag,g,depth,life,bend,phase;
    void init(Bouquet b,int i){
      int seed=b.id+i*53;
      float r=rnd(seed+11),u=rnd(seed+12),j=rnd(seed+13);
      float variation=.62f+.71f*r;
      vx=b.vx*variation+.125f*(u-.5f);
      vy=b.vy*(.56f+.82f*u)+.11f*(r-.5f);
      drag=.39f+.43f*j;
      g=.30f+.17f*rnd(seed+14);
      depth=b.z+.064f*(rnd(seed+15)-.5f);
      life=1.61f+1.02f*rnd(seed+16)+(b.white?.18f:0);
      phase=rnd(seed+17)*6.28f;
      bend=.0033f+.005f*j;
    }
    float run(float t){return (1-(float)Math.exp(-drag*t))/drag;}
    float x(Bouquet b,float t,float travel,float wind){
      return b.x+vx*travel+wind*(t-travel)+bend*t*sin(phase+5*t);
    }
    float y(Bouquet b,float t,float travel){
      return b.y+vy*travel-g*(t-travel)/drag+bend*t*cos(phase+3*t);
    }
  }

  void glow(float x,float y,float z,int color,float size,float power){
    if(power<.015f)return;
    h.star(x,y,z,size*12,color,power*.115f);
    h.star(x,y,z,size*5.8f,color,power*.165f);
    h.star(x,y,z,size*2.8f,color,power*.30f);
    h.star(x,y,z,size,hotColor(color,.74f),power*1.69f);
  }

  // A tiny puff, a directional wisp or a diffuse veil deposited in air.
  // The axis is frozen on release. Only wind and weak buoyancy persist.
  void residue(int seed,float x,float y,float depth,float age,float life,
               float dx,float dy,float radius,int color,float strength,int shape){
    if(h.s.smokeMode==0||age<0||age>=life)return;
    float a=age/life, j=rnd(seed),u=rnd(seed+4);
    float opacity=strength*sat(age*8)*sat((life-age)*.79f)*(1-.43f*a)
        *(h.s.smokeMode==2?1f:.53f);
    if(opacity<.008f)return;
    float grow=1+(shape==1?.50f:1.37f)*a;
    float px=x+GardenAtmosphere.retainedSmoke(age,dx*.17f,wind)+.031f*a*sin(seed);
    float py=y+GardenAtmosphere.retainedSmoke(age,dy*.17f,shape==0?.011f:-.004f)+.030f*a*cos(seed*.9f);
    float d=420+depth*h.unit,mirror=h.s.opt[10]==1?-1:1;
    float xx=px*h.unit*mirror,yy=py*h.unit;
    float[] b=h.b;
    float wx=-d*b[2]+xx*b[0]+yy*b[1],wy=-d*b[5]+xx*b[3]+yy*b[4],wz=-d*b[8]+yy*b[7];
    float code=h.s.gardenSmokeSeed(shape,j*6,wx,wy,wz,dx*mirror*b[0]+dy*b[1],dx*mirror*b[3]+dy*b[4],dy*b[7]);
    int tint=air.shade(color,px,py,depth,.60f+.48f*u);
    h.s.cloud(wx,wy,wz,h.unit*radius*grow,tint,opacity,code);
  }

  void deposit(Bouquet b,float age){
    if(h.s.smokeMode==0||age<0||age>PLUME_END)return;
    int step=quality==Quality.LOW?3:quality==Quality.HIGH?1:2;
    // Follow three real filaments; stagger the emission phases so the
    // remaining trails do not resolve into equally spaced rows of dots.
    for(int strand=0;strand<3;strand++){
      int i=2+strand*9;
      ray.init(b,i);
      for(int k=0;k<18;k+=step){
        int key=b.id+strand*313+k*719;
        float t=(k+.6f*rnd(key))*.137f;
        if(t>=ray.life||t>age)break;
        float elapsed=age-t;
        if(elapsed>=SMOKE_LIFE)continue;
        float travel=ray.run(t),vx=ray.vx*(1-travel*ray.drag)+wind*travel*ray.drag;
        float vy=ray.vy*(1-travel*ray.drag)-ray.g*travel;
        float kind=rnd(key+5);
        int shape=kind<.38f?0:kind<.72f?2:1;
        float y=ray.y(b,t,travel);
        float low=sat((-.10f-y)/.53f);
        float r=(.071f+.079f*rnd(key+2))*(.94f+.42f*low);
        float amount=(.68f+.49f*low)*(quality==Quality.HIGH?.72f:1f);
        residue(key,ray.x(b,t,travel,wind),y,ray.depth,elapsed,
            3.85f+(SMOKE_LIFE-3.85f)*rnd(key+3),vx,vy,r*(shape==0?.80f:1.10f),b.color,
            (shape==1?.50f:shape==2?.58f:.54f)*amount,shape);
      }
    }
  }

  void bouquet(Bouquet b,float age,boolean lighting){
    if(age<0||age>PLUME_END)return;
    if(lighting){
      if(age<=0||age>=2.5f)return;
      air.light(b.x,b.y,b.z,age,.23f,b.color,1.7f);
      ray.init(b,11);
      float d=ray.run(age);
      air.glow(ray.x(b,age,d,wind),ray.y(b,age,d),b.z,age,2.5f,.28f,b.color,1.13f-.24f*age);
      return;
    }
    deposit(b,age);
    if(age>SPARK_END)return;
    if(b.id%2==0)h.cue(b.at,b.x,.26f,FieldAudio.ROLL);
    float pulse=(float)Math.exp(-age*6);
    glow(b.x,b.y,b.z,b.color,9,pulse);
    int count=quality==Quality.LOW?28:quality==Quality.HIGH?71:49;
    int steps=quality==Quality.LOW?7:quality==Quality.HIGH?14:11;
    for(int i=0;i<count;i++){
      ray.init(b,i);
      if(age>ray.life+.34f)continue;
      int key=b.id+i*53;
      float power=(.24f+.63f*rnd(key+7))*(b.white?1.45f:1f);
      float span=.70f+.85f*rnd(key+19);
      float start=Math.max(0,age-span),end=Math.min(ray.life,age);
      // Fixed emission times keep cinders in place from one frame to the next.
      float interval=span/steps;
      float travel=ray.run(start);
      float sx=ray.x(b,start,travel,wind),sy=ray.y(b,start,travel);
      int color=hotColor(b.color,.12f*rnd(key+22));
      float fade=sat((ray.life+.34f-age)*2.1f);
      int first=1+(int)(start/interval),last=(int)Math.ceil(end/interval);
      for(int k=first;k<=last;k++){
        float t=Math.min(end,k*interval),d=ray.run(t);
        float x=ray.x(b,t,d,wind),y=ray.y(b,t,d);
        float heat=1-(age-t)/span;
        float grain=.48f+.41f*sin(t*37+ray.phase);
        float level=heat*grain*fade*power;
        if(level>.018f)h.gardenSegment(sx,sy,x,y,ray.depth,.92f,color,level);
        if(k%2==1&&t<end){
          // Residual grains separate from the continuous thread as it cools.
          float q=(age-t)*.057f, spark=rnd(key+389*k);
          h.star(x+q*(spark-.5f),y-q*spark,ray.depth,1.56f+spark*.95f,
              hotColor(color,.51f),power*fade*heat*(.86f+.78f*sin(t*46+key))*sat((age-t)*14));
        }
        sx=x;sy=y;
      }
      if(age<ray.life){
        h.star(sx,sy,ray.depth,i%6==1?2.6f:1.4f,hotColor(color,.56f),fade*power);
        if(i%9==1){
          h.star(sx,sy,ray.depth,8,color,.16f*fade*power);
          h.star(sx,sy,ray.depth,45,color,.086f*fade*power);
          if(i==1)h.star(sx,sy,ray.depth,108,color,.105f*fade*power);
        }
      }
    }
  }

  // Individual incandescent comets rise through the old smoke. A head
  // follows the leading spark, and the brief terminal flash lights the plume.
  void comet(float now,boolean lighting,int id,float at,float x,float y,float dx,float dy,int color){
    float t=now-at;
    if(t<0||t>5.3f)return;
    float life=.65f+.42f*rnd(id),u=Math.min(1,t/life);
    float depth=.22f*rnd(id+1)-.17f;
    float a=u*(1.30f-.30f*u),px=x+dx*a,py=y+dy*a;
    float tail=t-life;
    if(lighting){
      air.glow(px,py,depth,t,life+.39f,.32f,color,1.8f);
      air.light(px,py,depth,tail,.40f,color,3.45f);
      return;
    }
    int n=h.s.smokeMode==0?0:quality==Quality.LOW?14:quality==Quality.HIGH?31:23;
    for(int i=0;i<n;i++){
      int key=id+i*153;
      float v=(i+rnd(key)*.82f)/n;
      if(u<v)break;
      float f=v*(1.30f-.30f*v);
      int shade=i%4==0?0xd2c9af:hotColor(color,.40f);
      residue(key,x+dx*f+.017f*sin(key),y+dy*f+.014f*cos(key),depth+.04f,t-v*life,
          3f+rnd(key+1)*1.2f,dx*.17f,dy*.17f,.047f+.073f*rnd(key+3),shade,.56f,i%3==1?2:0);
    }
    if(tail>1.5f)return;
    h.cue(at,x,.19f,FieldAudio.LIFT);
    h.cue(at+life,px,.33f,FieldAudio.BOOM);
    float core=sat(u*6)*sat(1-tail*3.6f);
    if(core>0){
      glow(px,py,depth,color,9+5*u,core*(1.17f+.22f*sin(t*34)));
      int sparks=quality==Quality.LOW?12:25;
      for(int i=0;i<sparks;i++){
        float f=rnd(id+i*75),r=rnd(id+13+i*123);
        float vx=dx+(.5f-r)*.23f,vy=dy+(.5f-f)*.16f;
        float q=Math.min(a,.06f+.29f*f);
        h.gardenSegment(px-q*vx,py-q*vy,px+(.5f-r)*.024f,py+(.5f-f)*.026f,
            depth,1.12f,hotColor(color,r*.72f),core*(.38f+.52f*r));
        if(i%2==0){
          float a1=px-q*vx,a2=py-q*vy;
          h.star(a1,a2,depth,2.6f,color,core*(.8f+.79f*sin(id+i+t*27)));
          h.star(a1,a2,depth,14,color,core*.123f);
        }
      }
    }
    if(tail<0)return;
    glow(px,py,depth,color,15,1.94f*(float)Math.exp(-tail*5.1f));
    int dust=quality==Quality.LOW?32:76;
    for(int i=0;i<dust;i++){
      float angle=i*2.399963f+id, speed=.054f+.164f*rnd(id+113*i);
      float extent=speed*NewYear.ease(tail);
      float gain=sat(1-tail*(.66f+.63f*rnd(id+i)))*(.77f+.70f*sin(tail*27+i));
      float tx=px+cos(angle)*extent,ty=py+sin(angle)*extent-.147f*tail*tail;
      h.star(tx,ty,depth,2.75f,hotColor(color,.56f),gain);
      if(i%3==0)h.star(tx,ty,depth,9,color,gain*.17f);
    }
  }

  // Open radial fans with bright moving tips, asymmetrical elevations and
  // faint crooked ash after the blue tips cool. No periodic row of crowns.
  void crown(float now,boolean lighting,int id,float at,float x,float y,float radius,int color){
    float age=now-at;
    if(age<0||age>3.90f)return;
    float z=.13f;
    if(lighting){
      air.light(x,y,z,age,radius,color,2f);
      air.glow(x,y,z,age,2.9f,radius*1.3f,color,.66f);
      return;
    }
    h.cue(at,x,.48f,FieldAudio.BOOM);
    glow(x,y,z,color,10,1.25f*(float)Math.exp(-age*5.5f));
    int count=quality==Quality.LOW?12:quality==Quality.HIGH?22:18;
    int steps=quality==Quality.LOW?16:quality==Quality.HIGH?36:28;
    float tilt=(rnd(id+6)-.5f)*.64f;
    float opening=id==2800?5.87f:3.15f+1.12f*rnd(id+4);
    for(int i=0;i<count;i++){
      int key=id*47+i*99;
      float a=tilt+((i+.82f*rnd(key))/count-.5f)*opening;
      float speed=radius*(.54f+.60f*rnd(key+3));
      float vx=sin(a)*speed,vy=cos(a)*speed;
      float life=1.47f+1.22f*rnd(key+14),t=Math.min(age,life);
      float fade=sat((life+1.19f-age)*.92f),sx=x,sy=y;
      float tip=sat((life-age)*3);
      float bend=.0027f+.004f*rnd(key+6);
      float phase=key%91;
      float reach=1-(float)Math.exp(-t*1.63f);
      int last=(int)Math.ceil(steps*reach);
      for(int j=1;j<=last;j++){
        float f=Math.min(reach,(float)j/steps);
        float dt=-(float)Math.log(1-f)/1.63f;
        float px=x+vx*f+wind*dt+f*bend*sin(phase+f*24)+f*.003f*sin(phase+f*52);
        float py=y+vy*f-.026f*dt*dt+f*bend*cos(phase+f*22)+f*.003f*sin(phase+f*51);
        float power=(.30f+.44f*tip)*fade*(.46f+.50f*rnd(key+j));
        h.gardenSegment(sx,sy,px,py,z,.98f,color,power);
        if(j%2==0 && j<last){
          float flicker=.6f+.51f*sin(23*age+key+j*5);
          h.star(px,py,z,1.8f,ICE,power*flicker*1.73f*sat((age-dt)*18));
        }
        sx=px;sy=py;
      }
      if(tip>0){
        h.star(sx,sy,z,3.05f+1.8f*rnd(key+8),0xf5fbff,2.2f*tip);
        h.star(sx,sy,z,13,color,.52f*tip);
        h.star(sx,sy,z,38,color,.099f*tip);
      }
      if(h.s.smokeMode==0)continue;
      float emit=.34f+rnd(key+10)*.68f;
      float f=1-(float)Math.exp(-emit*1.63f);
      residue(key,x+vx*f+wind*emit,y+vy*f-.026f*emit*emit,z,age-emit,2.5f,
          vx,vy,.075f,color,.36f,1);
    }
  }

  void draw(float t,boolean light){
    for(int i=0;i<flowers.size();i++){
      Bouquet b=flowers.get(i);
      bouquet(b,t-b.at,light);
    }
    // (time, origin, displacement, light color) in the original view basis.
    comet(t,light,3101,.05f,-.32f,-.45f,-.07f,.59f,GOLD);
    comet(t,light,3102,.40f,.21f,-.39f,.27f,.37f,AMBER);
    comet(t,light,3103,.62f,-.67f,-.42f,-.32f,.38f,AMBER);
    comet(t,light,3104,.78f,.74f,-.43f,.21f,.28f,GOLD);
    comet(t,light,3105,1.04f,-.30f,-.17f,-.08f,.45f,PEARL);
    comet(t,light,3106,1.41f,.51f,-.40f,.15f,.44f,PEARL);
    comet(t,light,3107,2.14f,-.20f,-.33f,-.08f,.46f,AMBER);
    comet(t,light,3108,2.87f,.37f,-.24f,.25f,.36f,PEARL);
    comet(t,light,3109,3.41f,-.53f,-.29f,-.31f,.41f,CORAL);
    comet(t,light,3110,3.73f,.03f,-.50f,.13f,.42f,AMBER);
    comet(t,light,3111,4.32f,-.14f,-.22f,-.16f,.46f,PEARL);
    comet(t,light,3112,4.95f,.24f,-.27f,.06f,.40f,PEARL);
    comet(t,light,3113,5.18f,-.67f,-.39f,-.33f,.49f,PEARL);
    comet(t,light,3114,5.84f,.38f,-.47f,.10f,.58f,CORAL);
    comet(t,light,3115,6.02f,-.04f,-.51f,-.10f,.52f,AMBER);
    comet(t,light,3116,6.59f,-.38f,-.26f,-.16f,.59f,PEARL);
    comet(t,light,3117,6.72f,.58f,-.38f,.32f,.35f,PEARL);
    comet(t,light,3118,7.34f,.11f,-.25f,.23f,.44f,PEARL);
    comet(t,light,3119,7.67f,-.20f,-.39f,-.09f,.51f,GOLD);
    comet(t,light,3120,8.32f,-.71f,-.34f,-.27f,.49f,PEARL);
    comet(t,light,3121,8.83f,.33f,-.45f,.08f,.59f,CORAL);
    comet(t,light,3122,9.02f,-.15f,-.33f,-.05f,.47f,PEARL);
    comet(t,light,3123,9.13f,.13f,-.46f,.09f,.37f,PEARL);
    comet(t,light,3124,9.47f,.70f,-.37f,.25f,.40f,AMBER);
    comet(t,light,3125,10.31f,-.42f,-.29f,-.20f,.48f,PEARL);
    comet(t,light,3126,10.68f,.18f,-.32f,.12f,.38f,ROSE);
    comet(t,light,3127,11.21f,-.18f,-.37f,-.05f,.49f,PEARL);
    comet(t,light,3128,11.86f,.50f,-.29f,.24f,.45f,PEARL);
    comet(t,light,3129,12.07f,-.26f,-.31f,-.07f,.51f,PEARL);
    comet(t,light,3130,12.48f,.01f,-.49f,.12f,.37f,CORAL);
    comet(t,light,3131,12.95f,-.60f,-.21f,-.32f,.28f,PEARL);
    comet(t,light,3132,13.64f,.23f,-.38f,.12f,.52f,AMBER);
    comet(t,light,3133,13.91f,-.38f,-.31f,-.09f,.46f,CORAL);
    comet(t,light,3134,14.56f,.62f,-.49f,.28f,.42f,PEARL);
    comet(t,light,3135,14.85f,-.58f,-.49f,-.28f,.42f,PEARL);
    comet(t,light,3136,15.14f,.31f,-.48f,.15f,.32f,PEARL);
    comet(t,light,3137,15.63f,-.68f,-.55f,-.26f,.27f,PEARL);
    comet(t,light,3138,15.94f,.55f,-.53f,.35f,.25f,PEARL);
    comet(t,light,3156,8.86f,.31f,-.40f,-.02f,.28f,PEARL);
    comet(t,light,3157,9.22f,.31f,-.28f,.01f,.24f,PEARL);
    comet(t,light,3158,15.64f,-.04f,-.28f,-.13f,.38f,CORAL);
    comet(t,light,3139,.20f,-.32f,-.55f,.15f,.41f,LEAF);
    comet(t,light,3140,.81f,.11f,-.38f,.06f,.65f,ICE);
    comet(t,light,3141,.93f,.71f,-.58f,.09f,.19f,CORAL);
    comet(t,light,3142,3.47f,-.01f,-.48f,-.11f,.67f,PEARL);
    comet(t,light,3143,3.91f,.12f,-.38f,.19f,.33f,CORAL);
    comet(t,light,3144,5.43f,-.42f,-.05f,-.13f,.36f,PEARL);
    comet(t,light,3145,5.77f,-.18f,-.25f,-.03f,.57f,CORAL);
    comet(t,light,3146,6.12f,.17f,-.41f,.05f,.31f,ROSE);
    comet(t,light,3147,7.99f,.33f,-.24f,.16f,.32f,AMBER);
    comet(t,light,3148,9.21f,-.18f,-.23f,-.09f,.56f,PEARL);
    comet(t,light,3149,9.34f,.08f,-.22f,.09f,.40f,CORAL);
    comet(t,light,3150,9.63f,-.56f,-.49f,-.11f,.35f,AMBER);
    comet(t,light,3151,10.04f,-.03f,-.43f,.13f,.61f,CORAL);
    comet(t,light,3152,12.06f,.16f,-.39f,.19f,.54f,AMBER);
    comet(t,light,3153,13.97f,-.15f,-.24f,-.06f,.47f,ICE);
    comet(t,light,3154,14.64f,.12f,-.35f,.16f,.33f,PEARL);
    comet(t,light,3155,15.38f,.36f,-.41f,.21f,.29f,PEARL);
    crown(t,light,2800,.84f,-.18f,-.35f,.48f,LEAF);
    crown(t,light,2801,2.59f,.53f,.03f,.50f,LEAF);
    crown(t,light,2802,3.22f,-.39f,.16f,.22f,PEARL);
    crown(t,light,2803,4.91f,.35f,.09f,.69f,ICE);
    crown(t,light,2804,5.74f,-.05f,.39f,.52f,ICE);
    crown(t,light,2810,8.07f,.01f,.37f,.46f,0xf5b682);
    crown(t,light,2805,9.39f,.26f,.10f,.42f,0x70abff);
    crown(t,light,2806,11.38f,.04f,.17f,.35f,0x8fbfff);
    crown(t,light,2807,14.40f,.10f,.37f,.54f,ICE);
    crown(t,light,2808,14.90f,-.53f,.25f,.52f,ICE);
    crown(t,light,2809,15.41f,.55f,.14f,.55f,ICE);
  }
}
