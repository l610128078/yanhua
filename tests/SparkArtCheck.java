package cn.sky.bloom;
import java.util.*;
import java.io.*;

final class SparkArtCheck {
  static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
  public static void main(String[] args)throws Exception{
    check(SparkArt.lines("新年快乐").equals("新年快乐"),"Chinese");
    check(SparkArt.lines("新年快乐万事如意").equals("新年快乐\n万事如意"),"two lines");
    check(SparkArt.lines("123🌟567").equals("123🌟\n567"),"Unicode");
    for(String bad:new String[]{"  ","1234567890123","a\nb\nc","1234567\n2"}){
      try{SparkArt.lines(bad);throw new AssertionError(bad);}catch(IllegalArgumentException expected){}
    }
    int[] p=new int[192*192];
    try{SparkArt.sample(p,192,192,true,false);throw new AssertionError("empty");}
    catch(IllegalArgumentException expected){}
    for(int y=40;y<120;y++)for(int x=20;x<180;x++)p[y*192+x]=x<80?0xffff0000:0xff00ff00;
    SparkArt picture=SparkArt.sample(p,192,192,true,false),outline=SparkArt.sample(p,192,192,true,true);
    check(picture.rgb.length==1600&&outline.rgb.length<1600&&outline.rgb.length>300,"edges");
    check(picture.y[0]>.44&&picture.y[0]<.49&&picture.x[0]<0&&picture.rgb[0]==0xff0000,"aspect");
    check(picture.rgb[1599]==0x00ff00,"color");
    SparkArt text=SparkArt.sample(p,192,192,false,false);
    check(Arrays.equals(picture.bytes(),SparkArt.read(picture.bytes()).bytes()),"storage");
    try{SparkArt.read(Arrays.copyOf(text.bytes(),12));throw new AssertionError("truncated");}catch(IOException expected){}
    RealityCheck.Track track=new RealityCheck.Track();
    for(int mirror=0;mirror<2;mirror++){
      int[] o=Arrays.copyOf(AudioSyncCheck.options(1,0,1,2),48);o[47]=1;o[10]=mirror;
      float[] pose=Show.upright(.47,Show.elevation(o));
      Show s=new Show(o,pose,track);s.designs=new SparkArt[]{text,picture};
      float fx=mirror==1?-2:2;
      track.reset();s.frame(0,pose,fx,2);
      check(s.shells.size()==1,"no duplicate");
      Show.Shell first=s.shells.get(0);
      check(first.design==text&&first.n==1600,"first text");
      float x=0,y=0;
      for(int k=0;k<3;k++){x+=first.star[k]*pose[3*k];y+=first.star[k]*pose[3*k+1];}
      check(x*fx<0&&y>0,"readable orientation");
      check(s.frame(first.time+.37f,pose,fx,2)>1000,"render");
      check(!track.mixer.events.isEmpty(),"sound");
      s.frame(s.next,pose,fx,2);
      check(s.shells.stream().anyMatch(h->h.design==picture),"alternation");
      Show intro=new Show(o,pose,null);intro.designs=s.designs;
      check(new Opening(intro).first.design==text,"opening");
      o[40]=GroundShow.ONLY;o[41]=1;
      Show ground=new Show(o,pose,null);ground.designs=s.designs;
      ground.frame(0,pose,fx,2);check(ground.shells.isEmpty(),"ground isolation");
    }
    System.out.println("PASS spark art: caption, alpha, contour, colors, storage, mirror, alternation, intro, sound, ground");
  }
}
