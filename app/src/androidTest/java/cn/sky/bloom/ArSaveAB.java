package cn.sky.bloom;

import android.app.Instrumentation;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.json.JSONObject;

// Disposable synthetic-camera experiment only, not compiled into the main application.
final class ArSaveAB {
  final Instrumentation i; final Main m; final File dir; final android.app.UiAutomation ui;
  static final long DEADLINE=75000;
  ArSaveAB(Instrumentation i,Main m){this.i=i;this.m=m;this.dir=new File(m.getCacheDir(),"ar-abba");ui=i.getUiAutomation();}
  static void ck(boolean yes,String msg){if(!yes)throw new AssertionError(msg);}
  static long ms(){return SystemClock.elapsedRealtime();}
  static void sleep(long n){SystemClock.sleep(n);}
  static String hex(byte[] v){StringBuilder b=new StringBuilder();for(byte k:v)b.append(String.format(java.util.Locale.ROOT,"%02x",k&255));return b.toString();}
  static String hash(File f)throws Exception{MessageDigest d=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1)d.update(buf,0,n);}return hex(d.digest());}
  static void copy(File a,File b)throws IOException{try(InputStream in=new FileInputStream(a);OutputStream out=new FileOutputStream(b)){byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}}
  static void wi(MessageDigest d,int n){d.update((byte)(n>>24));d.update((byte)(n>>16));d.update((byte)(n>>8));d.update((byte)n);}
  static String events(Movie movie)throws Exception{
    Sound s=movie.audio;MessageDigest d=MessageDigest.getInstance("SHA-256");
    wi(d,s.events.size());wi(d,s.exportOffset);wi(d,(int)(movie.last>>32));wi(d,(int)movie.last);
    for(Mix.Hit h:s.events){for(int v:new int[]{h.id,h.start,h.end,h.leftDelay,h.rightDelay,Float.floatToRawIntBits(h.left),Float.floatToRawIntBits(h.right),Float.floatToRawIntBits(h.speed)})wi(d,v);}
    for(short[] src:s.samples){wi(d,src==null?-1:src.length);if(src!=null)for(short v:src){d.update((byte)(v>>8));d.update((byte)v);}}
    return hex(d.digest());
  }
  void output(String file,String s)throws IOException{File interim=new File(dir,file+".tmp");try(Writer w=new OutputStreamWriter(new FileOutputStream(interim),"UTF-8")){w.write(s);}ck(interim.renameTo(new File(dir,file)),"cannot publish "+file);}
  Rect node(AccessibilityNodeInfo n,String label,int depth){
    if(n==null)return null;
    try {
      if(depth>24)return null;CharSequence text=n.getText();
      if(n.isVisibleToUser()&&n.isEnabled()&&n.isClickable()&&label.contentEquals(text==null?"":text)){
        Rect b=new Rect();n.getBoundsInScreen(b);if(!b.isEmpty())return b;
      }
      for(int k=0;k<n.getChildCount();k++){Rect hit=node(n.getChild(k),label,depth+1);if(hit!=null)return hit;}
      return null;
    }finally{n.recycle();}
  }
  Rect waitButton(String label,long limit){long until=ms()+limit;do{Rect r=node(ui.getRootInActiveWindow(),label,0);if(r!=null)return r;sleep(120);}while(ms()<until);throw new AssertionError("missing real UI "+label);}
  long tap(Rect b){long start=ms(),d=SystemClock.uptimeMillis();for(int a:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
    MotionEvent e=MotionEvent.obtain(d,SystemClock.uptimeMillis(),a,b.exactCenterX(),b.exactCenterY(),0);e.setSource(InputDevice.SOURCE_TOUCHSCREEN);try{ck(ui.injectInputEvent(e,true),"touch injection");}finally{e.recycle();}
  }return start;}
  <T>T onCamera(Session s,Callable<T> fn)throws Exception{FutureTask<T> task=new FutureTask<>(fn);ck(s.handler.post(task),"camera handler closed");return task.get(10,TimeUnit.SECONDS);}
  Set<Long> rows(){
    Set<Long> ids=new HashSet<>();try(Cursor c=m.getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,new String[]{"_id"},"is_pending=0 AND (relative_path=? OR relative_path=?) AND _display_name LIKE ?",new String[]{"Movies/SkyBloom/","Movies/SkyBloom","Sky_%.mp4"},null)){
      ck(c!=null,"MediaStore query");while(c.moveToNext())ids.add(c.getLong(0));
    }return ids;
  }
  int[] preview()throws Exception{
    Bitmap b=Bitmap.createBitmap(64,40,Bitmap.Config.ARGB_8888);CountDownLatch done=new CountDownLatch(1);AtomicInteger code=new AtomicInteger(-1);
    i.runOnMainSync(()->PixelCopy.request(m.view,b,v->{code.set(v);done.countDown();},new Handler(Looper.getMainLooper())));
    ck(done.await(4,TimeUnit.SECONDS)&&code.get()==PixelCopy.SUCCESS,"camera Surface PixelCopy "+code.get());
    int[] px=new int[64*40];b.getPixels(px,0,64,0,0,64,40);b.recycle();
    int[] colors=new int[4];
    for(int v:px){int r=Color.red(v),g=Color.green(v),bl=Color.blue(v);
      if(r>g+48&&r>bl+48)colors[0]++;if(g>r+48&&g>bl+48)colors[1]++;
      if(bl>g+48&&bl>r+48)colors[2]++;if(r>bl+48&&g>bl+48&&Math.abs(r-g)<40)colors[3]++;}
    for(int k:colors)ck(k>px.length/30,"missing fixed camera fiducial "+Arrays.toString(colors));return px;
  }
  static void compare(int[] ref,int[] got){int diff=0;for(int k=0;k<got.length;k++){int a=ref[k],b=got[k];diff=Math.max(diff,Math.abs(Color.red(a)-Color.red(b)));diff=Math.max(diff,Math.abs(Color.green(a)-Color.green(b)));diff=Math.max(diff,Math.abs(Color.blue(a)-Color.blue(b)));}ck(diff<=3,"preview mismatch max channel diff "+diff);}
  void execute()throws Exception{
    ck(dir.mkdirs(),"use fresh guest cache only");File sealed=new File(dir,"source.mp4");Rect ignition=waitButton("点火",65000);
    AtomicReference<Session> origin=new AtomicReference<>();i.runOnMainSync(()->origin.set(m.session));Session s=origin.get();
    ck(s!=null,"no live session");int[] cfg=Options.load(m);
    ck(HorizonMask.mode(cfg)==HorizonMask.AUTO&&Quality.level(cfg)==Quality.STANDARD&&cfg[Presets.MIC]==0,"expected fixed test config");
    tap(ignition);sleep(12000);
    Movie movie=onCamera(s,()->s.movie);ck(movie!=null&&!movie.micRequested,"no captured ordinary movie or mic enabled");
    tap(waitButton("结束",35000));waitButton("保存到相册",65000);
    ck(m.session==s && onCamera(s,()->s.movie==null&&s.show==null&&s.opening==null&&s.demo==null&&s.ready),"post-stop session not idle");
    long quiesce=ms()+5000;while(movie.audio.worker!=null&&movie.audio.worker.isAlive()&&ms()<quiesce)sleep(40);
    ck(movie.audio.stopped&&movie.audio.worker!=null&&!movie.audio.worker.isAlive(),"sound not fully stopped");
    ck(movie.file.length()>0&&movie.file.length()<=8*1024*1024&&movie.audio.events.size()>0,"invalid capture");
    copy(movie.file,sealed);final String source=hash(sealed),timeline=events(movie);
    int[] reference=null;Set<Long> published=new HashSet<>();Set<String> files=new HashSet<>();
    for(int j=0;j<4;j++){
      final boolean gate=j==1||j==2;final int armNo=j;String tag=j+(gate?"B":"A");
      if(j>0){
        movie.file=File.createTempFile("ar-replay-", ".mp4",m.getCacheDir());
        copy(sealed,movie.file);i.runOnMainSync(()->m.ask(movie,s.saveWindow));
      }
      ck(files.add(movie.file.getCanonicalPath())&&source.equals(hash(movie.file))&&timeline.equals(events(movie)),"not the same frozen input or reused temp");
      Rect button=waitButton("保存到相册",15000);Set<Long> before=rows();ArSaveWindow.Arm arm=new ArSaveWindow.Arm(gate);
      ck(s.saveWindow.inFlight.get()==0,"overlapping save");s.saveWindow.observation=arm;
      long start=tap(button);
      while(arm.frames.get()<2&&ms()-start<6000&&arm.saveExitNs==0)sleep(35);
      ck(arm.frames.get()>=2&&arm.saveEnterNs>0&&arm.saveExitNs==0,"cannot observe active camera during save");
      int[] fresh=preview();ck(arm.saveExitNs==0,"preview outside save");if(reference==null)reference=fresh;else compare(reference,fresh);
      Set<Long> found;long observed;
      do{found=rows();observed=ms();found.removeAll(before);if(!found.isEmpty()||observed-start>=DEADLINE)break;sleep(120);}while(true);
      JSONObject result=new JSONObject().put("arm",tag).put("gate",gate).put("rowWallMs",observed-start)
          .put("rowCount",found.size()).put("inputSha",source).put("timelineSha",timeline)
          .put("eventCount",movie.audio.events.size()).put("lastVideoPts",movie.last).put("exportOffset",movie.audio.exportOffset)
          .put("reads",arm.reads.get()).put("workerStarted",arm.starts.get()).put("workerDone",arm.ends.get()).put("previewSwaps",arm.swaps.get());
      output("progress-"+tag+".json",result.toString());
      ck(found.size()==1&&observed-start<=DEADLINE,"original 75s one-row gate: "+result);
      long row=found.iterator().next();ck(published.add(row),"row reused");result.put("row",row);
      long settle=ms()+5000;while(ms()<settle&&(arm.saveExitNs==0||movie.file.exists()||arm.ends.get()!=arm.reads.get()||arm.frames.get()!=arm.swaps.get()))sleep(50);
      ck(arm.saveExitNs>arm.saveEnterNs&&!movie.file.exists()&&s.saveWindow.inFlight.get()==0,"normal save/cleanup not finished");
      waitButton("点火",10000); // original positive handler finished reset before any replay
      ck(arm.frames.get()==arm.swaps.get()&&arm.swaps.get()>=3&&arm.lastStamp>arm.firstStamp,"preview did not advance");
      ck(gate?arm.reads.get()==0:arm.reads.get()>0,"no treatment contrast: readbacks "+arm.reads.get());
      ck(arm.starts.get()==arm.reads.get()&&arm.ends.get()==arm.starts.get(),"incomplete worker accounting");
      ck(source.equals(hash(sealed))&&timeline.equals(events(movie)),"input mutated during save");
      result.put("row",row).put("saveWallMs",(arm.saveExitNs-arm.saveEnterNs)/1e6)
          .put("cameraTimestamps",arm.frames.get()).put("swaps",arm.swaps.get()).put("firstCameraNs",arm.firstStamp).put("lastCameraNs",arm.lastStamp)
          .put("readbacks",arm.reads.get()).put("readBytes",arm.reads.get()*160L*160*4).put("readWallMs",arm.readWallNs.get()/1e6)
          .put("workerCpuMs",arm.workerCpuNs.get()/1e6).put("workers",arm.ends.get());
      s.saveWindow.observation=null;output("ready-"+tag+".json",result.toString());android.util.Log.i("SkyBloom","AR_AB_ARM "+result);
      // Host must fetch and decode THIS actual album row, compare streams and send a per-arm verdict before any next save.
      long until=ms()+90000;while(ms()<until&&!new File(dir,"pass-"+tag).exists()&&!new File(dir,"fail-"+tag).exists())sleep(180);
      ck(new File(dir,"pass-"+tag).exists()&&!new File(dir,"fail-"+tag).exists(),"host media gate failed for "+tag);
    }
    // Separate untimed lifecycle check, NOT a fifth export. At new ignition the
    // existing configureFrame advances the generation before any new Show draws.
    final int beforeGen=onCamera(s,()->s.lens.framingGeneration);
    Set<Long> beforeDiscard=rows();long firingNs=SystemClock.elapsedRealtimeNanos();
    tap(waitButton("点火",20000));
    long until=ms()+15000;boolean fresh=false;
    while(ms()<until&&!fresh){
      fresh=onCamera(s,()->s.movie!=null&&s.show!=null&&s.lens.framingGeneration>beforeGen
          &&s.lens.lastSample>=firingNs&&(s.lens.active==null||s.lens.active.generation==s.lens.framingGeneration)
          &&(s.lens.groundSample==null||s.lens.groundSample.generation==s.lens.framingGeneration));
      if(!fresh)sleep(80);
    }
    ck(fresh,"next ignition did not resume normal fresh-generation scheduling");
    tap(waitButton("结束",20000));tap(waitButton("放弃",20000));waitButton("点火",15000);
    ck(rows().equals(beforeDiscard)&&s.saveWindow.inFlight.get()==0,"discard unexpectedly exported");
    output("next-capture.json",new JSONObject().put("freshGeneration",true).put("discardNoNewRow",true).toString());
  }
}
