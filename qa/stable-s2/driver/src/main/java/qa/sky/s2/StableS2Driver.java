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
  @Override public void onStart(){
    super.onStart();Bundle out=new Bundle();
    try{
      diagnostic=new File(getTargetContext().getCacheDir(),"s2-"+label);
      if(!diagnostic.isDirectory()&&!diagnostic.mkdirs())throw new AssertionError("diagnostic dir");
      ui=getUiAutomation();AccessibilityServiceInfo si=ui.getServiceInfo();
      if(si!=null){si.flags|=AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;ui.setServiceInfo(si);}
      Set<Long> before=rows();Intent i=new Intent().setClassName(APP,APP+".Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      getTargetContext().startActivity(i);
      tap(START,65000);stage="recording";SystemClock.sleep(12000);tap(END,35000);tap(SAVE,65000);
      stage="wait actual published MediaStore row";long limit=SystemClock.uptimeMillis()+75000;
      Set<Long> diff=new HashSet<>();
      while(SystemClock.uptimeMillis()<limit){diff=rows();diff.removeAll(before);if(!diff.isEmpty())break;SystemClock.sleep(400);}
      if(diff.size()!=1)throw new AssertionError("expected one new actual saved row, got "+diff.size());
      out.putString("stream","S2_REAL_UI_GALLERY_OK "+label+" row="+diff.iterator().next()+"\n");finish(Activity.RESULT_OK,out);
    }catch(Throwable t){
      snapshot();write("failure.txt",stage+": "+t.toString());
      out.putString("stream","S2_DRIVER_FAIL stage="+stage+" "+t+"\n");finish(Activity.RESULT_CANCELED,out);
    }
  }
}
