package cn.sky.bloom;

import java.util.Arrays;

final class FlightArtRuntimeCheck {
  static int checks;
  static void check(boolean ok,String msg){
    checks++;
    if(!ok)throw new AssertionError(msg);
  }
  static class Counter extends Sound {
    int calls;
    @Override void play(float t,int id,float gain,float pan,float rate){calls++;}
  }
  static int[] options(){
    int[] o=Arrays.copyOf(new int[]{0,1,1,0,1,1,2,0,0,0,0,2,2,4,0,4},65);
    o[Quality.KEY]=Quality.STANDARD;
    return o;
  }
  static ArtCollection library(){
    ArtCollection a=new ArtCollection();
    a.enabled=true;
    for(int i=0;i<2;i++){
      SparkArt art=new SparkArt(64,i==1);
      for(int j=0;j<64;j++){
        art.x[j]=(j%8-4)*.1f;art.y[j]=(j/8-4)*.1f;art.rgb[j]=0xabcdef;
      }
      a.entries.add(new ArtCollection.Entry("test"+i,art,true,3+7*i,true));
    }
    return a;
  }
  static Flight flight(int[] o,ArtCollection a){
    FlightArtBridge.Selection s=FlightArtBridge.capture(a,o);
    return new Flight(s.copyVisualOptions(o),42,s);
  }
  static long render(Flight f,float aspect){
    int n=f.render(aspect);
    check(n<=70000 && n*8==f.show.points.limit(),"buffer");
    long hash=n;
    for(int i=0;i<n*8;i++){
      float x=f.show.points.get(i);
      if(!Float.isFinite(x))throw new AssertionError("nonfinite");
      hash=31*hash+Float.floatToIntBits(x);
    }
    return hash;
  }
  static void works(){
    int[] o=options(),saved=o.clone();
    ArtCollection a=library();
    Flight f=flight(o,a),jump=flight(o,a);
    a.entries.get(1).art.rgb[0]=0;
    a.entries.clear();
    int seen=0;
    for(int i=0;i<=660;i++){
      long us=i*100000L;
      f.advanceTo(us,0,0,0,0);
      if(i%17==0){
        jump.advanceTo(us,0,0,0,0);
        check(jump.snapshot().activeCues.equals(f.snapshot().activeCues),"seek");
        check(render(f,.5625f)==render(jump,.5625f),"seek pixels");
      }
      check(f.show.shells.size()==f.snapshot().activeCues.size(),"one shell");
      for(FlightWorld.Cue c:f.snapshot().activeCues){
        Show.Shell h=f.shell(c.id);
        check(h!=null && Math.abs(h.x+f.east-c.center.east)<.001,"world anchor");
        if(h.design!=null){
          check(h.design.rgb[0]==0xabcdef,"detached rgb");
          check(c.endUs-c.burstUs==h.design.seconds*1000000L,"duration");
          if(c.styleHint!=FlightTimeline.HERO)seen|=4;
          if(c.startUs==12000000L && !h.design.color)seen|=1;
          if(c.startUs==15500000L && h.design.color)seen|=2;
        }
      }
    }
    check(seen==7 && Arrays.equals(o,saved),"text image and mix");
  }
  static void layers(){
    int[] o=options();
    o[GiantShow.KEY]=4;o[GiantShow.MASK]=9;o[GiantShow.LAYOUT]=1;
    o[Density.KEY]=6;o[Density.FAR_KEY]=1;
    Flight solo=flight(o,library());
    Counter audio=new Counter();solo.show.sound=audio;
    solo.advanceTo(0,0,0,0,0);render(solo,1);
    check(solo.show.city==null && solo.show.shells.isEmpty() && solo.show.giants.size()==2,"solo");
    check(audio.calls==2,"single launch per giant");
    render(solo,1);check(audio.calls==2,"no duplicate launch");
    solo.advanceTo(2900000,0,0,0,0);render(solo,1);
    check(audio.calls==4,"single report");
    solo.advanceTo(30000000,0,0,0,0);render(solo,1);
    check(solo.show.giants.isEmpty(),"one shot");
    o[GiantShow.MODE]=1;
    Flight f=flight(o,library());
    f.show.sound=audio;
    long[] hashes=new long[91];
    for(int pass=0;pass<2;pass++){
      if(pass==1)f.restart();
      int city=0,giant=0;
      for(int i=0;i<=90;i++){
        long us=i*100000L;
        f.advanceTo(us,0,0,0,0);
        float aspect=i%2==0?.5625f:16f/9;
        long hash=render(f,aspect);
        int calls=audio.calls;
        long fired=f.show.city.fired;
        check(hash==render(f,aspect),"repeat draw");
        check(audio.calls==calls && fired==f.show.city.fired,"repeat side effects");
        check(f.timeUs()==us && f.show.shells.size()==f.snapshot().activeCues.size(),"clock");
        if(pass==0)hashes[i]=hash;else check(hashes[i]==hash,"replay");
        city+=f.show.city.lastPoints;
        if(i<35)check(f.show.giants.isEmpty(),"early giant");
        else giant+=f.show.giants.size();
      }
      check(city>0 && giant>0,"rendered mixed layers");
    }
    o[GiantShow.KEY]=0;o[GroundShow.MODE]=GroundShow.ONLY;
    Flight only=flight(o,library());
    check(only.show.city==null && only.show.shells.isEmpty(),"ground-only suppression");
  }
  public static void main(String[] args){
    int[] saved=options();
    saved[Density.KEY]=6;
    FlightArtBridge.Selection city=FlightArtBridge.capture(null,saved);
    int[] virtual=city.copyVisualOptions(options());
    virtual[15]=0;
    Flight local=new Flight(virtual,42,city);
    check(local.show.city.bound==CityLayer.DEFAULT_RANGE && virtual[15]==0,"local city fallback");
    Flight plain=new Flight(options(),42),empty=flight(options(),null);
    for(int i=0;i<=30;i++){
      long us=i*1000000L;
      plain.advanceTo(us,0,0,0,0);empty.advanceTo(us,0,0,0,0);
      check(plain.snapshot().activeCues.equals(empty.snapshot().activeCues),"no-art cues");
      check(render(plain,1)==render(empty,1),"no-art particles");
    }
    works();layers();
    System.out.println("FlightArtRuntimeCheck PASS "+checks);
  }
}
