package cn.sky.bloom;

import java.util.Arrays;
import java.util.Locale;
import java.nio.FloatBuffer;

/** Same-seed A/B benchmark. Compare the checksum on the same JVM, not timings in CI. */
final class RenderPerfCheck {
  static long hash(long h,int x){return (h^Integer.toUnsignedLong(x))*1099511628211L;}
  static final class Audio extends Sound {
    long digest=1469598103934665603L;
    @Override void play(float t,int id,float gain,float pan,float rate){
      digest=hash(hash(hash(hash(hash(digest,id),Float.floatToIntBits(t)),Float.floatToIntBits(gain)),Float.floatToIntBits(pan)),Float.floatToIntBits(rate));
    }
  }
  static void run(int quality,boolean city,boolean ground,boolean print){
    int[] o=Arrays.copyOf(DensityCheck.opts(city?6:3,city?4:2,5),47);
    o[0]=0;o[3]=0;o[6]=2;o[18]=1;o[23]=quality;o[38]=30;o[39]=1;
    o[32]=1;o[33]=1;o[34]=1;o[35]=1;o[41]=-1;
    if(ground){o[40]=2;o[44]=4;o[42]=1;o[43]=1;o[33]=2;}
    Audio a=new Audio();Show s=new Show(o,Show.upright(0,.24),a);
    s.random.setSeed(917);s.cityRandom.setSeed(210);
    long digest=1469598103934665603L;long[] ns=new long[180];long points=0;
    for(int i=0;i<240;i++){
      float t=i*.12f;float[] pose=Show.upright((i%12)*Math.PI/6,.12+.21*Math.sin(i*.3));
      long start=System.nanoTime();int n=s.frame(t,pose,2.4f,1.9f);long end=System.nanoTime();
      if(i<60)continue;
      ns[i-60]=end-start;points+=n;
      digest=hash(hash(digest,n),s.smokeCount);
      for(FloatBuffer b:new FloatBuffer[]{s.points,s.smokePoints})
        for(int j=0;j<b.limit();j++)digest=hash(digest,Float.floatToIntBits(b.get(j)));
    }
    Arrays.sort(ns);
    if(print)System.out.printf(Locale.ROOT,"%s q%d points=%d digest=%016x audio=%016x launches=%d mean=%.3fms p95=%.3fms%n",
      ground?"ground+city":city?"city":"regional",quality,points,digest,a.digest,s.totalShells+(s.city==null?0:s.city.fired),
      Arrays.stream(ns).average().orElse(0)/1e6,ns[(int)(ns.length*.95)]/1e6);
  }
  public static void main(String[] args){
    // Warm up each path before recording.
    for(int q=0;q<3;q++){run(q,true,false,false);run(q,false,false,false);run(q,true,true,false);}
    for(int q=0;q<3;q++){run(q,true,false,true);run(q,false,false,true);run(q,true,true,true);}
  }
}
