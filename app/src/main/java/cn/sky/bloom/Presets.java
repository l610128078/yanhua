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
    new Profile("浏阳 · 国际花炮文化节","彩色烟花一层接一层，高潮时连绵不断",1,2,1,0,2,2,3,3,2,0,4,1,1,2,4,6,8,12,18,25,34,40),
    new Profile("浏阳 · 天空之门","金色流光围成一道大环",2,2,1,1,1,2,2,3,0,0,0,1,3,34,35,36,37,14),
    new Profile("浏阳 · 七彩祥云","彩色烟雾和闪光，拖着长尾",1,1,1,0,1,2,2,3,1,1,2,2,4,10,11,14,17,25),
    new Profile("浏阳 · 蓝色流星雨","冰蓝色烟花像流星雨一样落下",3,2,1,2,1,2,2,3,2,1,3,1,13,14,17,31,33,36),
    new Profile("浏阳 · 仲夏花火夜 (7月19日)","彩烟开场，银瀑垂落，交叉扇面接红金齐放",1,2,1,0,2,2,3,3,2,0,3,2,1,2,4,5,8,12,15,18,20,21),
    new Profile("上海 · 童话城堡风格","彩色弧线搭配童话图案",4,1,1,0,1,1,2,2,1,0,2,1,1,6,10,11,41,42,43,44,45),
    new Profile("香港 · 维港国庆","红金色烟花从近到远铺满天际",1,2,2,0,2,1,3,3,2,0,4,1,1,2,4,8,12,24,42),
    new Profile("澳门 · 国际烟花竞技","各种花型交错燃放",1,2,2,0,2,2,3,2,2,0,4,1,3,6,7,8,18,19,23,26,35),
    new Profile("台北 · 101 跨年","高低错落的烟花搭配旋转星环",4,2,1,0,2,1,1,3,1,1,2,1,3,26,30,31,34,35,37,38),
    new Profile("日本长冈 · 凤凰","铺满天空的金色长尾缓缓落下",1,2,2,1,2,2,3,4,2,0,5,1,2,5,12,14,15,16,24),
    new Profile("日本大曲 · 创造花火","多层花型排列成对称的波浪",1,2,2,0,1,2,3,2,2,0,4,1,6,7,8,9,11,18,21,23,35),
    new Profile("日本片贝 · 四尺玉风格","一朵巨大的圆形烟花，拖着长长金丝",5,0,0,1,0,2,3,4,0,1,0,1,2,7,8,12,18,21),
    new Profile("悉尼 · 海港跨年","多个方向的烟花连片炸开",0,2,2,0,2,2,3,3,4,0,5,1,1,2,4,12,14,18,21,24),
    new Profile("迪拜 · 高塔跨年","从低到高交错燃放，搭配金色冠菊",4,2,2,1,2,1,2,3,1,0,3,1,2,5,12,15,30,31,35),
    new Profile("哈伊马角 · 海岸盛典","海岸一带的烟花接连绽放",0,2,2,0,2,2,3,3,4,0,5,1,1,2,14,17,33,34,44),
    new Profile("伦敦 · 跨年光环","多彩烟花围着中央光环",2,2,1,0,2,1,2,2,1,0,0,1,3,30,34,35,37,38,39,40),
    new Profile("巴黎 · 铁塔国庆","金色、红蓝色烟花与层叠光束",4,1,2,0,1,2,2,3,1,0,3,1,1,5,10,12,17,31,45),
    new Profile("纽约 · 独立日","色彩鲜艳的城市烟花连续绽放",0,2,2,0,2,1,3,3,3,0,4,1,1,4,6,18,20,24,25,42),
    new Profile("马德拉 · 全城跨年","远近都有烟花，天际线一直亮着",0,2,2,0,2,2,2,2,4,0,5,1,1,2,6,12,14,26,34),
    new Profile("佛罗里达 · 童话夜空","暖色花球、爱心和童话图案",4,1,1,0,1,2,2,2,1,0,2,1,1,4,10,41,43,44,45,47),
    new Profile("蒙特利尔 · 国际烟花大赛","不同配色交替，烟花连绵不断",1,2,2,0,1,2,3,3,2,0,4,1,2,4,7,11,18,23,25,32,36),
    new Profile("2027 · 三羊开泰","金色倒数、新年快乐、三羊跃空、双尾流星与彩色大柳。32 秒循环，建议横屏。",6,2,1,0,2,2,2,2,0,0,0,1,1,2,4,6,12),
    new Profile("七彩天幕 · 彩虹瀑布","彩虹垂瀑、交错彩扇、白金闪爆与蓝白星冠，彩烟随风铺满天幕。22 秒循环。",7,2,1,0,2,2,3,2,0,0,0,2,2,4,14,17,34),
    new Profile("园博园 · 七彩祥云瀑布","分层彩烟、动态照明、交错火丝和蓝白星冠，16.83 秒循环。",8,2,1,0,2,2,3,1,0,0,0,2,2,4,14,17,34)
  };
  static boolean garden(int[] o){return active(o)!=null&&active(o).pattern==8;}
  static boolean rainbow(int[] o){return active(o)!=null&&active(o).pattern==7;}
  static boolean newYear(int[] o){return active(o)!=null&&active(o).pattern==6;}
  static Profile active(int[] o) {
    int n=o.length>PRESET?o[PRESET]:0;
    return n>0 && n<=all.length?all[n-1]:null;
  }
  static int smoke(int[] o) {return o.length>SMOKE?Math.max(0,Math.min(2,o[SMOKE])):0;}
  static void apply(int[] o,int id) {
    if(id==0){o[PRESET]=0;return;}
    Profile p=all[id-1];
    if(p.pattern==6||p.pattern==7||p.pattern==8){
      if(GiantShow.solo(o))o[GiantShow.KEY]=0;
      if(GroundShow.mode(o)==GroundShow.ONLY)o[GroundShow.MODE]=GroundShow.ORIGINAL;
    }
    if(o.length>NewYear.MASK)o[NewYear.MASK]=0;
    Flowers.save(o,p.mask);
    o[PRESET]=id; o[1]=p.layout; o[2]=p.distance; o[3]=p.color; o[4]=p.pace;
    o[5]=p.tail; o[11]=p.size; o[12]=p.thick; o[13]=p.coverage; o[14]=p.pitch;
    o[15]=p.radius; o[SMOKE]=p.smoke;
  }
  static boolean affects(int k){return k==0||k==1||k==2||k==3||k==4||k==5||k>=11&&k<=15;}
}
