package cn.sky.bloom;
import java.util.*;
class SalvoCheck{
  static void ok(boolean b,String message){if(!b)throw new AssertionError(message);}
  static int[] options(int mode,int mask,int density){
    int[] o=Arrays.copyOf(SeriesCheck.settings(),65);
    o[54]=Integer.numberOfTrailingZeros(mask)+1;o[55]=1;o[56]=mode;o[61]=mask;
    o[63]=1;o[64]=density;o[60]=0;
    return o;
  }
  public static void main(String[] args)throws Exception{
    int pool=1|8|(1<<29);
    for(int mode=0;mode<6;mode++){
      int[] o=options(mode,pool,2);
      float[] pose=Show.upright(0,Show.elevation(o));
      RealityCheck.Track a=new RealityCheck.Track();
      Show s=new Show(o,pose,a);
      boolean ordinary=mode!=0&&mode!=4;
      float t=ordinary?3.5f:0;
      s.frame(0,pose,1.5f,2.1f);
      ok(!s.shells.isEmpty()==ordinary,"ordinary programme");
      s.frame(t,pose,1.5f,2.1f);
      ok(s.giants.size()==3,"all selected");
      int seen=0;Set<Float> centers=new HashSet<>();
      int before=a.mixer.events.size();
      s.frame(t+2.81f,pose,1.5f,2.1f);
      for(GiantShow g:s.giants){
        ok(g.start==t&&g.reported&&g.burst==t+2.8f,"same launch and burst");
        seen|=1<<(g.kind-1);centers.add(g.x);
        ok(s.giant.endTime()>=g.endTime(),"longest tail");
      }
      ok(seen==pool&&centers.size()==3&&a.mixer.events.size()>before,"selection, layout, audio");
      s.frame(t+4,pose,1.5f,2.1f);
      ok(s.giants.size()==(mode>=4?6:3),"rounds");
      ok(!GiantShow.simultaneous(GiantShow.preview(o,1001)),"single preview");
    }
    for(int q=0;q<3;q++){
      int prev=0,ascent=-1;
      for(int density=0;density<5;density++){
        int[] o=options(0,1,density);o[23]=q;
        Show s=new Show(o,Show.upright(0,GiantShow.PITCH),null);
        s.frame(0,s.origin,2,2);int n=s.frame(2.3f,s.origin,2,2);
        if(ascent<0)ascent=n;
        ok(ascent==n&&s.giant.count>prev,"only burst density changes");
        prev=s.giant.count;
      }
    }
    int[] all=options(5,0x3fffffff,4);
    Show crowd=new Show(all,Show.upright(0,Show.elevation(all)),null);
    for(int k=0;k<80;k++){
      int n=crowd.frame(k*.25f,crowd.origin,1.5f,2.1f);
      ok(n<70000&&crowd.giants.size()<=120,"bounded overlap");
    }
    ok(crowd.giants.size()>=60,"ongoing rounds");
    long every=0;
    for(int i=0;i<Flowers.ids.length;i++){
      for(int id:NewYear.members(i)){
        long b=Flowers.bit(id);
        ok((every&b)==0,"duplicate");every|=b;
        if(id>48)ok(NewYear.category[id-49]==i,"category");
      }
      int[] o=options(0,1,2);o[54]=0;o[0]=Flowers.names.length+i;
      Show group=new Show(o,crowd.origin,null);
      group.frame(0,group.origin,2,2);
      ok(!group.shells.isEmpty(),"group retains normal shells");
      if(NewYear.groupBits(i)!=0)ok(group.newYear!=null&&NewYear.category[group.newYear.part]==i,"group random");
    }
    ok(every==(1L<<(48+NewYear.names.length))-1,"complete library");
    System.out.println("PASS simultaneous 30 choices, timing, normal mix, 5 spark densities, all 61 tiles in 6 categories");
  }
}
