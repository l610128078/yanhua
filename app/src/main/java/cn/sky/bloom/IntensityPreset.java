package cn.sky.bloom;

/** One-tap show intensity only. Personal audio, recording, flower choices and camera controls remain untouched. */
final class IntensityPreset {
  static final int CUSTOM=0, STANDARD=1, HOT=2;
  private static final int[] KEYS={1,4,13,15,Density.KEY,Density.CUSTOM_KEY,Density.FAR_KEY,
      GroundEffects.ENABLE,GroundEffects.DENSITY,GroundShow.MODE,GroundShow.PATTERN};
  private static final int[] NORMAL={1,1,4,4,Density.DEFAULT,Density.DEFAULT_FACTOR,1,
      1,1,GroundShow.ORIGINAL,0};
  private static final int[] MAXIMUM={2,2,4,5,Density.MAX,40,1,
      1,2,GroundShow.BOTH,4};

  static void apply(int[] options,int mode) {
    if(mode!=STANDARD&&mode!=HOT)throw new IllegalArgumentException("Unknown intensity mode");
    if(options.length<=GroundShow.PATTERN)throw new IllegalArgumentException("Incomplete show options");
    int[] values=mode==HOT?MAXIMUM:NORMAL;
    for(int i=0;i<KEYS.length;i++)options[KEYS[i]]=values[i];
    // Region/pacing changes intentionally stop a themed arrangement from
    // overriding this mode. Its saved flowers/colors and all personal toggles stay.
    options[Presets.PRESET]=0;
    if(options.length>GiantShow.KEY)options[GiantShow.KEY]=0;
  }

  static int state(int[] options) {
    if(options.length<=GroundShow.PATTERN||options[Presets.PRESET]!=0||GiantShow.active(options))return CUSTOM;
    boolean standard=true,hot=true;
    for(int i=0;i<KEYS.length;i++){
      standard&=options[KEYS[i]]==NORMAL[i];
      hot&=options[KEYS[i]]==MAXIMUM[i];
    }
    return hot?HOT:standard?STANDARD:CUSTOM;
  }

  static String label(int state){
    return state==HOT?"最热闹":state==STANDARD?"标准":"自定义";
  }

  private IntensityPreset(){}
}
