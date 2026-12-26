package cn.sky.bloom;
class DensityCheck{
 static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 static int[] opts(int d,int coverage,int field){return new int[]{2,2,1,1,2,2,0,0,0,0,0,2,2,coverage,0,field,0,0,1,0,0,d};}
 static Show scene(int d,int c,int r){
  int[] o=opts(d,c,r);Show s=new Show(o,Show.upright(0,Show.elevation(o)),null);s.random.setSeed(33);
  s.frame(0,Show.upright(0,Show.elevation(o)),2.4f,2f);return s;
 }
 public static void main(String[] args){
  for(int c:new int[]{0,1,2,3,4})for(int r:new int[]{0,1,5}){
   int prev=0;
   for(int d=0;d<=5;d++){
    Show s=scene(d,c,r);int n=s.shells.size();
    ok(n>=prev,"nondecreasing waves "+c+"/"+r+"/"+d+" "+prev+" -> "+n);prev=n;
    if(d==0)ok(n<=2,"sparse");if(d==5)ok(n>=15,"full field");
    if(s.field>0)for(Show.Shell h:s.shells)ok(Math.hypot(h.x,h.y)<=s.field+.05,"radius");
   }
  }
  Show normal=scene(2,4,5), high=scene(5,4,5);
  int normalFar=0,highFar=0,highLarge=0;
  for(Show.Shell h:normal.shells)if(Math.hypot(h.x,h.y)>normal.field*.55)normalFar++;
  for(Show.Shell h:high.shells)if(Math.hypot(h.x,h.y)>high.field*.55){highFar++;if(h.scale>.57f&&h.z>230)highLarge++;}
  ok(highFar>normalFar*2,"far clusters at least twice normal");
  ok(highLarge>25,"higher and visible far clusters");
  System.out.println("Far shells: standard "+normalFar+", maximum "+highFar+", high/fuller "+highLarge);
  int peak=0,maxShells=0;
  for(int i=0;i<100;i++){
    float t=i*.15f;int n=high.frame(t,Show.upright(0,Math.toRadians(45+24*Math.sin(t))),2.4f,2);
    ok(n<=70000&&high.smokeCount<=4096,"bounded render");
    peak=Math.max(n,peak);maxShells=Math.max(maxShells,high.shells.size());
  }
  ok(peak>1000,"high density visible");
  Show launch=scene(0,0,0);Show.Shell h=launch.shells.get(0);launch.next=Float.MAX_VALUE;
  float[] pose=Show.upright(0,Show.elevation(launch.opt));
  launch.frame(h.time-.4f,pose,2.4f,2);
  ok(launch.smokeCount==0,"no residual smoke until burst");
  int points=launch.frame(h.time-.015f,pose,2.4f,2);
  ok(launch.smokeCount==0,"no pre-burst smoke");
  for(int j=0;j<points*8;j+=8){
    float x=launch.points.get(j),y=launch.points.get(j+1);
    float brightness=launch.points.get(j+3)+launch.points.get(j+4)+launch.points.get(j+5);
    if(x*x+y*y<.01f)ok(brightness<.35f,"no white anchor");
  }
  launch.frame(h.time+.2f,pose,2.4f,2);
  ok(launch.smokeCount>0,"residual smoke begins after burst");
  System.out.println("Six density levels, radius, budget, launch-only tracer, no pre-burst smoke passed. Peak="+peak+" shells="+maxShells);
 }
}
