package cn.sky.bloom;

import static cn.sky.bloom.FlightObserverView.*;
import java.util.Random;

final class FlightObserverViewCheck {
  private static int checks;
  private static void check(boolean ok){
    checks++;
    if(!ok)throw new AssertionError("check "+checks);
  }
  private static void close(double a,double b){check(Math.abs(a-b)<1e-9);}
  private static Pose at(double e,double n,double u){return new Pose(e,n,u,0,0,0,1);}
  private static void reject(Runnable action){
    try{action.run();throw new AssertionError("accepted invalid input");}
    catch(IllegalArgumentException expected){checks++;}
  }
  public static void main(String[] args){
    Pose origin=at(0,0,0),front=at(10,100,20);
    Style hints=new Style(0x123456,800000,true);
    Frame a=project(origin,front,Mode.FREE,1600,800,0,hints);
    check(a.visible && !a.hint && a.rgb==0x123456 && a.pose==origin);
    close(a.x,.05);close(a.y,.2);close(a.radiusPx,8);close(a.alpha,1);
    Frame b=project(origin,at(20,200,40),Mode.FREE,800,1600,400000,hints);
    close(b.x,.1);close(b.y,.1);close(b.radiusPx,4);close(b.alpha,.3);
    Pose rolled=new Pose(0,0,0,0,0,Math.PI/2,1);
    Frame roll=project(rolled,front,Mode.AUTO,800,800,800000,hints);
    check(roll.pose==rolled);close(roll.x,.2);close(roll.y,-.1);close(roll.alpha,a.alpha);
    for(Pose target:new Pose[]{at(-200,10,0),at(-100,-10,5),at(0,100,500)}){
      Frame off=project(origin,target,Mode.FREE,800,800,0,Style.DEFAULT);
      check(!off.visible && !off.hint && off.alpha==0);
      Frame edge=project(origin,target,Mode.FREE,800,800,0,hints);
      check(!edge.visible && edge.hint && edge.radiusPx==0);
      close(Math.max(Math.abs(edge.x),Math.abs(edge.y)),.9);
      check(edge.x<=0);
    }
    for(Pose target:new Pose[]{origin,at(0,4.99,0),at(0,-10,0)}){
      Frame hidden=project(origin,target,Mode.FREE,1,1,0,hints);
      check(!hidden.visible && !hidden.hint);
    }
    check(project(origin,at(0,5,0),Mode.FREE,1,1,0,hints).visible);
    Frame vertical=project(origin,at(0,0,20),Mode.CENTERED_INSET,900,400,0,hints);
    close(vertical.pose.pitch,Math.PI/2);
    Frame inset=project(origin,at(0,100,0),Mode.CENTERED_INSET,640,360,0,hints);
    Frame moved=project(inset.pose,front,Mode.FREE,640,360,1,hints);
    check(moved.pose==inset.pose && moved.x>0 && moved.y>0);
    Random r=new Random(137);
    for(int i=0;i<20000;i++){
      int w=1+r.nextInt(4096),h=1+r.nextInt(4096);
      Pose eye=new Pose(50,-40,80,.5,.2,r.nextDouble()*6-3,.5+r.nextDouble()*2);
      Pose t=at(r.nextDouble()*2000-1000,r.nextDouble()*2000-1000,r.nextDouble()*600);
      long us=Long.MAX_VALUE-i;
      Frame small=project(eye,t,Mode.CENTERED_INSET,w,h,us,hints);
      check(small.visible && small.timeUs==us && !small.hint);
      close(small.x,0);close(small.y,0);
      Frame promoted=project(small.pose,t,Mode.FREE,h,w,us,hints);
      check(promoted.visible && promoted.pose==small.pose);
      close(promoted.x,0);close(promoted.y,0);
      close(promoted.alpha,small.alpha);
      close(promoted.radiusPx,small.radiusPx);
      check(small.pose.east==eye.east && small.pose.north==eye.north && small.pose.up==eye.up);
      close(project(eye,t,Mode.CENTERED_INSET,w,h,us-hints.periodUs,hints).alpha,small.alpha);
    }
    reject(()->at(Double.NaN,0,0));
    reject(()->new Style(-1,1,false));
    reject(()->new Style(1,0,false));
    reject(()->project(origin,front,Mode.FREE,0,5,0,hints));
    reject(()->project(origin,front,Mode.FREE,1,5,-1,hints));
    System.out.println("FlightObserverViewCheck PASS "+checks);
  }
}
