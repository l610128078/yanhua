package cn.sky.bloom;
class ScreenLayoutCheck {
 static void ok(boolean x,String m){if(!x)throw new AssertionError(m);}
 public static void main(String[] args){
   int[][] screens={{280,600},{360,800},{412,915},{800,1280},{1280,800},{800,800},{840,390},{360,300},{320,260}};
   for(int[] size:screens){
     int w=size[0],h=size[1]; ScreenLayout l=new ScreenLayout(w,h);
     ok(l.side>0&&l.modeTop>=l.top,"overlay bounds");
     ok(l.statusBottom>=l.bottom+l.shutter,"legal control clearance");
     ok(l.modeTop+32<h-l.statusBottom-24,"top controls don't collide with bottom status "+w+"x"+h);
     ok(ScreenLayout.settingsWidth(w)<=w&&ScreenLayout.settingsWidth(w)<=680,"settings width");
     ok(ScreenLayout.flowerColumns(w)>=2&&ScreenLayout.flowerColumns(w)<=8,"grid cols");
     for(int rotation=0;rotation<360;rotation+=90)for(boolean fill:new boolean[]{false,true})for(boolean mirror:new boolean[]{false,true}){
       Framing f=new Framing(w,h,1280,960,rotation,960,fill,mirror);
       ok(f.width<=w&&f.height<=h&&f.width>0&&f.height>0,"frame viewport");
       ok(Math.abs(f.width*f.fx-f.height*f.fy)<.01f,"spherical projection aspect");
       int[] record=ScreenLayout.recordSize(f.width,f.height);
       ok(record[0]<=1280&&record[1]<=1280&&record[0]%16==0&&record[1]%16==0,"record size alignment");
       ok(Math.abs(record[0]/(double)record[1]-f.width/(double)f.height)/(f.width/(double)f.height)<.045,"video shape");
       int[] resized=ScreenLayout.fit(h,w,f.width,f.height);
       ok(resized[0]<=h&&resized[1]<=w,"record fits resized window");
       ok(Math.abs(resized[0]/(double)resized[1]-f.width/(double)f.height)<.02,"record fit no stretch");
     }
     ViewControl vc=new ViewControl();vc.capture(Show.upright(0,0));vc.drag(w*.20f,-h*.20f,w,h,1);
     float[] m=vc.matrix();double yaw=Math.atan2(-m[2],-m[5]),pitch=Math.asin(-m[8]);
     ok(Math.abs(yaw-Math.toRadians(20))<.001&&Math.abs(pitch-Math.toRadians(20))<.001,"fractional swipe same angle on devices");
   }
   ok((ScreenLayout.overlaySurface(true)>>>24)<(ScreenLayout.overlaySurface(false)>>>24),"live chrome quieter");
   ok((ScreenLayout.shutterSurface(true)>>>24)>=230&&(ScreenLayout.shutterStroke(true)>>>24)>=210&&ScreenLayout.shutterStrokeWidth(true)>=3,"visible stop control");
   ok(ScreenLayout.overlaySurface(false)==0x990b0e19&&ScreenLayout.shutterSurface(false)==0xffffc57c&&ScreenLayout.shutterStrokeWidth(false)==4,"idle style restored");
   ok(ScreenLayout.splitPreview(840,390)&&!ScreenLayout.splitPreview(360,800),"responsive preview");
   float[] physical={1,0,0,0,1,0,0,0,1},out=new float[9];
   float[][] expected={{1,0,0,0,1,0,0,0,1},{0,-1,0,1,0,0,0,0,1},{-1,0,0,0,-1,0,0,0,1},{0,1,0,-1,0,0,0,0,1}};
   for(int r=0;r<4;r++){
     ScreenLayout.screenPose(physical,r,out);
     for(int i=0;i<9;i++)ok(out[i]==expected[r][i],"display sensor rotation");
   }
   long[] times={30000000,10000000,0};
   float[][] history={Show.upright(.10,0),Show.upright(0,0),new float[9]};
   float[] mid=ScreenLayout.poseAt(20000000,times,history,new float[9]);
   float[] target=Show.upright(.05,0);
   for(int i=0;i<9;i++)ok(Math.abs(mid[i]-target[i])<.0001f,"sensor interpolation");
   ok(ScreenLayout.poseAt(45000000,times,history,out)==history[0],"no pose extrapolation");
   ok(ScreenLayout.poseAt(12000000,new long[3],history,out)==null,"no sensors");
   System.out.println("9 phone/tablet/foldable/multiwindow sizes, camera aspect/resize, landscape rotations, controls, previews and normalized drag passed.");
 }
}
