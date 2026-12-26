package cn.sky.bloom;

import java.io.*;

/** Adds mono ambient PCM to an existing stereo block with headroom. No live monitoring. */
final class MicMix {
  static void add(InputStream in,short[] stereo,int frames) throws IOException {
    if(in==null)return;
    for(int i=0;i<frames;i++){
      int lo=in.read(), hi=in.read();
      if(lo<0||hi<0)break;
      short mono=(short)(lo|hi<<8);
      for(int j=0;j<2;j++){
        int k=i*2+j;
        int v=Math.round(stereo[k]*.80f+mono*.48f);
        stereo[k]=(short)Math.max(-32768,Math.min(32767,v));
      }
    }
  }
}
