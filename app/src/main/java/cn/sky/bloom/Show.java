package cn.sky.bloom;

import static cn.sky.bloom.Flowers.*;

import java.nio.*;
import java.util.*;

class Show {
  final FloatBuffer points =
      ByteBuffer.allocateDirect(70000 * 32).order(ByteOrder.nativeOrder()).asFloatBuffer();
  final FloatBuffer smokePoints=ByteBuffer.allocateDirect(4096*32).order(ByteOrder.nativeOrder()).asFloatBuffer();
  int smokeCount,groundPoints,groundSmoke;
  GardenAtmosphere.Layers gardenLayers;
  void beginGarden(){if(gardenLayers==null)gardenLayers=new GardenAtmosphere.Layers();gardenLayers.begin(points.position()/8,smokePoints.position()/8,quality);}
  boolean gardenActive(){return gardenLayers!=null&&gardenLayers.active;}
  boolean liveCamera;
  GroundPlane.View groundView;

  boolean supported(float x,float y,float z){
    if(!liveCamera)return true; // Settings preview has no camera.
    if(groundView==null||z>=0)return false;
    float d=-(m[2]*x+m[5]*y+m[8]*z);
    if(d<5)return false;
    return groundView.allows(fx*(m[0]*x+m[3]*y+m[6]*z)/d,fy*(m[1]*x+m[4]*y+m[7]*z)/d);
  }
  final int smokeMode;
  final CinematicStyle cinema;
  final Presets.Profile profile;
  final Random random = new Random();
  final Shell[] flashes=new Shell[12];
  int flashCount;
  final ArrayList<Shell> shells = new ArrayList<>();
  final int[] opt;
  final Bag bag;
  final float dist, wind, tail, volume, height, diameter;
  final float eye;
  HorizonMask horizon;
  Foreground.View foreground;
  long totalShells;
  float loadPressure;
  NearLayer near;
  GroundShow ground;
  // Japan Pyrotechnics Association, Hanabi Nyumon (2026), p.17.
  static final int[] HEIGHT = {200, 280, 300, 450},
      DIAMETER = {150, 250, 280, 450},
      RANGE = {200, 300, 450};

  static final float[] WIDTH = {.9f, 1, 1.35f, 1.60f, 1.85f};
  static final int TRAIL_WIDTH_KEY=48,TRAIL_DENSITY_KEY=49,ASCENT_LENGTH_KEY=50,ASCENT_WIDTH_KEY=51,ASCENT_DENSITY_KEY=52,ASCENT_RATIO_KEY=53,ASCENT_COLOR_KEY=70;
  static final int ASCENT_ORIGINAL=0,ASCENT_RANDOM=1,ASCENT_FOLLOW=2;
  private static final float[] TRAIL_DENSITIES={.55f,.78f,1f,1.4f,1.85f};
  final int trailDensity,ascentDensity,ascentRatio,ascentColorMode;
  final long ascentSalt;
  GiantShow giant;
  final java.util.ArrayList<GiantShow> giants=new java.util.ArrayList<>();
  private Flowers.Bag giantBag;
  private final java.util.Random giantRandom=new java.util.Random();
  private void drawGiants(float t){
    float interval=GiantShow.interval(opt);
    if(giant==null||t-giant.start>=interval){
      int pool=GiantShow.pool(opt);
      int batch=GiantShow.simultaneous(opt)?Integer.bitCount(pool):1;
      if(giantBag==null)giantBag=new Flowers.Bag(pool);
      giant=null;
      for(int i=0;i<batch;i++){
        int kind=batch==1?giantBag.next(giantRandom):Integer.numberOfTrailingZeros(pool)+1;
        pool&=pool-1;
        GiantShow shell=new GiantShow(this,t,kind,i,batch);
        giants.add(shell);
        if(giant==null||shell.endTime()>giant.endTime())giant=shell;
      }
    }
    // Keep earlier tails alive while a new shell climbs. Audio is already queued.
    for(int i=giants.size()-1;i>=0;i--){
      GiantShow g=giants.get(i);
      if(t>g.finishTime())giants.remove(i);else g.draw(t);
    }
  }
  NewYear newYear;
  final float ascentTail,ascentWidth,ascentBrightness;
  final float thickness,trailWidth,trailBrightness;
  float zoomDetail;
  final int coverage, field, density, quality;
  final boolean cityMode;
  final Random cityRandom = new Random();
  CityLayer city;
  static final int[] FIELD = {0, 300, 500, 800, 1200, 1600};

  static int field(int[] o) {
    return o.length > 15 ? FIELD[o[15]] : 0;
  }

  static float mainRange(int[] o) {
    float wanted=Observation.mainRange(o,RANGE[o[2]]);
    return Observation.range(o,field(o)==0?wanted:Math.min(field(o),wanted));
  }

  final double heading;
  int wave;

  // Main bursts use a common altitude above the valley floor. Local terrain
  // changes launch height, not the target that the viewfinder points at.
  static float mainRise(int[] o) {
    return HEIGHT[o[11]] - Observation.eye(o);
  }

  static float targetRange(int[] o) {
    if (Observation.mode(o)==Observation.CUSTOM || o.length<=14 || o[14]==0 || mainRise(o)<=0)
      return mainRange(o);
    float desired=o[14]==3 ? 0 : (float)(mainRise(o)/Math.tan(Math.toRadians(45+15*o[14])));
    if(field(o)>0) desired=Math.min(desired,field(o));
    return Observation.range(o,desired);
  }

  static double elevation(int[] o) {
    if(GiantShow.solo(o))return GiantShow.PITCH;
    if(GroundShow.mode(o)==GroundShow.ONLY)return GroundShow.elevation(o);
    if(Presets.newYear(o)||Presets.rainbow(o)||Presets.garden(o))return Math.toRadians(25);
    if(Presets.active(o)==Presets.all[4] && Density.level(o)>0 && Observation.mode(o)==Observation.GROUND) return Math.toRadians(21);
    return Math.atan2(mainRise(o),targetRange(o));
  }

  static boolean adjusted(int[] o) {
    return o.length>14 && o[14]>0 && (Observation.mode(o)==Observation.CUSTOM ||
        Math.abs(Math.toDegrees(elevation(o))-(45+15*o[14]))>.5);
  }

  static float[] upright(double a, double pitch) {
    float c = (float) Math.cos(a),
        s = (float) Math.sin(a),
        v = (float) Math.sin(pitch),
        u = (float) Math.cos(pitch);
    return new float[] {c, -s * v, -s * u, -s, -c * v, -c * u, 0, u, -v};
  }

  final float[] origin;
  Sound sound;
  float audioOffset; // negative for a recorded lead-in, positive for a flower preview
  void audioCue(float at,int id,float gain,float pan,float speed){
    if(sound!=null&&gain>0)sound.play(Math.max(0,at-audioOffset),id,gain,pan,speed);
  }
  static final int[] colors = {
    0xffbe74, 0x799cff, 0xff2641, 0x48ffc3, 0xffe2aa, 0xff9461, 0xffedd9
  };
  float next, fx, fy, illumination;
  int soundIndex;
  int maxTrail;
  float[] m;
  private float angleFx=Float.NaN,angleFy=Float.NaN,viewHalfAngle;
  float viewHalfAngle(){
    if(angleFx!=fx||angleFy!=fy){
      angleFx=fx;angleFy=fy;
      viewHalfAngle=(float)Math.atan(Math.hypot(1/fx,1/fy));
    }
    return viewHalfAngle;
  }

  Show(int[] o, float[] rotation, Sound s) {
    opt = o;
    quality=Quality.level(o);
    cinema=new CinematicStyle(o);
    cityMode=Density.cityEnabled(o);
    density=Math.min(5,Density.level(o)); // Keep original full-density foreground exactly as before.
    smokeMode=Presets.smoke(o); profile=Presets.active(o);
    bag = o[0] == CUSTOM ? new Bag(mask(o) == 0 ? 1 : mask(o)) : null;
    field = field(o);
    height = HEIGHT[o[11]] - 1.5f;
    eye=Observation.eye(o);
    diameter = DIAMETER[o[11]];
    double azimuth = ViewControl.heading(rotation);
    heading = azimuth;
    coverage = o.length > 13 ? o[13] : 0;
    thickness = WIDTH[o.length > 12 ? o[12] : 2];
    origin = upright(azimuth, elevation(o));
    sound = s;
    dist = targetRange(o);
    wind = new float[] {0, -5, 5}[o[7]];
    tail = trailLength(o);
    trailWidth=trailWidth(o);
    trailDensity=Observation.value(o,TRAIL_DENSITY_KEY,2,5);
    ascentDensity=Observation.value(o,ASCENT_DENSITY_KEY,2,5);
    ascentRatio=Observation.value(o,ASCENT_RATIO_KEY,4,5)*25;
    ascentColorMode=Observation.value(o,ASCENT_COLOR_KEY,ASCENT_ORIGINAL,3);
    ascentSalt=ascentColorMode==ASCENT_RANDOM?new Random().nextLong():0;
    ascentTail=lengthFactor(Observation.value(o,ASCENT_LENGTH_KEY,1,5));
    ascentWidth=widthFactor(Observation.value(o,ASCENT_WIDTH_KEY,1,5));
    ascentBrightness=1+Math.max(0,ascentWidth-1)*.45f;
    trailBrightness=1+Math.max(0,trailWidth-1)*.45f;
    volume = o[6] * .41f;
  }

