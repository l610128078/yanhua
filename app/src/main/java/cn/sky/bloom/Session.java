package cn.sky.bloom;

import android.graphics.SurfaceTexture;
import android.hardware.*;
import android.hardware.camera2.*;
import android.os.*;
import android.util.*;
import android.view.*;
import java.util.*;

class Session implements SensorEventListener {
  Main ui;
  HandlerThread thread = new HandlerThread("SkyCamera");
  Handler handler;
  SensorManager sm;
  CameraDevice device;
  Lens lens;
  Movie movie;
  final ArSaveWindow saveWindow = new ArSaveWindow();
  Show show;
  Opening opening;
  Sound demo;
  long demoWaitUntil,exitAt,videoStart;
  volatile boolean demonstrating,waitingForVideo;
  String lastOpeningGuide="";
  int lastOpeningAlpha=0;
  long nextOpeningGuide;
  // Keep UI work bounded; the fade is sampled from the same cinematic clock.
  // Stop and non-aerial modes clear immediately, regardless of the throttle.
  void updateOpeningGuide(long now,float time,float vertical,boolean dragging){
    boolean giant=show!=null&&GiantShow.solo(show.opt)&&show.giant!=null&&exitAt==0;
    String text=giant?show.giant.guideText(time,pose,dragging):opening==null||exitAt!=0?"":opening.guideText(time,pose,vertical,dragging);
    float alpha=giant?(text.isEmpty()?0:1):opening==null||exitAt!=0?0:opening.guideAlpha(time,pose,vertical,dragging);
    int step=Math.round(alpha*20);if(step==0)text="";
    if(step==0){clearOpeningGuide();return;}
    if(now<nextOpeningGuide && text.equals(lastOpeningGuide))return;
    if(step==lastOpeningAlpha && text.equals(lastOpeningGuide))return;
    nextOpeningGuide=now+40000000L;
    lastOpeningAlpha=step;lastOpeningGuide=text;
    ui.openingGuide(this,text,step/20f);
  }
  void clearOpeningGuide(){
    if(lastOpeningAlpha==0 && lastOpeningGuide.isEmpty())return;
    lastOpeningAlpha=0;lastOpeningGuide="";nextOpeningGuide=0;
    ui.openingGuide(this,"",0);
  }

  boolean beginDemo(){
    android.content.SharedPreferences prefs=ui.getSharedPreferences("show",0);
    if(GiantShow.active(settings))return false;
    if(!Opening.autoPlay(prefs.getBoolean(Opening.SEEN,false),prefs.getBoolean(Opening.REPLAY,false)))return false;
    try{
      demo=new Sound(ui,settings);
      demo.prepare();
      demoWaitUntil=SystemClock.elapsedRealtimeNanos()+250000000L;
      demonstrating=true;
      start=exitAt=0;
      ui.update(this,3,"首次烟花秀 · 仅预览");
      return true;
    }catch(Exception e){
      if(demo!=null)demo.close();
      demo=null;
      Log.w("Sky","demo unavailable",e);
      return false;
    }
  }
  void endDemo(){
    clearOpeningGuide();
    demo.close();demo=null;
    demonstrating=false;exitAt=start=0;
    opening=null;show=null;lens.reveal=lens.brightness=1;
    nextGuide=0;
    if(!closed)ui.update(this,0,"对准天空，轻触点火");
  }
  void fadeDemo(long now){
    if(exitAt!=0)return;
    exitAt=now;demo.fadeStart=now;
    clearOpeningGuide();
  }
  volatile boolean closed, ready;
  boolean realTime;
  long start,lastCameraStamp;
  final float[] interpolated=new float[9];
  int head;
  float[][] history = new float[64][9];
  long[] times = new long[64];
  int screenWidth,screenHeight,sensorOrientation,displayRotation;
  final float[] screenPose=new float[9], stablePose=new float[9];
  float[] pose = {1, 0, 0, 0, 1, 0, 0, 0, 1};
  boolean tracked;
  final ViewControl manualView = new ViewControl();

