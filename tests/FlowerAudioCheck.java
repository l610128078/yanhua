package cn.sky.bloom;
import java.io.*;
import java.util.*;
import java.util.zip.CRC32;
class FlowerAudioCheck {
 static void ok(boolean test,String msg){if(!test)throw new AssertionError(msg);}
 static class Capture extends Sound{
   final ArrayList<Integer> ids=new ArrayList<>();
   final ArrayList<Float> times=new ArrayList<>();
   public void play(float t,int id,float gain,float pan,float rate){if(gain>0){ids.add(id);times.add(t);}}
 }
 public static void main(String[] args)throws Exception{
    ok(FlowerAudio.profiles.length==Flowers.names.length,"48 profiles count");
    Set<String> signatures=new HashSet<>();Set<Long> waveforms=new HashSet<>();
    Mix mix=new Mix();
    for(int id:Mix.SOURCE_IDS)mix.read(id,new FileInputStream("app/src/main/assets/"+id+".pcm"));
    short[] block=new short[2048];
    for(int k=1;k<Flowers.names.length;k++){
      FlowerAudio.Profile p=FlowerAudio.get(k);
      ok(signatures.add(p.signature()),"duplicate cue pattern "+k);
      ok(p.description.length()>3&&p.burst[0].delay==0,"first cue "+k);
      mix.events.clear();mix.first=0;
      mix.play(0,p.lift,p.liftGain,0,p.liftRate);
      for(FlowerAudio.Cue c:p.burst){
        ok(mix.samples[c.id]!=null&&c.speed>0&&c.gain>0,"asset "+k);
        mix.play(.8f+c.delay,c.id,.64f*c.gain,0,c.speed);
      }
      CRC32 crc=new CRC32();long energy=0;
      for(int at=0;at<4*Mix.RATE;at+=1024){
        int size=Math.min(1024,4*Mix.RATE-at);
        mix.render(at,size,block);
        for(int j=0;j<size*2;j++){int value=block[j];crc.update(value&255);crc.update((value>>>8)&255);energy+=(long)value*value;}
      }
      ok(energy>100000,"audible "+k);ok(waveforms.add(crc.getValue()),"duplicate waveform "+k);
    }
    Capture cap=new Capture();
    int[] o={30,0,1,1,1,2,2,0,0,0,0,2,2,0,0,0,0,0,0,0,0,2,0,1,AudioTiming.PROPAGATION};
    float[] pose=Show.upright(0,Show.elevation(o));
    Show s=new Show(o,pose,cap);s.random.setSeed(91);s.frame(0,pose,2.4f,2f);s.next=Float.MAX_VALUE;
    Show.Shell h=s.shells.get(0);float arrival=h.time+h.distance/343;
    s.frame(h.time-.05f,pose,2.4f,2f);
    ok(!cap.ids.contains(FlowerAudio.get(30).burst[0].id),"no early main boom");
    s.frame(h.time,pose,2.4f,2f);
    int burst=cap.ids.indexOf(FlowerAudio.get(30).burst[0].id);
    ok(burst>=0&&Math.abs(cap.times.get(burst)-arrival)<.001f,"main burst scheduled at distance delay");
    ok(cap.ids.size()>=burst+FlowerAudio.get(30).burst.length,"later unique cues queued without next frame");
    System.out.println("48 distinct cue profiles and waveforms; synchronized distance delay passed.");
 }
}
