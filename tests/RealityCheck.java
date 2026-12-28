package cn.sky.bloom;
import java.io.*;
import java.nio.*;
import java.util.*;

final class RealityCheck {
  static void ok(boolean b,String reason){if(!b)throw new AssertionError(reason);}
  static final class Track extends Sound {
    final Mix mixer=new Mix();
    Track()throws Exception{
      recorded=true;
      mixer.readField(new FileInputStream("app/src/main/assets/kamakura.bin"),
          new FileInputStream("app/src/main/assets/field-extra.bin"),new FileInputStream("app/src/main/assets/field-long.bin"));
    }
    public void play(float t,int id,float gain,float pan,float rate){
      ok(id>=100&&id<=111,"legacy cue "+id);
      mixer.play(t,id,gain,pan,rate);
    }
    void reset(){mixer.first=0;mixer.events.clear();Arrays.fill(mixer.occupied,0);}
  }
  static void scene(int light,int shade){
    int n=64;
    byte[] rgba=new byte[n*n*4];
    for(int i=0;i<n*n;i++){
      int x=i%n,y=i/n;
      boolean wall=x<20&&y<41;
      boolean tree=x==45||y==45&&x>25||x==28&&y>44&&y<49;
      Arrays.fill(rgba,i*4,i*4+3,(byte)(wall||tree?shade:light));
      if(x==31&&y==51)rgba[i*4+1]=(byte)(light+27);
    }
    ByteBuffer map=Foreground.estimate(rgba,n);
    ok(map!=null,"sky");
    for(int[] p:new int[][]{{6,40,1},{6,41,0},{45,42,1},{31,45,1},{32,46,0},{31,51,1}})
      ok((map.get(4*(p[1]*n+p[0])+3)&255)==p[2]*255,"edge "+Arrays.toString(p));
  }
  public static void main(String[] args)throws Exception{
    scene(180,40);scene(27,4);
    ok(Foreground.estimate(new byte[64*64*4],64)==null,"black frame");
    float[] r=Show.upright(.34,.7),w=new float[9];
    Foreground.warp(w,r,-2,3,r,-4,3);
    ok(Math.abs(w[0]-.5)<.001&&Math.abs(w[4]-1)<.001&&Math.abs(w[8]-1)<.001,"zoom");
    Foreground.warp(w,Show.upright(0,0),2,3,Show.upright(.1,0),2,3);
    ok(Math.abs(Math.abs(w[6]/w[8])-2*Math.tan(.1))<.001,"rotation");
    Track track=new Track();Mix m=track.mixer;
    m.play(0,1,1,0,1);ok(m.events.isEmpty(),"fallback");
    m.play(0,FieldAudio.SOFT,.5f,0,.76f);
    short[] out=new short[2048];m.render(0,1024,out);
    for(int i=0;i<1024;i++)ok(out[2*i]==m.samples[0][i]/2&&out[2*i+1]==out[2*i],"raw PCM");
    for(int side:new int[]{-1,1}){
      track.reset();m.play(0,FieldAudio.BOOM,.4f,FieldAudio.spread(.8f,side),1);
      Mix.Hit h=m.events.get(0);
      ok((h.right-h.left)*side>0&&(h.leftDelay-h.rightDelay)*side>0,"stereo");
    }
    for(int id=1;id<=48;id++)for(int mode=0;mode<2;mode++){
      track.reset();
      int[] o=Arrays.copyOf(AudioSyncCheck.options(id,mode,1,2),48);o[47]=1;
      float[] pose=Show.upright(0,Show.elevation(o));
      Show s=new Show(o,pose,track);s.frame(0,pose,2,2);s.next=Float.MAX_VALUE;
      Show.Shell h=s.shells.get(0);
      s.frame(h.time-.07f,pose,2,2);s.frame(h.time+.04f,pose,2,2);
      ok(m.events.size()>=2,"launch and burst "+id);
      ok(Math.abs(m.events.get(1).start-Math.round(AudioTiming.at(o,h.time+.04f,h.distance)*Mix.RATE))<=1,"sync "+id);
      if(Flowers.split(id)){
        int before=m.events.size();
        s.frame(h.time+.09f+Flowers.splitTime(id),pose,2,2);
        ok(m.events.size()>before,"secondary "+id);
      }
      for(Mix.Hit hit:m.events)ok(hit.speed==1,"pitch");
    }
    for(int id=0;id<32;id++){
      track.reset();
      int[] o=Arrays.copyOf(GroundShow.preview(GroundCheck.options(id),id),48);o[6]=2;o[47]=1;
      float[] pose=Show.upright(0,Show.elevation(o));
      Show s=new Show(o,pose,track);
      for(int j=0;j<40;j++)s.frame(j*.083f,pose,3,4);
      ok(!m.events.isEmpty(),"ground "+id);
    }
    System.out.println("PASS 48 aerial x 2 timings, 32 ground, stereo, PCM identity, building, leaves, night, warp");
  }
}
