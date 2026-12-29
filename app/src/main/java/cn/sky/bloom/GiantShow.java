package cn.sky.bloom;

/** Original virtual, single-event visual choreography. No physical devices,
 * materials, or firing instructions. Positions are synthetic scene units. */
final class GiantShow {
  static final int KEY=54,SIZE=55,MODE=56,COLOR=57,TAIL=58,RANGE=59,GAP=60,MASK=61,LAYOUT=63,SPARKS=64,PREVIEW_BASE=1000;
  static final String[] layouts={"随机轮放","同时齐放"};
  static final String[] densities={"稀疏 · 50%","较少 · 75%","标准 · 100%","密集 · 150%","繁星 · 200%"};
  static final int[] percent={50,75,100,150,200};
  static boolean simultaneous(int[] o){
    return Observation.value(o,LAYOUT,0,2)==1&&Integer.bitCount(pool(o))>1;
  }
  static String modeName(int[] o,int index){
    if(simultaneous(o)&&index<2)return index==0?"仅巨型 · 齐放一轮":"混放 · 只加入一轮";
    return modes[index];
  }
  static final double PITCH=Math.toRadians(34);
  static final String[] sizes={"三尺玉风格","四尺玉风格","超巨型 · 虚拟","五尺玉风格","八尺玉 · 幻想"};
  static final String[] modes={"独放一发","混放 · 只加入一发","混放 · 每 24 秒","混放 · 每 40 秒","仅巨型 · 自定义间隔","混放 · 自定义间隔"};
  static final String[] colors={"花型原色","琥珀金","绯红","冰蓝","银白","薰衣草","翡翠","暖白"};
  static final String[] tails={"轻盈","自然","绵长","长瀑"};
  static int mode(int[] o){return Observation.value(o,MODE,0,modes.length);}
  static boolean solo(int[] o){return active(o)&&(mode(o)==0||mode(o)==4);}
  static boolean mixed(int[] o){return active(o)&&!solo(o);}
  static float interval(int[] o){return mode(o)>=4?gap(o):mode(o)==2?24:mode(o)==3?40:Float.POSITIVE_INFINITY;}
  static int gap(int[] o){return 4+Observation.value(o,GAP,8,117);}
  static int minStep(int[] o){return new int[]{1,5,11,8,16}[size(o)];}
  static int meters(int[] o){
    int step=Observation.value(o,RANGE,0,114);
    return step==0?0:175+25*Math.max(step,minStep(o));
  }
  static String distanceLabel(int[] o){return meters(o)==0?"自动构图":meters(o)+" 米";}
  static int pool(int[] o){
    if(!active(o))return 0;
    int bit=1<<(kind(o)-1);
    return o.length>MASK && (o[MASK]&bit)!=0?o[MASK]&0x3fffffff:bit;
  }
  static String label(int[] o){
    int n=Integer.bitCount(pool(o));
    return n>1?(simultaneous(o)?"巨型齐放 · ":"巨型轮放 · ")+n+" 种":names[kind(o)];
  }
  static boolean stopAfterOne(int[] o){return solo(o)&&mode(o)==0;}
  static final String[] names={"关闭 · 普通烟花","金丝大菊","赤金大菊","彩变牡丹","锦冠金柳","银冠垂柳","双重花芯","三重花芯","五重花芯","万华镜彩芯","黄金千轮","缤纷千轮","金柳千轮二段","黄金垂帘紫花","银露闪烁","细浪金穗","彩环覆轮","巨型星环","巨型棕榈",
      "银龙黄金帘","黄金千轮双绽","红芯银冠","蓝芯锦菊","双色半割","交错双环",
      "三重星轨","万花锦伞","金雨蜂群","渐变霓虹菊","十字星裂","八尺幻境"};
  static final String[] notes={"普通模式保留你原来的燃放设置。","圆形金色大轮，光迹向外铺开，徐徐落下。","金红交替的菊形大轮，外圈余光较长。","饱满彩色光点，少尾迹，颜色随绽放渐变。","金色长尾如瀑布下垂，慢慢熄灭。","银白长光丝像垂柳一样落下。","内外两层圆形，颜色清晰分开。","三个同心层次依次显现，保留外圈光尾。","多层同心彩色花芯，逐层展开。","花芯呈彩色簇团，外围为大轮。","金色小花在大轮中密集开放。","不同颜色小花同时展开，形成壮观的彩色花海。","金色大轮后，内部小花接连绽放。","金色垂帘包围紫色小花，兼有余辉。","银白光点在大轮中闪烁，末端微光淡去。","金光细碎闪动，逐渐垂落。","彩色外环与内圈形成清楚的边缘。","巨大的倾斜光环围绕中央星团。","金色粗光枝从中心向外伸展，如棕榈叶。",
      "银色升空，外层金帘下垂，内层浮现紫色碎花。","金色大轮中，两批小花先后绽放。","深红内芯衬托银色下垂长尾。","冰蓝内芯与外层锦金大菊同时显现。",
      "球面分为红蓝两半，随角度显出分界。","两枚倾角相反的星环穿过中央光球。","三道彩色星轨沿不同轴线交错。","上半球金伞展开，细丝逐渐落下。",
      "金色蜂群在外沿分散游动。","大菊从花心向外依次变色。","大轮边缘的小星团分裂成十字。","幻想花型，五重彩芯、金色天幕与延迟星雨。"};
  static boolean active(int[] o){return kind(o)>0;}
  static int kind(int[] o){return Observation.value(o,KEY,0,names.length);}
  static int size(int[] o){return Observation.value(o,SIZE,1,sizes.length);}
  static boolean previewID(int id){return id>PREVIEW_BASE&&id<PREVIEW_BASE+names.length;}
  static int[] preview(int[] src,int id){
    int[] o=java.util.Arrays.copyOf(src,Math.max(src.length,TAIL+1));
    if(src.length<=Show.TRAIL_DENSITY_KEY)o[Show.TRAIL_DENSITY_KEY]=2;
    if(src.length<=Show.ASCENT_LENGTH_KEY)o[Show.ASCENT_LENGTH_KEY]=1;
    if(src.length<=Show.ASCENT_WIDTH_KEY)o[Show.ASCENT_WIDTH_KEY]=1;
    if(src.length<=Show.ASCENT_DENSITY_KEY)o[Show.ASCENT_DENSITY_KEY]=2;
    if(o.length>MASK)o[MASK]=0;
    o[MODE]=0;o[TAIL]=Observation.value(src,TAIL,1,4);o[KEY]=id-PREVIEW_BASE;o[SIZE]=size(src);o[6]=0;o[10]=0;o[18]=0;o[Opening.KEY]=0;
    return o;
  }
  final Show s;
  final int kind,quality,count,layerCount,clusters,slot,batch,pointBudget,ascentColor;
  final float start,burst,life,radius,distance,x,y,z,ground;
  final float[] coords,layer,seed,offset;
  final float[] basis;
  final boolean willow,peony,strobe,cluster;
  boolean launched,reported,secondary;
  final int[] palette={0xffbe67,0xff565b,0x82aeff,0xffefca,0xc69aff,0x55eab1};
  static float noise(int i){return Opening.noise(i);}
  static float clamp(float v){return Math.max(0,Math.min(1,v));}
  GiantShow(Show s,float start,int selected,int slot,int batch){
    this.slot=slot;this.batch=batch;
    this.s=s;this.start=start;kind=selected;quality=s.quality;
    willow=kind==4||kind==5||kind==12||kind==13||kind==15||kind==18||kind==19||kind==21||kind==26||kind==30;
    peony=kind==3;strobe=kind==14||kind==15;cluster=kind>=9&&kind<=13||kind==19||kind==20||kind==29;
    layerCount=kind==30?5:kind==24||kind==25?3:kind==21||kind==22?2:kind==6?2:kind==7?3:kind==8?5:kind==16?2:kind==17?2:1;
    clusters=cluster?(kind==20?48:kind==29?24:36):0;
    radius=new float[]{170,260,390,330,510}[size(s.opt)]; // virtual scene scale, not physical specifications
    float angular=Math.max(.8f,Math.max(Math.abs(s.fx),Math.abs(s.fy)));
    float fill=new float[]{.62f,.73f,.83f,.79f,.94f}[size(s.opt)];
    // Frame a small group as an arc. Larger selections wrap into elevated rows.
    // Keep positions fixed in world space after launch, including at manual distances.
    double pitch=mixed(s.opt)?Math.max(Math.toRadians(24),Show.elevation(s.opt)):PITCH;
    double heading=s.heading;
    if(batch>1){
      int rows=(batch+5)/6,cols=(batch+rows-1)/rows,row=slot/cols;
      int inRow=Math.min(cols,batch-row*cols);
      double side=slot%cols-(inRow-1)*.5;
      double half=Math.atan(1/Math.max(.6f,Math.abs(s.fx)));
      double stride=Math.min(.55,half*1.18/Math.min(2,Math.max(1,inRow-1)));
      double center=Math.min(Math.toRadians(70),pitch);
      heading+=side*stride/Math.max(.48,Math.cos(center));
      pitch=Math.max(.26,Math.min(1.42,center+(row-(rows-1)*.5)*.29+(slot%2==0?.047:-.047)));
      fill=Math.min(fill,(float)(angular*Math.tan(stride*.54)));
    }
    distance=meters(s.opt)>0?meters(s.opt):radius*(float)Math.sqrt(1+Math.pow(angular/fill,2));
    basis=Show.upright(heading,pitch);
    x=-basis[2]*distance;y=-basis[5]*distance;z=-basis[8]*distance;
    ground=Math.min(z-radius*.12f,Observation.relativeGround(s.opt,x,y,s.heading));
    burst=start+2.8f;
    life=willow?10.2f:cluster?9.0f:peony?6.8f:8.0f;
    int base=quality==Quality.LOW?520:quality==Quality.HIGH?1800:1050;
    int density=Observation.value(s.opt,SPARKS,2,densities.length);
    int rounds=Math.min(4,(int)Math.ceil(13.5/GiantShow.interval(s.opt)));
    pointBudget=(mixed(s.opt)?30000:64000)/Math.max(1,rounds)/batch;
    // Scale the base equally across all densities, leaving room for tails.
    count=Math.min(base,pointBudget/4)*percent[density]/100;
    coords=new float[count*3];offset=new float[count*3];layer=new float[count];seed=new float[count];
    for(int i=0;i<count;i++){
      int j=i*3,group=layerCount==1?0:i%layerCount;
      int k=i/layerCount,m=(count+layerCount-1-group)/layerCount;
      float h=Math.max(-1,Math.min(1,1-2*(k+.5f)/m+(noise(i*7+4)-.5f)*.027f));double a=k*2.39996322973+group*.7+(noise(i*13+8)-.5)*.11;
      float ring=(float)Math.sqrt(Math.max(0,1-h*h));
      float scale=(1-group*(.78f/layerCount))*(.95f+.05f*noise(i*11+3));
      float u=ring*(float)Math.cos(a),v=ring*(float)Math.sin(a);
      coords[j]=u*scale;coords[j+1]=v*scale;coords[j+2]=h*scale;
      layer[i]=group;seed[i]=noise(i+kind*971);
      if(cluster){
        int c=i%clusters;int local=i/clusters;
        float cy=1-2*(c+.5f)/clusters,cr=(float)Math.sqrt(Math.max(0,1-cy*cy));
        double ca=c*2.39996322973;
        offset[j]=cr*(float)Math.cos(ca)*.77f;offset[j+1]=cr*(float)Math.sin(ca)*.77f;offset[j+2]=cy*.77f;
        int n=(count+clusters-1-c)/clusters;
        float lz=1-2*(local+.5f)/Math.max(1,n);
        float lr=(float)Math.sqrt(Math.max(0,1-lz*lz));
        double la=local*2.39996322973+c*.9;
        coords[j]=.18f*lr*(float)Math.cos(la);coords[j+1]=.18f*lr*(float)Math.sin(la);coords[j+2]=.18f*lz;
        if(kind==29){
          float r=.08f+.14f*noise(i+123);
          coords[j]=local%2==0?(local%4==0?r:-r):0;
          coords[j+1]=0;coords[j+2]=local%2==1?(local%4==1?r:-r):0;
        }
        if(kind==9||kind==12||kind==13||kind==19||kind==20){ // one continuous visual event: outer ring plus inner blossoms
          if(kind==9){offset[j]*=.58f;offset[j+1]*=.58f;offset[j+2]*=.58f;}
          if((i/clusters)%3==0){offset[j]=offset[j+1]=offset[j+2]=0;coords[j]=u;coords[j+1]=v;coords[j+2]=h;layer[i]=1;}
        }
      }
      if(kind==17){ // ring and central sphere, both part of the same event
        if(group==0){coords[j]=(float)Math.cos(a);coords[j+1]=(float)Math.sin(a)*.12f;coords[j+2]=(float)Math.sin(a)*.69f;}
        else{coords[j]*=.43f;coords[j+1]*=.43f;coords[j+2]*=.43f;}
      }
      if(kind==24||kind==25){
        if(kind==24&&group==2){
          coords[j]*=.6f;coords[j+1]*=.6f;coords[j+2]*=.6f;
        }else{
          double tilt=kind==24?(group==0?.58:-.58):group*Math.PI/3;
          float cx=(float)Math.cos(a),sy=(float)Math.sin(a);
          coords[j]=(float)(cx*Math.cos(tilt)-sy*.34*Math.sin(tilt));
          coords[j+1]=sy*.38f;
          coords[j+2]=(float)(cx*Math.sin(tilt)+sy*.34*Math.cos(tilt));
        }
      }
      if(kind==26)coords[j+2]=Math.abs(h)*.77f;
      if(kind==30&&group>0){coords[j]*=.85f;coords[j+1]*=.85f;coords[j+2]*=.85f;}
      if(kind==18){
        float spoke=((i%13)/12f-.5f)*2.4f,extent=.38f+.62f*noise(i+17);
        coords[j]=(float)Math.sin(spoke)*extent;coords[j+1]=.30f*h*extent;
        coords[j+2]=(.20f+.66f*(float)Math.cos(spoke))*extent;
      }
    }
    s.totalShells++;
    int follow=0xffab58;
    if(s.ascentColorMode==Show.ASCENT_FOLLOW&&count>0){
      // The first outer-layer spark is a real color from this virtual bloom.
      // Preserve all independent colors of the multicolored giant itself.
      boolean explicit=Observation.value(s.opt,COLOR,0,colors.length)!=0;
      follow=color(0,0);
      CinematicGiant.Frame film=CinematicGiant.forExisting(this,s.cinema.enabled,burst);
      if(film.active){follow=s.cinema.color(follow,0,explicit);
        if(s.cinema.palette==CinematicPalette.ORIGINAL)follow=film.sparkColor(follow,explicit,0);}
    }
    ascentColor=s.ascentColorMode==Show.ASCENT_ORIGINAL?0:s.ascentColor(s.ascentColorMode,
        s.totalShells^((long)Float.floatToIntBits(start)<<32)^0x1d60ccefL,follow);
  }
  int color(int i,float age){
    int custom=Observation.value(s.opt,COLOR,0,colors.length);
    if(custom>0)return Show.colors[custom-1];
    int l=(int)layer[i];
    if(kind==19)return l==1?palette[0]:palette[4];
    if(kind==20)return i%2==0?0xffb141:0xffec96;
    if(kind==21)return l==0?palette[3]:palette[1];
    if(kind==22)return l==0?palette[0]:palette[2];
    if(kind==23)return coords[3*i]<0?palette[1]:palette[2];
    if(kind==26||kind==27)return palette[0];
    if(kind==28)return palette[(int)(age*5+seed[i]*1.25f)%6];
    if(kind==30)return l==0?palette[0]:palette[l];
    if(kind==1||kind==4||kind==10||kind==15||kind==18)return palette[0];
    if(kind==2)return seed[i]<.45f?palette[1]:palette[0];
    if(kind==5||kind==14)return palette[3];
    if(kind==9||kind==12||kind==13)return l==1?palette[0]:kind==13?palette[4]:kind==12?palette[0]:palette[(i%clusters)%palette.length];
    if(kind==3)return palette[((int)(seed[i]*6)+(int)(age*3))%palette.length];
    return palette[(cluster?i%clusters:l+kind)%palette.length];
  }
  String guideText(float now,float[] pose,boolean dragging){
    if(now>=burst+life)return "";
    double pitch=Math.toDegrees(Math.asin(Math.max(-1,Math.min(1,-pose[8])))),diff=Math.toDegrees(PITCH)-pitch;
    if(Math.abs(diff)<5)return now<burst?"保持这个角度，巨型烟花即将绽放":"";
    if(diff>0)return dragging?"↑ 向上滑动，观看巨型烟花":"↑ 抬高手机，观看巨型烟花";
    return dragging?"↓ 稍向下滑动":"↓ 稍微降低手机";
  }
  float finishTime(){return burst+life+.5f;}
  float endTime(){return Math.max(finishTime(),AudioTiming.at(s.opt,burst,distance)+(Mix.field(s.opt)?10.8f:1.8f));}
  float rise(float now){float u=clamp((now-start)/(burst-start));return ground+(z-ground)*(u*(1.5f-.5f*u));}
  /** Read the existing virtual gold-crown branch head for a matched display QA ROI.
   * No copy of the event, no random calls and no new trajectory. Other kinds
   * deliberately do not expose a sample. */
  boolean displayHead(int index,float now,float[] out){
    if(kind!=4||index<0||index>=count||out==null||out.length<3)return false;
    float q=now-burst,individualLife=life*(.82f+.17f*seed[index]);
    if(!(q>=0&&q<individualLife))return false;
    int k=index*3;
    float rate=1.28f*(.90f+.20f*seed[index]),progress=1-(float)Math.exp(-q*rate);
    float ox=offset[k]*progress+coords[k]*progress,
        oy=offset[k+1]*progress+coords[k+1]*progress,oz=offset[k+2]*progress+coords[k+2]*progress;
    float u=q/life,fall=.28f*u+.56f*u*u*(.78f+.44f*seed[index]);
    out[0]=x+radius*(basis[0]*ox+basis[3]*oy)+s.wind*q*.4f;
    out[1]=y+radius*(basis[3]*ox-basis[0]*oy);
    out[2]=z+radius*(oz-fall);
    return out[2]>=ground;
  }

