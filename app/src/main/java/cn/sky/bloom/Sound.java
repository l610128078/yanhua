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

  void encode(File target, long us, File ambient) throws Exception {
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
        while (true) {
          int in = done ? -1 : c.dequeueInputBuffer(5000);
          if (in >= 0) {
            ByteBuffer b = c.getInputBuffer(in);
            b.clear();
            b.order(ByteOrder.nativeOrder());
            int n = Math.min(Math.min(1024, b.remaining() / 4), end - pos);
            if(export==null)render(pos+exportOffset, n, block);
            else export.read(pos,n,block);
            MicMix.add(mic,block,n);
            b.asShortBuffer().put(block, 0, n * 2);
            done = n == 0;
            c.queueInputBuffer(in, 0, n * 4, pos * 1000000L / RATE, done ? 4 : 0);
            pos += n;
          }
          int out = c.dequeueOutputBuffer(info, done ? 10000 : 0);
          if (out == -2) {
            track = mux.addTrack(c.getOutputFormat());
            mux.start();
          }
          if (out >= 0) {
            if ((info.flags & 2) == 0 && info.size > 0)
              mux.writeSampleData(track, c.getOutputBuffer(out), info);
            c.releaseOutputBuffer(out, false);
            if ((info.flags & 4) != 0) break;
          }
        }
      }
      mux.stop();
    } finally {
      c.release();
      mux.release();
    }
  }
}
