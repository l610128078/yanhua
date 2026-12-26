package cn.sky.bloom;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;

public class Main extends Activity implements SurfaceHolder.Callback {
  SurfaceView view;
  Session session;
  TextView status, settings, shutter;
  boolean resumed, busy, requesting, recording;
  long started;
  TextView zoomLabel, viewModeLabel;
  volatile int viewMode=ViewControl.PHONE;
  final ViewControl.Gesture dragGesture=new ViewControl.Gesture();
  int layoutWidth,layoutHeight;
  volatile float zoom = 1.25f;

  void setZoom(float requested) {
    if (!Float.isFinite(requested)) return;
    float minimum = session == null ? 1 : session.minimum;
    zoom = Math.max(minimum, Math.min(4, requested));
    zoomLabel.setText(String.format(java.util.Locale.ROOT, "%.2f×", zoom));
    if (session != null) session.requestZoom();
  }

  void refreshViewMode() {
    viewMode=getSharedPreferences("show",0).getInt("k"+ViewControl.KEY,ViewControl.PHONE)==ViewControl.DRAG
        ? ViewControl.DRAG:ViewControl.PHONE;
    if(viewModeLabel!=null){
      boolean dragging=viewMode==ViewControl.DRAG;
      viewModeLabel.setText(dragging?"手指视角 ⇄":"手机视角 ⇄");
      viewModeLabel.setContentDescription(dragging?"手指拖动，点击切换跟随手机":"跟随手机，点击切换手指拖动");
    }
  }

