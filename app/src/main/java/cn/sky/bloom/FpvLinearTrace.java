package cn.sky.bloom;

import android.os.SystemClock;
import java.util.Arrays;
import java.util.function.Consumer;

/** Disposable diagnostic. Single GL writer. No I/O, waits or GL readbacks in the recorder. */
final class FpvLinearTrace {
  static final int FBO=0,ATTACH=1,COPY=2,PTS=3,SWAP=4,RESTORE=5,DRAIN=6,DEQUEUE=7,
      FORMAT=8,GET=9,WRITE=10,RELEASE=11,PREVIEW=12,TICK=13,TRACK=14,START=15;
  private static final String[] NAME={"fbo","attach","copy","pts","swap","restore","drain","dequeue",
      "format","get","write","release","preview","tick","addTrack","muxStart"};
  private static volatile FpvLinearTrace active;
  private final String label;
  private final long[][] cost=new long[NAME.length][901];
  private final long[] due=new long[4096],returned=new long[4096],tickStart=new long[901];
  private final int[] pending=new int[4096],ticks=new int[4096],dq=new int[901],bytes=new int[901],again=new int[901],lastCode=new int[901];
  private final int[] formats=new int[901],buffers=new int[901];
  private long ready;
  private int calls,frames;
  private Thread owner;
  private String setup="";
  private FpvLinearTrace(String label){this.label=label;}
  static void arm(String name){active=new FpvLinearTrace(name);}
  static void prepare(String info,int w,int h){
    FpvLinearTrace t=active;if(t==null)return;
    t.owner=Thread.currentThread();t.setup=info+" preview="+w+"x"+h;
  }
  static long now(){return SystemClock.elapsedRealtimeNanos();}
  static void ready(){FpvLinearTrace t=active;if(t!=null)t.ready=now();}
  static FpvLinearTrace current(){
    FpvLinearTrace t=active;return t!=null&&t.owner==Thread.currentThread()?t:null;
  }
  static void due(long begin,int value){
    FpvLinearTrace t=current();if(t==null)return;
    int i=t.calls++;if(i<t.due.length){t.due[i]=begin;t.pending[i]=value;t.ticks[i]=t.frames;}
  }
  static void returned(){
    FpvLinearTrace t=current();if(t!=null&&t.calls>0&&t.calls<=t.returned.length)t.returned[t.calls-1]=now();
  }
  static void beginFrame(int frame){
    FpvLinearTrace t=current();if(t==null||frame>=900)return;
    t.frames=frame+1;t.tickStart[t.frames]=now();
  }
  static void add(int type,long start){
    FpvLinearTrace t=current();if(t!=null)t.cost[type][t.frames]+=now()-start;
  }
  static void output(int result,int size){
    FpvLinearTrace t=current();if(t==null)return;
    if(result==-2)t.formats[t.frames]++;if(result>=0)t.buffers[t.frames]++;
    t.dq[t.frames]++;t.lastCode[t.frames]=result;
    if(result==-1)t.again[t.frames]++;
    if(size>0)t.bytes[t.frames]+=size;
  }
  static void endFrame(){
    FpvLinearTrace t=current();if(t!=null)t.cost[TICK][t.frames]=now()-t.tickStart[t.frames];
  }
  static void report(Consumer<String> out){
    FpvLinearTrace t=active;active=null;if(t==null)return;
    String tag="LINEAR "+t.label+" ";
    out.accept(tag+"calls="+t.calls+" ticksStarted="+t.frames+" "+t.setup);
    int n=Math.min(t.calls,t.due.length);
    for(int i=0;i<n;i++)if(i<5||i>=n-2||t.pending[i]<0){
      out.accept(tag+"call="+i+" sinceReadyUs="+(t.due[i]-t.ready)/1000+" due="+t.pending[i]+
        " before="+t.ticks[i]+" returnUs="+(t.returned[i]==0?-1:(t.returned[i]-t.due[i])/1000)+
        " prevGapUs="+(i==0||t.returned[i-1]==0?-1:(t.due[i]-t.returned[i-1])/1000));
    }
    for(int i=1;i<=t.frames;i++)if(i<=4||i==t.frames){
      StringBuilder s=new StringBuilder(tag).append("tick=").append(i-1).append(" us");
      for(int j=0;j<NAME.length;j++)s.append(' ').append(NAME[j]).append('=').append(t.cost[j][i]/1000);
      out.accept(s+" dqCount="+t.dq[i]+" lastCode="+t.lastCode[i]+" tryAgain="+t.again[i]+" formatCount="+t.formats[i]+" buffers="+t.buffers[i]+" outputBytes="+t.bytes[i]);
    }
    if(t.frames>=31){
      long[] intervals=new long[t.frames-30];
      for(int i=31;i<=t.frames;i++)intervals[i-31]=t.tickStart[i]-t.tickStart[i-1];
      Arrays.sort(intervals);
      out.accept(tag+"tickStartIntervalsUs p50="+intervals[(intervals.length-1)/2]/1000+
        " p95="+intervals[(int)Math.ceil(intervals.length*.95)-1]/1000+" max="+intervals[intervals.length-1]/1000);
    }
    if(t.frames>=31)for(int j=0;j<NAME.length;j++){
      long[] a=Arrays.copyOfRange(t.cost[j],31,t.frames+1);Arrays.sort(a);
      out.accept(tag+"steady[30.."+(t.frames-1)+"] "+NAME[j]+" us p50="+a[(a.length-1)/2]/1000+
        " p95="+a[(int)Math.ceil(.95*a.length)-1]/1000+" max="+a[a.length-1]/1000);
    }
  }
}
