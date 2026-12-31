package cn.sky.bloom;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;
import static android.opengl.GLES20.*;

/** An entirely fictional scenic view; GL preview and export render the same world. */
public final class FlightActivity extends Activity {
  static final String[] ROUTES={"手动飞行","曲线穿花","环绕巡航","俯冲拉升","海湾穿越"};
  private static final String RECORD_ACCESS="录制虚拟烟花；长按重播并录制30秒";
  private FrameLayout root;
  private GLSurfaceView sky;
  private Pilot pilot;
  private FlightInsetControls inset;
  private volatile boolean observerPrimary; private boolean recordBoth;
  private boolean hint,fastBlink,tealDot,hideWhenLow;
  private int observerPointer=-1;private float observerX,observerY;
  private Stick left,right;
  private TextView exit,route,toggle,record,recordStatus;
  private SharedPreferences prefs;
  private FlightControls controls;
  private FlightHudLayout hud;
  private FlightRecordingUi.State recordingUi;
  private FlightControls.Handle lookHandle;
  private boolean leftHand;
  private volatile boolean reflections=true,resumed;
  private final int[] rootLocation=new int[2];
  volatile int renderedFrames,particleFrames,landmarkFrames,successfulRecordingStarts,replayCount;
  volatile long sceneTimeUs;
  volatile int sceneCueCount;
  /** Published on demand for actual instrumentation. No caller-controlled graphics/clock values. */
  FlightControls.Snapshot controlSnapshot(){return controls.snapshot();}
  FlightHudLayout hudLayout(){return hud;}
  FlightRecordingUi.View recordingView(){return recordingUi.view();}
  // Null unless an isolated instrumentation observes the scene. Snapshot records real rendered values.
  // Read only; allocated on explicit instrumentation requests, never per frame.
  interface RuntimeObserver {void read(int route,long worldUs,int triangles,boolean sameBudget,long cpu,long gpu);}
  void observeRuntime(RuntimeObserver observer){sky.queueEvent(()->{
    FlightSceneRenderer r=pilot.renderer;FlightQuality.Metrics m=pilot.quality.metrics();
    observer.read(pilot.flight.mode,pilot.flight.timeUs(),r==null?0:r.scenery().lastTriangles,
      r!=null&&pilot.frameBudget!=null&&r.lastDrawBudget==pilot.frameBudget,m.cpuCount,m.gpuCount);
  });}
  interface FrameWitness { void sample(long worldUs,long observedNs); }
  volatile FrameWitness frameWitness;
  interface DualWitness {
    void encoded(boolean before,long rawNs,long us,int w,int h,FlightDualRecordingUi.Bounds bounds,boolean include,boolean observer);
  }
  volatile DualWitness dualWitness;
  interface DualObserver{void read(boolean observer,long world,long draws,long composites,boolean shown,boolean presented,double yaw,double pitch);}
  void observeDual(DualObserver out){sky.queueEvent(()->{
    FlightDualPresentation d=pilot.dual;FlightDualView.Snapshot v=d.state==null?null:d.state.snapshot();
    out.read(d.observer(),pilot.flight.timeUs(),d.actualDraws,d.actualComposites,d.visiblyPresented(),v!=null&&v.insetCompositionReady,
      v==null?0:v.observerPose.yaw,v==null?0:v.observerPose.pitch);
  });}

