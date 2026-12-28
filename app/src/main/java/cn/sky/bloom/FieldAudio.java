package cn.sky.bloom;

/** Acoustic families, indexed like Flowers and GroundShow. No pitch or synthetic tails. */
final class FieldAudio {
  static final int BOOM=100,HEAVY=101,SOFT=102,SPRAY=103,ROLL=104,POP=105,FAR=106,LOW=107,
      GIANT_RISE=108,GIANT_BLOOM=109,GIANT_ROLL=110,LIFT=111;
  static final int BANK_SIZE=34;
  static final int[][] clips={{27,5,28,6,7,8},{28,4,27,25,5,7},{0,1,2,3,9,10,11},{12,13,14},
      {15,16,17},{18,19,20},{21,22,23,24,26},{21,25,26},{31},{32},{29,30},{33}};
  static final float[] levels={.85f,.92f,1,1.8f,.86f,.88f,1.25f,1,.62f,1.08f,.26f,.58f};
  static final int[] air={
    BOOM,BOOM,HEAVY,BOOM,BOOM,SOFT,BOOM,HEAVY,HEAVY,BOOM,BOOM,BOOM,
    HEAVY,SOFT,SOFT,BOOM,HEAVY,SOFT,BOOM,BOOM,BOOM,HEAVY,BOOM,HEAVY,BOOM,SOFT,
    SOFT,SOFT,SOFT,SOFT,BOOM,SOFT,BOOM,SOFT,BOOM,HEAVY,BOOM,BOOM,BOOM,HEAVY,BOOM,
    BOOM,BOOM,BOOM,SOFT,BOOM,SOFT,BOOM,SOFT};
  static final int[] split={ROLL,POP,ROLL,SOFT,BOOM,HEAVY,POP,ROLL};
  static final int[] ground={
    SPRAY,SPRAY,SPRAY,ROLL, SPRAY,SPRAY,SPRAY,SPRAY,
    SPRAY,SPRAY,ROLL,SPRAY, SPRAY,SPRAY,SPRAY,ROLL,
    POP,POP,POP,POP, POP,POP,POP,POP,
    SPRAY,SPRAY,SPRAY,SPRAY, SPRAY,SPRAY,SPRAY,SPRAY};
  static int report(int type,boolean second,float meters){
    int family=second?split[type-18]:air[type];
    if(meters>850)return family==HEAVY?LOW:FAR;
    if(meters>450&&family==POP)return SOFT;
    return family;
  }
  static float spread(float pan,float fx){
    return Math.min(.93f,Math.max(-.93f,fx<0?-pan:pan));
  }
  private FieldAudio(){}
}
