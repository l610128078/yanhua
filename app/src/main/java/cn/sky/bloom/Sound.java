package cn.sky.bloom;

import android.content.*;
import android.media.*;
import java.io.*;
import java.nio.*;
import java.util.*;

class Sound extends Mix {
  volatile boolean stopped;
  Thread worker;
  volatile long epoch;
  volatile AudioTrack activeTrack;
  volatile int committed;
  volatile boolean ready;
  volatile long fadeStart;
  int exportOffset;
  static final int BLOCK=256;
  // Give the renderer enough time to register a first-visible-frame anchor
  // before its samples are mixed. This is not distance-dependent delay.
  static final int GUARD=RATE/100;

  Sound(Context c,int[] options) throws IOException {
    if(field(options)){readField(c.getAssets().open("kamakura.bin"),c.getAssets().open("field-extra.bin"),c.getAssets().open("field-long.bin"));return;}
    for(int i:SOURCE_IDS)read(i,c.getAssets().open(i+".pcm"));
  }

  synchronized void prepare(){
    if(worker!=null||stopped)return;
    worker=new Thread(this::stream,"FireworkAudio");
    worker.start();
  }

  void startAt(long originNanos){
    committed=0;
    epoch=originNanos;
    prepare();
  }

  // Rendering may stall after reading the frame timestamp. Do not mix
  // past a frame before its visual events have been enqueued. The small
  // forward allowance lets the block containing the current onset play now.
  void commitFrame(float seconds){
    committed=Math.max(committed,Math.round(seconds*RATE)+BLOCK);
  }

  void awaitReady(long timeoutMs){
    long until=android.os.SystemClock.elapsedRealtime()+timeoutMs;
    while(!ready&&!stopped&&android.os.SystemClock.elapsedRealtime()<until){
      Thread t=worker;if(t==null||!t.isAlive())return;
      android.os.SystemClock.sleep(5);
    }
  }

