package cn.sky.bloom;
import java.util.Arrays;
final class GiantMixCheck {
  static void ok(boolean v,String m){if(!v)throw new AssertionError(m);}
  static int[] setup(int kind,int mode){
    int[] o=Arrays.copyOf(GiantShowCheck.options(1,kind,4,4),59);
    o[56]=mode;o[58]=1;o[47]=1;o[6]=2;o[45]=0;o[24]=0;
    return o;
  }
  static void continuous(int kind,int timing)throws Exception{
    RealityCheck.Track track=new RealityCheck.Track();
    int[] o=setup(kind,0);o[24]=timing;
    float[] pose=Show.upright(0,GiantShow.PITCH);
    Show s=new Show(o,pose,track);
    s.frame(0,pose,1.5f,2.4f);
    s.frame(2.8f,pose,1.5f,2.4f);s.frame(3.7f,pose,1.5f,2.4f);
    Mix m=track.mixer;
    ok(m.events.size()==(kind==20||kind==30?3:2),"release count");
    int launch=m.events.get(0).start,burst=m.events.get(1).start;
    ok(Math.abs(burst-launch-Math.round(2.8f*Mix.RATE))<=1,"onset separation");
    ok(Math.abs(launch-Math.round(AudioTiming.travel(o,s.giant.distance)*Mix.RATE))<=1,"travel");
    for(Mix.Hit hit:m.events)ok(hit.id>=27&&hit.id<34&&hit.speed==1&&hit.end<=s.giant.endTime()*Mix.RATE,"real tail before stop");
    int quiet=0,max=0;short[] pcm=new short[2048];
    for(int pos=launch;pos<burst+10*Mix.RATE;pos+=1024){
      m.render(pos,1024,pcm);long energy=0;
      for(short v:pcm)energy+=(long)v*v;
      quiet=energy<2048*32*32?quiet+1:0;max=Math.max(max,quiet);
    }
    ok(max<5,"audible gap in field audio "+max);
    System.out.println("giant "+kind+" timing "+timing+" quiet blocks "+max);
  }
  public static void main(String[] args)throws Exception{
    for(int id:new int[]{1,20,30})for(int t=0;t<=1;t++)continuous(id,t);
    for(int mode=1;mode<=3;mode++){
      int[] o=setup(19,mode);o[40]=GroundShow.BOTH;
      int[] saved=o.clone();
      float[] pose=Show.upright(0,Show.elevation(o));
      Show s=new Show(o,pose,null);
      s.frame(0,pose,2,2);
      ok(s.giant==null&&s.ground!=null&&!s.shells.isEmpty(),"ordinary start");
      s.frame(3.5f,pose,2,2);GiantShow g=s.giant;
      ok(g!=null&&GiantShow.mixed(o)&&!GiantShow.solo(o),"mixed giant");
      int n=s.frame(8,pose,2,2);ok(n>1000&&n<=70000&&s.ground!=null,"mixed budget");
      s.frame(29,pose,2,2);ok((s.giant!=g)==(mode==2),"24s period");
      s.frame(45,pose,2,2);ok((s.giant!=g)==(mode!=1),"40s period");
      ok(Arrays.equals(saved,o),"ordinary choices changed");
      ok(GiantShow.solo(GiantShow.preview(o,1019)),"preview leaked mixed mode");
      ok(SettingSections.visible(0,o)&&SettingSections.visible(GiantShow.MODE,o),"ordinary settings and giant settings accessible");
    }
    System.out.println("PASS unbroken field playback, timing, isolated preview, mixed schedules");
  }
}
