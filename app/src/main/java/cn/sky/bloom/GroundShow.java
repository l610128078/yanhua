package cn.sky.bloom;

/** Synthetic close-range scenes. All coordinates are visual world coordinates. */
final class GroundShow {
  static final int MODE=40, MASK=41, RANGE=42, SIZE=43, PATTERN=44;
  static final int ORIGINAL=0, ONLY=1, BOTH=2;
  static final String[] modes={"原有编排","只放地面","地空同放","只放空中"};
  static final String[] groups={"喷泉与花筒","扇面与扫射","旋转与飞舞","瀑布与金雨","低空组合","爆竹与闪烁","地面花火","光影造型"};
  static final String[] names={
    "金色喷泉","银色火树","变色火山","噼啪泉",
    "孔雀开屏","交叉双扇","左右扫射","波浪扇面",
    "风火轮","双转轮","地老鼠","旋转飞碟",
    "金丝瀑布","银帘","流星雨","打铁花",
    "罗马烛光","虎尾连射","彩珠花束","低空小礼花",
    "红鞭炮","跑马爆竹","银闪花","金色爆菊",
    "仙女棒","金麦穗","彩蝶飞舞","水母游曳",
    "爱心火花","星光环","螺旋塔","彩虹拱门"};
  static final String[] notes={
    "细密的金火星从地面涌出，越往上越散。","银白枝条向两侧散开，末端有细碎的闪光。","锥形喷泉一阵阵升高，颜色逐渐变化。","金色火泉里夹着短促的小爆花。",
    "七束火光像扇子一样展开。","左右两束斜向交织。","一束亮光来回划过地面上方。","扇面从左到右依次升起。",
    "一对火尾绕着中心旋转。","两只火轮相向转动。","火星贴着地面盘旋游走。","光圈边旋转边升起。",
    "金色火线从高处垂落。","密密的银色细线连成一片。","一排亮点斜落，带着短尾。","金光从低处向两侧抛开，像一把伞。",
    "彩色亮珠依次上升。","几道粗亮的尾迹轮番冲起。","多色光束向外散成花束。","亮珠升起后在低空绽开。",
    "红光伴着碎响沿地面跳动。","爆点沿一条线向前追逐。","银星在地面上方忽明忽暗。","一簇簇金色小花接连炸开。",
    "细小星火沿弧线闪烁。","金色火穗随风轻摆。","两翼交替扇动，留下彩色光点。","发亮的伞盖下垂着摇曳的细丝。",
    "两道星火勾出心形。","发光的圆环从地面展开。","两股火光盘旋着向上延伸。","多层彩色弧光从两侧汇合。"};
  static final String[] ranges={"12 米","24 米","45 米","80 米"};
  static final int[] meters={12,24,45,80};
  static final String[] sizes={"小型","标准","大型"};
  static final String[] patterns={"单点轮放","左右交替","整排齐放","波浪推进","环绕燃放","地面烟花秀"};
  static final int[] colors={0xffb545,0xd6edff,0xff485b,0x5fffc6,0x96afff,0xff7bbb};
  static int mode(int[] o){return Observation.value(o,MODE,0,4);}
  static boolean active(int[] o){return mode(o)==ONLY||mode(o)==BOTH;}
  static int mask(int[] o){return o.length>MASK&&o[MASK]!=0?o[MASK]:-1;}
  static String label(int bits){
    if(bits==-1)return "全部 32 种";
    return Integer.bitCount(bits)==1?names[Integer.numberOfTrailingZeros(bits)]:"自选 "+Integer.bitCount(bits)+" 种";
  }
  static int pick(int bits,int index){
    int n=index%Integer.bitCount(bits);
    while(n-->0)bits&=bits-1;
    return Integer.numberOfTrailingZeros(bits);
  }
  static float range(int[] o){
    return Observation.range(o,Math.max(meters[Observation.value(o,RANGE,1,4)],Observation.eye(o)*.65f));
  }
  static float scale(int[] o){
    int size=Observation.value(o,SIZE,1,3);
    float k=size==0?.62f:size==2?1.48f:1;
    return k*Math.max(1,range(o)/70);
  }
  static double elevation(int[] o){return Math.atan2(4*scale(o)-Observation.eye(o),range(o));}
  static int[] preview(int[] source,int id){
    int[] o=FlowerInfo.previewOptions(source,1);
    o[MODE]=ONLY;o[MASK]=1<<id;o[RANGE]=1;o[SIZE]=1;o[PATTERN]=0;
    o[Observation.GROUND_HEIGHT]=0;o[4]=1;o[3]=0;o[7]=0;o[GroundEffects.LIGHT]=1;
    return o;
  }

