package cn.sky.bloom;

import java.util.ArrayList;

/** World-space 2027 display. Coordinates are fixed to the original view, never to the HUD. */
final class NewYear {
  static final int GOLD=0xffb355, WHITE=0xffebcd, ROSE=0xff469c, BLUE=0x679cff;
  static final int[] hues={ROSE,0xc58aff,BLUE,0xff686e,0xffbd79,0x77eece};
  static final float PERIOD=32, RAINBOW_PERIOD=22, GARDEN_PERIOD=16.833333f;
  static final int RAINBOW_FIRST=9;
  static final int MASK=62, BASE=2000;
  static final String[] names={"金色倒数","金色 2027","新年快乐","三羊跃空","彩色花海","低空扇浪","双尾弧光","粉紫大柳","金粉双柳","七彩垂瀑","交错彩扇","白金闪爆","蓝白星冠","彩烟喷柱"};
  static final int ALL=(1<<names.length)-1;
  static final float[] from={0,3,3.92f,6.56f,0,3.04f,11.08f,20.48f,25.96f,0,0,0,0,0};
  static final float[] duration={3.1f,3.7f,2.9f,3.1f,11.6f,7.1f,6.4f,5.2f,6.2f,6.5f,4.5f,3.4f,4.8f,6.8f};
  // Keep legacy shell IDs, group IDs and the saved high bits stable.
  static final int[] category={5,5,5,5,0,1,3,1,1,1,1,2,0,1};
  static int groupBits(int g){
    int mask=0;
    for(int i=0;i<category.length;i++)if(category[i]==g)mask|=1<<i;
    return mask;
  }
  static int[] members(int g){
    int mask=groupBits(g),i=Flowers.ids[g].length;
    int[] ids=java.util.Arrays.copyOf(Flowers.ids[g],i+Integer.bitCount(mask));
    for(;mask!=0;mask&=mask-1)ids[i++]=49+Integer.numberOfTrailingZeros(mask);
    return ids;
  }
  static int selection(int[] o){
    if(o[0]==Flowers.CUSTOM)return o.length>MASK?o[MASK]&ALL:0;
    return groupBits(o[0]-Flowers.names.length);
  }
  private Flowers.Bag shuffle;
  private float changeAt;
  static boolean previewID(int id){return id>=BASE&&id<BASE+names.length;}
  static int[] preview(int[] source,int id){
    int mode=Observation.value(source,Show.ASCENT_COLOR_KEY,Show.ASCENT_ORIGINAL,3);
    int[] o=java.util.Arrays.copyOf(FlowerInfo.previewOptions(source,1),MASK+1);
    if(mode!=Show.ASCENT_ORIGINAL){o=java.util.Arrays.copyOf(o,Show.ASCENT_COLOR_KEY+1);o[Show.ASCENT_COLOR_KEY]=mode;}
    o[0]=Flowers.CUSTOM;o[16]=o[17]=0;o[MASK]=1<<(id-BASE);
    if(id-BASE>=RAINBOW_FIRST)o[Presets.SMOKE]=2;
    return o;
  }
  static void save(int[] o,long bits){
    if((bits&0xffffffffffffL)!=0)Flowers.save(o,bits);
    else{o[0]=Flowers.CUSTOM;o[16]=o[17]=0;}
    o[MASK]=(int)(bits>>>48)&ALL;o[Presets.PRESET]=0;
  }
  float clock;
  int part=-1;
  boolean include(int id){return part<0||part==id;}
  void selectedFrame(float t){
    int bits=selection(s.opt);
    if(s.opt[0]!=Flowers.CUSTOM){
      if(shuffle==null)shuffle=new Flowers.Bag(bits);
      if(part<0||t>=changeAt){
        part=shuffle.next(s.random)-1;
        changeAt=t+duration[part];previous=-1;
      }
      clock=t;now=from[part]+(duration[part]-(changeAt-t));draw();return;
    }
    float period=0;
    for(int i=0;i<names.length;i++)if((bits&(1<<i))!=0)period+=duration[i];
    int turn=(int)(t/period);
    float local=t-turn*period;
    for(int i=0;i<names.length;i++)if((bits&(1<<i))!=0){
      if(local>=duration[i]){local-=duration[i];continue;}
      if(cycle!=turn||part!=i)previous=-1;
      cycle=turn;part=i;clock=t;now=from[i]+local;
      draw();return;
    }
  }
  final Show s;
  final float[] b;
  final float unit, width;
  final boolean real;
  float previous=-1;
  final GardenAtmosphere garden=new GardenAtmosphere();
  boolean gardenMode,lightPass,carry;
  int cycle=-1;
  static float sin(double x){return (float)Math.sin(x);}
  static float cos(double x){return (float)Math.cos(x);}
  static float rnd(int n){return Opening.noise(n);}
  static float sat(float x){return Math.max(0,Math.min(1,x));}

