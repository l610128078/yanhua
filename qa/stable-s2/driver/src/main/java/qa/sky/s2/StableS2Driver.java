package qa.sky.s2;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

/** Disposable virtual-device UI observer; no production code dependency or recorder calls. */
public final class StableS2Driver extends Instrumentation {
  private static final String APP="cn.sky.bloom";
  private static final String START="点火", END="结束", SAVE="保存到相册";
  private String stage="init";
  private String label;
  private File diagnostic;
  private UiAutomation ui;

  @Override public void onCreate(Bundle args){
    super.onCreate(args);
    label=args==null?"unknown":args.getString("label","unknown");
    if(!label.matches("(low|standard|high)-(portrait|landscape)")) throw new IllegalArgumentException("bad synthetic case");
    start();
  }
  private static String txt(CharSequence text){return text==null?"":text.toString().replace('\n',' ');}
  private void log(String s){Bundle b=new Bundle();b.putString("stream","S2_STAGE "+s+"\n");sendStatus(0,b);}
  private void scan(AccessibilityNodeInfo n,String wanted,Rect found,StringBuilder tree,int depth,int[] budget){
    if(n==null||depth>30||budget[0]++>1200)return;
    Rect bounds=new Rect();n.getBoundsInScreen(bounds);
    String pkg=txt(n.getPackageName()),text=txt(n.getText());boolean same=APP.equals(pkg);
    if(tree.length()<72000)tree.append(depth).append(" ").append(pkg).append(" ").append(txt(n.getClassName()))
        .append(" text=").append(text).append(" desc=").append(txt(n.getContentDescription()))
        .append(" enabled=").append(n.isEnabled()).append(" visible=").append(n.isVisibleToUser())
        .append(" clickable=").append(n.isClickable()).append(" bounds=").append(bounds.toShortString()).append('\n');
    if(found.isEmpty()&&same&&wanted.equals(text)&&n.isVisibleToUser()&&n.isEnabled()&&n.isClickable()&&!bounds.isEmpty())
      found.set(bounds);
    for(int i=0;i<n.getChildCount();i++){
      AccessibilityNodeInfo child=n.getChild(i);
      if(child!=null)try{scan(child,wanted,found,tree,depth+1,budget);}finally{child.recycle();}
    }
  }
  private String lastTree="";
  private Rect observe(String wanted){
    // No waitForIdle. Record the actual active-window tree even if the matching button is disabled.
    Rect found=new Rect();StringBuilder tree=new StringBuilder();
    AccessibilityNodeInfo root=ui.getRootInActiveWindow();
    if(root!=null)try{root.refresh();scan(root,wanted,found,tree,0,new int[1]);}finally{root.recycle();}
    else tree.append("no active accessibility root\n");
    lastTree=tree.toString();return found;
  }
  private void write(String name,String text){
    try(PrintWriter p=new PrintWriter(new File(diagnostic,name),"UTF-8")){p.print(text);}
    catch(Exception e){log("diagnostic error "+name+" "+e);}
  }
  private void snapshot(){
    if(diagnostic==null||ui==null)return;
    write("tree.txt",lastTree.length()>0?lastTree:"No observation was available.\n");
    StringBuilder windows=new StringBuilder();
    try{for(AccessibilityWindowInfo w:ui.getWindows()){
      Rect b=new Rect();w.getBoundsInScreen(b);
      windows.append(w.getId()).append(" type=").append(w.getType()).append(" active=").append(w.isActive())
          .append(" focused=").append(w.isFocused()).append(" title=").append(txt(w.getTitle())).append(' ')
          .append(b.toShortString()).append('\n');w.recycle();}}
    catch(Throwable t){windows.append(t);}
    write("windows.txt",windows.toString());
    try{Bitmap bmp=ui.takeScreenshot();
      if(bmp==null){log("screenshot unavailable");return;}
      try(FileOutputStream f=new FileOutputStream(new File(diagnostic,"screen.png"))){
        if(!bmp.compress(Bitmap.CompressFormat.PNG,100,f))log("screenshot compression failed");
      }finally{bmp.recycle();}
    }catch(Throwable t){log("screenshot error "+t);}
  }
  private void tap(String name,long timeout){
    stage=name;long until=SystemClock.uptimeMillis()+timeout;
    while(SystemClock.uptimeMillis()<until){
      Rect b=observe(name);
      if(!b.isEmpty()){
        int x=b.centerX(),y=b.centerY();long down=SystemClock.uptimeMillis();
        MotionEvent one=MotionEvent.obtain(down,down,MotionEvent.ACTION_DOWN,x,y,0);
        one.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        boolean ok;try{ok=ui.injectInputEvent(one,true);}finally{one.recycle();}
        if(!ok)throw new AssertionError("TOUCH_DOWN rejected "+name+" "+b);
        SystemClock.sleep(64);
        MotionEvent two=MotionEvent.obtain(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,x,y,0);
        two.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try{ok=ui.injectInputEvent(two,true);}finally{two.recycle();}
        if(!ok)throw new AssertionError("TOUCH_UP rejected "+name+" "+b);
        log("real tap "+name+" "+b);return;
      }
      SystemClock.sleep(160);
    }
    throw new AssertionError("no visible enabled clickable "+name);
  }
  private Set<Long> rows(){
    Set<Long> ids=new HashSet<>();
    try(Cursor c=getTargetContext().getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        new String[]{"_id","_display_name","relative_path","is_pending"},null,null,null)){
      if(c!=null)while(c.moveToNext()){
        String file=c.getString(1),path=c.getString(2);
        if(file!=null&&file.matches("Sky_[0-9]+[.]mp4")&&path!=null&&
            ("Movies/SkyBloom/".equals(path)||"Movies/SkyBloom".equals(path))&&c.getInt(3)==0)ids.add(c.getLong(0));
      }
    }
    return ids;
  }
  // Observers only: synthetic AVD target cache and its own Movies/SkyBloom records.
  // Nothing here creates audio, touches a codec or calls the production exporter.
  private final Set<String> cacheBefore=new HashSet<>();
  private final Set<Long> mediaBefore=new HashSet<>();
  private boolean mediaBaselineKnown=false;
  private static boolean ownedTemp(String n){return n.matches("(sky|snd)[A-Za-z0-9_-]+[.]mp4");}
  private Map<Long,String> ownMedia(){
    Bundle args=new Bundle();
    args.putInt(MediaStore.QUERY_ARG_MATCH_PENDING,MediaStore.MATCH_INCLUDE);
    args.putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION,"owner_package_name=?");
    args.putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,new String[]{APP});
    Map<Long,String> result=new HashMap<>();
    String[] proj={"_id","_display_name","relative_path","is_pending","_size","date_modified","owner_package_name"};
    try(Cursor c=getTargetContext().getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,proj,args,null)){
      if(c==null)throw new IllegalStateException("unavailable MediaStore cursor");
      while(c.moveToNext()){
        String p=c.getString(2);
        if(!APP.equals(c.getString(6))||!("Movies/SkyBloom/".equals(p)||"Movies/SkyBloom".equals(p)))continue;
        int pending=c.getInt(3);
        String name=c.getString(1);
        if(pending==0&&(name==null||!name.matches("Sky_[0-9]+[.]mp4")))continue;
        result.put(c.getLong(0),"pending="+pending+" bytes="+(c.isNull(4)?"?":c.getString(4))+" modified="+(c.isNull(5)?"?":c.getString(5)));
      }
    }
    return result;
  }
  private void baseline(){
    File[] files=getTargetContext().getCacheDir().listFiles();
    if(files!=null)for(File f:files)if(ownedTemp(f.getName()))cacheBefore.add(f.getName());
    try{mediaBefore.addAll(ownMedia().keySet());mediaBaselineKnown=true;}
    catch(RuntimeException e){write("baseline-media-error.txt",e.toString());}
  }
  private String stamp(long origin){return Long.toString(SystemClock.uptimeMillis()-origin);}
  private volatile java.lang.ref.WeakReference<Activity> observedMain;
  @Override public void callActivityOnCreate(Activity a,Bundle b){
    super.callActivityOnCreate(a,b);if(a.getClass().getName().equals(APP+".Main"))observedMain=new java.lang.ref.WeakReference<Activity>(a);
  }
  private static Object own(Object src,String key)throws Exception{return fld(src.getClass(),key).get(src);}
  private void observation(String key){
    StringBuilder out=new StringBuilder("observerUptimeMs=").append(SystemClock.uptimeMillis()).append('\n');
    try{
      long hz=android.system.Os.sysconf(android.system.OsConstants._SC_CLK_TCK);
      try(java.io.BufferedReader rd=new java.io.BufferedReader(new java.io.FileReader("/proc/self/stat"))){
        String s=rd.readLine();String[] a=s.substring(s.lastIndexOf(')')+2).split(" +");
        out.append("allThisAppCPU clockHz=").append(hz).append(" userTicks=").append(a[11]).append(" sysTicks=").append(a[12]).append('\n');
      }
    }catch(Exception e){out.append("appCPU unavailable ").append(e).append('\n');}
    try{
      Activity a=observedMain==null?null:observedMain.get();if(a==null){out.append("no observed Main\n");return;}
      out.append("uiBusy=").append(own(a,"busy")).append(" uiRecording=").append(own(a,"recording"))
          .append(" calibrating=").append(own(a,"calibrating")).append(" resumed=").append(own(a,"resumed")).append('\n');
      Object session=own(a,"session"); if(session==null){out.append("no active Session\n");return;}
      out.append("ready=").append(own(session,"ready")).append(" closed=").append(own(session,"closed"));
      for(String k:new String[]{"movie","show","demo","opening"})out.append(' ').append(k).append("Present=").append(own(session,k)!=null);
      int[] opt=(int[])own(session,"settings"); if(opt!=null&&opt.length>44)
        out.append(" horizonMode=").append(opt[36]).append(" horizonOffset=").append(opt[37])
           .append(" groundMode/Mask/Range/Size/Pattern=").append(opt[40]).append('/').append(opt[41]).append('/').append(opt[42]).append('/').append(opt[43]).append('/').append(opt[44]);
      out.append('\n');Object lens=own(session,"lens");
      if(lens!=null){
        for(String k:new String[]{"skyClosed","skyBusy","lastSample","nextMask","retryMaskAt","framingGeneration"})out.append(k).append('=').append(own(lens,k)).append(' ');
        for(String k:new String[]{"groundView","groundSample","active","uploaded","skyResult"})out.append(k).append("Present=").append(own(lens,k)!=null).append(' ');
        out.append('\n');
      }
    }catch(Exception e){out.append("sampled state unavailable ").append(e);}
    finally{write("appstate-"+key+".txt",out.toString());}
  }
  private volatile boolean eventCaptured;
  private static java.lang.reflect.Field fld(Class<?> cls,String name)throws Exception{
    for(Class<?> c=cls;c!=null;c=c.getSuperclass())try{java.lang.reflect.Field f=c.getDeclaredField(name);f.setAccessible(true);return f;}catch(NoSuchFieldException ignored){}
    throw new NoSuchFieldException(name);
  }
  private void exportProfile(String key){
    StringBuilder out=new StringBuilder();
    try{
      Class<?> sound=Class.forName(APP+".Sound",false,getTargetContext().getClassLoader());
      Object m=fld(sound,"qaLastMeter").get(null); if(m==null){write("meter-"+key+".txt","meter not yet available");return;}
      Class<?> mc=m.getClass();java.lang.reflect.Method snapshot=mc.getDeclaredMethod("summary");snapshot.setAccessible(true);
      out.append(snapshot.invoke(m));
      int saveTid=fld(mc,"saveTid").getInt(m);
      try{long hz=android.system.Os.sysconf(android.system.OsConstants._SC_CLK_TCK);
        File[] files=new File("/proc/self/task").listFiles();
        if(files!=null)for(File task:files){
          String stat;
          try(java.io.BufferedReader b=new java.io.BufferedReader(new java.io.FileReader(new File(task,"stat")))){stat=b.readLine();}catch(Exception ignored){continue;}
          if(stat==null)continue;int l=stat.indexOf('('),r=stat.lastIndexOf(')');if(l<0||r<=l)continue;
          String name=stat.substring(l+1,r);boolean caller=task.getName().equals(Integer.toString(saveTid));
          if(!caller&&!name.contains("MixExport")&&!name.startsWith("SkyBloomMix")&&!name.equals("SkyCamera"))continue;
          String[] f=stat.substring(r+2).split(" +");if(f.length>12)out.append("observedThread tid=").append(task.getName()).append(" name=").append(name).append(" clockHz=").append(hz)
             .append(" userTicks=").append(f[11]).append(" sysTicks=").append(f[12]).append('\n');
        }
      }catch(Exception e){out.append("proc CPU unavailable ").append(e).append('\n');}
      write("meter-"+key+".txt",out.toString()); // save counters before any optional one-time event analysis
      if(!eventCaptured){
        Class<?> hit=Class.forName(APP+".Mix$Hit",false,getTargetContext().getClassLoader());
        Object mix=((java.lang.ref.WeakReference<?>)fld(mc,"source").get(m)).get();
        if(mix==null){out.append("frozen source was collected\n");return;}
        java.lang.reflect.Field st=fld(hit,"start"),en=fld(hit,"end"),id=fld(hit,"id"),sp=fld(hit,"speed");
        int n=fld(mc,"frames").getInt(m),start=fld(mc,"start").getInt(m);
        EventCoverage e=new EventCoverage(start,n);
        // Published only after stop. The two export cursors and the capture no longer mutate this list.
        for(Object h:(java.util.List<?>)fld(mix.getClass(),"events").get(mix))e.add(st.getInt(h),en.getInt(h),id.getInt(h),sp.getFloat(h));
        e.finish(); write("event-coverage.txt",e.toString());eventCaptured=true;
      }
    }catch(Exception|AssertionError e){out.append("QA profile unavailable ").append(e);}
    finally{if(out.length()>0)write("meter-"+key+".txt",out.toString());}
  }
  private void phase(String key,long origin){
    observation(key);exportProfile(key);
    StringBuilder b=new StringBuilder("probe=").append(key).append(" elapsedMs=").append(stamp(origin)).append('\n');
    b.append("availableProcessors=").append(Runtime.getRuntime().availableProcessors()).append('\n');
    try{
      int matched=0;
      for(Map.Entry<Thread,StackTraceElement[]> entry:Thread.getAllStackTraces().entrySet()){
        StackTraceElement[] stk=entry.getValue();boolean save=false;
        for(StackTraceElement f:stk){
          String c=f.getClassName(),m=f.getMethodName();
          if((entry.getKey().getName().equals("SkyCamera")||c.startsWith(APP+".Lens")||c.startsWith(APP+".GroundPlane")||c.startsWith(APP+".Foreground"))&&c.startsWith(APP+".")){save=true;break;}
          if(entry.getKey().getName().equals("SkyBloomMixExport") && (c.equals(APP+".Mix")||c.startsWith(APP+".Mix$ExportMix"))){save=true;break;}
          if((c.equals(APP+".Movie")&&m.equals("save"))||(c.equals(APP+".Sound")&&m.equals("encode"))||(c.equals(APP+".Mix")&&m.equals("render"))){save=true;break;}
        }
        if(!save)continue;
        matched++;Thread t=entry.getKey();
        b.append("threadId=").append(t.getId()).append(" name=").append(t.getName()).append(" state=").append(t.getState()).append('\n');
        for(int i=0;i<Math.min(28,stk.length);i++)b.append("  ").append(stk[i].toString()).append('\n');
      }
      b.append("matchedThreadCount=").append(matched).append('\n');
    }catch(RuntimeException e){b.append("stack unavailable ").append(e.toString()).append('\n');}
    try{
      File[] fs=getTargetContext().getCacheDir().listFiles();
      if(fs==null)b.append("cache listing unavailable\n");
      else{int files=0;for(File f:fs){String n=f.getName();if(ownedTemp(n)&&!cacheBefore.contains(n)&&f.isFile()){
        files++;b.append("temp=").append(n).append(" bytes=").append(f.length()).append(" modifiedMs=").append(f.lastModified()).append('\n');}}
        b.append("newTempCount=").append(files).append('\n');}
    }catch(RuntimeException e){b.append("cache unavailable ").append(e.toString()).append('\n');}
    write("phase-"+key+".txt",b.toString());
    try{
      if(!mediaBaselineKnown)b.append("media baseline unavailable\n");
      else{Map<Long,String> mm=ownMedia();mm.keySet().removeAll(mediaBefore);
        b.append("newOwnedMediaCount=").append(mm.size()).append('\n');
        for(Map.Entry<Long,String> m:mm.entrySet())b.append("mediaId=").append(m.getKey()).append(" ").append(m.getValue()).append('\n');}
    }catch(RuntimeException e){b.append("media unavailable ").append(e.toString()).append('\n');}
    write("phase-"+key+".txt",b.toString());
    try{
      AccessibilityNodeInfo root=ui.getRootInActiveWindow();
      if(root==null)b.append("uiRoot=null\n");
      else try{StringBuilder current=new StringBuilder();scan(root,"__no_control__",new Rect(),current,0,new int[1]);
        b.append("uiAtMs=").append(stamp(origin)).append('\n').append(current);}
      finally{root.recycle();}
    }catch(RuntimeException e){b.append("UI unavailable ").append(e.toString()).append('\n');}
    write("phase-"+key+".txt",b.append("\nprobeEndMs=").append(stamp(origin)).append('\n').toString());
  }
  private void startProbe(final long origin){
    Thread sampler=new Thread(new Runnable(){ @Override public void run(){
      observation("origin");
      long[] at={2000,15000,40000,70000};
      for(int n=0;n<at.length;n++){
        long wait=origin+at[n]-SystemClock.uptimeMillis();if(wait>0)SystemClock.sleep(wait);
        phase("sample"+n,origin);
      }
    }},"S2Observer");
    sampler.setDaemon(true);sampler.start();
  }
  @Override public void onStart(){
    super.onStart();Bundle out=new Bundle();
    try{
      diagnostic=new File(getTargetContext().getCacheDir(),"s2-"+label);
      if(!diagnostic.isDirectory()&&!diagnostic.mkdirs())throw new AssertionError("diagnostic dir");
      ui=getUiAutomation();AccessibilityServiceInfo si=ui.getServiceInfo();
      if(si!=null){si.flags|=AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;ui.setServiceInfo(si);}
      baseline();Set<Long> before=rows();Intent i=new Intent().setClassName(APP,APP+".Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      getTargetContext().startActivity(i);
      tap(START,65000);stage="recording";SystemClock.sleep(12000);tap(END,35000);tap(SAVE,65000);
      stage="wait actual published MediaStore row";long origin=SystemClock.uptimeMillis(),limit=origin+75000;startProbe(origin);
      Set<Long> diff=new HashSet<>();
      while(SystemClock.uptimeMillis()<limit){diff=rows();diff.removeAll(before);if(!diff.isEmpty())break;SystemClock.sleep(400);}
      boolean byDeadline=diff.size()==1&&SystemClock.uptimeMillis()<=limit;
      phase("terminal",origin);
      if(!byDeadline)throw new AssertionError("expected one new actual saved row, got "+diff.size());
      out.putString("stream","S2_REAL_UI_GALLERY_OK "+label+" row="+diff.iterator().next()+"\n");finish(Activity.RESULT_OK,out);
    }catch(Throwable t){
      try{observe("__fresh_failure_root__");}catch(RuntimeException ignored){}snapshot();write("failure.txt",stage+": "+t.toString());
      out.putString("stream","S2_DRIVER_FAIL stage="+stage+" "+t+"\n");finish(Activity.RESULT_CANCELED,out);
    }
  }
}
