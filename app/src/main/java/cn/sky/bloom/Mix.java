package cn.sky.bloom;

import java.io.*;
import java.nio.*;
import java.util.*;

// One time line for the real-time player and the AAC exporter. Times are sample frames.
class Mix {
  static final int RATE = 44100;
  static final int[] SOURCE_IDS={0,1,2,3,4,5,6,7,8,9,10,11,12,18,19,20,21};
  static final int ATTACK=22;
  final short[][] samples;

  static final int SOURCE=47;
  static boolean field(int[] o){return o.length>SOURCE&&o[SOURCE]==1;}
  boolean recorded;
  static class Hit {
    int start, id, end, leftDelay, rightDelay;
    float speed, left, right;
  }

  final ArrayList<Hit> events;
  final float[] stereo = new float[2048];
  int first;

  final int[] take=new int[FieldAudio.clips.length];
  final int[] occupied=new int[FieldAudio.BANK_SIZE];

  void readField(InputStream main,InputStream extra,InputStream extended)throws IOException{
    try(InputStream a=main;InputStream b=extra;InputStream c=extended){
      loadBank(a,0,12);
      loadBank(b,12,27);
      loadBank(c,27,FieldAudio.BANK_SIZE);
      recorded=true;
    }
  }
  private void loadBank(InputStream input,int firstClip,int limit)throws IOException{
    DataInputStream in=new DataInputStream(input);
    for(int i=firstClip;i<limit;i++){
      int count=Integer.reverseBytes(in.readInt());
      if(count<1000||count>RATE*(i>=27?11:2))throw new IOException("Invalid recording");
      byte[] b=new byte[count*2];
      in.readFully(b);
      short[] clip=samples[i]=new short[count];
      ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(clip);
    }
    if(in.read()!=-1)throw new IOException("Unexpected recording data");
  }
  private void fieldHit(float t,int request,float gain,float pan){
    int group=request-FieldAudio.BOOM;
    if(group<0||group>=take.length)return; // No fallback to legacy effects.
    int[] ids=FieldAudio.clips[group];
    int when=Math.round(t*RATE)+1;
    for(int i=0;i<ids.length;i++){
      int id=ids[take[group]++%ids.length];
      if(occupied[id]==0||Math.abs(when-occupied[id])>=RATE/24){
        occupied[id]=when;
        float trim=id==27||id==28||id==29?.52f:1;
        add(t,id,gain*FieldAudio.levels[group]*trim,pan,1);
        return;
      }
    }
  }
  void read(int id, InputStream input) throws IOException {
    try (DataInputStream in = new DataInputStream(input)) {
      byte[] buf = new byte[in.available()];
      in.readFully(buf);
      short[] raw = new short[buf.length / 2];
      ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(raw);
      short[] s = samples[id] = trimOnset(raw);
      // Short direct reports for simultaneous street bursts. Reuse the real
      // recorded attack, fading out before the shared city reverberation.
      short[] attack=samples[ATTACK+id]=Arrays.copyOf(s,Math.min(s.length,RATE/5));
      for(int j=attack.length/3;j<attack.length;j++){
        float k=(attack.length-1-j)/(float)(attack.length-attack.length/3);
        attack[j]=(short)(attack[j]*k*k*(3-2*k));
      }
      if (id >= 1 && id <= 5) {
        // Spread field-recorded low frequencies across a bank of damped reflections.
        short[] tail = samples[12 + id] = new short[RATE * 3];
        int[] delays = {1987, 2491, 3049, 3733, 4573, 6079};
        float[][] lines = new float[delays.length][];
        float[] memory = new float[delays.length];
        for (int k = 0; k < lines.length; k++) lines[k] = new float[delays[k] + id * 17];
        for (int j = 0; j < tail.length; j++) {
          float inputSample = j < s.length ? s[j] : 0, sum = 0;
          for (int k = 0; k < lines.length; k++) {
            int p = j % lines[k].length;
            memory[k] += .17f * (lines[k][p] - memory[k]);
            lines[k][p] = inputSample + memory[k] * (.81f - .045f * k);
            sum += memory[k];
          }
          tail[j] = (short) Math.max(-32767, Math.min(32767, sum * .28f));
        }
      }
    }
  }

