package cn.sky.bloom;

import java.io.*;
import java.util.*;
import java.nio.*;

final class AudioSyncCheck {
  static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);}
  static void near(float a,float b,float tol,String msg){ok(Math.abs(a-b)<=tol,msg+" "+a+" vs "+b);}
  static class Cue {
    final float time,gain,pan,speed;final int id;
    Cue(float time,int id,float gain,float pan,float speed){this.time=time;this.id=id;this.gain=gain;this.pan=pan;this.speed=speed;}
  }
  static class Capture extends Sound {
    final List<Cue> cues=new ArrayList<>();
    final Mix mix=new Mix();
    Capture()throws IOException{for(int id:Mix.SOURCE_IDS)mix.read(id,new FileInputStream("app/src/main/assets/"+id+".pcm"));}
    @Override void play(float t,int id,float gain,float pan,float speed){
      ok(gain>0,"muted gain enqueued");cues.add(new Cue(t,id,gain,pan,speed));mix.play(t,id,gain,pan,speed);
    }
    void reset(){cues.clear();mix.events.clear();mix.first=0;}
  }
  static int[] options(int flower,int mode,int range,int volume){
    return new int[]{flower,0,range,1,1,1,volume,0,0,0,0,2,2,0,0,0,0,0,0,0,0,2,0,1,mode};
  }
  static float firstAudible(Mix mix,Cue event)throws Exception{
    // Isolate the cue to measure the decoded PCM's audible attack, not a
    // preceding lift, tail or separate concurrent burst.
    mix.events.clear();mix.first=0;
    mix.play(event.time,event.id,event.gain,event.pan,event.speed);
    int pos=Math.max(0,Math.round(event.time*Mix.RATE)-Mix.RATE/20);
    short[] data=new short[2048];
    int end=pos+Mix.RATE/3, peak=0,first=-1;
    int window=Mix.RATE/200;
    for(;pos<end;pos+=window){
      mix.render(pos,window,data);long energy=0;
      for(int i=0;i<window*2;i++){int x=data[i];peak=Math.max(peak,Math.abs(x));energy+=(long)x*x;}
      if(Math.sqrt(energy/(double)(window*2))>=Math.max(16,event.gain*350)&&first<0)first=pos;
    }
    ok(peak>30&&first>=0,"PCM audibility id="+event.id);
    return first/(float)Mix.RATE;
  }
  public static void main(String[] args)throws Exception{
    ok(AudioTiming.mode(new int[24])==AudioTiming.SYNC,"upgrade default sync");
    int[] pref=Arrays.copyOf(options(1,AudioTiming.PROPAGATION,0,2),47);
    Presets.apply(pref,1);IntensityPreset.apply(pref,IntensityPreset.HOT);
    ok(AudioTiming.mode(pref)==AudioTiming.PROPAGATION,"presets preserve sound timing");
    Capture cap=new Capture();float worst=0;int measured=0;
    for(int flower=1;flower<=48;flower++)for(int mode=0;mode<=1;mode++)for(int range:new int[]{0,2}){
      cap.reset();int[] o=options(flower,mode,range,2);float[] pose=Show.upright(0,Show.elevation(o));
      Show s=new Show(o,pose,cap);s.random.setSeed(121+flower);
      s.frame(0,pose,2.2f,2f);s.next=Float.MAX_VALUE;Show.Shell h=s.shells.get(0);
      // Irregular slow frame at main opening, with no frame at nominal time.
      float before=h.time-.07f,flash=h.time+.047f;
      s.frame(before,pose,2.2f,2f);
      int liftCount=cap.cues.size();ok(liftCount==1,"single lift "+flower);
      Cue lift=cap.cues.get(0);near(lift.time,AudioTiming.at(o,before,(float)Math.hypot(h.x,h.y)),.001f,"lift anchor");
      s.frame(flash,pose,2.2f,2f);
      Cue main=cap.cues.get(liftCount);
      near(main.time,AudioTiming.at(o,flash,h.distance),.001f,"burst anchor "+flower);
      ok(main.id==FlowerAudio.get(flower).burst[0].id,"main id "+flower);
      int split=AudioTiming.secondaryIndex(flower);
      int primary=Math.min(split,h.audioProfile.burst.length);
      ok(cap.cues.size()==1+primary,"primary queued before later frame "+flower);
      for(int i=0;i<primary;i++)
        near(cap.cues.get(1+i).time-main.time,h.audioProfile.burst[i].delay,.001f,"primary distinct cue");
      if(split<h.audioProfile.burst.length){
        float later=h.time+Flowers.splitTime(flower)+.055f;
        s.frame(later,pose,2.2f,2f);
        Cue second=cap.cues.get(1+primary);
        near(second.time,AudioTiming.at(o,Math.max(later,flash+Flowers.splitTime(flower)),h.distance),.001f,"second visual anchor");
        for(int i=split;i<h.audioProfile.burst.length;i++)
          near(cap.cues.get(1+i).time-second.time,h.audioProfile.burst[i].delay-h.audioProfile.burst[split].delay,.001f,"secondary spacing");
      }
      float audible=firstAudible(cap.mix,main);
      float err=audible-main.time;worst=Math.max(worst,Math.abs(err));measured++;
      ok(Math.abs(err)<.033334f,"audible onset within frame, id "+main.id+" "+err);
      if(flower==1)System.out.printf(Locale.ROOT,"%s range=%dm flash=%.6fs onset=%.6fs difference=%+.2fms targetResidual=%+.2fms%n",
        AudioTiming.names[mode],Show.RANGE[range],flash,audible,1000*(audible-flash),1000*err);
    }
    // Same visual frame, two distinct ranges/directions. Propagation changes
    // start timestamps, not gain, pan or speed. Test simultaneous reports.
    Cue[] simultaneous=new Cue[2];
    for(int mode=0;mode<2;mode++){
      cap.reset();int[] both=options(1,mode,0,2);float[] face=Show.upright(0,.65);
      Show two=new Show(both,face,cap);two.random.setSeed(12);two.next=Float.MAX_VALUE;
      Show.Shell near=two.new Shell(0,0,0,-.3,200,1,1);
      Show.Shell far=two.new Shell(0,0,0,.3,450,1,2);
      near.time=far.time=4f;near.delay=far.delay=4f;
      two.shells.add(near);two.shells.add(far);
      two.frame(0,face,2.2f,2f);cap.cues.clear();two.frame(4f,face,2.2f,2f);
      Cue a=cap.cues.stream().filter(x->x.id==1).findFirst().orElseThrow();
      Cue b=cap.cues.stream().filter(x->x.id==2).findFirst().orElseThrow();
      near(a.time,AudioTiming.at(both,4,near.distance),.001f,"near report");
      near(b.time,AudioTiming.at(both,4,far.distance),.001f,"far report");
      ok(a.pan*b.pan<0&&a.gain>b.gain,"spatial direction and distance retained");
      if(mode==0){simultaneous[0]=a;simultaneous[1]=b;}
      else{
        near(a.pan,simultaneous[0].pan,.001f,"near pan unchanged");
        near(b.pan,simultaneous[1].pan,.001f,"far pan unchanged");
        near(a.gain,simultaneous[0].gain,.001f,"near gain unchanged");
        near(b.gain,simultaneous[1].gain,.001f,"far gain unchanged");
      }
    }
    cap.reset();int[] mute=options(18,0,1,0);float[] pose=Show.upright(0,Show.elevation(mute));
    Show silent=new Show(mute,pose,cap);silent.frame(0,pose,2.2f,2f);
    silent.frame(5,pose,2.2f,2f);ok(cap.cues.isEmpty(),"mute");
    // Verify sample clock from first to last recorded burst, with alternating
    // orientations and occasional dropped render frames. No audio clock reset.
    cap.reset();int[] o=options(1,0,1,2);Show run=new Show(o,pose,cap);run.random.setSeed(77);run.next=Float.MAX_VALUE;
    float first=-1,last=-1;int checked=0;
    for(int shot=0;shot<10;shot++){
      float at=shot*6f;
      Show.Shell h=run.new Shell(at,0,0,0,300);run.shells.add(h);
      float[] view=Show.upright(0,Show.elevation(o));float fx=shot%2==0?2.2f:1.7f,fy=shot%2==0?1.4f:2.4f;
      run.frame(at,view,fx,fy);int k=cap.cues.size();
      float flash=(float)Math.ceil(h.time*30)/30f+(shot%2==0?0:.067f);
      run.frame(flash,view,fx,fy);
      Cue cue=cap.cues.get(k);near(cue.time,flash,.0001f,"60 second clock");
      float residual=firstAudible(cap.mix,cue)-flash;
      if(first<0)first=residual;last=residual;checked++;
      run.frame(at+5.5f,view,fx,fy);
    }
    ok(Math.abs(last-first)<.033334f,"no cumulative drift");
    cap.mix.events.clear();cap.mix.first=0;
    for(int i=0;i<200;i++)cap.mix.play(0,1,1.2f,(i%2==0?-.7f:.7f),.98f);
    short[] dense=new short[2048];int peak=0;
    for(int at=0;at<44100;at+=1024){cap.mix.render(at,1024,dense);for(short v:dense)peak=Math.max(peak,Math.abs((int)v));}
    ok(peak>21000&&peak<=32500,"dense sound compressor avoids hard clipping");
    short[] ambient={800,800,800,800};byte[] mono={0,4,0,4};
    MicMix.add(new ByteArrayInputStream(mono),ambient,2);
    ok(ambient[0]==ambient[2]&&ambient[0]>800,"mic aligned to same block");
    System.out.printf(Locale.ROOT,"PASS %d isolated main attacks, max residual %.2fms; %d anchors over 60s, first/last drift %.2fms, mute, presets, two orientations, ambient sample index.%n",measured,worst*1000,checked,(last-first)*1000);
  }
}
