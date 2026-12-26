package cn.sky.bloom;
import android.content.Context;

/** One-shot local sound preview, explicitly initiated by the user and stopped with the dialog. */
final class FlowerAudition {
 private volatile boolean cancelled;
 private final Thread thread;
 FlowerAudition(Context context,int type){
   Context app=context.getApplicationContext();
   thread=new Thread(()->play(app,type),"SkyFlowerAudition");
   thread.start();
 }
 private void play(Context context,int type){
   Sound audio=null;
   try{
     audio=new Sound(context);
     if(cancelled)return;
     FlowerAudio.Profile p=FlowerAudio.get(type);
     audio.play(0,p.lift,Math.max(.07f,p.liftGain)*.8f,0,p.liftRate);
     for(FlowerAudio.Cue cue:p.burst){
       if(cancelled)return;
       audio.play(.78f+cue.delay,cue.id,.62f*cue.gain,0,cue.speed);
     }
     long end=android.os.SystemClock.elapsedRealtime()+(long)((p.lastDelay+4.1)*1000);
     while(!cancelled&&android.os.SystemClock.elapsedRealtime()<end)Thread.sleep(40);
   }catch(InterruptedException ignored){}
   catch(Exception e){android.util.Log.w("Sky","花型试听不可用",e);}
   finally{if(audio!=null)audio.close();}
 }
 void stop(){cancelled=true;thread.interrupt();}
}
