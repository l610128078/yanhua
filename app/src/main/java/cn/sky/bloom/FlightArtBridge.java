package cn.sky.bloom;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Read-only handoff of existing visual artwork and show selections to the
 * virtual FPV scenic renderer. It takes an already local ArtCollection; it
 * neither reads a photo/URI/file nor stores labels, filenames, credentials,
 * or any persistent settings. No Android/hardware/network dependencies.
 *
 * A Selection belongs to one virtual scene generation. The world/timeline
 * owns event IDs, placement, timing, audio and object lifetimes. Capture at
 * scene entry (or explicit scene restart), then attach the immutable work
 * identity to an existing scheduled virtual event. Do not re-anchor a work
 * to the moving eye, or reroll it on LOD/visibility changes. Discard selection
 * and close cursors on scene exit. No static cache.
 *
 * Integrate either the existing Show art mixers with copyMixDesigns() or the
 * explicit MixCursor into world event slots, not both. The cursor consumes a
 * logical scheduled slot exactly once, independently of render frame rate,
 * distance, quality and budget. Main roles are independent of mix selection;
 * their one-shot schedule belongs to the existing world/timeline. The render
 * budget below is only admission for visible geometry, never schedule/audio.
 */
final class FlightArtBridge {
  static final int MAX_RENDER_POINTS=70000; // Existing Show point-buffer cap.
  private static final int OPTION_COUNT=GiantShow.SPARKS+1;
  private static final int MIN_ART_POINTS=8;
  private static final long NEAR_SEED=0x4d69784c6f63616cL;
  private static final long CITY_SEED=0x43697479536c6f74L;

  enum Role { MIXED, MAIN, CITY }

  /** Identity is the original catalog slot in this immutable scene snapshot only. */
  static final class Work {
    final int slot, seconds, sourcePoints;
    final boolean image, mixed, main;
    final float sizeFactor;
    private final SparkArt art;

    private Work(int slot,SparkArt art,boolean mixed,boolean main) {
      this.slot=slot;this.art=art;this.mixed=mixed;this.main=main;
      this.image=art.color;this.seconds=art.seconds;this.sourcePoints=art.rgb.length;
      this.sizeFactor=art.sizeFactor();
    }

    /** Never give the caller the private snapshot's mutable point arrays. */
    SparkArt copyForExistingRenderer(){return copyArt(art,seconds);}
  }

  /** Bounded detached subset; retains normalized source coordinates and raw RGB. */
  static final class Sample {
    final int points, seconds, sourcePoints;
    final boolean image;
    final float originalSizeFactor;
    private final SparkArt subset;
    private final int[] source;
    private final int colorIndex;

    private Sample(Work work,int count,int colorIndex) {
      points=count;seconds=work.seconds;sourcePoints=work.sourcePoints;
      image=work.image;originalSizeFactor=work.sizeFactor;
      this.colorIndex=colorIndex;
      SparkArt a=new SparkArt(count,image);
      source=new int[count];
      for(int i=0;i<count;i++) {
        int from=ArtMix.sourceIndex(work.art,i,count);
        source[i]=from;a.x[i]=work.art.x[from];a.y[i]=work.art.y[from];a.rgb[i]=work.art.rgb[from];
      }
      subset=a.withDuration(seconds);
    }
    int sourceIndex(int i){return source[i];}
    SparkArt copyForExistingRenderer(){return copyArt(subset,seconds);}
    // Match existing Show/CityLayer color contract: image's original RGB in
    // colorful mode; an explicitly chosen mono tint applies to all artworks.
    int visibleColor(int i,int colorfulFallback){
      if(i<0||i>=points)throw new IndexOutOfBoundsException();
      if(colorIndex!=0)return Show.colors[colorIndex-1];
      return (image?subset.rgb[i]:colorfulFallback)&0xffffff;
    }
  }

  /** Explicit user preview is independent of live enable/main flags. */
  static final class Preview {
    private final Work work;
    private final int colorIndex;
    private Preview(Work work,int colorIndex){this.work=work;this.colorIndex=colorIndex;}
    int slot(){return work.slot;}
    int sourcePoints(){return work.sourcePoints;}
    Sample sample(int availableHeads){
      return subset(work,Math.min(work.sourcePoints,Math.max(0,availableHeads)),colorIndex);
    }
  }

