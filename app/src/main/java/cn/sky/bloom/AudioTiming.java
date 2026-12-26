package cn.sky.bloom;

/** The timing option is independent of show presets, volume, distance and quality.
 * A visual anchor is the first rendered frame containing a given transition.
 * All subsequent cues retain their own offsets on the shared sample timeline. */
final class AudioTiming {
  static final int KEY=24, SYNC=0, PROPAGATION=1;
  static final String[] names={"画面同步","真实声速"};
  static int mode(int[] options){
    return options.length>KEY&&options[KEY]==PROPAGATION?PROPAGATION:SYNC;
  }
  static float travel(int[] options,float distance){
    return mode(options)==PROPAGATION?Math.max(0,distance)/343f:0;
  }
  static float at(int[] options,float visual,float distance){
    return visual+travel(options,distance);
  }
  // Split flowers have a second visual transition. Type 20 has an initial
  // crackle that belongs to the primary flower, not the later opening.
  static int secondaryIndex(int type){
    return Flowers.split(type)?(type==20?2:1):Integer.MAX_VALUE;
  }
  private AudioTiming(){}
}
