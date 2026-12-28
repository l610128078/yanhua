package cn.sky.bloom;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/** Diagnostic branch ONLY: single GL-thread writer, bounded buffer, no log/fence/delay in primary path. */
final class P0FrameTiming {
  enum T {REPLAY_B,REPLAY_E,AUDIO_SETUP_B,AUDIO_SETUP_E,PREP_B,PREP_E,VIDEO_B,VIDEO_E,TARGET_B,TARGET_E,READY,
    CALLBACK_B,CALLBACK_E,DUE_B,DUE_E,TICK_B,TICK_E,FBO_B,FBO_E,WORLD_B,WORLD_E,POINTS_B,POINTS_E,
    CLEAR_B,CLEAR_E,BAY_B,BAY_E,ANCHOR_B,ANCHOR_E,PARTICLES_B,PARTICLES_E,AUDIO_COMMIT_B,AUDIO_COMMIT_E,
    ENCODER_B,ENCODER_E,CURRENT_B,CURRENT_E,BLIT_B,BLIT_E,SWAP_B,SWAP_E,RESTORE_B,RESTORE_E,
    DRAIN_B,DRAIN_E,PREVIEW_B,PREVIEW_E,ABORT_B,ABORT_E}
  private static final int CAP=65536;
  private static final long[] ns=new long[CAP];
  private static final int[] data=new int[CAP];
  private static final T[] tags=new T[CAP];
  private static volatile boolean armed,active,finished;
  private static volatile int count;
  private static volatile long origin;
  static void arm(){active=false;finished=false;count=0;origin=SystemClock.elapsedRealtimeNanos();armed=true;}
  static void begin(T t){if(!armed)return;active=true;mark(t,0);}
  static void mark(T t){mark(t,0);}
  static void mark(T t,int value){
    if(!active)return;
    int i=count;if(i>=CAP)return;
    ns[i]=SystemClock.elapsedRealtimeNanos();tags[i]=t;data[i]=value;count=i+1;
  }
  static void finish(){active=false;armed=false;finished=true;}
  static boolean finished(){return finished;}
  static void dump(Consumer<String> out){
    int n=count;
    out.accept("P0_TIMING count="+n+" capacity="+CAP+" wall-clock elapsed us from test arm; no GPU timer/fence; includes asynchronous driver waits/scheduling");
    int callbacks=0;for(int i=0;i<n;i++){if(tags[i]==T.CALLBACK_B)callbacks++;if(callbacks<=3)out.accept("P0_TIMING_EVENT "+i+" "+tags[i]+" us="+((ns[i]-origin)/1000)+" value="+data[i]);}
    long ready=-1,first=-1,nextDue=-1,previousEnd=-1;
    ArrayList<Long> gaps=new ArrayList<>();
    for(int i=0;i<n;i++){
      if(tags[i]==T.READY)ready=ns[i];
      if(tags[i]==T.CALLBACK_B){if(first<0)first=ns[i];if(previousEnd>=0)gaps.add(ns[i]-previousEnd);}
      if(tags[i]==T.CALLBACK_E)previousEnd=ns[i];
      if(tags[i]==T.DUE_B&&first>=0&&nextDue<0)nextDue=ns[i];
    }
    if(ready>=0&&first>=0)out.accept("P0_TIMING_READY_TO_CALLBACK us="+((first-ready)/1000));
    if(ready>=0&&nextDue>=0)out.accept("P0_TIMING_READY_TO_DUE us="+((nextDue-ready)/1000));
    stats("CALLBACK_GAP",gaps,out);
    for(T phase:T.values()){
      String name=phase.name();if(!name.endsWith("_B"))continue;
      T end=T.valueOf(name.substring(0,name.length()-2)+"_E");long b=-1;ArrayList<Long> times=new ArrayList<>();
      for(int i=0;i<n;i++){if(tags[i]==phase)b=ns[i];if(tags[i]==end&&b>=0){times.add(ns[i]-b);b=-1;}}
      stats(name.substring(0,name.length()-2),times,out);
    }
  }
  private static void stats(String n,List<Long> values,Consumer<String> out){
    if(values.isEmpty())return;long[] v=new long[values.size()];double total=0;for(int i=0;i<v.length;i++){v[i]=values.get(i);total+=v[i];}Arrays.sort(v);
    out.accept("P0_TIMING_STAGE "+n+" n="+v.length+" meanUs="+Math.round(total/v.length/1000)+" p50Us="+v[(v.length-1)/2]/1000+" p95Us="+v[(int)Math.floor((v.length-1)*.95)]/1000+" maxUs="+v[v.length-1]/1000);
  }
}
