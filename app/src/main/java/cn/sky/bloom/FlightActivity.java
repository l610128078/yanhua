package cn.sky.bloom;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;
import static android.opengl.GLES20.*;

/** Fictional virtual scene. No Camera2 or microphone; record only GL scenery. */
public final class FlightActivity extends Activity {
  static final String[] ROUTES={"手动飞行","曲线穿花","环绕巡航","俯冲拉升","海湾穿越"};
  private GLSurfaceView sky;
  private Pilot pilot;
  private Stick left,right;
  private TextView route,record,recordStatus;
  private long uiGeneration;
  private int selected=Flight.BAY;
  // Read-only render progress, also used by the isolated emulator smoke check.
  volatile int renderedFrames,particleFrames,landmarkFrames,successfulRecordingStarts,replayCount;
  volatile long sceneTimeUs;
  volatile int sceneCueCount;

  private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}

  private TextView button(FrameLayout root,String title,int gravity){
    TextView v=new TextView(this);
    v.setText(title);
    v.setTextSize(15);
    v.setTextColor(0xffffffff);
    v.setGravity(Gravity.CENTER);
    v.setPadding(dp(16),0,dp(16),0);
    v.setBackground(Options.bg(0xb321293d,dp(24)));
    FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-2,dp(48),Gravity.TOP|gravity);
    p.setMargins(dp(16),dp(12),dp(16),0);
    root.addView(v,p);
    return v;
  }

  @Override public void onCreate(Bundle state){
    super.onCreate(state);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    FrameLayout root=new FrameLayout(this);
    root.setMotionEventSplittingEnabled(true);
    sky=new GLSurfaceView(this);
    sky.setEGLContextClientVersion(2);
    sky.setEGLConfigChooser(FlightRecorder.configChooser());
    int[] settings=Options.load(this);
    int[] options=Options.def.clone();
    for(int key:new int[]{3,6,Quality.KEY,Mix.SOURCE})options[key]=settings[key];
    pilot=new Pilot(options);
    sky.setRenderer(pilot);
    root.addView(sky);
    button(root,"退出",Gravity.LEFT).setOnClickListener(v->finish());
    route=button(root,ROUTES[selected]+"  ▾",Gravity.RIGHT);
    route.setOnClickListener(v->{
      left.release();right.release();
      new AlertDialog.Builder(this).setTitle("飞行方式")
          .setSingleChoiceItems(ROUTES,selected,(dialog,index)->{
            select(index);dialog.dismiss();
          }).setNeutralButton("重播30秒",(dialog,which)->replay(false)).show();
    });
    left=new Stick(true);
    right=new Stick(false);
    root.addView(left,0,0);root.addView(right,0,0);
    record=new TextView(this);record.setText("录制");record.setTextColor(0xffffffff);record.setGravity(Gravity.CENTER);record.setTextSize(15);
    record.setBackground(Options.bg(0xb3a53049,dp(24)));record.setContentDescription("录制虚拟烟花；长按重播并录制30秒");
    FrameLayout.LayoutParams recParams=new FrameLayout.LayoutParams(dp(76),dp(44),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
    recParams.bottomMargin=dp(16);root.addView(record,recParams);
    recordStatus=new TextView(this);recordStatus.setTextColor(0xffe4eaf7);recordStatus.setTextSize(12);recordStatus.setGravity(Gravity.CENTER);recordStatus.setPadding(dp(5),dp(3),dp(5),dp(3));
    recordStatus.setBackground(Options.bg(0x80141d32,dp(10)));recordStatus.setVisibility(View.GONE);
    FrameLayout.LayoutParams statusParams=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
    statusParams.bottomMargin=dp(64);root.addView(recordStatus,statusParams);
    record.setOnClickListener(v->sky.queueEvent(pilot::recordAction));
    record.setOnLongClickListener(v->{replay(true);return true;});
    root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
      if(r-l==or-ol&&b-t==ob-ot)return;
      int size=Math.min(dp(148),Math.min((r-l-dp(100))/2,b-t-dp(88)));
      for(Stick stick:new Stick[]{left,right}){
        stick.release();
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(Math.max(dp(64),size),
            Math.max(dp(64),size),Gravity.BOTTOM|(stick==left?Gravity.LEFT:Gravity.RIGHT));
        p.setMargins(dp(8),0,dp(8),dp(14));
        stick.setLayoutParams(p);
      }
    });
    setContentView(root);
    Toast.makeText(this,"轻推摇杆接管，长按录制可重播30秒",Toast.LENGTH_SHORT).show();
  }

  private void select(int mode){
    selected=mode;
    route.setText(ROUTES[mode]+"  ▾");
    sky.queueEvent(()->pilot.flight.select(mode));
  }

  private void replay(boolean record30){
    if(pilot.recorder.snapshot().busy()){Toast.makeText(this,"请先结束或取消录制",Toast.LENGTH_SHORT).show();return;}
    left.release();right.release();selected=Flight.BAY;route.setText(ROUTES[selected]+"  ▾");
    sky.queueEvent(()->{if(!pilot.recorder.snapshot().busy()){pilot.replayOnGl();if(record30)pilot.startRecord(true);}});
  }
  FlightRecorderState.Snapshot recordingSnapshot(){return pilot.recorder.snapshot();}
  private void recordChanged(FlightRecorderState.Snapshot s,android.net.Uri uri){
    if(isDestroyed()||s.generation<uiGeneration)return;uiGeneration=s.generation;
    switch(s.phase){
      case PREPARING:record.setText("准备中");recordStatus.setVisibility(View.VISIBLE);recordStatus.setText("1080p · 30帧");break;
      case RECORDING:record.setText("结束");recordStatus.setVisibility(View.VISIBLE);recordStatus.setText(String.format(java.util.Locale.ROOT,"%02d:%02d",s.frames/30/60,s.frames/30%60));break;
      case STOPPING:case SAVING:record.setText("取消");recordStatus.setVisibility(View.VISIBLE);recordStatus.setText("正在保存");break;
      case SAVED:record.setText("录制");recordStatus.setVisibility(View.GONE);Toast.makeText(this,uri!=null?"已保存到相册"+(s.reason.isEmpty()?"":" · "+s.reason):"录像保存状态异常",Toast.LENGTH_LONG).show();break;
      case FAILED:case CANCELLED:record.setText("录制");recordStatus.setVisibility(View.GONE);Toast.makeText(this,s.reason.isEmpty()?"录制已结束":s.reason,Toast.LENGTH_SHORT).show();break;
      default:record.setText("录制");recordStatus.setVisibility(View.GONE);
    }
  }

  @Override protected void onResume(){
    super.onResume();
    sky.onResume();
  }

  @Override protected void onPause(){
    left.release();right.release();
    // Cancel active GL work, never cancel an explicitly stopped detached save.
    FlightRecorderState.Phase phase=pilot.recorder.snapshot().phase;
    if(phase==FlightRecorderState.Phase.PREPARING||phase==FlightRecorderState.Phase.RECORDING)pilot.recorder.cancel();
    sky.queueEvent(pilot::pauseOnGl);sky.onPause();pilot.closeAudio();
    super.onPause();
  }

  private final class Stick extends View {
    final boolean steering;
    final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    float x,y;
    int pointer=-1;

    Stick(boolean steering){
      super(FlightActivity.this);
      this.steering=steering;
      setContentDescription(steering?"左右转向，上下升降":"左右横移，上下前进后退");
    }

    void release(){
      pointer=-1;
      setAxes(0,0);
    }

    void setAxes(float horizontal,float vertical){
      x=horizontal;y=vertical;
      invalidate();
      sky.queueEvent(()->{
        if(steering){pilot.turn=horizontal;pilot.lift=vertical;}
        else{pilot.side=horizontal;pilot.speed=vertical;}
      });
    }

    @Override public boolean onTouchEvent(MotionEvent e){
      int action=e.getActionMasked();
      if(action==MotionEvent.ACTION_DOWN)pointer=e.getPointerId(0);
      if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_UP||
          action==MotionEvent.ACTION_POINTER_UP&&e.getPointerId(e.getActionIndex())==pointer){
        release();return true;
      }
      int i=e.findPointerIndex(pointer);
      if(i<0)return true;
      float dx=e.getX(i)/getWidth()-.5f,dy=.44f-e.getY(i)/getHeight();
      float length=(float)Math.hypot(dx,dy);
      if(length<.035f){setAxes(0,0);return true;}
      if(selected!=Flight.MANUAL)select(Flight.MANUAL);
      float gain=Math.min(1,(length-.035f)/.255f)/length;
      setAxes(dx*gain,dy*gain);
      return true;
    }

    @Override protected void onDraw(Canvas c){
      float w=getWidth(),cx=w*.5f,cy=w*.44f;
      ink.setStyle(Paint.Style.FILL);
      ink.setColor(0x68141d32);
      c.drawCircle(cx,cy,w*.41f,ink);
      ink.setColor(0x99d2e7ff);
      ink.setStrokeWidth(dp(1));
      ink.setStyle(Paint.Style.STROKE);
      c.drawCircle(cx,cy,w*.41f,ink);
      c.drawLine(cx-w*.34f,cy,cx+w*.34f,cy,ink);
      c.drawLine(cx,cy-w*.34f,cx,cy+w*.34f,ink);
      ink.setStyle(Paint.Style.FILL);
      ink.setColor(pointer<0?0xbbe2edff:0xff6ce5da);
      c.drawCircle(cx+x*w*.29f,cy-y*w*.29f,w*.115f,ink);
      ink.setTextAlign(Paint.Align.CENTER);
      ink.setTextSize(w*.092f);
      ink.setColor(0xffedf5ff);
      ink.setShadowLayer(dp(3),0,0,0xff000000);
      c.drawText(steering?"升降 · 转向":"前后 · 横移",cx,w*.97f,ink);
      ink.clearShadowLayer();
    }
  }

  private final class Pilot implements GLSurfaceView.Renderer {
    final Flight flight;
    final FlightRecorder recorder;
    FlightSceneRenderer renderer;
    int width,height;
    float turn,lift,side,speed;
    long last,nsRemainder,recordBaseUs;
    int recordFrame,stopAfterFrames,reportedSecond=-1;
    Pilot(int[] options){flight=new Flight(options);recorder=new FlightRecorder(FlightActivity.this,FlightActivity.this::recordChanged);}
    void closeAudio(){if(flight.show.sound!=null)flight.show.sound.close();flight.show.sound=null;last=0;nsRemainder=0;}
    void pauseOnGl(){if(recorder.rendering())recorder.surfaceLost();last=0;nsRemainder=0;}
    void replayOnGl(){if(recorder.snapshot().busy())return;P0FrameTiming.begin(P0FrameTiming.T.REPLAY_B);closeAudio();flight.restart();replayCount++;last=0;nsRemainder=0;P0FrameTiming.mark(P0FrameTiming.T.REPLAY_E);}
    private void ensureAudio(){
      Show show=flight.show;
      if(last==0&&show.volume>0&&show.sound==null){
        try{show.sound=new Sound(getApplicationContext(),show.opt);show.audioOffset=flight.time;flight.beginAudioAtCurrentTime();
          show.sound.startAt(android.os.SystemClock.elapsedRealtimeNanos());}
        catch(java.io.IOException e){android.util.Log.w("Sky","飞行音效不可用",e);}
      }
    }
    void recordAction(){
      FlightRecorderState.Phase p=recorder.snapshot().phase;
      if(p==FlightRecorderState.Phase.RECORDING){recorder.stop();return;}
      if(p==FlightRecorderState.Phase.STOPPING||p==FlightRecorderState.Phase.SAVING){recorder.cancel();return;}
      if(!recorder.snapshot().busy())startRecord(false);
    }
    void startRecord(boolean replay30){
      if(width<1||height<1||renderer==null||recorder.snapshot().busy())return;
      P0FrameTiming.mark(P0FrameTiming.T.AUDIO_SETUP_B);ensureAudio();P0FrameTiming.mark(P0FrameTiming.T.AUDIO_SETUP_E);recordBaseUs=flight.timeUs();recordFrame=0;reportedSecond=-1;
      stopAfterFrames=replay30?900:FlightRecorderState.MAX_FRAMES;Show show=flight.show;
      P0FrameTiming.mark(P0FrameTiming.T.PREP_B);long g=recorder.start(width,height,show.sound,Math.max(0,flight.time-show.audioOffset),stopAfterFrames);P0FrameTiming.mark(P0FrameTiming.T.PREP_E,g>0?1:0);
      if(g>0)successfulRecordingStarts++;else stopAfterFrames=0;
      last=android.os.SystemClock.elapsedRealtimeNanos();nsRemainder=0;
    }
    @Override public void onSurfaceCreated(GL10 gl,EGLConfig config){
      if(recorder.rendering())recorder.surfaceLost();
      renderer=new FlightSceneRenderer(flight.scene);
      glClearColor(.016f,.028f,.068f,1);glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE);last=0;nsRemainder=0;
    }
    @Override public void onSurfaceChanged(GL10 gl,int w,int h){width=Math.max(1,w);height=Math.max(1,h);glViewport(0,0,width,height);}
    private void drawScene(int w,int h,boolean commit){
      int count=renderer.draw(flight,w,h);Show show=flight.show;
      P0FrameTiming.mark(P0FrameTiming.T.AUDIO_COMMIT_B);if(commit&&show.sound!=null)show.sound.commitFrame(flight.time-show.audioOffset);P0FrameTiming.mark(P0FrameTiming.T.AUDIO_COMMIT_E);
      renderedFrames++;if(count>0)particleFrames++;if(renderer.landmarkCount>0)landmarkFrames++;
      sceneTimeUs=flight.timeUs();sceneCueCount=flight.snapshot().activeCues.size();
    }
    @Override public void onDrawFrame(GL10 gl){
      if(renderer==null||width<1||height<1)return;
      P0FrameTiming.mark(P0FrameTiming.T.CALLBACK_B);ensureAudio();long now=android.os.SystemClock.elapsedRealtimeNanos(),delta=last==0?0:Math.min(100_000_000L,Math.max(0,now-last));last=now;
      if(recorder.rendering()){
        boolean painted=recorder.draw(width,height,(w,h,dt)->{
          P0FrameTiming.mark(P0FrameTiming.T.WORLD_B,recordFrame);flight.advanceTo(recordBaseUs+recordFrame*1_000_000L/FlightRecorderState.FPS,turn,lift,side,speed);P0FrameTiming.mark(P0FrameTiming.T.WORLD_E);recordFrame++;drawScene(w,h,true);
        });
        FlightRecorderState.Snapshot snap=recorder.snapshot();int seconds=snap.frames/FlightRecorderState.FPS;
        if(snap.phase==FlightRecorderState.Phase.RECORDING&&seconds!=reportedSecond){
          reportedSecond=seconds;runOnUiThread(()->{if(!isDestroyed()&&uiGeneration==snap.generation&&recorder.snapshot().phase==FlightRecorderState.Phase.RECORDING)
            recordStatus.setText(String.format(java.util.Locale.ROOT,"%02d:%02d",seconds/60,seconds%60));});
        }
        // Draw fallback only if the context still exists. A failed submit may have
        // already stepped a scene tick; never step twice for one visual callback.
        if(!painted&&!android.opengl.EGL14.EGL_NO_CONTEXT.equals(android.opengl.EGL14.eglGetCurrentContext()))drawScene(width,height,false);
        P0FrameTiming.mark(P0FrameTiming.T.CALLBACK_E,snap.frames);if(!recorder.rendering())P0FrameTiming.finish();nsRemainder=0;return;
      }
      long ns=delta+nsRemainder;nsRemainder=ns%1000;
      flight.advanceTo(flight.timeUs()+ns/1000,turn,lift,side,speed);drawScene(width,height,true);P0FrameTiming.mark(P0FrameTiming.T.CALLBACK_E);
    }
  }
}
