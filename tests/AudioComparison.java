package cn.sky.bloom;
import java.io.*;
import java.nio.*;

class AudioComparison {
  public static void main(String[] args)throws Exception{
    Mix mix=new Mix();
    for(int id:Mix.SOURCE_IDS)mix.read(id,new FileInputStream("app/src/main/assets/"+id+".pcm"));
    int[] types={1,2,20,23,30,34};
    try(FileOutputStream out=new FileOutputStream("out/flower-comparison.pcm")){
      ByteBuffer bytes=ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
      short[] block=new short[2048];
      for(int type:types){
        mix.events.clear();mix.first=0;
        FlowerAudio.Profile p=FlowerAudio.get(type);
        mix.play(.1f,p.lift,p.liftGain*.8f,0,p.liftRate);
        for(FlowerAudio.Cue c:p.burst)mix.play(.92f+c.delay,c.id,.70f*c.gain,0,c.speed);
        int end=Mix.RATE*6;
        for(int at=0;at<end;at+=1024){
          int frames=Math.min(end-at,1024);
          mix.render(at,frames,block);
          bytes.clear();bytes.asShortBuffer().put(block,0,frames*2);
          out.write(bytes.array(),0,frames*4);
        }
      }
    }
  }
}
