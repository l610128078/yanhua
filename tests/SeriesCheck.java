package cn.sky.bloom;
import java.util.*;
class SeriesCheck {
  static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
  static int[] settings(){int[] o=Arrays.copyOf(GiantMixCheck.setup(1,0),63);
    o[23]=2;o[32]=0;o[40]=0;o[20]=0;return o;}
  public static void main(String[] args)throws Exception{
    int[] o=settings();o[61]=(1<<29)|1|8;o[56]=4;o[59]=1;o[60]=0;
    check(GiantShow.solo(o)&&!GiantShow.stopAfterOne(o)&&GiantShow.interval(o)==4,"continuous");
    float[] pose=Show.upright(0,GiantShow.PITCH);
    RealityCheck.Track audio=new RealityCheck.Track();
    Show s=new Show(o,pose,audio);
    int mask=0,last=0;
    for(int i=0;i<240;i++){
      int n=s.frame(i/10f,pose,1.55f,2.75f);
      check(n<70000&&s.shells.isEmpty()&&s.city==null,"solo only");
      check(s.totalShells==i/40+1,"interval");
      if(i%40==0){
        int id=s.giant.kind;
        check(id!=last,"immediate repeat");last=id;
        mask|=1<<(id-1);
        if(i%120==80){check(mask==o[61],"all selected");mask=0;}
        if(i!=0)check(n>200,"tail was cut");
      }
    }
    check(audio.mixer.events.size()>=12,"repeated rise and bloom");
    for(int size=0;size<5;size++){
      o[55]=size;
      Show near=new Show(o,pose,null);
      near.frame(0,pose,1.7f,2.5f);
      float meters=near.giant.distance;
      check(meters>near.giant.radius&&meters<near.giant.radius*1.24,"close "+meters);
      near.frame(2,pose,3,4);check(near.giant.distance==meters,"zoom changes distance");
      int[] far=o.clone();far[59]=113;far[24]=1;
      RealityCheck.Track track=new RealityCheck.Track();
      Show away=new Show(far,pose,track);away.frame(0,pose,1.7f,2.5f);
      check(away.giant.distance==3000&&Math.abs(track.mixer.events.get(0).start-Mix.RATE*3000/343f)<2,"range and sound");
    }
    o[56]=5;o[60]=116;
    Show both=new Show(o,pose,null);both.frame(0,pose,2,2);both.frame(3.5f,pose,2,2);
    GiantShow first=both.giant;both.frame(123.4f,pose,2,2);
    check(both.giant==first&&first!=null&&!both.shells.isEmpty(),"mixed 120");
    both.frame(123.5f,pose,2,2);check(both.giant!=first,"repeat at 120");
    int[] p=GiantShow.preview(o,1004);
    check(GiantShow.stopAfterOne(p)&&GiantShow.pool(p)==8,"isolated preview");
    for(int j=0;j<NewYear.names.length;j++){
      int[] ny=NewYear.preview(o,NewYear.BASE+j);ny[6]=2;
      RealityCheck.Track track=new RealityCheck.Track();
      Show single=new Show(ny,pose,track);int peak=0;
      for(int f=0;f<NewYear.duration[j]*20;f++){
        peak=Math.max(peak,single.frame(f/20f,single.origin,2,1.4f));
        check(single.newYear.part==j&&single.shells.isEmpty(),"isolated "+j);
      }
      check(peak>80&&!track.mixer.events.isEmpty(),"stars and sound "+j);
    }
    int[] ny=settings();ny[54]=0;NewYear.save(ny,1L<<56|1L<<48|1L<<47);
    check(Flowers.mask(ny)==1L<<47&&NewYear.selection(ny)==257,"mask split");
    Show combined=new Show(ny,pose,null);combined.frame(0,pose,2,2);
    check(combined.newYear.part==0&&!combined.shells.isEmpty(),"mixed old/new");
    combined.frame(3.2f,pose,2,2);check(combined.newYear.part==8,"next pattern");
    Presets.apply(ny,1);check(NewYear.selection(ny)==0,"preset isolation");
    System.out.println("PASS giant distance, delay, overlapping trails, shuffled series and thirteen festival effects");
  }
}
