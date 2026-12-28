package cn.sky.bloom;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Synthetic virtual visual selections only; no files, album images, captions from users, or I/O. */
final class FlightArtBridgeCheck {
  private static int checks;
  private static void ok(boolean truth,String message){
    checks++;
    if(!truth)throw new AssertionError(message);
  }
  private static void eq(float a,float b,String message){
    ok(Math.abs(a-b)<1e-5f,message+" expected "+b+" got "+a);
  }

  // Existing Options.def values, expressed as a synthetic fixture instead of
  // reading the user's device or Android SharedPreferences.
  private static int[] settings(){
    return new int[]{0,1,1,0,1,1,0,0,0,0,0,2,2,4,0,4,0,0,0,0,0,
      Density.DEFAULT,ViewControl.PHONE,Quality.HIGH,AudioTiming.SYNC,Observation.GROUND,
      0,1,2,0,1,2,1,1,1,1,HorizonMask.AUTO,3,Density.DEFAULT_FACTOR,1,
      0,-1,1,1,0,0,0,0,1,2,1,1,2,4,0,1,0,0,1,0,8,0,0,1,2};
  }
  private static SparkArt shape(int count,boolean image,int seed){
    SparkArt a=new SparkArt(count,image);
    for(int i=0;i<count;i++){
      int x=i%40,y=i/40;
      a.x[i]=-.94f+1.88f*x/39;
      a.y[i]=-.6f+1.2f*y/Math.max(1,(count-1)/40);
      a.rgb[i]=image?(((i+seed)%3==0?0xd112f0:(i+seed)%3==1?0x00c2f1:0x44ff25)):0xffffff;
    }
    return a;
  }
  private static ArtCollection catalog(){
    ArtCollection c=new ArtCollection();
    c.add("fixture-text",shape(800,false,0));
    c.add("fixture-picture",shape(1600,true,1));
    c.add("fixture-secondary",shape(400,false,2));
    c.duration(0,8);c.duration(1,10);c.main(0,true);c.main(1,true);
    return c;
  }
  private static FlightArtBridge.Work bySlot(List<FlightArtBridge.Work> works,int slot){
    for(FlightArtBridge.Work w:works)if(w.slot==slot)return w;
    return null;
  }

