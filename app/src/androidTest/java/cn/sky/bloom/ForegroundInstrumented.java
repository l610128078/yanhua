package cn.sky.bloom;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.media.Image;
import android.media.ImageReader;
import android.os.SystemClock;
import java.nio.ByteBuffer;
import static android.opengl.GLES20.*;

/** Actual GLES camera->mask->particles->camera compositor, on both surfaces.
 * A synthetic camera producer replaces Camera2 only; segmentation, shaders,
 * screen/record EGL targets and readback are production code. No live camera. */
final class ForegroundInstrumented {
  static final int N=160;
  static void require(boolean b,String reason){if(!b)throw new AssertionError(reason);}
  static void camera(Lens lens,int sky,int wall,int tree,boolean obstacles){
    Canvas c=lens.input.lockCanvas(null);Paint p=new Paint();p.setAntiAlias(false);
    try{
      c.drawColor(sky);
      if(obstacles){
        p.setColor(wall);c.drawRect(14,26,73,134,p);
        p.setColor(tree);c.drawRect(108,0,128,160,p);
        p.setColor(sky);c.drawRect(108,70,128,90,p);
      }
    }finally{lens.input.unlockCanvasAndPost(c);}
    long old=lens.image.getTimestamp(),deadline=SystemClock.uptimeMillis()+2500;
    do{
      lens.image.updateTexImage();
      if(lens.image.getTimestamp()!=old)break;
      SystemClock.sleep(15);
    }while(SystemClock.uptimeMillis()<deadline);
    require(lens.image.getTimestamp()!=old,"Synthetic camera frame not consumed");
    lens.image.getTransformMatrix(lens.matrix);Framing.normalize(lens.matrix);
  }
  static void assertVertexArraysIdle(String phase) {
    int[] value=new int[1];
    glGetIntegerv(GL_MAX_VERTEX_ATTRIBS,value,0);
    int count=value[0];require(count>0,"GL context available: "+phase);
    for(int i=0;i<count;i++){
      glGetVertexAttribiv(i,GL_VERTEX_ATTRIB_ARRAY_ENABLED,value,0);
      require(value[0]==0,"Vertex array left enabled after "+phase+": "+i);
    }
    require(glGetError()==GL_NO_ERROR,"GL state error after "+phase);
  }
  static void checkedDraw(Lens lens,boolean video,Show show,int count,long ns) {
    lens.draw(video,show,count,ns);
    assertVertexArraysIdle(video?"second target draw":"screen draw");
  }
  static void checkedHorizon(Lens lens,int[] opts,float[] pose,float fx,float fy,long ns) {
    lens.horizon(opts,pose,fx,fy,ns);
    assertVertexArraysIdle("horizon");
  }
  static final int[][] COORDS={{42,80},{118,50},{118,80},{90,80}};
  static int[] read(ImageReader reader){
    long deadline=SystemClock.uptimeMillis()+4000;Image image=null;
    while(image==null&&SystemClock.uptimeMillis()<deadline){image=reader.acquireLatestImage();if(image==null)SystemClock.sleep(15);}
    require(image!=null,"EGL target did not deliver frame");
    try{
      Image.Plane plane=image.getPlanes()[0];ByteBuffer bytes=plane.getBuffer();
      int[] a=new int[COORDS.length];
      for(int i=0;i<a.length;i++){
        int x=COORDS[i][0]*image.getWidth()/N,y=COORDS[i][1]*image.getHeight()/N;
        int j=y*plane.getRowStride()+x*plane.getPixelStride();
        a[i]=(bytes.get(j)&255)<<16|(bytes.get(j+1)&255)<<8|(bytes.get(j+2)&255);
      }return a;
    }finally{image.close();}
  }
  static int centerPeak(ImageReader reader){
    long deadline=SystemClock.uptimeMillis()+4000;Image image=null;
    while(image==null&&SystemClock.uptimeMillis()<deadline){image=reader.acquireLatestImage();if(image==null)SystemClock.sleep(15);}
    require(image!=null,"Ascent EGL frame not delivered");
    try{
      Image.Plane plane=image.getPlanes()[0];ByteBuffer bytes=plane.getBuffer();int peak=0;
      int cx=image.getWidth()/2,cy=image.getHeight()/2;
      for(int y=cy-6;y<=cy+6;y++)for(int x=cx-6;x<=cx+6;x++){
        int j=y*plane.getRowStride()+x*plane.getPixelStride();
        peak=Math.max(peak,bytes.get(j)&255);
      }
      return peak;
    }finally{image.close();}
  }
  static int litPixels(ImageReader reader){
    long deadline=SystemClock.uptimeMillis()+4000;Image image=null;
    while(image==null&&SystemClock.uptimeMillis()<deadline){image=reader.acquireLatestImage();if(image==null)SystemClock.sleep(15);}
    require(image!=null,"Giant EGL frame not delivered");
    try{
      Image.Plane plane=image.getPlanes()[0];ByteBuffer bytes=plane.getBuffer();int lit=0;
      // Sample the central 80%; dark, uniform synthetic camera cannot create bright pixels.
      int stride=Math.max(1,Math.min(image.getWidth(),image.getHeight())/N);
      for(int y=image.getHeight()/10;y<image.getHeight()*9/10;y+=stride)
        for(int x=image.getWidth()/10;x<image.getWidth()*9/10;x+=stride){
          int j=y*plane.getRowStride()+x*plane.getPixelStride();
          if(Math.max(bytes.get(j)&255,Math.max(bytes.get(j+1)&255,bytes.get(j+2)&255))>35)lit++;
        }
      return lit;
    }finally{image.close();}
  }
  static void giant(Lens lens,ImageReader screen,ImageReader video,int[] opts){
    int[] o=opts.clone();o[GiantShow.KEY]=4;o[GiantShow.SIZE]=1;o[6]=0;o[18]=0;o[GroundShow.MODE]=GroundShow.BOTH;
    o[HorizonMask.KEY]=HorizonMask.OFF;
    float[] p=Show.upright(0,GiantShow.PITCH);
    camera(lens,Color.rgb(3,5,9),0,0,false);
    checkedHorizon(lens,o,p,lens.fx,lens.fy,SystemClock.elapsedRealtimeNanos());
    Show s=new Show(o,p,null);s.frame(0,p,lens.fx,lens.fy);
    checkedDraw(lens,false,null,0,0);int base=litPixels(screen);
    checkedDraw(lens,true,null,0,SystemClock.elapsedRealtimeNanos());int baseVideo=litPixels(video);
    int n=s.frame(s.giant.burst+2.5f,p,lens.fx,lens.fy);
    require(n>1000&&s.totalShells==1&&s.city==null&&s.ground==null,"Single giant scene, actual particles");
    checkedDraw(lens,false,s,n,0);int a=litPixels(screen);
    checkedDraw(lens,true,s,n,SystemClock.elapsedRealtimeNanos());int b=litPixels(video);
    require(a>base+100&&b>baseVideo+100,"Giant not painted: "+base+" -> "+a+", "+baseVideo+" -> "+b);
    require(s.frame(s.giant.endTime()+1,p,lens.fx,lens.fy)==0&&s.totalShells==1,"No giant loop");
  }
  static void ascent(Lens lens,ImageReader screen,ImageReader video,int[] opts){
    opts[HorizonMask.KEY]=HorizonMask.OFF;
    opts[Density.KEY]=6;opts[Density.FAR_KEY]=1;opts[Density.CUSTOM_KEY]=40;opts[6]=0;
    float[] pose=Show.upright(0,.12);
    camera(lens,Color.rgb(3,5,9),0,0,false);
    checkedHorizon(lens,opts,pose,lens.fx,lens.fy,SystemClock.elapsedRealtimeNanos());
    Show s=new Show(opts,pose,null);s.next=Float.MAX_VALUE;s.cityRandom.setSeed(9173);
    s.frame(.6f,pose,lens.fx,lens.fy);
    CityLayer.Burst distant=null;
    for(CityLayer.Burst b:s.city.bursts)if(b.range>1800&&b.z-b.groundZ>40){distant=b;break;}
    require(distant!=null,"Missing distant synthetic city event");
    float t=distant.start+distant.ascent*.6f;
    s.m=Show.upright(Math.atan2(distant.x,distant.y),Math.atan2(distant.launchZ(t),distant.range));
    s.fx=lens.fx;s.fy=lens.fy;s.points.clear();s.smokeCount=0;s.groundPoints=0;s.groundSmoke=0;
    checkedDraw(lens,false,null,0,0);int base=centerPeak(screen);
    checkedDraw(lens,true,null,0,SystemClock.elapsedRealtimeNanos());int baseVideo=centerPeak(video);
    distant.renderLaunch(t,8);int n=s.points.position()/8;s.points.flip();
    require(n>0&&distant.rising(t)&&!distant.live(t),"Distant event emitted only its ascent");
    checkedDraw(lens,false,s,n,0);int screenRise=centerPeak(screen);require(screenRise>base+12,"Rise absent from GLES screen: "+base+" → "+screenRise);
    checkedDraw(lens,true,s,n,SystemClock.elapsedRealtimeNanos());int videoRise=centerPeak(video);require(videoRise>baseVideo+12,"Rise absent from GLES record target: "+baseVideo+" → "+videoRise);
  }
  static int delta(int a,int b){return Math.max(Math.abs((a>>16&255)-(b>>16&255)),Math.max(Math.abs((a>>8&255)-(b>>8&255)),Math.abs((a&255)-(b&255))));}
  static void compare(int[] baseline,int[] rendered,boolean enabled,String label){
    for(int i=0;i<baseline.length;i++){
      int d=delta(baseline[i],rendered[i]);
      if(enabled&&i<2)require(d<=7,label+": obstacle "+i+" camera="+Integer.toHexString(baseline[i])+" painted="+Integer.toHexString(rendered[i]));
      else require(d>=45,label+": clear sky/hole or OFF "+i+" delta="+d);
    }
  }
  static void activeMask(Lens lens,int[] opts,float[] pose){
    long deadline=SystemClock.uptimeMillis()+4000;
    do{
      checkedHorizon(lens,opts,pose,lens.fx,lens.fy,SystemClock.elapsedRealtimeNanos());
      if(lens.active!=null)return;
      SystemClock.sleep(15);
    }while(SystemClock.uptimeMillis()<deadline);
    throw new AssertionError("No active foreground matte");
  }
  // Real EGL readback, not a CPU approximation. Only synthetic camera and
  // existing virtual scene controls are used. Artifacts are disposable test data.
  static final class Picture {
    final int[] pixels;
    final int lit,peak,width,height;
    final double luminance;
    Picture(int[] pixels,int lit,int peak,double luminance,int width,int height){this.pixels=pixels;this.lit=lit;this.peak=peak;this.luminance=luminance;this.width=width;this.height=height;}
  }
  static Picture sampleImage(ImageReader reader,java.io.File file){
    long deadline=SystemClock.uptimeMillis()+6000;Image image=null;
    while(image==null&&SystemClock.uptimeMillis()<deadline){image=reader.acquireLatestImage();if(image==null)SystemClock.sleep(15);}
    require(image!=null,"Cinematic actual EGL frame not delivered");
    try{
      int w=image.getWidth(),h=image.getHeight();int[] pixels=new int[w*h];
      Image.Plane plane=image.getPlanes()[0];ByteBuffer bytes=plane.getBuffer();
      int lit=0,peak=0;long light=0;
      for(int y=0;y<h;y++)for(int x=0;x<w;x++){
        int at=y*plane.getRowStride()+x*plane.getPixelStride();
        int r=bytes.get(at)&255,g=bytes.get(at+1)&255,b=bytes.get(at+2)&255;
        pixels[y*w+x]=0xff000000|(r<<16)|(g<<8)|b;
        int v=Math.max(r,Math.max(g,b));if(v>35)lit++;peak=Math.max(peak,v);light+=v;
      }
      android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(pixels,w,h,android.graphics.Bitmap.Config.ARGB_8888);
      try(java.io.FileOutputStream output=new java.io.FileOutputStream(file)){
        require(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,output),"sample PNG write");
      }catch(java.io.IOException error){throw new AssertionError("sample PNG",error);}
      finally{bitmap.recycle();}
      return new Picture(pixels,lit,peak,light/(double)pixels.length,w,h);
    }finally{image.close();}
  }
  static int differing(Picture a,Picture b){
    require(a.pixels.length==b.pixels.length,"same capture dimensions");
    int n=0;for(int i=0;i<a.pixels.length;i++)if(delta(a.pixels[i],b.pixels[i])>8)n++;return n;
  }
  private static int[] fidelityOptions(int[] basis,boolean giant,boolean film){
    int[] o=basis.clone();o[0]=2;o[1]=0;o[2]=2;o[3]=0;o[6]=0;o[15]=0;o[18]=1;o[13]=0;
    o[Density.KEY]=0;o[GroundShow.MODE]=GroundShow.ORIGINAL;
    o[GiantShow.KEY]=giant?4:0;o[GiantShow.SIZE]=1;o[GiantShow.MODE]=0;o[GiantShow.MASK]=0;
    o[CinematicStyle.MODE]=film?1:0;o[CinematicStyle.PALETTE]=0;return o;
  }
  private static Show fidelityShow(int[] o,float[] pose){
    Show show=new Show(o,pose,null);show.random.setSeed(781920);show.artRandom.setSeed(82);
    show.cityRandom.setSeed(218);show.next=Float.MAX_VALUE;return show;
  }
  // Native closer viewing changes only the projection, not the firework's
  // world position/size, seed or event timeline; both samples use the same camera.
  static void willowNear(Lens lens,ImageReader screen,ImageReader video,int[] basis,
      java.io.File dir,java.util.function.Consumer<String> stage){
    final float[] phases={.17f,.31f,.69f,.86f};
    Picture[][] old=new Picture[phases.length][2];
    final float fx=lens.fx*4,fy=lens.fy*4;
    for(boolean film:new boolean[]{false,true}){
      int[] o=fidelityOptions(basis,false,film);
      float[] pose=Show.upright(0,Show.elevation(o));
      Show show=fidelityShow(o,pose);
      Show.Shell shell=show.new Shell(0,0,0,0,450,1,2);show.shells.add(shell);
      checkedHorizon(lens,o,pose,lens.fx,lens.fy,SystemClock.elapsedRealtimeNanos());
      for(int i=0;i<phases.length;i++){
        int count=show.frame(shell.time+shell.life*phases[i],pose,fx,fy);
        require(count>0&&count<=70000,"near willow existing point budget");
        for(int k=0;k<2;k++){
          boolean second=k==1;String name="willow-near-"+(film?"cinema":"original")+"-"+i+(second?"-second":"-screen");
          checkedDraw(lens,second,show,count,SystemClock.elapsedRealtimeNanos());
          Picture pic=sampleImage(second?video:screen,new java.io.File(dir,name+".png"));
          require(pic.lit>0,"native near willow visible "+name);
          if(!film)old[i][k]=pic;
          else{
            require(lens.cinematicGlowUsed(second),"real near willow light layer "+name);
            float ratio=pic.lit/(float)Math.max(1,old[i][k].lit);
            // A regression guard against the previous severe late extinction.
            // The independent image reviewer judges actual fidelity and cooling.
            if(i>=2&&old[i][k].lit>40)require(ratio>=.60f,"near willow late marks lost "+name+" ratio="+ratio);
            stage.accept("fidelity near willow phase="+phases[i]+" target="+k+" litRatio="+ratio+
                " originalMean="+old[i][k].luminance+" cinemaMean="+pic.luminance);
          }
        }
      }
    }
  }
  private static float[] branchPixel(GiantShow g,int index,float now,float[] pose,float fx,float fy,int w,int h){
    float[] p=new float[3];
    if(!g.displayHead(index,now,p))return null;
    float depth=-(pose[2]*p[0]+pose[5]*p[1]+pose[8]*p[2]);if(depth<=5)return null;
    float x=fx*(pose[0]*p[0]+pose[3]*p[1]+pose[6]*p[2])/depth;
    float y=fy*(pose[1]*p[0]+pose[4]*p[1]+pose[7]*p[2])/depth;
    if(Math.abs(x)>.88f||Math.abs(y)>.88f)return null;
    return new float[]{(x+1)*w*.5f,(1-y)*h*.5f};
  }
  private static int[] isolatedBranches(GiantShow g,float[] pose,float fx,float fy,int w,int h){
    float now=g.burst+g.life*.31f;float[][] points=new float[g.count][];
    for(int i=0;i<g.count;i++)points[i]=branchPixel(g,i,now,pose,fx,fy,w,h);
    float[] separation=new float[g.count];java.util.List<Integer> candidates=new java.util.ArrayList<>();
    for(int i=0;i<g.count;i++){
      if(points[i]==null||!CinematicStyle.relightBranch(i,g.seed[i]))continue;
      float min=Float.MAX_VALUE;
      for(int j=0;j<g.count;j++)if(i!=j&&points[j]!=null){
        float dx=points[i][0]-points[j][0],dy=points[i][1]-points[j][1];
        min=Math.min(min,dx*dx+dy*dy);
      }
      separation[i]=min;candidates.add(i);
    }
    // Select by geometry and fixed ID before any pixels are read, never by
    // brightness. Multiple well-separated tracked living branch heads.
    candidates.sort((i,j)->{int cmp=Float.compare(separation[j],separation[i]);return cmp!=0?cmp:Integer.compare(i,j);});
    int n=Math.min(8,candidates.size());require(n>=2,"visible deterministic tracked crown subset");
    int[] selected=new int[n];for(int i=0;i<n;i++)selected[i]=candidates.get(i);return selected;
  }
  private static float roi(Picture pic,float[] position){
    if(position==null)return Float.NaN;
    int x=Math.round(position[0]),y=Math.round(position[1]);float[] best=new float[5];
    if(x<4||y<4||x>=pic.width-4||y>=pic.height-4)return Float.NaN;
    for(int j=y-3;j<=y+3;j++)for(int i=x-3;i<=x+3;i++){
      int rgb=pic.pixels[j*pic.width+i];
      float value=Math.max(rgb>>16&255,Math.max(rgb>>8&255,rgb&255));
      for(int k=0;k<best.length;k++)if(value>best[k]){float old=best[k];best[k]=value;value=old;}
    }
    float sum=0;for(float v:best)sum+=v;return sum/best.length;
  }
  static void crownPulse(Lens lens,ImageReader screen,ImageReader video,int[] basis,
      java.io.File dir,java.util.function.Consumer<String> stage){
    float[] phases={.23f,.25f,.27f,.29f,.31f,.33f,.35f,.37f,.39f};
    float[] pose=Show.upright(0,GiantShow.PITCH);float fx=lens.fx,fy=lens.fy;
    int[] originalOpts=fidelityOptions(basis,true,false);
    Show original=fidelityShow(originalOpts,pose);original.frame(0,pose,fx,fy);
    GiantShow g=original.giant;int[] ids=isolatedBranches(g,pose,fx,fy,screen.getWidth(),screen.getHeight());
    float[][][] metric=new float[2][phases.length][ids.length],secondMetric=new float[2][phases.length][ids.length];
    for(float[][] target:secondMetric)for(float[] values:target)java.util.Arrays.fill(values,Float.NaN);
    try(java.io.PrintWriter csv=new java.io.PrintWriter(new java.io.File(dir,"crown-tracked-roi.csv"),"UTF-8")){
      csv.println("mode,target,phase,branch_id,projected_x,projected_y,top5_peak_mean");
      for(int mode=0;mode<2;mode++){
        boolean film=mode==1;
        int[] o=fidelityOptions(basis,true,film);
        Show show=film?fidelityShow(o,pose):original;
        if(film)show.frame(0,pose,fx,fy);
        GiantShow event=show.giant;
        require(event.distance==g.distance&&event.radius==g.radius&&event.life==g.life&&
            java.util.Arrays.equals(event.coords,g.coords)&&java.util.Arrays.equals(event.seed,g.seed),
            "crown pulse same event geometry and seed");
        checkedHorizon(lens,o,pose,fx,fy,SystemClock.elapsedRealtimeNanos());
        for(int i=0;i<phases.length;i++){
          float time=event.burst+event.life*phases[i];
          int count=show.frame(time,pose,fx,fy);require(count>0&&count<=70000,"crown pulse point budget");
          for(int k=0;k<2;k++){
            if(k==1&&i!=2&&i!=4&&i!=6)continue;boolean second=k==1;
            String name="crown-pulse-"+(film?"cinema":"original")+"-"+i+(second?"-second":"-screen");
            checkedDraw(lens,second,show,count,SystemClock.elapsedRealtimeNanos());
            if(film)require(lens.cinematicGlowUsed(second),"actual tracked crown glow");
            Picture pic=sampleImage(second?video:screen,new java.io.File(dir,name+".png"));
            for(int j=0;j<ids.length;j++){
              float[] point=branchPixel(event,ids[j],time,pose,fx,fy,pic.width,pic.height);
              float val=roi(pic,point);
              if(k==0)metric[mode][i][j]=val;
              else secondMetric[mode][i][j]=val;
              csv.printf(java.util.Locale.ROOT,"%s,%s,%.2f,%d,%.3f,%.3f,%.3f%n",
                  film?"cinema":"original",second?"second":"screen",phases[i],ids[j],
                  point==null?Float.NaN:point[0],point==null?Float.NaN:point[1],val);
            }
          }
        }
      }
      int strongerPeaks=0,valid=0,secondValid=0;
      for(int j=0;j<ids.length;j++){
        float[] cinema=new float[phases.length],normal=new float[phases.length];
        boolean finite=true;
        for(int i=0;i<phases.length;i++){
          cinema[i]=metric[1][i][j];normal[i]=metric[0][i][j];
          finite&=Float.isFinite(cinema[i])&&Float.isFinite(normal[i]);
        }
        int peak=3;for(int i=4;i<=5;i++)if(cinema[i]>cinema[peak])peak=i;
        float before=Math.max(cinema[1],cinema[2]),after=Math.max(cinema[6],cinema[7]);
        float oldBefore=Math.max(normal[1],normal[2]),oldAfter=Math.max(normal[6],normal[7]);
        float filmNeighbor=Math.max(before,after),oldNeighbor=Math.max(oldBefore,oldAfter);
        float filmProm=cinema[peak]-filmNeighbor,oldProm=normal[peak]-oldNeighbor;
        // Compare temporal prominence at the same phase with the original's
        // matched neighbors, not just a brighter coincident pixel. The normalized
        // margin additionally rejects an unchanged old peak under constant gain.
        float relativeMargin=cinema[peak]/(filmNeighbor+1)-normal[peak]/(oldNeighbor+1);
        if(finite){
          valid++;
          if(filmProm>1.5f&&filmProm-oldProm>1.5f&&relativeMargin>.02f&&cinema[peak]>normal[peak]+1)
            strongerPeaks++;
        }
        float prev0=secondMetric[0][2][j],mid0=secondMetric[0][4][j],after0=secondMetric[0][6][j];
        float prev1=secondMetric[1][2][j],mid1=secondMetric[1][4][j],after1=secondMetric[1][6][j];
        boolean secondFinite=Float.isFinite(prev0)&&Float.isFinite(mid0)&&Float.isFinite(after0)&&
            Float.isFinite(prev1)&&Float.isFinite(mid1)&&Float.isFinite(after1);
        if(secondFinite)secondValid++;
        stage.accept("fidelity crown tracked branch="+ids[j]+" original="+java.util.Arrays.toString(normal)+
            " cinema="+java.util.Arrays.toString(cinema)+" matchedPeakPhase="+phases[peak]+
            " filmProm="+filmProm+" originalProm="+oldProm+" normalizedMargin="+relativeMargin+
            " valid="+finite+" secondValid="+secondFinite+" secondOriginal="+prev0+":"+mid0+":"+after0+
            " secondFilm="+prev1+":"+mid1+":"+after1);
      }
      stage.accept("fidelity crown matched local peaks="+strongerPeaks+"/"+valid+
          " selected="+ids.length+" second valid="+secondValid+"/"+ids.length);
      require(valid>=2&&secondValid>=2&&strongerPeaks>0,"no stronger matched tracked crown peak in actual pixels");
    }catch(java.io.IOException error){throw new AssertionError("tracked branch CSV",error);}
  }
  static void cinematicSamples(java.io.File dir,java.util.function.Consumer<String> stage){
    require(dir.mkdirs()||dir.isDirectory(),"create synthetic sample directory");
    final int w=420,h=560;
    ImageReader screen=ImageReader.newInstance(w,h,PixelFormat.RGBX_8888,3),video=null;
    Lens lens=null;
    try{
      int[] basis=Options.def.clone();basis[8]=0;basis[9]=0;basis[10]=0;
      basis[HorizonMask.KEY]=HorizonMask.OFF;basis[Quality.KEY]=Quality.STANDARD;
      lens=new Lens(screen.getSurface(),w,h,w,h,0,160,basis);
      video=ImageReader.newInstance(lens.vw,lens.vh,PixelFormat.RGBX_8888,3);
      lens.record=lens.window(video.getSurface());
      camera(lens,Color.rgb(3,5,9),0,0,false);
      for(boolean giant:new boolean[]{false,true}){
        Picture[][] original=new Picture[3][2];int changed=0;
        for(boolean film:new boolean[]{false,true}){
          int[] o=basis.clone();o[0]=2;o[1]=0;o[2]=2;o[3]=0;o[6]=0;o[15]=0;o[18]=1;o[13]=0;
          o[Density.KEY]=0;o[GroundShow.MODE]=GroundShow.ORIGINAL;
          o[GiantShow.KEY]=giant?4:0;o[GiantShow.SIZE]=1;o[GiantShow.MODE]=0;o[GiantShow.MASK]=0;
          o[CinematicStyle.MODE]=film?1:0;o[CinematicStyle.PALETTE]=0;
          String prefix=(giant?"crown":"willow")+"-"+(film?"cinema":"original");
          float[] pose=Show.upright(0,giant?GiantShow.PITCH:Show.elevation(o));
          Show show=new Show(o,pose,null);show.random.setSeed(781920);show.artRandom.setSeed(82);
          show.cityRandom.setSeed(218);show.next=Float.MAX_VALUE;
          float burst,life;
          if(giant){show.frame(0,pose,lens.fx,lens.fy);burst=show.giant.burst;life=show.giant.life;}
          else{Show.Shell shell=show.new Shell(0,0,0,0,450,1,2);show.shells.add(shell);burst=shell.time;life=shell.life;}
          checkedHorizon(lens,o,pose,lens.fx,lens.fy,SystemClock.elapsedRealtimeNanos());
          float[] moments={.17f,.31f,.69f};
          for(int i=0;i<moments.length;i++){
            int count=show.frame(burst+moments[i]*life,pose,lens.fx,lens.fy);
            require(count>50&&count<=70000,"actual sample point budget "+prefix);
            for(int k=0;k<2;k++){
              boolean recording=k==1;String name=prefix+"-"+i+(recording?"-second":"-screen");
              checkedDraw(lens,recording,show,count,SystemClock.elapsedRealtimeNanos());
              Picture pic=sampleImage(recording?video:screen,new java.io.File(dir,name+".png"));
              require(pic.lit>30,"actual virtual display empty "+name);
              stage.accept("cinema sample "+name+" points="+count+" lit="+pic.lit+" peak="+pic.peak+
                  " mean="+String.format(java.util.Locale.ROOT,"%.3f",pic.luminance)+" glow="+(film&&lens.cinematicGlowUsed(recording))+
                  " path="+(film?lens.cinematicGlowMode(recording):"direct"));
              if(film)require(lens.cinematicGlowUsed(recording),"Actual style sample did not exercise glow layer: "+name);
              if(!film)original[i][k]=pic;
              else {int diff=differing(original[i][k],pic);stage.accept("cinema pair "+name+" changed="+diff);if(diff>20)changed++;}
            }
          }
        }
        require(changed>=3,"actual cinematic comparison unchanged "+(giant?"crown":"willow")+" "+changed);
      }
      stage.accept("cinema fidelity native near willow");
      willowNear(lens,screen,video,basis,dir,stage);
      stage.accept("cinema fidelity tracked crown time series");
      crownPulse(lens,screen,video,basis,dir,stage);
      // The guard is mathematical and actual pixels: a dense projected group
      // with alpha below the legacy cutoff must still visibly contribute.
      int[] dense=basis.clone();dense[CinematicStyle.MODE]=1;
      Show smoke=new Show(dense,Show.upright(0,0),null);
      for(int i=0;i<300;i++)smoke.smokePoints.put(0).put(0).put(.16f).put(1).put(1).put(1).put(.1f).put(0);
      smoke.smokeCount=smoke.cinema.capSmoke(smoke.smokePoints,300,0,1);smoke.smokePoints.flip();smoke.points.flip();
      require(smoke.smokeCount==CinematicStyle.MAX_LOCAL_SMOKE&&smoke.smokePoints.get(6)>.003f,
          "dense smoke thinned locally, retains visible alpha without raising cap");
      for(boolean recording:new boolean[]{false,true}){
        ImageReader reader=recording?video:screen;String target=recording?"second":"screen";
        checkedDraw(lens,recording,null,0,0);Picture background=sampleImage(reader,new java.io.File(dir,"dense-smoke-background-"+target+".png"));
        checkedDraw(lens,recording,smoke,0,0);Picture densePic=sampleImage(reader,new java.io.File(dir,"dense-smoke-"+target+".png"));
        require(densePic.lit>0&&densePic.pixels.length==background.pixels.length,"dense cinematic smoke visible on "+target);
        float maxAlpha=0;
        for(int i=0;i<densePic.pixels.length;i++)for(int shift:new int[]{0,8,16}){
          int base=background.pixels[i]>>shift&255,value=densePic.pixels[i]>>shift&255;
          if(base<250)maxAlpha=Math.max(maxAlpha,(value-base)/(float)(255-base));
        }
        // Allow a narrow 8-bit blend/readback tolerance, but not cumulative
        // over-exposure of the original source-over 0.55 bound.
        require(maxAlpha>.10f&&maxAlpha<=.575f,"actual white smoke opacity cap "+target+" "+maxAlpha);
        stage.accept("cinema sample dense smoke "+target+" peak="+densePic.peak+" lit="+densePic.lit+" measuredAlpha="+maxAlpha);
      }
    }finally{if(lens!=null)lens.close();if(video!=null)video.close();screen.close();}
  }
  static void run(java.util.function.Consumer<String> stage){
    stage.accept("foreground:create screen");
    // Production Lens chooses RGB888 EGL (native RGBX on AOSP), not alpha.
    ImageReader screen=ImageReader.newInstance(N,N,PixelFormat.RGBX_8888,3),video=null;Lens lens=null;
    try{
      int[] opts=Options.def.clone();opts[8]=0;opts[9]=0;opts[10]=0;opts[HorizonMask.KEY]=HorizonMask.AUTO;opts[Quality.KEY]=Quality.LOW;
      float[] pose=Show.upright(0,0);
      stage.accept("foreground:create primary Lens");
      lens=new Lens(screen.getSurface(),N,N,N,N,0,110,opts);
      stage.accept("foreground:create second EGL target");
      video=ImageReader.newInstance(lens.vw,lens.vh,PixelFormat.RGBX_8888,3);lens.record=lens.window(video.getSurface());
      Show show=new Show(opts,pose,null);
      // Both lights and smoke use the actual shaders, e.g. custom text, city,
      // regular fireworks and trails all enter the very same point buffer.
      for(int[] xy:COORDS){float x=2f*xy[0]/N-1,y=1-2f*xy[1]/N;
        show.points.put(x).put(y).put(.13f).put(1).put(1).put(1).put(0).put(0);
        show.smokePoints.put(x).put(y).put(.16f).put(1).put(.2f).put(.1f).put(.45f).put(0);
      }
      show.points.flip();show.smokePoints.flip();show.smokeCount=COORDS.length;
      // Dark sky and bright wall: the original brightness-based reference
      // cannot reliably restore it, while black branches still contain holes.
      for(int[] colors:new int[][]{{Color.rgb(3,5,9),Color.rgb(115,86,45),Color.rgb(0,0,0)},
                                  {Color.rgb(116,146,180),Color.rgb(150,140,125),Color.rgb(45,72,35)}}){
        stage.accept("foreground:camera "+Integer.toHexString(colors[0]));
        camera(lens,colors[0],colors[1],colors[2],true);
        stage.accept("foreground:active mask");
        lens.skyResult=null;lens.nextMask=0;
        activeMask(lens,opts,pose);
        stage.accept("foreground:screen baseline");
        checkedDraw(lens,false,null,0,0);int[] base=read(screen);
        require(delta(base[0],base[3])>12&&delta(base[1],base[2])>4,"fixture differs: "+java.util.Arrays.toString(base));
        stage.accept("foreground:second EGL baseline");
        checkedDraw(lens,true,null,0,SystemClock.elapsedRealtimeNanos());int[] baseVideo=read(video);
        stage.accept("foreground:screen and second EGL AUTO");
        checkedDraw(lens,false,show,COORDS.length,0);compare(base,read(screen),true,"screen AUTO");
        checkedDraw(lens,true,show,COORDS.length,SystemClock.elapsedRealtimeNanos());compare(baseVideo,read(video),true,"second EGL target AUTO");
        stage.accept("cinema glow layer AUTO camera/matte regression");
        int[] filmOpts=opts.clone();filmOpts[CinematicStyle.MODE]=1;filmOpts[Quality.KEY]=Quality.STANDARD;
        Show film=new Show(filmOpts,pose,null);
        java.nio.FloatBuffer sourceLights=show.points.duplicate();sourceLights.position(0);
        java.nio.FloatBuffer sourceSmoke=show.smokePoints.duplicate();sourceSmoke.position(0);
        film.points.put(sourceLights).flip();film.smokePoints.put(sourceSmoke).flip();film.smokeCount=show.smokeCount;
        checkedDraw(lens,false,film,COORDS.length,0);
        require(lens.cinematicGlowUsed(false),"Expected actual isolated screen glow: "+lens.cinematicGlowMode(false));
        compare(base,read(screen),true,"cinematic screen AUTO");
        checkedDraw(lens,true,film,COORDS.length,SystemClock.elapsedRealtimeNanos());
        require(lens.cinematicGlowUsed(true),"Expected actual isolated second-target glow: "+lens.cinematicGlowMode(true));
        compare(baseVideo,read(video),true,"cinematic second EGL target AUTO");
        stage.accept("cinema glow verified screen="+lens.cinematicGlowMode(false)+" second="+lens.cinematicGlowMode(true));
        checkedDraw(lens,false,null,0,0);int[] clean=read(screen);
        checkedDraw(lens,true,null,0,SystemClock.elapsedRealtimeNanos());int[] cleanVideo=read(video);
        for(int k=0;k<base.length;k++)
          require(delta(base[k],clean[k])<=3&&delta(baseVideo[k],cleanVideo[k])<=3,"camera-only pixels after glow are unchanged");
        stage.accept("foreground:mixed ground and air");
        // Simulate a verified patch only under the first particle. Aerial
        // particles still cannot draw through that patch or the adjacent wall.
        for(int y=68;y<=92;y++)for(int x=30;x<=54;x++)
          lens.active.pixels.put((y*N+x)*4+3,(byte)GroundPlane.FLOOR);
        lens.uploaded=null;lens.groundSample=lens.active;
        show.groundPoints=1;show.groundSmoke=1;
        checkedDraw(lens,false,show,COORDS.length,0);
        int[] mixed=read(screen);
        require(delta(base[0],mixed[0])>45&&delta(base[1],mixed[1])<=7&&delta(base[3],mixed[3])>45,"ground and air screen");
        checkedDraw(lens,true,show,COORDS.length,SystemClock.elapsedRealtimeNanos());
        mixed=read(video);
        require(delta(baseVideo[0],mixed[0])>45&&delta(baseVideo[1],mixed[1])<=7&&delta(baseVideo[3],mixed[3])>45,"ground and air encoder");
        show.groundPoints=show.groundSmoke=0;
        stage.accept("foreground:screen OFF");
        opts[HorizonMask.KEY]=HorizonMask.OFF;checkedHorizon(lens,opts,pose,lens.fx,lens.fy,SystemClock.elapsedRealtimeNanos());
        checkedDraw(lens,false,show,COORDS.length,0);compare(base,read(screen),false,"screen OFF");
        opts[HorizonMask.KEY]=HorizonMask.AUTO;
      }
      stage.accept("foreground:ascent");
      ascent(lens,screen,video,opts);
      stage.accept("foreground:giant");
      giant(lens,screen,video,opts);
      stage.accept("foreground:resize");
      // Frame geometry changes invalidate old results before the worker returns.
      lens.resizeScreen(N,N,90,opts,false);
      require(lens.active==null&&lens.skyResult==null,"rotation retained stale matte");
    }finally{
      stage.accept("foreground:close EGL and ImageReaders");
      if(lens!=null)lens.close();if(video!=null)video.close();screen.close();
    }
  }
}
