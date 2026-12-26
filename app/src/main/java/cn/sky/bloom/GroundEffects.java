package cn.sky.bloom;

/** Purely virtual near-ground effects. Geometry is world-space and does not follow the display. */
final class GroundEffects {
  static final int ENABLE=32, DENSITY=33, SMOKE=34, LIGHT=35;
  static final String[] switching={"关闭","开启"}, densityNames={"少量","自然","密集"};
  static boolean enabled(int[] o){return GroundShow.mode(o)!=3&&o.length>ENABLE&&o[ENABLE]==1;}
  static int density(int[] o){return Observation.value(o,DENSITY,1,3);}
  static boolean smoke(int[] o){return o.length>SMOKE&&o[SMOKE]==1;}
  static boolean light(int[] o){return o.length>LIGHT&&o[LIGHT]==1;}
  static float launchHeight(float age,float duration,float rise){
    float u=Math.max(0,Math.min(1,age/duration));
    return rise*(1.65f*u-.65f*u*u);
  }
  // All terms are functions of the same launch time and world-space anchor.
  static float sparkHeight(float age,float v){return Math.max(0,v*age-4.9f*age*age);}
  private GroundEffects(){}
}