  // Ground emission direction and seeded scatter never change between frames.
  // Same float expressions as the original hot loop, computed once.
  private static final int STAR_COUNT=320,STATION_COUNT=12;
  private static final float[] ANGLE_SIN=new float[STAR_COUNT],ANGLE_COS=new float[STAR_COUNT],
      HEART_COS3=new float[STAR_COUNT],HEART_COS4=new float[STAR_COUNT];
  private static final float[][] SEED=new float[STATION_COUNT][STAR_COUNT],SCATTER=new float[STATION_COUNT][STAR_COUNT];
  static{
    for(int i=0;i<STAR_COUNT;i++){
      float angle=i*2.399963f;
      ANGLE_SIN[i]=(float)Math.sin(angle);ANGLE_COS[i]=(float)Math.cos(angle);
      HEART_COS3[i]=(float)Math.cos(3*angle);HEART_COS4[i]=(float)Math.cos(4*angle);
      for(int station=0;station<STATION_COUNT;station++){
        int hash=(i+station*353+1)*0x45d9f3b;
        hash=(hash^(hash>>>16))*0x45d9f3b;
        SEED[station][i]=(hash>>>16)/65536f;
        SCATTER[station][i]=(hash&65535)/65536f;
      }
    }
  }

  final Show s;
  final int bits,pattern;
  final float range,scale,period;
  final Station[] stations=new Station[12];
  int wave;
  float next=.08f;
  GroundShow(Show show){
    s=show;bits=mask(s.opt);range=range(s.opt);scale=scale(s.opt);
    pattern=Observation.value(s.opt,PATTERN,0,6);
    period=s.opt[4]==0?5.6f:s.opt[4]==2?3.65f:4.55f;
    for(int i=0;i<stations.length;i++)stations[i]=new Station();
  }
  void frame(float now){
    if(now>=next){
      int p=pattern==5?new int[]{0,1,3,2,4,2}[wave%6]:pattern;
      int count=p==0?1:p==1?2:3+GroundEffects.density(s.opt)*2;
      if(p==4)count+=3;
      int first=wave;
      for(int i=0;i<count;i++){
        float u=i-(count-1)*.5f;
        double angle=s.heading+(p==4?i*Math.PI*2/count:Math.atan2(u*6*scale,range));
        float at=now+(p==1?i*.76f:p==3?i*.15f:0);
        stations[i].begin(pick(bits,first+(p==2||p==3?0:i)),at,angle,i,p==4);
      }
      wave++;next=now+period;
    }
    for(Station station:stations)if(station.start>=0)station.draw(now);
  }

