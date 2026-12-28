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
  public static void main(String[] args){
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
    System.out.println("PASS foreground local RGB, bright and dark walls, dim sky, foliage holes, gradient, warp, unknown frame");
  }
}
