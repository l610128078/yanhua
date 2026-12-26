package cn.sky.bloom;
import java.io.*;
import java.util.*;
class PresetsCheck {
  static void ok(boolean a,String message){if(!a)throw new AssertionError(message);}
  public static void main(String[] args)throws Exception{
    Set<String> distinct=new HashSet<>();
    for(int i=1;i<=Presets.all.length;i++){
      int[] o={0,1,1,0,1,1,2,0,0,0,0,2,2,4,0,4,0,0,0,1,0};
      Presets.apply(o,i);
      ok(Presets.active(o)==Presets.all[i-1],"active "+i);
      ok(Flowers.mask(o)!=0&&o[19]==1,"selection and mic "+i);
      ok(distinct.add(Arrays.toString(Arrays.copyOf(o,20))),"distinct "+i);
      float[] r=Show.upright(0,Show.elevation(o));
      Show show=new Show(o,r,new Sound());show.random.setSeed(55);
      int smokePeak=0;
      for(int f=0;f<120;f++){
        float t=f/10f;
        int count=show.frame(t,r,2.7f,2.0f);
        ok(count<=70000&&show.smokeCount<=4096,"budget "+i);
        smokePeak=Math.max(smokePeak,show.smokeCount);
        for(int p=0;p<show.smokeCount*8;p++)ok(Float.isFinite(show.smokePoints.get(p)),"finite cloud");
        for(Show.Shell h:show.shells)
          ok(show.field==0||Math.hypot(h.x,h.y)<=show.field+.02,"radius "+i);
      }
      ok(smokePeak>0,"smoke visible "+i);
      o[18]=0;
      Show noSmoke=new Show(o,r,new Sound());noSmoke.frame(0,r,2.7f,2);noSmoke.frame(5,r,2.7f,2);
      ok(noSmoke.smokeCount==0,"smoke off");
    }
    short[] audio={1000,2000, 32700,-32700, 77,88};
    byte[] mono={0x10,0x27,(byte)0xff,0x7f};
    MicMix.add(new ByteArrayInputStream(mono),audio,3);
    ok(audio[0]==5600 && audio[1]==6400,"ambient mix");
    ok(audio[2]==32767&&audio[3]<0,"limiting");
    ok(audio[4]==77&&audio[5]==88,"silence at end");
    System.out.println(Presets.all.length+" themes, smoke projection and optional stereo mic mix passed");
  }
}
