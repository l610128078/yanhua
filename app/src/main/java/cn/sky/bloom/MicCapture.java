package cn.sky.bloom;

import android.content.Context;
import android.media.*;
import android.media.audiofx.AcousticEchoCanceler;
import android.util.Log;
import java.io.*;

/** Optional microphone capture, local-only, started on the first video frame. */
final class MicCapture {
  final File file;
  volatile boolean running;
  volatile long samples;
  AudioRecord recorder;
  AcousticEchoCanceler echo;
  Thread thread;

  MicCapture(Context ctx) throws IOException {file=File.createTempFile("sky-ambient-", ".pcm",ctx.getCacheDir());}

  boolean start(){
    try{
      int n=AudioRecord.getMinBufferSize(Mix.RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
      if(n<=0)throw new IOException("No microphone format");
      recorder=new AudioRecord(MediaRecorder.AudioSource.MIC,Mix.RATE,AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,Math.max(n*2,8192));
      if(recorder.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException("Microphone unavailable");
      if(AcousticEchoCanceler.isAvailable())try{
        echo=AcousticEchoCanceler.create(recorder.getAudioSessionId());
        if(echo!=null) echo.setEnabled(true);
      }catch(RuntimeException ignored){}
      recorder.startRecording();
      if(recorder.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException("Microphone not started");
      running=true; thread=new Thread(this::capture,"SkyAmbientCapture"); thread.start();
      return true;
    }catch(Exception e){Log.w("Sky","Microphone unavailable",e);stop();file.delete();return false;}
  }
  void capture(){
    short[] block=new short[1024]; byte[] raw=new byte[2048];
    try(BufferedOutputStream out=new BufferedOutputStream(new FileOutputStream(file))){
      while(running&&samples<181L*Mix.RATE){
        int count=recorder.read(block,0,block.length);
        if(count<0)break;
        for(int i=0;i<count;i++){raw[i*2]=(byte)block[i];raw[i*2+1]=(byte)(block[i]>>8);}
        out.write(raw,0,count*2); samples+=count;
      }
    }catch(Exception e){Log.w("Sky","Ambient recording interrupted",e);}
    finally{running=false;}
  }
  void stop(){
    running=false;
    if(recorder!=null)try{recorder.stop();}catch(RuntimeException ignored){}
    if(thread!=null)try{thread.join(1500);}catch(InterruptedException e){Thread.currentThread().interrupt();}
    if(echo!=null){echo.release();echo=null;}
    if(recorder!=null){recorder.release();recorder=null;}
  }
  boolean available(){return samples>0&&file.length()>0;}
}
