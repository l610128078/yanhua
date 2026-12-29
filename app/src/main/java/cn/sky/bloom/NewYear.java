package cn.sky.bloom;

import java.util.ArrayList;

/** World-space 2027 display. Coordinates are fixed to the original view, never to the HUD. */
final class NewYear {
  static final int GOLD=0xffb355, WHITE=0xffebcd, ROSE=0xff469c, BLUE=0x679cff;
  static final int[] hues={ROSE,0xc58aff,BLUE,0xff686e,0xffbd79,0x77eece};
  static final float PERIOD=32;
  static final int MASK=62, BASE=2000;
  static final String[] names={"金色倒数","金色 2027","新年快乐","三羊跃空","彩色花海","低空扇浪","双尾弧光","粉紫大柳","金粉双柳"};
  static final int ALL=(1<<names.length)-1;
  static final float[] from={0,3,3.92f,6.56f,0,3.04f,11.08f,20.48f,25.96f};
  static final float[] duration={3.1f,3.7f,2.9f,3.1f,11.6f,7.1f,6.4f,5.2f,6.2f};
  // Keep legacy shell IDs, group IDs and the saved high bits stable.
  static final int[] category={5,5,5,5,0,1,3,1,1};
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
        width*size,color,light,0);
  }
  void cue(float at,float x,float gain,int family){
    if(previous>=at||now<at||now-at>.28f)return;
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
  void draw(){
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
