package cn.sky.bloom;
import java.io.*;
import java.nio.*;
import java.util.*;

/** Exact host scene timeline, not Android MediaCodec or physical camera. */
final class GardenLongCheck {
  static void require(boolean v,String s){if(!v)throw new AssertionError(s);}
  static final class Capture extends Sound {
    final Mix mixer=new Mix();
    float visual;
    int cues=0,left=0,right=0;
    Capture()throws Exception{
      recorded=true;
      mixer.readField(new FileInputStream("app/src/main/assets/kamakura.bin"),
          new FileInputStream("app/src/main/assets/field-extra.bin"),new FileInputStream("app/src/main/assets/field-long.bin"));
    }
    public void play(float t,int id,float gain,float pan,float rate){
      require(Math.abs(t-visual)<.0001f,"audio cue anchored to actual frame "+t+" "+visual);
      require(id>=100&&id<=111,"field cue");
      if(pan<-.01f)left++;
      if(pan>.01f)right++;
      cues++;
      int before=mixer.events.size();mixer.play(t,id,gain,pan,rate);
      if(mixer.events.size()>before){
        Mix.Hit h=mixer.events.get(mixer.events.size()-1);
        require(Math.abs(h.start-Math.round(visual*Mix.RATE))<=1,"PCM event aligned "+h.start);
      }
    }
  }
  static double quantile(long[] data,double q){long[] clone=data.clone();Arrays.sort(clone);return clone[(int)Math.min(clone.length-1,Math.ceil(clone.length*q)-1)]/1e6;}
  static void render(int q,boolean portrait,boolean save)throws Exception{
    String name=(portrait?"portrait":"landscape")+(save?"":"-q"+q);
    File dir=new File("out/garden/qa");dir.mkdirs();
    int[] o=GardenCheck.settings(q,2);o[Mix.SOURCE]=1;o[AudioTiming.KEY]=AudioTiming.SYNC;
    float[] pose=Show.upright(0,Show.elevation(o));
    Capture audio=new Capture();Show scene=new Show(o,pose,audio);
    int width=portrait?1080:1920,height=portrait?1920:1080;
    Framing framing=new Framing(width,height,1920,1080,portrait?90:0,1584f,true,false);
    float fx=framing.fx,fy=framing.fy;
    require(Math.abs(fx*width-fy*height)<.01f,"equal pixel focal scale (no stretch)");
    long[] times=new long[900];int peaks=0,smoke=0,visible=0,oldSmoke=0,unique=0,previousHash=0;
    DataOutputStream stream=save?new DataOutputStream(new BufferedOutputStream(new FileOutputStream(new File(dir,name+".bin")))):null;
    try{
      for(int i=0;i<900;i++){
        float t=i/30f;
        audio.visual=t;
        long start=System.nanoTime();int n=scene.frame(t,pose,fx,fy);times[i]=System.nanoTime()-start;
        GardenAtmosphere.Layers l=scene.gardenLayers;
        require(n<=70000&&scene.smokeCount<=4096,"bounded scene");
        require(l.sparks.limit()/8==n-l.firstSpark&&l.clouds.limit()/8==scene.smokeCount-l.firstCloud,"exact buffer");
        peaks=Math.max(peaks,n);smoke=Math.max(smoke,scene.smokeCount);
        if(n>0)visible++;
        if(i>=505&&i<=510)oldSmoke=Math.max(oldSmoke,scene.smokeCount);
        int hash=1;
        for(int j=0;j<l.sparks.limit();j+=31)hash=31*hash+Float.floatToIntBits(l.sparks.get(j));
        for(int j=0;j<l.clouds.limit();j+=31)hash=31*hash+Float.floatToIntBits(l.clouds.get(j));
        if(i==0||hash!=previousHash)unique++;
        previousHash=hash;
        if(save)GardenCheck.write(stream,l);
      }
    }finally{if(stream!=null)stream.close();}
    require(visible>880&&unique>880&&oldSmoke>25,"continuous scene across loop "+visible+" "+unique+" "+oldSmoke);
    require(audio.cues>100&&audio.left>0&&audio.right>0&&audio.mixer.events.size()>100,"aligned field cues");
    if(save){
      int sampleFrames=Mix.RATE*30;short[] block=new short[2048];ByteBuffer bytes=ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
      long active=0,clipped=0,energy=0;
      try(OutputStream pcm=new BufferedOutputStream(new FileOutputStream(new File(dir,name+".pcm")))){
        for(int n=0;n<sampleFrames;){
          int len=Math.min(1024,sampleFrames-n);audio.mixer.render(n,len,block);bytes.clear();
          for(int j=0;j<2*len;j++){short v=block[j];bytes.putShort(v);active+=v!=0?1:0;clipped+=Math.abs((int)v)==32767?1:0;energy+=Math.abs((int)v);}
          pcm.write(bytes.array(),0,len*4);n+=len;
        }
      }
      require(active>sampleFrames/3&&energy>1000&&clipped<sampleFrames/100,"non-silent bounded PCM");
      System.out.println(name+" PCM samples="+sampleFrames+" stereoActive="+active+" clipped="+clipped);
    }
    System.out.printf(Locale.ROOT,"%s q=%d frames=900 visible=%d distinct=%d loopSmoke=%d peakLight=%d peakSmoke=%d cues=%d mixed=%d pan=%d/%d CPU-frame-ms p50=%.3f p95=%.3f max=%.3f%n",
      name,q,visible,unique,oldSmoke,peaks,smoke,audio.cues,audio.mixer.events.size(),audio.left,audio.right,quantile(times,.5),quantile(times,.95),quantile(times,1));
  }
  static float opacity(Show scene){
    float sum=0;FloatBuffer b=scene.gardenLayers.clouds;
    for(int i=6;i<b.limit();i+=8)sum+=b.get(i);
    return sum;
  }
  static void pressureSmokeAndView(){
    for(int q=0;q<3;q++){
      int[] normal=GardenCheck.settings(q,1),dense=GardenCheck.settings(q,2),off=GardenCheck.settings(q,0);
      float[] pose=Show.upright(0,Show.elevation(dense));
      Show a=new Show(normal,pose,null),b=new Show(dense,pose,null),c=new Show(off,pose,null);
      a.frame(10,pose,1.65f,2.933333f);b.frame(10,pose,1.65f,2.933333f);c.frame(10,pose,1.65f,2.933333f);
      float normalOpacity=opacity(a),denseOpacity=opacity(b);int fullSmoke=b.smokeCount;
      require(c.smokeCount==0&&normalOpacity>1&&denseOpacity>normalOpacity*1.35f,"three smoke strengths");
      for(int i=0;i<120;i++)b.reportFrameCost(60);
      b.frame(10,pose,1.65f,2.933333f);
      int pressureSmoke=b.smokeCount;float pressureOpacity=opacity(b);
      require(pressureSmoke>100&&pressureOpacity>denseOpacity*.47f&&pressureSmoke<=fullSmoke,"pressure does not erase colored smoke");
      for(int i=0;i<120;i++)b.reportFrameCost(4);
      b.frame(10,pose,1.65f,2.933333f);require(b.smokeCount==fullSmoke,"pressure recovery");
      b.frame(10,Show.upright(Math.PI,0),1.65f,2.933333f);require(b.smokeCount==0,"world anchored, away");
      int restored=b.frame(10,pose,1.65f,2.933333f);require(restored>1000&&b.smokeCount==fullSmoke,"return");
      int zoom=b.frame(10,pose,2.31f,4.106666f);require(zoom>100&&b.smokeCount>100,"zoom retains world scene");
      int[] sectorCounts=new int[13];
      for(int i=0;i<=12;i++){
        float[] orbitPose=Show.upright(i*Math.PI/6,Show.elevation(dense));
        sectorCounts[i]=b.frame(10,orbitPose,1.65f,2.933333f);
      }
      require(sectorCounts[6]==0&&Math.abs(sectorCounts[0]-sectorCounts[12])<=4&&sectorCounts[0]>1000,"360 degree world anchor");

      System.out.printf(Locale.ROOT,"quality %d smoke off/natural/dense opacity=0/%.2f/%.2f pressure count %d→%d opacity %.2f return=%d zoom=%d%n",q,normalOpacity,denseOpacity,fullSmoke,pressureSmoke,pressureOpacity,restored,zoom);
    }
  }
  public static void main(String[] args)throws Exception{
    pressureSmokeAndView();
    if(args.length==0)for(int q=0;q<3;q++)for(boolean p:new boolean[]{false,true})render(q,p,q==Quality.STANDARD);
  }
}
