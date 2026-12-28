package cn.sky.bloom;
import java.util.*;
final class SubjectCheck {
  static final int W=192,H=192;
  static void require(boolean b,String m){if(!b)throw new AssertionError(m);}
  static int rgb(int r,int g,int b){return 0xff000000|r<<16|g<<8|b;}
  static void check(int[] pixels,boolean[] expected,String label,double minIoU){
    Subject subject=new Subject(pixels,W,H);boolean[] mask=subject.foregroundMask();int both=0,union=0,found=0,actual=0;
    for(int i=0;i<mask.length;i++){if(mask[i]&&expected[i])both++;if(mask[i]||expected[i])union++;if(mask[i])found++;if(expected[i])actual++;}
    double iou=(double)both/union;require(iou>=minIoU,label+" mask IoU "+iou+" found "+found+" actual "+actual);
    SparkArt art=subject.simplify();require(art.rgb.length>=80&&art.rgb.length<=SparkArt.LIMIT,label+" bounded points");
    System.out.printf(Locale.ROOT,"%s mask IoU %.3f points %d%n",label,iou,art.rgb.length);
  }
  public static void main(String[] args){
    int[] p=new int[W*H];boolean[] mask=new boolean[p.length];
    // Transparent multicolored ring and disconnected small detail; inner hole stays empty.
    for(int y=0;y<H;y++)for(int x=0;x<W;x++){int i=y*W+x;double d=Math.hypot(x-94,y-96);boolean selected=d<65&&d>42||x>=90&&x<=104&&y>=82&&y<=93;mask[i]=selected;if(selected)p[i]=x<94?0xffff4466:0xff33aaff;}
    check(p,mask,"transparent ring and detail",.995);
    // Gradient background instead of one flat border color plus a strongly colored symbol.
    for(int y=0;y<H;y++)for(int x=0;x<W;x++){int i=y*W+x;boolean selected=Math.abs(x-96)<55&&Math.abs(y-96)<12||Math.abs(x-96)<10&&Math.abs(y-96)<62;mask[i]=selected;p[i]=selected?0xffd62233:rgb(48+y/2,65+y/2,100+y/2);}
    check(p,mask,"gradient backdrop and thin cross",.95);
    // Background palette repeats in large textured bands, disconnected distractors at the edges.
    for(int y=0;y<H;y++)for(int x=0;x<W;x++){int i=y*W+x;boolean selected=(x-96)*(x-96)+(y-96)*(y-96)<53*53;mask[i]=selected;int v=(x/12+y/12)%3;p[i]=selected?(x<96?0xffee3b23:0xffd52d66):(v==0?0xff224b72:v==1?0xff387c89:0xff33455c);}
    p[13*W+10]=0xffee3b23;check(p,mask,"multi-color background with fleck",.96);
    // Explicit background-colored hole in a flat symbol and isolated speckles.
    Arrays.fill(p,0xffefefef);Arrays.fill(mask,false);
    for(int y=46;y<146;y++)for(int x=43;x<149;x++){int i=y*W+x;if(x>68&&x<124&&y>68&&y<124)continue;p[i]=0xff113c91;mask[i]=true;}
    p[4*W+10]=0xff113c91;check(p,mask,"opaque ring, hole and speck",.97);
    Arrays.fill(p,0xff999999);try{new Subject(p,W,H).simplify();throw new AssertionError("uniform photo invented a subject");}catch(IllegalArgumentException expected){}
    System.out.println("PASS smart extraction of alpha, gradient, clutter, thin silhouette, holes, background speck and empty confidence");
  }
}
