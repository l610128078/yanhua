package cn.sky.bloom;
import java.util.*;
class RealismCheck{
 static void ok(boolean b,String message){if(!b)throw new AssertionError(message);}
 public static void main(String[] args){
  float[] a=new float[3],b=new float[3];
  for(int type=29;type<=31;type++){
   Realism.curl(type,0,.3f,0,a);ok(Math.abs(a[0])+Math.abs(a[1])+Math.abs(a[2])<1e-6,"starts at burst");
   for(int n=0;n<120;n++){
    float time=n*.025f;
    Realism.curl(type,0,.3f,time,a);Realism.curl(type,1,.56f,time,b);
    for(float v:a)ok(Float.isFinite(v)&&Math.abs(v)<.11f,"bounded local motion");
    if(n==30)ok(Math.abs(a[0]-b[0])+Math.abs(a[1]-b[1])>.005,"independent curl");
   }
   int[] o={type,0,1,0,1,1,2,0,0,0,0,2,2,0,0,0,0,0,1,0,0};
   Show s=new Show(o,Check.rotation(0),new Sound());s.random.setSeed(84+type);
   s.frame(0,Check.rotation(0),2.4f,2.4f);
   Show.Shell h=s.shells.get(0);
   int positive=0,negative=0;
   for(int j=0;j<h.n;j++){float depth=h.star[j*5+2];if(depth>0)positive++;if(depth<0)negative++;}
   ok(positive>h.n/5&&negative>h.n/5,"3D spread, not planar spokes");
   int peak=0;
   for(int f=0;f<80;f++){
    int n=s.frame(h.time+f*.045f,Check.rotation(0),2.4f,2.4f);
    peak=Math.max(n,peak);ok(n<70000,"particle budget");
    for(int j=0;j<n*8;j++)ok(Float.isFinite(s.points.get(j)),"finite");
   }
   ok(peak>100,"visible");
  }
  Random r=new Random(37);
  for(int i=0;i<10000;i++){int id=Flowers.choose(0,r,1);ok(id!=37&&id!=40&&id!=32,"fantasy excluded from random");}
  ok(Flowers.choose(40,r,1)==40,"explicit creative type retained");
  ok(Realism.brightness(.1f,.4f,.4f)>Realism.brightness(.9f,.4f,.4f),"smooth burnout");
  int c=Realism.tailColor(0x3388ff,1);ok((c>>16&255)>0x33&&(c&255)<0xff,"cooling ember");
  System.out.println("Independent spinning stars, 3D distribution, natural random mix, burnout passed.");
 }
}