  void draw(float now){
    CinematicGiant.Frame film=CinematicGiant.forExisting(this,s.cinema.enabled,now);
    boolean filmColor=Observation.value(s.opt,COLOR,0,colors.length)!=0;
    boolean paletteChosen=s.cinema.palette!=CinematicPalette.ORIGINAL;
    boolean field=Mix.field(s.opt);
    float pan=FieldAudio.spread((s.m[0]*x+s.m[3]*y+s.m[6]*z)/distance,s.fx);
    float gain=s.volume*Math.min(1.2f,(float)Math.sqrt(900/Math.max(1,distance)));
    // Use different field takes on the two sides to avoid a one-sided mono duplicate.
    boolean primary=slot==batch/2;
    if(batch>1)gain*=primary?.91f:.67f/(float)Math.sqrt(batch-1);
    if(!launched){
      launched=true;
      s.audioCue(AudioTiming.at(s.opt,now,distance),field?(primary?FieldAudio.GIANT_RISE:FieldAudio.LIFT):FlowerAudio.get(1).lift,gain*.68f,pan,1);
    }
    if(now<burst){
      float span=.68f,fade=Math.min(1,(burst-now)/.23f);
      int n=quality==Quality.LOW?18:32;float step=span/n;
      for(int i=0;i<n;i++){
        float t=now-i*step;if(t<start)break;
        float p=rise(t),prev=rise(Math.max(start,t-step));if(p-ground<6&&!s.supported(x,y,ground))break;
        float width=Math.min(5,1.5f+distance/800)*1.65f,energy=fade*1.12f*(1-i/(float)n)*1.1f;
        boolean preserve=filmColor||s.ascentColorMode!=Show.ASCENT_ORIGINAL;
        int tint=s.ascentColorMode==Show.ASCENT_ORIGINAL?(kind==19?0xe3f4ff:0xffab58):ascentColor;
        if(film.active){
          energy*=film.ascentGain;tint=s.cinema.color(tint,0,preserve);
          if(!paletteChosen)tint=film.coreColor(tint,preserve);
          if(i>0){
            CinematicTrail.sample(true,CinematicTrail.Style.ASCENT,i/(float)n,t,
                CinematicStyle.id(start,0,i),width,energy,tint,s.cinema.cool(tint,preserve),
                preserve,s.wind/5f,0,.22f,s.cinema.trail);
            width=s.cinema.trail.width;energy=s.cinema.trail.intensity;tint=s.cinema.trail.rgb;
          }
        }
        s.stroke(x,y,p,width,tint,energy,0,0,0,p-prev);
      }
      return;
    }
    if(!reported){reported=true;s.audioCue(AudioTiming.at(s.opt,now,distance),field?(primary?FieldAudio.GIANT_BLOOM:slot%2==0?FieldAudio.HEAVY:FieldAudio.BOOM):1,gain*1.25f,pan,field?1:.88f);}
    float t=now-burst;if(t>life)return;
    if(field&&!secondary&&t>=.80f&&(cluster||kind==30)){
      secondary=true;
      s.audioCue(AudioTiming.at(s.opt,now,distance),FieldAudio.GIANT_ROLL,gain*.65f,pan,1);
    }
    float flash=(float)Math.exp(-t*9);
    int halo=0xffd19b,core=0xffe9cd;
    if(film.active){
      flash*=film.coreGain;halo=s.cinema.color(halo,0,filmColor);core=s.cinema.color(core,0,filmColor);
      if(!paletteChosen){halo=film.coreColor(halo,filmColor);core=film.coreColor(core,filmColor);}
      if(s.smokeMode>0&&flash>.015f&&s.cinema.lightCount<CinematicSmoke.MAX_LIGHTS)
        s.cinema.lights[s.cinema.lightCount++]=new CinematicSmoke.Light(x,y,z,halo,flash,radius);
    }
    s.dot(x,y,z,radius*.28f,halo,.75f*flash,1);
    s.dot(x,y,z,radius*.065f,core,2.4f*flash,0);
    if(s.smokeMode>0&&t>0){
      float opacity=(s.smokeMode==2?.11f:.07f)*(1-t/life);
      if(film.active)s.cinemaCloud(x+s.wind*t*.40f,y,z-radius*.06f*t/life,radius*(.20f+.45f*t/life),
          0xb39b91,opacity,.5f,t,life,false,0x535963);
      else s.cloud(x+(s.wind*t*.40f),y,z-radius*.06f*t/life,radius*(.20f+.45f*t/life),0xb39b91,opacity,.5f);
    }
    int samples=peony?0:Math.min(28,(quality==Quality.LOW?6:quality==Quality.HIGH?16:11));
    samples=Math.min(samples,Math.max(1,pointBudget/count-1));
    float span=(willow?2.15f:.75f)*Show.lengthFactor(Observation.value(s.opt,TAIL,1,tails.length));
    for(int i=0;i<count;i++){
      int k=i*3;float delay=cluster&&offset[k]*offset[k]+offset[k+1]*offset[k+1]+offset[k+2]*offset[k+2]>.1f?.80f+(i%clusters)*.019f:0;
      if(kind==20&&delay>0)delay=.8f+(i%2)*1.08f+.14f*seed[i];
      if(kind==30&&layer[i]>0)delay=.42f*layer[i];
      float individualLife=life*(.82f+.17f*seed[i]);
      if(t>=individualLife)continue;
      float history=film.active?CinematicTrail.historySpan(CinematicTrail.Style.GIANT_CROWN,span,
          Math.max(0,t-delay),true):span;
      for(int j=0;j<=samples;j++){
        float q=t-j*history/Math.max(1,samples);if(q<0)break;
        float rate=(peony?1.7f:1.28f)*(.90f+.20f*seed[i]);
        float progress=1-(float)Math.exp(-q*rate);
        float local=q<delay?0:1-(float)Math.exp(-(q-delay)*1.9f);
        float ox=offset[k]*progress+coords[k]*(delay==0?progress:local),oy=offset[k+1]*progress+coords[k+1]*(delay==0?progress:local),oz=offset[k+2]*progress+coords[k+2]*(delay==0?progress:local);
        if(delay>0&&q<delay){if(j>0)continue;if(q<.04f)continue;}
        float u=q/life;float fall=willow?.28f*u+.56f*u*u*(.78f+.44f*seed[i]):.19f*u*u;
        if(kind==27){
          float drift=.062f*clamp((q-.6f)*.9f);
          ox+=drift*(float)Math.cos(q*4+seed[i]*132);
          oz+=drift*(float)Math.sin(q*5+seed[i]*132);
        }
        if(kind==30&&delay>0&&q<delay)continue;
        float px=x+radius*(basis[0]*ox+basis[3]*oy)+s.wind*q*.4f,py=y+radius*(basis[3]*ox-basis[0]*oy),pz=z+radius*(oz-fall);
        // Coordinates above use one fixed orientation. Rotation/zoom only project them.
        if(pz<ground)continue;
        float age=clamp(t/individualLife),edge=1-j/(float)Math.max(1,samples);float v=(1-age)*(.15f+.85f*edge*edge)*(.72f+.28f*seed[i]);
        if(strobe)v*=.25f+.75f*Math.abs((float)Math.sin(q*17+seed[i]*68));
        if(j>0)v*=.63f;
        float size=Math.min(4.5f,1+distance/900)*(j==0?2.35f:1.45f);
        int c=color(i,age);
        float energy=v*(j==0?2.1f:1.22f);
        if(film.active){
          float tip=j/(float)Math.max(1,samples);long id=CinematicStyle.id(start,seed[i],i);
          energy*=j==0?film.head(seed[i]):film.trail(tip);
          // The secondary accent re-lights a stable subset of existing branch
          // heads. No extra points; the small local accent is bounded and
          // follows the authored envelope, not camera time or frame index.
          if(j==0&&CinematicStyle.relightBranch(i,seed[i]))
            energy*=CinematicStyle.branchAccent(t/life);
          c=s.cinema.color(c,age,filmColor);
          if(!paletteChosen)c=film.sparkColor(c,filmColor,tip);
          if(j>0){
            CinematicTrail.sample(true,CinematicTrail.Style.GIANT_CROWN,tip,q,id,size,energy,c,
                s.cinema.cool(c,filmColor),filmColor,s.wind/5f,0,.75f,s.cinema.trail);
            px+=basis[0]*s.cinema.trail.offsetX;py+=basis[3]*s.cinema.trail.offsetX;pz+=s.cinema.trail.offsetY;
            size=s.cinema.trail.width;energy=s.cinema.trail.intensity;c=s.cinema.trail.rgb;
          }
        }
        float speed=radius*(j==0?.045f:history/Math.max(1,samples)*.76f)*(delay==0?rate*(1-progress):q<delay?0:1.9f*(1-local));
        s.stroke(px,py,pz,size,c,energy,0,
            peony?0:speed*(basis[0]*coords[k]+basis[3]*coords[k+1]),peony?0:speed*(basis[3]*coords[k]-basis[0]*coords[k+1]),
            peony?0:speed*coords[k+2]-radius*.012f*q/life);
      }
    }
  }
}
