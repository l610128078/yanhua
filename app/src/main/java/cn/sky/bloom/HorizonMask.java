package cn.sky.bloom;



/** Conservative offline skyline estimate from tiny RGB camera samples.
 * Coordinates are normalized screen space (+Y upwards), like Show's projection.
 * This estimates an occluding silhouette, not object identity or metric depth. */
final class HorizonMask {
  static final int KEY=36,OFFSET=37,OFF=0,AUTO=1,MANUAL=2;
  static final String[] names={"关闭","自动识别","手动校准"};
  static final String[] offsets={"向下 30%","向下 15%","向下 5%","水平线","向上 5%","向上 15%","向上 30%"};
  static final float[] offsetValues={-.6f,-.3f,-.1f,0,.1f,.3f,.6f};
  static final int COLS=24;
  static int mode(int[] o){return Observation.value(o,KEY,AUTO,3);}
  static float offset(int[] o){return offsetValues[Observation.value(o,OFFSET,3,offsetValues.length)];}
  final float[] edge,confidence,geometry;
  final boolean manual;
  // Signed half-plane in camera viewport coordinates, positive on the sky side.
  final float a,b,c;
  HorizonMask(float[] edge,float[] confidence,float[] geometry,boolean manual){
    this(edge,confidence,geometry,manual,0,0,0);
  }
  private HorizonMask(float[] edge,float[] confidence,float[] geometry,boolean manual,float a,float b,float c){
    this.a=a;this.b=b;this.c=c;
    this.edge=edge;this.confidence=confidence;this.geometry=geometry;this.manual=manual;
  }
  static float ground(float x,float[] pose,float fx,float fy){
    if(Math.abs(pose[7])<.05f)return pose[8]<0?-2:2;
    return (pose[8]-pose[6]*x/fx)*fy/pose[7];
  }
  static HorizonMask manual(float[] pose,float fx,float fy,float offset){
    float[] e=new float[COLS],c=new float[COLS],g=new float[COLS];
    for(int i=0;i<COLS;i++){float x=-1+2f*i/(COLS-1);g[i]=ground(x,pose,fx,fy);e[i]=g[i]+offset;c[i]=1;}
    float u=pose[6]/fx,v=pose[7]/fy;
    float norm=Math.max(.0001f,(float)Math.hypot(u,v));
    return new HorizonMask(e,c,g,true,u/norm,v/norm,-pose[8]/norm-offset);
  }

