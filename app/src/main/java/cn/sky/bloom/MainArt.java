package cn.sky.bloom;

import java.util.Random;

/**
 * Creative persistent main works. They follow the upper viewing region at a
 * virtual depth, remain ordinary particles passing the same horizon/foreground
 * compositing as the rest of the show, and never cover the app as a UI overlay.
 */
final class MainArt {
  static final int MAX_POINTS=4000;
  final Work text,picture;
  int lastPoints;
  MainArt(SparkArt text,SparkArt picture,Random random){
    this.text=text==null?null:new Work(text,random.nextLong());
    this.picture=picture==null?null:new Work(picture,random.nextLong());
  }
  static final class Slot {
    final float x0,x1,y0,y1;
    Slot(float l,float r,float b,float t){x0=l;x1=r;y0=b;y1=t;}
  }
  static Slot slot(boolean picture,boolean both,float aspect){
    if(!both)return new Slot(-.84f,.84f,.13f,.89f);
    if(aspect<.88f)return picture?new Slot(-.78f,.78f,.02f,.41f):new Slot(-.78f,.78f,.46f,.91f);
    return picture?new Slot(.05f,.91f,.15f,.88f):new Slot(-.91f,-.05f,.15f,.88f);
  }
  static float clamp(float v,float lo,float hi){return Math.max(lo,Math.min(hi,v));}
  static final class Work {
    final SparkArt art;
    final float extentX,extentY;
    final long seed;
    final Random colors;
    int colorPhase=-1,color;
    float cx,cy,last=-1,fitScale=1;
    Slot lastSlot;
    Work(SparkArt art,long seed){
      this.art=art;this.seed=seed;colors=new Random(seed);
      float x=0,y=0;for(int i=0;i<art.rgb.length;i++){x=Math.max(x,Math.abs(art.x[i]));y=Math.max(y,Math.abs(art.y[i]));}
      extentX=Math.max(.08f,x);extentY=Math.max(.08f,y);
    }
    int tint(Show s,float time,int index){
      if(s.opt[3]!=0)return Show.colors[s.opt[3]-1];
      if(art.color)return art.rgb[index];
      int phase=(int)(time/3.6f);
      if(phase!=colorPhase){color=Show.colors[colors.nextInt(Show.colors.length)];colorPhase=phase;}
      return color;
    }
    float score(Show s,float x,float y,float hw,float hh,float depth,float idealX,float idealY){
      float visible=0;
      for(int ix=-1;ix<=1;ix++)for(int iy=-1;iy<=1;iy++){
        float px=x+ix*hw*.9f,py=y+iy*hh*.9f;
        visible+=s.foreground!=null?s.foreground.visibility(px,py):s.horizon==null?1:s.horizon.visibility(px,py,depth,s.eye);
      }
      return visible/9-.17f*(Math.abs(x-idealX)+Math.abs(y-idealY));
    }
    void draw(Show s,float time,Slot slot){
      float fx=s.fx,fy=s.fy;
      if(!Float.isFinite(fx)||!Float.isFinite(fy)||Math.abs(fx)<.01f||Math.abs(fy)<.01f)return;
      float ax=Math.abs(fx),ay=Math.abs(fy);
      float depth=Math.max(Math.max(200,s.eye*1.6f+15),Math.min(650,Math.max(s.dist,s.height)));
      // Fit the trimmed image within its allocated upper-screen region. The
      // inverse camera matrix places each spark back in the virtual world.
      float fullScale=depth*.46f*Math.min((slot.x1-slot.x0)/(ax*extentX),(slot.y1-slot.y0)/(ay*extentY));
      float idealX=(slot.x0+slot.x1)*.5f,idealY=(slot.y0+slot.y1)*.5f;
      float best=-100,bx=idealX,by=idealY,bestScale=1;
      // A smaller work is preferable only when it noticeably improves the
      // visible fraction. Clear sky retains the original full-size layout.
      int sizes=s.foreground!=null?3:1;
      for(int k=0;k<sizes;k++){
        float f=k==0?1:k==1?.84f:.70f;
        float hw=fullScale*f*ax*extentX/depth,hh=fullScale*f*ay*extentY/depth;
        float left=slot.x0+hw,right=slot.x1-hw,bottom=slot.y0+hh,top=slot.y1-hh;
        for(int ix=0;ix<5;ix++)for(int iy=0;iy<5;iy++){
          float x=left+(right-left)*ix*.25f,y=bottom+(top-bottom)*iy*.25f;
          float score=score(s,x,y,hw,hh,depth,idealX,idealY)-.45f*(1-f);
          if(score>best){best=score;bx=x;by=y;bestScale=f;}
        }
      }
      // Ease changes in preferred viewing position instead of hopping on every
      // camera/mask update, but clamp inside the new region after rotation.
      float a=last<0||time<last?1:Math.min(1,(time-last)*5);
      if(lastSlot==null||lastSlot.x0!=slot.x0||lastSlot.y0!=slot.y0)a=1;
      fitScale+=(bestScale-fitScale)*a;
      float scale=fullScale*fitScale,hw=scale*ax*extentX/depth,hh=scale*ay*extentY/depth;
      cx=clamp(cx+(bx-cx)*a,slot.x0+hw,slot.x1-hw);
      cy=clamp(cy+(by-cy)*a,slot.y0+hh,slot.y1-hh);last=time;lastSlot=slot;
      float[] m=s.m;
      float centerU=cx*depth/fx,centerV=cy*depth/fy;
      float centerX=-m[2]*depth+m[0]*centerU+m[1]*centerV,
          centerY=-m[5]*depth+m[3]*centerU+m[4]*centerV,
          centerZ=-m[8]*depth+m[6]*centerU+m[7]*centerV;
      int cap=s.quality==Quality.LOW?320:s.quality==Quality.HIGH?1000:650;
      int count=Math.min(art.rgb.length,cap);
      float pulse=.94f+.035f*(float)Math.sin(time*1.45+seed%17);
      float angle=.017f*(float)Math.sin(time*.78+seed%23),c=(float)Math.cos(angle),si=(float)Math.sin(angle);
      float coreSize=depth/ax*.0044f;
      for(int i=0;i<count;i++){
        int index=ArtMix.sourceIndex(art,i,count);
        float u=(art.x[index]*c-art.y[index]*si)*scale*pulse*(fx<0?-1:1),
            v=(art.x[index]*si+art.y[index]*c)*scale*pulse*(fy<0?-1:1);
        // Continuous sparkling and soft breathing, never a full disappearance.
        float phase=(index*0.618034f+(seed&255))%1.0f;
        float power=.88f+.12f*(float)Math.sin(time*(5.5f+phase*3)+phase*37);
        float px=centerX+m[0]*u+m[1]*v,py=centerY+m[3]*u+m[4]*v,pz=centerZ+m[6]*u+m[7]*v;
        int tint=tint(s,time,index);
        if(s.quality!=Quality.LOW||i%2==0)s.dot(px,py,pz,coreSize*2.8f,tint,.17f*power,1);
        s.dot(px,py,pz,coreSize,tint,1.65f*power,0);
      }
    }
  }
  int frame(Show show,float time){
    int start=show.points.position()/8;
    float aspect=Math.abs(show.fy/show.fx);boolean both=text!=null&&picture!=null;
    if(text!=null)text.draw(show,time,slot(false,both,aspect));
    if(picture!=null)picture.draw(show,time,slot(true,both,aspect));
    lastPoints=show.points.position()/8-start;return lastPoints;
  }
}
