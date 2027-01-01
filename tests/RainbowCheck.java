package cn.sky.bloom;
import java.util.*;
import java.io.*;
import java.nio.*;
/** Bounded visual-only scene, settings compatibility, actual projected particles. */
final class RainbowCheck {
  static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
  static int[] settings(int quality,int smoke){
    int[] o=Arrays.copyOf(GiantMixCheck.setup(1,0),70);
    o[6]=2;o[23]=quality;o[32]=0;o[40]=0;
    Presets.apply(o,Presets.all.length);
    o[Presets.SMOKE]=smoke;
    return o;
  }
  static void stream(DataOutputStream out,FloatBuffer data,int n)throws IOException{
    out.writeInt(n);byte[] b=new byte[n*32];
    ByteBuffer.wrap(b).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data);
    out.write(b);
  }
  static void export()throws Exception{
    File dir=new File("out/rainbow");dir.mkdirs();
    int[] o=settings(Quality.STANDARD,2);float[] p=Show.upright(0,Show.elevation(o));
    Show s=new Show(o,p,null);
    try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(new File(dir,"full.bin"))))){
      for(int i=0;i<440;i++){
        int n=s.frame(i*.05f,p,1.65f,2.35f);
        stream(out,s.smokePoints,s.smokeCount);stream(out,s.points,n);
      }
    }
    try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(new File(dir,"tiles.bin"))))){
      for(int j=0;j<4;j++){
        int[] one=NewYear.preview(o,NewYear.BASE+NewYear.RAINBOW_FIRST+j);one[23]=Quality.HIGH;
        Show scene=new Show(one,p,null);
        int n=scene.frame(new float[]{1.7f,1.3f,.45f,1.1f}[j],scene.origin,2.0f,2.0f);
        stream(out,scene.smokePoints,scene.smokeCount);stream(out,scene.points,n);
      }
    }
  }
  public static void main(String[] args)throws Exception{
    if(args.length>0){export();return;}
    check(NewYear.names.length==13&&NewYear.names[8].equals("金粉双柳"),"legacy IDs preserved");
    check(Presets.all[21].name.equals("2027 · 三羊开泰"),"legacy preset preserved");
    for(int quality=0;quality<3;quality++)for(int mode=0;mode<2;mode++){
      int[] o=settings(quality,2);
      check(Presets.rainbow(o)&&!Presets.newYear(o),"separate preset");
      float[] p=Show.upright(.4,Show.elevation(o));
      float fx=mode==0?1.7f:2.6f,fy=mode==0?2.6f:1.7f;
      RealityCheck.Track audio=new RealityCheck.Track();
      Show s=new Show(o,p,audio);
      int peak=0,sp=0,colors=0,high=0,low=0,smokeColor=0,visibleSmoke=0;
      for(int i=0;i<440;i++){
        int n=s.frame(i*.05f,p,fx,fy);
        check(n<=70000&&s.smokeCount<=4096,"bounded buffers");
        check(s.shells.isEmpty(),"exclusive composition");
        peak=Math.max(n,peak);sp=Math.max(sp,s.smokeCount);
        for(int k=0;k<s.smokeCount;k+=11){
          int q=k*8;float r=s.smokePoints.get(q+3),g=s.smokePoints.get(q+4),b=s.smokePoints.get(q+5),alpha=s.smokePoints.get(q+6);
          if(alpha>.18f&&s.smokePoints.get(q+2)>.035f){
            visibleSmoke++;
            if(r>g*1.24f&&r>b*1.24f)smokeColor|=1;
            if(g>r*1.12f&&g>b*1.12f)smokeColor|=2;
            if(b>r*1.15f&&b>g*1.15f)smokeColor|=4;
            if(r>g*1.12f&&b>g*1.12f)smokeColor|=8;
          }
        }
        for(int k=0;k<n;k+=73){
          int q=k*8;for(int j=0;j<8;j++)check(Float.isFinite(s.points.get(q+j)),"finite");
          float r=s.points.get(q+3),g=s.points.get(q+4),b=s.points.get(q+5);
          if(r>g*1.3&&r>b*1.3)colors|=1;
          if(g>r*1.25&&g>b*1.25)colors|=2;
          if(b>r*1.2&&b>g*1.2)colors|=4;
          if(r>g*1.15&&b>g*1.15)colors|=8;
          if(s.points.get(q+1)>.2)high++;
          if(s.points.get(q+1)<-.2)low++;
        }
      }
      check(peak>1000&&sp>10&&colors==15&&high>0&&low>0,"layered rainbow coverage "+colors);
      check(visibleSmoke>100&&smokeColor==15,"visible dense coloured smoke "+smokeColor);
      check(audio.mixer.events.size()>50,"multiple audio cues");
      int count=audio.mixer.events.size();s.frame(21.95f,p,fx,fy);check(audio.mixer.events.size()==count,"duplicate frame");
      check(s.frame(12f,Show.upright(.4+Math.PI,0),fx,fy)==0,"world-space away");
      check(s.frame(12f,p,fx,fy)>1500,"return");
      int[] off=settings(quality,0);Show silentSmoke=new Show(off,p,null);
      silentSmoke.frame(9,p,fx,fy);check(silentSmoke.smokeCount==0,"smoke off");
      System.out.println("Rainbow quality="+quality+" orientation="+mode+" particles="+peak+" smoke="+sp+" audio="+count);
    }
    for(int j=0;j<4;j++){
      int[] o=NewYear.preview(settings(1,2),NewYear.BASE+9+j);
      check(NewYear.selection(o)==1<<(9+j)&&Flowers.mask(o)==0,"library bit");
      float[] p=Show.upright(0,.45);
      Show s=new Show(o,p,null);int peak=0;
      for(int f=0;f<80;f++)peak=Math.max(peak,s.frame(f*.05f,p,2,2));
      check(peak>40,"flower preview "+j);
    }
    System.out.println("PASS 4 flower tiles and previews, world anchor, 3 quality tiers, 2 orientations, smoke toggle and cue dedup");
  }
}
