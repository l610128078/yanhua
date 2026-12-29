package cn.sky.bloom;

import java.util.Arrays;

/** FPV preview only: committed world samples, never the encoder's wall-clock offset.
 * A block always exists for AudioTrack, even during a render stall. No change to
 * event timestamps, exported Mix/PCM, video PTS, or ordinary AR playback. */
final class PreviewAudioClock {
  static final int BLOCK=256, RATE=44100;
  static final int MAX_BACKLOG=RATE/4, RECOVER_BACKLOG=RATE*3/20;
  static final int BLEND=64;
  private int position;
  private boolean discontinuity, hadAudio;
  private short lastLeft,lastRight;
  long skipped;
  int position(){return position;}

  /** Returns the next committed source interval, or -1 for a smooth quiet block.
   * Repeated missing commits never advance the source cursor. When a large
   * world-time jump creates stale audio, retain a useful recent interval, not
   * merely the most recent single block. Continuous 8–60 Hz needs no skipping. */
  int next(int committed) {
    long backlog=(long)committed-position;
    if(backlog<BLOCK){
      discontinuity=hadAudio;
      hadAudio=false;
      return -1;
    }
    discontinuity=!hadAudio;
    if(backlog>MAX_BACKLOG){
      int target=committed-RECOVER_BACKLOG;
      skipped+=target-position;
      position=target;
      discontinuity=true;
    }
    int start=position;
    position+=BLOCK;
    hadAudio=true;
    return start;
  }

  /** Blend to/from quiet and across an intentional seek; no abrupt edge.
   * Caller supplies exactly one stereo block of the real Mix when available. */
  void finish(short[] pcm,boolean source) {
    if(!source)Arrays.fill(pcm,(short)0);
    if(discontinuity){
      for(int frame=0;frame<BLEND;frame++){
        float alpha=frame/(float)(BLEND-1);
        int k=frame*2;
        pcm[k]=(short)Math.round(lastLeft*(1-alpha)+pcm[k]*alpha);
        pcm[k+1]=(short)Math.round(lastRight*(1-alpha)+pcm[k+1]*alpha);
      }
    }
    lastLeft=pcm[BLOCK*2-2];
    lastRight=pcm[BLOCK*2-1];
  }
}