  // Reproject the measured silhouette, never the whole camera image. Newly
  // revealed parts stay unknown until the next camera sample.
  HorizonMask project(float[] old,float oldFx,float oldFy,float[] now,float fx,float fy){
    float[] lines=new float[COLS],weights=new float[COLS],geo=new float[COLS];
    for(int i=0;i<COLS;i++)lines[i]=geo[i]=ground(2f*i/(COLS-1)-1,now,fx,fy);
    float lastX=0,lastY=0;
    boolean valid=false;
    for(int i=0;i<COLS;i++){
      float u=(2f*i/(COLS-1)-1)/oldFx,v=edge[i]/oldFy;
      float x=old[0]*u+old[1]*v-old[2],y=old[3]*u+old[4]*v-old[5],z=old[6]*u+old[7]*v-old[8];
      float depth=-(now[2]*x+now[5]*y+now[8]*z);
      if(depth<.1f||confidence[i]<.02f){valid=false;continue;}
      float px=(1+fx*(now[0]*x+now[3]*y+now[6]*z)/depth)*.5f*(COLS-1);
      float py=fy*(now[1]*x+now[4]*y+now[7]*z)/depth;
      if(valid&&px>lastX+.0001f){
        int start=Math.max(0,(int)Math.ceil(lastX-.0001f));
        for(int j=start;j<COLS&&j<=px+.0001f;j++){
          float f=Math.min(1,Math.max(0,(j-lastX)/(px-lastX)));
          lines[j]=lastY+f*(py-lastY);
          weights[j]=confidence[i-1]+f*(confidence[i]-confidence[i-1]);
        }
      }
      valid=true;lastX=px;lastY=py;
    }
    return new HorizonMask(lines,weights,geo,false);
  }
  static float luminance(byte[] rgba,int w,int x,int y){
    int p=(y*w+x)*4;return .2126f*(rgba[p]&255)+.7152f*(rgba[p+1]&255)+.0722f*(rgba[p+2]&255);
  }
  static HorizonMask analyze(byte[] rgba,int w,int h,float[] pose,float fx,float fy,HorizonMask previous){
    if(w<12||h<12||rgba.length<w*h*4)throw new IllegalArgumentException("sample");
    float[] e=new float[COLS],c=new float[COLS],g=new float[COLS];
    for(int i=0;i<COLS;i++){
      float sx=-1+2f*i/(COLS-1);g[i]=ground(sx,pose,fx,fy);
      if(g[i]<-1.5f||g[i]>1.5f){e[i]=g[i];continue;}
      int xx=Math.max(2,Math.min(w-3,Math.round((sx+1)*.5f*(w-1))));
      float top=0,var=0;
      for(int yy=h*4/5;yy<h;yy++)for(int dx=-2;dx<=2;dx++){
        float l=luminance(rgba,w,xx+dx,yy);top+=l;var+=l*l;
      }
      int count=(h-h*4/5)*5;top/=count;var=var/count-top*top;
      // A featureless night sky produces no invented boundary. A possible
      // silhouette needs contrast with a reasonably coherent upper region.
      float best=0;int bestY=-1;
      if(top>=19&&var<1700){
        for(int y=4;y<h-5;y++){
          float below=0,above=0;
          for(int dx=-2;dx<=2;dx++)for(int dy=1;dy<=3;dy++){
            below+=luminance(rgba,w,xx+dx,y-dy);
            above+=luminance(rgba,w,xx+dx,y+dy);
          }
          below/=15;above/=15;
          float contrast=above-below,match=Math.abs(above-top);
          float normalized=-1+2f*y/(h-1);
          // Real skyline may be substantially above the geometric horizon
          // but do not classify arbitrary ground texture well below it.
          if(normalized<g[i]-.24f||contrast<15||match>Math.max(28,top*.40f))continue;
          float score=contrast/(1+match*.035f+Math.max(0,var)*.0014f);
          if(score>best){best=score;bestY=y;}
        }
      }
      if(bestY>=0&&best>12){
        e[i]=-1+2f*bestY/(h-1);c[i]=Math.min(1,(best-10)/35f);
      }else{e[i]=g[i];c[i]=0;}
    }
    // Smooth across confident columns; isolated bright pixels cannot create a wall.
    float[] filtered=e.clone(),certainty=c.clone();
    for(int i=0;i<COLS;i++){
      float sum=0,weight=0;int supporters=0;
      for(int j=Math.max(0,i-2);j<=Math.min(COLS-1,i+2);j++)if(c[j]>.16f){
        sum+=e[j]*c[j];weight+=c[j];supporters++;
      }
      if(supporters>=2&&weight>0){filtered[i]=sum/weight;certainty[i]=Math.min(1,weight/Math.min(5,COLS));}
      else certainty[i]=0;
      if(previous!=null&&!previous.manual){
        if(certainty[i]>.08f&&previous.confidence[i]>.08f&&Math.abs(previous.geometry[i]-g[i])<.23f){
          filtered[i]=previous.edge[i]*.62f+filtered[i]*.38f;
          certainty[i]=previous.confidence[i]*.55f+certainty[i]*.45f;
        }else if(certainty[i]<.08f&&Math.abs(previous.geometry[i]-g[i])<.12f){
          filtered[i]=previous.edge[i]+g[i]-previous.geometry[i];certainty[i]=previous.confidence[i]*.45f;
        }
      }
    }
    return new HorizonMask(filtered,certainty,g,false);
  }
  float visibility(float x,float y,float depth,float eye){
    if(manual)return a*x+b*y+c>=0?1:0;
    if(depth<Math.max(45,eye*1.45f))return 1; // do not erase nearby visible emitters
    float index=Math.max(0,Math.min(COLS-1,(x+1)*.5f*(COLS-1)));
    int a=(int)index,b=Math.min(COLS-1,a+1);float f=index-a;
    float certainty=confidence[a]+f*(confidence[b]-confidence[a]);
    if(certainty<.16f)return 1;
    float line=edge[a]+f*(edge[b]-edge[a]),geo=geometry[a]+f*(geometry[b]-geometry[a]);
    // On elevated sites, visible streets below the geometric horizon must
    // not be erased by a blanket sky-only mask. Unknown metric depth => fail open.
    if(!manual&&eye>20&&y<geo-.22f)return 1;
    float occluded=Math.max(0,Math.min(1,(line-y)/.08f));
    return 1-occluded*Math.min(1,certainty*1.45f);
  }
}
