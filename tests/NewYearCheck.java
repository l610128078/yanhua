package cn.sky.bloom;

class NewYearCheck {
  static void check(boolean pass,String why){if(!pass)throw new AssertionError(why);}
  public static void main(String[] args)throws Exception{
    for(int quality=0;quality<3;quality++)for(int orientation=0;orientation<2;orientation++){
      int[] o=GiantMixCheck.setup(30,0);
      o[40]=GroundShow.ONLY;o[32]=0;o[23]=quality;o[24]=orientation;
      Presets.apply(o,22);
      check(!GiantShow.solo(o)&&GroundShow.mode(o)==0&&Presets.newYear(o),"conflicting mode");
      RealityCheck.Track track=new RealityCheck.Track();
      float[] pose=Show.upright(.74,Show.elevation(o));
      float fx=orientation==0?1.42f:2.53f,fy=orientation==0?2.53f:1.42f;
      Show s=new Show(o,pose,track);
      int peak=0;
      for(int i=0;i<320;i++){
        int n=s.frame(i*.1f,pose,fx,fy);
        peak=Math.max(peak,n);
        if(i==5||i==15||i==25||i==50||i==80||i==140||i==220||i==280)check(n>90,"missing stars "+i);
        check(n<70000&&s.smokeCount<=4096,"particle budget");
      }
      Mix m=track.mixer;
      int hits=m.events.size();
      check(hits>85,"missing audio");
      check(Math.abs(m.events.get(0).start-Mix.RATE*AudioTiming.travel(o,420))<2,"delay");
      s.frame(32,pose,fx,fy);s.frame(32,pose,fx,fy);
      check(m.events.size()==hits+1,"single loop cue");
      check(s.frame(32.3f,Show.upright(.74+Math.PI,0),fx,fy)==0,"world lock");
      check(s.frame(32.3f,pose,fx,fy)>90,"return to view");
      System.out.println("NewYear "+quality+"/"+orientation+" peak="+peak+" audio="+hits);
    }
  }
}
