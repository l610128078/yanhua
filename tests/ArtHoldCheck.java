package cn.sky.bloom;

final class ArtHoldCheck {
  static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
  static float energy(Show s){
    float sum=0;
    for(int i=0;i<s.points.limit();i+=8)sum+=s.points.get(i+3)+s.points.get(i+4)+s.points.get(i+5);
    return sum;
  }
  public static void main(String[] args){
    require(ArtHold.brightness(3.0f,ArtHold.SHELL_LIFE,.5f)>.65f,"clear extended dwell");
    require(ArtHold.brightness(4.8f,ArtHold.SHELL_LIFE,.5f)<.12f,"soft fade");
    require(ArtHold.brightness(ArtHold.SHELL_LIFE,ArtHold.SHELL_LIFE,.5f)==0,"burnout");
    float worstRatio=1;
    for(boolean picture:new boolean[]{false,true})for(int quality=0;quality<3;quality++){
      int[] options=FlowerInfo.previewOptions(ArtMixCheck.settings(quality,2,0,0),41);
      SparkArt art=ArtMixCheck.art(picture,0);
      float[] pose=Show.upright(0,Show.elevation(options));
      Show s=new Show(options,pose,null);s.previewDesign=art;s.random.setSeed(801);
      s.frame(0,pose,1.9f,2.5f);s.next=Float.MAX_VALUE;
      require(s.shells.size()==1,"single preview");
      Show.Shell h=s.shells.get(0);
      require(h.design==art&&h.life==ArtHold.SHELL_LIFE,"custom extended only");
      require(Math.abs(h.radius-s.diameter*.5f*art.sizeFactor())<.01,"world size unchanged");
      int early=s.frame(h.time+1.2f,pose,1.9f,2.5f);float earlyEnergy=energy(s);
      int held=s.frame(h.time+3.6f,pose,1.9f,2.5f);float heldEnergy=energy(s);
      float ratio=heldEnergy/Math.max(.01f,earlyEnergy);
      worstRatio=Math.min(worstRatio,ratio);
      require(early>200&&held>200&&ratio>.45f,"actual shape still bright at 3.6s");
      s.frame(h.time+4.8f,pose,1.9f,2.5f);
      require(energy(s)<heldEnergy*.32f,"gradual fade");
      require(s.frame(h.time+5.6f,pose,1.9f,2.5f)==0,"no lingering artificial dots");
      Show stock=new Show(options,pose,null);
      Show.Shell regular=stock.new Shell(0,0,0,0,stock.dist,1,41);
      require(regular.design==null&&Math.abs(regular.life-2.67f*(.78f+.22f*stock.tail))<.01,"ordinary duration unchanged");
    }

    int[] cityOptions=ArtMixCheck.settings(1,6,4,5);
    cityOptions[Density.FAR_KEY]=1;cityOptions[Density.CUSTOM_KEY]=40;
    Show cityShow=new Show(cityOptions,Show.upright(0,Math.toRadians(20)),null);
    cityShow.designs=new SparkArt[]{ArtMixCheck.art(false,0)};
    cityShow.cityRandom.setSeed(210);cityShow.cityArtRandom.setSeed(710);
    cityShow.frame(3f,cityShow.origin,1.9f,2.5f);
    CityLayer.Burst art=null,stock=null;
    for(CityLayer.Burst b:cityShow.city.bursts){
      if(b.design==null)stock=b;
      else if(b.z>35)art=b;
    }
    require(art!=null&&stock!=null,"ordinary and custom city bursts");
    require(art.life==ArtHold.CITY_LIFE&&art.live(art.time+3.2f),"far art extended");
    require(stock.life<ArtHold.CITY_LIFE,"city stock not extended");
    cityShow.m=Show.upright(Math.atan2(art.x,art.y),Math.atan2(art.z,art.range));cityShow.fx=1.9f;cityShow.fy=2.5f;
    cityShow.points.clear();art.renderVisible(art.time+2.7f);
    require(cityShow.points.position()>0,"city artwork still rendered after original fade window");
    require(cityShow.city.lastPoints<=23000,"city budget");
    System.out.println("PASS custom readable dwell, world-space size, smooth burnout, normal unchanged, distant art; 3.6s min relative emitted energy "+worstRatio);
  }
}
