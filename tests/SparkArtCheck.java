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
    int[] panel=new int[192*192];
    Arrays.fill(panel,0xffeeeeee);
    for(int j=75;j<116;j++)for(int i=23;i<170;i++)
      panel[j*192+i]=i<112?0xff145aa2:0xffe31222;
    panel[17*192+15]=0xff00ff00;
    SparkArt smart=new Subject(panel,192,192).simplify();
    System.out.println("smart panel "+smart.rgb.length+" scale "+smart.sizeFactor());
    check(smart.rgb.length<900&&smart.rgb.length>200,"sparse subject");
    for(float v:smart.y)check(Math.abs(v)<.30f,"discard background speck");
    check(smart.sizeFactor()>1.15f&&smart.sizeFactor()<=1.28f,"panorama scale");
    check(text.sizeFactor()==1,"text unchanged");
    SparkArt restored=SparkArt.read(smart.bytes());
    check(smart.sizeFactor()==restored.sizeFactor(),"stable scale");
    int[] icon=new int[192*192];
    for(int y=0;y<192;y++)for(int x=0;x<192;x++)
      if(Math.hypot(x-96,y-96)<39)icon[y*192+x]=0xff3388ff;
    SparkArt round=new Subject(icon,192,192).simplify();
    check(round.rgb.length<1600&&round.sizeFactor()<1.13f,"compact logo");
    int[] wide=Arrays.copyOf(AudioSyncCheck.options(1,0,1,2),48);
    Show staged=new Show(wide,Show.upright(0,Show.elevation(wide)),null);
    staged.previewDesign=smart;
    check(Math.abs(staged.featured(0).radius-staged.diameter*.5f*smart.sizeFactor())<.01,"actual scaled shell");
    RealityCheck.Track track=new RealityCheck.Track();
    for(int mirror=0;mirror<2;mirror++){
      int[] o=Arrays.copyOf(AudioSyncCheck.options(1,0,1,2),48);o[47]=1;o[10]=mirror;
      float[] pose=Show.upright(.47,Show.elevation(o));
      Show s=new Show(o,pose,track);s.previewDesign=text;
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
      Show imagePreview=new Show(o,pose,track);imagePreview.previewDesign=picture;
      imagePreview.frame(0,pose,fx,2);
      check(imagePreview.shells.size()==1&&imagePreview.shells.get(0).design==picture,"isolated image preview");
      Show intro=new Show(o,pose,null);intro.designs=new SparkArt[]{text,picture};
      check(new Opening(intro).first.design==null,"opening must not force a central custom work");
      o[40]=GroundShow.ONLY;o[41]=1;
      Show ground=new Show(o,pose,null);ground.designs=new SparkArt[]{text,picture};
      ground.frame(0,pose,fx,2);check(ground.shells.isEmpty(),"ground isolation");
    }
    System.out.println("PASS spark art: caption, alpha, contour, colors, storage, mirror, isolated previews, unforced intro, sound, ground");
  }
}
