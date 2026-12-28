package cn.sky.bloom;

import java.io.*;
import java.util.*;

final class MainArtCheck {
  static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
  static byte[] oldCatalog(SparkArt text,SparkArt picture)throws IOException{
    ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream d=new DataOutputStream(bytes);
    d.writeInt(ArtCollection.MAGIC_V2);d.writeBoolean(true);d.writeByte(2);
    for(SparkArt work:new SparkArt[]{text,picture}){
      d.writeUTF(work.color?"旧图片":"旧文字");d.writeBoolean(true);
      byte[] data=work.bytes();d.writeInt(data.length);d.write(data);
    }
    return bytes.toByteArray();
  }
  static int testPersistent(float fx,float fy,boolean groundOnly){
    int[] o=ArtMixCheck.settings(2,5,4,5);
    if(groundOnly)o[GroundShow.MODE]=GroundShow.ONLY;
    Show s=new Show(o,Show.upright(0,.25),null);
    s.setMainArt(ArtMixCheck.art(false,0).withDuration(8),ArtMixCheck.art(true,0).withDuration(3));
    s.designs=new SparkArt[]{ArtMixCheck.art(true,0).withDuration(10)};
    float[] m=Show.upright(.5,.25);
    int n=s.frame(0,m,fx,fy);
    int first=s.mainArtPoints;
    require(n>=first&&first>800&&first<=MainArt.MAX_POINTS,"initial two main works");
    float prev=s.points.get(0);
    for(int i=0;i<first*8;i+=8){
      float x=s.points.get(i),y=s.points.get(i+1);
      require(Math.abs(x)<.97&&y>=-.04&&y<.97,"upper safe region "+x+","+y);
    }
    MainArt.Work t=s.mainArt.text,p=s.mainArt.picture;
    if(Math.abs(fy/fx)<.88)require(t.cy>p.cy+.25f,"portrait vertical slots");
    else require(p.cx>t.cx+.5f,"landscape side by side");
    for(int i=1;i<=8;i++){
      int total=s.frame(i*9.8f,Show.upright(.5+i*.52,.25),fx,fy);
      require(s.mainArtPoints>800&&s.mainArtPoints<=MainArt.MAX_POINTS,"persistent beyond any set duration");
      require(total>=s.mainArtPoints&&total<=70000,"global hard cap");
    }
    require(s.points.get(0)!=prev,"main work is animated");
    return first;
  }
  public static void main(String[] args)throws Exception{
    SparkArt text=ArtMixCheck.art(false,0),image=ArtMixCheck.art(true,0),other=ArtMixCheck.art(false,1);
    ArtCollection c=ArtCollection.read(oldCatalog(text,image));
    require(c.entries.size()==2&&c.activeCount()==2&&c.entries.get(0).seconds==5&&c.main(false)==null,"previous format migration");
    c.add("另一个文字",other);c.duration(0,3);c.duration(1,10);c.duration(2,8);
    c.main(0,true);c.main(1,true);c.main(2,true);
    require(!c.entries.get(0).main&&c.entries.get(1).main&&c.entries.get(2).main,"unique independent main roles");
    c.set(2,false);
    require(c.active().length==2&&c.main(false).seconds==8&&c.main(true).seconds==10,"main independent of mixing");
    ArtCollection saved=ArtCollection.read(c.bytes());
    require(saved.entries.get(0).seconds==3&&saved.entries.get(1).seconds==10&&saved.entries.get(2).seconds==8,"duration persisted per entry");
    require(saved.main(false)!=null&&saved.main(true)!=null&&saved.activeCount()==2,"main settings persisted");
    saved.enabled=false;require(saved.main(false)==null&&saved.main(true)==null&&saved.active()==null,"global pause");
    saved.all();require(saved.activeCount()==3&&saved.main(false)!=null,"enable restores roles");
    for(int seconds:new int[]{3,5,8,10}){
      int[] o=FlowerInfo.previewOptions(ArtMixCheck.settings(1,2,0,0),41);
      Show s=new Show(o,Show.upright(0,Show.elevation(o)),null);
      s.previewDesign=text.withDuration(seconds);
      s.frame(0,s.origin,1.8f,2.7f);s.next=Float.MAX_VALUE;
      Show.Shell shell=s.shells.get(0);
      require(shell.life==seconds,"custom duration exactly selected");
      require(s.frame(shell.time+seconds*.73f,s.origin,1.8f,2.7f)>150,"late frame beyond old cutoff if long");
      require(s.frame(shell.time+seconds*1.04f+.3f,s.origin,1.8f,2.7f)==0,"finite burnout");
    }
    int portrait=testPersistent(2.0f,1.2f,false),landscape=testPersistent(2.0f,3.2f,false);
    int mirror=testPersistent(-2.0f,1.2f,true);
    // Placement never bypasses horizon occlusion, even for continuous works.
    int[] o=ArtMixCheck.settings(1,2,0,0);
    Show hidden=new Show(o,Show.upright(0,.25),null);hidden.setMainArt(text,image);
    float[] edges=new float[HorizonMask.COLS],confidence=new float[HorizonMask.COLS],geometry=new float[HorizonMask.COLS];
    Arrays.fill(edges,1.5f);Arrays.fill(confidence,1f);
    hidden.horizon=new HorizonMask(edges,confidence,geometry,false);
    hidden.frame(0,hidden.origin,2,1.2f);
    require(hidden.mainArtPoints==0,"main works cannot bypass occluder");
    System.out.println("PASS v2 migration, independent 3–10 second durations, main roles, pause, finite burnout, continuous animated portrait/landscape/mirror main works, mask and budget; points "+portrait+"/"+landscape+"/"+mirror);
  }
}
