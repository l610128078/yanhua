package cn.sky.bloom;
import java.io.*;
import java.nio.*;
final class GardenCheck {
  static void ok(boolean b,String s){if(!b)throw new AssertionError(s);}
  static int[] settings(int q,int smoke){int[] o=RainbowCheck.settings(q,smoke);Presets.apply(o,24);o[Presets.SMOKE]=smoke;return o;}
  static void export()throws Exception{
    File dir=new File("out/garden");dir.mkdirs();
    try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(new File(dir,"full.bin"))))){
      int[] o=settings(Quality.STANDARD,2);float[] p=Show.upright(0,Show.elevation(o));Show s=new Show(o,p,null);
      for(int i=0;i<337;i++){
        s.frame(i*.05f,p,1.65f,2.35f);write(out,s.gardenLayers);
      }
    }
    try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(new File(dir,"tiles.bin"))))){
      for(int i=0;i<5;i++){
        int[] o=NewYear.preview(settings(Quality.HIGH,2),NewYear.BASE+NewYear.RAINBOW_FIRST+i);
        float[] p=Show.upright(0,Show.elevation(o));Show s=new Show(o,p,null);
        s.frame(new float[]{1.7f,1.3f,.45f,1.1f,1.8f}[i],p,2,2);write(out,s.gardenLayers);
      }
    }
  }
  static void write(DataOutputStream out,GardenAtmosphere.Layers l)throws Exception{
    out.writeInt(l.bandCount);
    for(int b=0;b<l.bandCount;b++){
      stream(out,l.clouds,l.cloudStart[b],l.cloudCount[b]);
      stream(out,l.sparks,l.sparkStart[b],l.sparkCount[b]);
    }
  }
  static void stream(DataOutputStream out,FloatBuffer a,int start,int n)throws Exception{
    out.writeInt(n);
    byte[] b=new byte[n*32];FloatBuffer dst=ByteBuffer.wrap(b).order(ByteOrder.nativeOrder()).asFloatBuffer();
    for(int k=0;k<n*8;k++)dst.put(a.get(start*8+k));
    out.write(b);
  }
  static float smokeMeanY(GardenAtmosphere.Layers l){
    float weighted=0,total=0;
    for(int q=0;q<l.clouds.limit();q+=8){
      float opacity=l.clouds.get(q+6);weighted+=l.clouds.get(q+1)*opacity;total+=opacity;
    }
    ok(total>0,"visible smoke");
    return weighted/total;
  }
  static float[] retainedFixture(int wind,float age){
    int[] opt=settings(Quality.HIGH,2);opt[7]=wind;
    float[] pose=Show.upright(0,Show.elevation(opt));Show scene=new Show(opt,pose,null);
    scene.frame(0,pose,2,2);scene.smokePoints.clear();scene.beginGarden();
    NewYear effect=new NewYear(scene);
    effect.gardenCloud(12037,.03f,.04f,0,age,7,.09f,0xc7a1ed,.86f,.17f,-.19f,.018f,.55f);
    FloatBuffer b=scene.smokePoints;int n=b.position()/8;
    ok(n>3,"isolated released smoke visible");
    float x=0,y=0;int strands=0;
    for(int i=0;i<n;i++){
      x+=b.get(i*8);y+=b.get(i*8+1);
      if(GardenAtmosphere.smokeShape(b.get(i*8+7))==1)strands++;
    }
    ok(strands>0,"isolated released strand morphology");
    return new float[]{x/n,y/n,n};
  }
  public static void main(String[] args)throws Exception{
    if(args.length>0){export();return;}
    ok(GardenAtmosphere.filamentSections(.001f,.001f,.01f)==1,"short chord one raster section");
    ok(GardenAtmosphere.filamentSections(.20f,0,.01f)==3,"long chord subdivision");
    ok(GardenAtmosphere.filamentSections(100,100,.0001f)==4,"bounded sections");
    ok(GardenAtmosphere.hotColor(0x1020f0,1)==0xffffff&&GardenAtmosphere.hotColor(0x1020f0,0)==0x1020f0,"hot core palette");
    ok(NewYear.gardenEmber(2.9f,5.4f,0)==1&&NewYear.gardenEmber(4.2f,5.4f,0)==0&&NewYear.gardenEmber(4.2f,5.4f,1)>.94f,"individual filament lifetimes");
    float lowDrag=NewYear.gardenCurve(1.25f,.83f),highDrag=NewYear.gardenCurve(1.25f,1.77f);
    ok(lowDrag<.70f&&highDrag>.85f&&NewYear.gardenCurve(2.5f,.83f)>lowDrag+.20f,"individual curved spread continues through descent");
    for(int i=0;i<101;i++){
      float seed=i*.01f,lastEmber=1;
      for(int j=0;j<550;j++){
        float value=NewYear.gardenEmber(j*.01f,5.4f,seed);
        ok(value<=lastEmber+1e-5f&&value>=0&&value<=1,"independent smooth decay");
        lastEmber=value;
      }
      ok(lastEmber==0,"independent life ends");
    }

    for(int shape=0;shape<=2;shape++)for(int i=0;i<128;i++){
      float a=i*(float)Math.PI/64;
      float seed=GardenAtmosphere.smokeSeed(shape,.37f,(float)Math.cos(a),(float)Math.sin(a));
      ok(GardenAtmosphere.smokeShape(seed)==shape,"encoded morphology type");
      ok(Float.isFinite(seed),"finite morphology encoding");
    }
    // In still air the original release impulse cannot carry a detached
    // smoke marking indefinitely. Wind, not a moving spark, advects it.
    for(int i=0;i<=60;i++){
      float t=i*.1f;
      ok(Math.abs(GardenAtmosphere.retainedSmoke(t,.9f,0))<=.0681f,"bounded smoke impulse");
      ok(Math.abs(GardenAtmosphere.retainedSmoke(t,-.9f,0))<=.0681f,"bounded falling impulse");
    }
    ok(Math.abs(GardenAtmosphere.retainedSmoke(6,.20f,0)-GardenAtmosphere.retainedSmoke(2,.20f,0))<.001f,"released residue stays put in still air");
    ok(GardenAtmosphere.retainedSmoke(5,0,.03f)>.12f&&GardenAtmosphere.retainedSmoke(5,0,-.03f)<-.12f,"real wind drifts released residue");
    float[] youngCloud=retainedFixture(0,1),aged=retainedFixture(0,4),leftDrift=retainedFixture(1,4),rightDrift=retainedFixture(2,4);
    ok(Math.abs(youngCloud[0]-aged[0])<.035f&&Math.abs(youngCloud[1]-aged[1])<.035f,"actual still-air smoke stays near release");
    ok(leftDrift[0]<aged[0]-.035f&&rightDrift[0]>aged[0]+.035f,"actual wind advects opposite directions");
    System.out.println("Detached smoke still-air centroid "+youngCloud[0]+","+youngCloud[1]+" -> "+aged[0]+","+aged[1]+" wind left/right "+leftDrift[0]+"/"+rightDrift[0]);
    // Inertia initially carries cool smoke down; drag gradually brings
    // ordinary warm smoke back toward the ambient flow. Dense residue sinks.
    float lastMotion=GardenAtmosphere.transport(0,-.18f,.03f,1.35f);
    ok(lastMotion==0,"zero-age displacement");
    for(int i=1;i<=100;i++){
      float t=i*.01f,v=GardenAtmosphere.transport(t,-.18f,.03f,1.35f);
      ok(v<lastMotion,"descending young smoke");lastMotion=v;
    }
    ok(GardenAtmosphere.transportVelocity(0,-.18f,.03f,1.35f)<0&&
        GardenAtmosphere.transportVelocity(4,-.18f,.03f,1.35f)>0,"warm smoke gradually becomes buoyant");
    ok(GardenAtmosphere.transportVelocity(7,-.18f,-.014f,1.35f)<0,"dense residue keeps descending");
    ok(GardenAtmosphere.transport(3,0,.2f,1.15f)>0&&GardenAtmosphere.transport(3,0,-.2f,1.15f)<0,"wind reverses transport");
    float before=GardenAtmosphere.transport(2,-.18f,.03f,1.35f);
    GardenAtmosphere.transport(12,.5f,-.2f,1.35f);
    ok(before==GardenAtmosphere.transport(2,-.18f,.03f,1.35f),"time seek stable");
    GardenAtmosphere a=new GardenAtmosphere();
    int base=a.shade(0xff3030,0,0,0,.5f);
    a.light(0,0,0,.08f,.4f,0xffffff,2f);
    int near=a.shade(0xff3030,0,0,0,.5f),far=a.shade(0xff3030,4,4,0,.5f);
    ok((near>>16&255)>(base>>16&255)+35&&Math.abs((far>>16&255)-(base>>16&255))<=1,"local illumination");
    ok((near>>16&255)>(near>>8&255),"color retained");
    // Opposite-color smoke must reflect the main virtual flower, not its fixed initial tint.
    a.reset();a.glow(0,0,0,1,5,.5f,0x244bff,1.6f);
    int blue=a.shade(0xff3030,0,0,0,.5f),remote=a.shade(0xff3030,6,0,0,.5f);
    ok((blue&255)>(blue>>16&255)+25,"blue flower tints even red smoke");
    ok(Math.abs((remote>>16&255)-(base>>16&255))<=1,"local color not global");
    a.reset();a.glow(0,0,0,1,5,.5f,0xff2626,1.6f);
    int red=a.shade(0x304cff,0,0,0,.5f);
    ok((red>>16&255)>(red&255)+25,"red flower tints blue smoke");
    a.reset();a.glow(-1,0,0,1,5,.45f,0xff2626,1.6f);a.glow(1,0,0,1,5,.45f,0x244bff,1.6f);
    int left=a.shade(0xcccccc,-1,0,0,.5f),right=a.shade(0xcccccc,1,0,0,.5f);
    ok((left>>16&255)>(left&255)&&(right&255)>(right>>16&255),"two separate local lights");
    a.reset();a.glow(0,0,0,5,5,.5f,0x244bff,1.6f);
    ok(a.shade(0xff3030,0,0,0,.5f)==base,"color restores after visible glow fades");
    a.reset();
    for(int i=0;i<45;i++)a.light(i,0,0,.08f,.5f,0xffffff,i*.3f);
    ok(a.count==GardenAtmosphere.LIGHT_CAP,"bounded lights");
    ok(a.exposure()>=.80f&&a.exposure()<1,"bounded exposure");
    float last=1f;
    for(int i=0;i<=2400;i++){
      float t=i*.001f;
      a.reset();a.light(0,0,0,t,.4f,0xffffff,3f);
      float e=a.exposure();
      ok(Float.isFinite(e)&&e>=.80f&&e<=1f,"finite exposure");
      ok(Math.abs(last-e)<.008f,"continuous exposure "+t);
      last=e;
    }
    ok(last==1&&GardenAtmosphere.pulse(0)==0&&GardenAtmosphere.pulse(2.4f)==0,"attack and release");
    a.reset();a.light(0,0,0,.12f,.4f,0xffffff,3f);float exact=a.exposure();
    a.reset();a.light(0,0,0,1.4f,.4f,0xffffff,3f);
    a.reset();a.light(0,0,0,.12f,.4f,0xffffff,3f);ok(exact==a.exposure(),"seek deterministic");
    for(int q=0;q<3;q++)for(int rot=0;rot<2;rot++){
      int[] o=settings(q,2);ok(Presets.garden(o),"garden theme independent");
      float[] p=Show.upright(0,Show.elevation(o));float fx=rot==0?1.8f:2.6f,fy=rot==0?2.6f:1.8f;
      RealityCheck.Track audio=new RealityCheck.Track();Show s=new Show(o,p,audio);
      int peak=0,smoke=0,bandCoverage=0,types=0;
      for(int f=0;f<350;f++){
        int n=s.frame(f*.1f,p,fx,fy);GardenAtmosphere.Layers l=s.gardenLayers;
        int np=0,nc=0;
        for(int i=0;i<l.bandCount;i++){np+=l.sparkCount[i];nc+=l.cloudCount[i];if(l.sparkCount[i]>0&&l.cloudCount[i]>0)bandCoverage|=1<<i;}
        ok(np==n-l.firstSpark&&nc==s.smokeCount-l.firstCloud,"layer counts");
        ok(n<=70000&&nc<=4096,"budget");
        for(int i=0;i<l.clouds.limit();i+=8){
          ok(Float.isFinite(l.clouds.get(i))&&Float.isFinite(l.clouds.get(i+7)),"finite cloud");
          types|=1<<GardenAtmosphere.smokeShape(l.clouds.get(i+7));
        }
        peak=Math.max(peak,n);smoke=Math.max(smoke,nc);
      }
      ok(peak>1000&&smoke>100&&Integer.bitCount(bandCoverage)>1,"dense 3D layered show");
      ok(types==7,"actual scene has puffs, wisps and diffuse veils");
      s.frame(NewYear.GARDEN_PERIOD-.01f,p,fx,fy);
      s.frame(NewYear.GARDEN_PERIOD+.01f,p,fx,fy);ok(s.smokeCount>25,"loop retains old smoke");
      s.frame(10,p,fx,fy);int cues=audio.mixer.events.size();
      s.frame(10,p,fx,fy);ok(cues==audio.mixer.events.size(),"repeat no cue");
      s.frame(10,Show.upright(Math.PI,0),fx,fy);ok(s.smokeCount==0,"world lock");
      Show off=new Show(settings(q,0),p,null);off.frame(10,p,fx,fy);ok(off.smokeCount==0,"smoke off");
      System.out.println("Garden quality="+q+" orientation="+rot+" peak="+peak+" smoke="+smoke+" depthBands="+Integer.bitCount(bandCoverage));
    }
    for(int i=0;i<5;i++){
      int[] o=NewYear.preview(settings(1,2),NewYear.BASE+9+i);
      float[] p=Show.upright(0,Show.elevation(o));Show s=new Show(o,p,null);
      int n=s.frame(1.7f,p,2,2);
      ok(n>30&&s.gardenActive(),"5 independent flower previews");
    }
    // All five selectable garden effects + ordinary shells: actual scene
    // buffers retain an ordinary prefix, and only appended garden data enters
    // the depth-compositing buffer. Includes persistence of high selection bits.
    int[] mixed=settings(Quality.STANDARD,2);
    long selection=Flowers.bit(1);
    for(int i=0;i<5;i++)selection|=Flowers.bit(49+NewYear.RAINBOW_FIRST+i);
    NewYear.save(mixed,selection);
    ok(Flowers.mask(mixed)==1&&Integer.bitCount(NewYear.selection(mixed))==5,"five garden selections plus normal persisted");
    float[] mixedPose=Show.upright(0,Show.elevation(mixed));
    Show mixedShow=new Show(mixed,mixedPose,null);
    int seen=0,paired=0,normalSmoke=0;
    for(int i=0;i<260;i++){
      int n=mixedShow.frame(i*.2f,mixedPose,2,2);
      if(mixedShow.newYear==null||!mixedShow.gardenActive())continue;
      GardenAtmosphere.Layers l=mixedShow.gardenLayers;
      int packed=l.sparks.limit()/8;
      ok(l.firstSpark>=0&&packed==n-l.firstSpark&&l.clouds.limit()/8==mixedShow.smokeCount-l.firstCloud,"mixed exact partition");
      if(packed>20)seen|=1<<(mixedShow.newYear.part-NewYear.RAINBOW_FIRST);
      if(l.firstSpark>0&&packed>20)paired++;
      if(l.firstCloud>0&&l.clouds.limit()>0)normalSmoke++;
    }
    ok(seen==31&&paired>10&&normalSmoke>5,"five garden effects coexist with ordinary sparks/smoke");
    System.out.println("Mixed garden 5/5, paired frames="+paired+", ordinary+garden smoke frames="+normalSmoke);
    int[] curtain=NewYear.preview(settings(Quality.HIGH,2),NewYear.BASE+NewYear.RAINBOW_FIRST);
    float[] pose=Show.upright(0,Show.elevation(curtain));Show plume=new Show(curtain,pose,null);
    plume.frame(1.10f,pose,2,2);float early=smokeMeanY(plume.gardenLayers);
    plume.frame(3.50f,pose,2,2);float late=smokeMeanY(plume.gardenLayers);
    ok(late<early-.025f,"actual descending curtain plume centroid "+early+" -> "+late);
    System.out.println("Curtain smoke centroid "+early+" -> "+late);
    // Actual isolated crown: a visible near-origin, mid-radial and outer
    // segment population, rather than an annular tail around its tips.
    int[] crown=NewYear.preview(settings(Quality.HIGH,2),NewYear.BASE+NewYear.RAINBOW_FIRST+3);
    float[] crownPose=Show.upright(0,Show.elevation(crown));Show crownShow=new Show(crown,crownPose,null);
    crownShow.frame(1.1f,crownPose,2,2);
    FloatBuffer rays=crownShow.gardenLayers.sparks;
    float maxRadius=0;int nn=rays.limit()/8,streaks=0;int[] radial=new int[3];
    for(int i=0;i<rays.limit();i+=8)maxRadius=Math.max(maxRadius,(float)Math.hypot(rays.get(i),rays.get(i+1)-.091f));
    for(int i=0;i<rays.limit();i+=8){
      float r=(float)Math.hypot(rays.get(i),rays.get(i+1)-.091f);
      radial[Math.min(2,(int)(3*r/maxRadius))]++;
      if(Math.hypot(rays.get(i+6),rays.get(i+7))>.001f)streaks++;
    }
    ok(streaks>nn*.75f&&radial[0]>nn*.08f&&radial[1]>nn*.08f&&radial[2]>nn*.08f,"actual continuous radial rays");
    System.out.println("Crown radial populations "+java.util.Arrays.toString(radial)+" strokes="+streaks+"/"+nn);
    // Actual scene distribution: mid/lower colored smoke must remain visible
    // beneath the high flower canopy, not only as an upper cloud bank.
    int[] full=settings(Quality.STANDARD,2);float[] fullPose=Show.upright(0,Show.elevation(full));
    Show show=new Show(full,fullPose,null);float lowerAverage=0;
    for(float t:new float[]{8,10,12,14,16}){
      show.frame(t,fullPose,1.65f,2.35f);
      FloatBuffer clouds=show.gardenLayers.clouds;float total=0,lower=0;
      for(int q=0;q<clouds.limit();q+=8){
        float r=clouds.get(q+2),weight=clouds.get(q+6)*r*r;
        int shape=GardenAtmosphere.smokeShape(clouds.get(q+7));
        weight*=shape==0?1:shape==1?.20f:.48f;
        total+=weight;if(clouds.get(q+1)<-.10f)lower+=weight;
      }
      float ratio=lower/Math.max(.0001f,total);lowerAverage+=ratio;
      ok(ratio>.16f,"lower smoke must be present at "+t+" ratio "+ratio);
      System.out.println("Lower smoke contribution at "+t+"s = "+ratio);
    }
    ok(lowerAverage/5>.27f,"persistent lower smoke");
    System.out.println("PASS local light, 6 scenes, loop smoke, depth accounting, world lock, five previews");
  }
}
