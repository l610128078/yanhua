package cn.sky.bloom;
import android.app.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.media.*;
import android.net.Uri;
import android.opengl.GLES20;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Actual software device's camera-free virtual Activity, GL surfaces, MediaCodec and gallery.
 * Four short saves complement (never replace) the original two real 30s VFR and two 900-CFR tests. */
final class FlightDualVisualQa {
 static void ck(boolean b,String name){if(!b)throw new AssertionError("dual actual: "+name);}
 static void waitFor(BooleanSupplier ok,long ms,String why){long end=SystemClock.uptimeMillis()+ms;
  while(SystemClock.uptimeMillis()<end){if(ok.getAsBoolean())return;SystemClock.sleep(70);}throw new AssertionError("timeout "+why);}
 static double[] state(FlightActivity a){
  final double[] x=new double[8];CountDownLatch latch=new CountDownLatch(1);
  a.observeDual((o,t,d,c,s,p,y,i)->{x[0]=o?1:0;x[1]=t;x[2]=d;x[3]=c;x[4]=s?1:0;x[5]=p?1:0;x[6]=y;x[7]=i;latch.countDown();});
  try{ck(latch.await(12,TimeUnit.SECONDS),"render owner reply");}catch(InterruptedException e){throw new AssertionError(e);}return x;
 }
 static View view(FlightActivity f,String d){return FlightP1ActivityQa.v(f,d);}
 static void click(Instrumentation i,FlightActivity f,String d){i.runOnMainSync(()->{View v=view(f,d);ck(v.isShown()&&v.performClick(),"real button "+d);});}
 static void gesture(Instrumentation i,View v,float sx,float sy,float dx,float dy){
  i.runOnMainSync(()->{
    int startX=v.getLeft(),startY=v.getTop();long down=SystemClock.uptimeMillis();
    float[] t=dx==0&&dy==0?new float[]{0,1}:new float[]{0,.5f,1,1};
    for(int n=0;n<t.length;n++){int a=n==0?MotionEvent.ACTION_DOWN:n==t.length-1?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE;
      MotionEvent e=MotionEvent.obtain(down,down+n,a,sx+startX-v.getLeft()+dx*t[n],sy+startY-v.getTop()+dy*t[n],0);
      try{ck(v.dispatchTouchEvent(e),"real touch receiver");}finally{e.recycle();}
    }
  });}
 static void tapPanel(Instrumentation i,FlightActivity f){final View[] p={null};i.runOnMainSync(()->p[0]=view(f,"小窗已显示"));gesture(i,p[0],p[0].getWidth()*.5f,p[0].getHeight()*.5f,0,0);}
 static void freeDrag(Instrumentation i,FlightActivity f){
   android.opengl.GLSurfaceView[] sky={null};i.runOnMainSync(()->sky[0]=locate(f.findViewById(android.R.id.content)));
   ck(sky[0]!=null,"sky present");gesture(i,sky[0],sky[0].getWidth()*.5f,sky[0].getHeight()*.5f,sky[0].getWidth()*.12f,sky[0].getHeight()*.1f);
 }
 static android.opengl.GLSurfaceView locate(View v){if(v instanceof android.opengl.GLSurfaceView)return (android.opengl.GLSurfaceView)v;
   if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int k=0;k<g.getChildCount();k++){android.opengl.GLSurfaceView t=locate(g.getChildAt(k));if(t!=null)return t;}}return null;}
 static Set<Long> rows(Context app,Set<Long> orig){Set<Long> n=new HashSet<>(FlightRecordingInstrumentation.galleryRows(app));n.removeAll(orig);return n;}
 static final int GRID=8;
 static final class Sample{
  int w,h,left,top,rw,rh,index;long ns,us;boolean observer,inset;int[] main,finalPixels;
  Sample(long n,long u,int width,int height,FlightDualRecordingUi.Bounds b){
   ns=n;us=u;w=width;h=height;left=Math.round(b.left*w);top=Math.round(b.top*h);rw=Math.round(b.right*w)-left;rh=Math.round(b.bottom*h)-top;
   ck(rw>=16&&rh>=16,"displayed panel texture");
  }
  int[] readGl(){
   ByteBuffer buf=ByteBuffer.allocateDirect(rw*rh*4);GLES20.glReadPixels(left,h-top-rh,rw,rh,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,buf);
   ck(GLES20.glGetError()==GLES20.GL_NO_ERROR,"real source readback");
   return grid((x,y,ch)->buf.get(((rh-1-y)*rw+x)*4+ch)&255);
  }
  interface Reader {int at(int x,int y,int ch);}
  int[] grid(Reader src){int[] sums=new int[GRID*GRID*3],num=new int[GRID*GRID];
   for(int y=1;y<rh-1;y+=3)for(int x=1;x<rw-1;x+=3){
    int k=(y*GRID/rh)*GRID+x*GRID/rw;for(int ch=0;ch<3;ch++)sums[3*k+ch]+=src.at(x,y,ch);num[k]++;
   }
   for(int k=0;k<num.length;k++)for(int ch=0;ch<3;ch++)sums[3*k+ch]/=Math.max(1,num[k]);return sums;
  }
  int[] decoded(Bitmap bmp){ck(bmp!=null&&bmp.getWidth()==w&&bmp.getHeight()==h,"original frame size");
   return grid((x,y,ch)->(bmp.getPixel(left+x,top+y)>>(16-8*ch))&255);}
  static double err(int[] x,int[] y){long n=0;for(int i=0;i<x.length;i++)n+=Math.abs(x[i]-y[i]);return n/(double)x.length;}
 }
 static final class Witness implements FlightActivity.DualWitness{
   final ArrayList<Sample> samples=new ArrayList<>();Sample pending;long last=-1;volatile int captured,frames,hiddenSamples;private int one,two;private long lastTaken=-1000000;
   synchronized public void encoded(boolean before,long ns,long us,int w,int h,FlightDualRecordingUi.Bounds bounds,boolean included,boolean observer){
    if(before){
      ck(ns>last&&us==ns/1000,"original monotonic recorder ns/us");last=ns;frames++;
      if(bounds!=null&&(observer?one:two)<3&&us>400000&&us-lastTaken>480000){
        pending=new Sample(ns,us,w,h,bounds);pending.observer=observer;pending.index=frames-1;pending.main=pending.readGl();
      }
    }else if(bounds==null){ck(!included,"hidden inset encoded");hiddenSamples++;}
    else if(pending!=null){
      ck(pending.ns==ns&&pending.us==us,"same submitted frame");pending.finalPixels=pending.readGl();pending.inset=included;
      samples.add(pending);if(observer)one++;else two++;lastTaken=us;pending=null;captured=samples.size();
    }
   }
 }
 static void copy(Context c,Uri uri,File to)throws Exception{
  try(InputStream in=c.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(to)){
   ck(in!=null,"row available");byte[] bytes=new byte[65536];int n;long len=0;while((n=in.read(bytes))!=-1){len+=n;ck(len<48L*1024*1024,"bounded clip");out.write(bytes,0,n);}ck(len>0,"nonempty clip");
  }
 }
 static void jpeg(Bitmap bm,File dst)throws Exception{try(FileOutputStream out=new FileOutputStream(dst)){ck(bm.compress(Bitmap.CompressFormat.JPEG,84,out),"jpeg");}finally{bm.recycle();}}
 static void verify(Context c,Uri row,File dir,String label,Witness witness,FlightRecorderState.Snapshot result,boolean both)throws Exception{
  MediaExtractor e=new MediaExtractor();long first=-1,last=-1;int n=0,audios=0,videos=0;ArrayList<Long> pts=new ArrayList<>();int audioTrack=-1,videoTrack=-1;
  try{
   e.setDataSource(c,row,null);for(int i=0;i<e.getTrackCount();i++){
     MediaFormat fmt=e.getTrackFormat(i);String mime=fmt.getString(MediaFormat.KEY_MIME);
     if(mime!=null&&mime.startsWith("audio/")){audios++;audioTrack=i;ck("audio/mp4a-latm".equals(mime)&&fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)==2&&fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)==Mix.RATE,"single stereo app AAC");
       ck(Math.abs(fmt.getLong(MediaFormat.KEY_DURATION)-result.durationUs())<=150000,"AAC endpoint");}
     if("video/avc".equals(mime)){videos++;videoTrack=i;e.selectTrack(i);ck(Math.abs(fmt.getLong(MediaFormat.KEY_DURATION)-result.durationUs())<=2000,"AVC endpoint");}
   }
   ck(audios==1&&videos==1&&e.getTrackCount()==2,"one audio + one real AVC video");while(e.getSampleTime()>=0){
    long t=e.getSampleTime();if(first<0)first=t;ck(t>last,"unique actual video timestamps");last=t;pts.add(t);n++;e.advance();
   }
   e.unselectTrack(videoTrack);e.selectTrack(audioTrack);e.seekTo(0,MediaExtractor.SEEK_TO_CLOSEST_SYNC);
   long ax=-1,af=-1;int an=0;while(e.getSampleTime()>=0){long t=e.getSampleTime();if(af<0)af=t;ck(t>ax,"AAC monotonic");ax=t;an++;e.advance();}
   ck(an>0&&af>=0&&af<=120000&&Math.abs(ax-af+1024L*1000000/Mix.RATE-result.durationUs())<=150000,"actual AAC sample coverage");
  }finally{e.release();}
  ck(n==result.frames&&n==witness.frames&&n>=4&&last-first>=2500000L,"source-to-gallery frame count/coverage");
  MediaMetadataRetriever mm=new MediaMetadataRetriever();boolean seenF=false,seenO=false;int useful=0;StringBuilder details=new StringBuilder();
  try{
   mm.setDataSource(c,row);
   for(Sample s:witness.samples){
    seenF|=!s.observer;seenO|=s.observer;long encodedPts=pts.get(s.index);ck(Math.abs(encodedPts-s.us)<=2000,"same ordinal MP4 timestamp vs exact recorder PTS");
    ck(s.inset==both,"output matches explicit choice");
    double changed=Sample.err(s.main,s.finalPixels);if(!both)ck(changed==0,"clean main altered");
    Bitmap bm=mm.getFrameAtTime(encodedPts,MediaMetadataRetriever.OPTION_CLOSEST);
    int[] dec=s.decoded(bm);double encodedErr=Sample.err(dec,s.finalPixels),mainErr=Sample.err(dec,s.main);
    details.append("src_ns=").append(s.ns).append(" pts_us=").append(s.us).append(" mp4_us=").append(encodedPts).append(" observer=").append(s.observer).append(" inset=").append(s.inset)
       .append(" prepost_rgb_mae=").append(changed).append(" decoded_to_clean_final=").append(encodedErr).append(" decoded_to_main=").append(mainErr).append('\n');
    ck(encodedErr<18,"decoded clean source differs materially: "+encodedErr);
    if(!both||changed>2&&encodedErr+0.2<mainErr){useful++;if(useful==1)jpeg(bm,new File(dir,label+"-decoded.jpg"));else bm.recycle();}
    else bm.recycle();
   }
  }finally{mm.release();}
  ck(seenF&&seenO&&witness.hiddenSamples>0,"both camera roles and hidden encoded samples");
  ck(useful>=1,"no decoder evidence that optional inset is really visible");
  try(PrintWriter out=new PrintWriter(new File(dir,label+"-qa.txt"),"UTF-8")){
   out.println("video_frames="+n+" span_us="+(last-first)+" single_AAC=true recorder_endpoint_us="+result.durationUs());
   out.print(details);ck(!out.checkError(),"write evidence");
  }
 }
 static void clip(Instrumentation i,Context app,File dir,boolean portrait,boolean both)throws Exception{
  String label=(portrait?"portrait":"landscape")+"-"+(both?"composite":"main");
  SharedPreferences prefs=app.getSharedPreferences("fpv-display",0);prefs.edit().putBoolean("record-both",both).putBoolean("inset-shown",true).putBoolean("hide-hud",false).commit();
  Set<Long> before=FlightRecordingInstrumentation.galleryRows(app);Set<String> temp=FlightRecordingInstrumentation.artifacts(app);
  FlightActivity f=(FlightActivity)i.startActivitySync(new Intent(app,FlightActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  Witness witness=new Witness();f.dualWitness=witness;
  try{
   i.runOnMainSync(()->f.setRequestedOrientation(portrait?ActivityInfo.SCREEN_ORIENTATION_PORTRAIT:ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
   waitFor(()->FlightP1ActivityQa.ui(i,()->f.hasWindowFocus()&&f.hudLayout()!=null&&f.getResources().getConfiguration().orientation==(portrait?1:2))&&state(f)[5]==1,60000,"real inset presented");
   double[] start=state(f);ck(start[0]==0&&start[2]>0&&start[3]>0,"initial composition");
   tapPanel(i,f);waitFor(()->state(f)[0]==1,20000,"observer primary");double[] swapped=state(f);
   SystemClock.sleep(500);double[] later=state(f);ck(later[1]>swapped[1]&&swapped[6]==later[6]&&swapped[7]==later[7],"free view does not follow; preserved world");
   freeDrag(i,f);waitFor(()->Math.abs(state(f)[6]-later[6])>.01,10000,"free camera input only");
   ck(!FlightP1ActivityQa.ui(i,()->view(f,"左右转向").isShown()),"FPV input not active under observation");
   click(i,f,"录制虚拟烟花");waitFor(()->witness.captured>=1||f.recordingSnapshot().phase==FlightRecorderState.Phase.FAILED,60000,"initial source/encoded samples");
   jpeg(i.getUiAutomation().takeScreenshot(),new File(dir,label+"-ui.jpg"));
   tapPanel(i,f);waitFor(()->state(f)[0]==0,15000,"swap during recording to FPV primary");
   waitFor(()->state(f)[5]==1,15000,"center observer visible again");
   final View[] panel={null};i.runOnMainSync(()->panel[0]=view(f,"小窗已显示"));
   gesture(i,panel[0],panel[0].getWidth()-8,8,0,0);
   waitFor(()->state(f)[4]==0&&witness.hiddenSamples>0,20000,"hidden does not enter clip");
   click(i,f,"显示小窗");waitFor(()->witness.captured>=4||f.recordingSnapshot().phase==FlightRecorderState.Phase.FAILED,60000,"real compared windows");
   waitFor(()->f.recordingSnapshot().durationUs()>=3200000,10000,"complete short media");
   ck(witness.captured>=4,"recording failed "+f.recordingSnapshot().reason);click(i,f,"保存");
   waitFor(()->f.recordingSnapshot().phase==FlightRecorderState.Phase.SAVED,60000,"actual gallery save");FlightRecorderState.Snapshot result=f.recordingSnapshot();
   ck(result.width==(portrait?1080:1920)&&result.height==(portrait?1920:1080),"1080p axes");
   Set<Long> made=rows(app,before);ck(made.size()==1,"one owned gallery row");Uri row=ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,made.iterator().next());
   copy(app,row,new File(dir,label+".mp4"));
   // Closing the corner control hides only the inset. It must not continue generating textures.
   i.runOnMainSync(()->{View p=view(f,"小窗已显示");long now=SystemClock.uptimeMillis();
    for(int a:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){MotionEvent ev=MotionEvent.obtain(now,now+2,a,p.getWidth()-8,8,0);try{p.dispatchTouchEvent(ev);}finally{ev.recycle();}}});
   waitFor(()->state(f)[4]==0,15000,"inset close");double[] h=state(f);SystemClock.sleep(450);double[] h2=state(f);ck(h2[1]>h[1]&&h2[2]==h[2]&&h2[3]==h[3],"hidden extra draws/composites");
   f.dualWitness=null;i.runOnMainSync(f::finish);waitFor(()->FlightP1ActivityQa.ui(i,f::isDestroyed),15000,"closed");
   verify(app,row,dir,label,witness,result,both);
  }finally{
   f.dualWitness=null;if(!FlightP1ActivityQa.ui(i,f::isDestroyed))i.runOnMainSync(f::finish);
   waitFor(()->FlightP1ActivityQa.ui(i,f::isDestroyed)&&!f.recordingSnapshot().busy(),60000,"resources freed");
   for(long id:rows(app,before))app.getContentResolver().delete(ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,id),null,null);
   ck(temp.equals(FlightRecordingInstrumentation.artifacts(app)),"temp cleanup");
  }
 }
 static String run(Instrumentation i)throws Exception{
  Context app=i.getTargetContext();SharedPreferences prefs=app.getSharedPreferences("fpv-display",0);Map<String,?> old=prefs.getAll();File dir=new File(app.getFilesDir(),"fpvdualqa");ck(dir.mkdirs()||dir.isDirectory(),"evidence dir");
  try{for(boolean portrait:new boolean[]{false,true})for(boolean both:new boolean[]{false,true})clip(i,app,dir,portrait,both);}
  finally{SharedPreferences.Editor ed=prefs.edit();for(String key:new String[]{"inset-shown","record-both","hide-hud","inset-x","inset-y","inset-size"}){
   Object v=old.get(key);if(v instanceof Boolean)ed.putBoolean(key,(Boolean)v);else if(v instanceof Float)ed.putFloat(key,(Float)v);else ed.remove(key);}ed.commit();}
  return "\nSKYBLOOM_FPV_DUAL_MEDIA_PASS landscape+portrait x MAIN_ONLY/MAIN_AND_INSET real GL, AVC and single AAC, gallery, swap, hidden zero work\n";
 }
}