  /** The user's existing giant selection, not a scheduler or geometry model. */
  static final class GiantSelection {
    final int kind, mask, mode, size, color, tail, rangeStep, gapStep, sparkIndex, sparkPercent;
    final int viewDistance, gapSeconds;
    final boolean active, solo, mixed, simultaneous, stopAfterOne;
    final float interval;
    private final int layout;

    private GiantSelection(int[] o){
      kind=GiantShow.kind(o);mask=GiantShow.pool(o);mode=GiantShow.mode(o);
      active=GiantShow.active(o);solo=GiantShow.solo(o);mixed=GiantShow.mixed(o);
      simultaneous=GiantShow.simultaneous(o);stopAfterOne=GiantShow.stopAfterOne(o);
      size=GiantShow.size(o);color=Observation.value(o,GiantShow.COLOR,0,GiantShow.colors.length);
      tail=Observation.value(o,GiantShow.TAIL,1,GiantShow.tails.length);
      rangeStep=Observation.value(o,GiantShow.RANGE,0,114);
      gapStep=Observation.value(o,GiantShow.GAP,8,117);
      sparkIndex=Observation.value(o,GiantShow.SPARKS,2,GiantShow.densities.length);
      sparkPercent=GiantShow.percent[sparkIndex];layout=Observation.value(o,GiantShow.LAYOUT,0,2);
      interval=GiantShow.interval(o);viewDistance=GiantShow.meters(o);gapSeconds=GiantShow.gap(o);
    }
    int[] selectedKinds(){
      int[] ids=new int[Integer.bitCount(mask)];
      int bits=mask,at=0;
      while(bits!=0){ids[at++]=Integer.numberOfTrailingZeros(bits)+1;bits&=bits-1;}
      return ids;
    }
    private void putVisualOptions(int[] o){
      o[GiantShow.KEY]=kind;o[GiantShow.SIZE]=size;o[GiantShow.MODE]=mode;o[GiantShow.COLOR]=color;
      o[GiantShow.TAIL]=tail;o[GiantShow.RANGE]=rangeStep;o[GiantShow.GAP]=gapStep;o[GiantShow.MASK]=mask;
      o[GiantShow.LAYOUT]=layout;o[GiantShow.SPARKS]=sparkIndex;
    }
  }

  /** Existing city selection and quality-clamped visual density. */
  static final class CitySelection {
    final int density, customFactorIndex, farLimit, requestedQuality;
    final boolean farEnabled, enabled;
    final float requestedFactor;
    private final float[] factors=new float[3];

    private CitySelection(int[] o,boolean ordinaryAllowed,int quality){
      requestedQuality=quality;density=Density.level(o);
      customFactorIndex=o.length<=Density.CUSTOM_KEY?0:Observation.value(o,Density.CUSTOM_KEY,Density.DEFAULT_FACTOR,41);
      farEnabled=Density.extended(o);farLimit=Density.farLimit(o);
      enabled=ordinaryAllowed&&Density.cityEnabled(o);
      requestedFactor=o.length<=Density.CUSTOM_KEY?1:density==5?1.5f:1+customFactorIndex*.1f;
      for(int q=Quality.LOW;q<=Quality.HIGH;q++){
        int[] source=o.clone();
        if(source.length>Quality.KEY)source[Quality.KEY]=q;
        factors[q]=Density.cityFactor(source);
      }
    }
    float effectiveFactor(int effectiveQuality){
      return factors[qualityAtMost(requestedQuality,effectiveQuality)];
    }
    private void putVisualOptions(int[] o){
      o[Density.KEY]=density;o[Density.CUSTOM_KEY]=customFactorIndex;o[Density.FAR_KEY]=farEnabled?1:0;
    }
  }

  /** Deterministic slot cursor. The existing ArtMix supplies fair shuffled order. */
  static final class MixCursor {
    private SparkArt[] source;
    private Work[] works;
    private ArtMix mix;
    private boolean closed;

