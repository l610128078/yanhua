package cn.sky.bloom;

import java.io.*;
import java.util.*;

/** Fixed pre-optimization mixer is an independent scalar PCM oracle. Timings are never a correctness gate. */
public final class OfflineMixCheck {
  static final class Original extends Mix {
  synchronized void render(int pos, int n, short[] output) {
    Arrays.fill(stereo, 0, n * 2, 0f);
    while (first < events.size() && events.get(first).end <= pos) first++;
    for (int i = first; i < events.size(); i++) {
      Hit h = events.get(i);
      if (h.start >= pos + n) break;
      short[] a = samples[h.id];
      int end = Math.min(n, h.end - pos);
      for (int j = Math.max(0, h.start - pos); j < end; j++) {
        if(recorded){
          int k=pos+j-h.start,l=k-h.leftDelay,r=k-h.rightDelay;
          // Preserve the recorded attack and taper the cut, never loop a hit.
          if(l>=0&&l<a.length)stereo[2*j]+=h.left*a[l]*tailGain(h.id,a.length-l);
          if(r>=0&&r<a.length)stereo[2*j+1]+=h.right*a[r]*tailGain(h.id,a.length-r);
          continue;
        }
        float u = (pos + j - h.start) * h.speed;
        int k = (int) u;
        if (k + 1 >= a.length) break;
        float value = a[k] + (a[k + 1] - a[k]) * (u - k);
        stereo[2 * j] += h.left * value;
        stereo[2 * j + 1] += h.right * value;
      }
    }
    for (int j = 0; j < 2 * n; j++) {
      float v = stereo[j], a = Math.abs(v);
      if (a > 21000) v = Math.copySign(21000 + 11500 * (a - 21000) / (a - 9500), v);
      output[j] = (short) v;
    }
  }
  }
  static int checked;
  static long sum;
  static void require(boolean b,String s){if(!b)throw new AssertionError(s);}
  static Mix[] setup(boolean field,long seed,int hits,int frames,boolean disk)throws Exception{
    Mix old=new Original(), now=new Mix();
    if(disk){
      String dir="app/src/main/assets/";
      if(field)old.readField(new FileInputStream(dir+"kamakura.bin"),new FileInputStream(dir+"field-extra.bin"),new FileInputStream(dir+"field-long.bin"));
      else for(int id:Mix.SOURCE_IDS)old.read(id,new FileInputStream(dir+id+".pcm"));
    }else{
      Random a=new Random(seed^87123);
      for(int id=0;id<old.samples.length;id++){
        int len=(id==32?Mix.RATE+79:64+a.nextInt(5200));
        short[] v=old.samples[id]=new short[len];
        for(int k=0;k<len;k++)v[k]=(short)(k%17==0?0:k%19==0?-32768:k%23==0?32767:a.nextInt());
      }
    }
    old.recorded=now.recorded=field;
    for(int i=0;i<old.samples.length;i++)now.samples[i]=old.samples[i];
    Random rnd=new Random(seed);
    for(int i=0;i<hits;i++){
      int id=disk?(field?rnd.nextInt(34):Mix.SOURCE_IDS[rnd.nextInt(6)]):rnd.nextInt(field?34:old.samples.length);
      float time=(i%7==0?frames/5:rnd.nextInt(frames))/(float)Mix.RATE;
      float gain=i%19==0?3.75f:.07f+rnd.nextFloat()*1.64f;
      float pan=i%5==0?-.93f:i%8==0?.93f:rnd.nextFloat()*1.86f-.93f;
      float speed=field||i%9==0?1f:.73f+rnd.nextFloat()*.61f;
      if(disk&&!field){old.play(time,id,gain,pan,speed);now.play(time,id,gain,pan,speed);}
      else{old.add(time,id,gain,pan,speed);now.add(time,id,gain,pan,speed);}
    }
    return new Mix[]{old,now};
  }
  static void bitwise(Mix[] pair,int frames,int[] chunks){
    short[] a=new short[2048],b=new short[2048];
    pair[0].first=pair[1].first=0;int j=0;
    for(int pos=0;pos<frames;){
      int n=Math.min(chunks[j++%chunks.length],frames-pos);
      Arrays.fill(a,(short)149); Arrays.fill(b,(short)149);
      pair[0].render(pos,n,a);pair[1].render(pos,n,b);
      for(int k=0;k<a.length;k++){if(a[k]!=b[k]) throw new AssertionError("PCM @"+pos+":"+k+" "+a[k]+" != "+b[k]);}
      require(pair[0].first==pair[1].first,"cursor");
      checked+=n*2;pos+=n;
    }
  }
  static long run(Mix m,int frames){
    short[] out=new short[2048];m.first=0;long s=0;
    long t=System.nanoTime();
    for(int pos=0;pos<frames;pos+=1024){
      int n=Math.min(1024,frames-pos);m.render(pos,n,out);s+=out[n-1];
    }
    long used=System.nanoTime()-t;sum^=s;return used;
  }
  static long export(Mix m,int frames,int cpus)throws IOException{
    short[] out=new short[2048];m.first=0;long s=0,t=System.nanoTime();
    try(Mix.ExportMix ex=Mix.ExportMix.create(m,0,frames,cpus)){
      for(int pos=0;pos<frames;pos+=1024){int n=Math.min(1024,frames-pos);if(ex==null)m.render(pos,n,out);else ex.read(pos,n,out);s+=out[n-1];}
    }
    long used=System.nanoTime()-t;sum^=s;return used;
  }
  static void exactExport(Mix[] pair,int offset,int frames,int[] sizes,int cpus)throws IOException{
    short[] a=new short[2048],b=new short[2048];pair[0].first=pair[1].first=0;
    try(Mix.ExportMix ex=Mix.ExportMix.create(pair[1],offset,frames,cpus)){
      int i=0;
      for(int pos=0;pos<frames;){
        int n=Math.min(sizes[i++%sizes.length],frames-pos);
        Arrays.fill(a,(short)-77);Arrays.fill(b,(short)-77);
        pair[0].render(offset+pos,n,a);if(ex==null)pair[1].render(offset+pos,n,b);else ex.read(pos,n,b);
        for(int k=0;k<a.length;k++)if(a[k]!=b[k])throw new AssertionError("export PCM "+pos+":"+k);
        checked+=2*n;pos+=n;
      }
      if(ex!=null){
        ex.read(frames,0,b);
        boolean rejected=false;try{ex.read(0,1,b);}catch(IllegalArgumentException e){rejected=true;}
        require(rejected,"invalid stream offset");
      }
    }
  }
  static void bench(boolean field,int frames,int hits,int rounds)throws Exception{
    Mix[] pair=setup(field,44711,hits,frames,true);
    exactExport(pair,0,frames,new int[]{1024},2);
    for(int i=0;i<2;i++){run(pair[0],frames);export(pair[1],frames,2);}
    long[] a=new long[rounds],b=new long[rounds];
    for(int i=0;i<rounds;i++){
      if((i&1)==0){a[i]=run(pair[0],frames);b[i]=export(pair[1],frames,2);}
      else {b[i]=export(pair[1],frames,2);a[i]=run(pair[0],frames);}
    }
    System.out.println("raw_ns baseline="+Arrays.toString(a)+" candidate="+Arrays.toString(b));
    Arrays.sort(a);Arrays.sort(b);int m=rounds/2;
    System.out.printf(Locale.ROOT,"field=%s frames=%d cues=%d events=%d median CPU wall ms original=%.3f candidate=%.3f relative=%.3f%n",field,frames,hits,pair[1].events.size(),a[m]/1e6,b[m]/1e6,b[m]/(double)a[m]);
  }
  static Mix controlled(){
    Mix m=new Mix();m.samples[0]=new short[50001];m.samples[1]=new short[32];
    for(int k=0;k<m.samples[0].length;k++)m.samples[0][k]=(short)(k*503+17);
    for(int i=0;i<26;i++)m.add(0,0,.47f,(i%2==0?.93f:-.93f),1);
    return m;
  }
  static void fallbacksAndCleanup()throws Exception{
    Mix m=controlled();
    require(Mix.ExportMix.create(m,0,30000,1)==null,"single-core fallback");
    require(Mix.ExportMix.create(m,0,2000,2)==null,"short fallback");
    m.recorded=true;require(Mix.ExportMix.create(m,0,30000,4)==null,"recorded fallback");m.recorded=false;
    Mix sparse=controlled();sparse.events.clear();require(Mix.ExportMix.create(sparse,0,30000,2)==null,"empty fallback");
    for(int i=0;i<30;i++)sparse.add(.2f,1,1,0,1);
    require(Mix.ExportMix.create(sparse,0,30000,2)==null,"sparse fallback");
    boolean aborted=false;
    try(Mix.ExportMix worker=Mix.ExportMix.create(m,0,30000,8)){
      require(worker!=null,"dense parallel");
      worker.read(0,3,new short[6]); // Starts and joins the helper, never a second helper.
      Thread.currentThread().interrupt();
      try{worker.read(3,17,new short[34]);}
      catch(InterruptedIOException e){aborted=Thread.currentThread().isInterrupted();}
      finally{Thread.interrupted();}
    }
    require(aborted,"interruption is visible to caller");
    // Force an error strictly inside block 1 (the helper's lane); no partial successful output.
    m.add(1024f/Mix.RATE,1,1f,0f,1f);m.samples[1]=null;
    boolean failed=false;
    try(Mix.ExportMix worker=Mix.ExportMix.create(m,0,30000,2)){
      worker.read(0,1,new short[2]);
    }catch(IOException e){failed=e.getCause() instanceof NullPointerException;}
    require(failed,"helper failure reaches the exporter");
    for(Thread th:Thread.getAllStackTraces().keySet())require(!th.isAlive()||!th.getName().equals("SkyBloomMixExport"),"worker leak");
  }
 static void sceneBench(String[] a)throws Exception{
  int frames=12*Mix.RATE,rate=Integer.parseInt(a[1]);int cpus=Runtime.getRuntime().availableProcessors();int[] o = {0, 1, 1, 0, 1, 1, 2, 0, 0, 0, 0, 2, 2, 4, 0, 4, 0, 0, 0, 0, 0, Density.DEFAULT, ViewControl.PHONE, Quality.STANDARD, AudioTiming.SYNC, Observation.GROUND,0,1,2,0,1,2,1,1,1,1,HorizonMask.AUTO,3,Density.DEFAULT_FACTOR,1,0,-1,1,1,0,0,0,0,1,2,1,1,2,4,0,1,0,0,1,0,8,0,0,1,2,0,ArtDistance.DEFAULT_MIN,ArtDistance.DEFAULT_MAX,0,0};
  o[68]=1;o[23]=0;o[19]=0;o[45]=0;o[47]=0;o[6]=2;o[22]=1;o[0]=2;o[2]=0;o[8]=1;o[36]=1;
  SceneReviewDemo.Track track=new SceneReviewDemo.Track();float[] pose=Show.upright(0,Show.elevation(o));Show s=new Show(o,pose,track);s.random.setSeed(1902);s.cityRandom.setSeed(1717);
  for(int i=0;i<=12*rate;i++)s.frame(i/(float)rate,pose,2.4f,1.9f);
  Mix now=track.mix;OfflineMixCheck.Original before=new OfflineMixCheck.Original();System.arraycopy(now.samples,0,before.samples,0,now.samples.length);before.events.addAll(now.events);
  System.out.println("SYNTHETIC L scene simulatedFPS="+rate+" events="+now.events.size()+" inherited k47="+o[47]);OfflineMixCheck.exactExport(new Mix[]{before,now},0,frames,new int[]{13,256,1024,991},2);
  for(int i=0;i<3;i++){OfflineMixCheck.run(now,frames);OfflineMixCheck.export(now,frames,cpus);}
  int rounds=9;long[] old=new long[rounds],next=new long[rounds];
  for(int i=0;i<rounds;i++){if((i&1)==0){old[i]=OfflineMixCheck.run(now,frames);next[i]=OfflineMixCheck.export(now,frames,cpus);}else{next[i]=OfflineMixCheck.export(now,frames,cpus);old[i]=OfflineMixCheck.run(now,frames);}}
  System.out.println("old="+Arrays.toString(old)+" new="+Arrays.toString(next));Arrays.sort(old);Arrays.sort(next);System.out.printf(Locale.ROOT,"median %.3f ms -> %.3f ms\n",old[4]/1e6,next[4]/1e6);
 }
  private static boolean insideRender(Thread t){
    if(t==null)return false;
    for(StackTraceElement f:t.getStackTrace())
      if(f.getClassName().equals("cn.sky.bloom.Mix")&&(f.getMethodName().equals("renderSamples")||f.getMethodName().equals("render")))return true;
    return false;
  }
  private static boolean waitingForHelper(Thread t){
    for(StackTraceElement f:t.getStackTrace())if(f.getClassName().equals("java.util.concurrent.FutureTask")&&f.getMethodName().equals("get"))return true;
    return false;
  }
  // Deliberately interrupt a real computation, not a reader whose current batch already joined.
  private static void cancelInFlight(boolean waitCase)throws Exception{
    final Mix m=new Mix();
    int end=32768;
    m.samples[0]=new short[waitCase?1025:end+2];
    for(int i=0;i<m.samples[0].length;i++)m.samples[0][i]=(short)(i*177+31);
    for(int i=0;i<55000;i++)m.add((waitCase?1024:0)/(float)Mix.RATE,0,.81f,0,1);
    final java.util.concurrent.atomic.AtomicReference<Thread> seen=new java.util.concurrent.atomic.AtomicReference<>();
    final java.util.concurrent.atomic.AtomicReference<Throwable> result=new java.util.concurrent.atomic.AtomicReference<>();
    final long[] exit=new long[1];final boolean[] flags=new boolean[2];final short[] resultBuffer=new short[]{-1234,4321};
    Thread caller=new Thread(()->{
      try(Mix.ExportMix ex=Mix.ExportMix.create(m,0,end,2)){
        require(ex!=null,"parallel test prerequisite");ex.read(0,1,resultBuffer);
        throw new AssertionError("cancelled read returned normally");
      }catch(Throwable e){result.set(e);}
      finally{
        exit[0]=System.nanoTime();
        Thread w=seen.get();
        flags[0]=Thread.currentThread().isInterrupted();flags[1]=w!=null&&w.isAlive();
        Thread.interrupted(); // after recording caller status, not before closing the export
      }
    },"PCM-export-caller");
    caller.setDaemon(true);caller.start();
    Thread actual=null;boolean runningBoth=false;long until=System.nanoTime()+5000000000L;
    while(caller.isAlive()&&System.nanoTime()<until){
      if(actual==null){for(Thread th:Thread.getAllStackTraces().keySet())if(th.getName().equals("SkyBloomMixExport")&&th.isAlive())actual=th;}
      if(insideRender(actual)&&(waitCase?waitingForHelper(caller):insideRender(caller))){runningBoth=true;break;}
      Thread.sleep(1);
    }
    seen.set(actual);long when=System.nanoTime();caller.interrupt();caller.join(3000);
    require(runningBoth,"did not actually observe both required in-flight stacks: "+waitCase);
    require(!caller.isAlive(),"caller stalled");require(result.get() instanceof IOException,"expected IOException, got "+result.get());
    require(flags[0],"interrupt was lost across close");require(!flags[1]&&!actual.isAlive(),"helper still running when close returned");
    require(exit[0]>=when&&exit[0]-when<=300000000L,"cancellation exceeded original 300ms ceiling");
    require(resultBuffer[0]==-1234&&resultBuffer[1]==4321,"partial PCM unexpectedly returned");
    System.out.printf(Locale.ROOT,"Real in-flight cancellation %s %.3f ms; worker dead at close, interrupt retained%n",waitCase?"waiting caller":"computing caller",(exit[0]-when)/1e6);
  }
  // Simulate one worker descheduled inside a single event fetch. Without running Java it cannot
  // cooperate. The 300ms deadline must report a cleanup failure, not success or a fresh batch.
  private static void unavailableWorkerFailsClosed()throws Exception{
    final Mix values=controlled();
    final java.util.concurrent.CountDownLatch entered=new java.util.concurrent.CountDownLatch(1), release=new java.util.concurrent.CountDownLatch(1);
    final java.util.concurrent.atomic.AtomicReference<Thread> captured=new java.util.concurrent.atomic.AtomicReference<>();
    ArrayList<Mix.Hit> frozen=new ArrayList<Mix.Hit>(values.events){
      @Override public Mix.Hit get(int n){
        Thread self=Thread.currentThread();
        if(self.getName().equals("SkyBloomMixExport")&&captured.compareAndSet(null,self)){
          entered.countDown();boolean restore=false;long until=System.nanoTime()+4000000000L;
          while(release.getCount()!=0&&System.nanoTime()<until){
            try{release.await(Math.max(1L,until-System.nanoTime()),java.util.concurrent.TimeUnit.NANOSECONDS);}
            catch(InterruptedException e){restore=true;}
          }
          if(restore)self.interrupt();
        }
        return super.get(n);
      }
    };
    java.lang.reflect.Constructor<Mix> ctor=Mix.class.getDeclaredConstructor(short[][].class,ArrayList.class,boolean.class);
    ctor.setAccessible(true);
    final Mix.ExportMix ex=Mix.ExportMix.create(ctor.newInstance(values.samples,frozen,false),0,30000,2);
    require(ex!=null,"fault-injection prerequisite");
    final Throwable[] result={null};final boolean[] flag={false};final short[] dst={-1234,4321};
    Thread caller=new Thread(()->{
      try(Mix.ExportMix e=ex){e.read(0,1,dst);}
      catch(Throwable t){result[0]=t;}
      finally{flag[0]=Thread.currentThread().isInterrupted();Thread.interrupted();}
    },"PCM-timeout-caller");
    caller.setDaemon(true);caller.start();
    try{
      require(entered.await(2,java.util.concurrent.TimeUnit.SECONDS),"could not observe stalled helper");
      caller.interrupt();caller.join(1500); // outer test watchdog only; product budget stays 300ms
      require(!caller.isAlive(),"close waited without a deadline");
      require(result[0] instanceof IOException&&flag[0],"interruption lost on cleanup timeout");
      boolean explicit=false;
      for(Throwable suppressed:result[0].getSuppressed())
        if(suppressed instanceof IOException&&String.valueOf(suppressed.getMessage()).contains("within 300 ms"))explicit=true;
      require(explicit,"cleanup reported success for a still-alive helper");
      require(dst[0]==-1234&&dst[1]==4321,"failed batch was delivered");
      boolean refused=false;
      try{ex.read(0,1,dst);}catch(IOException expected){refused=true;}
      require(refused,"failed exporter silently accepted a retry");
    }finally{
      release.countDown();Thread w=captured.get();
      if(w!=null){w.join(1000);require(!w.isAlive(),"helper resumed work after stop");}
    }
  }
  public static void main(String[] args)throws Exception{
    if(args.length==2&&args[0].equals("--scene-bench")){sceneBench(args);return;}
    cancelInFlight(true);cancelInFlight(false);unavailableWorkerFailsClosed();
    if(args.length==1&&args[0].equals("--cancel-only"))return;
    fallbacksAndCleanup();
    for(boolean field:new boolean[]{false,true})for(int seed=0;seed<12;seed++){
      Mix[] pair=setup(field,seed+63,213,9128,false);
      bitwise(pair,18617,new int[]{1,255,1024,2,256,791,17,1019});
      bitwise(pair,18617,new int[]{1024});
      exactExport(pair,213,18591,new int[]{1,255,1024,2,256,791,17,1019},2);
      exactExport(pair,233,18035,new int[]{1024},1);
      pair[0].render(10,0,new short[2048]);pair[1].render(10,0,new short[2048]);
    }
    // Bundled non-musical clips + exact same sampled values, signed pan, reverb and clipping.
    for(boolean field:new boolean[]{false,true}){
      Mix[] assets=setup(field,19028,155,66150,true);
      exactExport(assets,57,66150,new int[]{333,1024,1,895},2);
    }
    if(args.length>0&&args[0].equals("--bench")){
      int frames=args.length>1?Integer.parseInt(args[1]):264600,hits=args.length>2?Integer.parseInt(args[2]):220,rounds=args.length>3?Integer.parseInt(args[3]):7;
      bench(false,frames,hits,rounds);bench(true,frames,hits,rounds);
    }
    System.out.printf("OfflineMixCheck PASS %d stereo sample values; checksum %d%n",checked,sum);
  }
}
