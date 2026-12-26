package cn.sky.bloom;
class FarVisibilityCheck{
 static float count(int density,int preset){
   int[] o=DensityCheck.opts(density,4,5);o[18]=0;
   if(preset>0){Presets.apply(o,preset);o[Density.KEY]=density;o[15]=5;o[13]=4;o[18]=0;}
   Show s=new Show(o,Show.upright(0,.32),null);s.random.setSeed(570);
   float total=0;
   for(int i=0;i<64;i++){
     float t=.18f*i;
     float[] pose=Show.upright(0,Math.toRadians(16));
     s.frame(t,pose,2.4f,1.9f);
     if(t<4.5)continue;
     for(Show.Shell h:s.shells){
       if(Math.hypot(h.x,h.y)<s.field*.55||t<h.time||t-h.time>h.life*.90f)continue;
       float depth=-(pose[2]*h.x+pose[5]*h.y+pose[8]*h.z);
       if(depth>0){
         float a=2.4f*(pose[0]*h.x+pose[3]*h.y+pose[6]*h.z)/depth;
         float b=1.9f*(pose[1]*h.x+pose[4]*h.y+pose[7]*h.z)/depth;
         if(Math.abs(a)<1&&Math.abs(b)<1)total++;
       }
     }
   }
   return total/39;
 }
 public static void main(String[] args){
   float n=count(2,0),m=count(5,0),p=count(5,5);
   System.out.printf("Far bursts visible in low-angle view: normal %.1f, maximum %.1f, themed maximum %.1f%n",n,m,p);
   if(!(m>n*1.4f&&p>n*.90f))throw new AssertionError("far coverage");
 }
}
