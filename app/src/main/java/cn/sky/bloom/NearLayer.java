package cn.sky.bloom;

import java.util.Random;

/** Original virtual fountain/fan/low aerial layer, fixed in the same coordinates as Show. */
final class NearLayer {
  final Show s;
  final Station[] sites;
  int epoch;
  long fired;
  static final int MAX_POINTS=3200;
  final class Station {
    final float x,y,z,range,phase,bsin,bcos;
    final float[] fountainSin=new float[36],fountainCos=new float[36];
    final double bearing;
    float next,start=-100;
    int kind,tint;
    boolean sounded;
    Station(int i,int count,Random rng){
      bearing=Observation.bearing(s.opt,s.heading,s.heading+(i+.12+rng.nextFloat()*.72)*Math.PI*2/count);
      int mode=Observation.mode(s.opt);
      float r=(mode==Observation.MOUNTAIN?180:24)+rng.nextFloat()*(mode==Observation.MOUNTAIN?270:116);
      range=Observation.range(s.opt,s.field>0?Math.min(r,s.field):r);
      bsin=(float)Math.sin(bearing);bcos=(float)Math.cos(bearing);
      x=range*bsin;y=range*bcos;
      z=Observation.relativeGround(s.opt,x,y,s.heading);
      phase=rng.nextFloat();kind=i%3;next=.2f+i*.22f+rng.nextFloat()*.55f;
      for(int j=0;j<fountainSin.length;j++){
        fountainSin[j]=ShowSin(j*2.39996+phase);fountainCos[j]=(float)Math.cos(j*2.39996+phase);
      }
    }
    void fire(float t){
      start=t;kind=(kind+1+epoch%2)%3;sounded=false;fired++;
      tint=s.opt[3]==0?Show.colors[s.random.nextInt(Show.colors.length)]:Show.colors[s.opt[3]-1];
      float interval=GroundEffects.density(s.opt)==2?2.25f:GroundEffects.density(s.opt)==0?5.4f:3.65f;
      float pattern=epoch%4==0?.18f:epoch%4==1?.05f:epoch%4==2?phase*.7f:(1-phase)*.7f;
      next=t+interval+phase*1.05f+pattern;
    }
    void draw(float now,int budgetStart){
      if(!s.supported(x,y,z))return;
      if(now>=next){fire(now);epoch++;}
      float age=now-start;
      if(age<0||age>3.3f)return;
      if(!sounded){
        sounded=true;
        float distance=(float)Math.sqrt(x*x+y*y+z*z);
        float pan=(s.m[0]*x+s.m[3]*y+s.m[6]*z)/Math.max(1,distance);
        float gain=s.volume*.24f*Math.min(1,(float)Math.sqrt(90/Math.max(1,distance)));
        s.audioCue(AudioTiming.at(s.opt,now,distance),Mix.field(s.opt)?(kind==1?FieldAudio.SPRAY:FieldAudio.POP):kind==0?8:kind==1?18:0,gain,Mix.field(s.opt)?FieldAudio.spread(pan,s.fx):pan,.96f+phase*.13f);
        if(!Mix.field(s.opt))s.audioCue(AudioTiming.at(s.opt,now+.13f,distance),21,gain*.44f,pan,1.04f);
      }
      float fade=(float)Math.exp(-age*10f);
      if(age<.35f){
        s.dot(x,y,z+.6f,1f,0xffbd71,fade*.95f,0);
        if(GroundEffects.light(s.opt))s.dot(x,y,z+.15f,7,0xff7c35,fade*.35f,1);
      }
      if(GroundEffects.smoke(s.opt)&&s.smokeMode>0){
        float alpha=Math.max(0,1-age/3.3f)*.11f;
        s.cinemaCloud(x+s.wind*age*.42f,y,z+.6f+age*.8f,2+age*1.8f,0xb9a18c,alpha,phase,age,3.3f,true,0x827b76);
      }
      if(age>2.45f)return;
      int count=s.quality==Quality.LOW?12:s.quality==Quality.HIGH?36:24;
      for(int i=0;i<count;i++){
        if(s.points.position()/8-budgetStart>=MAX_POINTS)return;
        float emission=(i%12)*.12f,at=age-emission;
        if(at<0 || at>1.16f)continue;
        float u=(i*37%19)/18f-.5f;
        float side,along,up;
        if(kind==0){ // fan
          side=u*at*22;along=0;up=GroundEffects.sparkHeight(at,11+8*(1-Math.abs(u)*2));
        }else if(kind==1){ // fountain with radial spread
          side=fountainSin[i]*at*(3+i%4);
          along=fountainCos[i]*at*(3+i%4);
          up=GroundEffects.sparkHeight(at,7+i%6);
        }else{ // low mixed arcs
          side=u*at*13;along=at*(2+i%5);up=GroundEffects.sparkHeight(at,14+i%4);
        }
        float px=x+side*bcos+along*bsin;
        float py=y-side*bsin+along*bcos;
        float brightness=(1-at/1.16f)*(.65f+.35f*ShowSin(i*12.8+at*43));
        s.dot(px,py,z+up+.2f,.20f,tint,brightness,0);
        if(s.quality!=Quality.LOW&&i%3==0)s.dot(px,py,z+up+.2f,.92f,tint,brightness*.15f,1);
      }
    }
  }
  static float ShowSin(double a){return (float)Math.sin(a);}
  NearLayer(Show s){
    this.s=s;
    int count=new int[]{6,12,20}[GroundEffects.density(s.opt)];
    if(Density.level(s.opt)==0)count=Math.min(3,count);
    sites=new Station[count];Random rng=new Random(68133+Observation.mode(s.opt)*971);
    for(int i=0;i<count;i++)sites[i]=new Station(i,count,rng);
  }
  void frame(float now){
    int start=s.points.position()/8;
    for(Station site:sites)site.draw(now,start);
  }
}