    private MixCursor(List<Work> candidates,long sceneSeed,boolean city) {
      works=candidates.toArray(new Work[0]);source=new SparkArt[works.length];
      for(int i=0;i<works.length;i++)source[i]=works[i].art;
      mix=new ArtMix(new Random(sceneSeed^(city?CITY_SEED:NEAR_SEED)),city?36:5);
    }
    Work nextSlot(){
      if(closed)return null;
      SparkArt a=mix.next(source);
      if(a==null)return null;
      for(int i=0;i<source.length;i++)if(source[i]==a)return works[i];
      throw new IllegalStateException("Unknown visual work");
    }
    void close(){closed=true;source=null;works=null;mix=null;}
  }

  /** Upper bounds on actual emitted render-buffer points, not spark counts. */
  static final class FrameBudget {
    final int limit, art, giant, city, unused;
    private FrameBudget(int limit,int art,int giant,int city){
      this.limit=limit;this.art=art;this.giant=giant;this.city=city;
      unused=limit-art-giant-city;
    }
    int total(){return art+giant+city;}
  }

  private static final class Catalog {
    final Work[] items=new Work[ArtCollection.MAX];
    final List<Work> mix=new ArrayList<>();
    Work text,image;
  }

  static final class Selection {
    final int requestedQuality, colorIndex;
    final boolean ordinaryAllowed;
    final GiantSelection giant;
    final CitySelection city;
    private final Work[] bySlot;
    private final List<Work> mix;
    private final Work text,image;

    private Selection(int[] o,Catalog catalog){
      requestedQuality=Quality.level(o);colorIndex=Observation.value(o,3,0,Show.colors.length+1);
      giant=new GiantSelection(o);
      // Follow Show.frame's existing suppression behavior. A solo giant is
      // exclusive; only-ground pauses live aerial art/city, not explicit giant.
      ordinaryAllowed=!giant.solo&&GroundShow.mode(o)!=GroundShow.ONLY;
      city=new CitySelection(o,ordinaryAllowed,requestedQuality);
      Catalog chosen=ordinaryAllowed?catalog:new Catalog();
      bySlot=chosen.items.clone();mix=Collections.unmodifiableList(new ArrayList<>(chosen.mix));
      text=chosen.text;image=chosen.image;
    }
    List<Work> mixedWorks(){return mix;}
    Work mainText(){return text;}
    Work mainImage(){return image;}
    SparkArt[] copyMixDesigns(){
      if(mix.isEmpty())return null;
      SparkArt[] result=new SparkArt[mix.size()];
      for(int i=0;i<result.length;i++)result[i]=mix.get(i).copyForExistingRenderer();
      return result;
    }
    SparkArt copyMain(boolean picture){Work w=picture?image:text;return w==null?null:w.copyForExistingRenderer();}
    MixCursor newCursor(long sceneSeed,boolean citySlots){
      return new MixCursor(citySlots&&!city.enabled?Collections.emptyList():mix,sceneSeed,citySlots);
    }

    /**
     * Return a detached copy of a virtual renderer options array, updating ONLY
     * color/quality/density/giant visual keys. No write to user preferences.
     * Caller retains all seeding/world/camera/recording/microphone settings;
     * city.enabled is the authoritative selection even if the supplied FPV
     * world's field differs from the ordinary mode's field.
     */
    int[] copyVisualOptions(int[] virtualOptions) {
      if(virtualOptions==null||virtualOptions.length<OPTION_COUNT)throw new IllegalArgumentException("virtual options");
      int[] result=virtualOptions.clone();
      result[3]=colorIndex;result[Quality.KEY]=requestedQuality;
      giant.putVisualOptions(result);city.putVisualOptions(result);return result;
    }

