package cn.sky.bloom;

import java.io.*;
import java.nio.*;
import java.util.*;

/** Original offline scene proof for #21. Shared deterministic virtual scene,
 * actual Show particles and Mix audio, no real camera footage or music. */
final class SceneReviewDemo {
  static final int FPS=20,SECTION=8,CITY=10;
  static final class Track extends Sound {
    final Mix mix=new Mix();
    Track()throws Exception{for(int id:Mix.SOURCE_IDS)mix.read(id,new FileInputStream("app/src/main/assets/"+id+".pcm"));}
    @Override void play(float t,int id,float gain,float pan,float speed){mix.play(t,id,gain,pan,speed);}
    void save(File target,int seconds)throws Exception{
      try(FileOutputStream out=new FileOutputStream(target)){
        short[] block=new short[2048];ByteBuffer b=ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
        for(int pos=0;pos<seconds*Mix.RATE;pos+=1024){
          int n=Math.min(1024,seconds*Mix.RATE-pos);mix.render(pos,n,block);
          b.asShortBuffer().put(block,0,n*2);out.write(b.array(),0,n*4);
        }
      }
    }
  }
  static void stream(DataOutputStream out,FloatBuffer data,int count)throws Exception{
    out.writeInt(count);byte[] b=new byte[count*32];ByteBuffer.wrap(b).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data);out.write(b);
  }
  static void frame(DataOutputStream out,Show s,float t,float[] pose,float fx,float fy)throws Exception{
    int n=s.frame(t,pose,fx,fy);stream(out,s.smokePoints,s.smokeCount);stream(out,s.points,n);
  }
  static float[] scenicPose(float t){
    // Same angular path for every viewpoint; look up, down, around, and return.
    double yaw=t<1?0:t<7?2*Math.PI*(t-1)/6:0;
    double pitch=Math.toRadians(16+34*Math.cos(t/SECTION*2*Math.PI));
    return Show.upright(yaw,pitch);
  }
  public static void main(String[] args)throws Exception{
    File dir=new File("out/scene-review");dir.mkdirs();
    try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(new File(dir,"scenes.bin"))))){
      Track track=new Track();
      for(int mode=0;mode<5;mode++){
        int[] o=ObservationCheck.opts(mode,Quality.STANDARD);
        o[0]=0;o[1]=2;o[3]=0;o[4]=2;o[6]=2;o[13]=4;o[15]=4;o[21]=4;o[Presets.SMOKE]=1;
        Show s=new Show(o,Show.upright(0,.27),track);s.random.setSeed(570);s.cityRandom.setSeed(9173);
        s.audioOffset=-mode*SECTION;
        for(int i=0;i<SECTION*FPS;i++){float t=i/(float)FPS;frame(out,s,t,scenicPose(t),2.05f,1.55f);}
      }
      track.save(new File(dir,"scenes.pcm"),5*SECTION);
    }
    try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(new File(dir,"density.bin"))))){
      Track track=new Track();
      int[] old=Arrays.copyOf(DensityCheck.opts(6,4,5),24);old[6]=0;old[18]=1;old[Quality.KEY]=1;
      int[] next=Arrays.copyOf(old,39);next[6]=2;next[Density.CUSTOM_KEY]=25;
      Show a=new Show(old,Show.upright(0,.10),null),b=new Show(next,Show.upright(0,.10),track);
      a.random.setSeed(570);b.random.setSeed(570);a.cityRandom.setSeed(9173);b.cityRandom.setSeed(9173);
      for(int i=0;i<CITY*FPS;i++){
        float t=i/(float)FPS;float[] pose=Show.upright(.28*t,.10+.04*Math.sin(t));
        frame(out,a,t,pose,2.4f,1.9f);frame(out,b,t,pose,2.4f,1.9f);
      }
      track.save(new File(dir,"density.pcm"),CITY);
    }
    // A deliberately synthetic camera sample and matching normalized mask.
    // Two otherwise identical scenes, clipping on/off, include dark fallback.
    try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(new File(dir,"mask.bin"))))){
      int[] o=ObservationCheck.opts(Observation.GROUND,Quality.STANDARD);o[6]=0;o[13]=0;o[15]=0;o[21]=4;
      float[] pose=Show.upright(0,0);Show a=new Show(o,pose,null),b=new Show(o,pose,null);
      a.random.setSeed(93);b.random.setSeed(93);a.next=b.next=Float.MAX_VALUE;
      for(int k=0;k<4;k++){
        float at=k*.7f,range=300+k*40,level=-230;
        a.shells.add(a.new Shell(at,0,level,0,range,.7f,2));
        b.shells.add(b.new Shell(at,0,level,0,range,.7f,2));
      }
      HorizonMask previous=null;
      for(int f=0;f<8*FPS;f++){
        float t=f/(float)FPS;
        if(f%8==0)previous=HorizonMask.analyze(HorizonCheck.sample(64,64,t<5?0:1),64,64,pose,2.4f,1.9f,previous);
        b.horizon=previous;
        frame(out,a,t,pose,2.4f,1.9f);frame(out,b,t,pose,2.4f,1.9f);
      }
    }
  }
}
