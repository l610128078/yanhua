package cn.sky.bloom;

import java.nio.ByteBuffer;

/** Camera-only, bottom-up RGBA. Grow sky from the upper field, stopping at
 * silhouette edges. Similar-coloured patches inside buildings are not seeds. */
final class Foreground {
  private static final int[][] GAP_DIRECTIONS={{1,0},{-1,0},{0,1},{0,-1}};
  static boolean foliage(int r,int g,int b){return g>r+6&&g>b+4;}
  static int difference(byte[] p,int a,int b){
    int k=a*4,j=b*4;
    return Math.max(Math.abs((p[k]&255)-(p[j]&255)),Math.max(
        Math.abs((p[k+1]&255)-(p[j+1]&255)),Math.abs((p[k+2]&255)-(p[j+2]&255))));
  }

  // No visible silhouette means there is no evidence for a foreground mask.
  // A hand covering the lens often yields a smooth very-dark reddish gradient;
  // the same conservative rule also handles a featureless dark sky. Do not
  // trigger on real sharp outlines, foliage texture, or bright scenes.
  static boolean featurelessLowLight(byte[] p,int n){
    if(n<12||p.length<n*n*4)return false;
    int total=n*n,bright=0,edges=0,texture=0;
    int edgeLimit=Math.max(4,n/6),textureLimit=Math.max(5,total/50);
    for(int i=0;i<total;i++){
      int k=4*i,r=p[k]&255,g=p[k+1]&255,b=p[k+2]&255;
      if(((r+2*g+b)/4>90||Math.max(r,Math.max(g,b))>150)&&++bright>total/50)return false;
      if(i%n!=0){
        int d=difference(p,i,i-1);
        if(d>=9&&++edges>edgeLimit)return false;
        if(d>=4&&++texture>textureLimit)return false;
      }
      if(i>=n){
        int d=difference(p,i,i-n);
        if(d>=9&&++edges>edgeLimit)return false;
        if(d>=4&&++texture>textureLimit)return false;
      }
    }
    return true;
  }

  /** Garden test-line guard for lens-cover/red low-light fields. Sensor
   * noise and a soft exposure/vignetting patch are not silhouette evidence.
   * Keep genuine hard boundaries: a 2x3 local comparison suppresses isolated
   * noisy pixels while preserving a roof, branch or frame edge. */
  static boolean gardenAmbiguousLowLight(byte[] p,int n){
    if(n<12||p.length<n*n*4)return false;
    int total=n*n,bright=0,red=0,leaf=0;
    for(int i=0;i<total;i++){
      int k=i*4,r=p[k]&255,g=p[k+1]&255,b=p[k+2]&255;
      if((r+2*g+b)/4>80||Math.max(r,Math.max(g,b))>125)bright++;
      if(r>g+7&&r>b+5)red++;
      if(foliage(r,g,b))leaf++;
    }
    // Strict scope: predominantly red/dim field, not normal daylight or
    // ordinary neutral dark silhouettes; avoid throwing away foliage.
    if(bright>total/32||red<total*.52f||leaf>total/32)return false;
    int coherent=0,maxEdges=Math.max(10,n/5);
    for(int y=2;y<n-2;y++)for(int x=2;x<n-2;x++){
      int i=y*n+x;
      if(difference(p,i,i+1)>=9&&contrast(p,n,x,y,true)>=12&&++coherent>maxEdges)return false;
      if(difference(p,i,i+n)>=9&&contrast(p,n,x,y,false)>=12&&++coherent>maxEdges)return false;
    }
    return true;
  }
  private static int contrast(byte[] p,int n,int x,int y,boolean horizontal){
    int peak=0;
    for(int c=0;c<3;c++){
      int left=0,right=0;
      for(int k=-1;k<=1;k++)for(int d=0;d<=1;d++){
        int a=horizontal?(y+k)*n+x-d:(y-d)*n+x+k;
        int b=horizontal?(y+k)*n+x+1+d:(y+1+d)*n+x+k;
        left+=p[a*4+c]&255;right+=p[b*4+c]&255;
      }
      peak=Math.max(peak,Math.abs(left-right)/6);
    }
    return peak;
  }

