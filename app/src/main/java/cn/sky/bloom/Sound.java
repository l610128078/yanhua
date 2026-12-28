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

  // S2 TEMPORARY DIAGNOSTIC ONLY; not a release candidate. Capture/export logic is unchanged.
  // One save-thread writer, bounded counters, no per-sample work, IO or logging. Viewer reads at sparse QA stages.
  static volatile QAExportMeter qaLastMeter;
  static final class QAExportMeter {
    final java.lang.ref.WeakReference<Mix> source;
    final int start,frames,saveTid;
    final String[] label={"setup","inputDequeue5000us","pcmRenderOrRead","mic","pcmPut","outputDequeue0us","outputDequeue10000us","closeAndMuxStop","getInBufferClear","queuePCM","queueEOS","formatAddStart","getOutBuffer","muxWrite","releaseOutBuffer","releaseCodec","releaseMux"};
    final long[] count=new long[label.length],wall=new long[label.length],cpu=new long[label.length],min=new long[label.length],max=new long[label.length];
    final long[][] hist=new long[label.length][13]; // wall bin upper limits, microseconds
    final long[] us={50,100,250,500,1000,2000,5000,10000,25000,50000,100000,250000,Long.MAX_VALUE};
    volatile long seq,opened,submitted,doneAt; volatile int active=-1; volatile boolean parallel;
    final String[] inNames={"gotPCM","gotEOS","tryAgain","otherNeg","postEOSSkipped"};
    final String[] outNames={"tryAgain","format","buffersChanged","otherNeg","empty","emptyEOS","config","configEOS","data","dataEOS"};
    // One writer. Each joint row saves count, in/out-call wall+thread CPU, cumulative long-call counts.
    final long[][] cells=new long[5*10*2][11];
    final int[] capKey=new int[16];final long[] capCount=new long[16];int capUsed,capOther;
    long lastWall,lastCpu;long inputBytes,outputBytes,outputDataPackets,realIn,skippedIn,actualOut0,actualOut10000,eosIn,eosOut,loopsDone;
    static int inputState(boolean skip,int index,int frames){return skip?4:index==MediaCodec.INFO_TRY_AGAIN_LATER?2:index<0?3:frames==0?1:0;}
    static int outputState(int index,int size,int flags){
      if(index==MediaCodec.INFO_TRY_AGAIN_LATER)return 0;
      if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED)return 1;
      if(index==MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED)return 2;
      if(index<0)return 3;
      boolean eos=(flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0,config=(flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0;
      return (config?6:size>0?8:4)+(eos?1:0);
    }
    void capacity(int bytes,int used){seq++;inputBytes+=used;int k=0;while(k<capUsed&&capKey[k]!=bytes)k++;
      if(k<capUsed)capCount[k]++;else if(capUsed<capKey.length){capKey[capUsed]=bytes;capCount[capUsed++]=1;}else capOther++;seq++;}
    void paired(int in,int out,int outWaitUs,long iw,long ic,long ow,long oc,int bytes){
      seq++;int key=(in*outNames.length+out)*2+(outWaitUs==0?0:1);long[] x=cells[key];x[0]++;x[1]+=iw;x[2]+=ic;x[3]+=ow;x[4]+=oc;
      if(iw>=5000000L)x[5]++;if(iw>=10000000L)x[6]++;if(iw>=100000000L)x[7]++;
      if(ow>=5000000L)x[8]++;if(ow>=10000000L)x[9]++;if(ow>=100000000L)x[10]++;
      loopsDone++;if(in==4)skippedIn++;else realIn++;if(in==1)eosIn++;
      if(outWaitUs==0)actualOut0++;else actualOut10000++;
      if(out==8||out==9){outputBytes+=bytes;outputDataPackets++;}if(out==5||out==7||out==9)eosOut++;seq++;
    }
    long cpuStart;
    QAExportMeter(Mix mix,int start,int frames){this.source=new java.lang.ref.WeakReference<Mix>(mix);this.start=start;this.frames=frames;
      saveTid=android.os.Process.myTid(); java.util.Arrays.fill(min,Long.MAX_VALUE);}
    void on(int s){seq++;active=s;opened=System.nanoTime();cpuStart=android.os.Debug.threadCpuTimeNanos();seq++;}
    void off(){long n=System.nanoTime()-opened,c=android.os.Debug.threadCpuTimeNanos()-cpuStart;int s=active;
      seq++;lastWall=n;lastCpu=Math.max(0,c);count[s]++;wall[s]+=n;cpu[s]+=Math.max(0,c);min[s]=Math.min(min[s],n);max[s]=Math.max(max[s],n);
      int b=0;while(b+1<us.length&&n>us[b]*1000L)b++;hist[s][b]++;active=-1;seq++;}
    String summary(){
      String result="";
      for(int attempt=0;attempt<10;attempt++){
        long before=seq;if((before&1)!=0)continue;
        StringBuilder b=new StringBuilder();
        int stage=active;
        b.append("saveTid=").append(saveTid).append(" framesTarget=").append(frames).append(" exportOffset=").append(start)
         .append(" submitted=").append(submitted).append(" parallel=").append(parallel).append(" active=")
         .append(stage<0?"outside":label[stage]).append(" partialWallNs=").append(stage<0?0:Math.max(0,System.nanoTime()-opened)).append(" doneAtNs=").append(doneAt).append('\n');
        b.append("units=nanoseconds cpu=save-thread-only completed-stages-only binUpperUs=").append(java.util.Arrays.toString(us)).append('\n');
        for(int i=0;i<label.length;i++)b.append(label[i]).append(" count=").append(count[i]).append(" wall=").append(wall[i]).append(" cpu=").append(cpu[i])
         .append(" min=").append(count[i]==0?0:min[i]).append(" max=").append(max[i]).append(" bins=").append(java.util.Arrays.toString(hist[i])).append('\n');
        b.append("loopPairs=").append(loopsDone).append(" in5000Actual=").append(realIn).append(" postEosInputSkip=").append(skippedIn)
         .append(" out0Actual=").append(actualOut0).append(" out10000Actual=").append(actualOut10000).append(" inEOS=").append(eosIn).append(" outEOS=").append(eosOut)
         .append(" inputBytes=").append(inputBytes).append(" outputBytesDataOnly=").append(outputBytes).append(" writablePackets=").append(outputDataPackets).append('\n');
        for(int i=0;i<capUsed;i++)b.append("inputCapacityBytes=").append(capKey[i]).append(" buffers=").append(capCount[i]).append('\n');
        b.append("unrepresentedCapacityKindsOccurrences=").append(capOther).append('\n');
        b.append("jointCols=count,inWallNs,inCpuNs,outWallNs,outCpuNs,inGe5ms,inGe10ms,inGe100ms,outGe5ms,outGe10ms,outGe100ms\n");
        for(int i=0;i<inNames.length;i++)for(int o=0;o<outNames.length;o++)for(int t=0;t<2;t++){
          long[] row=cells[(i*outNames.length+o)*2+t];if(row[0]>0)b.append("joint in=").append(inNames[i]).append(" out=").append(outNames[o])
            .append(" requestedOutUs=").append(t==0?0:10000).append(' ').append(java.util.Arrays.toString(row)).append('\n');
        }
        result=b.toString();if(seq==before)return result;
      }
      return "snapshot raced, do not use for exact stage totals\n"+result;
    }
  }
  void encode(File target, long us, File ambient) throws Exception {
    QAExportMeter meter=new QAExportMeter(this,exportOffset,(int)(us*RATE/1000000L));qaLastMeter=meter;meter.on(0);
    MediaFormat f = MediaFormat.createAudioFormat("audio/mp4a-latm", RATE, 2);
    f.setInteger(MediaFormat.KEY_AAC_PROFILE, 2);
    f.setInteger(MediaFormat.KEY_BIT_RATE, 192000);
    MediaCodec c = MediaCodec.createEncoderByType("audio/mp4a-latm");
    MediaMuxer mux = new MediaMuxer(target.getPath(), 0);
    try (InputStream mic=ambient==null?null:new BufferedInputStream(new FileInputStream(ambient))) {
      c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
      c.start();
      MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
      int pos = 0, track = -1, end = (int) (us * RATE / 1000000L);
      first = 0;
      short[] block = new short[2048];
      boolean done = false;
      // The capture is stopped. Live playback, microphone mixing order and AAC timestamps stay unchanged.
      try (ExportMix export=ExportMix.create(this,exportOffset,end,Runtime.getRuntime().availableProcessors())) {
        meter.parallel=export!=null;meter.off();
        while (true) {
          boolean skipped=done;
          int in=-1,chunks=-1;long iw=0,ic=0;
          if(!skipped){meter.on(1);in=c.dequeueInputBuffer(5000);meter.off();iw=meter.lastWall;ic=meter.lastCpu;}
          if (in >= 0) {
            meter.on(8);
            ByteBuffer b = c.getInputBuffer(in);
            b.clear();
            b.order(ByteOrder.nativeOrder());
            int n = Math.min(Math.min(1024, b.remaining() / 4), end - pos);
            meter.off();meter.capacity(b.capacity(),n*4);chunks=n;
            meter.on(2);
            if(export==null)render(pos+exportOffset, n, block);
            else export.read(pos,n,block);
            meter.off();meter.on(3);
            MicMix.add(mic,block,n);
            meter.off();meter.on(4);
            b.asShortBuffer().put(block, 0, n * 2);
            meter.off();done = n == 0;
            meter.on(done?10:9);
            c.queueInputBuffer(in, 0, n * 4, pos * 1000000L / RATE, done ? 4 : 0);
            meter.off();pos += n;meter.submitted=pos;
          }
          int waitUs=done?10000:0;
          meter.on(waitUs==0?5:6);int out=c.dequeueOutputBuffer(info, waitUs);meter.off();
          meter.paired(QAExportMeter.inputState(skipped,in,chunks),QAExportMeter.outputState(out,out<0?0:info.size,out<0?0:info.flags),waitUs,iw,ic,meter.lastWall,meter.lastCpu,out<0?0:info.size);
          if(out==-2){meter.on(11);track=mux.addTrack(c.getOutputFormat());mux.start();meter.off();}
          if(out>=0){
            if((info.flags&2)==0&&info.size>0){
              meter.on(12);ByteBuffer encoded=c.getOutputBuffer(out);meter.off();
              meter.on(13);mux.writeSampleData(track,encoded,info);meter.off();
            }
            meter.on(14);c.releaseOutputBuffer(out,false);meter.off();
            if((info.flags&4)!=0){meter.on(7);break;}
          }
        }
      }
      mux.stop();meter.off();
    } finally {
      meter.on(15);c.release();meter.off();
      meter.on(16);mux.release();meter.off();meter.doneAt=System.nanoTime();
    }
  }
}