  void setViewMode(int mode){
    handler.post(()->{
      if(closed||settings==null)return;
      if(mode==ViewControl.DRAG && ViewControl.mode(settings)!=ViewControl.DRAG)manualView.capture(pose);
      else if(mode==ViewControl.PHONE)manualView.reset();
      settings[ViewControl.KEY]=mode;
      nextGuide=0;
    });
  }

  void setObservation(int mode){
    handler.post(()->{
      if(closed||settings==null||movie!=null)return;
      settings[Observation.KEY]=mode;
      targetPitch=(int)Math.round(Math.toDegrees(Show.elevation(settings)));
      if(!tracked)pose=Show.upright(0,Show.elevation(settings));
      nextGuide=0;
    });
  }
  void setHorizonCalibration(int index){
    handler.post(()->{
      if(closed||settings==null||movie!=null)return;
      settings[HorizonMask.KEY]=HorizonMask.MANUAL;settings[HorizonMask.OFFSET]=index;
    });
  }

  void dragView(float dx,float dy,int width,int height,float zoom){
    handler.post(()->{
      if(closed||settings==null||ViewControl.mode(settings)!=ViewControl.DRAG)return;
      if(!manualView.initialized())manualView.capture(pose);
      manualView.drag(dx,dy,width,height,zoom);
    });
  }
  int[] settings;
  int targetPitch;
  long nextGuide;
  volatile String guide = "";
  volatile float minimum = 1, zoomLimit=4;
  final Map<String,Float> lensScales=new HashMap<>();
  float reference, lastNative=1, resolvedDetail;
  boolean waitingForBase;
  final float[] nativeRatios=new float[32];

