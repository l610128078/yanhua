package cn.sky.bloom;
import java.io.*;
import java.util.Random;
/** Deterministic ordinary synthetic display cues; only bundled offline sound bank. */
public final class FrozenReference {
 public static final int FRAMES=531015, MAGIC=0x51414231;
 public static void main(String[] args)throws Exception{
  Mix m=new Mix();
  for(int id:Mix.SOURCE_IDS)m.read(id,new FileInputStream("app/src/main/assets/"+id+".pcm"));
  Random r=new Random(20261229L);
  for(int i=0;i<202;i++){
   int sample=r.nextInt(FRAMES-4096);float gain=.12f+.72f*r.nextFloat(),pan=-.89f+1.78f*r.nextFloat(),speed=.70f+.32f*r.nextFloat();
   m.play(sample/(float)Mix.RATE,1+r.nextInt(5),gain,pan,speed);
  }
  m.play(0,2,.81f,-.61f,.91f);
  m.play((FRAMES-1800)/(float)Mix.RATE,0,.69f,.59f,.83f);
  try(DataOutputStream f=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(args[0])));
      OutputStream raw=new BufferedOutputStream(new FileOutputStream(args[1]))){
   f.writeInt(MAGIC);f.writeInt(FRAMES);f.writeInt(m.events.size());
   for(Mix.Hit h:m.events){f.writeInt(h.start);f.writeInt(h.end);f.writeInt(h.id);f.writeInt(Float.floatToRawIntBits(h.speed));
    f.writeInt(Float.floatToRawIntBits(h.left));f.writeInt(Float.floatToRawIntBits(h.right));f.writeInt(h.leftDelay);f.writeInt(h.rightDelay);}
   short[] pcm=new short[2048];int peak=0,first=0,tail=0;
   for(int pos=0;pos<FRAMES;pos+=1024){int n=Math.min(1024,FRAMES-pos);m.render(pos,n,pcm);
    for(int j=0;j<n*2;j++){int v=pcm[j];raw.write(v&255);raw.write((v>>>8)&255);peak=Math.max(peak,Math.abs(v));
     int z=pos+j/2;if(z<4096)first=Math.max(first,Math.abs(v));if(z>=FRAMES-4096)tail=Math.max(tail,Math.abs(v));}}
   if(peak<100||first==0||tail==0)throw new AssertionError("missing synthetic head or tail");
   System.out.println("frozen targetSamplesPerChannel="+FRAMES+" events="+m.events.size()+" firstPeak="+first+" tailPeak="+tail+" peak="+peak);
  }
 }
}