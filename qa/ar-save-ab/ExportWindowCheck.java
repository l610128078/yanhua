package cn.sky.bloom;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
class ExportWindowCheck {
  static final class Window {
    final ArSaveWindow real=new ArSaveWindow(); final AtomicInteger count=real.inFlight;
    void save(Runnable realSave) {
      real.enter();
      try {realSave.run();} finally {real.leave();}
    }
  }
  static final class Session {
    final Window window=new Window();
    boolean ready=true,movie,show,opening,demo,cal,closed;
    int mode=1,gen,mask=-1,pending=-1,camera,swaps,horizons,reads,guide,calCalls;
    long pts; final ArrayList<Long> pixels=new ArrayList<>();
    boolean gate(){return window.real.skip(window.count.get()>0,null,mode,ready,movie,show,demo,opening,cal);}
    void configure(){++gen;mask=-1;}
    void ignite(){configure();movie=true;}
    void stop(){movie=show=opening=false;configure();}
    void workerFinish(){if(pending==gen&&!closed)mask=pending;pending=-1;}
    // Camera-handler model: one unique frame, one sample due; output is a camera marker,
    // not real GPU work. Async masking is generation-checked as production does.
    void frame(int marker, boolean candidate) {
      if(closed)return;
      camera++;pts++;guide++;calCalls++;
      if(!candidate||!gate()){horizons++;if(mode==1&&pending==-1){reads++;pending=gen;}}
      // First ready transition/first fire live show happens after original horizon point.
      if(!ready){ready=true;demo=true;}
      if(movie||demo)show=true;
      swaps++;pixels.add((pts<<32)|((long)marker<<8)|(show?(mask==gen?2:1):0));
    }
  }
  static int n;
  static void ck(boolean b,String s){if(!b)throw new AssertionError(s);n++;}
  static void await(CountDownLatch l){try{if(!l.await(3,TimeUnit.SECONDS))throw new AssertionError("timeout");}catch(InterruptedException e){throw new AssertionError(e);}}
  static final class Save {
    final CountDownLatch entered=new CountDownLatch(1),finish=new CountDownLatch(1); final Thread worker; volatile Throwable outcome;
    Save(Window w,boolean fail){
      worker=new Thread(()->{try{w.save(()->{entered.countDown();await(finish);if(fail)throw new IllegalStateException("fixture");});}catch(Throwable e){outcome=e;}});
      worker.start();await(entered);
    }
    void done(boolean fail)throws Exception{finish.countDown();worker.join(4000);ck(!worker.isAlive()&&(fail?outcome instanceof IllegalStateException:outcome==null),"save outcome");}
  }
  public static void main(String[] args)throws Exception{
    int truth=0;
    for(int mode=0;mode<3;mode++) for(int bits=0;bits<128;bits++) for(int count=0;count<=2;count++) {
      Session s=new Session();s.mode=mode;s.ready=(bits&1)!=0;s.movie=(bits&2)!=0;s.show=(bits&4)!=0;s.opening=(bits&8)!=0;
      s.demo=(bits&16)!=0;s.cal=(bits&32)!=0;s.closed=(bits&64)!=0;s.window.count.set(count);
      boolean skip=mode==1&&bits==1&&count>0;
      ck(!s.window.real.skip(count>0,new ArSaveWindow.Arm(false),mode,s.ready,s.movie,s.show,s.demo,s.opening,s.cal),"A path");s.frame(4,true);
      ck(s.horizons==(s.closed||skip?0:1),"matrix");ck(s.camera==s.swaps&&s.swaps==(s.closed?0:1)&&s.swaps==s.calCalls,"preview/cal");
      truth++;
    }
    Session a=new Session(),base=new Session();a.stop();base.stop();
    a.frame(10,true);base.frame(10,false);ck(a.reads==1&&a.pending==a.gen,"dialog/cancel: stays warm");
    Save job=new Save(a.window,false);
    int ar=a.reads,br=base.reads;
    for(int t=0;t<50;t++){a.workerFinish();base.workerFinish();a.frame(t,true);base.frame(t,false);}
    ck(a.reads-ar==0&&base.reads-br==50,"estimate gate");ck(a.pixels.equals(base.pixels)&&a.guide==base.guide&&a.calCalls==base.calCalls,"camera-only masks invisible");
    a.ignite();base.ignite();a.frame(60,true);base.frame(60,false);
    ck(a.horizons==2&&a.mask==-1&&base.mask==-1&&a.pixels.equals(base.pixels),"first live frame fresh-generation path, not fake ready");
    // Baseline may still have 1 prior-generation job: neither may publish it.
    a.workerFinish();base.workerFinish();
    if(base.mask!=base.gen) {base.frame(61,false);a.frame(61,true);base.workerFinish();a.workerFinish();}
    ck(a.mask==a.gen&&base.mask==base.gen,"matched after fresh async result");
    job.done(false);ck(a.window.count.get()==0,"success released");

    Session old=new Session(),fresh=new Session();
    Save oe=new Save(old.window,false);old.closed=true;
    fresh.frame(1,true);ck(fresh.horizons==1,"old export not global");Save ne=new Save(fresh.window,false);
    oe.done(false);ck(fresh.window.count.get()==1,"late old completion did not clear new");
    ne.done(false);ck(fresh.window.count.get()==0,"new session normal");
    Save fail=new Save(fresh.window,true),overlap=new Save(fresh.window,false);
    ck(fresh.window.count.get()==2,"concurrent attempts");fail.done(true);ck(fresh.gate(),"error does not clear overlapping save");
    overlap.done(false);ck(!fresh.gate(),"failure retry dialog baseline");Save retry=new Save(fresh.window,false);
    fresh.cal=true;fresh.frame(7,true);ck(fresh.horizons==2,"calibration excluded");retry.done(false);
    // Delayed stale result and busy first frame after a rapid new ignition.
    Session race=new Session();race.frame(30,true);int stale=race.pending;race.stop();race.ignite();
    race.frame(31,true);ck(race.pending==stale&&race.mask==-1,"first frame cannot reuse old mask");
    race.workerFinish();ck(race.mask==-1,"late generation dropped");race.frame(32,true);race.workerFinish();ck(race.mask==race.gen,"next fresh sample");
    // Negative control: show-only gating would skip the first-frame resource path.
    Session bad=new Session();bad.ignite();ck(!bad.show&&!bad.gate(),"naive show-only false positive on new show");
    System.out.printf("PASS: %d state-feature combinations, %d assertions; real cross-thread success/failure/retry/overlap+new Session, 50 paired camera-only frames. Synthetic counters: baseline 50 due, gated 0, 50 preserved preview markers. No GL/CPU/elapsed proof.%n",truth,n);
  }
}