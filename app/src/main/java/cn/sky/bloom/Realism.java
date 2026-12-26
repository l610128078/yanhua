package cn.sky.bloom;

/** Artistic screen-space firework particles; no physical device simulation or controls. */
final class Realism {
  private Realism(){}
  static boolean spinner(int type){return type==29||type==30||type==31;}
  static float unit(int i,float seed){
    double x=Math.sin(i*127.1+seed*311.7)*43758.5453;
    return (float)(x-Math.floor(x));
  }
  /** Independent, bounded local curls. They start at zero, never rotate an entire burst. */
  static void curl(int type,int index,float seed,float time,float[] out){
    float q=Math.max(0,time), phase=seed*6.283185f;
    float frequency=type==31?7+seed*6:11+seed*13;
    float sign=(index&1)==0?1:-1;
    float slow=(float)(1-Math.exp(-q*4));
    float falloff=(float)Math.exp(-q*.16);
    float a=(type==31?.038f:type==29?.022f:.031f)*(.55f+unit(index,seed)*.65f);
    float envelope=a*slow*falloff, theta=phase+sign*frequency*q;
    out[0]=envelope*((float)Math.cos(theta)-(float)Math.cos(phase))*.74f;
    out[1]=envelope*((float)Math.sin(theta)-(float)Math.sin(phase))*.74f;
    out[2]=envelope*.32f*(float)Math.sin(theta*.83f+index);
  }
  /** Smooth individual burn-down: head strength is strongest early, then a brief fading ember. */
  static float brightness(float age,float seed,float t){
    if(age<0||age>=1)return 0;
    float fade=1-age;
    float flicker=.86f+.14f*(float)Math.sin(t*(12+seed*17)+seed*91);
    return (.56f+.58f*seed)*flicker*(float)Math.pow(fade, .88);
  }
  static int tailColor(int rgb,float trail){
    float u=Math.min(1,Math.max(0,trail));
    float a=.62f*u;
    int r=Math.round((rgb>>16&255)*(1-a)+255*a);
    int g=Math.round((rgb>>8&255)*(1-a)+160*a);
    int b=Math.round((rgb&255)*(1-a)+72*a);
    return r<<16|g<<8|b;
  }
}
