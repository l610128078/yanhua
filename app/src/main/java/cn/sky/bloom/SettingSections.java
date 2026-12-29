package cn.sky.bloom;

/** Settings destinations. Each existing option has exactly one home. */
final class SettingSections {
  static final int HOME=-1, SHOW=0, AIR=1, GROUND=2, CAMERA=3, MEDIA=4, OPENING=5, ABOUT=6,GIANT=7;
  static final String[] TITLES={"燃放与花型","烟花效果","地面烟花","观景与相机","画质与声音","点火与录像","关于与更新","超巨型单发"};
  static final String[] DESCRIPTIONS={
    "燃放类型、文字与图片、花型、烟花秀与配色",
    "主花大小、距离、方位、光尾及烟雾",
    "地面花型、距离、规模、编排和发射效果",
    "视角、观景高度、屏幕方向与画面校准",
    "画质、烟花声音、音量、声画同步与环境收音",
    "点火动画、视频片头、重播首次烟花秀",
    "作者信息、当前版本与检查更新",
    "花型、独放或混放、规格、颜色与长尾"
  };
  static final int[][] KEYS={
    {ArtDistance.MODE,40,20,0,21,4,1,3},
    {CinematicStyle.MODE,CinematicStyle.PALETTE,11,2,13,14,15,38,39,5,48,49,50,51,52,53,Show.ASCENT_COLOR_KEY,12,7,18},
    {41,42,43,44,32,33,34,35},
    {22,25,26,27,28,29,30,31,8,9,10,36,37},
    {23,47,6,24,19},
    {45,46},
    {},{54,63,56,60,55,59,64,57,58}
  };
  static boolean hasPage(int page){return page>=0&&page<TITLES.length;}
  static boolean visible(int j,int[] a){
    if(j==ArtDistance.MODE)return true;
    if(j==GiantShow.KEY)return true;
    if(j==GiantShow.LAYOUT)return Integer.bitCount(GiantShow.pool(a))>1;
    if(j==GiantShow.GAP)return GiantShow.active(a)&&GiantShow.mode(a)>=4;
    if(j==CinematicStyle.MODE||j==CinematicStyle.PALETTE)return true;
    if(j>=GiantShow.SIZE&&j<=GiantShow.SPARKS)return GiantShow.active(a);
    boolean visible=!(j>=Observation.GROUND_HEIGHT&&j<=Observation.CUSTOM_HEIGHT&&j!=Observation.heightKey(a))
        &&(j!=Observation.CUSTOM_RANGE||Observation.mode(a)==Observation.CUSTOM)
        &&(j!=HorizonMask.OFFSET||HorizonMask.mode(a)==HorizonMask.MANUAL)
        &&(j!=Density.CUSTOM_KEY||Density.level(a)==6)
        &&(j!=Density.FAR_KEY||Density.level(a)>=5);
    if(j==Opening.SAVE)visible=a[Opening.KEY]==1;
    if(j>GroundShow.MODE&&j<=GroundShow.PATTERN)visible=GroundShow.active(a);
    if(GroundShow.mode(a)==GroundShow.ONLY){
      if(j==0||j==1||j==2||j==11||j==13||j==14||j==15||j==20||j==21||j==31||j==32||j==38||j==39||j==5||j==48||j==49||j==50||j==51||j==52||j==53||j==Show.ASCENT_COLOR_KEY)visible=false;
    }
    if(GroundShow.mode(a)==3&&j>=32&&j<=35)visible=false;
    return visible;
  }
  private SettingSections(){}
}
