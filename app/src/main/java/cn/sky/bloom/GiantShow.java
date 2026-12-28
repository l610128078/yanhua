package cn.sky.bloom;

/** Original virtual, single-event visual choreography. No physical devices,
 * materials, or firing instructions. Positions are synthetic scene units. */
final class GiantShow {
  static final int KEY=54,SIZE=55,PREVIEW_BASE=1000;
  static final double PITCH=Math.toRadians(34);
  static final String[] sizes={"三尺玉风格","四尺玉风格","超巨型 · 虚拟"};
  static final String[] names={"关闭 · 普通烟花","金丝大菊","赤金大菊","彩变牡丹","锦冠金柳","银冠垂柳","双重花芯","三重花芯","五重花芯","万华镜彩芯","黄金千轮","缤纷千轮","金柳千轮二段","黄金垂帘紫花","银露闪烁","细浪金穗","彩环覆轮","巨型星环","巨型棕榈"};
  static final String[] notes={"普通模式保留你原来的燃放设置。","圆形金色大轮，光迹向外铺开，徐徐落下。","金红交替的菊形大轮，外圈余光较长。","饱满彩色光点，少尾迹，颜色随绽放渐变。","金色长尾如瀑布下垂，慢慢熄灭。","银白长光丝像垂柳一样落下。","内外两层圆形，颜色清晰分开。","三个同心层次依次显现，保留外圈光尾。","多层同心彩色花芯，逐层展开。","花芯呈彩色簇团，外围为大轮。","金色小花在大轮中密集开放。","不同颜色小花同时展开，形成壮观的彩色花海。","金色大轮后，内部小花接连绽放。","金色垂帘包围紫色小花，兼有余辉。","银白光点在大轮中闪烁，末端微光淡去。","金光细碎闪动，逐渐垂落。","彩色外环与内圈形成清楚的边缘。","巨大的倾斜光环围绕中央星团。","金色粗光枝从中心向外伸展，如棕榈叶。"};
  static boolean active(int[] o){return kind(o)>0;}
  static int kind(int[] o){return Observation.value(o,KEY,0,names.length);}
  static int size(int[] o){return Observation.value(o,SIZE,1,sizes.length);}
  static boolean previewID(int id){return id>PREVIEW_BASE&&id<PREVIEW_BASE+names.length;}
  static int[] preview(int[] src,int id){
    int[] o=java.util.Arrays.copyOf(src,Math.max(src.length,SIZE+1));
    if(src.length<=Show.TRAIL_DENSITY_KEY)o[Show.TRAIL_DENSITY_KEY]=2;
    if(src.length<=Show.ASCENT_LENGTH_KEY)o[Show.ASCENT_LENGTH_KEY]=1;
    if(src.length<=Show.ASCENT_WIDTH_KEY)o[Show.ASCENT_WIDTH_KEY]=1;
    if(src.length<=Show.ASCENT_DENSITY_KEY)o[Show.ASCENT_DENSITY_KEY]=2;
    o[KEY]=id-PREVIEW_BASE;o[SIZE]=size(src);o[6]=0;o[10]=0;o[18]=0;o[Opening.KEY]=0;
    return o;
  }
  final Show s;
  final int kind,quality,count,layerCount,clusters;
  final float start,burst,life,radius,distance,x,y,z,ground;
  final float[] coords,layer,seed,offset;
  final float[] basis;
  final boolean willow,peony,strobe,cluster;
  boolean launched,reported;
  final int[] palette={0xffbe67,0xff565b,0x82aeff,0xffefca,0xc69aff,0x55eab1};
  static float noise(int i){return Opening.noise(i);}
  static float clamp(float v){return Math.max(0,Math.min(1,v));}
  GiantShow(Show s,float start){
    this.s=s;this.start=start;kind=kind(s.opt);quality=s.quality;
    willow=kind==4||kind==5||kind==12||kind==13||kind==15||kind==18;
    peony=kind==3;strobe=kind==14||kind==15;cluster=kind>=9&&kind<=13;
    layerCount=kind==6?2:kind==7?3:kind==8?5:kind==16?2:kind==17?2:1;
    clusters=cluster?36:0;
    radius=new float[]{170,260,390}[size(s.opt)]; // virtual scene scale, not physical specifications
    float angular=Math.max(.8f,Math.max(Math.abs(s.fx),Math.abs(s.fy)));
    float fill=new float[]{.62f,.73f,.83f}[size(s.opt)];
    distance=radius*(float)Math.sqrt(1+Math.pow(angular/fill,2));
    basis=Show.upright(s.heading,PITCH);
    x=-basis[2]*distance;y=-basis[5]*distance;z=-basis[8]*distance;
    ground=Math.min(z-radius*.12f,Observation.relativeGround(s.opt,x,y,s.heading));
    burst=start+2.8f;
    life=willow?10.2f:cluster?9.0f:peony?6.8f:8.0f;
    count=quality==Quality.LOW?520:quality==Quality.HIGH?1800:1050;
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
        if(kind==9||kind==12||kind==13){ // one continuous visual event: outer ring plus inner blossoms
          if(kind==9){offset[j]*=.58f;offset[j+1]*=.58f;offset[j+2]*=.58f;}
          if(i%3==0){offset[j]=offset[j+1]=offset[j+2]=0;coords[j]=u;coords[j+1]=v;coords[j+2]=h;layer[i]=1;}
        }
      }
      if(kind==17){ // ring and central sphere, both part of the same event
        if(group==0){coords[j]=(float)Math.cos(a);coords[j+1]=(float)Math.sin(a)*.12f;coords[j+2]=(float)Math.sin(a)*.69f;}
        else{coords[j]*=.43f;coords[j+1]*=.43f;coords[j+2]*=.43f;}
      }
      if(kind==18){
        float spoke=((i%13)/12f-.5f)*2.4f,extent=.38f+.62f*noise(i+17);
        coords[j]=(float)Math.sin(spoke)*extent;coords[j+1]=.30f*h*extent;
        coords[j+2]=(.20f+.66f*(float)Math.cos(spoke))*extent;
      }
    }
    s.totalShells++;
  }
  int color(int i,float age){
    if(s.opt[3]>0)return Show.colors[s.opt[3]-1];
    int l=(int)layer[i];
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
  float endTime(){return Math.max(finishTime(),AudioTiming.at(s.opt,burst,distance)+1.8f);}
  float rise(float now){float u=clamp((now-start)/(burst-start));return ground+(z-ground)*(u*(1.5f-.5f*u));}
  void draw(float now){
    if(!launched){launched=true;if(s.volume>0)s.audioCue(AudioTiming.at(s.opt,now,distance),Mix.field(s.opt)?FieldAudio.POP:FlowerAudio.get(1).lift,s.volume*.55f,0,1);}
    if(now<burst){
      float span=.55f*s.ascentTail,fade=Math.min(1,(burst-now)/.23f);
      int n=s.ascentSamples(24);float step=span/n;
      for(int i=0;i<n;i++){
        float t=now-i*step;if(t<start)break;
        float p=rise(t),prev=rise(Math.max(start,t-step));if(p-ground<6&&!s.supported(x,y,ground))break;
        s.stroke(x,y,p,Math.min(5,1.5f+distance/800)*s.ascentWidth,0xffab58,fade*s.ascentBrightness*(1-i/(float)n)*1.1f,0,0,0,p-prev);
      }
      return;
    }
    if(!reported){reported=true;s.audioCue(AudioTiming.at(s.opt,now,distance),Mix.field(s.opt)?FieldAudio.HEAVY:1,s.volume*1.25f,0,.88f);}
    float t=now-burst;if(t>life)return;
    float flash=(float)Math.exp(-t*9);
    s.dot(x,y,z,radius*.28f,0xffd19b,.75f*flash,1);
    s.dot(x,y,z,radius*.065f,0xffe9cd,2.4f*flash,0);
    if(s.smokeMode>0&&t>0){float opacity=(s.smokeMode==2?.11f:.07f)*(1-t/life);s.cloud(x+(s.wind* t*.40f),y,z-radius*.06f*t/life,radius*(.20f+.45f*t/life),0xb39b91,opacity,.5f);}
    int samples=peony?0:Math.min(28,s.trailSamples(quality==Quality.LOW?5:quality==Quality.HIGH?13:9));
    samples=Math.min(samples,Math.max(1,(65000/count)-1));
    float span=(willow?2.15f:.75f)*s.tail;
    for(int i=0;i<count;i++){
      int k=i*3;float delay=cluster&&offset[k]*offset[k]+offset[k+1]*offset[k+1]+offset[k+2]*offset[k+2]>.1f?.80f+(i%clusters)*.019f:0;
      float individualLife=life*(.82f+.17f*seed[i]);
      if(t>=individualLife)continue;
      for(int j=0;j<=samples;j++){
        float q=t-j*span/Math.max(1,samples);if(q<0)break;
        float rate=(peony?1.7f:1.28f)*(.90f+.20f*seed[i]);
        float progress=1-(float)Math.exp(-q*rate);
        float local=q<delay?0:1-(float)Math.exp(-(q-delay)*1.9f);
        float ox=offset[k]*progress+coords[k]*(delay==0?progress:local),oy=offset[k+1]*progress+coords[k+1]*(delay==0?progress:local),oz=offset[k+2]*progress+coords[k+2]*(delay==0?progress:local);
        if(delay>0&&q<delay){if(j>0)continue;if(q<.04f)continue;}
        float u=q/life;float fall=willow?.28f*u+.56f*u*u*(.78f+.44f*seed[i]):.19f*u*u;
        float px=x+radius*(basis[0]*ox+basis[3]*oy)+s.wind*q*.4f,py=y+radius*(basis[3]*ox-basis[0]*oy),pz=z+radius*(oz-fall);
        // Coordinates above use one fixed orientation. Rotation/zoom only project them.
        if(pz<ground)continue;
        float age=clamp(t/individualLife),edge=1-j/(float)Math.max(1,samples);float v=(1-age)*(.15f+.85f*edge*edge)*(.72f+.28f*seed[i]);
        if(strobe)v*=.25f+.75f*Math.abs((float)Math.sin(q*17+seed[i]*68));
        if(j>0)v*=.58f*s.trailBrightness;
        float size=Math.min(4.5f,1+distance/1150)*s.thickness/1.35f*(j==0?1.55f:.86f*s.trailWidth);
        int c=color(i,age);
        float speed=radius*(j==0?.045f:span/Math.max(1,samples)*.76f)*rate*(1-progress);
        s.stroke(px,py,pz,size,c,v*(j==0?1.8f:1),0,
            peony?0:speed*(basis[0]*coords[k]+basis[3]*coords[k+1]),peony?0:speed*(basis[3]*coords[k]-basis[0]*coords[k+1]),
            peony?0:speed*coords[k+2]-radius*.012f*q/life);
      }
    }
  }
}