  // The bundled field recordings/textures have different leading silence.
  // Remove only the quiet lead-in, keeping 2 ms of pre-onset samples and
  // a short taper to avoid a discontinuity. Natural attack/tail are retained.
  static short[] trimOnset(short[] raw) {
    int peak=0;
    for(short x:raw)peak=Math.max(peak,Math.abs((int)x));
    if(peak==0)return raw;
    float threshold=Math.max(64,peak*.025f);
    int window=RATE/200, onset=0;
    for(int i=0;i+window<=raw.length;i+=window){
      long energy=0;
      for(int j=i;j<i+window;j++)energy+=(long)raw[j]*raw[j];
      if(energy>=threshold*threshold*window){onset=i;break;}
    }
    int trim=Math.max(0,onset-RATE/500);
    short[] s=Arrays.copyOfRange(raw,trim,raw.length);
    if(trim>0)for(int i=0;i<Math.min(RATE/1000,s.length);i++)s[i]=(short)(s[i]*i/(float)(RATE/1000));
    return s;
  }

  void play(float t, int id, float gain, float pan, float speed) {
    if (gain <= 0) return;
    pan = Math.max(-.93f, Math.min(.93f, pan));
    if(recorded){fieldHit(t,id,gain,pan);return;}
    add(t, id, gain, pan, speed);
    if (id >= 1 && id <= 5) {
      // Diffuse the return and let it cross toward the opposite side.
      add(t + .018f, id + 12, .49f * gain, -pan * .44f, speed * .91f);
      add(t + .105f * speed, id, .195f * gain, -pan * .55f + .17f, speed * .942f);
      add(t + .248f / speed, id, .103f * gain, -.25f + pan * .22f, speed * .869f);
      add(t + .483f * speed, id, .071f * gain, .33f, speed * .816f);
      add(t + .727f / speed, id, .035f * gain, -.35f, speed * .794f);
    }
  }

  synchronized void add(float t, int id, float gain, float pan, float speed) {
    Hit h = new Hit();
    h.start = Math.round(t * RATE);
    h.id = id;
    h.speed = speed;
    h.left = gain * (float) Math.sqrt(1 - pan);
    h.right = gain * (float) Math.sqrt(1 + pan);
    // Interaural path difference (up to ~22 cm), no extra voices.
    if(recorded){
      int delta=Math.round(pan*.00064f*RATE);
      h.leftDelay=Math.max(0,delta);h.rightDelay=Math.max(0,-delta);
    }
    h.end = h.start + h.leftDelay + h.rightDelay + (recorded?samples[id].length:(int) ((samples[id].length - 1) / speed));
    int i = events.size();
    while (i > 0 && events.get(i - 1).start > h.start) i--;
    events.add(i, h);
    first = Math.min(first, i);
  }

  Mix(){samples=new short[ATTACK*2][];events=new ArrayList<>();}
  private Mix(short[][] samples,ArrayList<Hit> hits,boolean field){this.samples=samples;this.events=hits;this.recorded=field;}

  // Only used after stop, when the captured timeline and clip samples no longer change.
  // Divide time (not voices): each sample sees the very same ordered float additions.
  static final class ExportMix implements AutoCloseable {
    static final int WINDOW=16384; // sample frames buffered at most; 64 KiB interleaved stereo.
    private final Mix even, odd;
    private final java.util.concurrent.ExecutorService helper;
    private final short[] output, evenTmp, oddTmp;
    private final int start,end; // read positions are relative to the exported start.
    private int pairStart=-1, pairLength, next;
    private volatile boolean stopping;
    private volatile Thread worker;
    private volatile Throwable workerFailure;

    static ExportMix create(Mix src,int start,int end,int cpus){
      // Preserve the old direct render path, with no work buffers or worker for these exports.
      if(cpus<2||src.recorded||end<WINDOW)return null;
      synchronized(src){
        if(src.events.size()<16||!dense(src,start,end))return null;
        return new ExportMix(src,start,end);
      }
    }
    private ExportMix(Mix src,int start,int end){
      this.start=start;this.end=end;
      // The finished recording owns this frozen-order list. No new events are accepted after stop.
      // Share it directly: auxiliary storage does not scale with the timeline or number of voices.
      even=new Mix(src.samples,src.events,false);
      odd=new Mix(src.samples,src.events,false);
      output=new short[2*WINDOW];evenTmp=new short[2048];oddTmp=new short[2048];
      helper=java.util.concurrent.Executors.newSingleThreadExecutor(new java.util.concurrent.ThreadFactory(){
        public Thread newThread(Runnable r){Thread t=new Thread(r,"SkyBloomMixExport");t.setDaemon(true);t.setPriority(Thread.NORM_PRIORITY-1);worker=t;return t;}
      });
    }

