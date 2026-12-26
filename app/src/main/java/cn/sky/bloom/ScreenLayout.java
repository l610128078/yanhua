package cn.sky.bloom;

/** Shared density-independent overlay and pixel-space viewport/recording geometry. */
final class ScreenLayout {
  final int top,side,modeTop,bottom,shutter,statusBottom,chipPad,chipText;
  final boolean compact,sameRow;
  ScreenLayout(int widthDp,int heightDp){
    compact=heightDp<460 || widthDp<335;
    sameRow=heightDp<460 && widthDp>=375;
    top=compact?12:36;
    side=widthDp<360?9:18;
    modeTop=sameRow?top:top+(compact?43:48);
    bottom=compact?12:44;
    shutter=compact?64:(widthDp>=600?96:88);
    statusBottom=bottom+shutter+10;
    chipPad=compact?9:16;
    chipText=compact?13:15;
  }
  static int settingsWidth(int widthDp){return Math.min(Math.max(1,widthDp),680);}
  static boolean splitPreview(int widthDp,int heightDp){return widthDp>=500&&widthDp>heightDp*1.15f&&heightDp<620;}
  static int flowerColumns(int widthDp){return widthDp<330?2:widthDp>=750?8:4;}
  static int[] fit(int maxW,int maxH,int w,int h){
    double scale=Math.min(maxW/(double)Math.max(1,w),maxH/(double)Math.max(1,h));
    return new int[]{Math.max(1,Math.min(maxW,(int)Math.round(w*scale))),Math.max(1,Math.min(maxH,(int)Math.round(h*scale)))};
  }
  static int[] recordSize(int w,int h){return recordSize(w,h,1280);}
  static int[] recordSize(int w,int h,int edge){
    float ratio=w/(float)Math.max(1,h);
    int rw=ratio>=1?edge:Math.max(160,Math.round(edge*ratio/16)*16);
    int rh=ratio>=1?Math.max(160,Math.round(edge/ratio/16)*16):edge;
    return new int[]{rw,rh};
  }
  static void screenPose(float[] raw,int rotation,float[] out){
    int turns=((rotation%4)+4)%4;
    for(int row=0;row<3;row++){
      int j=row*3;
      float x=raw[j],y=raw[j+1],z=raw[j+2];
      if(turns==0){out[j]=x;out[j+1]=y;}
      if(turns==1){out[j]=y;out[j+1]=-x;}
      if(turns==2){out[j]=-x;out[j+1]=-y;}
      if(turns==3){out[j]=-y;out[j+1]=x;}
      out[j+2]=z;
    }
  }
}
