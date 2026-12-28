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

/** Standalone virtual sky. No Camera2 session or recording surface. */
public final class FlightActivity extends Activity {
  static final String[] ROUTES={"手动飞行","曲线穿花","环绕巡航","俯冲拉升","海湾穿越"};
  private GLSurfaceView sky;
  private Pilot pilot;
  private Stick left,right;
  private TextView route;
  private int selected=Flight.BAY;
  // Read-only render progress, also used by the isolated emulator smoke check.
  volatile int renderedFrames, particleFrames;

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
          }).show();
    });
    left=new Stick(true);
    right=new Stick(false);
    root.addView(left,0,0);root.addView(right,0,0);
    root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
      if(r-l==or-ol&&b-t==ob-ot)return;
      int size=Math.min(dp(148),Math.min((r-l)/2-dp(12),b-t-dp(88)));
      for(Stick stick:new Stick[]{left,right}){
        stick.release();
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(Math.max(dp(64),size),
            Math.max(dp(64),size),Gravity.BOTTOM|(stick==left?Gravity.LEFT:Gravity.RIGHT));
        p.setMargins(dp(8),0,dp(8),dp(14));
        stick.setLayoutParams(p);
      }
    });
    setContentView(root);
    Toast.makeText(this,"轻推摇杆即可接管，点右上角切换航线",Toast.LENGTH_SHORT).show();
  }

  private void select(int mode){
    selected=mode;
    route.setText(ROUTES[mode]+"  ▾");
    sky.queueEvent(()->pilot.flight.select(mode));
  }

  @Override protected void onResume(){
    super.onResume();
    sky.onResume();
  }

  @Override protected void onPause(){
    left.release();right.release();
    sky.onPause();
    pilot.stop();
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
    int program,width,height;
    BaySky bay;
    Lens.ParticleLocations locations;
    float turn,lift,side,speed;
    long last;

    Pilot(int[] options){flight=new Flight(options);}

    void stop(){
      if(flight.show.sound!=null)flight.show.sound.close();
      flight.show.sound=null;
      last=0;
    }

    @Override public void onSurfaceCreated(GL10 gl,EGLConfig config){
      program=Lens.lightProgram();
      bay=new BaySky();
      locations=new Lens.ParticleLocations(program);
      glClearColor(.016f,.028f,.068f,1);
      glEnable(GL_BLEND);
      glBlendFunc(GL_ONE,GL_ONE);
    }

    @Override public void onSurfaceChanged(GL10 gl,int w,int h){
      width=w;height=Math.max(1,h);
      glViewport(0,0,w,h);
    }

    @Override public void onDrawFrame(GL10 gl){
      Show show=flight.show;
      if(last==0&&show.volume>0){
        try{
          show.sound=new Sound(getApplicationContext(),show.opt);
          show.audioOffset=flight.time;
          show.sound.startAt(android.os.SystemClock.elapsedRealtimeNanos());
        }catch(java.io.IOException e){android.util.Log.w("Sky","飞行音效不可用",e);}
      }
      long now=android.os.SystemClock.elapsedRealtimeNanos();
      float dt=last==0?0:Math.min(.1f,(now-last)*1e-9f);
      last=now;
      flight.step(dt,turn,lift,side,speed);
      int count=flight.render(width/(float)height);
      glClear(GL_COLOR_BUFFER_BIT);
      bay.draw(flight);
      glUseProgram(program);
      glUniform1f(locations.w,width*.5f);
      if(count>0){
        Lens.attr(locations.a,show.points,0,3,32);
        Lens.attr(locations.rgb,show.points,3,3,32);
        Lens.attr(locations.delta,show.points,6,2,32);
        glDrawArrays(GL_POINTS,0,count);
      }
      if(show.sound!=null)show.sound.commitFrame(flight.time-show.audioOffset);
      renderedFrames++;if(count>0)particleFrames++;
    }
  }
}
