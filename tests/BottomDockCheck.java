package cn.sky.bloom;
class BottomDockCheck {
  static void ok(boolean check,String message){if(!check)throw new AssertionError(message);}
  static void test(int w,int h,int l,int r,int t,int b){
    ScreenLayout.BottomDock d=new ScreenLayout.BottomDock(w,h,l,r,t,b);
    ok(d.chipWidth>=48&&d.chipHeight==48,"48dp touch target");
    ok(d.left>=l&&d.right+d.chipWidth<=w-r,"chips avoid horizontal cutouts/gesture edges");
    ok(d.chipBottom>=b&&d.shutterBottom>=b,"bottom system gesture clearance");
    ok(d.shutterLeft>=l&&d.shutterLeft+d.shutterSize<=w-r,"shutter within safe width");
    if(d.stacked){
      ok(d.left+d.chipWidth<d.right&&d.chipBottom>d.shutterBottom+d.shutterSize,"stacked row nonoverlap");
    }else{
      ok(d.left+d.chipWidth+d.shutterGap<=d.shutterLeft,"left chip cannot hit shutter");
      ok(d.right>=d.shutterLeft+d.shutterSize+d.shutterGap,"right chip cannot hit shutter");
      ok(Math.abs((d.chipBottom+24)-(d.shutterBottom+d.shutterSize/2))<=1,"flanking center alignment");
    }
    ok(d.statusBottom>=d.chipBottom+d.chipHeight&&d.statusBottom>d.shutterBottom+d.shutterSize,"status above dock");
    ok(h-d.statusBottom>t+38,"status not overlapping upper settings");
    ok(d.chipBottom+48<h/2,"both small buttons in lower half");
  }
  public static void main(String[] args){
    test(280,600,0,0,0,24);
    test(360,800,0,0,24,24);
    test(412,915,0,0,42,48);
    test(800,1280,0,0,30,24);
    test(1280,800,40,48,0,24);
    test(800,800,16,16,20,24);
    test(840,390,40,48,0,24);
    test(360,300,0,0,0,24);
    test(320,260,10,10,0,24);
    test(190,700,0,0,20,24);
    System.out.println("10 phone/tablet/landscape/fold widths, 48dp targets, lower dock separation and system safe insets passed.");
  }
}
