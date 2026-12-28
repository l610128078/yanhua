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
