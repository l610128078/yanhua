package cn.sky.bloom;

import java.nio.ByteBuffer;

/** GL bottom-up pixels. Sky is estimated from a coherent upper region.
 * Keep enclosed patches of matching sky visible through holes in foliage. */
final class Foreground {
  static boolean foliage(int r,int g,int b){return g>r+6&&g>b+4;}
  private static int channel(byte[] pixels,int i,int c){return pixels[i*4+c]&255;}
  private static int delta(byte[] p,int i,int j){
    return Math.max(Math.abs(channel(p,i,0)-channel(p,j,0)),
        Math.max(Math.abs(channel(p,i,1)-channel(p,j,1)),Math.abs(channel(p,i,2)-channel(p,j,2))));
  }
  private static int bin(int r,int g,int b){return (r/8<<10)|(g/8<<5)|b/8;}
  static ByteBuffer estimate(byte[] pixels,int n){
    if(n<12||pixels.length<n*n*4)throw new IllegalArgumentException("sample");
    // Prefer a coherent, non-green upper-camera region, not the brightest
    // pixels (street lamps and illuminated walls are often brighter than sky).
    // Dark sky below RGB 7 is valid if there is a distinguishable foreground.
    int size=n*n,first=n/3*n;
    int[] histogram=new int[32768];
    for(int i=first;i<size;i++){
      int r=channel(pixels,i,0),g=channel(pixels,i,1),b=channel(pixels,i,2);
      if(foliage(r,g,b))continue;
      int x=i%n,y=i/n;
      int smooth=Math.max(delta(pixels,i,i+(x==n-1?-1:1)),delta(pixels,i,i+(y==n-1?-n:n)));
      if(smooth>Math.max(5,g/8))continue;
      int weight=y>=n*2/3?4:1;
      if(b>=r+6)weight*=2;
      if(r>b+35)weight=Math.max(1,weight/2);
      histogram[bin(r,g,b)]+=weight;
    }
    int best=0;
    for(int i=1;i<histogram.length;i++)if(histogram[i]>histogram[best])best=i;
    if(histogram[best]<size/50)return null;
    int red=0,green=0,blue=0,count=0;
    for(int i=first;i<size;i++){
      int r=channel(pixels,i,0),g=channel(pixels,i,1),b=channel(pixels,i,2);
      if(bin(r,g,b)!=best||foliage(r,g,b))continue;
      red+=r;green+=g;blue+=b;count++;
    }
    if(count<size/80)return null;
    red/=count;green/=count;blue/=count;
    int lum=Math.max(red,Math.max(green,blue));
    int strongL=Math.max(3,lum/10),strongC=Math.max(3,lum/12);
    int looseL=Math.max(5,lum*2/5),looseC=Math.max(6,lum/4);
    int step=Math.max(3,lum/12);
    // Preserve actual gaps in branches, including isolated pixels matching the
    // reference; extend through smooth sky gradients, not sharp roof edges.
    byte[] sky=new byte[size];int[] queue=new int[size];int head=0,tail=0;
    for(int i=0;i<size;i++){
      int r=channel(pixels,i,0),g=channel(pixels,i,1),b=channel(pixels,i,2);
      if(foliage(r,g,b))continue;
      int l=Math.abs(g-green),c=Math.max(Math.abs((b-g)-(blue-green)),Math.abs((g-r)-(green-red)));
      if(l<=strongL&&c<=strongC){sky[i]=2;queue[tail++]=i;}
      else if(l<=looseL&&c<=looseC)sky[i]=1;
    }
    while(head<tail){
      int i=queue[head++],x=i%n;
      if(x>0&&sky[i-1]==1&&delta(pixels,i,i-1)<=step){sky[i-1]=2;queue[tail++]=i-1;}
      if(x<n-1&&sky[i+1]==1&&delta(pixels,i,i+1)<=step){sky[i+1]=2;queue[tail++]=i+1;}
      if(i>=n&&sky[i-n]==1&&delta(pixels,i,i-n)<=step){sky[i-n]=2;queue[tail++]=i-n;}
      if(i<size-n&&sky[i+n]==1&&delta(pixels,i,i+n)<=step){sky[i+n]=2;queue[tail++]=i+n;}
    }
    if(tail<size/50||tail==size)return null;
    // Store sampled *local* RGB, rather than the global sky color. The GPU
    // restores the full camera color on a stable opaque foreground sample,
    // and rejects a badly misaligned sample against the current camera frame.
    byte[] mask=pixels.clone();
    for(int i=0;i<size;i++)mask[i*4+3]=(byte)(sky[i]==2?0:255);
    ByteBuffer result=ByteBuffer.allocateDirect(mask.length);
    result.put(mask);result.flip();return result;
  }

  /** CPU visibility for locating main art; the GPU remains authoritative. */
  static final class View {
    final ByteBuffer pixels;final int size;final float[] warp;
    View(ByteBuffer pixels,int size,float[] warp){this.pixels=pixels;this.size=size;this.warp=warp.clone();}
    float visibility(float x,float y){
      float z=warp[2]*x+warp[5]*y+warp[8];
      if(z<=.001f)return 1;
      float u=(warp[0]*x+warp[3]*y+warp[6])/z,v=(warp[1]*x+warp[4]*y+warp[7])/z;
      if(Math.abs(u)>1||Math.abs(v)>1)return 1;
      int col=Math.max(0,Math.min(size-1,(int)((u+1)*.5f*size))),row=Math.max(0,Math.min(size-1,(int)((v+1)*.5f*size)));
      return 1-(pixels.get(4*(row*size+col)+3)&255)/255f;
    }
  }

  // Column-major H = K_old R_old^T R_now K_now^-1, camera forward is -Z.
  static void warp(float[] out,float[] old,float ox,float oy,float[] now,float nx,float ny){
    for(int col=0;col<3;col++)for(int row=0;row<3;row++){
      float dot=old[row]*now[col]+old[3+row]*now[3+col]+old[6+row]*now[6+col];
      out[col*3+row]=dot*(col==0?1/nx:col==1?1/ny:-1)*(row==0?ox:row==1?oy:-1);
    }
  }
}
