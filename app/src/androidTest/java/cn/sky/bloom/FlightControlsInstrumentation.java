package cn.sky.bloom;

import android.app.Instrumentation;
import android.content.Context;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Isolated Android input-contract check. P1 integration registers run(this)
 * from the existing StartupNoticeInstrumentation, then exercises the actual
 * FlightActivity adapter too. This synthetic View has no window, camera,
 * sensors, hardware or external connections; it verifies real Android
 * MotionEvent multi-pointer indices and dispatch into the pure UI state.
 * Passing this alone does NOT establish production Activity wiring or device feel.
 */
final class FlightControlsInstrumentation {
  private FlightControlsInstrumentation(){}

  static void run(Instrumentation host) {
    AtomicReference<Throwable> error=new AtomicReference<>();
    host.runOnMainSync(()->{
      try{exercise(host.getTargetContext());}
      catch(Throwable t){error.set(t);}
    });
    if(error.get()!=null)throw new AssertionError("virtual control instrumentation",error.get());
    host.waitForIdleSync();
    android.os.Bundle report=new android.os.Bundle();
    report.putString("stream","\nSKYBLOOM_FPV_INPUT_ADAPTER_PASS synthetic Android MotionEvent dispatch, two pointer slots, individual UP, extra finger, reordered/missing indices, CANCEL, look arbitration, overlay, layout, pause/resume and leave; production Activity wiring not included\n");
    host.sendStatus(0,report);
  }

  private static void require(boolean ok,String name){if(!ok)throw new AssertionError(name);}

  private static final class Surface extends View {
    final FlightControls controls=new FlightControls(4,false);
    final Map<Integer,FlightControls.Handle> handles=new HashMap<>();
    Surface(Context context){
      super(context);
      setContentDescription("虚拟观景控件触控验收面");
      setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    private FlightControls.Target region(float x){
      return x<getWidth()*.4f?FlightControls.Target.LEFT:
          x>getWidth()*.6f?FlightControls.Target.RIGHT:FlightControls.Target.LOOK;
    }
    private float axisX(FlightControls.Target target,float x){
      if(target==FlightControls.Target.LOOK)return x/getWidth()*2f-1f;
      float center=getWidth()*(target==FlightControls.Target.LEFT?.2f:.8f);
      return (x-center)/(getWidth()*.2f);
    }
    private float axisY(float y){return (getHeight()*.5f-y)/(getHeight()*.5f);}
    private void release(int id){
      FlightControls.Handle h=handles.remove(id);
      if(h!=null)controls.release(h);
    }
    private void start(MotionEvent e,int index){
      int id=e.getPointerId(index);
      float x=e.getX(index),y=e.getY(index);
      FlightControls.Target t=region(x);
      FlightControls.Handle h=controls.begin(t,id,axisX(t,x),axisY(y));
      if(h!=null)handles.put(id,h);
    }
    void reset(){handles.clear();controls.cancelAll();}
    void pauseAdapter(){handles.clear();controls.pause();}
    void resumeAdapter(){handles.clear();controls.resume();}
    void leaveAdapter(){handles.clear();controls.leave();}
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
      handles.clear();controls.layoutChanged();
    }
    @Override public boolean onTouchEvent(MotionEvent e){
      int a=e.getActionMasked();
      if(a==MotionEvent.ACTION_DOWN){reset();start(e,e.getActionIndex());}
      else if(a==MotionEvent.ACTION_POINTER_DOWN)start(e,e.getActionIndex());
      else if(a==MotionEvent.ACTION_POINTER_UP)release(e.getPointerId(e.getActionIndex()));
      else if(a==MotionEvent.ACTION_UP){release(e.getPointerId(e.getActionIndex()));reset();}
      else if(a==MotionEvent.ACTION_CANCEL)reset();
      else if(a==MotionEvent.ACTION_MOVE){
        Iterator<Map.Entry<Integer,FlightControls.Handle>> it=handles.entrySet().iterator();
        while(it.hasNext()){
          Map.Entry<Integer,FlightControls.Handle> entry=it.next();
          int index=e.findPointerIndex(entry.getKey());
          FlightControls.Handle h=entry.getValue();
          if(index<0){controls.release(h);it.remove();continue;}
          if(!controls.move(h,axisX(h.target,e.getX(index)),axisY(e.getY(index))))it.remove();
        }
      }
      return true;
    }
  }

