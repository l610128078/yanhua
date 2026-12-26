package cn.sky.bloom;

import java.util.*;
final class CityScaleCheck {
  static class Metrics {
    long launches,nearFires,peakHeap;double meanMs,p95Ms,visible,cityPoints;int maxPoints,maxEvents;
  }
  static Metrics run(boolean enhanced,int quality){
    int[] old=DensityCheck.opts(6,4,5);old[6]=0;old[18]=0;
    int[] o=Arrays.copyOf(old,enhanced?40:24);
    o[Quality.KEY]=quality;
    if(enhanced){o[Density.FAR_KEY]=1;o[Density.CUSTOM_KEY]=25;o[Observation.KEY]=Observation.GROUND;}
    Show s=new Show(o,Show.upright(0,.13),null);s.random.setSeed(570);s.cityRandom.setSeed(9173);
    long[] durations=new long[600];
    Runtime rt=Runtime.getRuntime();rt.gc();
    long baseline=rt.totalMemory()-rt.freeMemory();
    Metrics m=new Metrics();
    for(int f=0;f<600;f++){
      float t=f*.1f;float[] pose=Show.upright(Math.PI/2*(f%4),Math.toRadians(new int[]{-8,3,19}[f%3]));
      long start=System.nanoTime();int n=s.frame(t,pose,2.4f,1.9f);long end=System.nanoTime();
      durations[f]=end-start; s.reportFrameCost((end-start)*1e-6f);
      if(n>70000||s.smokeCount>4096)throw new AssertionError("point cap");
      m.maxPoints=Math.max(m.maxPoints,n);
      m.maxEvents=Math.max(m.maxEvents,s.city.bursts.size());
      if(s.city.bursts.size()>s.city.eventCap)throw new AssertionError("events cap");
      m.visible+=s.city.visible;m.cityPoints+=s.city.lastPoints;
      m.peakHeap=Math.max(m.peakHeap,rt.totalMemory()-rt.freeMemory()-baseline);
    }
    m.launches=s.totalShells+s.city.fired;
    Arrays.sort(durations);m.meanMs=Arrays.stream(durations).average().orElse(0)/1e6;m.p95Ms=durations[(int)(durations.length*.95)]/1e6;m.visible/=durations.length;m.cityPoints/=durations.length;
    return m;
  }
  public static void main(String[] args){
    Metrics base=run(false,Quality.STANDARD);
    System.out.printf(Locale.ROOT,"legacy 60s launches=%d meanVisible=%.1f avgCityPoints=%.1f CPU mean=%.2fms p95=%.2fms peakPoints=%d heapDeltaPeak=%.2fMiB events=%d%n",
      base.launches,base.visible,base.cityPoints,base.meanMs,base.p95Ms,base.maxPoints,base.peakHeap/1048576d,base.maxEvents);
    for(int q=0;q<3;q++){
      Metrics next=run(true,q);float ratio=next.launches/(float)base.launches;
      System.out.printf(Locale.ROOT,"%s 60s launches=%d ratio=%.2fx meanVisible=%.1f avgCityPoints=%.1f CPU mean=%.2fms p95=%.2fms peakPoints=%d heapDeltaPeak=%.2fMiB events=%d%n",
        Quality.names[q],next.launches,ratio,next.visible,next.cityPoints,next.meanMs,next.p95Ms,next.maxPoints,next.peakHeap/1048576d,next.maxEvents);
      if(ratio<3||ratio>5)throw new AssertionError("density target "+ratio);
      if(next.visible<base.visible*1.5||next.cityPoints<base.cityPoints*1.35)throw new AssertionError("actual rendered visible density");
    }
    System.out.println("PASS 60-second same-seed rate, visible counts, quality budgets and CPU/heap measurements (not Android GPU/FPS).");
  }
}
