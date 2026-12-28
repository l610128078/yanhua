package cn.sky.bloom;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.Insets;
import android.text.TextUtils;
import android.os.*;
import android.view.*;
import android.widget.*;

public class Main extends Activity implements SurfaceHolder.Callback {
  LaunchNotice updates;
  // Package-private dependency, selected by the Activity constructor, not user input.
  // Production always reads the original certificate-verified public feed.
  Updates.Reader startupReader=Updates::read;
  private final Runnable updateObserver=this::showUpdateIfIdle;
  UpdateStrip strip;
  void showUpdateIfIdle(){
    if(strip==null)return;
    if(!Updates.betaEnabled(this)&&updates.discardBeta())strip.dismiss();
    boolean idle=resumed&&hasWindowFocus()&&!recording&&!calibrating&&!busy
        &&(shutter.isEnabled()||session==null&&!requesting||cameraFailed);
    Release r=updates.show(Updates.autoEnabled(this),idle,SystemClock.uptimeMillis());
    if(r!=null)strip.display((r.beta()?"发现测试版 v":"发现新版本 v")+r.name);
  }
  void dismissUpdate(){
    updates.dismiss();
    if(strip!=null)strip.dismiss();
  }
  void acceptUpdate(){
    if(!Updates.betaEnabled(this))updates.discardBeta();
    Release r=updates.accept(Updates.autoEnabled(this),SystemClock.uptimeMillis());
    strip.dismiss();
    if(r!=null&&resumed&&hasWindowFocus()&&!recording&&!busy&&!calibrating)
      Updates.details(this,r);
  }
  @Override public void onWindowFocusChanged(boolean focus){
    super.onWindowFocusChanged(focus);
    if(focus)showUpdateIfIdle();
  }
  boolean cameraFailed;
  SurfaceView view;
  Session session;
  TextView status, settings, shutter, openingHint;
  boolean resumed, busy, requesting, recording;
  long started;
  TextView zoomLabel, viewModeLabel,positionLabel;
  View calibrationOverlay;
  volatile boolean calibrating;
  volatile HorizonMask calibrationPlane;
  volatile int calibrationOffsetIndex=3,calibrationWidth,calibrationHeight;
  volatile int viewMode=ViewControl.PHONE;
  final ViewControl.Gesture dragGesture=new ViewControl.Gesture();
  int layoutWidth,layoutHeight;
  int safeLeft,safeTop,safeRight,safeBottom;
  volatile float zoom = 1.25f;

  void setZoom(float requested) {
    if (!Float.isFinite(requested)) return;
    float minimum = session == null ? 1 : session.minimum;
    zoom = Math.max(minimum, Math.min(session==null?4:session.zoomLimit, requested));
    zoomLabel.setText(String.format(java.util.Locale.ROOT, "%.2f×", zoom));
    if (session != null) session.requestZoom();
  }

  void refreshViewMode() {
    viewMode=getSharedPreferences("show",0).getInt("k"+ViewControl.KEY,ViewControl.PHONE)==ViewControl.DRAG
        ? ViewControl.DRAG:ViewControl.PHONE;
    if(viewModeLabel!=null){
      boolean dragging=viewMode==ViewControl.DRAG;
      viewModeLabel.setText(dragging?"拖动⇄":"手机⇄");
      viewModeLabel.setContentDescription(dragging?"手指拖动，点击切换跟随手机":"跟随手机，点击切换手指拖动");
    }
  }

