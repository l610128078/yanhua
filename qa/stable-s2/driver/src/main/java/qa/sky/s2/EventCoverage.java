package qa.sky.s2;

import java.util.*;
/** Offline sweep of only synthetic event numbers. No samples, media, or microphone access. */
final class EventCoverage {
  final int start,n;int all,used;
  final TreeMap<Integer,Integer> edge=new TreeMap<Integer,Integer>(), allId=new TreeMap<Integer,Integer>(),usedId=new TreeMap<Integer,Integer>();
  final TreeMap<String,Integer> speeds=new TreeMap<String,Integer>();
  long independentTotal;
  EventCoverage(int a,int n){this.start=a;this.n=n;}
  private static <T> void inc(Map<T,Integer> m,T k,int delta){Integer v=m.get(k);m.put(k,(v==null?0:v)+delta);}
  void add(int lo,int hi,int id,float speed){
    all++;inc(allId,id,1);int a=Math.max(0,lo-start),b=Math.min(n,hi-start);if(a>=b)return;
    used++;inc(usedId,id,1);String bits=Integer.toHexString(Float.floatToRawIntBits(speed));inc(speeds,bits,1);
    inc(edge,a,1);inc(edge,b,-1);independentTotal+=(long)b-a;
  }
  long[] blocks;int[] peaks;int max;long sum;
  void finish(){
    int len=(n+1023)/1024;blocks=new long[len];peaks=new int[len];int last=0,current=0;max=0;sum=0;
    for(Map.Entry<Integer,Integer> e:edge.entrySet()){
      int right=e.getKey(),x=last;
      while(x<right){int k=x/1024,y=Math.min(right,(k+1)*1024);blocks[k]+=(long)current*(y-x);
        peaks[k]=Math.max(peaks[k],current);max=Math.max(max,current);x=y;}
      last=right;current+=e.getValue();
    }
    for(long b:blocks)sum+=b;
    if(current!=0||sum!=independentTotal)throw new AssertionError("event sweep consistency");
  }
  public String toString(){return "events="+all+" visibleIntervalEvents="+used+" exportOffset="+start+" frames="+n+"\n"
    +"maxVoices="+max+" totalCoveredVoiceSamples="+sum+" meanVoices="+(sum/(double)Math.max(1,n))+"\n"
    +"idCountsAll="+allId+"\nidCountsEnvelope="+usedId+"\nrawFloatSpeedBitsHexCountsEnvelope="+speeds+"\n"
    +"alignedBlockSize=1024 last block may be short. Numbered source-envelope statistics; not codec call timings nor paired speedup.\n"
    +"blockVoiceSamples="+Arrays.toString(blocks)+"\nblockPeakVoices="+Arrays.toString(peaks)+"\n";}
}