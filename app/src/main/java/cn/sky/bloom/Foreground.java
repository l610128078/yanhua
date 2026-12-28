package cn.sky.bloom;

import java.nio.ByteBuffer;

/** GL bottom-up pixels. Sky is estimated from a coherent upper region.
 * Keep enclosed patches of matching sky visible through holes in foliage. */
final class Foreground {
  static boolean foliage(int r,int g,int b){return g>r+6&&g>b+4;}
  static ByteBuffer estimate(byte[] pixels,int n){
    int[] histogram=new int[32];
    int eligible=0;
    for(int i=n*n*2/3;i<n*n;i++){
      int r=pixels[4*i]&255,g=pixels[4*i+1]&255,b=pixels[4*i+2]&255;
      if(foliage(r,g,b)||r>b+35||g<7)continue;
      histogram[g/8]++;eligible++;
    }
    if(eligible<n*n/22)return null;
    int bin=0,sum=0;
    while(bin<31&&(sum+=histogram[bin])<eligible*.69f)bin++;
    int red=0,green=0,blue=0,count=0;
    for(int i=n*n*2/3;i<n*n;i++){
      int r=pixels[4*i]&255,g=pixels[4*i+1]&255,b=pixels[4*i+2]&255;
      if(Math.abs(g-bin*8-4)>10||foliage(r,g,b)||r>b+35)continue;
      red+=r;green+=g;blue+=b;count++;
    }
    if(count<n*n/65)return null;
    red/=count;green/=count;blue/=count;
    int tolerance=Math.max(6,green/4),chroma=Math.max(9,green/5);
    byte[] mask=new byte[n*n*4];
    int visible=0,blocked=0;
    for(int i=0;i<n*n;i++){
      int r=pixels[4*i]&255,g=pixels[4*i+1]&255,b=pixels[4*i+2]&255;
      boolean cloud=!foliage(r,g,b)&&green>100&&g>green&&Math.max(Math.abs(g-r),Math.abs(g-b))<28;
      boolean sky=cloud||(!foliage(r,g,b)&&g>=green-tolerance&&g<=green+2*tolerance
          &&Math.abs((b-g)-(blue-green))<chroma&&Math.abs((g-r)-(green-red))<chroma);
      mask[i*4]=(byte)red;mask[i*4+1]=(byte)green;mask[i*4+2]=(byte)blue;
      mask[i*4+3]=(byte)(sky?0:255);
      if(sky)visible++;else blocked++;
    }
    if(visible<n*n/18||blocked<n)return null;
    ByteBuffer result=ByteBuffer.allocateDirect(mask.length);
    result.put(mask);result.flip();return result;
  }

  // Column-major H = K_old R_old^T R_now K_now^-1, camera forward is -Z.
  static void warp(float[] out,float[] old,float ox,float oy,float[] now,float nx,float ny){
    for(int col=0;col<3;col++)for(int row=0;row<3;row++){
      float dot=old[row]*now[col]+old[3+row]*now[3+col]+old[6+row]*now[6+col];
      out[col*3+row]=dot*(col==0?1/nx:col==1?1/ny:-1)*(row==0?ox:row==1?oy:-1);
    }
  }
}