  // Prefer a logical rear camera that can switch lenses without reopening the session.
  static String rearCamera(CameraManager cm) throws CameraAccessException {
    String best=null;
    int rank=-1;
    for(String id:cm.getCameraIdList()){
      CameraCharacteristics p=cm.getCameraCharacteristics(id);
      if(!Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(p.get(CameraCharacteristics.LENS_FACING)))continue;
      int score=p.getPhysicalCameraIds().isEmpty()?0:1;
      if(Build.VERSION.SDK_INT>=30){
        Range<Float> range=p.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE);
        if(range!=null&&range.contains(1f)&&range.getLower()<1)score+=2;
      }
      if(score>rank){best=id;rank=score;}
    }
    if(best==null)throw new IllegalStateException("未找到后置相机");
    return best;
  }

  void scanLenses(CameraManager cm,CameraCharacteristics camera,float base){
    reference=base;
    for(String id:camera.getPhysicalCameraIds()){
      try{
        CameraCharacteristics p=cm.getCameraCharacteristics(id);
        SizeF size=p.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        float[] focal=p.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        if(size!=null&&size.getWidth()>0&&focal!=null&&focal.length>0&&focal[0]>0)
          lensScales.put(id,focal[0]/size.getWidth());
      }catch(CameraAccessException|IllegalArgumentException|SecurityException unavailable){
        // Some vendors expose only the logical camera to third-party apps.
      }
    }
    updateLimit();
    waitingForBase=!lensScales.isEmpty()&&maximum>1;
  }
  void updateLimit(){
    float strongest=1;
    for(float f:lensScales.values())strongest=Math.max(strongest,Framing.lensRatio(f,1,reference));
    zoomLimit=Framing.limit(strongest,maximum);
  }
  void startZoom(){
    waitingForBase=false;
    ui.runOnUiThread(()->{if(ui.session==this)ui.setZoom(ui.zoom);});
  }
  CameraCaptureSession live;
  CaptureRequest.Builder builder;
  float sent = 1, maximum = 1, lastDelivered = 1;
  final long[] zoomTimes = new long[32];
  final float[] zoomRatios = new float[32];
  int cursor;
  final CameraCaptureSession.CaptureCallback callback =
      new CameraCaptureSession.CaptureCallback() {
        @Override
        public void onCaptureCompleted(
            CameraCaptureSession session, CaptureRequest req, TotalCaptureResult result) {
          if (Build.VERSION.SDK_INT < 30 || closed) return;
          Long stamp = result.get(CaptureResult.SENSOR_TIMESTAMP);
          Float ratio = result.get(CaptureResult.CONTROL_ZOOM_RATIO);
          if(ratio==null)ratio=req.get(CaptureRequest.CONTROL_ZOOM_RATIO);
          if(ratio==null)ratio=1f;
          String active=result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID);
          Float f=active==null?null:lensScales.get(active);
          if(waitingForBase&&Math.abs(ratio-1)<.001f&&f!=null){
            reference=f;
            if(movie==null&&lens!=null){
              lens.cameraFocal=f*lens.cameraWidth;
              applyScreenSize();
            }
            updateLimit();
            startZoom();
          }
          if (stamp != null && ratio > 0) {
            int i = cursor++ & 31;
            zoomTimes[i] = stamp;
            zoomRatios[i] = ratio;
            nativeRatios[i]=f==null?1:Framing.lensRatio(f,1,reference);
          }
        }
      };

  // Use available camera zoom before cropping the preview and recording together.
  void requestZoom() {
    if (Build.VERSION.SDK_INT < 30 || (minimum >= 1 && maximum <= 1) || closed) return;
    handler.removeCallbacks(applyZoom);
    handler.post(applyZoom);
  }

  final Runnable applyZoom =
      () -> {
        if (closed || waitingForBase || live == null || Build.VERSION.SDK_INT < 30) return;
        float desired = Framing.cameraZoom(ui.zoom,minimum,maximum);
        if (desired == sent) return;
        try {
          builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, desired);
          live.setRepeatingRequest(builder.build(), callback, handler);
          sent = desired;
        } catch (Exception e) {
          minimum = maximum = 1; zoomLimit=4;
          // Stop requesting unsupported ratios. Restore the original request if possible.
          try {
            builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, null);
            live.setRepeatingRequest(builder.build(), callback, handler);
            sent=1;
          } catch(Exception ignored) { /* keep the current repeating stream */ }
          ui.runOnUiThread(
              () -> {
                if (ui.session == this) ui.setZoom(ui.zoom);
              });
        }
      };

  SparkArt[] designs;
  SparkArt mainText,mainPicture;
  Session(Main activity, Surface out, int w, int h) {
    ui = activity;
    thread.start();
    handler = new Handler(thread.getLooper());
    handler.post(
        () -> {
          try {
            open(out, w, h);
          } catch (Exception e) {
            fail(e);
          }
        });
  }

  void open(Surface out, int w, int h) throws Exception {
    sm = ui.getSystemService(SensorManager.class);
    Sensor sensor = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
    if (sensor == null) sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
    tracked =
        sensor != null
            && sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME, handler);
    CameraManager cm = ui.getSystemService(CameraManager.class);
    {
      String id=rearCamera(cm);
      CameraCharacteristics p = cm.getCameraCharacteristics(id);

      Size[] sizes =
          p.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
              .getOutputSizes(SurfaceTexture.class);
      int[] opt = settings = Options.load(ui);
      ArtCollection collection=ArtEditor.collection(ui.getSharedPreferences("sparkArt",0));
      designs=collection.active();mainText=collection.main(false);mainPicture=collection.main(true);
      targetPitch = (int) Math.round(Math.toDegrees(Show.elevation(opt)));
      pose = Show.upright(0, Show.elevation(opt));
      if (Build.VERSION.SDK_INT >= 30) {
        Range<Float> range = p.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE);
        if (range != null && range.getLower() > 0 && range.contains(1f)) {
          minimum=range.getLower();
          maximum=Math.min(10f,range.getUpper());
        }
      }
      Size best = sizes[0];
      double score = Double.MAX_VALUE;
      for (Size size : sizes) {
        double d =
            Math.abs(size.getWidth() - 1280)
                + Math.abs(size.getHeight() - (opt[8] == 0 ? 960 : 720)) * 1.5;
        if (d < score) {
          best = size;
          score = d;
        }
      }
      int cw = best.getWidth(), ch = best.getHeight();
      screenWidth=w;screenHeight=h;
      sensorOrientation=p.get(CameraCharacteristics.SENSOR_ORIENTATION);
      displayRotation=ui.getWindowManager().getDefaultDisplay().getRotation();
      SizeF physical = p.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
      float[] focal = p.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
      float pixels =
          physical != null && focal != null && focal.length > 0
              ? focal[0] * cw / physical.getWidth()
              : cw * .78f;
      scanLenses(cm,p,pixels/cw);
      realTime =
          Integer.valueOf(1).equals(p.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE));
      lens =
          new Lens(
              out,
              w,
              h,
              cw,
              ch,
              (sensorOrientation + 360 - displayRotation*90)%360,
              pixels,
              opt);
      lens.image.setOnFrameAvailableListener(this::frame, handler);
      cm.openCamera(
          id,
          new CameraDevice.StateCallback() {
            public void onOpened(CameraDevice c) {
              if (closed) {
                c.close();
                return;
              }
              device = c;
              try {
                CaptureRequest.Builder req = c.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                req.addTarget(lens.input);
                if (Build.VERSION.SDK_INT >= 31) {
                  int[] crops = p.get(CameraCharacteristics.SCALER_AVAILABLE_ROTATE_AND_CROP_MODES);
                  if (crops != null)
                    for (int mode : crops)
                      if (mode == 0) req.set(CaptureRequest.SCALER_ROTATE_AND_CROP, 0);
                }
                req.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, 0);
                int[] bands=p.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_ANTIBANDING_MODES);
                if(bands!=null)for(int band:bands)if(band==CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO){
                  req.set(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,band);break;
                }
                int[] modes = p.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
                if (modes != null)
                  for (int mode : modes) if (mode == 4) req.set(CaptureRequest.CONTROL_AF_MODE, 4);
                c.createCaptureSession(
                    Collections.singletonList(lens.input),
                    new CameraCaptureSession.StateCallback() {
                      public void onConfigured(CameraCaptureSession s) {
                        if (!closed)
                          try {
                            live = s;
                            builder = req;
                            s.setRepeatingRequest(
                                req.build(), (minimum < 1 || maximum > 1) ? callback : null, handler);
                            if(waitingForBase)handler.postDelayed(()->{
                              if(!closed&&waitingForBase)startZoom();
                            },450);
                            else startZoom();
                          } catch (Exception e) {
                            fail(e);
                          }
                      }

                      public void onConfigureFailed(CameraCaptureSession s) {
                        fail(new Exception("相机配置失败"));
                      }
                    },
                    handler);
              } catch (Exception e) {
                fail(e);
              }
            }

            public void onDisconnected(CameraDevice c) {
              c.close();
              fail(new Exception("相机已断开"));
            }

            public void onError(CameraDevice c, int code) {
              c.close();
              fail(new Exception("相机错误 " + code));
            }
          },
          handler);
    }
  }

  void resize(int w,int h) {
    handler.post(()->{
      if(closed||lens==null||settings==null||w<=0||h<=0)return;
      screenWidth=w;screenHeight=h;
      applyScreenSize();
    });
  }

  void applyScreenSize(){
    if(lens==null||settings==null)return;
    if(movie==null)displayRotation=ui.getWindowManager().getDefaultDisplay().getRotation();
    lens.resizeScreen(screenWidth,screenHeight,
        (sensorOrientation+360-displayRotation*90)%360,settings,movie!=null);
  }

  public void onSensorChanged(SensorEvent e) {
    int i = head++ & 63;
    times[i] = e.timestamp;
    SensorManager.getRotationMatrixFromVector(history[i], e.values);
  }

  public void onAccuracyChanged(Sensor s, int a) {}

  void frame(SurfaceTexture st) {
    if (closed) return;
    try {
      st.updateTexImage();
      long cameraStamp=st.getTimestamp();
      if(cameraStamp>0&&cameraStamp==lastCameraStamp)return;
      long frameTarget=cameraStamp-lastCameraStamp;
      lastCameraStamp=cameraStamp;
      st.getTransformMatrix(lens.matrix);
      Framing.normalize(lens.matrix);
      float target=ui.zoom, optical=lastDelivered;
      if (cursor > 0) {
        long stamp = st.getTimestamp(), nearest = Long.MAX_VALUE;
        for (int i = 0; i < 32; i++)
          if (zoomTimes[i] != 0 && zoomTimes[i]<=stamp && stamp-zoomTimes[i] < nearest) {
            nearest = Math.abs(zoomTimes[i] - stamp);
            optical = zoomRatios[i];
            lastNative=nativeRatios[i];
          }
      }
      lastDelivered=optical;
      float digital=Framing.cropZoom(target,optical);
      Framing.zoom(lens.matrix, digital);
      float scale = digital * optical;
      // Ease changes in resolving power, never the geometric scale or the horizon.
      float detail=Framing.detail(scale,lastNative);
      resolvedDetail=scale<=1?0:resolvedDetail+.32f*(detail-resolvedDetail);
      lens.detail=Quality.level(settings)==Quality.LOW?0:resolvedDetail;
      long now = SystemClock.elapsedRealtimeNanos(),
          ts = realTime ? st.getTimestamp() : now - 50000000L;
      float[] sensed=ScreenLayout.poseAt(ts,times,history,interpolated);
      if(movie==null && displayRotation!=ui.getWindowManager().getDefaultDisplay().getRotation())applyScreenSize();
      if(sensed!=null){ScreenLayout.screenPose(sensed,displayRotation,screenPose);sensed=screenPose;}
      boolean dragging=ViewControl.mode(settings)==ViewControl.DRAG;
      if(dragging){
        if(!manualView.initialized())manualView.capture(sensed==null?pose:sensed);
        pose=manualView.matrix();
      }else if(sensed!=null)pose=ViewControl.phone(sensed,stablePose);
      if ((tracked||dragging) && now > nextGuide) {
        nextGuide = now + 240000000L;
        int pitch =
            (int) Math.round(Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, -pose[8])))));
        int diff = targetPitch - pitch;
        guide =
            Math.abs(diff) <= 4
                ? "已对准 · " + targetPitch + "°"
                : (diff > 0 ? "↑ 抬高 " : "↓ 降低 ") + Math.abs(diff) + "°";
        if (settings[15] > 0)
          guide = "方圆 "+Show.FIELD[settings[15]]+" 米 · "+guide;
        if(Density.cityEnabled(settings)&&Density.extended(settings))
          guide="远景 "+Density.farLimit(settings)+" 米 · "+guide;
        if(Show.adjusted(settings))
          guide="实际 "+targetPitch+"° · "+(Math.abs(diff)<=4?"已对准":(diff>0?"抬高 ":"降低 ")+Math.abs(diff)+"°");
        if(Presets.newYear(settings))guide="三羊开泰 · "+(Math.abs(diff)<=4?"已对准":(diff>0?"抬高 ":"降低 ")+Math.abs(diff)+"°");
        if(settings[Presets.PRESET]==5&&Density.level(settings)>0&&Observation.mode(settings)==Observation.GROUND)
          guide=pitch>31?"稍微压低镜头":pitch<12?"稍微抬高镜头":"仲夏花火夜";
        if(GroundShow.mode(settings)==GroundShow.ONLY){
          guide="地面烟花 · "+(Math.abs(diff)<=5?"已对准":(diff>0?"抬高 ":"降低 ")+Math.abs(diff)+"°");
        }
        if(GiantShow.solo(settings))guide=GiantShow.label(settings)+" · "+(Math.abs(diff)<=4?"已对准":(diff>0?"↑ 抬高 ":"↓ 降低 ")+Math.abs(diff)+"°");
        if(dragging)guide="手指视角 · "+guide;
        String hint = guide + "　·　轻触点火";
        if (ready && movie == null && demo==null)
          ui.runOnUiThread(
              () -> {
                if (ui.session == this && !ui.busy && !ui.recording && ui.shutter.isEnabled())
                  ui.status.setText(hint);
              });
      }
      int n = 0;
      float horizontal=(settings[10]==1?-lens.fx:lens.fx)*scale,vertical=lens.fy*scale;
      float[] physical=sensed==null?Show.upright(0,0):sensed;
      boolean exporting=saveWindow.inFlight.get()>0;
      ArSaveWindow.Arm measure=exporting?saveWindow.observation:null;
      if(measure!=null)measure.accepted(cameraStamp);
      boolean skip=saveWindow.skip(exporting,measure,HorizonMask.mode(settings),ready,movie!=null,
          show!=null,demo!=null,opening!=null,ui.calibrating);
      HorizonMask currentMask=skip?null:lens.horizon(settings,physical,horizontal,vertical,now,measure);
      int[] fit=ScreenLayout.fit(screenWidth,screenHeight,lens.frame.width,lens.frame.height);
      ui.calibrationLine(physical,horizontal,vertical,fit[0],fit[1]);
      if(!ready){
        ready=true;
        if(!beginDemo())ui.update(this,0,dragging?"手指拖动烟花视角，轻触点火":tracked?"对准天空，轻触点火":"缺少姿态传感器，可切换手指拖动");
      }
      Sound audio=demo!=null?demo:movie!=null?movie.audio:null;
      if(audio!=null){
        if(start==0){
          long deadline=demo!=null?demoWaitUntil:movie.audioWaitUntil;
          if(settings[6]>0&&!audio.ready&&now<deadline){
            lens.draw(false,null,0,0);return;
          }
          int[] active=demo!=null?Opening.demoOptions(settings):settings;
          show=new Show(active,pose,audio);
          if(demo==null){show.designs=designs;show.setMainArt(mainText,mainPicture);}
          opening=!Presets.newYear(active)&&NewYear.selection(active)==0&&!GiantShow.solo(active)&&active[Opening.KEY]==1?new Opening(show):null;
          if(demo!=null&&opening!=null)opening.showcase();
          now=SystemClock.elapsedRealtimeNanos();
          start=now;
          audio.startAt(start);
        }
        show.liveCamera=true;
        show.groundView=sensed==null||opening!=null&&opening.reveal<1?null:lens.groundView;
        show.horizon=currentMask;
        show.foreground=lens.foreground();
        show.zoomDetail=resolvedDetail;
        float elapsed=(now-start)*1e-9f;
        n=opening==null?show.frame(elapsed,pose,horizontal,vertical)
          :opening.frame(elapsed,pose,horizontal,vertical,currentMask);
        updateOpeningGuide(now,elapsed,vertical,dragging);
        lens.reveal=opening==null?1:opening.reveal;
        if(opening!=null&&elapsed<.34f)lens.reveal=1-Opening.smooth(elapsed/.34f);
        if(demo!=null){
          if(elapsed>=180)fadeDemo(now);
          if(exitAt!=0){
            float fade=Opening.smooth((now-exitAt)*1e-9f/Opening.EXIT);
            lens.brightness=1-fade;
            lens.reveal+=(1-lens.reveal)*fade;
          }
        }
      }
      lens.draw(false,show,n,0);
      if(measure!=null)measure.swaps.incrementAndGet();
      if(audio!=null){
        audio.commitFrame((now-start)*1e-9f);
        if(demo!=null){
          if(now==start)ui.getSharedPreferences("show",0).edit()
            .putBoolean(Opening.SEEN,true).remove(Opening.REPLAY).apply();
          if(exitAt!=0&&lens.brightness<=0)endDemo();
        }else if(Opening.writeFrame(settings,opening==null?1:opening.reveal)){
          if(videoStart==0){
            videoStart=now;
            movie.audio.exportOffset=Opening.sampleOffset(videoStart-start);
            if(waitingForVideo){
              waitingForVideo=false;
              ui.runOnUiThread(()->{if(ui.session==this&&ui.recording)ui.started=SystemClock.elapsedRealtime();});
            }
            if(movie.micRequested&&!movie.startMic())ui.runOnUiThread(()->android.widget.Toast.makeText(ui,"麦克风不可用，将仅录制烟花音效",android.widget.Toast.LENGTH_LONG).show());
          }
          movie.drain(false);
          lens.draw(true,show,n,now-videoStart+1000000000L);
          if(now-videoStart>180000000000L||show!=null&&GiantShow.stopAfterOne(show.opt)&&show.giant!=null&&(now-start)*1e-9f>=show.giant.endTime()){stop();return;}
        }
        if(show!=null)show.reportFrameCost((SystemClock.elapsedRealtimeNanos()-now)*1e-6f);
      }
      if(show!=null&&show.cinema.enabled){
        long frameCost=SystemClock.elapsedRealtimeNanos()-now;
        show.reportCinematicCost(frameCost,frameTarget);
      }
    }catch(Exception e){
      fail(e);
    }
  }

  void toggle() {
    handler.post(
        () -> {
          if (!ready || closed) return;
          if(demo!=null){fadeDemo(SystemClock.elapsedRealtimeNanos());return;}
          if (movie != null) {
            stop();
            return;
          }
          try {
            applyScreenSize();
            movie = new Movie(ui, lens.vw, lens.vh, settings);
            lens.record = lens.window(movie.surface);
            start=videoStart=0;
            waitingForVideo=!Opening.writeFrame(settings,0);
            ui.update(this, 1, "");
          } catch (Exception e) {
            discard();
            ui.update(this, 0, "无法启动录像，请检查存储空间或编码支持");
            Log.e("Sky", "start", e);
          }
        });
  }

  void discard() {
    if (movie != null) {
      movie.release();
      movie.cleanup();
      movie = null;
    }
  }

  void stop() {
    if (movie == null) return;
    clearOpeningGuide();
    waitingForVideo=false;
    if(videoStart==0){
      lens.detach();
      discard();
      show=null;opening=null;lens.reveal=1;
      if(!closed){applyScreenSize();ui.update(this,0,"已停止，未录制片头");}
      return;
    }
    Movie m = movie;
    movie = null;
    show = null;
    opening=null; lens.reveal=1;
    try {
      lens.detach();
      m.finish();
      applyScreenSize();
      ui.runOnUiThread(() -> ui.ask(m,saveWindow));
    } catch (Exception e) {
      m.cleanup();
      ui.update(this, 0, "未录到有效画面，请重试");
      Log.e("Sky", "end", e);
    }
  }

  void fail(Exception e) {
    if (closed) return;
    clearOpeningGuide();
    Log.e("Sky", "camera", e);
    ui.update(this, 2, "相机或录制中断，点此重试");
    shutdown();
  }

  void shutdown() {
    if (closed) return;
    closed = true;
    ready = false;
    if (sm != null) sm.unregisterListener(this);
    if (device != null) device.close();
    if(demo!=null)endDemo();
    if (movie != null) stop();
    if (lens != null) lens.close();
    thread.quitSafely();
  }

  void close() {
    handler.post(this::shutdown);
  }
}