  void stream() {
    AudioTrack player = null;
    try {
      android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
      int channels=AudioFormat.CHANNEL_OUT_STEREO, format=AudioFormat.ENCODING_PCM_16BIT;
      int min=AudioTrack.getMinBufferSize(RATE,channels,format);
      int bytes=Math.max(BLOCK*8,min);
      try{
        player=new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                .setEncoding(format).setChannelMask(channels).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(bytes)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY).build();
      }catch(RuntimeException ignored){}
      if(player==null||player.getState()!=AudioTrack.STATE_INITIALIZED){
        if(player!=null)player.release();
        player=new AudioTrack(AudioManager.STREAM_MUSIC,RATE,channels,format,Math.max(4096,bytes),AudioTrack.MODE_STREAM);
      }
      if(player.getState()!=AudioTrack.STATE_INITIALIZED)return;
      activeTrack=player;
      short[] data=new short[BLOCK*2];
      // Warm up the output route before the first burst, including cold start.
      player.write(data,0,data.length);
      player.play();
      ready=true;
      int pos=0;
      while(!stopped){
        long start=epoch;
        if(start==0){
          Arrays.fill(data,(short)0);
        }else{
          int now=(int)((android.os.SystemClock.elapsedRealtimeNanos()-start)*RATE/1000000000L);
          if(pos<now-RATE/5)pos=Math.max(0,Math.min(committed-BLOCK,now-GUARD-BLOCK));
          if(pos+BLOCK>committed||pos+BLOCK+GUARD>now){android.os.SystemClock.sleep(2);continue;}
          render(pos,BLOCK,data);
          long fade=fadeStart;
          if(fade!=0){
            float gain=1-Opening.smooth((android.os.SystemClock.elapsedRealtimeNanos()-fade)*1e-9f/Opening.EXIT);
            for(int j=0;j<data.length;j++)data[j]=(short)(data[j]*gain);
          }
          pos+=BLOCK;
        }
        int off=0;
        while(off<data.length&&!stopped){
          int wrote=player.write(data,off,data.length-off);
          if(wrote<=0)return;
          off+=wrote;
        }
      }
    }catch(RuntimeException e){
      if(!stopped)android.util.Log.w("Sky","AudioTrack",e);
    }finally{
      ready=false;activeTrack=null;
      if(player!=null)player.release();
    }
  }

  void close() {
    stopped=true;
    AudioTrack player=activeTrack;
    if(player!=null)try{player.pause();player.flush();}catch(RuntimeException ignored){}
    Thread t=worker;
    if(t!=null)try{t.interrupt();t.join(500);}catch(InterruptedException e){Thread.currentThread().interrupt();}
  }

  // DIAGNOSTIC BRANCH ONLY. Never enable or merge into a release.
  static final class QueueAB {
    final boolean treatment;final byte[] input;final int frames;final int[] sizes,flags,caps;
    final long[] pts,callN=new long[7],wallNs=new long[7],maxNs=new long[7];
    final long[][] hist=new long[7][11];final long[] upperUs={50,250,1000,2000,5000,10000,25000,50000,100000,250000,Long.MAX_VALUE};
    static final int IN=0,RENDER=1,CAPTURE=2,PUTQ=3,OUT=4,EXTRA=5,HANDLE=6;
    long startNs,encodeNs,cpuStart,cpuNs,pairInputNs,followingInputNs;int submissions,inMiss,format,config,data,empty,eosIn,eosOut,released;
    int eligible,extraTry,extraData,extraMiss,subsequent,subsequentReady;boolean follow,parallel;String codec;
    QueueAB(boolean treatment,int frameCount){
      this.treatment=treatment;frames=frameCount;input=new byte[4*frames];
      int count=(frames+1023)/1024+1;sizes=new int[count];flags=new int[count];caps=new int[count];pts=new long[count];
    }
    void start(){cpuStart=android.os.Debug.threadCpuTimeNanos();startNs=System.nanoTime();}
    void finish(){encodeNs=System.nanoTime()-startNs;cpuNs=android.os.Debug.threadCpuTimeNanos()-cpuStart;}
    void guard()throws IOException{if(System.nanoTime()-startNs>75000000000L)throw new IOException("75 s AAC gate");}
    long add(int k,long t){long span=System.nanoTime()-t;wallNs[k]+=span;callN[k]++;maxNs[k]=Math.max(maxNs[k],span);
      int bin=0;while(bin+1<upperUs.length&&span>upperUs[bin]*1000L)bin++;hist[k][bin]++;return span;}
    void inputResult(int in,long d){
      if(in==MediaCodec.INFO_TRY_AGAIN_LATER)inMiss++;
      if(follow){subsequent++;if(in>=0)subsequentReady++;followingInputNs+=d;follow=false;}
    }
    void capture(ByteBuffer b,int pos,int n,long ts,int fl)throws IOException{
      int i=submissions;
      if(i>=sizes.length||pos!=Math.min(i*1024,frames)||n!=Math.min(1024,frames-pos)||
          ts!=pos*1000000L/RATE||fl!=(n==0?MediaCodec.BUFFER_FLAG_END_OF_STREAM:0))throw new IOException("input contract index "+i);
      sizes[i]=n;flags[i]=fl;pts[i]=ts;caps[i]=b.capacity();if(n==0)eosIn++;
      ByteBuffer snapshot=b.duplicate();snapshot.position(0);snapshot.limit(n*4);
      snapshot.get(input,pos*4,n*4);submissions++;
    }
    void output(int out,int f,int bytes,boolean added){
      if(out==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED)format++;
      if(out==MediaCodec.INFO_TRY_AGAIN_LATER&&added)extraMiss++;
      if(out>=0){
        if((f&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0)config++;
        else if(bytes>0){data++;if(added)extraData++;}
        else empty++;
        if((f&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)eosOut++;
        released++;
      }
    }
  }
  QueueAB qaQueue;
  void encode(File target, long us, File ambient) throws Exception {
    final QueueAB q=qaQueue;
    MediaFormat f = MediaFormat.createAudioFormat("audio/mp4a-latm", RATE, 2);
    f.setInteger(MediaFormat.KEY_AAC_PROFILE, 2);
    f.setInteger(MediaFormat.KEY_BIT_RATE, 192000);
    MediaCodec c = MediaCodec.createEncoderByType("audio/mp4a-latm");
    MediaMuxer mux = null;Throwable primary=null;
    try {
      mux = new MediaMuxer(target.getPath(), 0);
    try (InputStream mic=ambient==null?null:new BufferedInputStream(new FileInputStream(ambient))) {
      c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
      c.start();if(q!=null)q.codec=c.getName();
      MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
      int pos = 0, track = -1, end = (int) (us * RATE / 1000000L);
      first = 0;
      short[] block = new short[2048];
      boolean done = false;
      // The capture is stopped. Live playback, microphone mixing order and AAC timestamps stay unchanged.
      try (ExportMix export=ExportMix.create(this,exportOffset,end,Runtime.getRuntime().availableProcessors())) {
        if(q!=null)q.parallel=export!=null;
        boolean outputEnded=false;
        while (!outputEnded) {
          if(q!=null)q.guard();
          long inputWall=0,t=System.nanoTime();
          int in = done ? -1 : c.dequeueInputBuffer(5000);
          if(q!=null&&!done){inputWall=q.add(QueueAB.IN,t);q.inputResult(in,inputWall);}
          if (in >= 0) {
            ByteBuffer b = c.getInputBuffer(in);
            b.clear();b.order(ByteOrder.nativeOrder());
            int n = Math.min(Math.min(1024,b.remaining()/4),end-pos);
            t=System.nanoTime();
            if(export==null)render(pos+exportOffset,n,block);else export.read(pos,n,block);
            MicMix.add(mic,block,n);
            if(q!=null)q.add(QueueAB.RENDER,t);
            t=System.nanoTime();b.asShortBuffer().put(block,0,n*2);
            done=n==0;long ts=pos*1000000L/RATE;int fl=done?4:0;
            if(q!=null){
              q.add(QueueAB.PUTQ,t);t=System.nanoTime();q.capture(b,pos,n,ts,fl);q.add(QueueAB.CAPTURE,t);
            }
            t=System.nanoTime();c.queueInputBuffer(in,0,n*4,ts,fl);if(q!=null)q.add(QueueAB.PUTQ,t);
            pos+=n;
          }
          t=System.nanoTime();int out=c.dequeueOutputBuffer(info,done?10000:0);
          if(q!=null)q.add(QueueAB.OUT,t);
          // A: original single output visit. B: never more than one additional nonblocking visit.
          for(int visit=0;visit<2;visit++){
            int oflags=out>=0?info.flags:0,bytes=out>=0?info.size:0;
            boolean payload=out>=0&&(oflags&2)==0&&bytes>0;
            t=System.nanoTime();
            if(out==-2){track=mux.addTrack(c.getOutputFormat());mux.start();}
            if(out>=0){
              try{if(payload)mux.writeSampleData(track,c.getOutputBuffer(out),info);}
              catch(RuntimeException|Error err){
                try{c.releaseOutputBuffer(out,false);}catch(RuntimeException|Error cleanup){err.addSuppressed(cleanup);}
                throw err;
              }
              c.releaseOutputBuffer(out,false);outputEnded=(oflags&4)!=0;
            }
            if(q!=null){q.add(QueueAB.HANDLE,t);q.output(out,oflags,bytes,visit!=0);}
            if(visit!=0||q==null||done||outputEnded||in!=MediaCodec.INFO_TRY_AGAIN_LATER||!payload)break;
            q.eligible++;q.pairInputNs+=inputWall;q.follow=true;
            if(!q.treatment)break;
            q.extraTry++;t=System.nanoTime();out=c.dequeueOutputBuffer(info,0);q.add(QueueAB.EXTRA,t);
          }
        }
      }
      mux.stop();
    }
    } catch(Exception|Error err){primary=err;throw err;}
    finally {
      Throwable cleanup=null;
      try{c.release();}catch(RuntimeException|Error e){cleanup=e;}
      try{if(mux!=null)mux.release();}catch(RuntimeException|Error e){if(cleanup!=null)cleanup.addSuppressed(e);else cleanup=e;}
      if(cleanup!=null){if(primary!=null)primary.addSuppressed(cleanup);
        else if(cleanup instanceof RuntimeException)throw (RuntimeException)cleanup;else throw (Error)cleanup;}
    }
  }
}