  private static void event(Surface s,long time,int action,int index,int[] ids,float... xy){
    require(ids.length>0&&xy.length==ids.length*2,"fixture pointer coordinates");
    MotionEvent.PointerProperties[] p=new MotionEvent.PointerProperties[ids.length];
    MotionEvent.PointerCoords[] c=new MotionEvent.PointerCoords[ids.length];
    for(int i=0;i<ids.length;i++){
      p[i]=new MotionEvent.PointerProperties();p[i].id=ids[i];p[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
      c[i]=new MotionEvent.PointerCoords();c[i].x=xy[2*i];c[i].y=xy[2*i+1];c[i].pressure=1;c[i].size=1;
    }
    int actual=action;
    if(action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_POINTER_UP)
      actual|=index<<MotionEvent.ACTION_POINTER_INDEX_SHIFT;
    MotionEvent e=MotionEvent.obtain(time,time+10,actual,ids.length,p,c,0,0,1,1,0,0,
        InputDevice.SOURCE_TOUCHSCREEN,0);
    try{
      require(e.getActionMasked()==action,"masked action");
      if(action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_POINTER_UP)
        require(e.getActionIndex()==index,"actual pointer action index");
      require(s.dispatchTouchEvent(e),"test view accepted actual touch dispatch");
    }finally{e.recycle();}
  }

  private static void neutral(FlightControls.Snapshot a,String label){
    require(!a.leftHeld&&!a.rightHeld&&!a.lookHeld&&
        a.leftX==0&&a.leftY==0&&a.rightX==0&&a.rightY==0&&a.lookX==0&&a.lookY==0,
        label+" resets controls");
  }

  private static void exercise(Context context){
    Surface s=new Surface(context);
    s.layout(0,0,1000,600);
    require(s.getContentDescription()!=null&&s.getImportantForAccessibility()==View.IMPORTANT_FOR_ACCESSIBILITY_YES,
        "fixture surface accessibility");
    FlightControls c=s.controls;
    long time=SystemClock.uptimeMillis();
    event(s,time,MotionEvent.ACTION_DOWN,0,new int[]{3},200,300);
    require(c.snapshot().leftHeld&&c.snapshot().selectedPreset==4&&c.snapshot().leftX==0,
        "centre contact does not switch preset");
    event(s,time,MotionEvent.ACTION_POINTER_DOWN,1,new int[]{3,9},200,300,900,300);
    require(c.snapshot().leftHeld&&c.snapshot().rightHeld&&c.snapshot().selectedPreset==0,
        "second pointer acquires other pad");
    event(s,time,MotionEvent.ACTION_MOVE,0,new int[]{9,3},900,200,100,200);
    FlightControls.Snapshot both=c.snapshot();
    require(both.leftX<0&&both.leftY>0&&both.rightX>0&&both.rightY>0,
        "pointer index reorder preserves both owners");
    event(s,time,MotionEvent.ACTION_POINTER_DOWN,2,new int[]{9,3,5},900,200,100,200,160,300);
    require(s.handles.size()==2&&!s.handles.containsKey(5),"extra same-pad pointer ignored");
    event(s,time,MotionEvent.ACTION_POINTER_UP,1,new int[]{9,3,5},900,200,100,200,160,300);
    require(!c.snapshot().leftHeld&&c.snapshot().leftX==0&&c.snapshot().rightHeld,
        "single pointer up preserves other pad");
    event(s,time,MotionEvent.ACTION_MOVE,0,new int[]{5,9},100,200,1000,200);
    require(!c.snapshot().leftHeld&&c.snapshot().rightX>both.rightX,
        "extra held finger never promoted");
    event(s,time,MotionEvent.ACTION_CANCEL,0,new int[]{5,9},100,200,1000,200);
    neutral(c.snapshot(),"whole-window CANCEL");

    require(c.selectPreset(2),"resume virtual preset");
    event(s,time,MotionEvent.ACTION_DOWN,0,new int[]{6},500,300);
    event(s,time,MotionEvent.ACTION_MOVE,0,new int[]{6},560,180);
    require(c.snapshot().lookHeld&&c.snapshot().lookY>0&&c.snapshot().selectedPreset==2,
        "look is temporary scenic view offset, not takeover");
    event(s,time,MotionEvent.ACTION_POINTER_DOWN,1,new int[]{6,1},560,180,80,300);
    require(!c.snapshot().lookHeld&&c.snapshot().leftHeld&&c.snapshot().selectedPreset==0,
        "fresh pad preempts look only");
    event(s,time,MotionEvent.ACTION_POINTER_UP,0,new int[]{6,1},560,180,80,300);
    require(c.snapshot().leftHeld,"stale look UP does not clear pad");
    // Synthetic missing-index edge: drop the owner from a MOVE without UP.
    event(s,time,MotionEvent.ACTION_MOVE,0,new int[]{8},90,300);
    neutral(c.snapshot(),"missing owner index");
    event(s,time,MotionEvent.ACTION_CANCEL,0,new int[]{8},90,300);

    event(s,time,MotionEvent.ACTION_DOWN,0,new int[]{4},100,150);
    long oldEpoch=c.snapshot().epoch;
    s.layout(0,0,600,1000); // portrait/landscape geometry change
    require(c.snapshot().epoch>oldEpoch,"layout revokes handles");
    neutral(c.snapshot(),"changed layout");
    event(s,time,MotionEvent.ACTION_MOVE,0,new int[]{4},80,200);
    neutral(c.snapshot(),"stale MOVE after layout");
    event(s,time,MotionEvent.ACTION_DOWN,0,new int[]{4},80,200);
    require(c.snapshot().leftHeld,"new DOWN after layout");

    long menu=c.openOverlay(),replacement=c.openOverlay();
    require(menu!=0&&replacement!=menu&&!c.selectOverlayPreset(menu,1),"stale overlay selection");
    neutral(c.snapshot(),"overlay opened");
    event(s,time,MotionEvent.ACTION_MOVE,0,new int[]{4},100,300);
    neutral(c.snapshot(),"modal touch blocked");
    require(c.selectOverlayPreset(replacement,4),"active overlay selection");
    neutral(c.snapshot(),"preset selection");
    event(s,time,MotionEvent.ACTION_DOWN,0,new int[]{4},80,200);
    s.pauseAdapter();
    neutral(c.snapshot(),"pause");
    require(!c.snapshot().acceptingInput,"background input disabled");
    event(s,time,MotionEvent.ACTION_MOVE,0,new int[]{4},70,250);
    neutral(c.snapshot(),"background stale motion");
    s.resumeAdapter();
    neutral(c.snapshot(),"resume");
    event(s,time,MotionEvent.ACTION_DOWN,0,new int[]{4},80,200);
    require(c.snapshot().leftHeld,"new foreground contact");
    s.leaveAdapter();s.resumeAdapter();
    event(s,time,MotionEvent.ACTION_DOWN,0,new int[]{2},80,200);
    neutral(c.snapshot(),"leave");
    require(c.snapshot().closed&&!c.snapshot().acceptingInput,"leave terminal");
  }
}
