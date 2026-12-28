package cn.sky.bloom;

/** Visual-only readable dwell for airborne artwork, with a soft burn-out.
 * Ordinary flowers keep their own physical-size and lifetime models. */
final class ArtHold {
  static final float SHELL_LIFE=5.0f, CITY_LIFE=3.8f;
  static final float SHELL_FALL=1.85f,CITY_FALL=.85f;
  private static float smooth(float value){
    float u=Math.max(0,Math.min(1,value));
    return u*u*(3-2*u);
  }
  static float brightness(float time,float life,float seed){
    if(time<0||time>=life)return 0;
    // Let the pattern finish forming, keep the dots readable, then burn out
    // independently. No screen-space anchor or sudden end-frame disappearance.
    float rise=.60f+.40f*smooth((time+.08f)/.85f);
    float fade=smooth((life-time)/(life*.39f));
    float twinkle=.90f+.10f*(float)Math.sin(time*(12+seed*17)+seed*91);
    return rise*fade*twinkle*(.82f+.18f*seed);
  }
  private ArtHold(){}
}
