package cn.sky.bloom;
import java.util.Arrays;
class QualityCheck {
 static void ok(boolean v,String m){if(!v)throw new AssertionError(m);}
 static Show create(int q,boolean legacy){
   int[] o=Arrays.copyOf(DensityCheck.opts(6,4,5),legacy?23:24);
   o[0]=0;o[3]=0;o[18]=2;o[6]=0;
   if(!legacy)o[23]=q;
   Show s=new Show(o,Show.upright(0,.14),null);
   s.random.setSeed(570);s.cityRandom.setSeed(9173);return s;
 }
 public static void main(String[] args){
   ok(Quality.level(new int[23])==Quality.STANDARD,"legacy default");
   int[] invalid=new int[24];invalid[23]=99;ok(Quality.level(invalid)==Quality.STANDARD,"invalid default");
   ok(Quality.recordingEdge(Quality.LOW)==960&&Quality.recordingEdge(Quality.STANDARD)==1280&&Quality.recordingEdge(Quality.HIGH)==1280,"encoder size");
   Show[] s={create(0,false),create(1,false),create(2,false),create(1,true)};
   long[] total=new long[3],clouds=new long[3];
   int[] peak=new int[3];
   int samples=0;
   for(int k=0;k<120;k++){
     float time=k*.12f;double yaw=.8*Math.sin(time*.32),pitch=Math.toRadians(5+9*Math.sin(time*.53));
     float[] pose=Show.upright(yaw,pitch);
     int[] n=new int[4];
     for(int q=0;q<4;q++){
       n[q]=s[q].frame(time,pose,2.4f,1.9f);
       ok(n[q]<=70000&&s[q].smokeCount<=4096&&s[q].city.lastPoints<=CityLayer.MAX_POINTS,"bounded all quality profiles");
       ok(s[q].city.bursts.size()==s[0].city.bursts.size()&&s[q].shells.size()==s[0].shells.size(),"density scheduling unchanged");
       ok(s[q].city.visible==s[0].city.visible&&s[q].city.visibleFar==s[0].city.visibleFar,"all quality profiles show same locations");
       if(q<3&&time>4.2f){total[q]+=n[q];clouds[q]+=s[q].smokeCount;peak[q]=Math.max(n[q],peak[q]);}
     }
     ok(n[1]==n[3]&&s[1].smokeCount==s[3].smokeCount,"legacy matches standard point count");
     if(k%30==0)for(int i=0;i<n[1]*8;i++)
       ok(s[1].points.get(i)==s[3].points.get(i),"legacy geometry exactly equals standard");
     if(time>4.2f)samples++;
   }
   for(int q=0;q<3;q++)System.out.printf("quality %s: avg points %.1f, peak %d, avg smoke puffs %.1f%n",
       Quality.names[q],total[q]/(double)samples,peak[q],clouds[q]/(double)samples);
   ok(total[0]<total[1]*.73,"low quality should substantially reduce point rendering");
   ok(clouds[0]<clouds[1]*.65,"low smoke draw effort");
   ok(total[2]>total[1],"high detail visible");
   int[][] screens={{280,600},{360,800},{800,1280},{1280,800},{840,390}};
   for(int[] size:screens){
     int[] low=ScreenLayout.recordSize(size[0],size[1],Quality.recordingEdge(Quality.LOW));
     ok(Math.max(low[0],low[1])==960&&low[0]%16==0&&low[1]%16==0,"low codec size");
     ok(Math.abs(low[0]/(double)low[1]-size[0]/(double)size[1])/(size[0]/(double)size[1])<.04,"low recording aspect");
   }
   int[] o=new int[24];o[Quality.KEY]=Quality.HIGH;IntensityPreset.apply(o,IntensityPreset.HOT);ok(o[Quality.KEY]==Quality.HIGH,"hot preserves quality");
   IntensityPreset.apply(o,IntensityPreset.STANDARD);ok(o[Quality.KEY]==Quality.HIGH,"standard preserves quality");
   System.out.println("Quality defaults, preserved density/locations, geometry equivalence, LOD/budgets, encoder aspect and presets passed.");
 }
}
