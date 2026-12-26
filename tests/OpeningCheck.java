package cn.sky.bloom;

import java.util.*;

class OpeningCheck {
  static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
  static final class Log extends Sound {
    int count;
    float last;
    int id;
    public void play(float t,int sample,float gain,float pan,float speed){
      check(t>=0&&Float.isFinite(t)&&gain>0&&speed>0,"cue");
      if(count==0)check(t==0,"fuse onset");
      count++;last=t;id=sample;
    }
  }
  static void sampleClock() throws Exception {
    for(int timing=0;timing<=1;timing++){
      int[] o=Arrays.copyOf(DensityCheck.opts(2,0,0),46);
      o[0]=2;o[6]=2;o[24]=timing;
      float[] pose=Show.upright(0,Show.elevation(o));
      SceneReviewDemo.Track track=new SceneReviewDemo.Track();
      Show s=new Show(o,pose,track);
      s.random.setSeed(912);
      Opening a=new Opening(s);
      int frame=(int)Math.ceil(a.burst*30);
      for(int i=0;i<=frame;i++)a.frame(i/30f,pose,2.36f,1.3275f,null);
      int hit=Math.round((frame/30f+AudioTiming.travel(o,a.first.distance))*Mix.RATE);
      int lifts=0,bursts=0;
      for(Mix.Hit h:track.mix.events){
        if(h.id==12){lifts++;check(h.start==Math.round(46/30f*Mix.RATE),"launch frame");}
        if(h.id==2&&Math.abs(h.start-hit)<=1)bursts++;
      }
      check(lifts==1&&bursts==1,"missing or doubled report");
      System.out.println("Opening mode "+timing+" burst frame "+frame+" sample "+hit);
    }
  }
  public static void main(String[] args) throws Exception {
    sampleClock();
    for(int mode:new int[]{0,1,2,3})for(int audio:new int[]{0,1,2})for(boolean wide:new boolean[]{false,true}){
      int[] o=Arrays.copyOf(DensityCheck.opts(2,0,0),46);
      o[40]=mode;o[45]=1;o[6]=audio;o[18]=2;o[24]=audio==1?1:0;
      float[] pose=Show.upright(.3,Show.elevation(o));
      Log log=new Log();
      Show s=new Show(o,pose,log);s.random.setSeed(21);
      Opening a=new Opening(s);
      check((a.first==null)==(mode==1),"ground isolation");
      float fx=wide?-1.35f:2.4f,fy=wide?2.4f:1.35f;
      float last=0;
      for(int i=0;i<185;i++){
        float now=i*.041f;
        int n=a.frame(now,pose,fx,fy,null);
        check(n<=70000&&s.smokeCount<=4096,"buffer");
        if(now<a.burst)check(n>0&&a.reveal==0,"tracking");
        if(now<a.burst&&a.first!=null)check(!a.first.mainAudio,"early boom");
        if(now>=a.burst&&audio>0&&a.first!=null){
          check(a.first.mainAudio,"missed boom");
          check(a.first.mainAudioAnchor>=0&&a.first.mainAudioAnchor<.042f,"late boom");
        }
        for(int j=0;j<n*8;j++)check(Float.isFinite(s.points.get(j)),"projection");
        check(a.reveal>=last&&a.reveal<=1,"transition");last=a.reveal;
      }
      check(last==1&&s.m==pose&&s.fx==fx&&s.fy==fy,"return to phone");
      check((log.count==0)==(audio==0),"mute");
      if(mode==1)check(s.shells.isEmpty(),"aerial event in ground mode");
    }
    System.out.println("PASS opening film, tracking, first report, mute, ground only, mirror and return");
  }
}
