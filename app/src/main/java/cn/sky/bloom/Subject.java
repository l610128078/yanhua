package cn.sky.bloom;

import java.util.Arrays;

/** On-device, bounded color/contour extraction. Not semantic object recognition. */
final class Subject {
  final int w,h;
  final int[] pixels,work,component;
  final int[] step;
  Subject(int[] p,int w,int h){
    if(w<2||h<2||w>384||h>384||p.length!=w*h)throw new IllegalArgumentException();
    this.w=w;this.h=h;pixels=new int[p.length];work=new int[p.length];component=new int[p.length];step=new int[]{1,-1,w,-w};
    // Smooth only nearly identical opaque neighbors; preserve thin strokes,
    // alpha boundaries and the actual colors of the subject.
    for(int i=0;i<p.length;i++){
      if((p[i]>>>24)<100)continue;
      int r=0,g=0,b=0,n=0;
      for(int y=Math.max(0,i/w-1);y<=Math.min(h-1,i/w+1);y++)for(int x=Math.max(0,i%w-1);x<=Math.min(w-1,i%w+1);x++){
        int c=p[y*w+x];if((c>>>24)<100||SparkArt.diff(c|0xff000000,p[i]|0xff000000)>25)continue;
        r+=c>>16&255;g+=c>>8&255;b+=c&255;n++;
      }
      pixels[i]=n==0?p[i]|0xff000000:0xff000000|(r/n<<16)|(g/n<<8)|b/n;
    }
  }
  boolean valid(int i,int j){return j>=0&&j<pixels.length&&Math.abs(i%w-j%w)<=1;}
  boolean border(int i){return i%w==0||i%w==w-1||i<w||i>=pixels.length-w;}
  static int bin(int c){return ((c>>12)&3840)+((c>>8)&240)+((c>>4)&15);}
  int[] palette(){
    int[] count=new int[4096],sumR=new int[4096],sumG=new int[4096],sumB=new int[4096];int borderCount=0;
    for(int i=0;i<pixels.length;i++)if(border(i)&&pixels[i]!=0){int c=pixels[i],b=bin(c);count[b]++;sumR[b]+=c>>16&255;sumG[b]+=c>>8&255;sumB[b]+=c&255;borderCount++;}
    int[] colors=new int[16];int n=0,total=0;
    while(n<colors.length&&total<borderCount*.96){int best=0;for(int i=1;i<count.length;i++)if(count[i]>count[best])best=i;
      int votes=count[best];if(votes<Math.max(2,borderCount/150))break;
      colors[n++]=0xff000000|(sumR[best]/votes<<16)|(sumG[best]/votes<<8)|sumB[best]/votes;total+=votes;count[best]=0;
    }
    return Arrays.copyOf(colors,n);
  }
  int contrast(int c,int[] palette){int result=255;for(int bg:palette)result=Math.min(result,SparkArt.diff(c,bg));return result;}
  /** Returns a conservative foreground mask, including transparent logos and
   * distinct colors against a varied perimeter. If colors are ambiguous, prefer
   * a compact strong subject rather than the entire photograph's background. */
  boolean[] foregroundMask(){
    int n=pixels.length,alpha=0,borderAlpha=0,perimeter=2*w+2*h-4;
    boolean[] keep=new boolean[n];for(int i=0;i<n;i++)if(pixels[i]==0){alpha++;if(border(i))borderAlpha++;}
    if(alpha>n/50&&borderAlpha>perimeter/12){for(int i=0;i<n;i++)keep[i]=pixels[i]!=0;prune(keep,false);return keep;}
    int[] colors=palette(),distance=new int[n];
    for(int i=0;i<n;i++)distance[i]=pixels[i]==0?0:contrast(pixels[i],colors);
    boolean[] bg=new boolean[n];int end=0;
    for(int i=0;i<n;i++)if(border(i)&&(pixels[i]==0||distance[i]<=30)){bg[i]=true;work[end++]=i;}
    // Peel from every edge, so gradients or multiple background colors can be
    // removed. Crossing a sharp boundary requires a very strong palette match.
    for(int k=0;k<end;k++)for(int offset:step){int i=work[k],j=i+offset;if(!valid(i,j)||bg[j])continue;
      if(pixels[j]==0||distance[j]<=12||distance[j]<=42&&SparkArt.diff(pixels[i],pixels[j])<=25){bg[j]=true;work[end++]=j;}}
    int foreground=0;
    for(int i=0;i<n;i++){keep[i]=pixels[i]!=0&&!bg[i];
      if(keep[i]&&colors.length<=5&&distance[i]<=9)keep[i]=false; // genuine holes in flat-background icons
      if(keep[i])foreground++;}
    // A busy photograph can otherwise turn into the entire frame's edges.
    // Choose stronger, non-border palette colors if the connected peel did
    // not produce a useful separation. A manual crop is offered in the UI.
    if(foreground>n*.70f||end<n/12){
      int strong=0;for(int i=0;i<n;i++)if(pixels[i]!=0&&distance[i]>=34)strong++;
      if(strong>=Math.max(8,n/100)&&strong<foreground*.88f){for(int i=0;i<n;i++)keep[i]=pixels[i]!=0&&distance[i]>=34;}
    }
    prune(keep,true);return keep;
  }
  // Preserve separate visible parts of a logo; reject isolated speckles and
  // edge-connected clutter using actual component centroid, size and borders.
  void prune(boolean[] keep,boolean photo){
    Arrays.fill(component,0);int[] scores=new int[keep.length+1],sizes=new int[keep.length+1],touches=new int[keep.length+1];int best=0,id=0;
    for(int i=0;i<keep.length;i++)if(keep[i]&&component[i]==0){
      int end=1;work[0]=i;component[i]=++id;long sumX=0,sumY=0;int edge=0;
      for(int k=0;k<end;k++){
        int at=work[k];sumX+=at%w;sumY+=at/w;if(border(at))edge++;
        for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){int j=at+dx+dy*w;if(valid(at,j)&&keep[j]&&component[j]==0){work[end++]=j;component[j]=id;}}
      }
      boolean central=Math.abs(sumX/(double)end-w*.5)<w*.37&&Math.abs(sumY/(double)end-h*.5)<h*.37;
      int score=end*(central?4:2);if(photo&&edge*3>end)score=Math.max(1,score/3);
      sizes[id]=end;touches[id]=edge;scores[id]=score;best=Math.max(best,score);
    }
    for(int i=0;i<keep.length;i++)if(keep[i]){int c=component[i];keep[i]=photo?sizes[c]>=Math.max(8,best/95)&&scores[c]>=Math.max(14,best/45):sizes[c]>=4;
      if(photo&&touches[c]*2>sizes[c]&&scores[c]<best/4)keep[i]=false;
    }
  }
  SparkArt simplify(){
    boolean[] keep=foregroundMask();int left=w,right=-1,top=h,bottom=-1;
    for(int i=0;i<keep.length;i++)if(keep[i]){left=Math.min(left,i%w);right=Math.max(right,i%w);top=Math.min(top,i/w);bottom=Math.max(bottom,i/w);}
    if(right<=left||bottom<=top)throw new IllegalArgumentException("No distinct subject");
    int span=Math.max(right-left,bottom-top)+1;
    int[] strength=new int[pixels.length],hist=new int[256];boolean[] silhouette=new boolean[pixels.length];int edges=0;
    for(int i=0;i<keep.length;i++)if(keep[i]){
      for(int offset:step){int j=i+offset;if(!valid(i,j)||!keep[j]){silhouette[i]=true;continue;}
        int far=j+offset;if(valid(j,far)&&keep[far])j=far;strength[i]=Math.max(strength[i],SparkArt.diff(pixels[i],pixels[j]));}
      if(!silhouette[i]&&strength[i]>=28){hist[strength[i]]++;edges++;}
    }
    int threshold=28;while(edges>Math.max(350,span*3)&&threshold<255)edges-=hist[threshold++];
    // Preserve the complete outside contour first, then high-contrast internal
    // features, then a light even fill. All sampling is spatially distributed.
    int[] sparse=new int[keep.length];byte[] kind=new byte[keep.length];int lineStride=Math.max(1,(span+119)/120),stride=Math.max(2,span/30);
    boolean[] occupied=new boolean[keep.length];
    for(int pass=0;pass<2;pass++)for(int i=0;i<keep.length;i++){
      if(!keep[i]||(pass==0?!silhouette[i]:silhouette[i]||strength[i]<threshold))continue;
      int cell=(i/w/lineStride)*w+i%w/lineStride;if(!occupied[cell]){sparse[i]=pixels[i];kind[i]=(byte)(pass+1);occupied[cell]=true;}
    }
    for(int y=top;y<=bottom;y+=stride)for(int x=left;x<=right;x+=stride){int i=y*w+x;if(keep[i]&&sparse[i]==0){sparse[i]=pixels[i];kind[i]=3;}}
    // Keep the contour and key details ahead of fill when a complex shape
    // exceeds the particle limit. Keep the geometric extrema explicitly.
    int[] counts=new int[4];for(byte k:kind)if(k>0)counts[k]++;
    if(counts[1]+counts[2]+counts[3]>SparkArt.LIMIT){
      int cap=SparkArt.LIMIT-4;int[] budget={0,Math.min(900,counts[1]),Math.min(480,counts[2]),0};
      budget[3]=Math.min(counts[3],cap-budget[1]-budget[2]);
      int rem=cap-budget[1]-budget[2]-budget[3];for(int k=1;k<=3;k++){int d=Math.min(rem,counts[k]-budget[k]);budget[k]+=d;rem-=d;}
      int[] extrema={-1,-1,-1,-1},seen=new int[4];for(int i=0;i<sparse.length;i++)if(kind[i]>0){
        if(extrema[0]<0||i%w<extrema[0]%w)extrema[0]=i;
        if(extrema[1]<0||i%w>extrema[1]%w)extrema[1]=i;
        if(extrema[2]<0)extrema[2]=i;extrema[3]=i;
        int k=kind[i],now=++seen[k];if((long)now*budget[k]/counts[k]==(long)(now-1)*budget[k]/counts[k])sparse[i]=0;
      }
      for(int i:extrema)if(i>=0)sparse[i]=pixels[i];
    }
    // We already cut the background. Do not run another corner-color removal.
    return SparkArt.sampleMasked(sparse,w,h);
  }
}
