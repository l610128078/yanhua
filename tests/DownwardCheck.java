package cn.sky.bloom;

final class DownwardCheck {
  static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
  static void projection(Show s,float[] pose,float fx,float fy,float height){
    s.m=pose;s.fx=fx;s.fy=fy;
    s.points.clear();s.smokePoints.clear();
    float y=height*.25f;
    for(int i=0;i<2;i++){
      float z=-height+i*height/6;
      s.dot(0,-y,z,1,0xffbb44,1,0);
      s.cloud(0,-y,z,2,0xffbb44,1,0);
    }
    check(s.points.position()==0 && s.smokePoints.position()==0,"inverted rear launch or smoke");
    for(int i=0;i<2;i++)s.dot(0,y,-height+i*height/6,1,0xffbb44,1,0);
    check(s.points.position()==16 && s.points.get(9)>s.points.get(1),"forward launch must rise");
  }

  public static void main(String[] args){
    Show s=new Show(ObservationCheck.opts(2,1),Show.upright(0,0),null);
    for(int deg=-80;deg>=-95;deg--){
      float[] pose=Show.upright(0,Math.toRadians(deg));
      float[] physical=pose.clone();
      float[] stable=ViewControl.phone(pose,new float[9]);
      check(java.util.Arrays.equals(physical,pose),"must preserve real camera pose");
      check(stable[7]>0 && stable[5]<0,"sensor inverted "+deg);
      check(Math.abs(stable[7]*stable[7]+stable[8]*stable[8]-1)<1e-5,"orthonormal");
      for(float fx:new float[]{-2,2})for(float fy:new float[]{1.1f,1.5f,2.1f})
        for(float h:new float[]{60,300})projection(s,stable,fx,fy,h);
      ViewControl drag=new ViewControl();drag.capture(pose);
      check(drag.matrix()[0]>.999f,"heading reversed when entering drag "+deg);
    }
    ViewControl drag=new ViewControl();drag.capture(Show.upright(0,0));
    drag.drag(0,1000,400,800,1);
    projection(s,drag.matrix(),2,1.5f,300);
    float[] previous=null;
    for(int i=0;i<=1050;i++){
      float[] raw=Show.upright(.76,Math.toRadians(-i*.1));
      float[] stable=ViewControl.phone(raw,new float[9]);
      if(i<810)check(stable==raw,"ordinary view changed");
      if(previous!=null)for(int j=0;j<9;j++)check(Math.abs(previous[j]-stable[j])<.005,"pose jump");
      previous=stable;
    }
    for(double yaw:new double[]{0,.8,-2.5,Math.PI}){
      float[] pose=Show.upright(yaw,Math.toRadians(-94));
      Show start=new Show(ObservationCheck.opts(1,1),pose,null);
      check(Math.cos(start.heading-yaw)>.999,"heading at ignition");
    }
    System.out.println("PASS phone and drag downward projection, smoke, mirror, roof, mountain and nadir heading");
  }
}
