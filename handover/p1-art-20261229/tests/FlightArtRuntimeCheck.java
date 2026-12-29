package cn.sky.bloom;
import cn.sky.bloom.FlightArtRuntime.MainRole;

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
  private static void persistentContract(){
    for(int mask=0;mask<4;mask++){
      ArtCollection a=library();
      a.main(0,(mask&1)!=0);a.main(1,(mask&2)!=0);
      Flight f=flight(options(),a);
      FlightArtRuntime art=f.artwork;
      FlightWorld.Cue text=art.mainCue(MainRole.TEXT),image=art.mainCue(MainRole.IMAGE);
      check((text!=null)==((mask&1)!=0) && (image!=null)==((mask&2)!=0),"roles");
      check(art.mainCue(MainRole.NONE)==null && art.mainRole(null)==MainRole.NONE,"none");
      if(text!=null)check(text.startUs==12000000 && text.burstUs==14200000 && text.endUs==17200000,"text timing");
      if(image!=null)check(image.startUs==(text==null?12000000:15500000)
          && image.burstUs==(text==null?14200000:17100000) && image.endUs==image.burstUs+10000000,"image timing");
      Counter sound=new Counter();f.show.sound=sound;
      int mixed=0;
      for(long us:new long[]{11999999,12000000,15500000,17199999,17200000,17201000,
          24199999,24200000,27099999,27100000,27101000,30000000,60000000,90000000,3000000000L}){
        f.advanceTo(us,0,0,0,0);
        FlightWorld.Snapshot snapshot=f.snapshot();
        int calls=sound.calls;
        for(FlightWorld.Cue c:snapshot.activeCues){
          MainRole expected=c.equals(text)?MainRole.TEXT:c.equals(image)?MainRole.IMAGE:MainRole.NONE;
          check(art.mainRole(c)==expected,"only first event is persistent");
          if(expected==MainRole.NONE && art.design(c)!=null)mixed++;
        }
        for(MainRole role:new MainRole[]{MainRole.TEXT,MainRole.IMAGE}){
          FlightWorld.Cue c=art.mainCue(role);
          if(c==null)continue;
          check(snapshot.activeCues.contains(c)==(us>=c.startUs && us<c.endUs),"finite world interval");
          check(art.mainRole(c)==role && c==(role==MainRole.TEXT?text:image),"stable identity");
          SparkArt copy=art.design(c);
          check(copy.color==(role==MainRole.IMAGE) && copy.rgb[0]==0xabcdef,"recover design");
          copy.rgb[0]=0;
          check(art.design(c).rgb[0]==0xabcdef,"fresh copy");
          FlightWorld.Cue changed=f.scene.cue(c.slotId,c.regionId,c.seed+1,c.startUs,c.burstUs,c.endUs,c.styleHint,c.center);
          check(art.mainRole(changed)==MainRole.NONE && art.design(changed)==null,"foreign seed");
        }
        check(f.snapshot()==snapshot && sound.calls==calls,"lookup has no side effects");
      }
      check(mixed>0,"mix still active");
      f.restart();
      check(art.mainCue(MainRole.TEXT)==text && art.mainCue(MainRole.IMAGE)==image,"replay contract");
      f.advanceTo(90000000,0,0,0,0);
      for(MainRole role:new MainRole[]{MainRole.TEXT,MainRole.IMAGE}){
        FlightWorld.Cue c=art.mainCue(role);
        if(c!=null)check(art.design(c)!=null && !f.snapshot().activeCues.contains(c),"jump beyond first cycle");
      }
    }
  }
  // Isolated consumer probe. Flight's actual slot ownership is integrated separately.
  private static void heldAfterSeek(){
    Flight f=flight(options(),library());
    f.advanceTo(90000000L,0,0,0,0);
    Show s=f.show;
    Counter sound=new Counter();s.sound=sound;
    s.fx=s.fy=1;s.flightAltitude=5;
    float[] rightText={-2,-2},leftImage={2,2};
    FlightWorld.Cue text=f.artwork.mainCue(MainRole.TEXT),image=f.artwork.mainCue(MainRole.IMAGE);
    check(text.center.east+140<image.center.east,"separate world anchors");
    check(text.center.equals(flight(options(),library()).artwork.mainCue(MainRole.TEXT).center),"repeatable placement");
    for(MainRole role:new MainRole[]{MainRole.TEXT,MainRole.IMAGE}){
      FlightWorld.Cue c=f.artwork.mainCue(role);
      double bearing=Math.atan2(c.center.east,c.center.north);
      float range=(float)Math.hypot(c.center.east,c.center.north);
      s.random.setSeed(c.seed);
      Show.Shell h=s.new Shell(c.startUs/1e6f,0,(float)c.center.up-s.height+1.5f,
          bearing,range,.88f,41,f.artwork.design(c),true);
      h.worldCue=true;h.time=c.burstUs/1e6f;h.delay=(c.burstUs-c.startUs)/1e6f;
      h.up=h.mainAudio=h.secondaryAudio=true;h.mainAudioAnchor=h.time;
      for(int eye=0;eye<2;eye++){
        h.x=(float)c.center.east-eye*50;h.y=(float)c.center.north;h.z=(float)c.center.up-5;
        h.groundZ=(float)c.ground.up-5;
        h.distance=(float)Math.sqrt(h.x*h.x+h.y*h.y+h.z*h.z);
        s.m=Show.upright(Math.atan2(h.x,h.y),Math.atan2(h.z,Math.hypot(h.x,h.y)));
        s.points.clear();s.smokePoints.clear();
        h.draw(f.time);
        check(h.persistent && s.points.position()>0 && s.smokePoints.position()==0,"held geometry");
        check(sound.calls==0 && f.snapshot().elapsedUs==90000000L,"no historical audio or clock advance");
        // Common camera for both works, including each core's projected radius.
        s.m=Show.upright(0,.33);
        s.points.clear();
        h.draw(f.time);
        int cores=0;
        for(int j=0;j<s.points.position();j+=8){
          float x=s.points.get(j),radius=s.points.get(j+2);
          if(radius<=0)continue;
          cores++;
          if(role==MainRole.TEXT)rightText[eye]=Math.max(rightText[eye],x+radius);
          else leftImage[eye]=Math.min(leftImage[eye],x-radius);
        }
        check(cores>0,"visible in common view");
      }
    }
    for(int i=0;i<2;i++)check(rightText[i]<leftImage[i],"distinct projected cores");
    f.restart();
    f.advanceTo(16000000,0,0,0,0);
    check(f.snapshot().activeCues.contains(text)&&f.snapshot().activeCues.contains(image),"both replay anchors");
  }
  public static void main(String[] args){
    heldAfterSeek();
    persistentContract();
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
