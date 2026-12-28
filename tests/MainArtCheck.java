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
  static float[] positions(Show s){float[] xy=new float[s.mainArtPoints*2];for(int i=0;i<s.mainArtPoints;i++){xy[i*2]=s.points.get(i*8);xy[i*2+1]=s.points.get(i*8+1);}return xy;}
  static int testPersistent(float fx,float fy)throws Exception{
    int[] o=ArtMixCheck.settings(2,2,0,0);o[GroundShow.MODE]=GroundShow.ORIGINAL;o[10]=fx<0?1:0;o[6]=2;o[47]=1;
    float pitch=(float)Show.elevation(o);float[] m=Show.upright(0,pitch);
    RealityCheck.Track track=new RealityCheck.Track();Show s=new Show(o,m,track);s.next=Float.MAX_VALUE;s.random.setSeed(721);
    s.setMainArt(ArtMixCheck.art(false,0).withDuration(8),ArtMixCheck.art(true,0).withDuration(3));
    s.frame(0,m,fx,fy);
    Show.Shell t=s.mainArt.textShell,p=s.mainArt.pictureShell;
    require(t!=null&&p!=null&&t.persistent&&p.persistent&&s.shells.size()==2,"two independent ordinary world shells scheduled once");
    require(t.time>0&&p.time>0&&t.delay>0&&p.delay>0,"normal flight before explosion "+t.time+"/"+p.time);
    require(s.mainArtPoints<=170,"no already-formed screen art before explosion");
    require(Math.hypot(t.x-p.x,t.y-p.y)>1||Math.abs(t.z-p.z)>1,"distinct real-space firing sites");
    Show.Shell early=t.time<p.time?t:p,late=early==t?p:t;
    s.frame(early.time-.20f,m,fx,fy);require(!early.mainAudio&&!late.mainAudio,"no premature burst sound");
    s.frame(early.time+.04f,m,fx,fy);require(early.mainAudio,"burst cue from ordinary shell");
    s.frame(late.time+.04f,m,fx,fy);require(late.mainAudio,"second burst cue");
    float a=Math.max(t.time,p.time)+MainArt.HOLD+.6f;
    int count=s.frame(a,m,fx,fy),first=s.mainArtPoints;
    require(first>200&&first<=MainArt.MAX_HELD_POINTS&&count>=first,"formed visible persistent work within budget "+first);
    float[] original=positions(s);float color=s.points.get(3);int sounds=track.mixer.events.size();
    float[] away=Show.upright(Math.PI,-pitch);
    s.frame(a+20,away,fx,fy);require(s.mainArtPoints==0,"turning away must not follow screen");
    s.frame(a+40,m,fx,fy);require(s.mainArtPoints==first&&Arrays.equals(original,positions(s)),"return to exactly same world projection");
    require(s.points.get(3)!=color,"held sparks still twinkle");
    require(s.shells.size()==2&&s.mainArt.textShell==t&&s.mainArt.pictureShell==p&&track.mixer.events.size()==sounds,"no new shells or repeated audio after hold");
    float[] e=new float[HorizonMask.COLS],c=new float[HorizonMask.COLS],g=new float[HorizonMask.COLS];Arrays.fill(e,2);Arrays.fill(c,1);
    s.horizon=new HorizonMask(e,c,g,false);s.frame(a+45,m,fx,fy);require(s.mainArtPoints==0,"held work respects temporary foreground");
    s.horizon=null;s.frame(a+50,m,fx,fy);require(Arrays.equals(original,positions(s)),"occlusion did not relocate or destroy persistent work");
    s.frame(a+52,m,fx*1.15f,fy*1.15f);require(s.mainArtPoints>0,"zoom projects the same world positions");
    s.frame(a+54,m,fx,fy);require(Arrays.equals(original,positions(s)),"zoom return restores exact projection");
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
    // A narrow artwork should favour the actual strip of visible sky,
    // even when the rectangular bounding box would straddle a roof.
    int[] planOptions=ArtMixCheck.settings(1,2,0,0);
    Show planShow=new Show(planOptions,Show.upright(0,Show.elevation(planOptions)),null);
    planShow.m=planShow.origin;planShow.fx=2;planShow.fy=2;
    java.nio.ByteBuffer matte=java.nio.ByteBuffer.allocate(64*64*4);
    for(int i=0;i<4096;i++)if(i/64<33)matte.put(i*4+3,(byte)255);
    planShow.foreground=new Foreground.View(matte,64,new float[]{1,0,0,0,1,0,0,0,1});
    SparkArt line=ArtMixCheck.art(false,0);Arrays.fill(line.y,0);
    MainArt.Plan picked=MainArt.plan(planShow,false,false,line);
    require(picked.level>0&&MainArt.projectionScore(planShow,picked,line)>.9,"place strokes above roof before launch");
    int portrait=testPersistent(2.0f,1.2f),landscape=testPersistent(1.8f,3.0f),mirror=testPersistent(-2.0f,1.2f);
    int[] groundOptions=ArtMixCheck.settings(1,2,0,0);groundOptions[GroundShow.MODE]=GroundShow.ONLY;
    Show ground=new Show(groundOptions,Show.upright(0,.25),null);ground.setMainArt(text,image);
    ground.frame(10,ground.origin,2,1.2f);require(ground.mainArtPoints==0&&!ground.mainArt.launched&&ground.shells.isEmpty(),"only-ground mode still does not launch aerial art");
    System.out.println("PASS v2 migration, independent 3–10 second finite durations, main roles and pause; normal lift/burst, world anchor, away/back, mirror/zoom, temporary occlusion, twinkle and no repeat audio; held points "+portrait+"/"+landscape+"/"+mirror);
  }
}