  void toggleViewMode() {
    if(busy)return;
    int selected=viewMode==ViewControl.DRAG?ViewControl.PHONE:ViewControl.DRAG;
    getSharedPreferences("show",0).edit().putInt("k"+ViewControl.KEY,selected).apply();
    dragGesture.clear();
    refreshViewMode();
    if(session!=null)session.setViewMode(selected);
    Toast.makeText(this,selected==ViewControl.DRAG?"单指拖动烟花视角，相机仍随手机":"已恢复手机实际朝向",Toast.LENGTH_SHORT).show();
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

  void place(TextView chip,int gravity,int size,int vertical,int margin,int pad,int text) {
    FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(size==0?-2:dp(size),size==0?-2:dp(size),gravity);
    p.setMargins(dp(margin),dp(vertical),dp(margin),dp(vertical));
    chip.setPadding(dp(pad),dp(size==0?9:10),dp(pad),dp(size==0?9:10));
    chip.setTextSize(text);
    chip.setLayoutParams(p);
  }

  void layoutControls(int w,int h){
    if(w<=0||h<=0||w==layoutWidth&&h==layoutHeight||shutter==null)return;
    layoutWidth=w;layoutHeight=h;
    float d=getResources().getDisplayMetrics().density;
    int wd=Math.round(w/d),hd=Math.round(h/d);
    ScreenLayout l=new ScreenLayout(wd,hd);
    place(zoomLabel,Gravity.TOP|Gravity.LEFT,0,l.top,l.side,l.chipPad,l.chipText);
    place(settings,Gravity.TOP|Gravity.RIGHT,0,l.top,l.side,l.chipPad,l.chipText);
    place(viewModeLabel,Gravity.TOP|Gravity.CENTER_HORIZONTAL,0,l.modeTop,l.side,l.chipPad,l.chipText);
    place(status,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL,0,l.statusBottom,l.side,l.chipPad,l.chipText);
    status.setMaxWidth(dp(Math.min(Math.max(110,wd-2*l.side),580)));
    status.setMaxLines(2);
    place(shutter,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL,l.shutter,l.bottom,l.side,8,l.compact?16:18);
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().addFlags(128);
    FrameLayout root = new FrameLayout(this);
    view = new SurfaceView(this);
    view.getHolder().addCallback(this);
    root.addView(view);
    zoomLabel = chip(root, "1.25×", Gravity.TOP | Gravity.LEFT, 0, 44);
    zoomLabel.setContentDescription("双指缩放，点击恢复一倍");
    zoomLabel.setOnClickListener(v -> setZoom(1));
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
    viewModeLabel=chip(root,"手机视角 ⇄",Gravity.TOP|Gravity.CENTER_HORIZONTAL,0,91);
    viewModeLabel.setOnClickListener(v->toggleViewMode());
    refreshViewMode();
    status = chip(root, "正在打开相机…", 81, 0, 158);
    shutter = chip(root, "点火", 81, 88, 52);
    shutter.setTextSize(18);
    style(false);
    shutter.setEnabled(false);
    settings.setOnClickListener(v -> startActivity(new Intent(this, Options.class)));
    shutter.setOnClickListener(
        v -> {
          if (session != null && !busy) {
            v.setEnabled(false);
            session.toggle();
          }
        });
    setContentView(root);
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

  void style(boolean on) {
    recording = on;
    settings.setVisibility(on ? 4 : 0);
    GradientDrawable g = Options.bg(on ? 0xffdb394d : 0xffffc57c, dp(60));
    g.setStroke(dp(4), 0xeeffffff);
    shutter.setBackground(g);
    shutter.setTextColor(on ? -1 : 0xff221623);
    shutter.setText(on ? "结束" : "点火");
    if (on) {
      started = SystemClock.elapsedRealtime();
      clock();
    }
  }

  void clock() {
    if (!recording) return;
    long t = (SystemClock.elapsedRealtime() - started) / 1000;
    status.setText(
        (session != null ? session.guide + "   " : "")
            + String.format("🔴  %02d:%02d  /  03:00", t / 60, t % 60));
    status.postDelayed(this::clock, 1000);
  }

  void update(Session s, int state, String msg) {
    runOnUiThread(
        () -> {
          if (s != session) return;
          style(state == 1);
          if (state == 0 && s.ready)
            status.postDelayed(
                () -> {
                  if (s == session && Updates.available(this)) Updates.check(this, false);
                },
                1200);
          if (state != 1) status.setText(msg);
          shutter.setEnabled(state != 2 && !busy);
          status.setOnClickListener(
              state == 2
                  ? v -> {
                    end();
                    begin();
                  }
                  : null);
        });
  }

  void ask(Movie m) {
    if (isFinishing() || isDestroyed()) {
      m.cleanup();
      return;
    }
    busy = true;
    style(false);
    shutter.setEnabled(false);
    settings.setEnabled(false);
    viewModeLabel.setEnabled(false);
    status.setText("录制完成");
    new AlertDialog.Builder(this)
        .setTitle("保存这段烟花视频？")
        .setMessage(m.ambientCaptured()?"包含相机画面、烟花音效和麦克风环境录音，不含操作按钮。":"包含相机画面和烟花音效，不含环境录音或操作按钮。")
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
                          m.save(this);
                          m.cleanup();
                          runOnUiThread(() -> reset("已保存到相册 · SkyBloom"));
                        } catch (Exception e) {
                          android.util.Log.e("Sky", "save", e);
                          runOnUiThread(
                              () -> {
                                Toast.makeText(this, "保存失败，请检查剩余空间后重试", 1).show();
                                ask(m);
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
    viewModeLabel.setEnabled(true);
    shutter.setEnabled(session != null && session.ready);
    status.setText(s);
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
    session = new Session(this, view.getHolder().getSurface(), view.getWidth(), view.getHeight());
  }

  public void onRequestPermissionsResult(int r, String[] p, int[] results) {
    super.onRequestPermissionsResult(r, p, results);
    begin();
  }

  void end() {
    if (session != null) {
      session.close();
      session = null;
    }
    recording = false;
    dragGesture.clear();
    shutter.setEnabled(false);
  }

  public void onResume() {
    super.onResume();
    resumed = true;
    refreshViewMode();
    begin();
  }

  public void onPause() {
    resumed = false;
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
