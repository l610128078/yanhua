package cn.sky.bloom;

import java.nio.ByteBuffer;

final class GroundPlaneCheck {
  static final int N=160;
  static final float[] I={1,0,0,0,1,0,0,0,1};
  static void check(boolean value,String reason){if(!value)throw new AssertionError(reason);}
  static GroundPlane scene(int kind,int side){
    byte[] rgba=new byte[N*N*4];
    float upX=new float[]{0,1,0,-1}[side],upY=new float[]{1,0,-1,0}[side];
    float[] pose=Show.upright(0,0);pose[6]=upX;pose[7]=upY;
    for(int y=0;y<N;y++)for(int x=0;x<N;x++){
      int p=ForegroundCheck.rot(x,y,side);
      int pavement=(110+(x*11+y*7)%13)*0x010101;
      int color=y>=80?0x83b7e8:pavement;
      if(kind==1&&y<113)color=pavement; // facade crosses the horizon
      if(kind==2&&y<63)color=0x413020; // ledge over darker facade
      if(kind==3&&y<80)color=0x225231;
      if(kind==4&&y<80)color=0x040405;
      if(kind==5&&y<80&&x>=76&&x<84)color=0x302426;
      ForegroundCheck.pixel(rgba,p%N,p/N,color);
    }
    ByteBuffer mask=Foreground.estimate(rgba,N,upX,upY);
    GroundPlane map=GroundPlane.sample(rgba,mask,N,pose,3,3);
    if(map!=null)map.mark(mask);
    return map;
  }
  public static void main(String[] args)throws Exception{
    for(int side=0;side<4;side++){
      float x=new float[]{0,-.19f,0,.19f}[side],y=new float[]{-.19f,0,.19f,0}[side];
      GroundPlane road=scene(0,side);
      check(road!=null&&road.covers(x,y)&&!road.covers(-x,-y),"road and sky "+side);
      for(int k=1;k<=5;k++){
        GroundPlane blocked=scene(k,side);
        check(blocked==null||!blocked.covers(x,y),"obstacle "+k+" side "+side);
      }
    }
    GroundPlane road=scene(0,0);
    GroundPlane.View view=new GroundPlane.View(road,I,road,I);
    check(!new GroundPlane.View(road,I,new GroundPlane(40),I).allows(0,-.19f),"needs two samples");
    check(!view.allows(1.1f,-.2f),"off screen");
    int[] o=GroundCheck.options(0);o[40]=GroundShow.ONLY;o[44]=0;o[18]=1;o[34]=1;
    float[] pose=Show.upright(0,0);
    SceneReviewDemo.Track track=new SceneReviewDemo.Track();
    Show s=new Show(o,pose,track);s.liveCamera=true;
    check(s.frame(0,pose,3,3)==0&&track.mix.events.isEmpty(),"no evidence, no sound");
    s.groundView=view;
    check(s.frame(.5f,pose,3,3)>0&&s.groundPoints>0&&!track.mix.events.isEmpty(),"supported fountain");
    int events=track.mix.events.size();
    s.groundView=null;
    check(s.frame(1.4f,pose,3,3)==0&&s.smokeCount==0&&track.mix.events.size()==events,"lost support");
    System.out.println("PASS ground support, four orientations, ledges, walls, foliage, dark, occlusion, audio");
  }
}
