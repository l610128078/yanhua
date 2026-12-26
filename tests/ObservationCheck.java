package cn.sky.bloom;

import java.util.Arrays;
final class ObservationCheck {
  static void ok(boolean v,String msg){if(!v)throw new AssertionError(msg);}
  static int[] opts(int mode,int quality){
    int[] a=Arrays.copyOf(AudioSyncCheck.options(1,0,1,0),39);
    a[Observation.KEY]=mode;
    a[Observation.ROOF_HEIGHT]=1;a[Observation.MOUNTAIN_HEIGHT]=2;a[Observation.CUSTOM_HEIGHT]=6;a[Observation.CUSTOM_RANGE]=3;
    a[GroundEffects.ENABLE]=1;a[GroundEffects.DENSITY]=1;a[GroundEffects.SMOKE]=1;a[GroundEffects.LIGHT]=1;
    a[Quality.KEY]=quality;a[Presets.SMOKE]=2;a[Density.CUSTOM_KEY]=25;
    return a;
  }
  public static void main(String[] args){
    ok(Observation.eye(new int[24])==1.5f,"old ground");
    float[] comparison=null;
    for(int mode=0;mode<5;mode++){
      int[] o=opts(mode,Quality.STANDARD);float eye=Observation.eye(o),pitch=(float)Show.elevation(o);
      float[] pose=Show.upright(0,pitch);
      Show s=new Show(o,pose,null);s.random.setSeed(67);s.next=Float.MAX_VALUE;
      Show.Shell h=s.new Shell(.2f,0,0,0,300,1,1);s.shells.add(h);
      ok(Math.abs(h.launchZ(-h.delay)-h.groundZ)<.001,"ground origin");
      ok(Math.abs(h.launchZ(0)-h.z)<.001,"burst height");
      ok(Math.abs(h.launchX(0)-h.x)<.001&&Math.abs(h.launchY(0)-h.y)<.001,"continuous horizontal endpoint");
      float before=h.groundZ;
      for(int i=0;i<=100;i++){float t=-h.delay+h.delay*i/100f,z=h.launchZ(t);ok(Float.isFinite(z)&&z>=before-.001f,"continuous rising trajectory");before=z;}
      ok(Math.abs(h.distance-Math.sqrt(h.x*h.x+h.y*h.y+h.z*h.z))<.001,"audio and scene same vector");
      if(mode==0)comparison=new float[]{h.x,h.y,h.z};
      if(mode==1){ok(h.x==comparison[0]&&h.y==comparison[1],"roof changes height, not station");ok(Math.abs(h.z-comparison[2]+58.5f)<.001f,"roof relative height");}
      if(mode==2){
        Show.Shell low=s.new Shell(0,0,-170,0,450,1,1);ok(low.z<0,"mountain low burst legitimately below eye");
        ok(h.groundZ<0,"mountain floor below observer");
      }
      if(mode==3){
        for(int j=0;j<12;j++){Show.Shell river=s.new Shell(0,0,0,j*Math.PI/6,2,1,1);
          ok(river.y>150&&river.launchY(-river.delay)>145,"river launches on opposite virtual bank");}
      }
      if(mode==4){ok(Show.mainRange(o)==450,"custom distance");ok(eye==300,"custom height");}
      float x=h.x,y=h.y,z=h.z;
      int max=0;for(int f=0;f<60;f++){
        float yaw=f==59?0:f*6.283185f/59f;
        int n=s.frame(f*.10f,Show.upright(yaw,(float)Math.sin(f*.10f)*.4),2,1.5f);
        max=Math.max(max,n);ok(n<=70000&&s.smokeCount<=4096,"bounded frame");
      }
      ok(s.near!=null&&s.near.fired>0,"ground stations emit");
      ok(h.x==x&&h.y==y&&h.z==z,"rotating returns unchanged world station");
      System.out.printf("%s eye=%.1fm center=(%.1f,%.1f,%.1f) launchZ=%.1f peak=%d nearFires=%d%n",
          Observation.names[mode],eye,h.x,h.y,h.z,h.groundZ,max,s.near.fired);
    }
    System.out.println("PASS observer world coordinates, continuous launch, opposite bank, below-eye burst, independent settings and rotating view.");
  }
}
