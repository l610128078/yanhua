package cn.sky.bloom;
class ViewControlCheck {
 static void ok(boolean v,String m){if(!v)throw new AssertionError(m);}
 static double pitch(float[] m){return Math.asin(-m[8]);}
 static double yaw(float[] m){return Math.atan2(-m[2],-m[5]);}
 public static void main(String[] args){
  int[] option=new int[23];
  ok(ViewControl.mode(option)==ViewControl.PHONE,"legacy sensor default");
  option[22]=1;
  ok(ViewControl.mode(option)==ViewControl.DRAG,"persisted setting");
  option=java.util.Arrays.copyOf(option,47);
  IntensityPreset.apply(option,IntensityPreset.HOT);
  ok(option[22]==1,"intensity must not change view preference");
  ViewControl v=new ViewControl();
  float[] sensor=Show.upright(.5,.25);
  v.capture(sensor);float[] first=v.matrix();
  ok(Math.abs(yaw(first)-.5)<.001&&Math.abs(pitch(first)-.25)<.001,"switch captures current pose");
  v.drag(100,-100,400,800,1);
  float[] dragged=v.matrix();
  ok(yaw(dragged)>yaw(first)&&pitch(dragged)>pitch(first),"drag yaw/pitch");
  v.drag(0,-100000,400,800,1);
  ok(pitch(v.matrix())<Math.PI/2&&pitch(v.matrix())>1.55,"top clamp");
  v.drag(0,100000,400,800,1);
  ok(pitch(v.matrix())< -1.35&&pitch(v.matrix())> -Math.PI/2,"bottom clamp");
  v.reset(); ok(!v.initialized(),"return phone");
  v.capture(Show.upright(0,0));v.drag(100,0,400,800,2);
  ok(yaw(v.matrix())>0&&yaw(v.matrix())<.24,"zoom drag sensitivity");
  ViewControl.Gesture g=new ViewControl.Gesture();
  g.begin(20,20,0);ok(g.move(22,22,8)==null&&g.finish(22,22,8,130),"tap to ignite");
  g.begin(20,20,0);ok(g.move(31,20,8)!=null&&!g.finish(31,20,8,130),"drag does not ignite");
  g.begin(20,20,0);g.multiple();ok(g.move(100,20,8)==null&&!g.finish(20,20,8,120),"pinch never drag or ignite");
  g.begin(20,20,0);ok(!g.finish(20,20,8,600),"long press is not tap");
  System.out.println("View mode default/persistence, capture, drag yaw/pitch, clamp, zoom and tap/pinch/long-press separation passed.");
 }
}