    private static boolean dense(Mix m,int start,int frames){
      long stop=(long) start+frames, threshold=12L*frames, work=0;
      for(Hit h:m.events){
        if(h.start>=stop)break;
        work+=Math.max(0L,Math.min(stop,(long)h.end)-Math.max((long)start,h.start));
        if(work>=threshold)return true;
      }
      return false;
    }

    private void checkpoint(){
      if(stopping||Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException("Mix cancelled");
    }
    private void fill(Mix mix,short[] tmp,int pos,int count,int lane){
      for(int i=lane*1024;i<count;i+=2048){
        checkpoint();
        int n=Math.min(1024,count-i);
        mix.renderSamples(start+pos+i,n,tmp,this);
        System.arraycopy(tmp,0,output,2*i,n*2);
      }
    }
    private void prepare(final int pos)throws IOException{
      final int length=Math.min(end-pos,WINDOW);
      java.util.concurrent.Future<?> future=null;
      boolean complete=false;
      try{
        if(length>1024)future=helper.submit(new Runnable(){
          public void run(){
            try{fill(odd,oddTmp,pos,length,1);}
            catch(RuntimeException|Error e){if(!stopping)workerFailure=e;stopping=true;throw e;}
          }
        });
        fill(even,evenTmp,pos,length,0);
        if(future!=null)future.get();
        complete=true;
      }catch(InterruptedException e){
        Thread.currentThread().interrupt();throw new InterruptedIOException("Mix interrupted");
      }catch(java.util.concurrent.CancellationException e){
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Mix interrupted");
        throw new IOException("Mix cancelled",workerFailure!=null?workerFailure:e);
      }catch(java.util.concurrent.ExecutionException e){
        throw new IOException("Mix failed",e.getCause());
      }finally{
        if(!complete){stopping=true;if(future!=null)future.cancel(true);}
      }
      pairStart=pos;pairLength=length;
    }
    void read(int pos,int n,short[] dst)throws IOException{
      if(pos!=next||n<0||n>1024||pos>end-n)throw new IllegalArgumentException("non-contiguous export");
      if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Mix interrupted");
      if(stopping)throw new IOException("Mix closed");
      int consumed=0;
      while(consumed<n){
        int at=pos+consumed;
        if(at<pairStart||at>=pairStart+pairLength)prepare(at);
        int k=Math.min(n-consumed,pairStart+pairLength-at);
        System.arraycopy(output,2*(at-pairStart),dst,2*consumed,2*k);consumed+=k;
      }
      next+=n;
    }
    public void close()throws IOException{
      stopping=true;
      long until=System.nanoTime()+300000000L; // Fixed ceiling; another interrupt cannot extend it.
      boolean interrupted=Thread.interrupted();
      try{
        helper.shutdownNow();
        Thread w=worker;
        while(w!=null&&w.isAlive()){
          long left=until-System.nanoTime();
          if(left<=0)throw new IOException("Mix worker did not stop within 300 ms");
          try{w.join(left/1000000L,(int)(left%1000000L));}
          catch(InterruptedException e){interrupted=true;}
        }
      }finally{if(interrupted)Thread.currentThread().interrupt();}
    }
  }

  static float tailGain(int id,int remaining){
    int fade=id==32?RATE: id>=27?RATE/9:RATE/100;
    return remaining>=fade?1f:remaining/(float)fade;
  }

  synchronized void render(int pos, int n, short[] output) {
    renderSamples(pos,n,output,null); // Playback stays serialized and never sees export cancellation.
  }

  // Export cursors are lane-local. One checkpoint per voice bounds outstanding dense work to
  // at most one 1024-frame voice before cancellation, rather than an entire multi-voice block.
  private void renderSamples(int pos,int n,short[] output,ExportMix cancellation) {
    Arrays.fill(stereo, 0, n * 2, 0f);
    while (first < events.size() && events.get(first).end <= pos) {
      if(cancellation!=null&&(first&15)==0)cancellation.checkpoint();
      first++;
    }
    for (int i = first; i < events.size(); i++) {
      if(cancellation!=null)cancellation.checkpoint();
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
