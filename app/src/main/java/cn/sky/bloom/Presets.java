package cn.sky.bloom;

/** Original, stylized AR visual interpretations of public shows, not event recordings. */
final class Presets {
  static final int SMOKE=18, MIC=19, PRESET=20;
  static final class Profile {
    final String name, desc;
    final int pattern, layout, distance, color, pace, tail, size, thick, coverage, pitch, radius, smoke;
    final long mask;
    Profile(String name,String desc,int pattern,int layout,int distance,int color,int pace,int tail,
            int size,int thick,int coverage,int pitch,int radius,int smoke,int... flowers) {
      this.name=name; this.desc=desc; this.pattern=pattern; this.layout=layout; this.distance=distance;
      this.color=color; this.pace=pace; this.tail=tail; this.size=size; this.thick=thick;
      this.coverage=coverage; this.pitch=pitch; this.radius=radius; this.smoke=smoke;
      long bits=0; for(int f:flowers) bits|=Flowers.bit(f); this.mask=bits;
    }
  }
  // Pattern 0: panoramic districts, 1: broad symmetric waves, 2: floating ring,
  // 3: falling curtains, 4: stacked skyline, 5: monumental solitary bursts.
  static final Profile[] all={
    new Profile("浏阳 · 国际花炮文化节","多层彩色花海与连贯高潮",1,2,1,0,2,2,3,3,2,0,4,1,1,2,4,6,8,12,18,25,34,40),
    new Profile("浏阳 · 天空之门","虚拟环形天幕与金色流光",2,2,1,1,1,2,2,3,0,0,0,1,3,34,35,36,37,14),
    new Profile("浏阳 · 七彩祥云","彩色云雾、闪烁与长尾",1,1,1,0,1,2,2,3,1,1,2,2,4,10,11,14,17,25),
    new Profile("浏阳 · 蓝色流星雨","冰蓝长尾形成渐落光幕",3,2,1,2,1,2,2,3,2,1,3,1,13,14,17,31,33,36),
    new Profile("浏阳 · 仲夏花火夜 (7月19日)","彩烟开场、宽幅多彩礼花和逐步积烟；原创风格",1,2,1,0,2,2,3,3,2,0,3,2,1,2,4,5,8,12,15,18,20,21),
    new Profile("上海 · 童话城堡风格","梦幻彩色弧线与图案",4,1,1,0,1,1,2,2,1,0,2,1,1,6,10,11,41,42,43,44,45),
    new Profile("香港 · 维港国庆","宽幅红金花海和层叠远景",1,2,2,0,2,1,3,3,2,0,4,1,1,2,4,8,12,24,42),
    new Profile("澳门 · 国际烟花竞技","多花型交错与高密度变化",1,2,2,0,2,2,3,2,2,0,4,1,3,6,7,8,18,19,23,26,35),
    new Profile("台北 · 101 跨年","高低层次、旋转星环",4,2,1,0,2,1,1,3,1,1,2,1,3,26,30,31,34,35,37,38),
    new Profile("日本长冈 · 凤凰","金色宽幕与长时间垂落",1,2,2,1,2,2,3,4,2,0,5,1,2,5,12,14,15,16,24),
    new Profile("日本大曲 · 创造花火","精细多层花型与对称波浪",1,2,2,0,1,2,3,2,2,0,4,1,6,7,8,9,11,18,21,23,35),
    new Profile("日本片贝 · 四尺玉风格","巨大孤立圆花、悠长金丝",5,0,0,1,0,2,3,4,0,1,0,1,2,7,8,12,18,21),
    new Profile("悉尼 · 海港跨年","多方位宽阔天幕、层叠闪光",0,2,2,0,2,2,3,3,4,0,5,1,1,2,4,12,14,18,21,24),
    new Profile("迪拜 · 高塔跨年","垂直层叠与高空金色冠菊",4,2,2,1,2,1,2,3,1,0,3,1,2,5,12,15,30,31,35),
    new Profile("哈伊马角 · 海岸盛典","辽阔海岸式环绕花海",0,2,2,0,2,2,3,3,4,0,5,1,1,2,14,17,33,34,44),
    new Profile("伦敦 · 跨年光环","中心环形光幕与多彩节拍",2,2,1,0,2,1,2,2,1,0,0,1,3,30,34,35,37,38,39,40),
    new Profile("巴黎 · 铁塔国庆","优雅金色、红蓝和层叠光束",4,1,2,0,1,2,2,3,1,0,3,1,1,5,10,12,17,31,45),
    new Profile("纽约 · 独立日","鲜艳多色、连续都市焰火",0,2,2,0,2,1,3,3,3,0,4,1,1,4,6,18,20,24,25,42),
    new Profile("马德拉 · 全城跨年","远近环绕，天际线持续有花",0,2,2,0,2,2,2,2,4,0,5,1,1,2,6,12,14,26,34),
    new Profile("佛罗里达 · 童话夜空","温暖花球、爱心与梦幻图形",4,1,1,0,1,2,2,2,1,0,2,1,1,4,10,41,43,44,45,47),
    new Profile("蒙特利尔 · 国际烟花大赛","多色主题交替与连续绽放",1,2,2,0,1,2,3,3,2,0,4,1,2,4,7,11,18,23,25,32,36)
  };
  static Profile active(int[] o) {
    int n=o.length>PRESET?o[PRESET]:0;
    return n>0 && n<=all.length?all[n-1]:null;
  }
  static int smoke(int[] o) {return o.length>SMOKE?Math.max(0,Math.min(2,o[SMOKE])):0;}
  static void apply(int[] o,int id) {
    if(id==0){o[PRESET]=0;return;}
    Profile p=all[id-1];
    Flowers.save(o,p.mask);
    o[PRESET]=id; o[1]=p.layout; o[2]=p.distance; o[3]=p.color; o[4]=p.pace;
    o[5]=p.tail; o[11]=p.size; o[12]=p.thick; o[13]=p.coverage; o[14]=p.pitch;
    o[15]=p.radius; o[SMOKE]=p.smoke;
  }
  static boolean affects(int k){return k==0||k==1||k==2||k==3||k==4||k==5||k>=11&&k<=15;}
}
