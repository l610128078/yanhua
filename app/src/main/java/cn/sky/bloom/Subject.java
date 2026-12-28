package cn.sky.bloom;

import java.util.Arrays;

/** Small, on-device silhouette extractor. No source image is retained. */
final class Subject {
  final int w,h;
  final int[] pixels,work,component;
  final boolean[] background;
  final int[] step;
  Subject(int[] p,int w,int h){
    this.w=w;this.h=h;
    pixels=new int[p.length];work=new int[p.length];component=new int[p.length];
    background=new boolean[p.length];step=new int[]{1,-1,w,-w};
    for(int i=0;i<p.length;i++){
      if((p[i]>>>24)<100)continue;
      int r=0,g=0,b=0,n=0;
      for(int y=Math.max(0,i/w-1);y<=Math.min(h-1,i/w+1);y++)
        for(int x=Math.max(0,i%w-1);x<=Math.min(w-1,i%w+1);x++){
          int c=p[y*w+x];
          if((c>>>24)<100)continue;
          r+=c>>16&255;g+=c>>8&255;b+=c&255;n++;
        }
      pixels[i]=0xff000000|(r/n<<16)|(g/n<<8)|b/n;
    }
  }
  boolean valid(int i,int j){
    return j>=0&&j<pixels.length&&Math.abs(i%w-j%w)<=1;
  }
  boolean border(int i){return i%w==0||i%w==w-1||i<w||i>=pixels.length-w;}
  boolean peel(){
    int[] bins=new int[4097];int total=0,mode=0;
    for(int i=0;i<pixels.length;i++)if(border(i)){
      int c=pixels[i],bin=c==0?0:1+((c>>12)&3840)+((c>>8)&240)+((c>>4)&15);
      bins[bin]++;total++;
      if(bins[bin]>bins[mode])mode=bin;
    }
    if(mode==0&&bins[0]>total/8){
      for(int i=0;i<pixels.length;i++)background[i]=pixels[i]==0;
      return true;
    }
    int bg=0xff000000|(((mode-1)&3840)<<12)|(((mode-1)&240)<<8)|(((mode-1)&15)<<4)|0x080808;
    int end=0;
    for(int i=0;i<pixels.length;i++)if(border(i)&&SparkArt.diff(bg,pixels[i])<48){
      work[end++]=i;background[i]=true;
    }
    if(end<total*.32f){Arrays.fill(background,false);return false;}
    for(int k=0;k<end;k++)for(int offset:step){
      int j=work[k]+offset;
      if(valid(work[k],j)&&!background[j]&&SparkArt.diff(bg,pixels[j])<64){
        background[j]=true;work[end++]=j;
      }
    }
    return true;
  }
  // Connected components discard isolated background flecks. Keep distinct
  // smaller parts of a logo, with a mild preference for the center.
  void prune(boolean[] keep,boolean photo){
    Arrays.fill(component,0);
    int[] scores=new int[keep.length+1];int best=0,id=0;
    for(int i=0;i<keep.length;i++)if(keep[i]&&component[i]==0){
      int end=1;work[0]=i;component[i]=++id;
      for(int k=0;k<end;k++){
        int at=work[k];
        for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
          int j=at+dx+dy*w;
          if(valid(at,j)&&keep[j]&&component[j]==0){work[end++]=j;component[j]=id;}
        }
      }
      boolean central=Math.abs(i%w-w/2)<w*.36&&Math.abs(i/w-h/2)<h*.36;
      scores[id]=end*(central?3:2);best=Math.max(best,scores[id]);
    }
    for(int i=0;i<keep.length;i++)keep[i]&=scores[component[i]]>=Math.max(photo?10:6,best/(photo?28:80));
  }
  SparkArt simplify(){
    boolean cut=peel();
    boolean[] keep=new boolean[pixels.length];
    for(int i=0;i<pixels.length;i++)keep[i]=pixels[i]!=0&&!background[i];
    if(cut)prune(keep,false);
    int left=w,right=-1,top=h,bottom=-1;
    for(int i=0;i<keep.length;i++)if(keep[i]){
      left=Math.min(left,i%w);right=Math.max(right,i%w);
      top=Math.min(top,i/w);bottom=Math.max(bottom,i/w);
    }
    if(right<=left||bottom<=top)throw new IllegalArgumentException();
    int span=Math.max(right-left,bottom-top)+1;
    int[] strength=new int[pixels.length],hist=new int[256];
    boolean[] silhouette=new boolean[pixels.length];
    int edges=0;
    for(int i=0;i<keep.length;i++)if(keep[i]){
      for(int offset:step){
        int j=i+offset;
        if(!valid(i,j)||!keep[j]){silhouette[i]=cut;continue;}
        int far=j+offset;
        if(valid(j,far)&&keep[far])j=far;
        strength[i]=Math.max(strength[i],SparkArt.diff(pixels[i],pixels[j]));
      }
      if(strength[i]>=32){hist[strength[i]]++;edges++;}
    }
    int threshold=32;
    while(edges>Math.max(520,span*6)&&threshold<255)edges-=hist[threshold++];
    boolean[] lines=new boolean[keep.length];
    for(int i=0;i<keep.length;i++)lines[i]=keep[i]&&(silhouette[i]||strength[i]>=threshold);
    prune(lines,true);
    int[] sparse=new int[keep.length];
    int stride=Math.max(2,span/29),lineStride=Math.max(1,(span+99)/100);
    boolean[] occupied=new boolean[keep.length];
    for(int pass=0;pass<2;pass++)for(int i=0;i<keep.length;i++){
      if(!keep[i]||!lines[i]||(pass==0)!=silhouette[i])continue;
      int cell=(i/w/lineStride)*w+i%w/lineStride;
      if(!occupied[cell]){sparse[i]=pixels[i];occupied[cell]=true;}
    }
    if(cut)for(int y=top;y<=bottom;y+=stride)for(int x=left;x<=right;x+=stride){
      int i=y*w+x;
      if(keep[i]&&!lines[i])sparse[i]=pixels[i];
    }
    return SparkArt.sample(sparse,w,h,true,false);
  }
}
