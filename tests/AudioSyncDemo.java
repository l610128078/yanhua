package cn.sky.bloom;

import java.io.*;
import java.nio.*;
import java.util.*;

/** Fixed-seed headless recording: actual Show point buffers + actual Mix
 * PCM. Eight isolated near/far cases on one 64-second sample clock; one deliberately held frame. */
final class AudioSyncDemo {
  static final int FPS=30, LENGTH=8, CASES=8;
  static final class Track extends Sound {
    final Mix mix=new Mix();
    float mainAt=-1;
    int mainId;
    Track()throws Exception{for(int id:Mix.SOURCE_IDS)mix.read(id,new FileInputStream("app/src/main/assets/"+id+".pcm"));}
    @Override void play(float t,int id,float gain,float pan,float rate){
      if(id==mainId&&mainAt<0)mainAt=t;
      mix.play(t,id,gain,pan,rate);
    }
  }
  public static void main(String[] args)throws Exception{
    File dir=new File("out/audio-sync");dir.mkdirs();
    try(DataOutputStream frames=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(new File(dir,"particles.bin"))));
        DataOutputStream pcm=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(new File(dir,"demo.pcm"))));
        PrintWriter notes=new PrintWriter(new File(dir,"anchors.csv"))){
      notes.println("case,mode,range_m,flash_frame,flash_s,audio_target_s,distance_m,held_frames");
      Track audio=new Track();
      for(int k=0;k<CASES;k++){
        int mode=k==CASES-1?0:(k/2)%2,range=k==CASES-1?0:k%2==0?0:2;
        int[] o=AudioSyncCheck.options(1,mode,range,2);audio.mainAt=-1;
        audio.mainId=FlowerAudio.get(1).burst[0].id;
        float[] view=Show.upright(0,Show.elevation(o));Show s=new Show(o,view,audio);
        s.random.setSeed(121);s.next=Float.MAX_VALUE;s.audioOffset=-k*LENGTH;
        Show.Shell shell=s.new Shell(.2f,0,0,0,Show.RANGE[range]);s.shells.add(shell);
        // Deliberately skip the two camera updates that straddle a distant
        // burst. Repeat the previous rendered frame in the output video.
        int onset=(int)Math.ceil(shell.time*FPS),held=k==1?2:0;
        int flashFrame=-1;byte[] previous=new byte[0];int previousCount=0;
        for(int i=0;i<LENGTH*FPS;i++){
          if(!(held>0&&i>=onset&&i<onset+held)){
            float t=i/(float)FPS;int n=s.frame(t,view,1.65f,2.2f);
            if(shell.mainAudio&&flashFrame<0)flashFrame=i;
            byte[] raw=new byte[n*32];ByteBuffer.wrap(raw).order(ByteOrder.nativeOrder()).asFloatBuffer().put(s.points);
            previousCount=n;previous=raw;
          }
          frames.writeInt(previousCount);frames.write(previous);
        }
        if(flashFrame<0||audio.mainAt<0)throw new AssertionError("missing flash/audio");
        notes.printf(Locale.ROOT,"%d,%d,%d,%d,%.9f,%.9f,%.6f,%d%n",k,mode,Show.RANGE[range],flashFrame,flashFrame/(double)FPS,audio.mainAt-k*LENGTH,shell.distance,held);
      }
        short[] data=new short[2048];ByteBuffer b=ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
        for(int pos=0;pos<CASES*LENGTH*Mix.RATE;pos+=1024){
          int n=Math.min(1024,CASES*LENGTH*Mix.RATE-pos);
          audio.mix.render(pos,n,data);b.asShortBuffer().put(data,0,n*2);pcm.write(b.array(),0,n*4);
        }
    }
  }
}
