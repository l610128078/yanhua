package cn.sky.bloom;

class FlightCheck {
  public static void main(String[] args){
    int[] opt={0,1,1,0,1,1,2,0,0,0,0,2,2,4};
    Flight f=new Flight(opt);
    f.show.random.setSeed(123);
    f.select(Flight.MANUAL);
    f.step(0,0,0,0,0);
    Show.Shell first=f.show.shells.get(0);
    for(int i=0;i<120;i++)f.step(1/60f,0,1,1,1);
    Check.check(first.y<0&&first.x<0&&first.z<0);
    for(int i=0;i<180;i++)f.step(1/60f,1,1,0,0);
    Check.check(f.yaw>2&&f.altitude<=430&&f.forward<.01);
    for(int mode=1;mode<=4;mode++){
      f.select(mode);
      int visible=0;float low=500,high=0;
      for(int i=0;i<900;i++){
        f.step(1/30f,0,0,0,0);
        low=Math.min(low,f.altitude);high=Math.max(high,f.altitude);
        Check.check(f.show.shells.size()<18&&f.altitude>=20&&f.altitude<=430);
        if(i%10!=0)continue;
        int n=f.render(i%20==0?.56f:1.78f);
        if(n>10)visible++;
        Check.check(n<=70000);
        while(f.show.points.hasRemaining())Check.check(Float.isFinite(f.show.points.get()));
      }
      Check.check(visible>=85);
      if(mode==Flight.BAY)Check.check(low<40&&high>330);
    }
    System.out.println("Flight controls, routes and particle projection passed");
  }
}