  // Disposable software QA reads anonymous counters, never audio samples.
  void observePreviewAudio(java.util.function.Consumer<Sound.PreviewStats> out){sky.queueEvent(()->{
    Sound sound=pilot.flight.show.sound;out.accept(sound==null?null:sound.previewStats());
  });}
  Mix copyReplayAudioForTest(int samples)throws java.io.IOException{
    if(frameWitness==null||samples<1||samples>30*Mix.RATE)throw new IllegalStateException("no replay QA");
    return FlightRecorder.copyAudio(pilot.flight.show.sound,0,samples);
  }
  private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
  private TextView button(String title,String desc){
    TextView v=new TextView(this);v.setText(title);v.setTextSize(15);v.setTextColor(0xffffffff);
    v.setGravity(Gravity.CENTER);v.setSingleLine(true);
    v.setEllipsize(android.text.TextUtils.TruncateAt.END);v.setFocusable(true);
    v.setBackground(Options.bg(0xc3273146,dp(22)));v.setContentDescription(desc);
    root.addView(v,0,0);return v;
  }
  @Override public void onCreate(Bundle state){
    super.onCreate(state);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    prefs=getSharedPreferences("fpv-display",MODE_PRIVATE);
    leftHand=prefs.getBoolean("left-hand",false);reflections=prefs.getBoolean("water-reflections",true);
    recordBoth=prefs.getBoolean("record-both",false);hint=prefs.getBoolean("observer-hint",false);
    fastBlink=prefs.getBoolean("observer-fast",false);tealDot=prefs.getBoolean("observer-teal",false);hideWhenLow=prefs.getBoolean("inset-hide-low",false);
    controls=new FlightControls(Flight.BAY,prefs.getBoolean("reduce-motion",false));
    root=new FrameLayout(this);root.setMotionEventSplittingEnabled(true);
    sky=new GLSurfaceView(this);sky.setEGLContextClientVersion(2);sky.setEGLConfigChooser(FlightRecorder.configChooser());
    int[] saved=Options.load(this),options=Options.def.clone();
    for(int key:new int[]{3,6,Quality.KEY,Mix.SOURCE,Show.TRAIL_WIDTH_KEY,Show.TRAIL_DENSITY_KEY,Show.ASCENT_LENGTH_KEY,Show.ASCENT_WIDTH_KEY,Show.ASCENT_DENSITY_KEY,Show.ASCENT_RATIO_KEY})options[key]=saved[key];
    ArtCollection originals=ArtEditor.collection(getSharedPreferences("sparkArt",0));
    FlightArtBridge.Selection library=FlightArtBridge.capture(originals,saved);
    pilot=new Pilot(library.copyVisualOptions(saved),library,saved,originals);
    recordingUi=FlightRecordingUi.initial(pilot.recorder.snapshot(),prefs.getBoolean("hide-hud",false));
    sky.setRenderer(pilot);sky.setOnTouchListener((v,e)->backgroundTouch(e));root.addView(sky);
    exit=button("退出","退出虚拟观景");exit.setOnClickListener(v->finish());
    route=button("海湾穿越  ▾","选择观景路线");route.setOnClickListener(v->routeMenu());
    toggle=button("收起","收起观景控件；长按设置");toggle.setOnClickListener(v->{
      recordingUi=recordingUi.withHudHidden(!recordingUi.hudHidden);
      prefs.edit().putBoolean("hide-hud",recordingUi.hudHidden).apply();cancelPointers();layoutHud();
    });toggle.setOnLongClickListener(v->{settings();return true;});
    left=new Stick(FlightControls.Target.LEFT);right=new Stick(FlightControls.Target.RIGHT);
    root.addView(left,0,0);root.addView(right,0,0);
    record=button("录制",RECORD_ACCESS);record.setBackground(Options.bg(0xc09b3850,dp(22)));
    record.setOnClickListener(v->{
      FlightRecordingUi.View view=recordingUi.view();
      if(view.canStart)request(FlightRecordingUi.Action.START,false);
      else if(view.canSave)request(FlightRecordingUi.Action.SAVE,false);
      else if(view.canCancel&&!recordingUi.atLimit)request(FlightRecordingUi.Action.CANCEL,false);
    });
    record.setOnLongClickListener(v->{
      if(recordingUi.view().canStart)request(FlightRecordingUi.Action.START,true);
      else if(recordingUi.view().canCancel)request(FlightRecordingUi.Action.CANCEL,false);
      return true;
    });
    recordStatus=button("","录像状态");recordStatus.setFocusable(false);recordStatus.setTextSize(12);
    inset=new FlightInsetControls(root,prefs,new FlightInsetControls.Host(){
      public void inset(FlightDualRecordingUi.Bounds b,int w,int h){sky.queueEvent(()->pilot.dual.inset(b,w,h));}
      public void swap(){sky.queueEvent(()->{if(pilot.dual.swap()){
        if(pilot.dual.observer()&&pilot.flight.mode==Flight.MANUAL)pilot.flight.freezeManual();
        observerPrimary=pilot.dual.observer();runOnUiThread(()->{if(!isDestroyed()){cancelPointers();layoutHud();}});}});}
    });
    root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)layoutHud();});
    root.setOnApplyWindowInsetsListener((v,insets)->{v.post(this::layoutHud);return insets;});
    setContentView(root);root.post(this::layoutHud);
    Toast.makeText(this,"轻推摇杆接管，拖动天空环视；长按录制可重播30秒",Toast.LENGTH_SHORT).show();
  }
  private void routeMenu(){
    if(observerPrimary)return;
    final long token=controls.openOverlay();if(token==0)return;forgetPointers();
    AlertDialog dialog=new AlertDialog.Builder(this).setTitle("飞行方式")
      .setSingleChoiceItems(ROUTES,controls.snapshot().selectedPreset,(d,index)->{
        controls.selectOverlayPreset(token,index);syncRoute();d.dismiss();
      }).setNeutralButton("重播30秒",(d,w)->{if(controls.closeOverlay(token))replayOnly();})
      .setPositiveButton("观景设置",(d,w)->settings()).create();
    dialog.setOnDismissListener(d->controls.closeOverlay(token));dialog.show();
  }
  private FlightObserverView.Style markerStyle(){return new FlightObserverView.Style(tealDot?0x53f5ec:0xffdc80,fastBlink?700000L:1200000L,hint);}
  private void settings(){
    final long token=controls.openOverlay();if(token==0)return;forgetPointers();
    boolean[] chosen={controls.snapshot().reducedMotion,leftHand,reflections,recordBoth,hint,fastBlink,tealDot,hideWhenLow};
    AlertDialog dialog=new AlertDialog.Builder(this).setTitle("观景设置").setMultiChoiceItems(
      new String[]{"减弱环视与倾斜","录制按钮靠左","显示水面反光","录像包含小窗（默认仅主画面）","离屏方向提示","定位点快速闪烁","定位点使用青色","低画质时暂停小窗"},chosen,(d,i,on)->{
        if(i==0){controls.setReducedMotion(on);prefs.edit().putBoolean("reduce-motion",on).apply();}
        if(i==1){leftHand=on;prefs.edit().putBoolean("left-hand",on).apply();layoutHud();}
        if(i>=4){
          if(i==4)hint=on;if(i==5)fastBlink=on;if(i==6)tealDot=on;if(i==7)hideWhenLow=on;
          prefs.edit().putBoolean("observer-hint",hint).putBoolean("observer-fast",fastBlink).putBoolean("observer-teal",tealDot).putBoolean("inset-hide-low",hideWhenLow).apply();
          FlightObserverView.Style style=markerStyle();boolean low=hideWhenLow;sky.queueEvent(()->{pilot.dual.style=style;pilot.dual.hideWhenLow=low;pilot.dual.clearCache();});
        }
        if(i==3){recordBoth=on;prefs.edit().putBoolean("record-both",on).apply();sky.queueEvent(()->pilot.dual.choose(on));}
        if(i==2){reflections=on;prefs.edit().putBoolean("water-reflections",on).apply();}
      }).setNeutralButton("显示/隐藏小窗",(d,w)->inset.toggle()).setPositiveButton("完成",null).create();
    dialog.setOnDismissListener(d->controls.closeOverlay(token));dialog.show();
  }
  private void replayOnly(){
    if(recordingUi.view().canStart&&controls.selectPreset(Flight.BAY)){
      syncRoute();forgetPointers();sky.queueEvent(()->{if(resumed&&!pilot.recorder.snapshot().busy())pilot.replayOnGl();});
    }
  }
  private void syncRoute(){
    if(route==null)return;
    String name=ROUTES[controls.snapshot().selectedPreset];route.setText(name+"  ▾");route.setContentDescription("选择观景路线："+name);
  }
  private void forgetPointers(){lookHandle=null;if(left!=null)left.resetLocal();if(right!=null)right.resetLocal();}
  private void cancelPointers(){observerPointer=-1;controls.cancelAll();forgetPointers();if(inset!=null)inset.cancel();}
  private boolean backgroundTouch(MotionEvent e){
    int action=e.getActionMasked();
    if(observerPrimary){
      if(action==MotionEvent.ACTION_DOWN){observerPointer=e.getPointerId(0);observerX=e.getX();observerY=e.getY();return true;}
      int at=e.findPointerIndex(observerPointer);
      if(action==MotionEvent.ACTION_MOVE&&at>=0){
        float x=e.getX(at),y=e.getY(at);double dx=(observerX-x)/Math.max(1,sky.getWidth())*2.3,dy=(y-observerY)/Math.max(1,sky.getHeight())*1.8;
        observerX=x;observerY=y;sky.queueEvent(()->pilot.dual.turn(dx,dy));
      }else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_UP&&e.getPointerId(e.getActionIndex())==observerPointer)observerPointer=-1;
      return true;
    }
    if(action==MotionEvent.ACTION_DOWN){
      if(recordingUi.hudHidden)return true;
      lookHandle=controls.begin(FlightControls.Target.LOOK,e.getPointerId(0),lookX(e,0),lookY(e,0));return true;
    }
    FlightControls.Handle h=lookHandle;if(h==null)return true;
    int at=e.findPointerIndex(h.pointerId);
    if(at<0||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_UP||
        action==MotionEvent.ACTION_POINTER_UP&&e.getPointerId(e.getActionIndex())==h.pointerId){
      controls.release(h);lookHandle=null;
    }else if(action==MotionEvent.ACTION_MOVE&&!controls.move(h,lookX(e,at),lookY(e,at)))lookHandle=null;
    return true;
  }
  private float lookX(MotionEvent e,int i){return 2*e.getX(i)/Math.max(1,sky.getWidth())-1;}
  private float lookY(MotionEvent e,int i){return 1-2*e.getY(i)/Math.max(1,sky.getHeight());}
  private void place(View v,FlightHudLayout.Rect rect,boolean visible){
    if(!visible||rect.isEmpty()){v.setVisibility(View.GONE);return;}
    int x=dp(rect.left),y=dp(rect.top),w=dp(rect.right)-x,h=dp(rect.bottom)-y;
    FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)v.getLayoutParams();
    if(p.width!=w||p.height!=h||p.leftMargin!=x||p.topMargin!=y||p.gravity!=(Gravity.TOP|Gravity.LEFT)){
      p.width=w;p.height=h;p.gravity=Gravity.TOP|Gravity.LEFT;p.leftMargin=x;p.topMargin=y;v.setLayoutParams(p);
    }
    v.setVisibility(View.VISIBLE);
  }
  private void layoutHud(){
    if(recordStatus==null||root.getWidth()<1||root.getHeight()<1)return;
    WindowInsets ins=root.getRootWindowInsets();root.getLocationInWindow(rootLocation);View decor=getWindow().getDecorView();
    int il=0,it=0,ir=0,ib=0;if(ins!=null){
      il=Math.max(0,ins.getSystemWindowInsetLeft()-rootLocation[0]);it=Math.max(0,ins.getSystemWindowInsetTop()-rootLocation[1]);
      ir=Math.max(0,ins.getSystemWindowInsetRight()-(decor.getWidth()-rootLocation[0]-root.getWidth()));
      ib=Math.max(0,ins.getSystemWindowInsetBottom()-(decor.getHeight()-rootLocation[1]-root.getHeight()));
      DisplayCutout cut=ins.getDisplayCutout();if(cut!=null){il=Math.max(il,cut.getSafeInsetLeft()-rootLocation[0]);it=Math.max(it,cut.getSafeInsetTop()-rootLocation[1]);
        ir=Math.max(ir,cut.getSafeInsetRight()-(decor.getWidth()-rootLocation[0]-root.getWidth()));ib=Math.max(ib,cut.getSafeInsetBottom()-(decor.getHeight()-rootLocation[1]-root.getHeight()));}
    }
    float den=getResources().getDisplayMetrics().density;FlightRecordingUi.View rv=recordingUi.view();
    FlightHudLayout next=FlightHudLayout.of((int)(root.getWidth()/den),(int)(root.getHeight()/den),(int)Math.ceil(il/den),(int)Math.ceil(it/den),
      (int)Math.ceil(ir/den),(int)Math.ceil(ib/den),getResources().getConfiguration().fontScale,leftHand?FlightHudLayout.Hand.LEFT:FlightHudLayout.Hand.RIGHT,rv.sceneHudVisible,rv.recordingStripVisible);
    if(next.padsChangedFrom(hud)){controls.layoutChanged();forgetPointers();}hud=next;
    place(exit,hud.exit,true);place(route,hud.route,!observerPrimary);place(toggle,hud.hudToggle,true);
    place(left,hud.leftPad,!observerPrimary);place(right,hud.rightPad,!observerPrimary);place(record,hud.record,true);
    toggle.setText(recordingUi.hudHidden?"显示":"收起");toggle.setContentDescription(recordingUi.hudHidden?"显示观景控件；长按设置":"收起观景控件；长按设置");
    syncRoute();paintRecording();if(inset!=null)inset.layout(hud);
  }
  private String progressText(FlightRecordingUi.View v){
    return recordingUi.phase==FlightRecorderState.Phase.RECORDING?v.elapsedText:v.statusText;
  }
  private void paintRecording(){
    if(hud==null)return;FlightRecordingUi.View v=recordingUi.view();
    String label=v.canStart?"录制":v.canSave?"保存":v.canCancel&&!recordingUi.atLimit?"取消":"请稍候";
    boolean busy=recordingUi.phase==FlightRecorderState.Phase.PREPARING||recordingUi.phase==FlightRecorderState.Phase.RECORDING||
      recordingUi.phase==FlightRecorderState.Phase.STOPPING||recordingUi.phase==FlightRecorderState.Phase.SAVING;
    boolean info=busy||recordingUi.pending!=null||v.statusText.contains("重试");
    String status=progressText(v);
    record.setText(hud.inlineRecordStatus&&info&&recordingUi.phase==FlightRecorderState.Phase.RECORDING?label+" "+status:label);
    record.setTextSize(hud.inlineRecordStatus&&busy?12:15);
    record.setEnabled(v.canStart||v.canSave||v.canCancel);
    record.setContentDescription(v.canStart?RECORD_ACCESS:label+"，"+v.statusText+" "+v.elapsedText+" "+v.resolutionText+"；长按取消");
    recordStatus.setText(status);recordStatus.setContentDescription(status);place(recordStatus,hud.recordStatus,info);
  }
  private void request(FlightRecordingUi.Action action,boolean replay){
    FlightRecordingUi.Decision d=recordingUi.click(action);if(d.command==null)return;
    recordingUi=d.state;paintRecording();if(replay){controls.selectPreset(Flight.BAY);forgetPointers();syncRoute();}
    FlightRecordingUi.Command cmd=d.command;long epoch=controls.snapshot().epoch;
    sky.queueEvent(()->{
      FlightRecorderState.Snapshot s=pilot.recorder.snapshot();boolean ok=false;
      if(resumed&&s.generation==cmd.generation){
        if(cmd.action==FlightRecordingUi.Action.START&&!s.busy()&&controls.snapshot().epoch==epoch){
          if(replay)pilot.replayOnGl();ok=pilot.startRecord(replay);
        }else if(cmd.action==FlightRecordingUi.Action.SAVE&&s.phase==FlightRecorderState.Phase.RECORDING&&s.frames>=2&&!s.atLimit()){
          pilot.recorder.stop();ok=true;
        }else if(cmd.action==FlightRecordingUi.Action.CANCEL&&s.busy()){
          pilot.recorder.cancel();if(pilot.recorder.rendering())pilot.recorder.discard();ok=true;
        }
      }
      if(!ok)runOnUiThread(()->{if(!isDestroyed()&&recordingUi.pending==cmd){recordingUi=recordingUi.rejected(cmd);paintRecording();}});
    });
  }
  FlightRecorderState.Snapshot recordingSnapshot(){return pilot.recorder.snapshot();}
  private void recordChanged(FlightRecorderState.Snapshot s,Uri uri){
    if(isDestroyed()||isFinishing())return;FlightRecordingUi.State prev=recordingUi;recordingUi=prev.observe(s);
    if(recordingUi==prev)return;paintRecording();
    if(prev.generation==recordingUi.generation&&prev.phase==recordingUi.phase)return;
    String msg=null;
    if(s.phase==FlightRecorderState.Phase.SAVED){
      msg=uri==null?"录像保存状态异常":recordingUi.view().statusText.replace("录像已保存","已保存到相册")+
        (s.realtime&&s.durationUs()>0?String.format(Locale.ROOT," · 实录 %.1f 帧/秒",s.frames*1_000_000.0/s.durationUs()):"");
    }else if(s.phase==FlightRecorderState.Phase.FAILED||s.phase==FlightRecorderState.Phase.CANCELLED)msg=recordingUi.view().statusText;
    if(msg!=null)Toast.makeText(this,msg,Toast.LENGTH_LONG).show();
  }
  @Override public boolean dispatchTouchEvent(MotionEvent e){
    if(e.getActionMasked()==MotionEvent.ACTION_CANCEL&&controls!=null)cancelPointers();
    return super.dispatchTouchEvent(e);
  }
  @Override public void onWindowFocusChanged(boolean has){
    super.onWindowFocusChanged(has);if(!has&&controls!=null)cancelPointers();
  }
  @Override protected void onResume(){
    super.onResume();controls.resume();resumed=true;sky.onResume();
  }
  @Override protected void onPause(){
    resumed=false;controls.pause();forgetPointers();
    FlightRecorderState.Phase phase=pilot.recorder.snapshot().phase;
    if(phase==FlightRecorderState.Phase.PREPARING||phase==FlightRecorderState.Phase.RECORDING)pilot.recorder.cancel();
    sky.queueEvent(pilot::pauseOnGl);sky.onPause();super.onPause();
  }
  @Override protected void onDestroy(){controls.leave();forgetPointers();super.onDestroy();}
  private final class Stick extends View{
    final FlightControls.Target side;final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);FlightControls.Handle handle;
    Stick(FlightControls.Target target){super(FlightActivity.this);side=target;setContentDescription(target==FlightControls.Target.LEFT?"左右转向，上下升降":"左右横移，上下前进后退");}
    void resetLocal(){handle=null;invalidate();}
    @Override public boolean onTouchEvent(MotionEvent e){
      int a=e.getActionMasked();boolean down=a==MotionEvent.ACTION_DOWN;
      int i=down?e.getActionIndex():handle!=null?e.findPointerIndex(handle.pointerId):-1;
      if(a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_UP||i<0||
        a==MotionEvent.ACTION_POINTER_UP&&handle!=null&&e.getPointerId(e.getActionIndex())==handle.pointerId){
        controls.release(handle);resetLocal();return true;
      }
      float x=(e.getX(i)/Math.max(1,getWidth())-.5f)/.36f,y=(.44f-e.getY(i)/Math.max(1,getHeight()))/.36f;
      if(down)handle=controls.begin(side,e.getPointerId(i),x,y);
      else if(a==MotionEvent.ACTION_MOVE&&!controls.move(handle,x,y))handle=null;
      syncRoute();invalidate();return true;
    }
    @Override protected void onDraw(Canvas c){
      FlightControls.Snapshot s=controls.snapshot();boolean a=side==FlightControls.Target.LEFT;
      float w=Math.min(getWidth(),getHeight()),cx=w*.5f,cy=w*.44f,x=a?s.leftX:s.rightX,y=a?s.leftY:s.rightY;
      ink.setStyle(Paint.Style.FILL);ink.setColor(0x68141d32);c.drawCircle(cx,cy,w*.41f,ink);
      ink.setColor(0x99d2e7ff);ink.setStrokeWidth(dp(1));ink.setStyle(Paint.Style.STROKE);c.drawCircle(cx,cy,w*.41f,ink);
      c.drawLine(cx-w*.34f,cy,cx+w*.34f,cy,ink);c.drawLine(cx,cy-w*.34f,cx,cy+w*.34f,ink);
      ink.setStyle(Paint.Style.FILL);ink.setColor((a?s.leftHeld:s.rightHeld)?0xff6ce5da:0xbbe2edff);c.drawCircle(cx+x*w*.29f,cy-y*w*.29f,w*.115f,ink);
      ink.setTextAlign(Paint.Align.CENTER);ink.setTextSize(w*.092f);ink.setColor(0xffedf5ff);c.drawText(a?"升降 · 转向":"前后 · 横移",cx,w*.97f,ink);
    }
  }
  /** A single GL-thread owner for the world, GPU state, and recorder commands. */
  private final class Pilot implements GLSurfaceView.Renderer {
    boolean lowPaused;final FlightDualPresentation dual;final Flight flight;final FlightRecorder recorder;final FlightQuality quality;
    final android.os.PowerManager power;
    FlightQuality.Budget frameBudget;
    FlightSceneRenderer renderer;int width,height;
    long last,nsRemainder,recordBaseUs,lastChoice=-1,lastUi,lastSample,lastHeaps;
    int lastUiSecond=-1,lastUiFrames=-1;boolean thermalAvailable=true;
    Pilot(int[] options,FlightArtBridge.Selection selection,int[] saved,ArtCollection originals){
      dual=new FlightDualPresentation(saved,originals);dual.choose(recordBoth);dual.style=markerStyle();dual.hideWhenLow=hideWhenLow;
      flight=new Flight(options,Flight.DEFAULT_SEED,selection);flight.useOrdinaryProgram();
      quality=new FlightQuality(Quality.level(options),FlightRecorderState.FPS);
      power=(android.os.PowerManager)getSystemService(POWER_SERVICE);
      recorder=new FlightRecorder(FlightActivity.this,FlightActivity.this::recordChanged);
    }
    void closeAudio(){if(flight.show.sound!=null)flight.show.sound.close();flight.show.sound=null;last=0;nsRemainder=0;}
    void resetPerf(){lastSample=0;lastHeaps=0;quality.resetTiming();}
    void pauseOnGl(){
      if(recorder.rendering())recorder.surfaceLost();
      dual.foreground(false);dual.release();
      if(renderer!=null){renderer.close();renderer=null;}
      closeAudio();resetPerf();
    }
    void replayOnGl(){
      if(recorder.snapshot().busy())return;
      closeAudio();flight.restart();dual.recreateWorld();lastChoice=-1;replayCount++;last=0;nsRemainder=0;resetPerf();
    }
    void ensureAudio(){
      Show show=flight.show;
      if(last==0&&show.volume>0&&show.sound==null){
        try{show.sound=new Sound(getApplicationContext(),show.opt);show.audioOffset=flight.time;flight.beginAudioAtCurrentTime();
          show.sound.startFpvAt(android.os.SystemClock.elapsedRealtimeNanos());}
        catch(java.io.IOException e){android.util.Log.w("Sky","飞行音效不可用",e);}
      }
    }
    boolean startRecord(boolean replay30){
      if(width<1||height<1||renderer==null||recorder.snapshot().busy())return false;
      ensureAudio();recordBaseUs=flight.timeUs();lastUi=0;lastUiFrames=lastUiSecond=-1;
      Show show=flight.show;
      long g=recorder.startRealtime(width,height,show.sound,Math.max(0,flight.time-show.audioOffset),replay30?30:180);
      if(g>0)successfulRecordingStarts++;
      last=SystemClock.elapsedRealtimeNanos();nsRemainder=0;resetPerf();return g>0;
    }
    @Override public void onSurfaceCreated(GL10 gl,EGLConfig cfg){
      if(recorder.rendering())recorder.surfaceLost();dual.foreground(true);renderer=new FlightSceneRenderer(flight.scene);
      glClearColor(.016f,.028f,.068f,1);glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);last=0;nsRemainder=0;resetPerf();
    }
    @Override public void onSurfaceChanged(GL10 gl,int w,int h){
      width=Math.max(1,w);height=Math.max(1,h);dual.viewport(width,height);glViewport(0,0,width,height);resetPerf();
    }
    private void drawScene(int w,int h,boolean commit){
      frameBudget=quality.budget();FlightRecorderState.Snapshot s=recorder.snapshot();
      int count=dual.draw(flight,renderer,w,h,quality,reflections,s.phase==FlightRecorderState.Phase.RECORDING,s.generation,SystemClock.elapsedRealtimeNanos());Show show=flight.show;
      boolean lowNow=dual.rect!=null&&dual.rate.status()==FlightDualViewBudget.Status.LOW_DISABLED;
      if(lowPaused!=lowNow){lowPaused=lowNow;runOnUiThread(()->{if(!isDestroyed()&&inset!=null)inset.setPaused(lowNow);});}
      if(commit&&show.sound!=null)show.sound.commitFrame(flight.time-show.audioOffset);
      renderedFrames++;if(count>0)particleFrames++;if(renderer.landmarkCount>0)landmarkFrames++;
      sceneTimeUs=flight.timeUs();sceneCueCount=flight.snapshot().activeCues.size()+(flight.ordinary==null?0:flight.ordinary.shots.size());
    }
    void advance(long us,FlightControls.Snapshot input){
      if(observerPrimary)flight.advanceTo(us,0,0,0,0);else flight.advanceTo(us,input.leftX,input.leftY,input.rightX,input.rightY);
    }
    @Override public void onDrawFrame(GL10 gl){
      if(renderer==null||width<1||height<1||!resumed)return;
      long now=SystemClock.elapsedRealtimeNanos(),cpuStart=Debug.threadCpuTimeNanos();
      try {
        FlightControls.Snapshot input=controls.snapshot();
        if(input.selectionRevision!=lastChoice){if(!observerPrimary)flight.select(input.selectedPreset);lastChoice=input.selectionRevision;}
        if(!observerPrimary)flight.setViewOffset(input.lookX,input.lookY,input.comfortScale);
        ensureAudio();long delta=last==0?0:Math.max(0,now-last);last=now;
        if(recorder.rendering()){
          boolean painted=recorder.drawRealtime(width,height,(w,h,sampleUs)->{
            FrameWitness witness=frameWitness;
            if(witness!=null)witness.sample(recordBaseUs+sampleUs,SystemClock.elapsedRealtimeNanos());
            FlightRecorderState.Snapshot live=recorder.snapshot();long rawNs=recorder.proposedRealtimePtsNs(live.generation);
            if(rawNs/1000!=sampleUs)throw new IllegalStateException("recording PTS mismatch");
            dual.beginSample(live.generation);advance(recordBaseUs+sampleUs,input);drawScene(w,h,true);
            DualWitness witnessDual=dualWitness;
            if(witnessDual!=null)witnessDual.encoded(true,rawNs,sampleUs,w,h,dual.rect,false,dual.latestMainObserver);
            dual.encodeComposition(flight,w,h,rawNs);
            if(witnessDual!=null)witnessDual.encoded(false,rawNs,sampleUs,w,h,dual.rect,dual.lastEncodedInset,dual.latestMainObserver);
          });
          if(painted&&dual.lastEncodedInset)dual.presentedPreview();
          FlightRecorderState.Snapshot snap=recorder.snapshot();int seconds=(int)(snap.durationUs()/1_000_000L);
          if(snap.phase==FlightRecorderState.Phase.RECORDING&&(seconds!=lastUiSecond||lastUiFrames<2&&snap.frames>=2||now-lastUi>=500_000_000L)){
            lastUiSecond=seconds;lastUiFrames=snap.frames;lastUi=now;
            runOnUiThread(()->{if(!isDestroyed()){FlightRecordingUi.State old=recordingUi;recordingUi=recordingUi.progress(snap);if(recordingUi!=old)paintRecording();}});
          }
          if(!painted&&!android.opengl.EGL14.EGL_NO_CONTEXT.equals(android.opengl.EGL14.eglGetCurrentContext()))drawScene(width,height,false);
          nsRemainder=0;
        }else{
          FlightRecorderState.Snapshot terminal=recorder.snapshot();
          if(terminal.phase==FlightRecorderState.Phase.STOPPING||terminal.phase==FlightRecorderState.Phase.SAVING||
             terminal.phase==FlightRecorderState.Phase.SAVED||terminal.phase==FlightRecorderState.Phase.CANCELLED||terminal.phase==FlightRecorderState.Phase.FAILED)
            dual.finishGeneration(terminal.generation);
          long ns=delta+nsRemainder;nsRemainder=ns%1000;
          flight.advancePreviewTo(flight.timeUs()+ns/1000,observerPrimary?0:input.leftX,observerPrimary?0:input.leftY,observerPrimary?0:input.rightX,observerPrimary?0:input.rightY);drawScene(width,height,true);
        }
        // Recorder has submitted and blitted its pristine source; UI is never in the texture.
        // MAIN_ONLY draws its inset only on this default (preview) surface.
        if(!recorder.rendering()||!dual.lastEncodedInset)dual.composite(flight,width,height);
      } finally {
        long interval=lastSample>0?now-lastSample:-1,cpu=Debug.threadCpuTimeNanos()-cpuStart;lastSample=now;
        long heap=-1,nativeHeap=-1;int thermal=FlightQuality.THERMAL_UNKNOWN;
        if(lastHeaps==0||now-lastHeaps>=2_000_000_000L){
          lastHeaps=now;Runtime rt=Runtime.getRuntime();heap=rt.totalMemory()-rt.freeMemory();nativeHeap=Debug.getNativeHeapAllocatedSize();
          if(thermalAvailable&&power!=null){try{thermal=power.getCurrentThermalStatus();}
            catch(SecurityException|UnsupportedOperationException noThermal){thermalAvailable=false;}}
        }
        // Thread CPU and actual callback interval are distinct. Do not invent GPU times.
        quality.observe(now,interval>0&&interval<=10_000_000_000L?interval:-1,cpu>=0&&cpu<=10_000_000_000L?cpu:-1,
          FlightQuality.UNKNOWN,heap,nativeHeap,thermal);
      }
    }
  }
}
