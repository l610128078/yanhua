package cn.sky.bloom;

import java.nio.ByteBuffer;

/** Camera-only, bottom-up RGBA. Grow sky from the upper field, stopping at
 * silhouette edges. Similar-coloured patches inside buildings are not seeds. */
final class Foreground {
  static boolean foliage(int r,int g,int b){return g>r+6&&g>b+4;}
  static int difference(byte[] p,int a,int b){
    int k=a*4,j=b*4;
    return Math.max(Math.abs((p[k]&255)-(p[j]&255)),Math.max(
        Math.abs((p[k+1]&255)-(p[j+1]&255)),Math.abs((p[k+2]&255)-(p[j+2]&255))));
  }

  static ByteBuffer estimate(byte[] pixels,int n){
    if(n<12||pixels.length<n*n*4)throw new IllegalArgumentException("sample");
    int total=n*n;
    int[] histogram=new int[32];
    int eligible=0,blueSky=0;
    // Favour smooth sky patches over noisy treetops and bright windows.
    for(int i=total*3/4;i<total-n;i++){
      int r=pixels[4*i]&255,g=pixels[4*i+1]&255,b=pixels[4*i+2]&255;
      if(foliage(r,g,b)||r>b+35||difference(pixels,i,i+n)>12)continue;
      histogram[g/8]++;eligible++;
      if(b-g>18&&b-r>30)blueSky++;
    }
    if(eligible<total/64)return leaves(pixels,n);
    int bin=0,sum=0;
    while(bin<31&&(sum+=histogram[bin])<eligible*.58f)bin++;
    int red=0,green=0,blue=0,count=0;
    for(int i=total*3/4;i<total;i++){
      int r=pixels[4*i]&255,g=pixels[4*i+1]&255,b=pixels[4*i+2]&255;
      if(Math.abs(g-bin*8-4)>12||foliage(r,g,b)||r>b+35)continue;
      red+=r;green+=g;blue+=b;count++;
    }
    if(count<total/150)return leaves(pixels,n);
    red/=count;green/=count;blue/=count;
    boolean dayBlue=green>60&&blueSky*4>eligible;
    int tolerance=Math.max(3,green/5),chroma=Math.max(7,green/6);
    int edge=Math.min(22,Math.max(3,green/9+1));
    // 0 obstacle, 1 admissible, 2 connected sky, 3 close colour match.
    byte[] state=new byte[total];
    int[] queue=new int[total];
    int end=0;
    for(int i=0;i<total;i++){
      int r=pixels[4*i]&255,g=pixels[4*i+1]&255,b=pixels[4*i+2]&255;
      if(foliage(r,g,b))continue;
      boolean near=Math.abs(g-green)<=tolerance&&Math.abs(b-g-blue+green)<chroma
          &&Math.abs(g-r-green+red)<chroma;
      boolean possible=dayBlue?
          (b>blue*.59f&&b>=g-6&&b>=r-6&&g>green*.42f):
          (g>=green-2*tolerance&&g<=green+3*tolerance&&
           Math.abs(b-g-blue+green)<=chroma+12&&Math.abs(g-r-green+red)<=chroma+12);
      if(!possible&&!near)continue;
      state[i]=(byte)(near?3:1);
      if(i>=total-n*Math.max(2,n/14)&&(near||dayBlue&&b>r+24&&b>g+12)){
        state[i]=2;queue[end++]=i;
      }
    }
    int[] steps={-n,-1,1,n};
    for(int k=0;k<end;k++){
      int i=queue[k];
      for(int step:steps){
        int j=i+step;
        if(j<0||j>=total||state[j]==0||state[j]==2||
           (step==-1&&i%n==0)||(step==1&&j%n==0))continue;
        if(difference(pixels,i,j)>edge)continue;
        state[j]=2;queue[end++]=j;
      }
    }
    if(end<total/64)return leaves(pixels,n);
    if(end==total)return null;
    // Retain sky through thin branches without reopening isolated windows.
    for(int i=0;i<total;i++)if(state[i]==3){
      int x=i%n,y=i/n;
      if((x>1&&state[i-2]==2)||(x+2<n&&state[i+2]==2)||
         (y>1&&state[i-2*n]==2)||(y+2<n&&state[i+2*n]==2))state[i]=4;
    }
    byte[] mask=pixels.clone();
    for(int i=0;i<total;i++)mask[i*4+3]=(byte)(state[i]==2||state[i]==4?0:255);
    ByteBuffer result=ByteBuffer.allocateDirect(mask.length);
    result.put(mask);result.flip();return result;
  }

  // A canopy can occupy the entire upper strip. Do not discard strong
  // foliage evidence just because a reliable sky seed is unavailable.
  private static ByteBuffer leaves(byte[] p,int n){
    int count=0;
    byte[] mask=p.clone();
    for(int i=0;i<n*n;i++){
      int k=i*4;
      boolean leaf=foliage(p[k]&255,p[k+1]&255,p[k+2]&255);
      if(leaf)count++;
      mask[k+3]=(byte)(leaf?255:0);
    }
    if(count<n*n/30)return null;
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
