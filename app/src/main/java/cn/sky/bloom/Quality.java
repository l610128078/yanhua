package cn.sky.bloom;

/** Independent render quality/LOD; never changes the spatial/time scheduling of bursts. */
final class Quality {
  static final int KEY=23, LOW=0, STANDARD=1, HIGH=2;
  static final String[] names={"省电 · 低负载","标准 · 原画质","高画质 · 精细光迹"};

  static int level(int[] options) {
    return options.length>KEY && options[KEY]>=LOW && options[KEY]<=HIGH ? options[KEY] : STANDARD;
  }
  static int starStep(int quality,float distance) {
    return quality==LOW?(distance>800?3:distance>400?2:1):1;
  }
  static int cityStep(int quality,float distance,float bound) {
    return quality==LOW && distance>bound*.48f?2:1;
  }
  static int trailCap(int quality,float distance,int ideal,int adaptive) {
    int count=Math.min(ideal,adaptive);
    if(quality==LOW) {
      // Retain the bright heads and outline; shorten computationally expensive trails.
      count=Math.min(count,Math.max(2,ideal/2));
      if(distance>800)count=Math.min(count,3);
      else if(distance>400)count=Math.min(count,5);
    }else if(distance>800)count=Math.min(count,quality==HIGH?12:10);
    return Math.max(1,count);
  }
  static int trailBudget(int quality) {
    return quality==LOW?32000:quality==HIGH?58500:51500;
  }
  static int smokePuffs(int quality,int standard,float distance) {
    return quality==LOW?Math.max(3,standard/(distance>800?3:2)):standard;
  }
  static int recordingEdge(int quality) {
    return quality==LOW?960:1280;
  }
  private Quality(){}
}
