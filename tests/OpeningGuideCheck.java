package cn.sky.bloom;

import java.util.Arrays;

final class OpeningGuideCheck {
  static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
  public static void main(String[] args){
    int[] o=Arrays.copyOf(ObservationCheck.opts(Observation.GROUND,Quality.STANDARD),47);
    o[40]=GroundShow.BOTH;o[45]=1;
    Show s=new Show(o,Show.upright(0,0),null);
    Opening a=new Opening(s);
    double yaw=Math.atan2(a.first.x,a.first.y);
    double target=Math.atan2(a.first.z,Math.hypot(a.first.x,a.first.y));
    float[] low=Show.upright(yaw,target-Math.toRadians(35)), on=Show.upright(yaw,target);
    float fy=2;
    check(a.guideText(.4f,low,fy,false).contains("抬起手机"),"fuse phone");
    check(a.guideText(Opening.FUSE+.1f,low,fy,false).contains("向上看"),"ascent");
    check(a.guideText(.4f,low,fy,true).contains("滑动"),"drag");
    check(a.guideText(.4f,on,fy,false).startsWith("保持"),"aligned");
    check(a.guideAlpha(a.burst-.02f,low,fy,false)<.1f,"fade before burst");
    check(a.guideText(a.burst,low,fy,false).isEmpty(),"no overlay at first flash");
    float at=a.burst+.55f;
    check(a.guideText(at,low,fy,false).contains("烟花在上方"),"post burst unseen");
    check(a.guideText(at,low,fy,true).contains("滑动"),"post burst drag");
    check(a.guideAlpha(at,low,fy,false)>.9f,"post burst fade in");
    check(a.guideText(at,on,fy,false).isEmpty()&&a.guideAlpha(at,on,fy,false)==0,"aligned hides immediately");
    check(a.guideText(at,low,.8f,false).isEmpty(),"actual wider FOV sees the burst");
    check(a.guideAlpha(a.burst+Opening.GUIDE_AFTER+.1f,low,fy,false)==0,"timeout");
    o[40]=GroundShow.ONLY;
    Opening ground=new Opening(new Show(o,on,null));
    check(ground.guideText(.4f,low,fy,false).isEmpty()&&ground.guideAlpha(.4f,low,fy,false)==0,"ground only");
    System.out.println("PASS staged opening guidance, real FOV, drag, ground-only, fade and post-burst recovery");
  }
}
