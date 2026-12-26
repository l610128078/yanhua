package cn.sky.bloom;
import java.util.*;
final class GroundCheck {
  static void ok(boolean v,String label){if(!v)throw new AssertionError(label);}
  static int[] options(int id){
    int[] a=Arrays.copyOf(ObservationCheck.opts(0,1),45);
    a[40]=1;a[41]=1<<id;a[42]=1;a[43]=1;a[6]=2;a[4]=1;a[3]=0;a[7]=0;
    return a;
  }
  public static void main(String[] args)throws Exception{
    ok(GroundShow.mode(new int[40])==0,"upgrade");
    SceneReviewDemo.Track audio=new SceneReviewDemo.Track();
    Set<Integer> shapes=new HashSet<>();
    for(int id=0;id<32;id++){
      int[] o=GroundShow.preview(options(id),id);o[6]=2;
      ok(GroundShow.pick(GroundShow.mask(o),0)==id,"selection");
      float[] pose=Show.upright(0,Show.elevation(o));
      Show s=new Show(o,pose,audio);
      int before=audio.mix.events.size(),hash=1;
      for(int frame=0;frame<80;frame++){
        int n=s.frame(frame*.05f,pose,3,4);
        if(frame==25){
          ok(n>10,"preview "+id);
          for(int j=0;j<n*8;j++){
            float value=s.points.get(j);ok(Float.isFinite(value),"finite");
            if(j%8<2)hash=31*hash+Float.floatToIntBits(value);
          }
        }
        ok(s.shells.isEmpty()&&s.city==null&&s.near==null,"leaked aerial layer");
      }
      ok(audio.mix.events.size()>before,"audition "+id);
      ok(shapes.add(hash),"duplicate geometry "+id);
      ok(FlowerInfo.previewOptions(o,2)[40]==0,"air preview");
    }
    for(int p=0;p<6;p++)for(int mode=1;mode<=3;mode++){
      int[] o=options(0);o[40]=mode;o[41]=0x80000001;o[44]=p;o[33]=2;o[6]=0;
      o[23]=p%3;
      int start=audio.mix.events.size();
      float[] pose=Show.upright(.17,Show.elevation(o));
      Show s=new Show(o,pose,audio);
      for(int i=0;i<100;i++){
        int count=s.frame(.1f*i,pose,1.9f,2.6f);
        ok(count<=70000,"points");
        if(s.ground!=null)for(GroundShow.Station station:s.ground.stations)
          if(station.start>=0)ok(station.kind==0||station.kind==31,"filter");
      }
      ok((s.ground!=null)==(mode!=3)&&s.near==null,"ground mode");
      ok((s.totalShells>0)==(mode!=1),"air mode");
      ok(audio.mix.events.size()==start,"mute");
    }
    System.out.println("PASS 32 ground shapes, preview, audio, isolation, 6 patterns, quality and selection");
  }
}