  final class Station {
    float x,y,z,right,forward,start=-1,distance;
    int kind,index,cue;
    void begin(int id,float t,double bearing,int station,boolean ring){
      // Ground layout has its own explicit ring, independent of aerial coverage.
      bearing=Observation.bearing(s.opt,s.heading,bearing,ring);
      right=(float)Math.cos(bearing);forward=(float)Math.sin(bearing);
      x=range*forward;y=range*right;z=Observation.relativeGround(s.opt,x,y,s.heading);
      distance=(float)Math.sqrt(range*range+z*z);
      kind=id;index=station;cue=0;start=t;
    }
    void sound(float now,float age){
      int family=kind/4;
      float interval=family==5?.115f:family==4?.52f:kind==3?.29f:.68f;
      if(age>=3.12f||age<cue*interval)return;
      cue=(int)(age/interval)+1;
      int id=family==5?Mix.ATTACK+12:family==4?Mix.ATTACK+3:family==2?8:family==3?19:kind==3?21:18;
      float pan=(s.m[0]*x+s.m[3]*y+s.m[6]*z)/distance;
      float gain=s.volume*(family==5?.32f:family==4?.39f:.23f)
          *Math.min(1,(float)Math.sqrt(35/distance))/(pattern==0?1:1.75f);
      float t=AudioTiming.at(s.opt,now,distance);
      if(Mix.field(s.opt))id=FieldAudio.ground[kind];
      s.audioCue(t,id,gain,s.fx<0?-pan:pan,.84f+.037f*((kind+index+cue*3)%10));
      if(kind==19)s.audioCue(t+.36f,Mix.field(s.opt)?FieldAudio.BOOM:Mix.ATTACK+2,gain*.8f,s.fx<0?-pan:pan,1.12f);
    }
    void draw(float now){
      float age=now-start;
      if(age<0||age>4.1f)return;
      if(s.volume>0&&s.sound!=null)sound(now,age);
      float fade=Math.min(1,(4.1f-age)*1.35f);
      int tint=s.opt[3]==0?colors[kind%6]:Show.colors[s.opt[3]-1];
      if(GroundEffects.light(s.opt))s.dot(x,y,z+.28f*scale,3.8f*scale,tint,.19f*fade,1);
      if(s.smokeMode>0 && GroundEffects.smoke(s.opt))
        for(int j=0;j<(s.smokeMode==2?6:3);j++){
          float u=(age+j*.43f)%2.6f;
          s.cloud(x+s.wind*u*.48f,y,z+scale*(.6f+u*1.2f),scale*(2+u*1.7f),0xcbb9ac,
            fade*.105f*(1-u/2.6f),j*.17f);
        }
      int n=s.quality==Quality.LOW?108:s.quality==Quality.HIGH?320:200;
      int trails=s.quality==Quality.LOW?2:3+s.opt[5];
      for(int i=0;i<n;i++){
        float seed=SEED[index][i],scatter=SCATTER[index][i];
        float emission=(float)Math.floor((age-seed)*1.0)+seed;
        if(emission<0||emission>3.15f)continue;
        float u=ANGLE_SIN[i],v=ANGLE_COS[i];
        float k=(i%7-3)/3f, spin=emission*6.8f+(i%2)*3.141593f;
        int col=tint;
        if(s.opt[3]==0){
          if(kind==0||kind==12||kind==15||kind==25||kind==23)col=colors[0];
          if(kind==1||kind==13||kind==22||kind==24)col=colors[1];
          if(kind==2||kind==16)col=colors[(int)(emission*2)%6];
          if(kind==18||kind==26||kind==31)col=colors[i%6];
          if(kind==20||kind==21)col=0xff4024;
        }
        for(int j=0;j<trails;j++){
          float t=age-emission-j*.021f;
          if(t<0)break;
          float a=0,b=0,h=0,alpha=1-t*t;
          float q=t*(1.75f-.75f*t),r=4.5f*q;
          switch(kind){
            case 0:case 1:case 2:case 3:
              float width=kind==1?4:kind==2?2.6f:1.7f;
              a=u*width*q;b=v*width*q;
              h=(kind==2?6+3*(float)Math.sin(emission*5):9)*(1-.36f*scatter)*q-2*t*t;
              if(kind==3&&t>.6f){a+=v*(t-.6f)*3;alpha*=i%3==0?2:.35f;}
              break;
            case 4:case 5:case 6:case 7:
              float dir=kind==4?k:kind==5?(i%2==0?-1:1):kind==6?(float)Math.sin(emission*3):k;
              a=(kind==5?-2.7f*dir:0)+dir*6*q+.26f*u*t;
              h=(8-3*dir*dir+v*.45f)*q;
              if(kind==7)h*=.63f+.36f*(float)Math.cos(5*emission-k*3);
              break;
            case 8:case 9:case 10:case 11:
              float rot=kind==9&&i%3==0?-spin:spin;
              float rad=(kind==9?1.65f:3.25f)*(.33f+.67f*q);
              a=(float)Math.cos(rot)*rad+(kind==9?(i%3==0?-2:2):0);
              float turn=(float)Math.sin(rot)*rad;
              if(kind<10)h=3.5f+turn-.3f*t*t;
              else{b=turn;h=kind==10?.18f+.75f*t:1+emission*1.8f+t*1.4f;
                if(kind==10)a+=2*(float)Math.sin(emission*3);}
              break;
            case 12:case 13:case 14:
              a=(kind==13?6:4)*u+(kind==14?4*t:0);b=.25f*v;
              h=8.6f-(6.5f+scatter*2)*t*t;
              if(kind==13)alpha*=.5f+.5f*Math.abs(v);
              break;
            case 15:a=7*u*q;b=v*2*t;h=(24-6*scatter)*t-18*t*t;break;
            case 16:case 17:case 18:case 19:
              float phase=(age-j*.021f)% .52f;
              float f=phase/.52f;
              if(age-j*.021f>=3.12f)continue;
              float tail=scatter*scatter;
              f*=1-tail*.88f;
              a=kind==18?u*4*f:kind==17?k*3*f:(float)Math.sin((int)(age/.52f)*2.2)*1.8f;
              h=f*9;
              if(kind==19&&phase>.36f){float radius=(phase-.36f)*16*(1-.55f*tail);a+=u*radius;h=6.2f+v*radius;}
              else {a+=u*.17f;h+=v*.19f;}
              alpha*=(kind==16?.46f:.92f)*(1-.85f*tail);
              break;
            case 20:case 21:case 22:case 23:
              float flash=(age-j*.021f)%.115f/.115f;
              a=kind==20?2*k:kind==21?8*(age/3.15f-.5f):kind==22?u*4:0;
              if(age-j*.021f>=3.105f)continue;
              flash*=.18f+.82f*scatter;
              a+=u*flash*(kind==23?3:1);
              h=(kind==23?3:kind==22?2.1f+1.6f*v:.75f)+v*flash*(kind==23?2.8f:.7f);
              alpha*=(1-flash*.85f)*.52f;break;
            case 24:a=3*(float)Math.sin(emission*2.2f)+u*t;h=4+2*(float)Math.cos(emission*2.2f)+v*t;break;
            case 25:a=k*r*.66f+u*.45f*t;h=q*(7-2*Math.abs(k))+v*.6f*t;break;
            case 26:a=u*(2+1.6f*(float)Math.cos(4*emission));h=4+v*2+Math.abs(a)*.45f;break;
            case 27:a=u*(2.6f-.55f*t);h=4+emission+Math.abs(v)*1.7f-3*t;break;
            case 28:a=3.6f*u*u*u;h=4+.23f*(13*v-5*(2*v*v-1)-2*HEART_COS3[i]-HEART_COS4[i]);break;
            case 29:a=u*r;h=4+v*r*.8f;break;
            case 30:a=(float)Math.cos(spin)*r*.65f;b=(float)Math.sin(spin)*r*.65f;h=emission*2.3f+t;break;
            default:a=5*u;h=Math.abs(v)*(5+i%6*.36f);break;
          }
          if(h<0)continue;
          float jitter=(scatter-.5f)*t;
          a+=s.wind*.07f*t*t+jitter*(kind<16?1.1f:.23f);
          h=Math.max(0,h+jitter*.54f);
          float px=x+scale*(a*right+b*forward),py=y+scale*(-a*forward+b*right),pz=z+scale*h;
          float bright=alpha*fade*(j==0?1:.52f/j)*(.55f+.45f*Math.abs(v));
          s.dot(px,py,pz,scale*(j==0?.185f:.108f),col,bright,0);
          if(j==0&&i%3==0)s.dot(px,py,pz,scale*.78f,col,bright*.22f,1);
        }
      }
    }
  }
}