    private boolean owns(Work w){return w!=null&&w.slot>=0&&w.slot<bySlot.length&&bySlot[w.slot]==w;}
    /**
     * Renderer-supplied available head points and virtual distance/scale only.
     * Existing ArtMix's stratified source index/pointCount are reused. Main
     * and far city use the current existing renderer's stricter LOD limits.
     * Under eight points skip the shape instead of creating corrupt artwork.
     * The original sizeFactor is separate so LOD never enlarges the shape.
     */
    Sample sample(Work w,Role role,int effectiveQuality,float distance,float scale,int availableHeads){
      if(!owns(w)||role==null||!Float.isFinite(distance)||!Float.isFinite(scale)
          ||distance<=0||scale<=0||availableHeads<MIN_ART_POINTS)return null;
      if(role==Role.MAIN&&w!=text&&w!=image)return null;
      if((role==Role.MIXED||role==Role.CITY)&&!w.mixed)return null;
      if(role==Role.CITY&&!city.enabled)return null;
      int q=qualityAtMost(requestedQuality,effectiveQuality);
      int cap;
      if(role==Role.CITY){
        cap=distance>1600?24:distance>900?36:q==Quality.LOW?36:64;
      }else{
        cap=ArtMix.pointCount(w.art,q,distance,scale);
        if(role==Role.MAIN)cap=Math.min(cap,q==Quality.LOW?320:q==Quality.HIGH?1000:650);
      }
      return subset(w,Math.min(cap,availableHeads),colorIndex);
    }

    /**
     * Partition the remaining shared frame capacity among the requested
     * visual layers, never exceeding requested points, quality caps or Show's
     * hard buffer. Integration passes remaining capacity AFTER other visuals;
     * it must count emitted geometry (including tails), not just heads.
     * Event identity, selected kinds, timing, audio and world lifetime stay
     * unchanged when a layer receives fewer points or zero.
     */
    FrameBudget budget(int effectiveQuality,int availablePoints,int artDemand,int giantDemand,int cityDemand) {
      int limit=Math.max(0,Math.min(MAX_RENDER_POINTS,availablePoints));
      int q=qualityAtMost(requestedQuality,effectiveQuality);
      int artCap=Quality.trailBudget(q);
      int giantCap=giant.active?(giant.mixed?30000:64000):0; // current GiantShow combined point contract
      float factor=city.effectiveFactor(q);
      int cityCap=factor<=1?(q==Quality.LOW?9000:CityLayer.MAX_POINTS):(q==Quality.LOW?12000:23000);
      int[] demand={(!mix.isEmpty()||text!=null||image!=null)?bounded(artDemand,limit,artCap):0,
          bounded(giantDemand,limit,giantCap),
          city.enabled?bounded(cityDemand,limit,cityCap):0};
      return allocate(limit,demand);
    }
  }

  static Selection capture(ArtCollection library,int[] savedOptions){
    int[] o=safeOptions(savedOptions);
    Catalog catalog=new Catalog();
    // Do not retain even point data in sessions where ordinary art is paused
    // by the user's global giant-only or ground-only mode.
    if(!GiantShow.solo(o)&&GroundShow.mode(o)!=GroundShow.ONLY&&library!=null&&library.enabled
        &&library.entries.size()<=ArtCollection.MAX){
      try{
        for(int i=0;i<library.entries.size();i++){
          ArtCollection.Entry entry=library.entries.get(i);
          if(entry==null)throw new IllegalArgumentException("invalid visual selection");
          if(!entry.enabled&&!entry.main)continue; // no copy of unselected artwork.
          Work w=work(entry,i);
          if(w==null)throw new IllegalArgumentException("invalid visual selection");
          catalog.items[i]=w;
          if(w.mixed)catalog.mix.add(w);
          if(w.main){
            if(w.image){
              if(catalog.image!=null)throw new IllegalArgumentException("multiple image roles");
              catalog.image=w;
            }else{
              if(catalog.text!=null)throw new IllegalArgumentException("multiple text roles");
              catalog.text=w;
            }
          }
        }
      }catch(RuntimeException invalid){
        catalog=new Catalog(); // malformed or concurrently changed catalog: no live art.
      }
    }
    return new Selection(o,catalog);
  }

  static Preview preview(ArtCollection library,int selectedSlot,int[] savedOptions){
    if(library==null||library.entries.size()>ArtCollection.MAX||selectedSlot<0
        ||selectedSlot>=library.entries.size())return null;
    try{
      Work w=work(library.entries.get(selectedSlot),selectedSlot);
      return w==null?null:new Preview(w,Observation.value(safeOptions(savedOptions),3,0,Show.colors.length+1));
    }catch(RuntimeException invalid){return null;}
  }

