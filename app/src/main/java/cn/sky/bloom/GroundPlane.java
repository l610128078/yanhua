package cn.sky.bloom;

import java.nio.ByteBuffer;

/** Conservative image-space support for live emitters. No GPS or depth claims.
 * Pixels are bottom-up in the physical camera viewport, before fireworks. */
final class GroundPlane {
  static final int STEP=4, FLOOR=180;
  final int side;
  final boolean[] support;
  GroundPlane(int side){this.side=side;support=new boolean[side*side];}

  // Reject sky, foliage, strong edges, glare, featureless darkness and blue glass.
  static GroundPlane sample(byte[] rgba,ByteBuffer mask,int n,float[] pose,float fx,float fy){
    if(mask==null||Math.abs(fx)<.01f||fy<.01f)return null;
    int side=n/STEP;
    GroundPlane floor=new GroundPlane(side);
    int[] shade=new int[side*side];
    boolean[] texture=new boolean[shade.length],below=new boolean[shade.length];
    for(int y=0;y<side;y++)for(int x=0;x<side;x++){
      float u=(2*x+1f)/side-1,v=(2*y+1f)/side-1;
      below[y*side+x]=pose[6]*u/fx+pose[7]*v/fy-pose[8]<-.006f;
      int sum=0,min=255,max=0,good=0;
      for(int j=0;j<STEP;j++)for(int i=0;i<STEP;i++){
        int p=4*((y*STEP+j)*n+x*STEP+i);
        int r=rgba[p]&255,g=rgba[p+1]&255,b=rgba[p+2]&255;
        int l=(r+2*g+b)/4;
        if((mask.get(p+3)&255)==255&&l>=15&&l<238&&b-r<32&&
            Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<58&&!Foreground.foliage(r,g,b))good++;
        sum+=l;min=Math.min(min,l);max=Math.max(max,l);
      }
      int k=y*side+x;
      if(good==16&&max-min<=45){shade[k]=sum/16;texture[k]=max-min>=4;}
    }
    // Look downhill along the screen projection of gravity. A ledge must
    // never seed support across the discontinuity to the street below it.
    float dx=-pose[6]*fx,dy=-pose[7]*fy,scale=Math.max(Math.abs(dx),Math.abs(dy));
    if(scale<.08f)return null;
    dx/=scale;dy/=scale;
    boolean found=false;
    for(int y=0;y<side;y++)for(int x=0;x<side;x++){
      int k=y*side+x;
      if(shade[k]==0||!below[k])continue;
      // If the same surface continues above the physical horizon, it is
      // more likely a facade than pavement. Require a visible upper break.
      boolean boundary=false;
      for(int j=1;j<side;j++){
        int a=Math.round(x-j*dx),b=Math.round(y-j*dy);
        if(a<0||a>=side||b<0||b>=side)break;
        int z=b*side+a;
        if(shade[z]==0||Math.abs(shade[z]-shade[k])>36){boundary=true;break;}
        if(!below[z])break;
      }
      if(!boundary)continue;
      int count=0,rough=0,prev=shade[k];
      for(int j=0;j<side;j++){
        int a=Math.round(x+j*dx),b=Math.round(y+j*dy);
        if(a<0||a>=side||b<0||b>=side)break;
        int z=b*side+a;
        if(shade[z]==0||Math.abs(shade[z]-prev)>19||Math.abs(shade[z]-shade[k])>46){count=0;break;}
        if(texture[z])rough++;
        prev=shade[z];count++;
      }
      if(count>=4&&rough*3>=count){
        floor.support[k]=true;found=true;
      }
    }
    return found?floor:null;
  }

  boolean covers(float x,float y){
    if(!(Math.abs(x)<1&&Math.abs(y)<1))return false;
    int a=(int)((x+1)*.5f*side),b=(int)((y+1)*.5f*side);
    if(a<1||b<1||a>=side-1||b>=side-1)return false;
    // Require a patch, never just a one-pixel skyline or window rail.
    for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++)
      if(!support[(b+j)*side+a+i])return false;
    return true;
  }

  void mark(ByteBuffer mask){
    int n=side*STEP;
    for(int k=0;k<support.length;k++)if(support[k])
      for(int j=0;j<STEP;j++)for(int i=0;i<STEP;i++)
        mask.put(4*((k/side*STEP+j)*n+k%side*STEP+i)+3,(byte)FLOOR);
  }

  static final class View {
    final GroundPlane current,previous;
    final float[] warp,prior;
    View(GroundPlane current,float[] warp,GroundPlane previous,float[] prior){
      this.current=current;this.previous=previous;this.warp=warp;this.prior=prior;
    }
    static boolean hit(GroundPlane map,float[] h,float x,float y){
      float d=h[2]*x+h[5]*y+h[8];
      return d>.01f&&map.covers((h[0]*x+h[3]*y+h[6])/d,(h[1]*x+h[4]*y+h[7])/d);
    }
    boolean allows(float x,float y){
      return Math.abs(x)<1&&Math.abs(y)<1&&hit(current,warp,x,y)&&hit(previous,prior,x,y);
    }
  }
}