  // The display may be locked during recording. Choose the up-facing edge
  // using gravity in camera coordinates, including a mirrored preview.
  static ByteBuffer estimate(byte[] pixels,int n,float upX,float upY){
    if(Math.max(Math.abs(upX),Math.abs(upY))<.10f)return estimate(pixels,n);
    int up=Math.abs(upX)>Math.abs(upY)?(upX>0?1:3):(upY>0?0:2);
    if(up==0)return estimate(pixels,n);
    int total=n*n;
    byte[] upright=new byte[4*total];
    for(int i=0;i<total;i++){
      int from=4*source(i,n,up);
      System.arraycopy(pixels,from,upright,4*i,4);
    }
    ByteBuffer mask=estimate(upright,n);
    if(mask==null)return null;
    // Return original RGB and orientation for the existing GL reprojection.
    for(int i=0;i<total;i++)upright[i]=mask.get(i*4+3);
    mask.put(pixels,0,total*4);mask.flip();
    for(int i=0;i<total;i++)mask.put(4*source(i,n,up)+3,upright[i]);
    return mask;
  }

  private static int source(int i,int n,int up){
    int x=i%n,y=i/n;
    return up==1?(n-1-x)*n+y:up==2?n*n-1-i:x*n+n-1-y;
  }

  // A lintel can hide the entire top edge. Look for a substantial smooth
  // patch of daylight below it, not just a few blue reflections on a wall.
  static boolean daylight(byte[] p,int i){
    int r=p[i*4]&255,g=p[i*4+1]&255,b=p[i*4+2]&255;
    return g>=105&&b>=150&&b>=g+9&&b>=r+20&&g>=r-4;
  }

