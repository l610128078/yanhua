package cn.sky.bloom;

import java.nio.ByteBuffer;
import java.util.Arrays;

final class ForegroundCheck {
  static final int N=160;
  static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
  static void pixel(byte[] p,int x,int y,int rgb){int i=4*(y*N+x);p[i]=(byte)(rgb>>16);p[i+1]=(byte)(rgb>>8);p[i+2]=(byte)rgb;p[i+3]=(byte)255;}
  static byte[] scene(int sky,int roof,int branch,boolean gradient){
    byte[] p=new byte[N*N*4];
    for(int y=0;y<N;y++)for(int x=0;x<N;x++){
      int c=sky;if(gradient){int d=(y-N/2)/10;c+=d*0x010101;}
      if(x>=14&&x<73&&y<112)c=roof;
      if(x>=108&&x<128&&!(y>=72&&y<89))c=branch;
      if(x>=104&&x<140&&y>=112&&y<117)c=branch;
      pixel(p,x,y,c);
    }return p;
  }
  static int alpha(ByteBuffer p,int x,int y){return p.get(4*(y*N+x)+3)&255;}
  static void caseOf(int sky,int roof,int branch,boolean gradient,String label){
    byte[] source=scene(sky,roof,branch,gradient);ByteBuffer p=Foreground.estimate(source,N);
    require(p!=null,label+": estimate");
    for(int[] xy:new int[][]{{40,90},{116,52},{137,114}}){
      require(alpha(p,xy[0],xy[1])==255,label+": occluder "+Arrays.toString(xy));
      int i=4*(xy[1]*N+xy[0]);for(int c=0;c<3;c++)require(p.get(i+c)==source[i+c],"local sampled color");
    }
    for(int[] xy:new int[][]{{82,80},{116,80},{20,130},{145,30}})require(alpha(p,xy[0],xy[1])==0,label+": sky or hole "+Arrays.toString(xy));
    Foreground.View view=new Foreground.View(p,N,new float[]{1,0,0,0,1,0,0,0,1});
    require(view.visibility(-.5f,.125f)==0&&view.visibility(.45f,0)==1,"main-art placement uses same matte");
    Foreground.View shifted=new Foreground.View(p,N,new float[]{1,0,0,0,1,0,.45f,0,1});
    require(shifted.visibility(0,0)==1&&shifted.visibility(.99f,0)==1,"warp and unknown edge");
  }
  static void stability(){
    byte[] raw=scene(0x87b6eb,0x736f70,0x224133,false);
    ByteBuffer prev=Foreground.estimate(raw,N);
    float[] h={1,0,0,0,1,0,0,0,1};
    byte[] votes=Foreground.stabilize(prev,N,null,null,h);
    for(int t=0;t<10;t++){
      ByteBuffer p=ByteBuffer.wrap(raw.clone());
      for(int i=3;i<raw.length;i+=4)p.put(i,(byte)(t%2==0?255:prev.get(i)));
      votes=Foreground.stabilize(p,N,prev,votes,h);
      require(alpha(p,85,142)==0&&alpha(p,44,74)==255,"whole sky blink");
      prev=p;
    }
    // A moving edge exposes a different colour and must update immediately.
    ByteBuffer shifted=Foreground.estimate(raw,N);
    shifted.put(4*(74*N+44),(byte)0xfa);shifted.put(4*(74*N+44)+3,(byte)0);
    Foreground.stabilize(shifted,N,prev,votes,h);
    require(alpha(shifted,44,74)==0,"no old wall trail");
    h[6]=.25f;
    ByteBuffer moved=ByteBuffer.wrap(raw.clone());
    int i=4*(140*N+20);
    moved.put(i+3,(byte)255);
    Foreground.stabilize(moved,N,prev,votes,h);
    require(alpha(moved,20,140)==0&&alpha(moved,159,140)==255,"warp and newly visible border");
    h[6]=0;
    for(int j=0;j<3;j++){
      ByteBuffer p=ByteBuffer.wrap(raw.clone());
      votes=Foreground.stabilize(p,N,prev,votes,h);prev=p;
    }
    require(alpha(prev,85,142)==255,"consistent correction must converge");
  }
  static void frames(){
    for(int side=0;side<4;side++){
      byte[] p=new byte[4*N*N];
      for(int y=0;y<N;y++)for(int x=0;x<N;x++){
        int rgb=0x65696b;
        if(x>=14&&x<146&&y>=42&&y<119&&Math.abs(x-80)>4)rgb=0xa6c7ed;
        if(x>32&&x<58&&y>10&&y<31)rgb=0xa6c7ed;
        int i=rot(x,y,side);
        pixel(p,i%N,i/N,rgb);
      }
      ByteBuffer mask=Foreground.estimate(p,N,new float[]{0,1,0,-1}[side],new float[]{1,0,-1,0}[side]);
      require(mask!=null,"framed daylight "+side);
      for(int[] xy:new int[][]{{36,91,0},{112,77,0},{80,91,255},{50,125,255},{40,20,255},{3,50,255}}){
        int i=rot(xy[0],xy[1],side);
        require(alpha(mask,i%N,i/N)==xy[2],"opening, frame or facade "+side+" "+Arrays.toString(xy));
      }
      for(int i=0;i<p.length;i++)if(i%4!=3)require(mask.get(i)==p[i],"RGB orientation");
    }
    byte[] p=new byte[4*N*N];
    for(int y=0;y<N;y++)for(int x=0;x<N;x++){
      int color=y>128||y<121&&y>42&&x>18&&x<135?0x11151a:0x484649;
      pixel(p,x,y,color);
    }
    ByteBuffer night=Foreground.estimate(p,N);
    require(night!=null&&alpha(night,58,80)==0&&alpha(night,58,124)==255,"night crossbar");
  }
  static int rot(int x,int y,int side){
    switch(side){
      case 1:return (N-x-1)*N+y;
      case 2:return (N-y-1)*N+N-x-1;
      case 3:return x*N+N-y-1;
      default:return y*N+x;
    }
  }
  static void coveredLensAndLeafless(){
    byte[] image=new byte[4*N*N];
    for(int y=0;y<N;y++)for(int x=0;x<N;x++){
      int r=7+x/3,g=6+x/7+y/20,b=5+x/12;
      pixel(image,x,y,r<<16|g<<8|b);
    }
    require(Foreground.featurelessLowLight(image,N),"smooth covered lens");
    for(float[] up:new float[][]{{0,1},{1,0},{0,-1},{-1,0}})
      require(Foreground.estimate(image,N,up[0],up[1])==null,"smooth low-light field must not obscure fireworks");
    // Keep the actual opaque silhouette, not a similar-colour gradient area.
    require(!Foreground.featurelessLowLight(scene(0x20252e,0x0b0c0c,0x121c11,false),N),"dim real silhouette still reliable");
    for(boolean leafy:new boolean[]{false,true}){
      int sky=0x789bc0,branch=0x343025;
      for(int y=0;y<N;y++)for(int x=0;x<N;x++){
        int color=sky;
        if(x>=76&&x<=82&&y<138)color=branch;
        // Thin connected branches surround a small overhead sky pocket.
        if(x>=46&&x<=69&&y>=103&&y<=126&&(x<=47||x>=68||y<=104||y>=125))color=branch;
        if(leafy&&x>100&&x<125&&y>95&&y<130)color=0x1e5127;
        if(leafy&&x>=109&&x<=114&&y>=111&&y<=116)color=sky;
        pixel(image,x,y,color);
      }
      ByteBuffer mask=Foreground.estimate(image,N);
      require(mask!=null&&alpha(mask,79,75)==255,"trunk silhouette kept");
      require(alpha(mask,57,115)==0&&alpha(mask,28,120)==0,"open sky between leafless branches");
      require(alpha(mask,47,115)==255,"actual branch, not filled crown");
      if(leafy){
        require(alpha(mask,104,110)==255,"actual leaves obscure");
        require(alpha(mask,111,113)==0,"small actual sky hole surrounded by leaves");
      }
    }
  }
  static void gardenDarkRedGuard(){
    byte[] frame=new byte[N*N*4];
    // Approximate the reported dark reddish image with a soft circular
    // exposure patch plus sensor noise. This is synthetic, not a claim that
    // the phone's original camera-only frame was captured.
    for(int y=0;y<N;y++)for(int x=0;x<N;x++){
      float dx=(x-84)/27f,dy=(y-74)/23f;
      int noise=((x*131+y*57+x*y*17)%11)-5;
      int r=49-(int)(23*Math.exp(-(dx*dx+dy*dy)))+noise;
      int g=10+noise/2,b=13+noise/3;
      pixel(frame,x,y,r<<16|g<<8|b);
    }
    require(Foreground.gardenAmbiguousLowLight(frame,N),"smooth red field must not restore a circular occluder");
    require(!Foreground.gardenAmbiguousLowLight(scene(0x87b6eb,0x736f70,0x224133,false),N),"normal sky and actual structures unaffected");
    // Insert a sharp dark building silhouette over the same dark red sky.
    for(int y=0;y<90;y++)for(int x=13;x<67;x++)pixel(frame,x,y,0x080405);
    require(!Foreground.gardenAmbiguousLowLight(frame,N),"strong real building edge keeps foreground estimation");
    byte[] neutral=scene(0x20252e,0x0b0c0c,0x121c11,false);
    require(!Foreground.gardenAmbiguousLowLight(neutral,N),"neutral night keeps normal silhouette detection");
  }
  public static void main(String[] args){
    coveredLensAndLeafless();gardenDarkRedGuard();
    frames();stability();
    caseOf(0x06090f,0x574630,0x010203,false,"night, bright building");
    caseOf(0x7492b4,0x8b8b8b,0x34512c,true,"day gradient, grey wall, tree");
    caseOf(0x9d9d9d,0xbcbcbc,0x222222,false,"overcast, brighter neutral roof");
    caseOf(0x20252e,0x0b0c0c,0x121c11,false,"dim roof and foliage");
    require(Foreground.estimate(new byte[N*N*4],N)==null,"black frame stays unknown");
    byte[] clear=new byte[N*N*4];for(int y=0;y<N;y++)for(int x=0;x<N;x++)pixel(clear,x,y,0x789bc0);
    require(Foreground.estimate(clear,N)==null,"pure sky has no occluders");
    byte[] street=new byte[4*N*N];
    for(int y=0;y<N;y++)for(int x=0;x<N;x++){
      int sky=(60+x/3)<<16|(118+y/3)<<8|228;
      int color=y<92?0xcacaca:sky;
      if(x>28&&x<60&&y>32&&y<61)color=sky; // a sky-coloured window below roof
      if(x==90&&y>104)color=0x1b3021;
      pixel(street,x,y,color);
    }
    ByteBuffer day=Foreground.estimate(street,N);
    require(day!=null&&alpha(day,40,45)==255&&alpha(day,80,88)==255,"window and roof");
    require(alpha(day,45,140)==0&&alpha(day,128,110)==0&&alpha(day,90,126)==255,"blue gradient and thin trunk");
    for(int y=0;y<N;y++)for(int x=0;x<N;x++)pixel(street,x,y,y>60?0x256126:0x8091dc);
    ByteBuffer canopy=Foreground.estimate(street,N);
    require(canopy!=null&&alpha(canopy,20,100)==255&&alpha(canopy,20,18)==0,"canopy covers top");
    System.out.println("PASS foreground local RGB, bright and dark walls, dim sky, foliage holes, gradient, warp, unknown frame, smooth covered lens and leafless branch gaps");
  }
}
