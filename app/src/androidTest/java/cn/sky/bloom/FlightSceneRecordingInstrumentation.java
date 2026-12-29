package cn.sky.bloom;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.*;
import android.net.Uri;
import android.os.SystemClock;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import static android.opengl.GLES20.*;

/** Real encoded fictional scene, using the same actual FlightSceneRenderer and recorder as Activity.
 * Fixed synthetic clock proves the 30s composition and real media, not wall-clock handset FPS.
 */
final class FlightSceneRecordingInstrumentation {
  private static final int FRAMES=900,GRID=5,PATCH=8;
  private static final int[] KEYS={90,198,430,690,810};
  private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
  private static final class Shot {
    final int frame;
    final int[] rgb;
    Shot(int frame,int[] rgb){this.frame=frame;this.rgb=rgb;}
  }
  private static final class Result{
    final FlightRecorderState.Snapshot state;final Uri uri;
    Result(FlightRecorderState.Snapshot s,Uri uri){state=s;this.uri=uri;}
  }
  /** Samples actual FBO pixels before the identical texture is blitted to MediaCodec. */
  private static int[] readGl(int width,int height){
    int[] v=new int[GRID*GRID*3];ByteBuffer b=ByteBuffer.allocateDirect(PATCH*PATCH*4);
    int at=0;
    for(int y=0;y<GRID;y++)for(int x=0;x<GRID;x++){
      int px=(int)((x+.5)*width/GRID)-PATCH/2,py=(int)((y+.5)*height/GRID)-PATCH/2;
      b.clear();glReadPixels(px,py,PATCH,PATCH,GL_RGBA,GL_UNSIGNED_BYTE,b);
      int r=0,g=0,blue=0;for(int j=0;j<PATCH*PATCH;j++){r+=b.get(j*4)&255;g+=b.get(j*4+1)&255;blue+=b.get(j*4+2)&255;}
      v[at++]=r/(PATCH*PATCH);v[at++]=g/(PATCH*PATCH);v[at++]=blue/(PATCH*PATCH);
    }
    check(glGetError()==GL_NO_ERROR,"actual scene framebuffer readback");return v;
  }
  private static int[] readBitmap(Bitmap b){
    int[] v=new int[GRID*GRID*3];int at=0,w=b.getWidth(),h=b.getHeight();
    for(int y=0;y<GRID;y++)for(int x=0;x<GRID;x++){
      int px=(int)((x+.5)*w/GRID)-PATCH/2,py=h-(int)((y+.5)*h/GRID)-PATCH/2;
      int r=0,g=0,blue=0;for(int j=0;j<PATCH;j++)for(int i=0;i<PATCH;i++){
        int c=b.getPixel(px+i,py+j);r+=(c>>>16)&255;g+=(c>>>8)&255;blue+=c&255;}
      v[at++]=r/(PATCH*PATCH);v[at++]=g/(PATCH*PATCH);v[at++]=blue/(PATCH*PATCH);
    }
    return v;
  }
  private static double difference(int[] a,int[] b){double d=0;for(int i=0;i<a.length;i++)d+=Math.abs(a[i]-b[i]);return d/a.length;}
  private static int peak(int[] a){int p=0;for(int k:a)p=Math.max(k,p);return p;}
  private static void verifyVideo(Context app,Uri uri,boolean portrait,List<Shot> expected)throws Exception{
    MediaExtractor ex=new MediaExtractor();
    try{
      ex.setDataSource(app,uri,null);check(ex.getTrackCount()==2,"actual video and AAC only");
      int track=FlightRecordingInstrumentation.findTrack(ex,"video/");MediaFormat fmt=ex.getTrackFormat(track);
      check(fmt.getInteger(MediaFormat.KEY_WIDTH)==(portrait?1080:1920)&&fmt.getInteger(MediaFormat.KEY_HEIGHT)==(portrait?1920:1080),"actual scene clip dimensions");
      ex.selectTrack(track);int frames=0;long first=-1,last=-1;
      while(ex.getSampleTime()>=0){long t=ex.getSampleTime();if(first<0)first=t;
        check(t>last&&Math.abs(t-first-(long)frames*1_000_000/30)<=2000,"scene frame PTS "+frames);
        frames++;last=t;ex.advance();
      }
      check(frames==FRAMES&&Math.abs(last-first+33333-30_000_000)<=2000,"exact 900 scene frames/30 seconds");
    }finally{ex.release();}
    MediaMetadataRetriever md=new MediaMetadataRetriever();
    try{
      md.setDataSource(app,uri);double maxChange=0,maxError=0;int maxColor=0;
      for(int i=0;i<expected.size();i++){
        Shot shot=expected.get(i);Bitmap frame=md.getFrameAtTime(shot.frame*1_000_000L/30,MediaMetadataRetriever.OPTION_CLOSEST);
        check(frame!=null,"decode actual scenic frame "+shot.frame);
        try{check(frame.getWidth()==(portrait?1080:1920)&&frame.getHeight()==(portrait?1920:1080),"decoded dimensions");
          int[] read=readBitmap(frame);double error=difference(shot.rgb,read);maxError=Math.max(maxError,error);
          // H.264 chroma/quantization error is bounded; offscreen scene only, no Android overlay.
          check(error<=22,"recorded pixel samples diverge from actual UI-free scene: "+error);
          maxColor=Math.max(maxColor,peak(read));
          if(i>0)maxChange=Math.max(maxChange,difference(shot.rgb,expected.get(i-1).rgb));
        }finally{frame.recycle();}
      }
      check(maxChange>2&&maxColor>35,"decoded world/flower frames stay static or blank: "+maxChange+" "+maxColor);
      android.util.Log.i("SkyBloom","Actual flight video sampled "+expected.size()+" key frames, max RGB error "+maxError);
    }finally{md.release();}
  }
  private static final class Signal{long onset=-1,frames;int peak;}
  private static Signal pcm(Mix mix){
    Signal s=new Signal();short[] block=new short[2048];int n=30*Mix.RATE;
    for(int pos=0;pos<n;pos+=1024){int count=Math.min(1024,n-pos);mix.render(pos,count,block);
      for(int i=0;i<count;i++){int value=Math.max(Math.abs((int)block[2*i]),Math.abs((int)block[2*i+1]));
        s.peak=Math.max(s.peak,value);if(value>512&&s.onset<0)s.onset=(long)(pos+i)*1_000_000/Mix.RATE;
      }s.frames+=count;
    }
    return s;
  }
  private static Signal decodeAudio(Context app,Uri uri)throws Exception{
    MediaExtractor ex=new MediaExtractor();MediaCodec decoder=null;
    try{
      ex.setDataSource(app,uri,null);int track=FlightRecordingInstrumentation.findTrack(ex,"audio/");MediaFormat f=ex.getTrackFormat(track);
      check(f.getInteger(MediaFormat.KEY_SAMPLE_RATE)==Mix.RATE&&f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==2,"scene AAC stereo/sample rate");
      ex.selectTrack(track);decoder=MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));decoder.configure(f,null,null,0);decoder.start();
      MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();Signal s=new Signal();boolean fed=false,done=false;
      long deadline=SystemClock.elapsedRealtime()+60_000;
      while(!done){
        check(SystemClock.elapsedRealtime()<deadline,"scene AAC decode timeout");
        int input=fed?-1:decoder.dequeueInputBuffer(5000);
        if(input>=0){ByteBuffer b=decoder.getInputBuffer(input);check(b!=null,"audio input");b.clear();int n=ex.readSampleData(b,0);
          if(n<0){fed=true;decoder.queueInputBuffer(input,0,0,30_000_000,MediaCodec.BUFFER_FLAG_END_OF_STREAM);}
          else{decoder.queueInputBuffer(input,0,n,ex.getSampleTime(),0);ex.advance();}
        }
        int output=decoder.dequeueOutputBuffer(info,5000);
        if(output==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
          MediaFormat actual=decoder.getOutputFormat();check(actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==2&&actual.getInteger(MediaFormat.KEY_SAMPLE_RATE)==Mix.RATE,"decoded scene PCM layout");
          if(actual.containsKey(MediaFormat.KEY_PCM_ENCODING))check(actual.getInteger(MediaFormat.KEY_PCM_ENCODING)==AudioFormat.ENCODING_PCM_16BIT,"decoded PCM16");
        }else if(output>=0){
          try{
            if(info.size>0){ByteBuffer b=decoder.getOutputBuffer(output);check(b!=null,"audio PCM");b.order(ByteOrder.nativeOrder());b.position(info.offset);b.limit(info.offset+info.size);int n=0;
              while(b.remaining()>=4){int value=Math.max(Math.abs((int)b.getShort()),Math.abs((int)b.getShort()));s.peak=Math.max(s.peak,value);
                if(value>512&&s.onset<0)s.onset=info.presentationTimeUs+(long)n*1_000_000/Mix.RATE;n++;}s.frames+=n;
            }
            done=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
          }finally{decoder.releaseOutputBuffer(output,false);}
        }
      }
      return s;
    }finally{if(decoder!=null){try{decoder.stop();}finally{decoder.release();}}ex.release();}
  }

  static void verifyRealtimeAudio(Context app,Uri row,Mix reference,Consumer<String> stage)throws Exception{
    Signal expected=pcm(reference);
    stage.accept("actual replay SFX reference frames="+expected.frames+" rate="+Mix.RATE+" onsetUs="+expected.onset+" peak="+expected.peak);
    Signal decoded=decodeAudio(app,row);
    check(expected.peak>512&&expected.onset>=0,"no SFX in actual replay reference");
    check(decoded.peak>512&&decoded.onset>=0&&Math.abs(decoded.onset-expected.onset)<=120_000,"actual VFR AAC/scene first SFX sync");
    check(Math.abs(decoded.frames-30L*Mix.RATE)<=3*1024,"actual VFR AAC decoded duration");
    stage.accept("actual VFR SFX expected/decoded first onset us "+expected.onset+"/"+decoded.onset+" PCM frames "+decoded.frames);
  }
  /** Verify a specific fixed decorative platform projects to the expected pixels from
   * two viewer positions, compared to the actual sky-only pass in the same GL context. */
  private static void verifyLandmarkPass(){
    try(FlightRecordingInstrumentation.Gl gl=new FlightRecordingInstrumentation.Gl()){
      int[] opt=Options.def.clone();opt[6]=0;opt[Quality.KEY]=Quality.LOW;
      Flight f=new Flight(opt);f.select(Flight.MANUAL);f.yaw=f.pitch=f.bank=0;f.north=0;f.altitude=28;
      FlightSceneRenderer renderer=new FlightSceneRenderer(f.scene);BaySky background=new BaySky();
      FlightWorld.Landmark platform=f.scene.landmark("platform.west");
      int previousX=-1;
      for(float offset:new float[]{0,35}){
        f.east=offset;f.advanceTo(0,0,0,0,0);
        f.render(1);float[] m=f.show.m;
        float x=(float)(platform.center.east-f.east),y=(float)(platform.center.north-f.north),z=(float)(platform.center.up-f.altitude);
        float depth=-(m[2]*x+m[5]*y+m[8]*z);
        int px=Math.round(64*(1+f.show.fx*(m[0]*x+m[3]*y+m[6]*z)/depth));
        int py=Math.round(64*(1+f.show.fy*(m[1]*x+m[4]*y+m[7]*z)/depth));
        check(px>=4&&px<124&&py>=4&&py<124,"visible fixed platform projection");
        if(previousX>=0)check(px<previousX-5,"world landmark shifts left with virtual viewer translation");
        previousX=px;
        glViewport(0,0,128,128);glClear(GL_COLOR_BUFFER_BIT);background.draw(f);
        ByteBuffer before=ByteBuffer.allocateDirect(8*8*4);glReadPixels(px-4,py-4,8,8,GL_RGBA,GL_UNSIGNED_BYTE,before);
        renderer.draw(f,128,128);ByteBuffer after=ByteBuffer.allocateDirect(8*8*4);glReadPixels(px-4,py-4,8,8,GL_RGBA,GL_UNSIGNED_BYTE,after);
        int changed=0;for(int i=0;i<64;i++)if(Math.abs((after.get(i*4)&255)-(before.get(i*4)&255))>12||
            Math.abs((after.get(i*4+1)&255)-(before.get(i*4+1)&255))>12||
            Math.abs((after.get(i*4+2)&255)-(before.get(i*4+2)&255))>12)changed++;
        check(changed>=2,"fixed platform actually visible at projected pixels: "+changed);
        ForegroundInstrumented.assertVertexArraysIdle("fixed platform actual GL");
      }
    }catch(java.io.IOException e){throw new AssertionError("landmark EGL fixture",e);}
  }
  private static void runClip(Context app,boolean portrait,Consumer<String> stage)throws Exception{
    int[] opt=Options.def.clone();opt[6]=2;opt[Quality.KEY]=Quality.LOW;
    Sound sound=new Sound(app,opt);Flight f=new Flight(opt);f.show.sound=sound;f.show.audioOffset=0;
    int sw=portrait?72:128,sh=portrait?128:72;AtomicLong clock=new AtomicLong(101);
    CountDownLatch done=new CountDownLatch(1);AtomicReference<Result> output=new AtomicReference<>();ArrayList<Shot> shots=new ArrayList<>();
    Signal expected=null;int[] counted={0,0};int[] seen={0};FlightRecorder recorder=null;
    AtomicReference<Throwable> renderFailure=new AtomicReference<>();
    try(FlightRecordingInstrumentation.Gl gl=new FlightRecordingInstrumentation.Gl()){
      FlightSceneRenderer renderer=new FlightSceneRenderer(f.scene);
      recorder=new FlightRecorder(app,(s,uri)->{if(s.phase==FlightRecorderState.Phase.SAVED||s.phase==FlightRecorderState.Phase.FAILED||s.phase==FlightRecorderState.Phase.CANCELLED){output.set(new Result(s,uri));done.countDown();}},clock::get);
      try{
      check(recorder.start(sw,sh,sound,0,FRAMES)>0,"scene recorder preparation: "+recorder.startEvidence());
      stage.accept(portrait?"scene:portrait 900 frames":"scene:landscape 900 frames");
      for(int frame=0;frame<FRAMES;frame++){
        clock.set(101+(frame*1_000_000_000L+29)/30);
        boolean drew=recorder.draw(sw,sh,(w,h,dt)->{
          try{int i=seen[0]++;check(dt==(i==0?0:1f/30),"one scene callback per frame");
          f.advanceTo(i*1_000_000L/30,0,0,0,0);
          int count=renderer.draw(f,w,h);if(count>10)counted[0]++;
          counted[1]=renderer.landmarkCount;check(counted[1]>30,"fixed landmark draw pass");
          for(int k:KEYS)if(k==i){shots.add(new Shot(i,readGl(w,h)));ForegroundInstrumented.assertVertexArraysIdle("actual scene FBO");}
          }catch(RuntimeException|AssertionError e){renderFailure.set(e);throw e;}
        });
        check(drew,"actual scene frame "+frame+" "+recorder.snapshot().reason+" "+renderFailure.get());
        check(seen[0]==frame+1,"no duplicate scene ticks");
      }
      check(!recorder.rendering()&&recorder.snapshot().frames==FRAMES,"auto stop exact 900 frames");
      check(shots.size()==KEYS.length&&counted[0]>=750&&counted[1]>30,"scene composition coverage");
      Mix copy=FlightRecorder.copyAudio(sound,0,30*Mix.RATE);expected=pcm(copy);
      check(expected.peak>512&&expected.onset>=0,"actual scheduled SFX audible");
      stage.accept("scene:save and decode");
      check(done.await(180,TimeUnit.SECONDS),"actual scene save timeout");
      }catch(Exception|AssertionError failure){
      if(recorder!=null){if(recorder.rendering())recorder.discard();recorder.cancel();}
      if(done.getCount()!=0)done.await(20,TimeUnit.SECONDS);
      Result orphan=output.get();if(orphan!=null&&orphan.uri!=null)app.getContentResolver().delete(orphan.uri,null,null);
      throw failure;
      }
    }finally{sound.close();}
    Result clip=output.get();
    check(clip!=null&&clip.state.phase==FlightRecorderState.Phase.SAVED&&clip.uri!=null,"actual scene save status "+(clip==null?"missing":clip.state.reason));
    try{
      verifyVideo(app,clip.uri,portrait,shots);Signal decoded=decodeAudio(app,clip.uri);
      check(Math.abs(decoded.frames-30L*Mix.RATE)<=3*1024,"decoded scene AAC duration");
      check(decoded.peak>512&&decoded.onset>=0&&Math.abs(decoded.onset-expected.onset)<=120_000,
        "actual SFX first onset/clip sync "+decoded.onset+" expected "+expected.onset);
      stage.accept("scene:actual decoded "+(portrait?"portrait":"landscape")+" frames, audio, anchors");
    }finally{app.getContentResolver().delete(clip.uri,null,null);}
  }
  static String run(Context app,Consumer<String> stage)throws Exception{
    Set<String> files=FlightRecordingInstrumentation.artifacts(app);Set<Long> rows=FlightRecordingInstrumentation.galleryRows(app);
    stage.accept("scene:fixed world landmark pixels");verifyLandmarkPass();
    runClip(app,false,stage);runClip(app,true,stage);
    check(files.equals(FlightRecordingInstrumentation.artifacts(app))&&rows.equals(FlightRecordingInstrumentation.galleryRows(app)),"scene clips no residual cache/gallery");
    return "\nSKYBLOOM_FPV_RUNTIME_SCENE_FILES_PASS actual shared FlightSceneRenderer 1920x1080+1080x1920 900 frames each / 30s; fixed world, actual pixel keyframes/UI-free FBO, decoded SFX sync and cleanup. Scripted scene clock; no handset FPS claim.\n";
  }
}