  private static Work work(ArtCollection.Entry entry,int slot){
    if(entry==null||entry.art==null||entry.seconds<3||entry.seconds>10)return null;
    SparkArt a=entry.art;
    int n=a.rgb.length;
    if(n<MIN_ART_POINTS||n>SparkArt.LIMIT||a.x.length!=n||a.y.length!=n)return null;
    SparkArt detached=copyArt(a,entry.seconds);
    for(int i=0;i<n;i++){
      if(!Float.isFinite(detached.x[i])||!Float.isFinite(detached.y[i])
          ||Math.abs(detached.x[i])>1||Math.abs(detached.y[i])>1)return null;
    }
    return new Work(slot,detached,entry.enabled,entry.main);
  }

  private static SparkArt copyArt(SparkArt input,int duration){
    SparkArt copy=new SparkArt(input.rgb.length,input.color);
    System.arraycopy(input.x,0,copy.x,0,input.x.length);
    System.arraycopy(input.y,0,copy.y,0,input.y.length);
    System.arraycopy(input.rgb,0,copy.rgb,0,input.rgb.length);
    return copy.withDuration(duration);
  }

  private static Sample subset(Work w,int count,int colorIndex){
    count=Math.min(count,w.sourcePoints);
    return count<MIN_ART_POINTS?null:new Sample(w,count,colorIndex);
  }

  private static int[] safeOptions(int[] original){
    // This is not the full Show constructor. Only known visual fields are read.
    int[] o=original==null?new int[0]:Arrays.copyOf(original,Math.min(OPTION_COUNT,original.length));
    if(o.length>15&&(o[15]<0||o[15]>=Show.FIELD.length))o[15]=0;
    if(o.length>GiantShow.MASK&&(o[GiantShow.MASK]&~0x3fffffff)!=0)o[GiantShow.MASK]=0;
    return o;
  }

  private static int qualityAtMost(int requested,int effective){
    return effective<Quality.LOW||effective>Quality.HIGH?requested:Math.min(requested,effective);
  }
  private static int bounded(int demand,int limit,int cap){return Math.min(cap,Math.min(limit,Math.max(0,demand)));}

  private static FrameBudget allocate(int limit,int[] demand){
    int total=demand[0]+demand[1]+demand[2];
    if(total<=limit)return new FrameBudget(limit,demand[0],demand[1],demand[2]);
    // When feasible give each requested layer a one-point floor. Allocate the
    // rest proportionally, with deterministic largest-remainder rounding.
    int[] assigned=new int[3],rest=demand.clone();
    int remaining=limit,active=0;
    for(int d:demand)if(d>0)active++;
    if(remaining>=active){
      for(int i=0;i<3;i++)if(rest[i]>0){assigned[i]=1;rest[i]--;remaining--;}
    }else{
      // Insufficient points for every layer: prefer near artwork, giant, city.
      for(int i=0;i<3&&remaining>0;i++)if(rest[i]>0){assigned[i]=1;remaining--;}
      return new FrameBudget(limit,assigned[0],assigned[1],assigned[2]);
    }
    int restTotal=rest[0]+rest[1]+rest[2];
    if(restTotal>0&&remaining>0){
      long[] fractions=new long[3];int used=0;
      for(int i=0;i<3;i++){
        long numerator=(long)remaining*rest[i];int n=(int)(numerator/restTotal);
        assigned[i]+=n;used+=n;fractions[i]=numerator%restTotal;
      }
      for(int left=remaining-used;left>0;left--){
        int best=-1;
        for(int i=0;i<3;i++)if(assigned[i]<demand[i]&&fractions[i]>=0&&
            (best<0||fractions[i]>fractions[best]))best=i;
        if(best<0)throw new IllegalStateException("Invalid frame budget");
        assigned[best]++;fractions[best]=-1;
      }
    }
    return new FrameBudget(limit,assigned[0],assigned[1],assigned[2]);
  }

  private FlightArtBridge(){}
}