  // Sample each stroke once. Each star keeps its own flicker phase and drift.
  static final class Ink {
    final ArrayList<float[]> dots=new ArrayList<>();
    void line(float... p){
      for(int i=2;i<p.length;i+=2){
        float dx=p[i]-p[i-2],dy=p[i+1]-p[i-1];
        int n=(int)Math.ceil(Math.hypot(dx,dy)*52);
        for(int j=0;j<n;j++)dots.add(new float[]{p[i-2]+dx*j/n,p[i-1]+dy*j/n});
      }
    }
    void oval(float x,float y,float w,float h){
      int n=(int)(165*(w+h))+9;
      for(int i=0;i<n;i++)dots.add(new float[]{x+w*cos(6.283*i/n),y+h*sin(6.283*i/n)});
    }
    // Square lettering on a 10 by 10 grid.
    Ink(String path){
      for(String part:path.split(" ")){
        float[] p=new float[part.length()];
        for(int i=0;i<p.length;i++)p[i]=(part.charAt(i)-'0'-4.5f)/9;
        line(p);
      }
    }
    Ink(){
      for(int i=0;i<12;i++){
        if(i>=9)continue;
        float a=i*.57f;
        for(int k=0;k<24;k++){
          float angle=a+(k-12)*.11f;
          dots.add(new float[]{.39f*cos(a)+.125f*cos(angle),.253f*sin(a)+.11f*sin(angle)});
        }
      }
      line(-.12f,-.36f,.08f,-.34f,.18f,-.26f);
      line(-.18f,.04f,-.09f,-.045f,0,.04f,.09f,-.045f,.18f,.04f,0,.21f,-.18f,.04f);
      for(int i=0;i<2;i++){
        float x=.22f+i*.4f;
        oval(x,-.48f,.122f,.135f);oval(x,-.48f,.055f,.065f);
        oval(x+i*.22f-.11f,-.27f,.092f,.046f);
      }
      oval(.42f,-.22f,.25f,.21f);
      for(int i=0;i<5;i++)oval(.26f+.079f*i,-.385f-.04f*sin(.8*i),.065f,.059f);
      line(.27f,-.22f,.31f,-.26f,.35f,-.22f);
      line(.48f,-.22f,.52f,-.26f,.56f,-.22f);
      line(.36f,-.15f,.42f,-.11f,.48f,-.15f);
      line(.45f,.14f,.72f,.03f,.76f,.09f,.49f,.23f);
      line(.25f,.32f,.45f,.42f,.41f,.49f,.15f,.38f);
      line(-.38f,.22f,-.65f,.27f,-.68f,.2f,-.48f,.14f);
      line(-.15f,.32f,-.34f,.49f,-.41f,.44f,-.27f,.28f);
      oval(-.58f,-.14f,.084f,.086f);
    }
  }
  static final Ink[] digits={new Ink("206081876929171220"),new Ink("145059 1989"),
      new Ink("1220608183640989"),new Ink("12206081836434648587692918"),new Ink("108039")};
  static final Ink[] wish={new Ink("2031 0141 1223 4233 0343 0545 2329 1608 3647 515748 9051 5393 7479"),
      new Ink("2003 1191 2484 2427 0797 5159"),new Ink("2029 0205 3244 428285 60655739 3595 6599"),
      new Ink("801214 1494 414939 2609 7699")};
  static final Ink lamb=new Ink();
  NewYear(Show s){
    this.s=s;b=s.origin;real=Mix.field(s.opt);
    unit=420*.91f/Math.max(Math.abs(s.fx),Math.max(.9f,.65f*Math.abs(s.fy)));
    width=Math.max(.65f,unit/200);
  }
  void star(float u,float v,float z,float size,int color,float light){
    float d=420+z*unit,x=u*unit*(s.opt[10]==1?-1:1),y=v*unit;
    s.dot(-d*b[2]+x*b[0]+y*b[1],-d*b[5]+x*b[3]+y*b[4],-d*b[8]+y*b[7],
        width*size,color,light*(gardenMode?garden.exposure():1),0);
  }
  void cue(float at,float x,float gain,int family){
    if(carry||lightPass||previous>=at||now<at||now-at>.28f)return;
    if(s.opt[10]==1)x=-x;
    float distance=(float)Math.hypot(420,x*unit);
    int id=real?family:family==FieldAudio.LIFT?2:family==FieldAudio.ROLL?12:1;
    float pan=FieldAudio.spread((s.m[0]*(x*unit*b[0]-420*b[2])+s.m[3]*(x*unit*b[3]-420*b[5])-s.m[6]*420*b[8])/distance,s.fx);
    s.audioCue(AudioTiming.at(s.opt,clock,distance),id,gain*s.volume,pan,1);
  }
  void ink(Ink shape,float x,float y,float scale,float age,float duration,int color,int key){
    if(age<0||age>=duration)return;
    float fade=sat((duration-age)*4),grow=1-(float)Math.exp(-age*22);
    float end=1-fade;
    for(int i=0;i<shape.dots.size();i++){
      float[] p=shape.dots.get(i);
      float n=rnd(i+key),j=rnd(i+key+3948);
      float u=x+(p[0]*grow+(n-.5f)*(.026f+end*.32f))*scale;
      float v=y-(p[1]*grow+(j-.5f)*.029f+end*end*j*.27f)*scale;
      float glow=(1.12f+.52f*sin(16*age+n*61))*fade;
      if(i%3==0)star(u,v,0,scale>.36f?13:7,color,.115f*glow);
      star(u,v,0,scale>.4f?4.1f:scale>.2f?2.56f:1.96f,n<.22f?WHITE:color,glow);
      if(j>.68f)star(u+.011f*(n-.5f),v-.042f*(1-j)*3,0,1.05f,color,.65f*fade);
    }
  }
  float now;
  void bloom(int id,float time,float x,float y,float radius,int c,boolean willow){
    float age=now-time,life=willow?4.32f:1.58f;
    if(age<-.68f||age>=life)return;
    if(radius>.15f||id==80)cue(time-.68f,x,.25f,FieldAudio.LIFT);
    if(age<0){
      int tint=s.ascentColorMode==Show.ASCENT_ORIGINAL?GOLD:s.ascentColor(s.ascentColorMode,
          id^((long)cycle<<32)^((long)Float.floatToIntBits(changeAt)<<16)^0x193a7dfL,c);
      for(int k=0;k<24;k++){
        float u=sat(1+age/.68f-.012f*k);
        star(x*(.8f+.2f*u),-.54f+(y+.54f)*u,0,1.7f,tint,(1-k/24f)*u);
      }return;
    }
    cue(time,x,willow?.81f:radius>.15f?.48f:.24f,willow?FieldAudio.HEAVY:FieldAudio.BOOM);
    float fall=age/life;
    star(x,y,0,radius*78,WHITE,1.5f*(float)Math.exp(-age*19));
    star(x,y,0,radius*270,c,.19f*(1-fall));
    if(s.smokeMode>0){
      s.cloud(-420*b[2]+unit*(x*b[0]+y*b[1])+age*s.wind,-420*b[5]+unit*(x*b[3]+y*b[4]),
        -420*b[8]+unit*y*b[7],unit*radius*(.5f+fall),c,.052f*(1-fall)*s.smokeMode,rnd(id));
    }
    int n=(willow?460:radius>.15f?160:65)*(s.quality+2)/3;
    int tails=willow?14:6;
    for(int i=0;i<n;i++){
      float a=i*2.399963f+id,depth=2*(i+.5f)/n-1;
      float j=rnd(3000*id+i),r=radius*(.74f+.26f*j)*(float)Math.sqrt(1-depth*depth);
      float dx=r*cos(a),dy=r*sin(a);
      int col=willow&&age>.49f&&j<.54f?(j<.25f?ROSE:0xc493ff):j<.16f?WHITE:c;
      float fade=sat((1-fall-.21f*j)*2);
      for(int k=0;k<=tails;k++){
        float t=age-k*(willow?.075f:.037f);if(t<0)break;
        float f=1-(float)Math.exp(-t*(willow?2.4f:4.4f));
        star(x+dx*f+s.wind*t*.001f,y+dy*f-radius*t*t*(willow?.064f:.095f),radius*depth*f,
          k==0?3.15f:1.92f,col,fade*(k==0?1.85f:1.04f*(1-k/(float)tails)));
      }
    }
  }
  void frame(float t){
    int index=(int)(t/PERIOD);if(index!=cycle){previous=-1;cycle=index;}
    now=t-index*PERIOD;clock=t;part=-1;draw();
  }
  // Original virtual visual composition inspired by the user's video.  Each
  // event is deterministic in world space; no video pixels or audio are reused.
  static final int[] RAINBOW={0xff465a,0xffa337,0xf4eb6b,0x8cf45d,0x43e3c9,0x6595ff,0xd676ff};
  static final int ICE=0xaacaff;
  static int rainbowTint(int i){return RAINBOW[Math.floorMod(i,RAINBOW.length)];}
  static int curtainTint(int palette,float across){return rainbowTint(palette+(int)((across+1)*2.2f));}
  int gardenTint(int palette,float across){
    if(!gardenMode)return curtainTint(palette,across);
    int main=rainbowTint(palette);
    int neighbor=rainbowTint(palette+(across<0?-1:1));
    float blend=.15f*Math.abs(across);
    int rr=Math.round((main>>16&255)*(1-blend)+(neighbor>>16&255)*blend);
    int gg=Math.round((main>>8&255)*(1-blend)+(neighbor>>8&255)*blend);
    int bb=Math.round((main&255)*(1-blend)+(neighbor&255)*blend);
    return rr<<16|gg<<8|bb;
  }
  static float gardenCurve(float t,float drag){return 1-(float)Math.exp(-Math.max(0,t)*drag);}
  static float gardenEmber(float age,float life,float seed){
    float end=life*(.72f+.28f*seed);
    return GardenAtmosphere.smooth((end-age)/(.30f+.58f*seed));
  }
  static float ease(float a){return 1-(float)Math.exp(-Math.max(0,a)*2.4f);}
  void rainbowRibbon(float u,float v,float depth,float size,int color,float light,float dx,float dy){
    float d=420+depth*unit,mirror=s.opt[10]==1?-1:1,x=u*unit*mirror,y=v*unit;
    float a=dx*unit*mirror,c=dy*unit;
    s.stroke(-d*b[2]+x*b[0]+y*b[1],-d*b[5]+x*b[3]+y*b[4],-d*b[8]+y*b[7],
      width*size,color,light*(gardenMode?garden.exposure():1),0,a*b[0]+c*b[1],a*b[3]+c*b[4],c*b[7]);
  }
  /** Draw a chord between successive actual virtual path samples. Unlike
   * disconnected tangent sprites the sections meet at the sample boundary. */
  void gardenSegment(float x0,float y0,float x1,float y1,float depth,float size,int color,float light){
    float dx=x1-x0,dy=y1-y0,mirror=s.opt[10]==1?-1:1,d=420+depth*unit;
    int sections=GardenAtmosphere.filamentSections(dx,dy,width*size/unit);
    float ax=dx*unit*mirror/sections,ay=dy*unit/sections;
    for(int k=0;k<sections;k++){
      float f=(k+.5f)/sections,x=unit*(x0+dx*f)*mirror,y=unit*(y0+dy*f);
      s.gardenStroke(-d*b[2]+x*b[0]+y*b[1],-d*b[5]+x*b[3]+y*b[4],-d*b[8]+y*b[7],
          width*size,color,light*garden.exposure(),ax*b[0]+ay*b[1],ax*b[3]+ay*b[4],ay*b[7]);
    }
  }
  // Coloured billows are rendered separately from additive sparks. Each
  // compact cloud has an opaque-looking lit core and soft expanding edges.
  static int illuminatedSmoke(int color,float light){
    float white=.05f+.16f*sat(light);
    int r=(int)(((color>>16)&255)*(1-white)+255*white);
    int g=(int)(((color>>8)&255)*(1-white)+255*white);
    int b=(int)((color&255)*(1-white)+255*white);
    return (r<<16)|(g<<8)|b;
  }
  void rainbowCloud(int key,float x,float y,float depth,float age,float life,float radius,int color,float light){
    if(s.smokeMode==0||age<0)return;
    if(gardenMode){gardenCloud(key,x,y,depth,age,life+2.0f,radius,color,light);return;}
    if(age>=life)return;
    float fade=sat(age*4.8f)*sat((life-age)*.46f);
    int n=s.quality==Quality.LOW?8:s.quality==Quality.HIGH?21:15;
    // Use a correlated plume centre plus multi-scale turbulent lobes, not
    // a uniform screen tint or independent floating dots.
    float drift=age*s.wind/unit,spread=radius*(.45f+.96f*ease(age*.37f));
    float lift=radius*.15f*age/(1+age*.22f);
    float center=x+drift+radius*.09f*sin(key*.7f+age*.9f);
    float d=420+depth*unit;
    for(int k=0;k<n;k++){
      float r=rnd(key*113+k*19),u=rnd(key*37+k*61),j=rnd(key*177+k*23);
      float a=k*2.399963f+key*.63f;
      float px=center+spread*cos(a)*(.18f+.51f*r)+radius*.09f*sin(age*2+k);
      float py=y+lift+spread*sin(a)*(.15f+.39f*u)+radius*.13f*(u-.5f);
      if(s.opt[10]==1)px=-px;
      float pulse=.85f+.15f*sin(key*5.7f+age*3+k*.9f);
      float opacity=Math.min(.72f,(s.smokeMode==2?.50f:.26f)*fade*light*pulse*(.72f+.28f*j));
      int tint=illuminatedSmoke(color,.36f+.64f*j);
      float size=unit*radius*(.41f+.44f*r+age*.047f);
      s.cloud(-d*b[2]+unit*(px*b[0]+py*b[1]),
        -d*b[5]+unit*(px*b[3]+py*b[4]),-d*b[8]+unit*py*b[7],
        size,tint,opacity,u);
    }
  }
  void gardenCloud(int key,float x,float y,float depth,float age,float life,float radius,int color,float light){
    gardenCloud(key,x,y,depth,age,life,radius,color,light,0,radius*.16f,radius*.035f,1f);
  }
  void gardenCloud(int key,float x,float y,float depth,float age,float life,float radius,int color,float light,
      float initialX,float initialY,float buoyancy,float density){
    if(s.smokeMode==0||age<0||age>=life)return;
    float fade=sat(age*4.2f)*sat((life-age)*.46f);
    int n=s.quality==Quality.LOW?7:s.quality==Quality.HIGH?20:13;
    // Lower tiers retain the same dominant silhouettes and colors.
    if(s.loadPressure>.65f)n=Math.max(7,n-4);
    n=Math.max(3,Math.round(n*density));
    // Smoke particles are emitted at a world position fixed by their
    // release timestamp; they are not attached to the current spark.
    float drift=GardenAtmosphere.retainedSmoke(age,initialX,s.wind/unit);
    float spread=radius*(.37f+1.02f*ease(age*.29f));
    float curl=radius*.025f*sin(key*.57f);
    float lift=GardenAtmosphere.retainedSmoke(age,initialY,Math.max(-.012f,Math.min(.012f,buoyancy*.45f)));
    for(int k=0;k<n;k++){
      float r=rnd(key*113+k*19),u=rnd(key*37+k*61),j=rnd(key*177+k*23);
      float a=k*2.399963f+key*.63f;
      float px=x+drift+curl+spread*cos(a)*(.24f+.62f*r)+radius*.024f*sin(age*.62f+k);
      float py=y+lift+spread*sin(a)*(.23f+.51f*u)+radius*.020f*cos(age*.55f+k);
      float pz=depth+(j-.5f)*radius*.92f+radius*.018f*sin(age*.48f+k);
      float fold=.5f+.32f*cos(a+age*.68f)+.18f*sin(a*2.3f-age*.39f+j*7);
      float op=(s.smokeMode==2?.56f:.29f)*fade*light*(.72f+.28f*j);
      int tint=garden.shade(color,px,py,pz,fold);
      float d=420+pz*unit,mirror=s.opt[10]==1?-1:1;
      px*=mirror;
      // Dense initial bursts retain some irregular knots; transported trails
      // are primarily curled narrow smoke threads with a minority of thin veils.
      boolean trailing=initialY<-.035f||density<.65f;
      int shape=trailing?(k%5==0?0:k%5>=3?2:1):(k%5<=2?0:2);
      float wx=-d*b[2]+unit*(px*b[0]+py*b[1]),wy=-d*b[5]+unit*(px*b[3]+py*b[4]),wz=-d*b[8]+unit*py*b[7];
      // The world-space strand keeps its initial axis, even after the
      // spark moves away. Current air velocity translates its centre only.
      float vx=initialX*mirror,vy=initialY;
      if(Math.abs(vx)+Math.abs(vy)<.015f)vy=.045f;
      vx+=.025f*(r-.5f);vy+=.024f*(j-.5f);
      float seed=s.gardenSmokeSeed(shape,u*5.0f+j*.5f,wx,wy,wz,
          vx*b[0]+vy*b[1],vx*b[3]+vy*b[4],vy*b[7]);
      float size=unit*radius*(.34f+.44f*r+age*.042f)*(shape==1?1.43f:shape==2?1.57f:1.09f);
      // Aging threads lose coherence first; adjacent diffuse wisps survive
      // a little longer. No arbitrary phase changes or cloth-like flapping.
      float thinning=1-.48f*GardenAtmosphere.smooth((age-1.4f)/3.5f);
      float opacity=op*(shape==1?1.06f*thinning:shape==2?.79f:.86f);
      s.cloud(wx,wy,wz,size,tint,Math.min(.74f,opacity),seed);
    }
  }
  boolean gardenLight(float x,float y,float z,float age,float radius,int color,float gain){
    if(!lightPass)return false;
    garden.light(x,y,z,age,radius,color,gain);return true;
  }
  // Umbrella-like descending streams: persistent colored filaments, each
  // with different velocity, fine shimmer and a cooler fading tail.
  void rainbowCurtain(int id,float at,float x,float y,float radius,int palette){
    float age=now-at,life=5.4f;
    if(age<0)return;
    int color=rainbowTint(palette);
    if(lightPass){
      garden.light(x,y,0,age,radius*.90f,color,1.05f);
      // Sample left/middle/right colors from the actual curtain palette and
      // follow the moving visible filaments, rather than a separate fixed hue.
      float t=Math.max(0,age-.20f);
      for(int k=0;k<3;k++){
        float a=-.75f+k*.75f;
        float px=x+radius*a*.86f*gardenCurve(t,1.30f)+t*s.wind/unit*.76f;
        float py=y+radius*.45f*(1-a*a)*ease(t*2)-.0525f*t*t;
        garden.glow(px,py,0,age,life,radius*.84f,gardenTint(palette,a),.74f);
      }
      return;
    }
    if(!gardenMode){
      rainbowCloud(id,x,y-.09f,.05f,age,7.8f,radius*.90f,color,1.16f);
      rainbowCloud(id+8100,x+radius*.30f,y-.16f,.07f,age-.25f,6.7f,radius*.66f,rainbowTint(palette+1),.91f);
      rainbowCloud(id+8200,x-radius*.27f,y-.23f,.08f,age-.42f,7f,radius*.69f,rainbowTint(palette+5),.88f);
    }else{
      // The dense colored curtain residue already carries downward air
      // motion; the warm central flash smoke is less strongly entrained.
      float rootFade=1-.55f*GardenAtmosphere.smooth((age-1.25f)/2.0f);
      gardenCloud(id,x,y-.09f,.05f,age,9.8f,radius*.90f,gardenTint(palette,0),.90f*rootFade,0,-.085f,.018f,.72f);
      gardenCloud(id+8100,x+radius*.30f,y-.16f,.07f,age-.25f,8.7f,radius*.66f,gardenTint(palette,.75f),.79f*rootFade,.055f,-.22f,-.032f,.68f);
      gardenCloud(id+8200,x-radius*.27f,y-.23f,.08f,age-.42f,9f,radius*.69f,gardenTint(palette,-.75f),.77f*rootFade,-.055f,-.19f,-.024f,.68f);
      // Release compact pigment clouds from fixed timestamps on the falling
      // virtual filaments. Continue their movement with drag, wind and buoyancy,
      // independently of the current render timestep and after the flame fades.
      for(int k=0;k<7;k++){
        float emitted=k==0?.72f:k==1?1.43f:k==2?2.18f:k==3?2.58f:k==4?2.98f:k==5?3.65f:4.40f;
        float a=k%2==0?-.69f:.69f;
        float px=x+radius*a*.86f*gardenCurve(emitted,1.30f)+emitted*s.wind/unit*.76f;
        float py=y+radius*.45f*(1-a*a)*ease(emitted*2)-.0525f*emitted*emitted;
        float vx=radius*a*.86f*1.30f*(float)Math.exp(-emitted*1.30f)+s.wind/unit*.76f;
        float vy=radius*.45f*(1-a*a)*4.8f*(float)Math.exp(-emitted*4.8f)-.105f*emitted;
        gardenCloud(id+11000+k*997,px,py,.03f+(k%3-1)*.07f,age-emitted,6.0f,radius*(k>=2?.43f:.31f),
            gardenTint(palette,a),k>=2?1.14f:.64f,vx*.75f,vy*.72f,k>=3?-.020f:.019f,k>=2?.42f:.24f);
      }
      // Sparse thin residuals at two additional actual filaments. Their
      // emission coordinates remain fixed after release as in garden.5.
      for(int k=0;k<2;k++){
        float emitted=2.68f+k*.92f,a=k==0?-.56f:.56f;
        float px=x+radius*a*.86f*gardenCurve(emitted,1.30f)+emitted*s.wind/unit*.76f;
        float py=y+radius*.45f*(1-a*a)*ease(emitted*2)-.0525f*emitted*emitted;
        float vx=radius*a*.86f*1.30f*(float)Math.exp(-emitted*1.30f)+s.wind/unit*.76f;
        float vy=radius*.45f*(1-a*a)*4.8f*(float)Math.exp(-emitted*4.8f)-.105f*emitted;
        gardenCloud(id+14500+k*997,px,py,.02f,age-emitted,4.8f,radius*.22f,gardenTint(palette,a),
            .68f,vx*.65f,vy*.65f,.006f,.23f);
      }
    }
    if(age>=life)return;
    cue(at,x,.51f,FieldAudio.HEAVY);
    float fade=sat((life-age)/1.3f);
    star(x,y,0,12+36*radius,WHITE,1.8f*(float)Math.exp(-age*11));
    star(x,y,0,90*radius,color,.30f*(float)Math.exp(-age*2.2f));
    int n=s.quality==Quality.LOW?55:s.quality==Quality.HIGH?144:100;
    int tails=s.quality==Quality.LOW?9:s.quality==Quality.HIGH?16:12;
    for(int i=0;i<n;i++){
      float r=rnd(id*997+i*31),u=rnd(id*137+i*59);
      float a=(i+.5f)/n*2-1,depth=(gardenMode?.48f:.11f)*(u-.5f);
      float spread=radius*a*(.72f+.28f*r);
      float drag=gardenMode?.83f+.94f*u:2.4f;
      float lifetime=fade*(gardenMode?gardenEmber(age,life,r):1f);
      int col=gardenTint(palette,a);
      for(int k=0;k<=tails;k++){
        float t=age-k*.051f;if(t<0)continue;
        float px=x+spread*gardenCurve(t,drag)+(.018f*sin(t*1.6f+i*3.4f)+t*s.wind/unit)*(r+.26f);
        float py=y+radius*(.24f+.41f*r)*(1-a*a)*ease(t*2)-(.039f+.027f*u)*t*t;
        float light=lifetime*(.44f+.56f*r)*(1-k/(tails+1f)*.81f);
        light*=.76f+.24f*sin(t*21+i*.79f);
        float vx=spread*drag*(float)Math.exp(-t*drag)+.029f*cos(t*1.6f+i*3.4f)*(r+.26f)+s.wind/unit*(r+.26f);
        float vy=radius*(.24f+.41f*r)*(1-a*a)*4.8f*(float)Math.exp(-t*4.8f)-2*(.039f+.027f*u)*t;
        if(gardenMode){
          float q=Math.max(0,t-.051f);
          float sx=x+spread*gardenCurve(q,drag)+(.018f*sin(q*1.6f+i*3.4f)+q*s.wind/unit)*(r+.26f);
          float sy=y+radius*(.24f+.41f*r)*(1-a*a)*ease(q*2)-(.039f+.027f*u)*q*q;
          gardenSegment(sx,sy,px,py,depth,k==0?1.75f:1.22f,col,light*1.30f);
          if(k==0){
            int core=GardenAtmosphere.hotColor(col,i%5==0?.91f:.70f);
            star(px,py,depth,i%5==0?2.65f:1.6f,core,light*(i%5==0?1.22f:.79f));
            if(i%5==0)gardenSegment(sx,sy,px,py,depth,.74f,core,light*.62f);
          }
          if(k==tails&&i%7==0&&age>1.1f)star(sx,sy,depth,1.05f,GardenAtmosphere.hotColor(col,.12f),light*.48f);
        }else{
          rainbowRibbon(px,py,depth,k==0?2.3f:1.55f,col,light*1.55f,vx*.055f,vy*.055f);
          if(k==0&&i%7==0)star(px,py,depth,2.45f,WHITE,light*.61f);
        }
      }
    }
  }
  void rainbowFan(int id,float at,float x,float y,int direction,int palette){
    rainbowFan(id,at,x,y,direction,palette,1f,1f);
  }
  void rainbowFan(int id,float at,float x,float y,int direction,int palette,float scale,float fanWidth){
    float age=now-at,life=3.1f;
    if(age<0)return;
    if(lightPass){
      garden.light(x,y,.1f,age,.30f,rainbowTint(palette),.70f);
      float t=Math.max(0,age-.16f);
      for(int k=0;k<3;k++){
        float angle=direction*(.66f+(k-1)*.32f*fanWidth);
        float px=x+sin(angle)*.49f*scale*gardenCurve(t,1.30f)*1.28f+t*s.wind/unit;
        float py=y+cos(angle)*.49f*scale*(1-(float)Math.exp(-t*1.7f))-.064f*t*t;
        garden.glow(px,py,.02f,age,life,.24f,gardenTint(palette,(k-1)*.7f),.45f);
        if(scale>.93f&&k==1)garden.glow(px,py,.02f,age,1.25f,.19f,0xffefc8,.92f);
      }
      return;
    }
    rainbowCloud(id,x+direction*.10f*scale,y+.13f*scale,.12f,age,5.9f,.19f*scale,rainbowTint(palette),1.02f);
    rainbowCloud(id+8400,x+direction*.19f*scale,y+.29f*scale,.10f,age-.34f,4.6f,.14f*scale,gardenMode?gardenTint(palette,.7f):rainbowTint(palette+1),.82f);
    if(gardenMode){
      for(int k=0;k<2;k++){
        float t=1.14f+k*1.05f,angle=direction*(.66f+(k-.5f)*.37f*fanWidth);
        float px=x+sin(angle)*.49f*scale*gardenCurve(t,1.30f)*1.28f+t*s.wind/unit;
        float py=y+cos(angle)*.49f*scale*(1-(float)Math.exp(-t*1.7f))-.064f*t*t;
        float vx=sin(angle)*.49f*scale*1.30f*1.28f*(float)Math.exp(-t*1.30f)+s.wind/unit;
        float vy=cos(angle)*.49f*scale*1.7f*(float)Math.exp(-t*1.7f)-.128f*t;
        gardenCloud(id+12200+k*997,px,py,.08f,age-t,4.9f,.085f*scale,gardenTint(palette,(k-.5f)*.8f),.80f,vx*.70f,vy*.70f,k==1?-.012f:.021f,.36f);
      }
    }
    if(age>=life)return;
    cue(at,x,.24f,FieldAudio.ROLL);
    int n=s.quality==Quality.LOW?34:s.quality==Quality.HIGH?88:62;
    int tails=s.quality==Quality.LOW?7:12;
    float fade=sat((life-age)*.72f);
    star(x,y,.04f,10,WHITE,1.5f*(float)Math.exp(-age*12));
    for(int i=0;i<n;i++){
      float r=rnd(id*131+i*23),u=rnd(id*333+i*53);
      float angle=direction*(gardenMode?.58f+(.92f*(i+.5f)/n-.46f)*fanWidth:.12f+.92f*(i+.5f)/n);
      float speed=(.38f+.21f*r)*scale;
      float drag=gardenMode?.86f+.88f*u:2.4f;
      float lifetime=fade*(gardenMode?gardenEmber(age,life,r):1f);
      for(int k=0;k<=tails;k++){
        float t=age-k*.058f;if(t<0)continue;
        float px=x+sin(angle)*speed*gardenCurve(t,drag)*1.28f+t*s.wind/unit;
        float py=y+cos(angle)*speed*(1-(float)Math.exp(-t*1.7f))-.064f*t*t*(.75f+.5f*u);
        int tint=r<(gardenMode?(scale>.93f?.48f:.28f):.20f)?WHITE:gardenMode?gardenTint(palette,2*u-1):rainbowTint(palette+(int)(u*3));
        float vx=sin(angle)*speed*drag*1.28f*(float)Math.exp(-t*drag)+s.wind/unit;
        float vy=cos(angle)*speed*1.7f*(float)Math.exp(-t*1.7f)-.128f*t*(.75f+.5f*u);
        float gain=1.45f*lifetime*(.45f+.45f*r)*(1-k/(tails+1f)*.85f)*(.84f+.16f*sin(t*21+i));
        if(gardenMode){
          float q=Math.max(0,t-.058f);
          float sx=x+sin(angle)*speed*gardenCurve(q,drag)*1.28f+q*s.wind/unit;
          float sy=y+cos(angle)*speed*(1-(float)Math.exp(-q*1.7f))-.064f*q*q*(.75f+.5f*u);
          float depth=.42f*(r-.5f);
          gardenSegment(sx,sy,px,py,depth,k==0?2.1f:1.38f,tint,gain*.92f);
          if(k==0)star(px,py,depth,i%6==0?3.0f:1.68f,GardenAtmosphere.hotColor(tint,.76f),gain*.73f);
          if(k==0&&i%6==0)gardenSegment(sx,sy,px,py,depth,.8f,WHITE,gain*.58f);
          if(scale>.93f&&i%5==0&&k<4&&age<1.25f){
            float hot=GardenAtmosphere.smooth((1.25f-age)/.32f)*(.86f-.14f*k);
            gardenSegment(sx,sy,px,py,depth,.72f,0xfff3da,gain*hot*1.45f);
            if(k==0)star(px,py,depth,3.4f,WHITE,gain*hot*1.12f);
          }
        }else rainbowRibbon(px,py,.10f*(r-.5f),k==0?3.4f:1.9f,tint,gain,vx*.061f,vy*.061f);
      }
    }
  }
  void rainbowFlash(int id,float at,float x,float y){
    float age=now-at;if(age<0)return;
    if(gardenLight(x,y,0,age,.43f,0xffe9cc,2.55f))return;
    rainbowCloud(id,x,y,.03f,age,4.7f,.16f,0xeed6ac,.94f);
    if(age>=2.9f)return;
    cue(at,x,.47f,FieldAudio.BOOM);
    float f=sat((2.9f-age)*.65f);
    star(x,y,.04f,24+28*ease(age),WHITE,(gardenMode?3.2f:2.4f)*(float)Math.exp(-age*(gardenMode?5.7f:7f)));
    star(x,y,0,95,0xffd887,.28f*(float)Math.exp(-age*2.6f));
    int n=s.quality==Quality.LOW?44:s.quality==Quality.HIGH?110:84;
    for(int i=0;i<n;i++){
      float r=rnd(id*53+i*29),u=rnd(id*83+i*7);
      float a=i*2.399963f+id,v=.11f+.18f*r;
      float px=x+cos(a)*v*ease(age)+age*s.wind/unit;
      float py=y+sin(a)*v*ease(age)-age*age*.039f;
      float tw=.26f+.74f*(float)Math.pow(Math.max(0,sin(age*22+i*4.5f)),3);
      star(px,py,.1f*(u-.5f),1.95f+1.75f*tw,r>.25f?WHITE:0xffc96c,f*tw);
    }
  }
  void rainbowCrown(int id,float at,float x,float y,float radius){
    float age=now-at,life=3.9f;if(age<0||age>=life)return;
    if(lightPass){
      garden.light(x,y,0,age,radius*1.4f,ICE,1.12f);
      garden.glow(x,y-.018f*age*age,0,age,life,radius*(.65f+ease(age)),ICE,.64f);
      return;
    }
    cue(at,x,.37f,FieldAudio.BOOM);
    float fade=sat((life-age)*.65f);
    star(x,y,0,21,ICE,1.5f*(float)Math.exp(-age*15));
    int n=s.quality==Quality.LOW?21:s.quality==Quality.HIGH?46:32;
    for(int i=0;i<n;i++){
      float a=i*2.399963f+id,r=rnd(id*127+i*23);
      float vx=radius*cos(a)*(.68f+.32f*r),vy=radius*sin(a)*(.56f+.44f*r);
      if(gardenMode){
        // The blue-white crown retains a full fine radiating path, not
        // merely a short ring of disconnected tail dots near each tip.
        float begin=Math.max(0,age-2.8f),span=age-begin;
        int segments=s.quality==Quality.LOW?8:s.quality==Quality.HIGH?16:12;
        float depth=(r-.5f)*.16f;
        float lastX=x+vx*ease(begin)+begin*s.wind/unit+.004f*sin(begin*11+i)*ease(begin*2);
        float lastY=y+vy*ease(begin)-.018f*begin*begin+.003f*cos(begin*13+i)*ease(begin*2);
        for(int k=1;k<=segments;k++){
          float t=begin+span*k/segments;
          float px=x+vx*ease(t)+t*s.wind/unit+.004f*sin(t*11+i)*ease(t*2);
          float py=y+vy*ease(t)-.018f*t*t+.003f*cos(t*13+i)*ease(t*2);
          float gain=fade*gardenEmber(age,life,r)*(.50f+.32f*r)*(.48f+.52f*k/segments);
          gardenSegment(lastX,lastY,px,py,depth,.88f,ICE,gain);
          lastX=px;lastY=py;
        }
        star(lastX,lastY,depth,2.65f+1.35f*r,WHITE,fade*gardenEmber(age,life,r)*(.9f+.4f*r));
        if(i%8==0)star(lastX,lastY,depth,5.4f,ICE,fade*.18f);
        if(i%8==0){
          // Faint white-blue vapor along a fixed sample on the ray.
          float emitted=.60f+.23f*(i%3);
          float px=x+vx*ease(emitted)+emitted*s.wind/unit;
          float py=y+vy*ease(emitted)-.018f*emitted*emitted;
          gardenCloud(id+16000+i*37,px,py,depth,age-emitted,3.2f,.036f,0x96afc4,.35f,
              vx*.34f,vy*.34f,.009f,.20f);
        }
      }else{
        for(int k=0;k<9;k++){
          float t=age-k*.072f;if(t<0)continue;
          float px=x+vx*ease(t)+.009f*sin(t*9+i)+t*s.wind/unit;
          float py=y+vy*ease(t)-.018f*t*t;
          float gain=fade*(1-k/9f)*(.75f+.25f*r);
          star(px,py,(r-.5f)*.10f,k==0?3.5f:1.1f,k==0?WHITE:ICE,gain);
        }
      }
    }
  }
  void rainbowColumn(int id,float at,float x,float y,int palette){
    float age=now-at;if(age<0)return;
    int col=rainbowTint(palette);
    if(lightPass){
      garden.light(x,y,.10f,age,.32f,col,.90f);
      float t=Math.max(0,age-.24f);
      garden.glow(x+t*s.wind/unit,y+.63f*ease(t)-.11f*t*t,.04f,age,2.3f,.28f,col,.83f);
      return;
    }
    for(int i=0;i<6;i++){
      float a=age-i*.18f;
      if(a<0)continue;
      gardenCloud(id+i*911,x+.04f*sin(i+id),y+.058f*i,.06f+i*.014f,a,5.4f,.105f+i*.011f,rainbowTint(palette+i/2),.95f);
    }
    if(age>=2.3f)return;
    cue(at,x,.24f,FieldAudio.LIFT);
    int n=s.quality==Quality.LOW?29:s.quality==Quality.HIGH?75:49;
    for(int i=0;i<n;i++){
      float r=rnd(id*119+i*53),u=rnd(id*17+i*131),t=age-.48f*u;
      if(t<0)continue;
      float px=x+(r-.5f)*.16f*ease(t)+t*s.wind/unit,py=y+.63f*ease(t)-.11f*t*t;
      float gain=sat((2.3f-age)*.9f)*(.43f+.61f*r);
      rainbowRibbon(px,py,(r-.5f)*.28f,2.3f,rainbowTint(palette+i%3),gain,.012f*(r-.5f),.07f*(.63f*2.4f*(float)Math.exp(-t*2.4f)-.22f*t));
    }
  }
  void gardenFrame(float t){
    int index=(int)(t/GARDEN_PERIOD);
    if(index!=cycle){previous=-1;cycle=index;}
    float local=t-index*GARDEN_PERIOD;
    clock=t;part=-1;gardenMode=true;s.beginGarden();garden.reset();
    lightPass=true;now=local;
    gardenTimeline();
    if(index>0){now=local+GARDEN_PERIOD;gardenTimeline();}
    lightPass=false;
    if(index>0){carry=true;now=local+GARDEN_PERIOD;gardenTimeline();carry=false;}
    now=local;gardenTimeline();previous=local;gardenMode=false;
  }
  void gardenTimeline(){
    // Uneven virtual composition: small inner flowers and large edge
    // accents, negative space at mid-height, and three distinct ending crowns.
    float[] opening={.08f,.34f,.66f,1.02f,1.36f,1.68f,1.94f};
    for(int i=0;i<opening.length;i++)
      rainbowFlash(2100+i,opening[i],(i-3)*.24f,-.19f+.20f*sin(i*1.8f));
    rainbowFan(2080,.27f,-.64f,-.29f,-1,1,1.12f,.80f);
    rainbowFan(2081,.79f,.58f,-.09f,1,0,.75f,.65f);
    rainbowFan(2082,1.18f,-.19f,-.32f,1,3,.58f,.43f);
    for(int i=0;i<8;i++)rainbowColumn(2200+i,1.7f+i*1.54f,(i%2==0?-1:1)*(.39f+.32f*rnd(i+41)),-.51f+.16f*rnd(i+230),i*2);
    for(int i=0;i<29;i++){
      float at=2.0f+i*.435f+.14f*(rnd(i+725)-.5f);
      float x=(i%2==0?-1:1)*(.14f+.73f*rnd(550+i));
      float y=-.15f+.42f*rnd(720+i);
      float radius=(.15f+.22f*rnd(1210+i))*(Math.abs(x)>.62f?1.24f:.88f);
      rainbowCurtain(2300+i,at,x,y,radius,i);
    }
    for(int i=0;i<30;i++){
      float at=1.65f+i*.43f+.16f*(rnd(i+626)-.5f);
      int side=i%2==0?1:-1;
      boolean edge=i%4==0||i%4==3;
      float x=side*(edge?-.54f-.32f*rnd(i+1214):-.07f-.48f*rnd(i+1214));
      rainbowFan(2400+i,at,x,-.44f+.40f*rnd(i+441),edge?-side:side,i*3,edge?.88f+.23f*rnd(i+17):.49f+.24f*rnd(i+17),edge?.86f:.55f);
    }
    for(int i=0;i<18;i++)rainbowFlash(2500+i,2.5f+i*.68f,.78f*sin(i*2.71f),-.28f+.52f*rnd(i+71));
    rainbowFlash(2910,5.92f,-.72f,-.01f);
    rainbowFlash(2911,8.91f,.69f,-.02f);
    rainbowFlash(2912,10.12f,-.46f,-.10f);
    rainbowFlash(2913,12.28f,.48f,.06f);
    rainbowFlash(2914,14.02f,-.72f,-.06f);
    for(int i=0;i<9;i++)rainbowCrown(2600+i,5.6f+i*.95f,.75f*sin(i*2.31f),.29f+.14f*rnd(i+730),.14f+.09f*rnd(1931+i));
    // Keep lower visual activity into the final moments without adding
    // another large upper crown that would swallow the three main centers.
    rainbowFan(2800,14.75f,-.70f,-.38f,-1,1,1.10f,.82f);
    rainbowFan(2801,15.16f,.69f,-.29f,1,1,1.02f,.76f);
    rainbowFan(2802,15.72f,-.32f,-.18f,1,0,.64f,.55f);
    rainbowFan(2803,16.05f,.30f,-.34f,-1,4,.63f,.55f);
    rainbowFlash(2804,15.52f,-.57f,-.12f);
    rainbowFlash(2805,16.12f,.66f,-.18f);
    rainbowCrown(2700,14.92f,-.64f,.40f,.24f);
    rainbowCrown(2701,15.55f,.64f,.37f,.26f);
    rainbowCrown(2702,16.05f,.03f,.42f,.23f);
  }
  void gardenFlower(int shape){
    gardenMode=true;garden.reset();s.beginGarden();
    lightPass=true;drawRainbow(shape);lightPass=false;
    drawRainbow(shape);gardenMode=false;
  }
  void rainbowFrame(float t){
    int index=(int)(t/RAINBOW_PERIOD);
    if(index!=cycle){previous=-1;cycle=index;}
    now=t-index*RAINBOW_PERIOD;clock=t;part=-1;
    drawRainbow(-1);
  }
  void drawRainbow(int shape){
    if(shape==0)rainbowCurtain(900,.14f,0,.20f,.62f,0);
    else if(shape==1){rainbowFan(910,.12f,-.30f,-.23f,1,0);rainbowFan(911,.7f,.30f,-.23f,-1,4);}
    else if(shape==2)rainbowFlash(920,.14f,0,.1f);
    else if(shape==3)rainbowCrown(930,.14f,0,.1f,.56f);
    else if(shape==4){rainbowColumn(940,.13f,-.18f,-.32f,0);rainbowColumn(941,.85f,.17f,-.32f,4);}
    else{
      // Sparse warm opening gives way to crosswise coloured curtains,
      // bright silver punctuations and blue-white stars over the lower canopy.
      for(int i=0;i<7;i++)rainbowFlash(1000+i,.12f+i*.25f,(i-3)*.23f,-.22f+.12f*sin(i*1.8f));
      for(int i=0;i<31;i++){
        float at=1.0f+i*.46f;
        float x=(i%2==0?-1:1)*(.17f+.62f*rnd(550+i));
        rainbowCurtain(1100+i,at,x,-.02f+.20f*rnd(720+i),.22f+.15f*rnd(1210+i),i);
      }
      for(int i=0;i<43;i++){
        float at=1.3f+i*.34f;
        int side=i%2==0?1:-1;
        float x=side*(-.20f-.36f*rnd(i+1214));
        rainbowFan(1300+i,at,x,-.41f+.11f*rnd(i+441),i%4<2?side:-side,i*3);
      }
      for(int i=0;i<24;i++)rainbowFlash(1500+i,2.1f+i*.57f,.72f*sin(i*2.71f),-.18f+.39f*rnd(i+71));
      for(int i=0;i<13;i++)rainbowCrown(1600+i,2.5f+i*1.07f,.66f*sin(i*2.31f),.32f+.10f*rnd(i+730),.19f+.09f*rnd(1931+i));
    }
    if(!lightPass&&!carry)previous=now;
  }
  void draw(){
    if(part>=RAINBOW_FIRST){gardenFlower(part-RAINBOW_FIRST);return;}
    if(include(0))for(int i=0;i<3;i++){
      cue(i,0,.54f,FieldAudio.BOOM);
      ink(digits[3-i],0,.07f,.42f,now-i+.06f,.99f,GOLD,i*140);
    }
    if(part==2)cue(3.92f,0,.63f,FieldAudio.BOOM);
    if(include(1))cue(3,0,.82f,FieldAudio.HEAVY);
    for(int i=0;i<4;i++){
      if(include(1))ink(digits[i==1?0:i==3?4:2],(i-1.5f)*.255f,.31f,.226f,now-3,3.6f,GOLD,i*537);
      if(include(2))ink(wish[i],(i-1.5f)*.197f,.036f,.155f,now-3.92f,2.77f,WHITE,i*249);
    }
    if(include(3))for(int i=-1;i<=1;i++){
      float age=now-6.56f-Math.abs(i)*.38f;
      cue(6.56f+Math.abs(i)*.38f,.6f*i,.44f,FieldAudio.ROLL);
      ink(lamb,i*.61f+.045f*sin(age*2),.23f-Math.abs(i)*.14f+.048f*sin(age*4+i),i==0?.37f:.254f,age,2.46f,i==0?GOLD:i<0?ROSE:WHITE,840+i*71);
    }
    if(include(4))for(int i=0;i<46;i++)bloom(i+1,.45f+i*.203f,(i%2==0?-1:1)*(.15f+.76f*rnd(i)), -.41f+.15f*rnd(i+318),.097f,hues[i%6],false);
    if(include(4))for(int i=0;i<14;i++)bloom(60+i,3.1f+i*.51f,(i%2==0?1:-1)*.8f,
        i>=5&&i<12?-.23f:.27f*sin(i*2.6),.207f,hues[i%3],false);
    // Low fans open progressively underneath the letters, remaining in the sky.
    if(include(5))for(int i=0;i<9;i++){
      float at=3.04f+.71f*i,age=now-at;
      if(age<0||age>1.3f)continue;
      cue(at,0,.32f,FieldAudio.ROLL);
      for(int j=-9;j<=9;j++){
        float u=j/9f;
        for(int k=0;k<45;k++){
          float a=age-k*.012f;if(a<0||a>1)continue;
          float x=.82f*u*(1-(float)Math.exp(-a*4));
          float y=-.536f+(.3f+.11f*rnd(i*88+j))*a-.178f*a*a;
          star(x,y+.01f*sin(j*19+k),.04f,k==0?3.4f:2,hues[(i+Math.abs(j))%6],(1-a)*(1-k/45f));
        }
      }
    }
    if(include(6)){
    cue(11.08f,.22f,.82f,FieldAudio.LIFT);
    cue(13.56f,-.15f,.75f,FieldAudio.GIANT_ROLL);
    if(now>=11.08f&&now<13.62f){
      float u=(now-11.08f)/2.54f;
      star(.25f-.4f*(float)Math.sqrt(u),-.53f+1.02f*u,0,42,0xff6832,.65f);
    }
    for(int i=0;i<760&&now>11&&now<17.8f;i++){
      float u=i/760f,age=now-11.08f-2.54f*u;
      if(age<0||age>3.75f)continue;
      float f=rnd(i),v=rnd(i+4000);
      star(.25f-.4f*(float)Math.sqrt(u)+(i%2==0?.016f:-.016f)+(f-.5f)*(.025f+age*.033f),
        -.53f+1.02f*u-age*age*.019f*v,0,age<.17f?5:2.4f,age<.18f?WHITE:f>.5f?GOLD:0xff5e34,(1-age/3.75f)*(1.1f+.52f*sin(i+age*18)));
    }
    }
    if(part<0)for(int i=0;i<8;i++)bloom(80+i,17.41f+.43f*i,.88f*sin(i*5.3),-.17f+.24f*rnd(i),.145f,hues[i%3],false);
    if(include(7))bloom(99,21.16f,0,.14f,.434f,WHITE,true);
    if(part<0)for(int i=0;i<22;i++)bloom(100+i,22.57f+i*.348f,(i%2==0?-1:1)*(.28f+.51f*rnd(i+155)),.32f*sin(i*2.12),.21f+.07f*rnd(i),hues[i%5],false);
    if(include(8))bloom(125,26.64f,-.08f,.16f,.39f,GOLD,true);
    if(include(8))bloom(126,27.65f,.25f,.21f,.29f,ROSE,true);
    previous=now;
  }
}