  void refreshPosition(){
    if(positionLabel!=null){
      int mode=Observation.mode(Options.load(this));
      positionLabel.setText(Observation.names[mode]+"⌄");
      positionLabel.setContentDescription("观景位置："+Observation.names[mode]+"，点击切换");
    }
  }
  void choosePosition(){
    if(recording||busy||calibrating||!shutter.isEnabled())return;
    int mode=Observation.mode(Options.load(this));
    new AlertDialog.Builder(this).setTitle("观景位置（模拟）")
        .setSingleChoiceItems(Observation.names,mode,(dialog,k)->{
          getSharedPreferences("show",0).edit().putInt("k"+Observation.KEY,k).apply();
          refreshPosition();if(session!=null)session.setObservation(k);dialog.dismiss();
        }).setNeutralButton("水平线校准",(d,w)->calibrateHorizon()).setNegativeButton("取消",null).show();
  }
  void calibrationLine(float[] pose,float fx,float fy,int width,int height){
    if(!calibrating)return;
    calibrationWidth=width;calibrationHeight=height;
    float offset=HorizonMask.offsetValues[calibrationOffsetIndex];
    calibrationPlane=HorizonMask.manual(pose,fx,fy,offset);
    runOnUiThread(()->{if(calibrationOverlay!=null&&calibrating)calibrationOverlay.invalidate();});
  }
  void calibrateHorizon(){
    if(recording||busy||calibrating)return;
    dismissUpdate();
    calibrating=true;calibrationOverlay.setVisibility(View.VISIBLE);
    int original=Observation.value(Options.load(this),HorizonMask.OFFSET,3,HorizonMask.offsets.length);
    calibrationOffsetIndex=original;
    shutter.setEnabled(false);settings.setEnabled(false);positionLabel.setEnabled(false);
    FrameLayout root=(FrameLayout)view.getParent();
    LinearLayout controls=new LinearLayout(this);controls.setOrientation(1);controls.setPadding(dp(16),dp(6),dp(16),dp(8));
    controls.setBackground(Options.bg(0xee161b29,dp(12)));
    TextView help=new TextView(this);help.setTextColor(-1);help.setText("线下的烟花会被遮住，辅助线不会录入视频。");controls.addView(help);
    SeekBar slider=new SeekBar(this);slider.setMax(HorizonMask.offsets.length-1);slider.setProgress(original);controls.addView(slider);
    slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
      public void onProgressChanged(SeekBar b,int p,boolean user){
        calibrationOffsetIndex=p;
      }
      public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}
    });
    LinearLayout row=new LinearLayout(this);Button cancel=new Button(this),save=new Button(this);cancel.setText("取消");save.setText("应用");
    row.addView(cancel,new LinearLayout.LayoutParams(0,-2,1));row.addView(save,new LinearLayout.LayoutParams(0,-2,1));controls.addView(row);
    FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);params.setMargins(dp(10),0,dp(10),dp(10));
    root.addView(controls,params);
    Runnable close=()->{calibrating=false;calibrationOverlay.setVisibility(View.GONE);root.removeView(controls);settings.setEnabled(true);positionLabel.setEnabled(true);shutter.setEnabled(session!=null&&session.ready&&!busy);showUpdateIfIdle();};
    cancel.setOnClickListener(v->close.run());
    save.setOnClickListener(v->{int p=slider.getProgress();getSharedPreferences("show",0).edit().putInt("k"+HorizonMask.KEY,HorizonMask.MANUAL).putInt("k"+HorizonMask.OFFSET,p).apply();
      if(session!=null)session.setHorizonCalibration(p);close.run();});
  }

  void toggleViewMode() {
    if(busy)return;
    int selected=viewMode==ViewControl.DRAG?ViewControl.PHONE:ViewControl.DRAG;
    getSharedPreferences("show",0).edit().putInt("k"+ViewControl.KEY,selected).apply();
    dragGesture.clear();
    refreshViewMode();
    if(session!=null)session.setViewMode(selected);
    Toast.makeText(this,selected==ViewControl.DRAG?"用手指拖动看烟花，相机画面仍随手机":"已切回手机视角",Toast.LENGTH_SHORT).show();
  }

  int dp(int x) {
    return Math.round(x * getResources().getDisplayMetrics().density);
  }

  TextView chip(FrameLayout root, String label, int gravity, int size, int margin) {
    TextView t = new TextView(this);
    t.setGravity(17);
    t.setText(label);
    t.setTextSize(15);
    t.setTextColor(-1);
    t.setPadding(dp(16), dp(10), dp(16), dp(10));
    t.setBackground(Options.bg(0x990b0e19, dp(32)));
    FrameLayout.LayoutParams p =
        new FrameLayout.LayoutParams(size == 0 ? -2 : dp(size), size == 0 ? -2 : dp(size), gravity);
    p.setMargins(dp(18), dp(margin), dp(18), dp(margin));
    root.addView(t, p);
    return t;
  }

  void compactControl(TextView chip) {
    chip.setTextSize(13);
    chip.setSingleLine(true);
    chip.setEllipsize(TextUtils.TruncateAt.END);
    chip.setMinHeight(dp(48));
    chip.setMinWidth(dp(48));
    chip.setPadding(dp(4),dp(5),dp(4),dp(5));
    chip.setBackground(new InsetDrawable(Options.bg(0x990b0e19,dp(24)),dp(3),dp(7),dp(3),dp(7)));
    chip.setFocusable(true);
  }

  void placeBottomFixed(TextView chip,int w,int h,int left,int bottom){
    FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(dp(w),dp(h),Gravity.BOTTOM|Gravity.LEFT);
    p.leftMargin=dp(left);p.bottomMargin=dp(bottom);
    chip.setLayoutParams(p);
  }

  void layoutControls(int w,int h){
    if(w<=0||h<=0||w==layoutWidth&&h==layoutHeight||shutter==null)return;
    layoutWidth=w;layoutHeight=h;
    float d=getResources().getDisplayMetrics().density;
    int wd=Math.round(w/d),hd=Math.round(h/d);
    int insetL=(int)Math.ceil(safeLeft/d),insetR=(int)Math.ceil(safeRight/d),
        insetT=(int)Math.ceil(safeTop/d),insetB=(int)Math.ceil(safeBottom/d);
    int aw=Math.max(1,wd-insetL-insetR),ah=Math.max(1,hd-insetT-insetB);
    ScreenLayout l=new ScreenLayout(aw,ah);
    ScreenLayout.BottomDock dock=new ScreenLayout.BottomDock(wd,hd,insetL,insetR,insetT,insetB);

    // Keep the temporary update strip clear of Settings. Small zoom/view controls
    // flank the ignition button at the lower safe edge, leaving the night sky clear.
    FrameLayout.LayoutParams settingsP=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT);
    settingsP.topMargin=dp(insetT+l.top);settingsP.rightMargin=dp(insetR+l.side);
    settings.setPadding(dp(l.chipPad),dp(9),dp(l.chipPad),dp(9));
    settings.setTextSize(l.chipText);
    settings.setLayoutParams(settingsP);
    settings.measure(View.MeasureSpec.UNSPECIFIED,View.MeasureSpec.UNSPECIFIED);
    strip.position(safeLeft+dp(l.side),settingsP.topMargin,
        settingsP.rightMargin+settings.getMeasuredWidth()+dp(8),w);

    placeBottomFixed(zoomLabel,dock.chipWidth,dock.chipHeight,dock.left,dock.chipBottom);
    placeBottomFixed(viewModeLabel,dock.chipWidth,dock.chipHeight,dock.right,dock.chipBottom);
    placeBottomFixed(positionLabel,dock.chipWidth,dock.chipHeight,dock.right,dock.chipBottom+dock.chipHeight+3);
    placeBottomFixed(shutter,dock.shutterSize,dock.shutterSize,dock.shutterLeft,dock.shutterBottom);
    shutter.setPadding(dp(8),dp(10),dp(8),dp(10));
    shutter.setTextSize(l.compact?16:18);

    FrameLayout.LayoutParams statusP=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
    statusP.bottomMargin=dp(Math.max(dock.statusBottom,dock.chipBottom+dock.chipHeight*2+8));
    status.setTranslationX(dp((insetL-insetR)/2));
    status.setPadding(dp(l.chipPad),dp(8),dp(l.chipPad),dp(8));
    status.setTextSize(l.chipText);
    status.setMaxWidth(dp(Math.min(Math.max(100,aw-2*l.side),580)));
    status.setMaxLines(2);
    status.setLayoutParams(statusP);
    if(openingHint!=null){
      FrameLayout.LayoutParams openingP=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
      openingP.topMargin=dp(insetT+(l.compact?22:36));
      openingHint.setTranslationX(dp((insetL-insetR)/2));
      openingHint.setMaxWidth(dp(Math.min(Math.max(100,aw-2*l.side),420)));
      openingHint.setTextSize(l.compact?14:15);
      openingHint.setLayoutParams(openingP);
    }
  }

  WindowInsets updateInsets(View root,WindowInsets insets){
    int left,top,right,bottom;
    if(Build.VERSION.SDK_INT>=30){
      Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
      // Keep mandatory gesture edge clear even when transient bars are hidden.
      Insets gestures=insets.getInsets(WindowInsets.Type.mandatorySystemGestures());
      left=Math.max(bars.left,gestures.left);right=Math.max(bars.right,gestures.right);
      top=Math.max(bars.top,gestures.top);bottom=Math.max(bars.bottom,gestures.bottom);
    }else{
      left=insets.getSystemWindowInsetLeft();top=insets.getSystemWindowInsetTop();
      right=insets.getSystemWindowInsetRight();bottom=insets.getSystemWindowInsetBottom();
      if(insets.getDisplayCutout()!=null){
        android.view.DisplayCutout cut=insets.getDisplayCutout();
        left=Math.max(left,cut.getSafeInsetLeft());right=Math.max(right,cut.getSafeInsetRight());
        top=Math.max(top,cut.getSafeInsetTop());bottom=Math.max(bottom,cut.getSafeInsetBottom());
      }
      Insets gestures=insets.getMandatorySystemGestureInsets();
      left=Math.max(left,gestures.left);right=Math.max(right,gestures.right);
      bottom=Math.max(bottom,gestures.bottom);
    }
    if(left!=safeLeft||top!=safeTop||right!=safeRight||bottom!=safeBottom){
      safeLeft=left;safeTop=top;safeRight=right;safeBottom=bottom;
      layoutWidth=0;layoutHeight=0;
      root.post(()->layoutControls(root.getWidth(),root.getHeight()));
    }
    return insets;
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    Object retained=getLastNonConfigurationInstance();
    updates=retained instanceof LaunchNotice?(LaunchNotice)retained:new LaunchNotice();
    getWindow().addFlags(128);
    FrameLayout root = new FrameLayout(this);
    view = new SurfaceView(this);
    view.getHolder().addCallback(this);
    root.addView(view);
    calibrationOverlay=new View(this){
      final android.graphics.Paint line=new android.graphics.Paint(3);
      @Override protected void onDraw(android.graphics.Canvas c){
        super.onDraw(c);line.setColor(0xffffce92);line.setStrokeWidth(dp(2));
        float w=calibrationWidth>0?calibrationWidth:getWidth(),h=calibrationHeight>0?calibrationHeight:getHeight();
        float left=(getWidth()-w)*.5f,top=(getHeight()-h)*.5f;
        c.save();c.clipRect(left,top,left+w,top+h);
        HorizonMask m=calibrationPlane;
        if(m!=null && Math.abs(m.b)>=Math.abs(m.a) && m.b!=0)
          c.drawLine(left,top+(1+(m.c-m.a)/m.b)*h*.5f,left+w,top+(1+(m.c+m.a)/m.b)*h*.5f,line);
        else if(m!=null && m.a!=0)
          c.drawLine(left+(1-(m.c+m.b)/m.a)*w*.5f,top,left+(1-(m.c-m.b)/m.a)*w*.5f,top+h,line);
        c.restore();
      }
    };
    root.addView(calibrationOverlay,new FrameLayout.LayoutParams(-1,-1));calibrationOverlay.setVisibility(View.GONE);
    zoomLabel = chip(root, "1.25×", Gravity.BOTTOM | Gravity.LEFT, 0, 44);
    compactControl(zoomLabel);
    zoomLabel.setContentDescription("双指缩放，点击恢复一倍");
    zoomLabel.setOnClickListener(v -> {dragGesture.clear();if(!busy)setZoom(1);});
    ScaleGestureDetector pinch =
        new ScaleGestureDetector(
            this,
            new ScaleGestureDetector.SimpleOnScaleGestureListener() {
              @Override
              public boolean onScale(ScaleGestureDetector d) {
                if (!busy) setZoom(zoom * d.getScaleFactor());
                return true;
              }
            });
    pinch.setQuickScaleEnabled(false);
    float slop=ViewConfiguration.get(this).getScaledTouchSlop();
    view.setOnTouchListener(
        (v, e) -> {
          pinch.onTouchEvent(e);
          if(viewMode!=ViewControl.DRAG||busy){dragGesture.clear();return true;}
          switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
              dragGesture.begin(e.getX(),e.getY(),e.getEventTime());break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP:
              dragGesture.multiple();break;
            case MotionEvent.ACTION_MOVE:
              if(e.getPointerCount()>1||pinch.isInProgress())dragGesture.multiple();
              else {
                float[] delta=dragGesture.move(e.getX(),e.getY(),slop);
                if(delta!=null&&session!=null)session.dragView(delta[0],delta[1],view.getWidth(),view.getHeight(),zoom);
              }
              break;
            case MotionEvent.ACTION_UP:
              if(dragGesture.finish(e.getX(),e.getY(),slop,e.getEventTime())&&!recording
                  &&shutter!=null&&shutter.isEnabled())shutter.performClick();
              break;
            case MotionEvent.ACTION_CANCEL:dragGesture.clear();break;
          }
          return true;
        });
    settings = chip(root, "设置", Gravity.TOP | Gravity.RIGHT, 0, 44);
    viewModeLabel=chip(root,"手机⇄",Gravity.BOTTOM|Gravity.RIGHT,0,44);
    compactControl(viewModeLabel);
    viewModeLabel.setOnClickListener(v->toggleViewMode());
    refreshViewMode();
    positionLabel=chip(root,"地面⌄",Gravity.BOTTOM|Gravity.RIGHT,0,44);compactControl(positionLabel);positionLabel.setOnClickListener(v->choosePosition());refreshPosition();
    status = chip(root, "正在打开相机…", 81, 0, 158);
    openingHint=chip(root,"",Gravity.TOP|Gravity.CENTER_HORIZONTAL,0,36);
    openingHint.setTextColor(0xfff8f1e9);
    openingHint.setPadding(dp(16),dp(8),dp(16),dp(8));
    openingHint.setBackground(Options.bg(0xa61a1d27,dp(22)));
    openingHint.setMaxLines(2);
    openingHint.setClickable(false);openingHint.setFocusable(false);
    openingHint.setAlpha(0);openingHint.setVisibility(View.GONE);
    shutter = chip(root, "点火", 81, 88, 52);
    shutter.setTextSize(18);
    style(false);
    shutter.setEnabled(false);
    settings.setOnClickListener(v -> startActivity(new Intent(this, Options.class)));
    shutter.setOnClickListener(
        v -> {
          if (session != null && !busy) {
            dismissUpdate();
            v.setEnabled(false);
            if (!recording) Orientation.apply(this, true);
            session.toggle();
          }
        });
    strip=new UpdateStrip(this,this::acceptUpdate,this::dismissUpdate);
    root.addView(strip);
    root.setOnApplyWindowInsetsListener(this::updateInsets);
    setContentView(root);
    root.requestApplyInsets();
    if(updates.start(Updates.autoEnabled(this)))
      Updates.checkStartup(getApplicationContext(),updates,startupReader);
    root.addOnLayoutChangeListener((v,l,t,r,bt,ol,ot,or,ob)->layoutControls(r-l,bt-t));
    root.post(()->layoutControls(root.getWidth(),root.getHeight()));
  }

  @Override public void onConfigurationChanged(Configuration c){
    super.onConfigurationChanged(c);
    layoutWidth=0;layoutHeight=0;
    view.post(()->{
      layoutControls(view.getWidth(),view.getHeight());
      if(session!=null)session.resize(view.getWidth(),view.getHeight());
    });
  }

  void openingGuide(Session s,String text,float alpha){
    runOnUiThread(()->{
      if(s!=session||openingHint==null)return;
      if(!recording||text.isEmpty()||alpha<=0){hideOpeningGuide();return;}
      if(!text.contentEquals(openingHint.getText()))openingHint.setText(text);
      openingHint.setAlpha(alpha);
      openingHint.setVisibility(View.VISIBLE);
    });
  }
  void hideOpeningGuide(){
    if(openingHint!=null){
      openingHint.setVisibility(View.GONE);
      openingHint.setAlpha(0);
      openingHint.setText("");
    }
  }

  /** Only decorative surfaces fade; controls keep their full hitboxes and text. */
  void overlayProminence(boolean on) {
    int surface=ScreenLayout.overlaySurface(on);
    for(TextView chip:new TextView[]{zoomLabel,viewModeLabel}) {
      chip.setBackground(new InsetDrawable(Options.bg(surface,dp(24)),dp(3),dp(7),dp(3),dp(7)));
      chip.setShadowLayer(on?dp(2):0,0,0,0xcc000000);
    }
    status.setBackground(Options.bg(surface,dp(32)));
    status.setShadowLayer(on?dp(2):0,0,0,0xcc000000);
    GradientDrawable g=Options.bg(ScreenLayout.shutterSurface(on),dp(60));
    g.setStroke(dp(ScreenLayout.shutterStrokeWidth(on)),ScreenLayout.shutterStroke(on));
    shutter.setBackground(g);
  }

  void style(boolean on) {
    recording = on;
    if(on)dismissUpdate();
    if(!on)hideOpeningGuide();
    Orientation.apply(this, on);
    settings.setVisibility(on ? 4 : 0);
    if(positionLabel!=null){positionLabel.setVisibility(on?4:0);positionLabel.setEnabled(!on&&!busy);}
    overlayProminence(on);
    shutter.setTextColor(on ? -1 : 0xff221623);
    shutter.setText(on ? (session!=null&&session.demonstrating?"停止":"结束") : "点火");
    if (on) {
      started = SystemClock.elapsedRealtime();
      clock();
    }
  }

  void clock() {
    if (!recording||session==null||session.demonstrating) return;
    long t = (SystemClock.elapsedRealtime() - started) / 1000;
    if(session.waitingForVideo)status.setText("片头播放中 · 暂未录制");
    else status.setText(
        (session != null ? session.guide + "   " : "")
            + String.format("🔴  %02d:%02d  /  03:00", t / 60, t % 60));
    status.postDelayed(this::clock, 1000);
  }

  void update(Session s, int state, String msg) {
    runOnUiThread(
        () -> {
          if (s != session) return;
          style(state == 1||state==3);
          if (state != 1) status.setText(msg);
          shutter.setEnabled(state != 2 && !busy);
          cameraFailed=state==2;
          showUpdateIfIdle();
          status.setOnClickListener(
              state == 2
                  ? v -> {
                    end();
                    begin();
                  }
                  : null);
        });
  }

  void ask(Movie m, ArSaveWindow window) {
    if (isFinishing() || isDestroyed()) {
      m.cleanup();
      return;
    }
    busy = true;
    style(false);
    shutter.setEnabled(false);
    settings.setEnabled(false);
    positionLabel.setEnabled(false);
    viewModeLabel.setEnabled(false);
    status.setText("录制完成");
    new AlertDialog.Builder(this)
        .setTitle("保存这段烟花视频？")
        .setMessage(m.ambientCaptured()?"会保存相机画面、烟花声和周围声音，不会录进去操作按钮。":"会保存相机画面和烟花声，不会录进去周围声音或操作按钮。")
        .setCancelable(false)
        .setNegativeButton(
            "放弃",
            (d, i) -> {
              m.cleanup();
              reset("已放弃视频");
            })
        .setPositiveButton(
            "保存到相册",
            (d, i) -> {
              status.setText("正在合成视频…");
              new Thread(
                      () -> {
                        try {
                          ArSaveWindow.Arm arm=window.observation;
                          window.enter();
                          try {
                            if(arm!=null)arm.saveEnterNs=SystemClock.elapsedRealtimeNanos();
                            m.save(this);
                          } finally {
                            if(arm!=null)arm.saveExitNs=SystemClock.elapsedRealtimeNanos();
                            window.leave();
                          }
                          m.cleanup();
                          runOnUiThread(() -> reset("已保存到相册"));
                        } catch (Exception e) {
                          android.util.Log.e("Sky", "save", e);
                          runOnUiThread(
                              () -> {
                                Toast.makeText(this, "保存失败，请检查剩余空间后重试", 1).show();
                                ask(m,window);
                              });
                        }
                      })
                  .start();
            })
        .show();
  }

  void reset(String s) {
    busy = false;
    settings.setEnabled(true);
    positionLabel.setEnabled(true);
    viewModeLabel.setEnabled(true);
    shutter.setEnabled(session != null && session.ready);
    status.setText(s);
    showUpdateIfIdle();
  }

  void begin() {
    if (!resumed
        || session != null
        || view.getWidth() == 0
        || !view.getHolder().getSurface().isValid()) return;
    if (checkSelfPermission("android.permission.CAMERA") != 0) {
      status.setText("需要相机权限，点此授权");
      status.setOnClickListener(
          v ->
              startActivity(
                  new Intent(
                      "android.settings.APPLICATION_DETAILS_SETTINGS",
                      android.net.Uri.parse("package:" + getPackageName()))));
      if (!requesting) {
        requesting = true;
        requestPermissions(new String[] {"android.permission.CAMERA"}, 8);
      }
      return;
    }
    status.setOnClickListener(null);
    cameraFailed=false;
    session = new Session(this, view.getHolder().getSurface(), view.getWidth(), view.getHeight());
  }

  public void onRequestPermissionsResult(int r, String[] p, int[] results) {
    super.onRequestPermissionsResult(r, p, results);
    if(r==8)cameraFailed=results.length==0||results[0]!=0;
    begin();
    showUpdateIfIdle();
  }

  void end() {
    if (session != null) {
      session.close();
      session = null;
    }
    recording = false;
    overlayProminence(false);
    hideOpeningGuide();
    dragGesture.clear();
    shutter.setEnabled(false);
  }

  public void onResume() {
    super.onResume();
    Orientation.apply(this, recording);
    resumed = true;
    refreshViewMode();
    refreshPosition();
    begin();
    updates.attach(updateObserver);
  }

  @Override public Object onRetainNonConfigurationInstance(){
    return updates;
  }

  @Override public void onDestroy(){
    if(updates!=null)updates.detach(updateObserver);
    super.onDestroy();
  }

  public void onPause() {
    resumed = false;
    updates.detach(updateObserver);
    dismissUpdate();
    end();
    super.onPause();
  }

  public void surfaceCreated(SurfaceHolder h) {}

  public void surfaceChanged(SurfaceHolder h, int f, int w, int height) {
    if(session!=null)session.resize(w,height);else begin();
  }

  public void surfaceDestroyed(SurfaceHolder h) {
    end();
  }
}
