package cn.sky.bloom;

final class HorizonCheck {
  static void ok(boolean v,String msg){if(!v)throw new AssertionError(msg);}
  static byte[] sample(int w,int h,int kind){
    byte[] a=new byte[w*h*4];
    for(int x=0;x<w;x++)for(int y=0;y<h;y++){
      int line=h/2+6+(x/9)%3*4;
      int col=kind==0?(y>=line?0x7098bf:0x252427):kind==1?0x0d1020:0x779cc4;
      int p=(y*w+x)*4;a[p]=(byte)(col>>16);a[p+1]=(byte)(col>>8);a[p+2]=(byte)col;a[p+3]=(byte)255;
    }return a;
  }
  public static void main(String[] args){
    float[] level=Show.upright(0,0);
    HorizonMask mask=HorizonMask.analyze(sample(64,64,0),64,64,level,2,2,null);
    ok(mask.visibility(0,.95f,350,1.5f)>.99,"sky visible");
    ok(mask.visibility(0,.02f,350,1.5f)<.45,"distant silhouette masks");
    ok(mask.visibility(0,.02f,15,1.5f)==1,"near visible emitter not blindly erased");
    ok(mask.visibility(0,-.8f,600,60)==1,"roof below-horizon city remains visible");
    HorizonMask pure=HorizonMask.analyze(sample(64,64,2),64,64,level,2,2,null);
    ok(pure.visibility(0,-.5f,350,1.5f)==1,"pure sky must not invent land");
    HorizonMask dark=HorizonMask.analyze(sample(64,64,1),64,64,level,2,2,mask);
    float first=dark.visibility(0,.02f,350,1.5f);
    for(int n=0;n<6;n++)dark=HorizonMask.analyze(sample(64,64,1),64,64,level,2,2,dark);
    ok(first>mask.visibility(0,.02f,350,1.5f)&&dark.visibility(0,.02f,350,1.5f)==1,"night confidence decays");
    HorizonMask manual=HorizonMask.manual(level,2,2,.30f);
    ok(manual.visibility(0,.60f,350,1.5f)==1&&manual.visibility(0,.1f,350,1.5f)<.1,"manual line");
    ok(manual.visibility(0,.10f,20,1.5f)==0,"manual near station");
    ok(manual.visibility(0,.10f,350,300)==0,"manual from mountain");
    for(int rotation=0;rotation<4;rotation++)for(float fx:new float[]{-2,2}){
      float[] screen=new float[9];
      ScreenLayout.screenPose(level,rotation,screen);
      HorizonMask line=HorizonMask.manual(screen,fx,2,0);
      float x=screen[6]*fx*.3f,y=screen[7]*.6f;
      ok(line.visibility(x,y,20,60)==1&&line.visibility(-x,-y,20,60)==0,"manual orientation "+rotation);
    }
    float[] pitched=Show.upright(0,.18);
    HorizonMask moved=mask.project(level,2,2,pitched,2,2);
    ok(mask.visibility(0,.14f,350,1.5f)<.1 && moved.visibility(0,.14f,350,1.5f)>.99,"old mask follows tilt");
    ok(moved.visibility(0,-.25f,350,1.5f)<.1,"tilted silhouette still blocks");
    HorizonMask pan=mask.project(level,2,2,Show.upright(.18,0),2,2);
    ok(pan.visibility(.95f,.02f,350,1.5f)==1,"no stale occlusion on revealed edge");
    HorizonMask zoom=mask.project(level,2,2,level,2.2f,2.2f);
    ok(Math.abs(zoom.edge[12]-1.1f*mask.edge[12])<.03f,"zoom reprojects skyline");
    float[] roll=level.clone();
    ScreenLayout.screenPose(level,1,roll);
    float a=HorizonMask.ground(-.5f,roll,2,2),b=HorizonMask.ground(.5f,roll,2,2);
    ok(Float.isFinite(a)&&Float.isFinite(b),"landscape edge case");
    float[] tilted=Show.upright(0,.30);
    ok(HorizonMask.ground(0,tilted,2,2)<0,"pitch follows sensor");
    System.out.println("PASS local skyline contrast, occlusion, foreground, elevated view, pure sky, night decay, manual calibration and pose geometry.");
  }
}
