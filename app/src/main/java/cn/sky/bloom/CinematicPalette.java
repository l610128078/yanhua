package cn.sky.bloom;

/** Optional artistic colours. Keep these IDs separate from the existing opt[3] index. */
enum CinematicPalette {
  ORIGINAL(0,"原配色",0,0,0,0),
  ROYAL_GOLD(1,"皇家鎏金",0xfff9e4,0xffcf69,0xef952f,0xac451a),
  ICE_BLUE(2,"冰晶银蓝",0xf4fcff,0x77d9ff,0x92baff,0x325396),
  CHERRY(3,"樱花绯红",0xfff1f7,0xff99c3,0xed477d,0x8d2344),
  JADE(4,"翡翠流金",0xfffed1,0x44efae,0xffcc5a,0xc26024),
  VIOLET(5,"紫罗星河",0xf8f4ff,0xbc82ff,0x7052eb,0x452270),
  SCARLET(6,"赤焰金雨",0xfff4dd,0xff3430,0xffb632,0xa93216),
  AURORA(7,"极光幻彩",0xeaffff,0x49f6d5,0x7268ff,0x253983),
  CHAMPAGNE(8,"香槟玫瑰",0xfff8eb,0xfbd598,0xf49882,0x9f5329);

  final int id;
  final String label;
  private final int core,body,tail,ember;

  CinematicPalette(int id,String label,int core,int body,int tail,int ember){
    this.id=id;
    this.label=label;
    this.core=core;
    this.body=body;
    this.tail=tail;
    this.ember=ember;
  }

  // Resolve once per selection, not once per spark.
  static CinematicPalette fromId(int id){
    for(CinematicPalette p:values())if(p.id==id)return p;
    return ORIGINAL;
  }

  /** Input is the already resolved legacy colour. Age is normalized to the spark lifetime.
   *  Preserve alpha, including the renderer's plain 0xRRGGBB convention. */
  int sample(int original,float age,boolean imageOriginal){
    if(this==ORIGINAL||imageOriginal||!Float.isFinite(age))return original;
    int rgb;
    if(age<=0)rgb=core;
    else if(age<.12f)rgb=blend(core,body,age/.12f);
    else if(age<.65f)rgb=blend(body,tail,(age-.12f)/.53f);
    else if(age<1)rgb=blend(tail,ember,(age-.65f)/.35f);
    else rgb=ember;
    return (original&0xff000000)|rgb;
  }

  private static int blend(int a,int b,float t){
    float u=t*t*(3-2*t);
    return (channel(a>>16,b>>16,u)<<16)|(channel(a>>8,b>>8,u)<<8)|channel(a,b,u);
  }

  private static int channel(int a,int b,float u){
    return Math.round((a&255)+((b&255)-(a&255))*u);
  }
}