  static ByteBuffer estimate(byte[] pixels,int n){
    if(n<12||pixels.length<n*n*4)throw new IllegalArgumentException("sample");
    if(featurelessLowLight(pixels,n))return null;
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
    boolean framed=false;
    if(blueSky*4<eligible||eligible<total/64){
      int[] light=new int[32];int samples=0;
      for(int i=total/2;i<total-n;i++){
        if(!daylight(pixels,i)||difference(pixels,i,i+n)>10||difference(pixels,i,i+1)>10)continue;
        light[(pixels[i*4+1]&255)/8]++;samples++;
      }
      if(samples>total/10){
        histogram=light;eligible=blueSky=samples;framed=true;
      }
    }
    if(eligible<total/64)return leaves(pixels,n);
    int bin=0,sum=0;
    while(bin<31&&(sum+=histogram[bin])<eligible*.58f)bin++;
    int red=0,green=0,blue=0,count=0;
    for(int i=framed?total/2:total*3/4;i<total;i++){
      if(framed&&!daylight(pixels,i))continue;
      int r=pixels[4*i]&255,g=pixels[4*i+1]&255,b=pixels[4*i+2]&255;
      if(Math.abs(g-bin*8-4)>12||foliage(r,g,b)||r>b+35)continue;
      red+=r;green+=g;blue+=b;count++;
    }
    if(count<total/150)return leaves(pixels,n);
    red/=count;green/=count;blue/=count;
    boolean dayBlue=green>60&&blueSky*4>eligible;
    int tolerance=Math.max(3,green/5),chroma=Math.max(7,green/6);
    int edge=Math.min(22,Math.max(3,green/9+1));
    // 0 obstacle, 1 admissible, 2 sky, 3 close match, 4 sky gap,
    // 5/6 visited component (loose/close match).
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
      if(!framed&&i>=total-n*Math.max(2,n/14)&&(near||dayBlue&&b>r+24&&b>g+12)){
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
    // A large view of sky may be cut off by a frame or divided by
    // mullions. Only reopen broad regions above mid-frame. Small panes
    // inside distant facades must remain opaque, even when sky-coloured.

    for(int root=total/2;root<total;root++){
      if(state[root]!=3&&!(dayBlue&&state[root]==1&&daylight(pixels,root)))continue;
      int size=1,high=0,left=n,right=0,low=n,top=0,similar=0,border=0,leafBorder=0;
      queue[0]=root;state[root]=(byte)(state[root]==3?6:5);
      for(int k=0;k<size;k++){
        int i=queue[k],x=i%n,y=i/n;
        left=Math.min(left,x);right=Math.max(right,x);
        low=Math.min(low,y);top=Math.max(top,y);
        if(y>=n/2)high++;
        if(dayBlue?daylight(pixels,i):Math.abs((pixels[4*i+1]&255)-green)<=Math.max(2,tolerance/3))similar++;
        for(int step:steps){
          int j=i+step;
          if(j<0||j>=total||(step==-1&&x==0)||(step==1&&x==n-1))continue;
          if(state[j]==0){int p=4*j;border++;if(foliage(pixels[p]&255,pixels[p+1]&255,pixels[p+2]&255))leafBorder++;}
          if((state[j]!=1&&state[j]!=3)||difference(pixels,i,j)>edge)continue;
          state[j]=(byte)(state[j]==3?6:5);queue[size++]=j;
        }
      }
      boolean opening=size>=total/16&&high>=total/40&&similar*2>=size&&
          right-left>=n/6&&top-low>=n/6&&size*2>=(right-left+1)*(top-low+1);
      // Small true sky holes within a leafy crown can be fully enclosed by
      // greenery. Require a sky colour match and a mostly green boundary;
      // dark/grey facade windows do not meet this evidence gate.
      opening|=size>=4&&high*2>=size&&similar*2>=size&&border>=4&&leafBorder*4>=border*3;
      if(opening){
        end+=size;
        for(int k=0;k<size;k++)state[queue[k]]=2;
      }
    }
    if(end<total/64)return leaves(pixels,n);
    if(end==total)return null;
    // Leafless branches and sparse leaves can enclose small genuine sky
    // pockets. Reopen sky-coloured cells bounded by thin silhouettes in two
    // independent directions; do not let colour alone reopen a distant window.
    int gaps=0;
    for(int i=total/2;i<total;i++){
      if(state[i]!=3&&state[i]!=6)continue;
      int x=i%n,y=i/n,horizontal=0,vertical=0;
      for(int[] direction:GAP_DIRECTIONS){
        int dx=direction[0],dy=direction[1];
        boolean crossed=false;
        for(int d=1;d<=4;d++){
          int xx=x+d*dx,yy=y+d*dy;if(xx<0||xx>=n||yy<0||yy>=n)break;
          int j=yy*n+xx;
          if(state[j]==0){crossed=true;continue;}
          if(crossed&&state[j]==2&&difference(pixels,i,j)<=Math.max(7,tolerance)){
            if(dx!=0)horizontal++;else vertical++;
          }
          break;
        }
      }
      if(horizontal>0&&vertical>0){queue[gaps++]=i;}
    }
    for(int k=0;k<gaps;k++)state[queue[k]]=2;
    for(int k=0;k<gaps;k++){
      int i=queue[k];
      for(int step:steps){
        int j=i+step;
        if(j<total/2||j>=total||(state[j]!=3&&state[j]!=6)||
            (step==-1&&i%n==0)||(step==1&&j%n==0)||difference(pixels,i,j)>edge)continue;
        state[j]=2;queue[gaps++]=j;
      }
    }
    end+=gaps;
    // Retain sky through thin branches without reopening isolated windows.
    for(int i=0;i<total;i++)if(state[i]==3||state[i]==6){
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

  // Accumulate classification evidence only at a reprojected, colour-matched
  // point. Never average the camera image or carry ground permission forward.
  // Three consistent votes can correct a bad label. A single outlier cannot
  // make an unchanged roof or a large patch of sky blink.
  static byte[] stabilize(ByteBuffer current,int n,ByteBuffer previous,byte[] confidence,float[] h){
    byte[] scores=new byte[n*n];
    for(int i=0;i<scores.length;i++){
      int k=4*i;
      boolean wall=(current.get(k+3)&255)>127;
      int score=wall?4:0;
      if(previous!=null&&confidence!=null){
        float u=(2*(i%n)+1f)/n-1,v=(2*(i/n)+1f)/n-1;
        float z=h[2]*u+h[5]*v+h[8];
        if(z>.01f){
          float x=(1+(h[0]*u+h[3]*v+h[6])/z)*.5f*n;
          float y=(1+(h[1]*u+h[4]*v+h[7])/z)*.5f*n;
          if(x>=0&&x<n&&y>=0&&y<n){
            int j=(int)y*n+(int)x;
            int tolerance=7+(current.get(k+1)&255)/12;
            boolean same=true;
            for(int c=0;c<3;c++)if(Math.abs((current.get(k+c)&255)-(previous.get(j*4+c)&255))>tolerance){same=false;break;}
            if(same){
              score=Math.max(0,Math.min(4,confidence[j]+(wall?1:-1)));
              boolean retain=score==2?(previous.get(j*4+3)&255)>127:score>2;
              current.put(k+3,(byte)(retain?255:0));
            }
          }
        }
      }
      scores[i]=(byte)score;
    }
    return scores;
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