  static float trailLength(int[] o){return lengthFactor(o.length>5?o[5]:1);}
  static float lengthFactor(int k){return k==3?1.95f:k==4?2.65f:k>=0&&k<=2?.58f+.42f*k:1f;}
  static float trailWidth(int[] o){return widthFactor(o.length>TRAIL_WIDTH_KEY?o[TRAIL_WIDTH_KEY]:1);}
  static float widthFactor(int k){return k==0?.8f:k==2?1.5f:k==3?2f:k==4?2.6f:1f;}
  int trailSamples(int standard){return Math.max(1,Math.round(standard*TRAIL_DENSITIES[trailDensity]));}
  int ascentSamples(int standard){return Math.max(1,Math.round(standard*TRAIL_DENSITIES[ascentDensity]));}
  boolean showAscent(long id){
    if(ascentRatio==100)return true;if(ascentRatio==0)return false;
    long mix=id*0x9e3779b97f4a7c15L;mix^=mix>>>33;
    return (mix&0x7fffffffL)%100<ascentRatio;
  }
  // A virtual launch has a stable color for its entire ascent. Hash its existing
  // identity, never consume the scene's random stream or depend on frame time.
  static int randomAscentColor(long id){
    long h=id+0x9e3779b97f4a7c15L;
    h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;
    h=(h^(h>>>27))*0x94d049bb133111ebL;
    h^=h>>>31;
    return colors[(int)((h&Long.MAX_VALUE)%colors.length)];
  }
  int ascentColor(int mode,long id,int follow){
    return mode==ASCENT_RANDOM?randomAscentColor(id^ascentSalt):follow;
  }
  // Select a bright representative from actual rendered artwork samples,
  // without altering the artwork or allocating another array.
  static int artworkAscentColor(SparkArt art,int count,int fallback){
    if(art==null||count<=0||art.rgb.length==0)return fallback;
    int best=fallback,score=-1,samples=Math.min(32,count);
    for(int j=0;j<samples;j++){
      int i=(int)(((2L*j+1)*count)/(2L*samples));
      int c=art.rgb[ArtMix.sourceIndex(art,i,count)]&0xffffff;
      int r=c>>16&255,g=c>>8&255,b=c&255;
      int max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b));
      int value=max*2+max-min;
      if(value>score){best=c;score=value;}
    }
    return best;
  }
  int ascentFollowColor(SparkArt design,int count,int col){
    if(design!=null&&design.color&&opt[3]==0)return artworkAscentColor(design,count,col);
    return cinema.ordinary(design)?cinema.color(col,0,opt[3]!=0):col;
  }
  float trailLifetime(){return Math.min(tail,.58f+.42f*2);}
  float rand() {
    return random.nextFloat();
  }

  void dot(float x, float y, float z, float size, int c, float power, float haze) {
    stroke(x, y, z, size, c, power, haze, 0, 0, 0);
  }

  // The derivative of projected screen Y with respect to world height
  // has the sign of m[7] + (screenY/fy)*m[8]. Below the viewer, a station
  // on the far side of the nadir can otherwise appear to fire downwards.
  float riseVisibility(float screenY,float z){
    if(z>=0 || m[8]<=0)return 1;
    float rise=m[7]+(screenY/fy)*m[8];
    return Math.max(0,Math.min(1,rise*16));
  }

  void stroke(
      float x,
      float y,
      float z,
      float size,
      int c,
      float power,
      float haze,
      float dx,
      float dy,
      float dz) {
    strokeInternal(x,y,z,size,c,power,haze,dx,dy,dz,3f);
  }
  void gardenStroke(float x,float y,float z,float size,int color,float power,float dx,float dy,float dz){
    strokeInternal(x,y,z,size,color,power,0,dx,dy,dz,12f);
  }
  private void strokeInternal(float x,float y,float z,float size,int c,float power,float haze,float dx,float dy,float dz,float axisCap){
    if (power < .007 || points.remaining() < 8) return;
    // Resolve the hot core, leaving the surrounding glow and smoke diffuse.
    if (haze == 0) {
      size *= thickness*(1-.22f*zoomDetail);
      power *= 1+.19f*zoomDetail;
    }
    float depth = -(m[2] * x + m[5] * y + m[8] * z);
    if (depth < 5) return;
    float a = fx * (m[0] * x + m[3] * y + m[6] * z) / depth,
        b = fy * (m[1] * x + m[4] * y + m[7] * z) / depth;
    float r = size * Math.abs(fx) / depth;
    if (Math.abs(a) > 1 + r || Math.abs(b) > 1 + r) return;
    power*=riseVisibility(b,z);
    if(horizon!=null)power*=horizon.visibility(a,b,depth,eye);
    if(power<.007f)return;
    if(gardenActive())gardenLayers.particleDepth[points.position()/8]=depth;
    float k = power / 255;
    points
        .put(a)
        .put(b)
        .put(haze > 0 ? -r : r)
        .put((c >> 16 & 255) * k)
        .put((c >> 8 & 255) * k)
        .put((c & 255) * k);
    if (dx == 0 && dy == 0 && dz == 0) {
      points.put(0).put(0);
      return;
    }
    // Project a short luminous segment including foreshortening.
    float dd = m[2] * dx + m[5] * dy + m[8] * dz;
    float sx = (m[0] * dx + m[3] * dy + m[6] * dz + a / fx * dd) * Math.signum(fx) / size;
    float sy = -(m[1] * dx + m[4] * dy + m[7] * dz + b / fy * dd) / size;
    float norm = (float) Math.sqrt(sx * sx + sy * sy);
    float scale = norm > axisCap ? axisCap / norm : 1;
    points.put(sx * scale).put(sy * scale);
  }

  void cinemaHead(float a,float b,float c,float size,int rgb,float strength,float dx,float dy,float dz,
      boolean glow,boolean core,int family,float age,long id,boolean retainGold){
    int slots=cinema.slots(1+(glow?1:0)+(core?1:0),id&Long.MAX_VALUE,glow,core);
    CinematicSpark.Frame frame=cinema.spark;
    float budget=retainGold
        ?CinematicStyle.willowHeadStrength(strength,slots,glow,core,quality):strength;
    CinematicSpark.sample(frame,true,false,family,quality,slots,age,size,rgb,budget,0,id);
    // Replace only the already budgeted old glow/core, not primary points.
    for(int k=0;k<frame.count;k++){
      int layer=frame.layer[k];
      if(layer==CinematicSpark.BODY)stroke(a,b,c,frame.size[k],frame.color[k],frame.gain[k],0,dx,dy,dz);
      else if(layer==CinematicSpark.CORE||layer==CinematicSpark.HALO)
        dot(a,b,c,frame.size[k],frame.color[k],frame.gain[k],layer==CinematicSpark.HALO?1:0);
    }
  }

  SparkArt[] designs;
  MainArt mainArt;
  int mainArtPoints;
  void setMainArt(SparkArt text,SparkArt picture){
    mainArt=text==null&&picture==null?null:new MainArt(text,picture,new Random());
  }
  // Separate random streams preserve stock timing, even when works are added.
  final Random artRandom=new Random(),cityArtRandom=new Random();
  final Random artRangeRandom=new Random(),cityArtRangeRandom=new Random(),artExtraRandom=new Random(),cityArtExtraRandom=new Random();
  final ArtMix artMix=new ArtMix(artRandom,5),cityArtMix=new ArtMix(cityArtRandom,36);
  boolean mixing;
  SparkArt previewDesign; // only the isolated editor preview, never the live show
  Shell featured(float start){
    if(previewDesign==null)return new Shell(start,0,0,heading,dist);
    return new Shell(start,0,0,heading,dist,1,41,previewDesign);
  }

  class Shell {
    final SparkArt design;
    final boolean visibleAscent;
    final int ascentColor;
    final boolean persistent;
    float x, y, z, time, radius, life;
    int type, col, n;
    float[] star, child;
    final float[] curlNow=new float[3],curlBefore=new float[3];
    boolean pop, up, crack;
    boolean mainAudio,secondaryAudio;
    float mainAudioAnchor;
    float distance, delay, lean,groundZ;
    float crackDelay, rate;
    int boom,cueIndex;
    final FlowerAudio.Profile audioProfile;
    float[] basis;
    float scale, transmission, flashPower;
    final float angularMargin;
    float visibilityAngle=Float.NaN;
    double visibleDepth;
    boolean curtain;
    float cross;

    Shell(float start, float side, float level, double bearing, float range) {
      this(start, side, level, bearing, range, 1);
    }

    Shell(float start, float side, float level, double bearing, float range, float scale) {
      this(start,side,level,bearing,range,scale,0);
    }
    Shell(float start,float side,float level,double bearing,float range,float scale,int fixed) {
      this(start,side,level,bearing,range,scale,fixed,null);
    }
    Shell(float start,float side,float level,double bearing,float range,float scale,int fixed,SparkArt art){
      this(start,side,level,bearing,range,scale,fixed,art,false);
    }
    Shell(float start,float side,float level,double bearing,float range,float scale,int fixed,SparkArt art,boolean persistent){
      this(start,side,level,bearing,range,scale,fixed,art,persistent,Float.NaN);
    }
    Shell(float start,float side,float level,double bearing,float range,float scale,int fixed,SparkArt art,boolean persistent,float target){
      this.persistent=persistent;
      design=art!=null?art:mixing?artMix.next(designs):null;
      this.scale = scale;
      bearing=Observation.bearing(opt,heading,bearing);
      range=coverage==4&&range==0?0:Observation.range(opt,range);
      basis = upright(bearing, Math.atan2(height+level+1.5f-eye, range));
      totalShells++;visibleAscent=showAscent(totalShells);
      crackDelay = .24f + rand() * .56f;
      rate = .93f + rand() * .15f;
      int pick = 1 + random.nextInt(5);
      if (pick == soundIndex) pick = pick % 5 + 1;
      boom = soundIndex = pick;
      type = design!=null?41:fixed!=0 ? fixed : bag != null ? bag.next(random) : choose(opt[0], random, scale);
      col = opt[3] == 0 ? colors[random.nextInt(colors.length)] : colors[opt[3] - 1];
      if (scale < 1 && opt[0] == 0 && type == 3 && rand() < .78f) type = rand() < .5f ? 1 : 2;
      // Colorful means a fresh palette color per non-image shell; do not
      // force particular flower families to a fixed tint.
      audioProfile=FlowerAudio.get(type);
      if (split(type)) crackDelay = splitTime(type);
      delay = 3.45f * (float) Math.sqrt((height + level) / 300) + rand() * .16f;
      time = start + delay;
      lean = rand() * 13 - 6;
      radius = diameter * .5f * scale;
      if(design!=null)radius*=design.sizeFactor();
      life =
          (longTail(type) || type == 28 ? 3.92f : split(type) ? 3.1f : 2.67f)
              * (.78f + .22f * trailLifetime());
      x = basis[0] * side - basis[3] * range;
      y = basis[3] * side + basis[0] * range;
      groundZ=Observation.relativeGround(opt,launchX(-delay),launchY(-delay),heading);
      z=level==0 && side==0 && scale==1 ? mainRise(opt) : groundZ+Math.max(5,height+level+1.5f);
      float legacyDistance=Math.max(1,(float)Math.sqrt(x*x+y*y+z*z));
      if(design!=null&&previewDesign!=design){
        if(!Float.isFinite(target))target=ArtDistance.choose(opt,artRangeRandom);
        double angle=persistent?ArtDistance.mainAngle(opt,design,heading,x,y):ArtDistance.angle(opt,design,heading,artRangeRandom);
        if(Float.isFinite(target)||Double.isFinite(angle)){
          ArtDistance.Position pos=ArtDistance.place(opt,heading,x,y,z,target,angle);
          x=pos.x;y=pos.y;z=pos.z;
          double facing=Math.hypot(x,y)<.01?bearing:Math.atan2(x,y);
          basis=upright(facing,Math.atan2(z,Math.hypot(x,y)));
          groundZ=Observation.relativeGround(opt,launchX(-delay),launchY(-delay),heading);
        }
      }
      distance = Math.max(1,(float)Math.sqrt(x*x+y*y+z*z));
      angularMargin=(float)Math.asin(Math.min(.98f,(radius*1.18f+24)/distance));
      n = type == 5 ? 312 : type == 3 ? 324 : type == 2 ? 440 : 608;
      transmission = field == 0 ? 1 : (float)Math.exp(-Math.max(0,distance-300)*(density>=4?.00027:.00043));
      if (scale < 1)
        n = type == 3 ? 324 : Math.max(100, (int) (n * scale * Math.min(1, 620 / distance)));
      if(density>=4&&scale<.6f&&distance<700)n=Math.max(75,(int)(n*(density==5?.85f:.92f)));
      n = number(type, n);
      int legacyCount=0;
      if(design!=null){
        n=previewDesign==design?design.rgb.length:ArtMix.pointCount(design,quality,distance,scale);
        life=design.seconds;
        legacyCount=previewDesign==design?design.rgb.length:ArtMix.pointCount(design,quality,legacyDistance,scale);
        if(persistent){
          int cap=quality==Quality.LOW?320:quality==Quality.HIGH?1000:650;
          n=Math.min(n,cap);legacyCount=Math.min(legacyCount,cap);
        }
        double facing=Math.hypot(x,y)<.01?bearing:Math.atan2(x,y);
        basis=upright(facing,Math.atan2(z,Math.hypot(x,y)));
      }
      ascentColor=ascentColorMode==ASCENT_ORIGINAL?0:ascentColor(ascentColorMode,
          totalShells^((long)Float.floatToIntBits(start)<<32),
          ascentColorMode==ASCENT_FOLLOW?ascentFollowColor(design,n,col):col);
      star = new float[n * 5];
      if (split(type)) child = new float[n * 3];
      float[] vector = new float[3];
      float tilt = rand() * 3;
      for (int i = 0; i < n; i++) {
        Random rng=design!=null&&i>=legacyCount?artExtraRandom:random;
        double a = rng.nextFloat() * 6.283185;
        float h = rng.nextFloat() * 2 - 1, r = (float) Math.sqrt(1 - h * h);
        float u = (float) Math.cos(a) * r, v = (float) Math.sin(a) * r, w = h;
        if (type == 3) {
          a = (i + rng.nextFloat() * .28) * Math.PI / 81;
          u = (float) Math.cos(a);
          v = (float) Math.sin(a) * (i < 162 ? .43f : .93f);
          w = (float) Math.sin(a) * (i < 162 ? .9f : -.36f);
          float q = u;
          u = q * (float) Math.cos(tilt) - v * (float) Math.sin(tilt);
          v = q * (float) Math.sin(tilt) + v * (float) Math.cos(tilt);
        }
        if (type == 5) {
          a = i % 13 * 6.283 / 13 + rng.nextFloat() * .11 + tilt;
          u = (float) Math.cos(a);
          v = (float) Math.sin(a) + .32f;
          w = rng.nextFloat() * .15f;
        }
        float speed =
            radius
                * (type == 3 ? .98f + rng.nextFloat() * .02f : .88f + rng.nextFloat() * .12f)
                * (i % 6 == 0 && type != 3 ? .51f : 1);
        if (type >= 6) {
          vector[0] = u;
          vector[1] = v;
          vector[2] = w;
          if(design==null)shape(type, i, n, vector, rng.nextFloat(), tilt);
          else{
            int source=ArtMix.sourceIndex(design,i,n);
            vector[0]=design.x[source]*(opt[10]==1?-1:1);
            vector[1]=design.y[source];vector[2]=.012f*(rng.nextFloat()-.5f);
          }
          if (child != null) {
            float length =
                radius * (type == 23 ? .58f : type == 20 ? .15f : type == 19 ? .24f : .28f);
            if (type == 19 || type == 24) {
              double branch =
                  type == 19
                      ? (i / 16 % 4) * Math.PI / 2
                      : Math.atan2(vector[1], vector[0]) + (i / 18 % 2 == 0 ? .6 : -.6);
              u = cos(branch);
              v = sin(branch);
              w = 0;
            }
            for (int k = 0; k < 3; k++)
              child[i * 3 + k] =
                  length * (basis[k * 3] * u + basis[k * 3 + 1] * v + basis[k * 3 + 2] * w);
          }
          u = vector[0];
          v = vector[1];
          w = vector[2];
          speed = radius;
          if(type==17||type==15||type==16){
            speed*=.74f+.31f*(.5f+.5f*sin(tilt*17+i%(type==17?17:type==15?5:21)*127))+.11f*w;
          }
        }
        int j = i * 5;
        for (int k = 0; k < 3; k++)
          star[j + k] = speed * (basis[k * 3] * u + basis[k * 3 + 1] * v + basis[k * 3 + 2] * w);
        star[j + 3] =
            life * ((type >= 34 || split(type)) ? .78f + rng.nextFloat() * .35f : .56f + rng.nextFloat() * .65f);
        if(design!=null)star[j+3]=life*(.96f+.08f*rng.nextFloat());
        star[j + 4] = rng.nextFloat();
      }
      // Keep the ordinary sequence stable when a custom work has a different LOD.
      if(design!=null)for(int i=n;i<legacyCount;i++)for(int j=0;j<7;j++)rand();
    }

    int ascentTint(int legacy){return ascentColorMode==ASCENT_ORIGINAL?legacy:ascentColor;}
    int sparkColor(int i){
      return design!=null&&design.color&&opt[3]==0?design.rgb[ArtMix.sourceIndex(design,i,n)]:col;
    }

    boolean visible() {
      float depth = -(m[2] * x + m[5] * y + m[8] * z);
      float angle = viewHalfAngle()+angularMargin;
      if(visibilityAngle!=angle){
        visibilityAngle=angle;
        visibleDepth=distance*Math.cos(angle);
      }
      return depth>visibleDepth;
    }

    void silverRain(float t){
      int strands=quality==Quality.LOW?38:quality==Quality.HIGH?86:64;
      int segments=Math.max(4,Math.min(maxTrail,trailSamples(quality==Quality.LOW?10:24)));
      for(int i=0;i<strands;i++){
        float seed=star[i*5+4],age=t-.13f*seed;
        float duration=2.65f+1.71f*seed;
        if(age<=0||age>duration)continue;
        float scatter=star[i*5+3]/life;
        float velocity=(i%2==0?1:-1)*(10+68*scatter);
        float yaw=sin(seed*127+i)*.37f;
        float lift=14+seed*50, g=18+scatter*5;
        float step=(.41f+.92f*seed)/segments*Math.max(1,tail/(.58f+.42f*2));
        for(int k=0;k<segments;k++){
          float q=age-k*step;
          if(q<0)break;
          float drag=(float)Math.exp(-1.45f*q);
          float side=velocity*(1-drag)+wind*q+q*1.23f*sin(q*4+i*15);
          float along=side*yaw;
          float h=z+lift*q-g*q*q;
          if(h<2)continue;
          float speed=(velocity*1.45f*drag+wind)*step;
          float hot=(1-k/(float)segments)*(1-age/duration);
          float flash=.91f+.57f*sin(213*seed+q*46);
          stroke(x+side*basis[0]-along*basis[3],y+side*basis[3]+along*basis[0],h,1.43f*(k==0?1:trailWidth),
              Realism.tailColor(col,.57f*(1-hot)),hot*flash*1.43f*(k==0?1:trailBrightness),0,
              speed*basis[0],speed*basis[3],(lift-2*g*q)*step);
        }
      }
    }

    float launchSide(float q){return q*lean+.16f*((float)Math.sin(9*q+lean)-(float)Math.sin(lean))+cross*q/delay;}
    float launchArc(float q){return (Math.abs(x)+Math.abs(y)<100?height*.6f:0)*(-q/delay);}
    float launchX(float q){return x+launchSide(q)*basis[0]-launchArc(q)*basis[3];}
    float launchY(float q){return y+launchSide(q)*basis[3]+launchArc(q)*basis[0];}
    float launchZ(float q){return groundZ+GroundEffects.launchHeight(q+delay,delay,z-groundZ);}
    void groundFlash(float age){
      if(!GroundEffects.enabled(opt)||age<0||age>3.6f)return;
      float gx=launchX(-delay),gy=launchY(-delay),range=(float)Math.hypot(gx,gy);
      if(!supported(gx,gy,groundZ))return;
      float fade=(float)Math.exp(-age*13);
      if(age<.26f){
        dot(gx,gy,groundZ+.45f,range>550?2:1.6f,0xffb766,fade*scale,0);
        if(GroundEffects.light(opt))dot(gx,gy,groundZ+.2f,Math.max(4,9*scale),0xff823e,fade*.38f*scale,1);
      }
      if(range<650&&age<.85f){
        int count=quality==Quality.LOW?5:quality==Quality.HIGH?14:9;
        for(int i=0;i<count;i++){
          float angle=i*2.39996f+lean, travel=(2+i%4)*age;
          float h=GroundEffects.sparkHeight(age,2.1f+(i%5)*.72f);
          dot(gx+travel*sin(angle),gy+travel*(float)Math.cos(angle),groundZ+h,.25f,0xffbd6b,
              Math.max(0,1-age/.85f)*.83f*scale,0);
        }
      }
      if(GroundEffects.smoke(opt)&&smokeMode>0&&age<3.6f&&range<850){
        float fadeSmoke=(1-age/3.6f)*(float)Math.exp(-age*.45f);
        cinemaCloud(gx+wind*age*.4f,gy,groundZ+.5f+age*.9f,2+age*1.9f,0xb7a08c,fadeSmoke*.13f*scale,lean*.07f,age,3.6f,true,0x827b76);
      }
    }

    void scheduleCues(float visual,int from,int to,float gain,float pan){
      if(from>=to)return;
      float anchor=AudioTiming.at(opt,visual,distance);
      if(sound.recorded){
        int family=FieldAudio.report(type,from>0,distance);
        float side=FieldAudio.spread(pan,fx);
        audioCue(anchor,family,gain*(from>0&&type!=23?.69f:1),side,1);
        if(type==20&&from==0&&distance<850)
          audioCue(anchor+audioProfile.burst[1].delay,FieldAudio.ROLL,gain*.42f,side,1);
        return;
      }
      float firstDelay=audioProfile.burst[from].delay;
      for(int ix=from;ix<to;ix++){
        FlowerAudio.Cue cue=audioProfile.burst[ix];
        if(ix>0&&(scale<.35f||distance>1150)&&ix%2==0)continue;
        float variation=ix==0?1f:transmission;
        float cuePan=Math.max(-.92f,Math.min(.92f,pan+(ix==0?0:(ix%2==0?-.08f:.08f))));
        audioCue(anchor+cue.delay-firstDelay,cue.id,gain*cue.gain*variation,cuePan,rate*cue.speed);
      }
    }

    // Match exactly the formed ordinary artwork at HOLD, then use its same
    // world-space spark positions with a time-varying brightness. No screen
    // anchors, repeated bursts, audio replays or ongoing smoke generation.
    void drawHeld(float elapsed){
      if(!visible())return;
      float q=MainArt.HOLD,drag=2.46f,f=Math.min(1,(1-(float)Math.exp(-drag*q))/.96f),fall=ArtHold.shellFall(life),rise=ArtHold.shellRise(life);
      for(int i=0;i<n;i++){
        int j=i*5;float seed=star[j+4],breeze=wind*(.68f+.24f*seed+.18f*star[j+2]/radius);
        float drift=breeze*q*(1-.78f/(1+q)),wobble=.2f*sin(q*(3+seed*2)+seed*63)*q*.32f;
        float a=x+star[j]*f+origin[0]*(drift+wobble),b=y+star[j+1]*f+origin[3]*(drift+wobble),c=z+star[j+2]*f+origin[6]*(drift+wobble)-fall*q*q+q*rise;
        if(c<groundZ)continue;
        float bright=transmission*ArtHold.persistentBrightness(elapsed,star[j+3],seed);int color=sparkColor(i);
        if(quality!=Quality.LOW||distance<500)dot(a,b,c,8.6f*thickness,color,.17f*bright,1);
        // Use the same core size/color and continuous twinkle as a normal formed shell.
        dot(a,b,c,2.02f,color,1.95f*bright,0);
      }
    }

    void draw(float now) {
      float t = now - time;

      if (t < -delay) return;
      int secondary=AudioTiming.secondaryIndex(type);
      if(sound!=null && volume>0 && (!up||(!mainAudio&&t>=0)||
          (!secondaryAudio&&secondary<audioProfile.burst.length&&t>=splitTime(type)))){
        float pan = (m[0] * x + m[3] * y + m[6] * z) / distance;
        float gain =
            volume
                * (.91f + .013f * lean)
                * Math.min(1.16f, (float) Math.sqrt(390 / distance))
                * (coverage >= 3 ? .68f : opt[1] == 2 ? .74f : .91f);
        if (field > 0) gain *= scale * transmission * (coverage >= 3 ? .78f : .86f);
        if(density>=4)gain*=density==5?.69f:.83f;
        if(sound.recorded)gain*=(float)Math.sqrt(600/(500+distance));

        // Anchor to the frame that actually shows the transition, including
        // irregular camera frames. Schedule the whole cue group immediately;
        // delayed cues are NOT quantized to a later rendering callback.
        if(!up){
          up=true;
          if(t<0 && scale>=.55f && (coverage<3||lean>1||Math.hypot(x,y)<5)){
            float gx=launchX(-delay),gy=launchY(-delay);
            boolean spatial=Observation.mode(opt)!=Observation.GROUND||GroundEffects.enabled(opt);
            float launchDistance=spatial?Math.max(1,(float)Math.sqrt(gx*gx+gy*gy+groundZ*groundZ)):(float)Math.hypot(x,y);
            float liftPan=spatial?(m[0]*gx+m[3]*gy+m[6]*groundZ)/launchDistance:pan;
            float liftGain=spatial?gain*Math.min(1.6f,(float)Math.sqrt(distance/launchDistance)):gain;
            float at=AudioTiming.at(opt,now,launchDistance);
            if(sound.recorded)
              audioCue(at,launchDistance>650?FieldAudio.FAR:FieldAudio.LIFT,liftGain*.43f,FieldAudio.spread(liftPan,fx),1);
            else audioCue(at,audioProfile.lift,liftGain*audioProfile.liftGain,liftPan,rate*audioProfile.liftRate);
            if(!sound.recorded&&GroundEffects.enabled(opt)&&launchDistance<650&&supported(gx,gy,groundZ))
              audioCue(at,12,liftGain*.13f,liftPan,.83f*rate);
          }
        }

        if(!mainAudio&&t>=0){
          mainAudio=true;mainAudioAnchor=now;
          scheduleCues(now,0,Math.min(secondary,audioProfile.burst.length),gain,pan);
        }
        if(!secondaryAudio&&secondary<audioProfile.burst.length&&t>=splitTime(type)){
          secondaryAudio=true;
          scheduleCues(Math.max(now,mainAudioAnchor+splitTime(type)),secondary,audioProfile.burst.length,gain,pan);
        }
      }
      if(persistent&&t>=MainArt.HOLD){drawHeld(t);return;}
      if (t > (design==null?5.8f:life*1.04f+.05f)) return;
      groundFlash(t+delay);
      if (t < 0) {
        if(!visibleAscent)return;
        // Reject launch paths behind the camera before drawing their sparks.
        if (-(m[2] * x + m[5] * y) + Math.max(0, -m[8] * z) < -65 && Math.hypot(x, y) > 100) return;
        boolean baseVisible=supported(launchX(-delay),launchY(-delay),groundZ);
        // Long luminous segments retain a recognizable ascending trace even
        // when distant shells use fewer particles. All shells get this pass.
        int samples=ascentSamples(quality==Quality.LOW?12:quality==Quality.HIGH?24:18);
        float span=Math.min(delay*.8f,.50f*ascentTail),step=span/samples;
        float depthScale=Math.min(3.2f,1+distance/1000f);
        float fade=Math.min(1,Math.max(0,-t/.24f));
        for(int i=0;i<samples;i++){
          float q=t-i*step;
          if(q<-delay)break;
          float a=launchX(q),b=launchY(q),c=launchZ(q);
          if(!baseVisible&&c-groundZ<6)break;
          float previous=Math.max(-delay,q-step);
          float v=1-i/(float)samples;
          float strength=fade*transmission*ascentBrightness*(i==0?1.12f:(.70f+.30f*sin(i*7.47f+lean+t*12))*v*v*.93f);
          float width=depthScale*(i==0?1.5f:1.02f)*ascentWidth;
          int tint=ascentTint(0xffad58);
          boolean preserve=opt[3]!=0||ascentColorMode!=ASCENT_ORIGINAL;
          if(cinema.ordinary(design)&&i>0){
            CinematicTrail.sample(true,CinematicTrail.Style.ASCENT,i/(float)samples,q,
                CinematicStyle.id(time,lean,i),width,strength,tint,cinema.cool(tint,preserve),
                preserve,wind/5f,0,.22f,cinema.trail);
            width=cinema.trail.width;strength=cinema.trail.intensity;tint=cinema.trail.rgb;
          }else if(cinema.ordinary(design)){
            tint=cinema.color(tint,0,preserve);
          }
          stroke(a,b,c,width,tint,
              strength,0,a-launchX(previous),b-launchY(previous),c-launchZ(previous));
          if(i==0)dot(a,b,c,5*depthScale,ascentTint(0xff8742),.13f*fade*transmission,1);
        }
        return;
      }
      if (!visible()) return;
      float flash = scale * transmission * (float) Math.exp(-17 * t);
      dot(x, y, z, 116 * scale, 0xffc18d, .48f * flash, 1);
      dot(x, y, z, 24 * scale, 0xffefc9, 2.7f * flash, 1);
      if(curtain){silverRain(t);return;}
      boolean willow = longTail(type);
      boolean style=cinema.ordinary(design),explicit=opt[3]!=0;
      boolean goldSample=cinema.goldWillow(type,design);
      CinematicTrail.Style material=style?CinematicStyle.trailStyle(type,willow):null;
      int ideal = (int) ((willow ? 39 : 23) * tail);
      // Reductions remain useful even when the quality cap had already
      // limited the default count. Increases never exceed that quality cap.
      int count = trailDensity<2
          ?trailSamples(Quality.trailCap(quality,distance,ideal,maxTrail))
          :Quality.trailCap(quality,distance,trailSamples(ideal),maxTrail);
      int starStep=design==null?Quality.starStep(quality,distance):1;
      if(design!=null)count=Math.min(persistent?1:4,count);
      boolean spinner=Realism.spinner(type);
      boolean usesStrobe=type==4||type==12||type==20||type==28;
      for (int i = 0; i < n; i+=starStep) {
        int j = i * 5;
        float seed = star[j + 4], age = t / star[j + 3];
        // Detached gold dust stays visible briefly after the main star burns out.
        if (age >= 1) {
          if (willow && age<1.26f && seed>.44f && type!=13 && type!=14 && distance<850 && quality!=Quality.LOW) {
            float drift=wind*t*.76f, fade=(1.26f-age)/.26f;
            float end=z+star[j+2]-4.45f*t*t+4.7f*t;
            if(end>groundZ){
              float a=x+star[j]+drift*origin[0],b=y+star[j+1]+drift*origin[3];
              float strength=fade*.32f*transmission*(.6f+.4f*sin(seed*159+t*14));
              if(style&&!explicit){
                long id=CinematicStyle.id(time,seed,i);
                CinematicSpark.Frame frame=cinema.spark;
                CinematicSpark.sample(frame,true,false,CinematicSpark.GOLD_WILLOW,quality,1,
                    age,1.45f,cinema.color(0xff8131,1,false),0,strength*5,id);
                if(goldSample){
                  // Keep this target's original eligible dust slot even when
                  // the optional material does not select it. No new element.
                  float da=0,db=0,width=1.45f,energy=strength*.92f;
                  int tint=cinema.color(0xff8131,1,false);
                  for(int k=0;k<frame.count;k++)if(frame.layer[k]==CinematicSpark.DUST){
                    da=.45f*frame.offsetX[k];db=.45f*frame.offsetY[k];
                    width=Math.max(1.28f,frame.size[k]);
                    energy=Math.max(strength*.88f,Math.min(strength,frame.gain[k]));
                    if(cinema.palette==CinematicPalette.ORIGINAL)tint=frame.color[k];
                  }
                  dot(a+origin[0]*da,b+origin[3]*da,end+db,width,tint,energy,0);
                }else{
                  // Other long-tail flowers keep the previous cinema material.
                  for(int k=0;k<frame.count;k++)if(frame.layer[k]==CinematicSpark.DUST)
                    dot(a+origin[0]*frame.offsetX[k],b+origin[3]*frame.offsetX[k],end+frame.offsetY[k],
                        frame.size[k],frame.color[k],frame.gain[k],0);
                }
              }else dot(a,b,end,1.45f,0xff8131,strength,0);
            }
          }
          continue;
        }
        float bright = transmission * (design==null?Realism.brightness(age,seed,t):ArtHold.brightness(t,star[j+3],seed));
        float strobe = usesStrobe?(float) Math.sin(seed * 120 + t * (18 + seed * 24)):0;
        if (type == 4 && t > .52f && strobe < .34f) bright *= .055f;
        int color=sparkColor(i);
        if (type >= 26 && type <= 33) bright *= spinner?1.7f:1.46f;
        if (type == 12 || type == 20 || type == 28) bright *= .25f + .9f * Math.abs(strobe);
        if (type == 20 && t > waitTime(type, i)) bright *= strobe > .23f ? 2.1f : .12f;
        float wait=child==null?0:waitTime(type,i);
        if (child != null
            && t < wait
            && i
                >= (type == 19
                    ? 16
                    : type == 20
                        ? 32
                        : type == 18
                            ? 13
                            : type == 21
                                ? 9
                                : type == 22 ? 7 : type == 23 ? 2 : type == 24 ? 18 : 12)) continue;
        float history = (willow ? 1.08f : .39f) * tail * (.53f + seed * .73f);
        if (type >= 34 || type == 1 || type == 10 || type == 28) history *= .17f;
        if (type == 19
            || type == 24
            || type == 6
            || type == 16
            || type == 30
            || type == 31
            || type == 29) history *= spinner?1.45f:1.65f;
        if (type == 13) bright *= .42f;
        if (type == 14 || type == 13) history *= 1.55f;
        float drag = (willow ? 1.21f : 1.72f)*(.90f+.20f*seed);
        if(design!=null){
          drag=2.46f;
          history*=.24f;
          if(tail>trailLifetime())history*=trailLifetime()/tail;
        }
        float fall=design!=null?ArtHold.shellFall(life):willow?4.1f+.7f*seed:3.92f;
        float rise=design==null?4.7f:ArtHold.shellRise(life);
        float breeze=wind*(.68f+.24f*seed+.18f*star[j+2]/radius);
        if(willow)color=Realism.tailColor(color,Math.max(0,(age-.55f)*1.85f));
        long styleId=style?CinematicStyle.id(time,seed,i):0;
        if(style){
          float radial=(float)Math.sqrt(star[j]*star[j]+star[j+1]*star[j+1]+star[j+2]*star[j+2])/Math.max(.001f,radius);
          float shaped=CinematicBloom.weight(true,type,Float.floatToIntBits(time),i,radial,t,star[j+3]);
          bright*=goldSample?CinematicStyle.willowWeight(shaped,age):shaped;
          color=cinema.color(color,age,explicit);
          float available=child!=null&&t>=wait?t-wait:t;
          history=CinematicTrail.historySpan(material,history,available,true);
        }
        for (int k = 0; k <= count; k++) {
          float u = k / (float) count, q = t - u * (.028f + history * u);
          if (q < 0) break;
          float f = Math.min(1, (1 - (float) Math.exp(-drag * q)) / (willow ? .945f : .96f)),
              drift = breeze*q*(1-.78f/(1+q));
          float wobble = (design==null?1:.2f)*sin(q*(3+seed*2)+seed*63)*q*(willow?.73f:.32f);
          float a = x + star[j] * f + origin[0] * (drift + wobble),
              b = y + star[j + 1] * f + origin[3] * (drift + wobble),
              c = z + star[j + 2] * f + origin[6] * (drift + wobble) - fall * q * q + q * rise;
          if (child != null) {
            float age2 = q - wait;
            if (age2 < 0 && t >= wait) break;
            if (age2 >= 0) {
              float sub = 1 - (float) Math.exp(-3.65f * age2);
              a += child[3 * i] * sub;
              b += child[3 * i + 1] * sub;
              c += child[3 * i + 2] * sub;
            }
          }
          float curlDX=0,curlDY=0,curlDZ=0;
          if (type >= 26 && type <= 33) {
            float sx = 0, sy = 0;
            float phase = seed * 6.28f;
            if (type == 26) {
              sx = .052f * sin(phase + q * 7);
              sy = .047f * cos(phase + q * 5);
            }
            if (type == 27) {
              sx = .035f * sin(phase + q * 16);
              sy = .038f * sin(phase + q * 21);
            }
            if (type == 28) {
              sx = .062f * sin(phase + q * 3);
              sy = -.19f * q + .055f * cos(phase + q * 4);
            }
            if (spinner) {
              Realism.curl(type,i,seed,q,curlNow);
              Realism.curl(type,i,seed,Math.max(0,q-.022f),curlBefore);
              // Each tiny curl is in local burst coordinates, not a rigid arm.
              a+=radius*(basis[0]*curlNow[0]+basis[1]*curlNow[1]+basis[2]*curlNow[2]);
              b+=radius*(basis[3]*curlNow[0]+basis[4]*curlNow[1]+basis[5]*curlNow[2]);
              c+=radius*(basis[6]*curlNow[0]+basis[7]*curlNow[1]+basis[8]*curlNow[2]);
              float dx=curlNow[0]-curlBefore[0],dy=curlNow[1]-curlBefore[1],dz=curlNow[2]-curlBefore[2];
              curlDX=radius*(basis[0]*dx+basis[1]*dy+basis[2]*dz);
              curlDY=radius*(basis[3]*dx+basis[4]*dy+basis[5]*dz);
              curlDZ=radius*(basis[6]*dx+basis[7]*dy+basis[8]*dz);
            }
            if (type == 32) {
              sx = (i % 2 == 0 ? -1 : 1) * .09f * (float)(1-Math.exp(-q));
              sy = .055f * sin(q * 5 + phase * .22f);
            }
            if (type == 33 && i % 2 != 0) {
              sx = .06f * sin(q * 6 + phase);
              sy = -.22f * q;
            }
            a += radius * f * (sx * basis[0] + sy * basis[1]);
            b += radius * f * (sx * basis[3] + sy * basis[4]);
            c += radius * f * sy * basis[7];
          }
          if (type == 14) c -= radius * .32f * q;
          if (type == 13) c -= radius * .23f * q * q;
          float vertical=rise-2*fall*q;
          if(type==14)vertical-=radius*.32f;
          if(type==13)vertical-=radius*.46f*q;
          if(c<groundZ)continue;
          if(k>0&&willow){
            float elapsed=t-q;
            a+=origin[0]*elapsed*(breeze+1.6f*sin(seed*65+q*13));
            b+=origin[3]*elapsed*(breeze+1.6f*sin(seed*65+q*13));
            c-=elapsed*elapsed*(2+seed*2);
          }
          if (k == 0) {
            boolean oldGlow=quality!=Quality.LOW||distance<500;
            boolean oldCore=(design==null||!design.color)&&(quality!=Quality.LOW||distance<650||(i/starStep)%2==0);
            float speed = drag * (1 - f) * .022f;
            if(style&&!explicit){
              cinemaHead(a,b,c,2.02f,color,1.95f*bright,
                  star[j]*speed+curlDX,star[j+1]*speed+curlDY,star[j+2]*speed+.022f*vertical+curlDZ,
                  oldGlow,oldCore,willow?CinematicSpark.GOLD_WILLOW:CinematicSpark.GENERIC,age,styleId,goldSample);
            }else{
            if(oldGlow)dot(a,b,c,8.6f*thickness,color,.17f*bright,1);
            stroke(
                a,
                b,
                c,
                2.02f,
                color,
                1.95f * bright,
                0,
                star[j] * speed+curlDX,
                star[j + 1] * speed+curlDY,
                star[j + 2] * speed + (.022f*vertical)+curlDZ);
            if(oldCore)dot(a,b,c,.78f,0xfff8de,1.08f*bright,0);
            }
            if (type == 4 && strobe > .88f && t > .65f)
              dot(a, b, c, 4, 0xfff4ca, 1.42f * bright, 0);
          } else {
            // Attach variations to emission time so sparks do not jump when LOD changes.
            float sparkle = .65f + .35f * sin(91*seed+q*(29+seed*18));
            if(willow) sparkle*=.82f+.37f*sin(57*q+seed*421);
            float heat =
                (type >= 26 && type <= 32 ? 1.3f : 1)
                    * bright
                    * (1 - u)
                    * sparkle
                    * (willow ? 1.43f : .87f);
            float step = (.028f + 2 * history * u) / count;
            float speed = drag * (1 - f) * step * 1.15f;
            float width=1.65f*(1-.63f*u)*trailWidth,energy=heat*trailBrightness;
            int tint=Realism.tailColor(color,u);
            if(style){
              CinematicTrail.sample(true,material,u,q,styleId,width,energy,tint,
                  cinema.cool(tint,explicit),explicit,wind/5f,0,.55f,cinema.trail);
              a+=origin[0]*cinema.trail.offsetX;b+=origin[3]*cinema.trail.offsetX;
              c+=cinema.trail.offsetY;
              width=goldSample?CinematicStyle.willowWidth(width,cinema.trail.width):cinema.trail.width;
              energy=goldSample?CinematicStyle.willowTail(energy,cinema.trail.intensity):cinema.trail.intensity;
              tint=cinema.trail.rgb;
            }
            stroke(
                a,
                b,
                c,
                width,
                tint,
                energy,
                0,
                star[j] * speed+curlDX*step/.022f,
                star[j + 1] * speed+curlDY*step/.022f,
                star[j + 2] * speed + step * vertical+curlDZ*step/.022f);
          }
        }
      }
    }
  }

  /** A separate, alpha-composited layer; softly illuminated, lingering world-space clouds. */
  void cinemaCloud(float x,float y,float z,float size,int color,float opacity,float seed,
      float age,float life,boolean ground,int neutral){
    if(!cinema.enabled){cloud(x,y,z,size,color,opacity,seed);return;}
    if(smokePoints.remaining()<8)return;
    CinematicSmoke.Puff puff=new CinematicSmoke.Puff(age,life,x,y,z,seed,wind/5f,0,neutral,opacity);
    CinematicSmoke.Sample sample=ground
        ?CinematicSmoke.ground(true,smokeMode>0,GroundEffects.smoke(opt),puff,cinema.lights,cinema.lightCount,1)
        :CinematicSmoke.air(true,smokeMode>0,puff,cinema.lights,cinema.lightCount,1);
    if(!sample.visible)return;
    float drift=size*sample.driftX;
    cloud(x+drift*origin[0],y+drift*origin[3],z+size*(sample.lift+sample.driftY),
        size*sample.radiusScale*sample.spreadScale,sample.rgb,sample.opacity,sample.seed);
  }
  float gardenSmokeSeed(int shape,float seed,float x,float y,float z,float dx,float dy,float dz){
    if(shape==0)return GardenAtmosphere.smokeSeed(0,seed,0,0);
    float depth=-(m[2]*x+m[5]*y+m[8]*z);
    if(depth<5)return GardenAtmosphere.smokeSeed(shape,seed,0,-1);
    float a=(m[0]*x+m[3]*y+m[6]*z)/depth,b=(m[1]*x+m[4]*y+m[7]*z)/depth;
    float dd=m[2]*dx+m[5]*dy+m[8]*dz;
    // Same point-coordinate convention as luminous streaks.
    float sx=(m[0]*dx+m[3]*dy+m[6]*dz+a*dd)*Math.signum(fx);
    float sy=-(m[1]*dx+m[4]*dy+m[7]*dz+b*dd);
    return GardenAtmosphere.smokeSeed(shape,seed,sx,sy);
  }
  void cloud(float x,float y,float z,float size,int color,float opacity,float seed) {
    if((cinema.enabled?!(opacity>0):opacity<.003f)||smokePoints.remaining()<8) return;
    float depth=-(m[2]*x+m[5]*y+m[8]*z);
    if(depth<5)return;
    float a=fx*(m[0]*x+m[3]*y+m[6]*z)/depth;
    float b=fy*(m[1]*x+m[4]*y+m[7]*z)/depth;
    float r=Math.min(.9f,size*Math.abs(fx)/depth);
    if(Math.abs(a)>1+r||Math.abs(b)>1+r)return;
    opacity*=riseVisibility(b,z);
    if(horizon!=null)opacity*=horizon.visibility(a,b,depth,eye);
    if(cinema.enabled?!(opacity>0):opacity<.003f)return;
    if(gardenActive())gardenLayers.smokeDepth[smokePoints.position()/8]=depth;
    smokePoints.put(a).put(b).put(r).put((color>>16&255)/255f).put((color>>8&255)/255f)
      .put((color&255)/255f).put(opacity).put(seed);
  }
  float smokeLife(){return smokeMode==2?16f:10f;}
  void drawSmoke(Shell h,float now) {
    float age=now-h.time;
    if(smokeMode==0 || age<0 || age>smokeLife())return;
    float dusk=Math.max(0,age);
    float drift=wind*dusk*(.78f+.22f*(h.z-h.groundZ)/300);
    float decay=(float)Math.exp(-dusk/(smokeMode==2?7f:4f));
    int n=Quality.smokePuffs(quality,h.scale<.5?10:24,h.distance);
    float opacity=(smokeMode==2?.13f:.077f)*decay*h.transmission*Math.min(1,h.scale+.25f);
    // Inverse-distance fill from nearby bursts only. A flash on the other
    // side of the viewer must not turn all the smoke on the skyline white.
    float r=0,g=0,b=0;
    for(int k=0;k<flashCount;k++){
      Shell light=flashes[k];
      float dx=light.x-h.x,dy=light.y-h.y,dz=light.z-h.z;
      float power=light.flashPower/(1+(dx*dx+dy*dy+dz*dz)/16800);
      r+=power*((light.col>>16)&255);
      g+=power*((light.col>>8)&255);
      b+=power*(light.col&255);
    }
    int color=(Math.min(255,49+(int)(r*.86f))<<16)
        |(Math.min(255,53+(int)(g*.86f))<<8)|Math.min(255,64+(int)(b*.86f));
    float spread=.09f+.48f*(1-(float)Math.exp(-dusk*.91f));
    float buoyancy=dusk*2.2f;
    for(int i=0;i<n;i++){
      int j=((i*67)%h.n)*5;float seed=h.star[j+4];
      float size=(24+seed*36+dusk*6.8f)*Math.max(.72f,h.scale);
      float gust=drift+dusk*(1.7f*sin(seed*39+dusk*.56f)+.8f*seed);
      cinemaCloud(h.x+h.star[j]*spread+gust*origin[0],h.y+h.star[j+1]*spread+gust*origin[3],
        h.z+h.star[j+2]*spread+buoyancy*(.4f+seed),size,color,opacity*(.61f+seed*.74f),seed+dusk*.016f,
        dusk,smokeLife(),false,0x313540);
    }
  }

  // The Midsummer reference opens with colored plumes. Purely visual, drifting volumes.
  void colorMist(float t){
    if(smokeMode==0||opt.length<=Presets.PRESET||opt[Presets.PRESET]!=5||t>13)return;
    int[] palette={0xe54e66,0xffcc63,0x4ea8d6,0x72bc82,0xc87bbd};
    float range=Math.min(field==0?dist:field,Math.max(100,dist));
    for(int i=0;i<11;i++){
      double bearing=heading+(i-5)*.09;
      float baseX=(float)Math.sin(bearing)*range,baseY=(float)Math.cos(bearing)*range;
      for(int p=0;p<22;p+=quality==Quality.LOW?2:1){
        float a=t-p*.20f-i*.04f;
        if(a<0||a>9)continue;
        float seed=(float)((i*31+p*17)%97)/97f;
        float spread=2+2.8f*a;
        cloud(baseX+(float)Math.sin(seed*45+a*.7)*spread+(wind+1.0f)*a*origin[0],
          baseY+(float)Math.cos(seed*32+a*.8)*spread+(wind+1.0f)*a*origin[3],
          2+a*21+(seed-.5f)*spread,15+5.8f*a,palette[i%palette.length],
          (smokeMode==2?.28f:.18f)*(float)Math.exp(-a*.31f),seed);
      }
    }
  }
  // Virtual choreography; no physical fireworks or launch apparatus are controlled.
  void midsummer(float t){
    int scene=wave%8;
    float range=Math.min(field==0?445:field,445);
    int width=density==1?2:density>=4?6:4;
    for(int i=-width;i<=width;i++){
      float u=i/(float)width;
      double angle=heading+u*.56;
      float at=t+Math.abs(u)*.56f+.25f*rand();
      float dz=28*(rand()-.5f);
      if(scene==0||scene==1||scene==5){
        Shell h=new Shell(at,0,254+dz-height-u*u*65,angle,range,.46f,14);
        h.curtain=h.design==null;shells.add(h);
      }else if(scene==2||scene==6){
        for(int sign:new int[]{-1,1}){
          Shell h=new Shell(t+.13f*(i+width)+rand()*.15f,0,101+dz-height,angle+sign*.058,range,.17f+.09f*rand(),17);
          if(h.design==null)h.cross=-sign*51;shells.add(h);
        }
      }else{
        int kind=scene==3?6:scene==4?18:12;
        Shell h=new Shell(at,0,286+dz-height-93*u*u,angle,range,.43f+.09f*rand()-.17f*Math.abs(u),kind);
        shells.add(h);
        if(i%2==0){
          Shell lower=new Shell(t+1.05f+.37f*rand(),0,106+dz-height,angle,range*.86f,.22f,scene==4?4:15);
          shells.add(lower);
        }
      }
    }
  }

  void themed(float t,float period) {
    if(profile==Presets.all[4]){midsummer(t);return;}
    int mode=profile.pattern;
    float bound=field==0?Math.max(120,dist):field;
    float range=Math.min(bound,Math.max(80,dist));
    boolean finale=wave%4==3;
    if(mode==5){
      shells.add(new Shell(t,0,0,heading,range));
      if(finale) shells.add(new Shell(t+period*.46f,0,-height*.13f,heading,range*.95f,.75f));
      return;
    }
    if(mode==2){
      int count=density==1?5:finale?12:8;
      for(int i=0;i<count;i++){
        double a=i*2*Math.PI/count;
        double bearing=heading+Math.sin(a)*.32;
        float level=height*(-.18f+.34f*(float)Math.cos(a));
        shells.add(new Shell(t+i*.09f,0,level,bearing,range,.45f));
      }
      shells.add(new Shell(t+period*.52f,0,0,heading,range,.82f));
      return;
    }
    int count=density==1?4:mode==3?9:mode==4?7:finale?11:7;
    double span=mode==4?.36:coverage>=2?1.55:coverage==1?1.05:.72;
    for(int i=0;i<count;i++){
      float u=2f*i/(count-1)-1;
      double bearing=heading+u*span*.5;
      float scale=mode==3?.57f:mode==4?.50f+.43f*(1-Math.abs(u)): .60f+.40f*(1-Math.abs(u));
      float level=mode==3?height*(.08f-.17f*Math.abs(u)):mode==4?height*(.40f-.66f*Math.abs(u)):height*(.15f-.43f*Math.abs(u));
      float at=t+(mode==3?.08f*i:mode==4?.19f*i:.48f*Math.abs(u))+(finale?0:.12f*rand());
      shells.add(new Shell(at,0,level,bearing,range,scale));
      if(mode==1 && finale || mode==4 && i%2==0){
        float far=Math.min(bound,range*1.45f);
        shells.add(new Shell(at+.45f,0,-height*.58f,bearing,far,.42f));
      }
    }
  }

  // Lowest setting: keep only one or two isolated bursts per wave. The initial
  // bearing remains world anchored rather than following the camera.
  void sparse(float t,float period) {
    int count=coverage>=3?2:1;
    for(int i=0;i<count;i++){
      double span=Math.toRadians(coverage==1?90:coverage==2?180:coverage>=3?360:0);
      double bearing=coverage>=3
          ?heading+wave*Math.PI/6+i*Math.PI
          :heading+(coverage==0?0:Math.sin(wave*1.3)*span*.24);
      float range=dist==0?0:Math.min(field==0?dist:field,dist);
      if(coverage>=3&&range==0)range=Math.min(field==0?height*.6f:field,height*.6f);
      if(coverage==4&&wave%3==2&&i==1)range=0;
      shells.add(new Shell(t+i*period*.38f,0,0,bearing,range));
    }
  }

  // Additional accents for non-district motifs: overlapping near/mid/far and
  // upper/lower fields spread over the selected angle, never camera-locked.
  void fillDensity(float t,float period) {
    int count=Density.extra(density,coverage);
    double span=Math.toRadians(coverage==0?67:coverage==1?90:coverage==2?180:360);
    float bound=field==0?Math.max(height,dist)*1.25f:field;
    float anchor=Math.max(55,dist==0?height*.50f:dist);
    for(int i=0;i<count;i++){
      double u=(i+.18+.64*rand())/count;
      double bearing=heading+(u-.5)*span+(coverage>=3?wave*.16:0);
      float scale=.38f+.42f*rand();
      float range=Math.min(bound,anchor*(.6f+.8f*rand()));
      float h=height*(.36f+.76f*rand());
      // A high-density preset must cover the selected field, not just the main distance.
      if(field>0 && density>=4){
        int band=i%4;
        range=field*(.18f+.19f*band+.15f*rand());
        if(band>=2){
          scale=.60f+.38f*rand();
          h=Math.min(650,Math.max(height*.85f,range*(.24f+.17f*rand())));
        }
      }
      if(coverage==4&&i%7==0){range=Math.min(bound,height*.13f);h=height*(.88f+.25f*rand());}
      shells.add(new Shell(t+period*(.10f+.55f*rand()),0,h-height,bearing,range,scale));
    }
  }

  // Themed shows keep their foreground motif while a denser world-anchored
  // distant backdrop fills the selected panorama at maximum density.
  void themedFarCurtain(float t,float period){
    if(field<500||density<4)return;
    int sectors=new int[]{1,3,6,12,12}[coverage];
    int per=density==5?8:4;
    double span=Math.toRadians(coverage==0?67:coverage==1?90:coverage==2?180:360);
    double step=span/sectors;
    for(int i=0;i<sectors;i++){
      double center=heading+(i-(sectors-1)*.5)*step;
      for(int j=0;j<per;j++){
        float range=field*(.56f+.39f*(j+.25f+.65f*rand())/per);
        float h=Math.min(650,Math.max(height*.74f,range*(.20f+.22f*rand())));
        float scale=.60f+.36f*rand();
        double bearing=center+step*((j+.2+.6*rand())/per-.5);
        float at=t+period*(.12f+.67f*rand());
        shells.add(new Shell(at,0,h-height,bearing,range,scale));
      }
    }
  }

  // A frontal themed motif may keep its main stage; a selected full ring still
  // needs companion bursts around the other directions at ordinary density.
  void themedSurround(float t,float period){
    int n=density<=1?4:8;
    float bound=field==0?Math.max(120,dist):field;
    float range=Math.min(bound,Math.max(80,dist));
    for(int i=0;i<n;i++){
      double bearing=heading+(i+.5)*Math.PI*2/n;
      shells.add(new Shell(t+period*(.18f+.48f*rand()),0,-height*.18f,bearing,range,.52f));
    }
    if(coverage==4)shells.add(new Shell(t+.75f,0,0,heading,0));
  }

  // Stratify ground positions so every sector gets depth, even on the first wave.
  void district(float t, float period) {
    int sectors = new int[] {1, 3, 6, 12, 12}[coverage];
    int layers = Density.layers(opt[1] + 2,density);
    double span = Math.toRadians(new int[] {36, 90, 180, 360, 360}[coverage]);
    double step = span / sectors;
    double shift = coverage >= 3 ? (wave * .382 % 1) * step : 0;
    int stride = coverage >= 3 ? 3 : sectors;
    for (int i = 0; i < sectors; i++) {
      double center = heading + shift + (coverage >= 3 ? i : i - (sectors - 1) * .5) * step;
      float phase = i == 0 ? 0 : rand() * period * .71f;
      boolean primary = coverage >= 3 ? i % stride == 0 : i == sectors / 2;
      if (primary) {
        float range = dist == 0 && i != 0 && coverage >= 3 ? height * .56f : dist;
        shells.add(
            new Shell(
                t + (coverage >= 3 ? phase : 0), 0, 0, coverage >= 3 ? center : heading, range));
      }
      // Low salvos fill gaps along the skyline between the larger, higher bursts.
      if (field >= 500 && opt[1] > 0 && density>1) {
        float far = field * (.73f + .22f * rand());
        int count = Density.skyline(opt[1] == 2 && field >= 800 ? 3 : 2,density);
        for (int k = 0; k < count; k++) {
          double a = center + step * ((k + .25 + .5 * rand()) / count - .5);
          float scale = Math.min(.52f, (84 + rand() * 63) / height);
          float level = height * scale * (1 + .31f * rand()) - height;
          float at = t + ((phase + period * (.46f + .115f * k) + .22f * rand()) % period);
          shells.add(new Shell(at, 0, level, a, Math.min(field,far * (.93f + .11f * rand())), scale));
        }
      }
      for (int j = 0; j < layers; j++) {
        float u = (j + .25f + .72f * rand()) / layers;
        float range = field * (.12f + .88f * u);
        // Use smaller shells at lower altitudes, with independent spacing and launch times.
        float scale = (.34f + rand() * .37f) * Math.min(1, field / (height * 1.65f));
        scale = Math.max(.24f, scale);
        float h = height * scale * (1.02f + .38f * rand());
        if(density>=4&&j%3==1)h=height*(.68f+.42f*rand());
        // At far distances use more fully developed shells, high enough to
        // remain visible across the horizon. Their angular size still comes
        // from world distance; no screen-space fake scaling.
        if(density>=4&&range>field*.52f&&j%2==0){
          scale=.69f+.27f*rand();
          h=Math.min(640,Math.max(height*.85f,range*(.22f+.17f*rand())));
        }
        float offset = ((j + i + wave) % 2 == 0 ? 1 : -1) * (.16f + .32f * rand());
        float start = t + (phase + period * (.64f * (1 - u) + .22f * rand())) % period;
        shells.add(new Shell(start, 0, h - height, center + step * offset, range, scale));
      }
      if(density>=4&&field>=500){
        // Additional clusters in the mid/far band at distinct altitudes,
        // rather than counting only dim low skyline sparks as dense coverage.
        int extra=density==5?5:2;
        for(int k=0;k<extra;k++){
          float range=field*(.56f+.39f*(k+.3f+.7f*rand())/extra);
          float h=Math.min(650,Math.max(height*.60f,range*(.18f+.25f*rand())));
          float scale=.57f+.39f*rand();
          double bearing=center+step*((k+.18+.64*rand())/extra-.5);
          float at=t+(phase+k*.11f+period*.30f*rand())%period;
          shells.add(new Shell(at,0,h-height,bearing,range,scale));
        }
      }
    }
    if (coverage == 4 && dist != 0)
      shells.add(new Shell(t + .7f + rand() * .65f, 0, 0, heading + wave * 1.7, 0));
  }

  boolean cinemaGlowAllowed(){return cinema.enabled&&designs==null&&mainArt==null&&previewDesign==null;}
  void reportCinematicCost(long frameNs,long targetNs){cinema.cost(quality,frameNs,targetNs);}
  void reportFrameCost(float milliseconds){
    // Only render quality reacts to sustained device load. Do not collapse the
    // independent city scheduling just because one rendering frame is slow.
    float sample=Math.max(0,Math.min(1,(milliseconds-18)/28));
    loadPressure=loadPressure*.91f+sample*.09f;
  }
  int frame(float t, float[] rotation, float horizontal, float vertical) {
    points.clear();
    smokePoints.clear();
    if(gardenLayers!=null)gardenLayers.active=false;
    m = rotation;
    fx = horizontal;
    fy = vertical;
    mainArtPoints=0;
    if(cinema.enabled)cinema.lightCount=0;
    if(GiantShow.solo(opt)){
      groundPoints=groundSmoke=0;
      drawGiants(t);return finishFrame();
    }
    if(GroundShow.active(opt)){
      if(ground==null)ground=new GroundShow(this);
      ground.frame(t);
    }
    if(GroundShow.mode(opt)==GroundShow.ORIGINAL&&GroundEffects.enabled(opt)){if(near==null)near=new NearLayer(this);near.frame(t);}
    groundPoints=points.position()/8;groundSmoke=smokePoints.position()/8;
    // Keep the verified ground prefix intact. The feature event shares only
    // the camera, audio clock and particle budget with the regular programme.
    if(GiantShow.mixed(opt)&&t>=3.5f){
      drawGiants(t);
    }
    if(GroundShow.mode(opt)==GroundShow.ONLY)return finishFrame();
    if(profile!=null&&(profile.pattern==6||profile.pattern==7||profile.pattern==8)&&previewDesign==null){
      if(newYear==null)newYear=new NewYear(this);
      if(profile.pattern==8)newYear.gardenFrame(t);else if(profile.pattern==7)newYear.rainbowFrame(t);else newYear.frame(t);
      return finishFrame();
    }
    boolean mixedGarden=false;
    int selected=NewYear.selection(opt);
    if(selected!=0&&previewDesign==null){
      if(newYear==null)newYear=new NewYear(this);
      boolean single=opt[0]==Flowers.CUSTOM&&Flowers.mask(opt)==0;
      mixedGarden=!single&&(selected&(~((1<<NewYear.RAINBOW_FIRST)-1)))!=0;
      // The exact layer renderer treats all geometry after beginGarden as
      // garden geometry. Ordinary particles must be written first in mixed
      // scenes so regular smoke keeps its original shader and ordering.
      if(!mixedGarden)newYear.selectedFrame(t);
      if(single)return finishFrame();
    }
    if(mainArt!=null)mainArt.launch(this,t);
    if (t >= next) {
      int n = new int[] {1, 3, 6}[opt[1]];
      if(density==1)n=Math.max(1,(n+1)/2);
      float period = new float[] {6.2f, 4.25f, 3.35f}[opt[4]];
      if(previewDesign!=null)shells.add(featured(t));
      else{
      mixing=true;
      if(density==0)sparse(t,period);
      else if(profile!=null&&profile.pattern!=0) themed(t,period);
      else if (field > 0) district(t, period);
      else if (coverage == 0) {
        for (int i = 0; i < n; i++) {
          float side =
              i == 0
                  ? 0
                  : ((i + 1) / 2)
                      * (i % 2 == 0 ? 1 : -1)
                      * Math.min(diameter * .35f, Math.max(height * .22f, dist * .26f));
          shells.add(
              new Shell(
                  t + i * .53f + rand() * .16f, side, i == 0 ? 0 : rand() * 14 - 7, heading, dist));
        }
      } else {
        boolean around = coverage >= 3;
        int stations = around ? 8 : coverage == 2 ? 5 : 3;
        if(density==1)stations=Math.max(2,stations/2);
        float ring = dist;
        if (around && ring == 0) ring = height * .58f;
        float span = coverage == 1 ? 90 : 180;
        float offset = wave % 2 == 0 ? 0 : 9f;
        for (int i = 0; i < stations; i++) {
          double bearing =
              heading
                  + Math.toRadians(
                      around
                          ? offset + (i * 3 % stations) * 360f/stations
                          : (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * span / (stations - 1));
          float at =
              t
                  + i * (opt[1] == 0 ? .62f : opt[1] == 1 ? .31f : .19f)
                  + rand() * (i == 0 ? .07f : .34f);
          float side = ring == 0 ? (float) Math.sin(bearing - heading) * height * .19f : 0;
          shells.add(new Shell(at, side, i == 0 ? 0 : rand() * 23 - 12, bearing, ring));
        }
        if (coverage == 4 || around && dist == 0) {
          shells.add(new Shell(t + .72f + rand() * .45f, 0, 0, heading + wave * 1.7, 0));
          if (opt[1] == 2)
            shells.add(new Shell(t + 2.03f, 0, -8, heading + wave * 1.7 + 1, height * .14f));
        }
        if (around) period = Math.max(3.35f, period);
      }
      if(density>=3&&(field>0||opt.length<=Density.FAR_KEY)&&(field==0||coverage<=1||profile!=null&&profile.pattern!=0))fillDensity(t,period);
      if(profile!=null&&profile.pattern!=0){
        themedFarCurtain(t,period);
        if(density>0&&coverage>=3&&(density<3||field==0))themedSurround(t,period);
      }
      mixing=false;
      }
      wave++;
      next = t + period + rand() * .33f;
    }
    int active = 0;
    illumination = 0;
    if(cityMode){
      if(city==null)city=new CityLayer(this,cityRandom);
      city.advance(t);
    }
    for (Shell s : shells)
      if (t >= s.time && (field == 0 || s.visible()))
        illumination =
            Math.max(
                illumination, s.transmission * s.scale * (float) Math.exp(-3.7 * (t - s.time)));
    if(smokeMode>0){
      flashCount=0;
      for(Shell light:shells){
        float age=t-light.time;
        if(age<0||age>1.7f)continue;
        light.flashPower=light.scale*(float)Math.exp(-age*2.6f);
        int index=flashCount;
        while(index>0&&flashes[index-1].flashPower<light.flashPower){
          if(index<flashes.length)flashes[index]=flashes[index-1];
          index--;
        }
        if(index<flashes.length)flashes[index]=light;
        if(flashCount<flashes.length)flashCount++;
      }
      if(cinema.enabled){
        int limit=cinema.budget.stage>=CinematicBudget.LEAN?4:CinematicSmoke.MAX_LIGHTS;
        cinema.lightCount=Math.min(limit,cinema.lightCount);
        for(int k=0;k<flashCount&&cinema.lightCount<limit;k++){
          Shell light=flashes[k];
          cinema.lights[cinema.lightCount++]=new CinematicSmoke.Light(light.x,light.y,light.z,
              cinema.color(light.col,0,opt[3]!=0),light.flashPower,130);
        }
      }
      if(city!=null)city.smoke(t);
      for(Shell s:shells) drawSmoke(s,t);
      colorMist(t);
    }
    if(mainArt!=null)mainArtPoints=mainArt.draw(this,t);
    // Paint active launches before older/fatter burst particles can use up
    // the global buffer. Audio/ground cues still run exactly once per shell.
    int beforeLaunch=points.position()/8;
    boolean priorityLaunch=city!=null||density>=4;
    if(priorityLaunch)for(Shell s:shells)if(!s.persistent&&t<s.time)s.draw(t);
    int launchPoints=points.position()/8-beforeLaunch;
    if(city!=null)city.lights(t);

    for (Shell s : shells)
      if (!s.persistent && t >= s.time && t - s.time < s.life * 1.13f && s.visible()) {
        int step=s.design==null?Quality.starStep(quality,s.distance):1;
        active+=(s.n+step-1)/step;
      }
    maxTrail = Math.max(2, (Quality.trailBudget(quality)-mainArtPoints-launchPoints-(city==null?0:city.lastPoints)) / Math.max(1, active) - 3);
    int kept=0,oldCount=shells.size();
    for(int i=0;i<oldCount;i++){
      Shell s=shells.get(i);
      if(!s.persistent&&t-s.time>Math.max(Math.max(smokeMode==0?5.8:smokeLife(),s.design==null?0:s.life*1.04+.05), AudioTiming.travel(opt,s.distance)+s.audioProfile.lastDelay+.25))continue;
      if(kept!=i)shells.set(kept,s);
      kept++;
      if(!s.persistent&&(!priorityLaunch||t>=s.time))s.draw(t);
    }
    if(kept<oldCount)shells.subList(kept,oldCount).clear();
    if(mixedGarden)newYear.selectedFrame(t);
    return finishFrame();
  }
  int finishFrame(){
    int n = points.position() / 8;
    points.flip();
    smokeCount=smokePoints.position()/8;
    if(gardenActive()){
      gardenLayers.pack(points,n,smokePoints,smokeCount);
    }else if(cinema.enabled){
      smokeCount=cinema.capSmoke(smokePoints,smokeCount,groundSmoke,Math.abs(fy/fx));
      groundSmoke=cinema.keptGround;
    }
    smokePoints.flip();
    return n;
  }
}
