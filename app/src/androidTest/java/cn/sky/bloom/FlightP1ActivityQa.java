package cn.sky.bloom;
import android.app.Instrumentation;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.os.SystemClock;
import android.view.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
final class FlightP1ActivityQa {
 static void need(boolean ok,String why){if(!ok)throw new AssertionError("P1 Activity: "+why);}
 static void waitFor(BooleanSupplier s,String why){long t=SystemClock.uptimeMillis()+30000;while(SystemClock.uptimeMillis()<t){if(s.getAsBoolean())return;SystemClock.sleep(70);}throw new AssertionError(why);}
 static boolean ui(Instrumentation i,BooleanSupplier s){boolean[] v={false};i.runOnMainSync(()->v[0]=s.getAsBoolean());return v[0];}
 static View find(View v,String prefix){
  if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith(prefix))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View f=find(g.getChildAt(i),prefix);if(f!=null)return f;}}return null;
 }
 static View v(FlightActivity a,String prefix){View x=find(a.getWindow().getDecorView(),prefix);need(x!=null,prefix);return x;}
 static void touch(FlightActivity a,long down,int action,int[] ids,View... views){
  MotionEvent.PointerProperties[] p=new MotionEvent.PointerProperties[views.length];MotionEvent.PointerCoords[] c=new MotionEvent.PointerCoords[views.length];
  for(int j=0;j<views.length;j++){p[j]=new MotionEvent.PointerProperties();p[j].id=ids[j];p[j].toolType=MotionEvent.TOOL_TYPE_FINGER;c[j]=new MotionEvent.PointerCoords();int[] xy=new int[2];views[j].getLocationInWindow(xy);c[j].x=xy[0]+views[j].getWidth()*.72f;c[j].y=xy[1]+views[j].getHeight()*.3f;c[j].pressure=c[j].size=1;}
  MotionEvent e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,views.length,p,c,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);try{a.dispatchTouchEvent(e);}finally{e.recycle();}
 }
 static long[] observed(FlightActivity a)throws Exception{
  long[] x=new long[6];CountDownLatch l=new CountDownLatch(1);
  a.observeRuntime((r,t,tr,b,c,g)->{x[0]=r;x[1]=t;x[2]=tr;x[3]=b?1:0;x[4]=c;x[5]=g;l.countDown();});need(l.await(12,TimeUnit.SECONDS),"GL snapshot");return x;
 }
 static String run(Instrumentation i)throws Exception {
  Context app=i.getTargetContext();SharedPreferences prefs=app.getSharedPreferences("fpv-display",0);boolean had=prefs.contains("hide-hud"),was=prefs.getBoolean("hide-hud",false);
  prefs.edit().putBoolean("hide-hud",false).commit();FlightActivity a=null;
  try{
   a=(FlightActivity)i.startActivitySync(new Intent(app,FlightActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));final FlightActivity f=a;
   i.runOnMainSync(()->f.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
   waitFor(()->f.landmarkFrames>2&&ui(i,()->f.hasWindowFocus()&&f.hudLayout()!=null&&f.getResources().getConfiguration().orientation==2),"landscape renderer");
   i.runOnMainSync(()->{
    View l=v(f,"左右转向"),r=v(f,"左右横移");long start=SystemClock.uptimeMillis();
    touch(f,start,0,new int[]{2},l);touch(f,start,5|(1<<8),new int[]{2,3},l,r);
    need(f.controlSnapshot().leftHeld&&f.controlSnapshot().rightHeld,"two real touches");
    touch(f,start,6,new int[]{2,3},l,r);need(!f.controlSnapshot().leftHeld&&f.controlSnapshot().rightHeld,"single release");
    touch(f,start,3,new int[]{3},r);need(!f.controlSnapshot().rightHeld,"cancel");
   });
   waitFor(()->f.sceneTimeUs>100000,"running world");long[] p=observed(f);
   if(p[0]!=Flight.MANUAL){SystemClock.sleep(180);p=observed(f);}
   need(p[0]==Flight.MANUAL&&p[2]>0&&p[3]==1&&p[4]>0&&p[5]==0,"actual route/mesh/budget and sampled CPU, not guessed GPU");
   i.runOnMainSync(()->{v(f,"收起观景控件").performClick();need(!v(f,"左右转向").isShown()&&v(f,"录制虚拟烟花").isShown(),"hide scene HUD but keep record control");v(f,"显示观景控件").performClick();need(v(f,"左右转向").isShown()&&v(f,"录制虚拟烟花").isShown(),"restored HUD");f.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);});
   waitFor(()->ui(i,()->f.getResources().getConfiguration().orientation==1&&v(f,"左右横移").isShown()),"portrait HUD");
   long[] n=observed(f);need(n[1]>=p[1]&&n[0]==Flight.MANUAL,"no simulation restart");
   i.runOnMainSync(f::finish);waitFor(()->ui(i,()->f.isDestroyed()&&f.controlSnapshot().closed),"destroy");
   return "\nSKYBLOOM_P1_RUNTIME_ACTIVITY_PASS split touch, route, real budget/geometry, HUD, rotation, destruction\n";
  }finally{if(a!=null&&!a.isFinishing()){final FlightActivity f=a;i.runOnMainSync(f::finish);}SharedPreferences.Editor e=prefs.edit();if(had)e.putBoolean("hide-hud",was);else e.remove("hide-hud");e.commit();}
 }
}