  public static void main(String[] args)throws Exception {
    // Directed catalog and snapshot checks.
    ArtCollection c=catalog();c.set(1,false);
    int[] o=settings();int[] optionsBefore=o.clone();byte[] before=c.bytes();
    FlightArtBridge.Selection s=FlightArtBridge.capture(c,o);
    ok(Arrays.equals(before,c.bytes())&&Arrays.equals(optionsBefore,o),"capture changes neither library nor settings");
    ok(s.mixedWorks().size()==2&&bySlot(s.mixedWorks(),1)==null,"independent enabled selection");
    FlightArtBridge.Work text=s.mainText(),picture=s.mainImage();
    ok(text!=null&&text.slot==0&&text.mixed&&text.main&&text.seconds==8,"main text still part of mix");
    ok(picture!=null&&picture.slot==1&&!picture.mixed&&picture.main&&picture.seconds==10,
        "main image independent of mixing, preserves duration");
    try{s.mixedWorks().clear();throw new AssertionError("mutable selection list");}catch(UnsupportedOperationException expected){checks++;}
    SparkArt saved=picture.copyForExistingRenderer();
    SparkArt[] mix=s.copyMixDesigns();
    ok(mix.length==2&&mix[0].seconds==8&&mix[1].seconds==5,"copy only enabled mixing");
    ok(Arrays.equals(saved.bytes(),c.entries.get(1).art.bytes()),"snapshot artwork is exact existing RGB+coordinates");
    c.entries.get(1).art.rgb[0]=0;
    c.entries.get(1).art.x[0]=.1f;
    saved.rgb[0]=0x123456;
    saved.x[0]=.2f;
    SparkArt preserved=s.copyMain(true);
    ok(preserved.rgb[0]!=0&&preserved.rgb[0]!=saved.rgb[0]&&preserved.x[0]==-.94f,
        "snapshot isolated from source/export mutation");
    c.enabled=false;
    FlightArtBridge.Selection paused=FlightArtBridge.capture(c,o);
    ok(paused.mixedWorks().isEmpty()&&paused.mainText()==null&&paused.mainImage()==null&&paused.copyMixDesigns()==null,
        "global pause suppresses both roles");
    FlightArtBridge.Preview preview=FlightArtBridge.preview(c,1,o);
    ok(preview!=null&&preview.slot()==1&&preview.sourcePoints()==1600,"explicit preview remains available for paused work");
    ok(preview.sample(1600).points==1600&&preview.sample(7)==null,"preview bounded by explicit capacity");
    ok(!c.enabled&&!c.entries.get(1).enabled&&c.entries.get(1).main,"preview did not change flags");
    ok(FlightArtBridge.capture(c,o).mixedWorks().isEmpty(),"preview does not reactivate live artwork");
    ok(FlightArtBridge.preview(c,-1,o)==null&&FlightArtBridge.preview(c,24,o)==null,"invalid preview slot");
    c.enabled=true;c.set(1,true);

    // Existing giant multi-selection and one-key city intensity.
    IntensityPreset.apply(o,IntensityPreset.HOT);
    o[GiantShow.KEY]=4;o[GiantShow.MASK]=(1<<3)|(1<<5)|(1<<9);
    o[GiantShow.LAYOUT]=1;o[GiantShow.MODE]=5;o[GiantShow.SPARKS]=4;
    o[GiantShow.COLOR]=3;o[GiantShow.SIZE]=3;o[GiantShow.GAP]=11;o[GiantShow.RANGE]=12;
    optionsBefore=o.clone();before=c.bytes();
    FlightArtBridge.Selection rich=FlightArtBridge.capture(c,o);
    ok(rich.city.enabled&&rich.city.density==6&&rich.city.farLimit==3200&&rich.city.farEnabled,"preserve one-click city selection");
    eq(rich.city.effectiveFactor(Quality.HIGH),5,"high city factor");
    eq(rich.city.effectiveFactor(Quality.STANDARD),4.3f,"standard city factor");
    eq(rich.city.effectiveFactor(Quality.LOW),3.4f,"low city factor");
    eq(rich.city.requestedFactor,5,"requested city factor retained separately");
    ok(rich.giant.active&&rich.giant.mixed&&!rich.giant.solo&&rich.giant.simultaneous,"mixed giant salvo");
    ok(Arrays.equals(rich.giant.selectedKinds(),new int[]{4,6,10})&&rich.giant.sparkPercent==200&&rich.giant.sparkIndex==4,
        "exact giant selected kinds and burst density");
    ok(rich.giant.color==3&&rich.giant.size==3&&rich.giant.gapSeconds==15&&rich.giant.interval==15f
        &&rich.giant.viewDistance==GiantShow.meters(o),"giant existing settings preserved");
    int[] ids=rich.giant.selectedKinds();ids[0]=1;
    ok(rich.giant.selectedKinds()[0]==4,"giant mask detached");

    int[] target=settings();target[19]=1;target[22]=1;target[10]=1;target[45]=1;
    int[] targetBefore=target.clone();
    int[] adapted=rich.copyVisualOptions(target);
    Set<Integer> whitelist=new HashSet<>(Arrays.asList(3,Quality.KEY,Density.KEY,Density.CUSTOM_KEY,Density.FAR_KEY,
        GiantShow.KEY,GiantShow.SIZE,GiantShow.MODE,GiantShow.COLOR,GiantShow.TAIL,GiantShow.RANGE,GiantShow.GAP,
        GiantShow.MASK,GiantShow.LAYOUT,GiantShow.SPARKS));
    for(int i=0;i<target.length;i++)if(!whitelist.contains(i))ok(targetBefore[i]==adapted[i],"non-visual option untouched "+i);
    ok(Arrays.equals(targetBefore,target)&&Arrays.equals(optionsBefore,o)&&Arrays.equals(before,c.bytes()),"no preference or source mutation");
    ok(GiantShow.pool(adapted)==GiantShow.pool(o)&&GiantShow.simultaneous(adapted)&&adapted[GiantShow.SPARKS]==4,
        "existing renderer receives giant options");
    ok(Density.level(adapted)==6&&Density.cityFactor(adapted)==5f,"existing renderer receives density selection");

    // Preserve original image colors through the real existing sampling contract.
    FlightArtBridge.Work img=bySlot(rich.mixedWorks(),1);
    FlightArtBridge.Sample near=rich.sample(img,FlightArtBridge.Role.MIXED,Quality.HIGH,250,1,1600);
    FlightArtBridge.Sample far=rich.sample(img,FlightArtBridge.Role.MIXED,Quality.LOW,1800,1,1600);
    FlightArtBridge.Sample city=rich.sample(img,FlightArtBridge.Role.CITY,Quality.HIGH,1800,1,1600);
    FlightArtBridge.Sample main=rich.sample(rich.mainImage(),FlightArtBridge.Role.MAIN,Quality.LOW,250,1,1600);
    ok(near!=null&&far!=null&&city!=null&&main!=null&&near.points>far.points&&city.points==24&&main.points<=320,
        "quality, distance, main and city LOD caps");
    eq(near.originalSizeFactor,far.originalSizeFactor,"distance does not resize original shape");
    eq(near.originalSizeFactor,city.originalSizeFactor,"city does not inflate original shape");
    SparkArt raw=img.copyForExistingRenderer(),subset=far.copyForExistingRenderer();
    for(int i=0;i<far.points;i++){
      int index=far.sourceIndex(i);
      ok(index==ArtMix.sourceIndex(raw,i,far.points),"reuse stratified original point index");
      ok(subset.rgb[i]==raw.rgb[index]&&subset.x[i]==raw.x[index]&&subset.y[i]==raw.y[index],
          "sample retains exact coordinates and RGB");
      ok(far.visibleColor(i,0xaabbcc)==(raw.rgb[index]&0xffffff),"original image color retained");
    }
    ok(subset.seconds==10&&far.seconds==10,"art duration maintained through LOD");
    ok(rich.sample(img,FlightArtBridge.Role.MIXED,Quality.HIGH,250,1,7)==null,"too few points skips invalid shape");
    ok(rich.sample(img,FlightArtBridge.Role.MIXED,Quality.HIGH,Float.NaN,1,100)==null
        &&rich.sample(img,FlightArtBridge.Role.MIXED,Quality.HIGH,250,Float.POSITIVE_INFINITY,100)==null,
        "non-finite projection rejected");
    ok(rich.sample(picture,FlightArtBridge.Role.MIXED,Quality.HIGH,250,1,1600)==null,"different snapshot work rejected");
    ok(rich.sample(bySlot(rich.mixedWorks(),2),FlightArtBridge.Role.MAIN,Quality.HIGH,250,1,1600)==null,
        "non-main cannot occupy main role");
    int[] fixed=o.clone();fixed[3]=3;
    FlightArtBridge.Selection tint=FlightArtBridge.capture(c,fixed);
    FlightArtBridge.Sample mono=tint.sample(bySlot(tint.mixedWorks(),1),FlightArtBridge.Role.MIXED,Quality.HIGH,250,1,100);
    ok(mono.visibleColor(0,0)==Show.colors[2],"explicit mono tint matches existing style");
    ok(mono.copyForExistingRenderer().rgb[0]==tint.mixedWorks().get(1).copyForExistingRenderer().rgb[mono.sourceIndex(0)],
        "explicit tint does not discard original point colors");
    FlightArtBridge.Sample plain=rich.sample(bySlot(rich.mixedWorks(),0),FlightArtBridge.Role.MIXED,Quality.HIGH,250,1,100);
    ok(plain.visibleColor(0,0x112233)==0x112233,"text follows ordinary colorful palette");
    // Exercise the existing Show.Shell using only a synthetic detached artwork.
    Show demo=new Show(adapted,Show.upright(0,Show.elevation(adapted)),null);
    SparkArt render=near.copyForExistingRenderer();
    Show.Shell shell=demo.new Shell(0,0,0,0,250,1,41,render);
    ok(shell.design==render&&shell.life==10&&shell.n<=near.points,"existing artwork visual object reused");
    for(int i=0;i<shell.n;i++)
      ok((shell.sparkColor(i)&0xffffff)==(render.rgb[ArtMix.sourceIndex(render,i,shell.n)]&0xffffff),
          "existing renderer retains sampled original RGB");
    // Mutating renderer copy cannot modify the Sample.
    int keep=near.copyForExistingRenderer().rgb[0];render.rgb[0]^=0xffffff;
    ok(near.copyForExistingRenderer().rgb[0]==keep,"render copy detached");

    // Slot cursors mirror the existing two independently seeded ArtMix bags.
    FlightArtBridge.MixCursor a=rich.newCursor(123,false),b=rich.newCursor(123,false);
    int seen=0;Set<Integer> used=new HashSet<>();
    for(int block=0;block<60;block++){
      int inBlock=0;
      for(int i=0;i<5;i++){
        FlightArtBridge.Work wa=a.nextSlot(),wb=b.nextSlot();
        ok((wa==null)==(wb==null),"repeatable slot identity");
        if(wa!=null){
          ok(wa.slot==wb.slot,"repeatable work order");
          rich.sample(wa,FlightArtBridge.Role.MIXED,Quality.LOW,1200,1,60);
          used.add(wa.slot);inBlock++;seen++;
        }
      }
      ok(inBlock==1,"exactly one custom near slot in each ordinary block");
    }
    ok(seen==60&&used.size()==rich.mixedWorks().size(),"all selected artworks take turns");
    FlightArtBridge.MixCursor cityCursor=rich.newCursor(123,true);int citySlots=0;
    for(int block=0;block<20;block++){
      int n=0;for(int i=0;i<36;i++)if(cityCursor.nextSlot()!=null)n++;
      ok(n==1,"reuse existing distant mixer spacing");citySlots+=n;
    }
    ok(citySlots==20,"city selection stable");
    a.close();ok(a.nextSlot()==null,"cursor closed; no post-exit selection");
    cityCursor.close();ok(cityCursor.nextSlot()==null,"city cursor closed");
    // Reject city placement when user did not select it.
    FlightArtBridge.Selection quiet=FlightArtBridge.capture(c,settings());
    FlightArtBridge.MixCursor quietCity=quiet.newCursor(9,true);
    ok(quietCity.nextSlot()==null&&quiet.sample(bySlot(quiet.mixedWorks(),1),FlightArtBridge.Role.CITY,
        Quality.HIGH,250,1,100)==null,"city off means no injected city art");

    int[] solo=o.clone();solo[GiantShow.MODE]=0;
    FlightArtBridge.Selection exclusive=FlightArtBridge.capture(c,solo);
    ok(exclusive.giant.solo&&exclusive.giant.stopAfterOne&&!exclusive.ordinaryAllowed&&!exclusive.city.enabled
        &&exclusive.mixedWorks().isEmpty()&&exclusive.mainImage()==null,"giant solo suppresses ordinary layers");
    FlightArtBridge.FrameBudget soloBudget=exclusive.budget(Quality.HIGH,70000,60000,70000,40000);
    ok(soloBudget.art==0&&soloBudget.city==0&&soloBudget.giant==64000,"giant-only frame budget");
    int[] ground=o.clone();ground[GroundShow.MODE]=GroundShow.ONLY;
    FlightArtBridge.Selection groundOnly=FlightArtBridge.capture(c,ground);
    ok(!groundOnly.ordinaryAllowed&&groundOnly.mixedWorks().isEmpty()&&!groundOnly.city.enabled&&groundOnly.giant.active,
        "only ground pauses aerial artwork, explicit giant selection retained");
    ok(quiet.budget(Quality.HIGH,70000,10,70000,70000).total()==10,"disabled effects never receive budget");
    FlightArtBridge.FrameBudget max=rich.budget(Quality.HIGH,Integer.MAX_VALUE,Integer.MAX_VALUE,Integer.MAX_VALUE,Integer.MAX_VALUE);
    ok(max.limit==70000&&max.total()<=70000&&max.art<=Quality.trailBudget(Quality.HIGH)
        &&max.giant<=30000&&max.city<=23000&&max.art>0&&max.giant>0&&max.city>0,"combined hard cap, all layers considered");
    FlightArtBridge.FrameBudget few=rich.budget(Quality.HIGH,3,10000,30000,23000);
    ok(few.art==1&&few.giant==1&&few.city==1,"one-point floor across active layers when feasible");
    Random random=new Random(0x415254);
    for(int i=0;i<10000;i++){
      int q=random.nextInt(3),limit=random.nextInt(95001)-5000;
      int ad=random.nextInt(100001)-1000,gd=random.nextInt(100001)-1000,cd=random.nextInt(100001)-1000;
      FlightArtBridge.FrameBudget x=rich.budget(q,limit,ad,gd,cd);
      FlightArtBridge.FrameBudget y=rich.budget(q,limit,ad,gd,cd);
      ok(x.total()==x.limit-x.unused&&x.unused>=0&&x.limit>=0&&x.limit<=70000,"frame accounting");
      ok(x.art>=0&&x.art<=Math.max(0,ad)&&x.art<=Quality.trailBudget(q),"art cap");
      ok(x.giant>=0&&x.giant<=Math.max(0,gd)&&x.giant<=30000,"giant cap");
      ok(x.city>=0&&x.city<=Math.max(0,cd)&&x.city<=(q==Quality.LOW?12000:23000),"city cap");
      ok(x.art==y.art&&x.giant==y.giant&&x.city==y.city,"deterministic allocation");
      int demand=Math.min(Math.max(0,ad),Quality.trailBudget(q))
          +Math.min(Math.max(0,gd),30000)+Math.min(Math.max(0,cd),q==Quality.LOW?12000:23000);
      ok(x.total()==Math.min(x.limit,demand),"use all requested affordable points");
    }
    ok(Arrays.equals(before,c.bytes())&&Arrays.equals(optionsBefore,o),"budget, preview and renderer handoff no state writes");

    // Invalid and corrupt inputs fail closed without changing valid settings.
    ArtCollection bad=catalog();bad.entries.get(0).art.x[0]=Float.NaN;
    FlightArtBridge.Selection rejected=FlightArtBridge.capture(bad,o);
    ok(rejected.mixedWorks().isEmpty()&&rejected.mainText()==null&&rejected.mainImage()==null
        &&rejected.giant.active&&rejected.city.enabled,"malformed selected art fails closed, other effects retained");
    ok(FlightArtBridge.preview(bad,0,o)==null,"malformed preview rejected");
    ArtCollection duplicate=catalog();duplicate.entries.set(2,duplicate.entries.get(2).main(true));
    ok(FlightArtBridge.capture(duplicate,o).mixedWorks().isEmpty(),"ambiguous main role rejected");
    ArtCollection over=catalog();
    while(over.entries.size()<=ArtCollection.MAX)over.entries.add(over.entries.get(0));
    ok(FlightArtBridge.capture(over,o).mixedWorks().isEmpty()&&FlightArtBridge.preview(over,0,o)==null,"catalog hard limit");
    int[] corrupt=settings();corrupt[15]=Integer.MAX_VALUE;corrupt[3]=-8;
    corrupt[GiantShow.KEY]=1;corrupt[GiantShow.MASK]=-1;
    FlightArtBridge.Selection safe=FlightArtBridge.capture(null,corrupt);
    ok(safe.colorIndex==0&&safe.giant.mask==1,"malformed visual options bounded to legal selection");
    ok(FlightArtBridge.capture(null,null).mixedWorks().isEmpty(),"null selection safe");
    System.out.println("PASS FPV visual artwork bridge: "+checks+" assertions; catalog enable/main/preview isolation, original RGB and stratified LOD, exact giant/city selections, two independent mixers, 10000 seeded render budgets, malformed data, no settings/gallery writes");
  }
}
