package cn.sky.bloom;

import java.util.Arrays;

final class CityAudioCheck {
  static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
  static void run(int level,int fps,int mode,boolean mute)throws Exception{
    int[] o=Arrays.copyOf(ObservationCheck.opts(0,1),40);
    o[0]=0;o[21]=level;o[6]=mute?0:2;o[39]=1;o[15]=5;o[4]=2;o[32]=0;o[24]=mode;
    float[] pose=Show.upright(0,.13);
    SceneReviewDemo.Track track=new SceneReviewDemo.Track();
    Show s=new Show(o,pose,track);
    s.next=999;s.cityRandom.setSeed(9173);
    int seen=0,reports=0,old=0;
    for(int i=0;i<10*fps;i++){
      float now=i/(float)fps;
      s.frame(now,pose,2.4f,1.9f);
      int pending=0;
      for(CityLayer.Burst b:s.city.bursts){
        if(b.time>(i-1)/(float)fps&&b.time<=now&&b.centerVisible(pose,2.4f,1.9f,0)){
          pending++;
          if(b.audible)old++;
        }
      }
      seen+=pending;
      check(s.city.lastDirect==(mute?0:Math.min(s.city.directLimit,pending)),"visible priority");
      reports+=s.city.lastDirect;
      for(int j=0;j<s.city.lastDirect;j++){
        CityLayer.Burst b=s.city.direct[j];
        check(b==null,"stale reference");
      }
    }
    Mix m=track.mix;
    int count=0,peak=0;
    for(Mix.Hit h:m.events)if(h.id>=Mix.ATTACK){
      count++;
      float time=h.start/(float)Mix.RATE;
      if(mode==0)check(time-Math.floor(time*fps+.0005)/fps<=.0181,"late attack");
      check(m.samples[h.id].length<=Mix.RATE/5,"bounded attack");
    }
    check(count==reports&&reports>=(mute?0:seen*.9),"audible coverage");
    if(mute)check(m.events.isEmpty(),"silent mode");
    short[] buffer=new short[2048];
    for(int pos=0;pos<Mix.RATE*10;pos+=1024){
      m.render(pos,1024,buffer);
      for(short value:buffer)peak=Math.max(peak,Math.abs((int)value));
    }
    check(mute?peak==0:peak>1000&&peak<32767,"output peak");
    System.out.printf("city %d fps %d mode %d muted %b visible %d old %d direct %d peak %d%n",level,fps,mode,mute,seen,old,reports,peak);
  }
  public static void main(String[] args)throws Exception{
    run(5,30,0,false);run(6,30,0,false);run(6,15,1,false);run(6,30,0,true);
  }
}
