package cn.sky.bloom;

import java.util.HashSet;
import java.util.Set;

public final class BlueFireworksCheck {
  private static long assertions;
  private static void check(boolean b,String name) {assertions++;if(!b)throw new AssertionError(name);}
  private static boolean finite(float f){return Float.isFinite(f);}
  private static int bits(float x){return Float.floatToIntBits(x);}
  private static boolean same(BlueFireworks.Point a,BlueFireworks.Point b){
    return bits(a.right)==bits(b.right)&&bits(a.up)==bits(b.up)&&bits(a.depth)==bits(b.depth)
        &&bits(a.delay)==bits(b.delay)&&bits(a.weight)==bits(b.weight)&&a.layer==b.layer;
  }

  public static void main(String[] args) {
    if(args.length==1&&args[0].equals("--sample")){
      sample();return;
    }
    BlueFireworks.Point p=new BlueFireworks.Point(),q=new BlueFireworks.Point();
    Set<String> labels=new HashSet<>();
    int colors=0;
    for(int id=BlueFireworks.FIRST;id<=BlueFireworks.LAST;id++){
      BlueFireworks.Style style=BlueFireworks.style(id);
      check(style!=null&&style.id==id&&labels.add(style.name),"unique names");
      check(style.tailScale>0&&style.tailScale<=1.18f&&style.lifeScale>0&&style.lifeScale<=1,"bounded display factors");
      for(int n:new int[]{1,2,7,8,17,56,100,312,608,1200,4096}){
        for(long seed:new long[]{0,1,-1,Long.MIN_VALUE,Long.MAX_VALUE,87219384962L}){
          for(int i=0;i<n;i++){
            check(BlueFireworks.geometry(id,i,n,seed,p),"valid");
            check(BlueFireworks.geometry(id,i,n,seed,q)&&same(p,q),"deterministic");
            check(finite(p.right)&&finite(p.up)&&finite(p.depth),"finite");
            check(p.right*p.right+p.up*p.up+p.depth*p.depth<=1.000001f,"normalized radius");
            check(p.layer>=0&&p.layer<=7&&p.delay>=0&&p.delay<=.27f&&p.weight>0&&p.weight<=1f,"bounded layer");
            check(BlueFireworks.emphasis(p,-1)==0&&BlueFireworks.emphasis(p,Float.NaN)==0
                &&BlueFireworks.emphasis(p,1)==0&&BlueFireworks.emphasis(p,p.delay)==0,"lifecycle bounds");
            float mid=BlueFireworks.emphasis(p,.5f);
            check(mid>=0&&mid<=1,"bounded gain");
            int resolved=0xab785523;
            for(int mode:new int[]{BlueFireworks.FIXED,BlueFireworks.RANDOM,BlueFireworks.IMAGE,99}){
              check(BlueFireworks.color(id,p.layer,.37f,mode,resolved)==resolved,"explicit color preserved");
            }
            int c=BlueFireworks.color(id,p.layer,.37f,BlueFireworks.ORIGINAL,resolved);
            colors|=c;
            check((c&0xff000000)==(resolved&0xff000000),"exact high bits");
          }
        }
      }
      check(BlueFireworks.geometry(id,0,Integer.MAX_VALUE,7,p),"large count valid");
      check(BlueFireworks.geometry(id,Integer.MAX_VALUE-1,Integer.MAX_VALUE,7,p),"large index valid");
      check(BlueFireworks.geometry(id,0,608,17,p)&&BlueFireworks.geometry(id,0,608,18,q)&&!same(p,q),"event seed variation");
      Set<Integer> seen=new HashSet<>();
      for(int i=0;i<608;i++){
        BlueFireworks.geometry(id,i,608,42,p);
        seen.add(p.layer);
      }
      check(seen.size()>1,"multi-layer coverage");
      // Low-density strata cover both visible halves; the right axis never
      // collapses into a line, including the fan and star curtain.
      float left=1,right=-1,maxY=-1,minY=1;
      for(int i=0;i<56;i++){
        BlueFireworks.geometry(id,i,56,42,p);
        left=Math.min(left,p.right);right=Math.max(right,p.right);
        minY=Math.min(minY,p.up);maxY=Math.max(maxY,p.up);
      }
      check(left<-.15f&&right>.15f&&maxY-minY>.18f,"sparse silhouettes");
    }
    check(colors!=0,"colors generated");
    for(int invalid:new int[]{-1,0,1,48,49,54,100,200,209,1001,Integer.MAX_VALUE}){
      check(BlueFireworks.style(invalid)==null&&BlueFireworks.bit(invalid)==0,"legacy IDs untouched");
      check(!BlueFireworks.geometry(invalid,0,5,0,p),"legacy geometry untouched");
      check(BlueFireworks.color(invalid,0,.5f,0,0xabcdef)==0xabcdef,"legacy tint untouched");
    }
    check(!BlueFireworks.geometry(201,-1,1,0,p)&&!BlueFireworks.geometry(201,1,1,0,p)
        &&!BlueFireworks.geometry(201,0,0,0,p)&&!BlueFireworks.geometry(201,0,1,0,null),"invalid bounds");
    for(int mask=0;mask<256;mask++){
      int n=Integer.bitCount(mask);
      if(n==0){check(BlueFireworks.pick(mask,0,0)==0,"empty pool untouched");continue;}
      for(long seed:new long[]{0,1,Long.MIN_VALUE,Long.MAX_VALUE}){
        for(long cycle=-2;cycle<=2;cycle++){
          int seen=0;
          for(int j=0;j<n;j++){
            long ordinal=cycle*n+j;
            int id=BlueFireworks.pick(mask|0x70000000,seed,ordinal),bit=BlueFireworks.bit(id);
            check((mask&bit)!=0&&(seen&bit)==0,"every selected once per cycle");
            seen|=bit;
            check(id==BlueFireworks.pick(mask,seed,ordinal),"mask sanitation");
          }
          check(seen==mask,"selection complete");
        }
        check((mask&BlueFireworks.bit(BlueFireworks.pick(mask,seed,Long.MIN_VALUE)))!=0,"minimum ordinal");
        check((mask&BlueFireworks.bit(BlueFireworks.pick(mask,seed,Long.MAX_VALUE)))!=0,"maximum ordinal");
      }
    }
    for(int budget:new int[]{-1,0,1,10,56,100,608,1024,32768,Integer.MAX_VALUE}){
      for(int count:new int[]{-1,0,1,7,56,608,4096,Integer.MAX_VALUE}){
        int h=BlueFireworks.heads(count,budget);
        for(int samples:new int[]{-1,0,1,4,12,28,39,Integer.MAX_VALUE}){
          int t=BlueFireworks.trails(h,samples,budget);
          check(h>=0&&t>=0&&(long)h*(1L+t)<=Math.max(0,budget),"head/trail combined cap");
          check(h<=Math.max(0,count)&&t<=Math.max(0,samples),"no new slots");
        }
      }
    }
    float prev=0;
    int used=0;
    for(int i=0;i<BlueFireworks.cueCount();i++){
      BlueFireworks.Cue cue=BlueFireworks.cue(i);
      check(cue!=null&&BlueFireworks.isBlue(cue.id)&&cue.phase>=prev&&cue.phase<=1
          &&Math.abs(cue.lateral)<=1&&cue.relativeScale>0&&cue.relativeScale<=1,"bounded concept");
      prev=cue.phase;used|=BlueFireworks.bit(cue.id);
    }
    check(used==255&&BlueFireworks.cue(-1)==null&&BlueFireworks.cue(BlueFireworks.cueCount())==null,"all styles represented");
    System.out.println("BlueFireworksCheck PASS "+assertions+" assertions");
  }

  // Synthetic same-seed review geometry only, not actual app frames.
  private static void sample(){
    BlueFireworks.Point p=new BlueFireworks.Point();
    System.out.println("id,index,right,up,depth,delay,weight,rgb");
    for(int id=201;id<=208;id++)for(int i=0;i<608;i++){
      BlueFireworks.geometry(id,i,608,42,p);
      int rgb=BlueFireworks.color(id,p.layer,.34f,BlueFireworks.ORIGINAL,0xffffff);
      System.out.printf(java.util.Locale.ROOT,"%d,%d,%.7f,%.7f,%.7f,%.6f,%.6f,%06x%n",
          id,i,p.right,p.up,p.depth,p.delay,p.weight,rgb);
    }
  }
}
