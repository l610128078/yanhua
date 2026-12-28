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
  /** Lower control dock in dp, including real system-bar/cutout safe insets. */
  static final class BottomDock {
    final int center,shutterLeft,shutterGap,shutterSize,shutterBottom,
        left,right,chipWidth,chipHeight,chipBottom,statusBottom;
    final boolean stacked;
    BottomDock(int width,int height,int safeLeft,int safeRight,int safeTop,int safeBottom) {
      int available=Math.max(1,width-safeLeft-safeRight);
      ScreenLayout layout=new ScreenLayout(available,Math.max(1,height-safeTop-safeBottom));
      center=safeLeft+available/2;
      shutterSize=layout.shutter;
      shutterLeft=center-shutterSize/2;
      shutterBottom=safeBottom+layout.bottom;
      chipHeight=48;
      shutterGap=8;
      int capacity=(available-shutterSize-2*layout.side-2*shutterGap)/2;
      stacked=capacity<48;
      if(stacked){
        // Extra-narrow fold split: keep the same two buttons in a compact row
        // just above the shutter rather than squeezing touch targets below 48dp.
        chipWidth=Math.max(48,Math.min(78,(available-2*layout.side-shutterGap)/2));
        left=center-chipWidth-shutterGap/2;
        right=center+shutterGap/2;
        chipBottom=shutterBottom+shutterSize+6;
        statusBottom=chipBottom+chipHeight+6;
      }else{
        chipWidth=Math.min(78,capacity);
        left=shutterLeft-shutterGap-chipWidth;
        right=shutterLeft+shutterSize+shutterGap;
        chipBottom=shutterBottom+(shutterSize-chipHeight)/2;
        statusBottom=shutterBottom+shutterSize+10;
      }
    }
  }
  // Nonessential live chrome becomes quieter without reducing touch targets or text contrast.
  static int overlaySurface(boolean live){return live?0x770b0e19:0x990b0e19;}
  static int shutterSurface(boolean live){return live?0xe6b83046:0xffffc57c;}
  static int shutterStroke(boolean live){return live?0xd9ffffff:0xeeffffff;}
  static int shutterStrokeWidth(boolean live){return live?3:4;}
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
  // Match sensor rotation to the camera exposure time, not to the nearest
  // callback. Re-orthogonalize the two interpolated axes before reprojection.
  static float[] poseAt(long ts,long[] times,float[][] samples,float[] out){
    int lo=-1,hi=-1;
    for(int i=0;i<times.length;i++){
      long t=times[i];
      if(t<=0)continue;
      if(t<=ts&&(lo<0||t>times[lo]))lo=i;
      if(t>=ts&&(hi<0||t<times[hi]))hi=i;
    }
    if(lo<0)return hi<0?null:samples[hi];
    if(hi<0||lo==hi)return samples[lo];
    long span=times[hi]-times[lo];
    if(span>60000000L)return samples[ts-times[lo]<times[hi]-ts?lo:hi];
    float f=(ts-times[lo])/(float)span;
    for(int k=0;k<6;k++)out[k]=samples[lo][k]+f*(samples[hi][k]-samples[lo][k]);
    if(!unit(out,0))return samples[lo];
    float dot=out[0]*out[3]+out[1]*out[4]+out[2]*out[5];
    for(int k=0;k<3;k++)out[k+3]-=dot*out[k];
    if(!unit(out,3))return samples[lo];
    out[6]=out[1]*out[5]-out[2]*out[4];
    out[7]=out[2]*out[3]-out[0]*out[5];
    out[8]=out[0]*out[4]-out[1]*out[3];
    return out;
  }
  private static boolean unit(float[] v,int i){
    float norm=(float)Math.sqrt(v[i]*v[i]+v[i+1]*v[i+1]+v[i+2]*v[i+2]);
    if(norm<.001f)return false;
    for(int j=i;j<i+3;j++)v[j]/=norm;
    return true;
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
