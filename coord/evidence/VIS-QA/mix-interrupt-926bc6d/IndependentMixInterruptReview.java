package cn.sky.bloom;
import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
public class IndependentMixInterruptReview {
 static void ok(boolean b,String m){if(!b)throw new AssertionError(m);}
 static void checkBoundary()throws Exception{
  Mix m=new Mix();m.samples[0]=new short[16385];m.samples[1]=new short[32];for(int i=0;i<16385;i++)m.samples[0][i]=(short)((i*17331)^(i>>4));
  // Exact 12x window: 12 long hits with speed1 and four non-overlapping later hits; read zero/final.
  for(int i=0;i<12;i++)m.add(0,0,(i%3==1)?0.3f:2.78f,(i%2==0)?-.93f:.93f,1);
  for(int i=0;i<4;i++)m.add(2,1,1,0,1);
  Mix old=new Mix();old.samples[0]=m.samples[0];old.events.addAll(m.events);
  short[] a=new short[2048],b=new short[2048];Mix.ExportMix ex=Mix.ExportMix.create(m,0,16384,2);ok(ex!=null,"12x at gate");
  int[] blocks={17,1000,4,1019,1024,2,1,319};int p=0,z=0;try{
    ex.read(0,0,b);while(p<16384){int n=Math.min(blocks[z++%blocks.length],16384-p);Arrays.fill(a,(short)-4);Arrays.fill(b,(short)-4);old.render(p,n,a);ex.read(p,n,b);ok(Arrays.equals(a,b),"odd boundaries");p+=n;} ex.read(p,0,b);
  }finally{ex.close();}
  ok(Mix.ExportMix.create(m,1,16384,2)==null,"one-sample-below-overlap fallback");ok(Mix.ExportMix.create(m,0,16383,2)==null,"one-sample-short export");
 }
 static void interruptRealWork()throws Exception{
  Mix m=new Mix();m.samples[0]=new short[1025];Arrays.fill(m.samples[0],(short)7138);
  for(int i=0;i<Integer.getInteger("reviewHits",180000);i++)m.add(1024f/Mix.RATE,0,.013f,0,1);
  Mix.ExportMix ex=Mix.ExportMix.create(m,0,16384,2);ok(ex!=null,"dense stress");
  CountDownLatch done=new CountDownLatch(1);AtomicReference<Throwable> result=new AtomicReference<>();AtomicBoolean preserved=new AtomicBoolean();
  Thread reader=new Thread(()->{try(Mix.ExportMix h=ex){h.read(0,128,new short[256]);}catch(Throwable e){result.set(e);preserved.set(Thread.currentThread().isInterrupted());}finally{done.countDown();}});
  reader.start();Thread helper=null;long deadline=System.nanoTime()+5_000_000_000L;
  while(helper==null&&System.nanoTime()<deadline){
   for(Map.Entry<Thread,StackTraceElement[]> item:Thread.getAllStackTraces().entrySet()){
    Thread t=item.getKey();if(!t.getName().equals("SkyBloomMixExport"))continue;
    for(StackTraceElement e:item.getValue())if(e.getClassName().equals("cn.sky.bloom.Mix")&&e.getMethodName().equals("render")){helper=t;break;}
   }
   if(helper==null)Thread.yield();
  }
  ok(helper!=null,"did not observe active worker");long start=System.nanoTime();reader.interrupt();ok(done.await(5,TimeUnit.SECONDS),"reader did not stop");
  boolean busy=helper.isAlive();long atReturn=System.nanoTime(); StackTraceElement[] traceAtClose=helper.getStackTrace();
  java.lang.management.ThreadMXBean cpu=java.lang.management.ManagementFactory.getThreadMXBean();
  if(cpu.isThreadCpuTimeSupported()&&!cpu.isThreadCpuTimeEnabled())cpu.setThreadCpuTimeEnabled(true);
  long cpu0=cpu.isThreadCpuTimeSupported()?cpu.getThreadCpuTime(helper.getId()):-1L, cpuLast=cpu0;
  while(helper.isAlive() && System.nanoTime()-atReturn<10_000_000_000L){if(cpu0>=0){long v=cpu.getThreadCpuTime(helper.getId());if(v>=cpu0)cpuLast=v;}Thread.sleep(2);}
  System.out.printf(Locale.ROOT,"hits=%d verified post-close worker CPU lower bound %.3f ms; stack immediately after close=%s%n",Integer.getInteger("reviewHits",180000),(cpuLast-cpu0)/1e6,Arrays.toString(traceAtClose));
  helper.join(10000);ok(!helper.isAlive(),"runaway helper");
  System.out.printf(Locale.ROOT,"INTERRUPT observed-active: returned=%s interrupted=%s helperAliveAtClose=%s readerReturnMs=%.3f helperAliveAfterReturnMs=%.3f extraMs%n",result.get(),preserved.get(),busy,(atReturn-start)/1e6,(System.nanoTime()-atReturn)/1e6);
  ok(!busy,"worker still alive after interrupted reader returned from close; preserve diagnostics above");
 }
 public static void main(String[] args)throws Exception{checkBoundary();System.out.println("PASS independent strict 12x density, one-sample offset, nonaligned reads, guard sentinels");interruptRealWork();}
}
