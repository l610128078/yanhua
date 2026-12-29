package cn.sky.bloom;

import java.util.Arrays;

final class FlightSharedSceneCheck {
  private static int checks;
  private static void check(boolean ok,String message) {
    checks++;
    if(!ok) throw new AssertionError(message);
  }
  private static void reject(Runnable action) {
    try { action.run(); throw new AssertionError("accepted invalid input"); }
    catch(IllegalArgumentException expected) { checks++; }
  }
  private static int[] defaults() {
    return new int[]{0,1,1,0,1,1,2,0,0,0,0,2,2,4,0,4};
  }
  private static final class Counter extends Sound {
    int calls;
    @Override void play(float t,int id,float gain,float pan,float rate) { calls++; }
  }
  private static void projections() {
    Flight a=new Flight(defaults(),1), control=new Flight(defaults(),1);
    Counter sound=new Counter(), baseline=new Counter();
    a.show.sound=sound;
    control.show.sound=baseline;
    FlightSharedScene adapter=new FlightSharedScene(a.scene,defaults(),null);
    FlightWorld.Snapshot first=a.snapshot();
    FlightSharedScene.Frame held=adapter.publish(first);
    try { held.events.clear(); throw new AssertionError("mutable events"); }
    catch(UnsupportedOperationException expected) { checks++; }
    for(int i=0;i<=900;i++) {
      long time=i*1000000L/30;
      a.advanceTo(time,0,0,0,0);
      control.advanceTo(time,0,0,0,0);
      float aspect=i%2==0 ? 16f/9 : 9f/16;
      check(a.render(aspect)==control.render(aspect),"particle count");
      FlightWorld.Snapshot s=a.snapshot();
      FlightSharedScene.Frame main=adapter.publish(s);
      check(main.world==s && main.world.elapsedUs==time && main.config==held.config,"clock");
      check(main.events.equals(control.snapshot().activeCues),"control events");
      for(int read=0;read<20;read++) {
        FlightSharedScene.Frame pip=adapter.publish(s);
        check(pip==main && pip.events==s.activeCues,"projection shares owner frame");
        for(FlightWorld.Cue cue:pip.events)
          check(a.shell(cue.id)!=null && main.events.contains(cue),"stable shell and cue");
      }
      check(a.show.totalShells==control.show.totalShells,"duplicate launch");
      check(sound.calls==baseline.calls,"duplicate audio");
      check(a.show.random.nextLong()==control.show.random.nextLong(),"random drift");
    }
    check(sound.calls>0 && a.show.totalShells>1,"non-vacuous control");
    check(held.world==first && first.elapsedUs==0 && !held.events.isEmpty(),"retained frame");
    reject(()->adapter.publish(first));
    reject(()->adapter.publish(control.snapshot()));
    reject(()->adapter.publish(null));
    FlightWorld.World world=new FlightWorld.World(a.scene);
    FlightSharedScene fresh=new FlightSharedScene(a.scene,defaults(),null);
    FlightSharedScene.Frame empty=fresh.publish(world.snapshot());
    FlightSharedScene.Frame arrived=fresh.publish(world.advanceTo(0,first.activeCues));
    check(empty.events.isEmpty() && arrived.events.equals(first.activeCues),"same-time update");
    System.out.println("901 ticks, launches="+a.show.totalShells+", sound calls="+sound.calls);
  }
  private static void config() {
    Flight f=new Flight(defaults(),1);
    for(int n=12;n<=65;n++) {
      int[] o=Arrays.copyOf(defaults(),n);
      if(n>Density.KEY)o[Density.KEY]=6;
      int[] before=o.clone();
      FlightSharedScene.Config c=new FlightSharedScene(f.scene,o,null).publish(f.snapshot()).config;
      check(Arrays.equals(o,before) && c.targetRange==Show.targetRange(o),"legacy range");
      check(c.field==Show.field(o) && c.density==Density.level(o),"legacy density");
      check(c.city.enabled==Density.cityEnabled(o) && c.city.farEnabled==Density.extended(o),"city");
      check(c.coverage==(n>13?4:0),"legacy coverage");
    }
    int[] o=Arrays.copyOf(defaults(),65);
    for(int radius=0;radius<Show.FIELD.length;radius++)
      for(int coverage=0;coverage<=4;coverage++)
        for(int distance=0;distance<Observation.RANGES.length;distance++) {
          o[15]=radius; o[13]=coverage; o[Observation.KEY]=Observation.CUSTOM;
          o[Observation.CUSTOM_RANGE]=distance;
          FlightSharedScene.Config c=new FlightSharedScene(f.scene,o,null).publish(f.snapshot()).config;
          check(c.targetRange==Show.targetRange(o) && c.field==Show.FIELD[radius],"range");
          check(c.coverage==coverage && c.fullCircle==(coverage>=3),"panorama");
        }
    ArtCollection library=new ArtCollection();
    library.enabled=true;
    for(int i=0;i<2;i++)
      library.entries.add(new ArtCollection.Entry("art"+i,new SparkArt(32,i==1),true,3+7*i,true));
    long mask=Flowers.bit(2)|Flowers.bit(48);
    Flowers.save(o,mask);
    o[GiantShow.KEY]=4; o[GiantShow.MODE]=1; o[GiantShow.MASK]=9; o[GiantShow.LAYOUT]=1;
    FlightSharedScene shared=new FlightSharedScene(f.scene,o,library);
    FlightArtBridge.MixCursor reference=FlightArtBridge.capture(library,o).newCursor(1L,false);
    FlightArtBridge.MixCursor owner=shared.selection.newCursor(1L,false);
    int seen=0;
    // Only the owner consumes logical slots. Publishing either view must not
    // alter which work the next slot receives, even across a large seek.
    for(int i=0;i<100;i++) {
      if(i==50) f.advanceTo(8100000,0,0,0,0);
      FlightSharedScene.Frame frame=shared.publish(f.snapshot());
      check(shared.publish(f.snapshot())==frame,"dual read");
      FlightArtBridge.Work actual=owner.nextSlot(), expected=reference.nextSlot();
      if(expected==null) check(actual==null,"ordinary slot");
      else {
        check(actual==frame.config.mixed.get(expected.slot),"selected work");
        seen|=1<<actual.slot;
      }
    }
    check(seen==3,"both works exercised");
    owner.close();
    reference.close();
    o[GiantShow.MODE]=0;
    check(new FlightSharedScene(f.scene,o,library).publish(f.snapshot()).config.mixed.isEmpty(),"solo");
    library.entries.get(1).art.rgb[0]=555;
    library.entries.clear();
    Arrays.fill(o,0);
    FlightSharedScene.Config c=shared.publish(f.snapshot()).config;
    check(c.flowerMask==mask && c.ordinaryEnabled && c.giant.mixed && c.giant.simultaneous,"mix");
    check(c.mixed.size()==2 && c.mainText==c.mixed.get(0) && c.mainImage==c.mixed.get(1),"roles");
    check(c.mainText.seconds==3 && c.mainImage.seconds==10,"duration");
    check(c.mainImage.copyForExistingRenderer().rgb[0]!=555,"detached art");
    try { c.mixed.clear(); throw new AssertionError("mutable artwork"); }
    catch(UnsupportedOperationException expected) { checks++; }
    o[0]=Flowers.CUSTOM;
    check(!new FlightSharedScene(f.scene,o,null).publish(f.snapshot()).config.ordinaryEnabled,"empty mask");
    o[15]=Show.FIELD.length;
    reject(()->new FlightSharedScene(f.scene,o,null));
    reject(()->new FlightSharedScene(f.scene,new int[11],null));
  }
  private static void selections() {
    Flight f=new Flight(defaults(),1);
    FlightWorld.Snapshot snapshot=f.snapshot();
    for(int mode=0;mode<4;mode++) {
      int[] o=Arrays.copyOf(defaults(),65);
      if(mode==1 || mode==2) {
        o[GiantShow.KEY]=4;
        o[GiantShow.MODE]=mode==1?1:0;
        o[GiantShow.MASK]=9;
      }
      if(mode==3)o[GroundShow.MODE]=GroundShow.ONLY;
      boolean allowed=mode<2;
      for(int id=0;id<Flowers.names.length+Flowers.group.length;id++) {
        o[0]=id;
        o[NewYear.MASK]=NewYear.ALL; // stale custom bits must not affect groups
        FlightSharedScene.Config c=new FlightSharedScene(f.scene,o,null).publish(snapshot).config;
        check(c.flower==id && c.ordinaryEnabled==allowed,"single or group");
        check(c.newYearMask==NewYear.selection(o) && c.newYearEnabled==(allowed && c.newYearMask!=0),"group selection");
      }
      for(int bits=0;bits<=NewYear.ALL;bits++) {
        for(long low:new long[]{0,Flowers.bit(2),Flowers.bit(48)|Flowers.bit(1)}) {
          NewYear.save(o,((long)bits<<48)|low);
          int[] before=o.clone();
          FlightSharedScene.Config c=new FlightSharedScene(f.scene,o,null).publish(snapshot).config;
          check(Arrays.equals(o,before),"selection input changed");
          check(c.flower==Flowers.CUSTOM && c.flowerMask==low && c.newYearMask==bits,"both masks");
          check(c.newYearEnabled==(allowed && bits!=0) && !c.fullNewYear,"selected programme");
          check(c.ordinaryEnabled==(allowed && low!=0),"ordinary bag eligibility");
          check(c.giant.solo==(mode==2) && c.giant.mixed==(mode==1),"giant mode");
        }
      }
    }
    int[] o=Arrays.copyOf(defaults(),65);
    Presets.apply(o,Presets.all.length);
    FlightSharedScene.Config c=new FlightSharedScene(f.scene,o,null).publish(snapshot).config;
    check(c.fullNewYear && c.newYearEnabled && !c.ordinaryEnabled,"full programme precedence");
    o[0]=Flowers.names.length+Flowers.group.length;
    reject(()->new FlightSharedScene(f.scene,o,null));
    o[0]=-1;
    reject(()->new FlightSharedScene(f.scene,o,null));
  }
  public static void main(String[] args) {
    selections();
    config();
    projections();
    System.out.println("FlightSharedSceneCheck PASS "+checks);
  }
}
