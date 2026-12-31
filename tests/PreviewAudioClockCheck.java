package cn.sky.bloom;

import java.util.Arrays;

/** Deterministic software model: one hardware block requested regardless of
 * render cadence. No real device, recording, or private audio is used. */
public final class PreviewAudioClockCheck {
  private static int checks;
  private static void check(boolean value){checks++;if(!value)throw new AssertionError("preview audio check "+checks);}
  private static void scenario(int prepareMs,int intervalMs){
    PreviewAudioClock clock=new PreviewAudioClock();
    short[] block=new short[PreviewAudioClock.BLOCK*2];
    long durationFrames=(prepareMs+intervalMs*11L+200)*PreviewAudioClock.RATE/1000;
    int committed=0,previous=0,mixed=0,quiet=0;
    short l=0,r=0;
    boolean wasSource=false;
    long previousSkip=0;
    for(long hardware=0;hardware<durationFrames;hardware+=PreviewAudioClock.BLOCK){
      long ms=hardware*1000/PreviewAudioClock.RATE;
      // Encoder setup pauses the scene but not the hardware clock.
      if(ms>=prepareMs){
        long world=((ms-prepareMs)/intervalMs)*intervalMs;
        committed=(int)(world*PreviewAudioClock.RATE/1000)+PreviewAudioClock.BLOCK;
      }
      int source=clock.next(committed);
      boolean valid=source>=0;
      if(valid){
        mixed++;
        check(source>=previous&&source+PreviewAudioClock.BLOCK<=committed);
        Arrays.fill(block,(short)12000);
        for(int j=1;j<block.length;j+=2)block[j]=-14000;
      }else{
        quiet++;
        check(clock.position()==previous);
      }
      boolean seek=clock.skipped!=previousSkip;
      clock.finish(block,valid);
      if(valid!=wasSource||seek){check(block[0]==l&&block[1]==r);}
      if(valid){check(block[block.length-2]==12000&&block[block.length-1]==-14000);}
      else{check(block[block.length-2]==0&&block[block.length-1]==0);}
      check(clock.position()>=previous&&clock.position()<=committed);
      l=block[block.length-2];r=block[block.length-1];
      wasSource=valid;previous=clock.position();previousSkip=clock.skipped;
    }
    check(mixed>10&&quiet>0);
    if(intervalMs<=120)check(clock.skipped==0);
    else check(clock.skipped>0&&mixed>PreviewAudioClock.RATE/PreviewAudioClock.BLOCK/2);
  }
  private static void boundaries(){
    PreviewAudioClock clock=new PreviewAudioClock();
    short[] pcm=new short[PreviewAudioClock.BLOCK*2];
    check(clock.next(255)==-1);clock.finish(pcm,false);
    check(clock.next(256)==0);Arrays.fill(pcm,(short)20000);clock.finish(pcm,true);
    check(pcm[0]==0&&pcm[126]==20000&&pcm[511]==20000);
    check(clock.next(256)==-1);clock.finish(pcm,false);
    check(pcm[0]==20000&&pcm[126]==0&&pcm[511]==0);
    check(clock.next(512)==256);Arrays.fill(pcm,(short)-20000);clock.finish(pcm,true);
    check(pcm[0]==0&&pcm[126]==-20000&&pcm[511]==-20000);
    int commit=35000,start=clock.next(commit);
    check(start==commit-PreviewAudioClock.RECOVER_BACKLOG);
    check(clock.skipped==start-512);Arrays.fill(pcm,(short)18000);clock.finish(pcm,true);
    check(pcm[0]==-20000&&pcm[126]==18000&&pcm[511]==18000);
    check(clock.next(commit)==start+PreviewAudioClock.BLOCK);
    // New replay/route lifecycle creates a new cursor, not a reused stale one.
    PreviewAudioClock next=new PreviewAudioClock();
    check(next.position()==0&&next.skipped==0&&next.next(256)==0);
  }
  public static void main(String[] args){
    boundaries();
    for(int prepare:new int[]{0,100,300,700})for(int interval:new int[]{16,33,120,300,700})
      scenario(prepare,interval);
    System.out.println("PreviewAudioClockCheck PASS "+checks+" assertions; prepared world clock, continuous blocks, fade, seek and fresh lifecycle");
  }
}
