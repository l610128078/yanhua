package cn.sky.bloom;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

/** Transparent Activity affordances only. They cannot enter either clean GL target. */
final class FlightInsetControls {
 interface Host{void inset(FlightDualRecordingUi.Bounds rect,int pixelWidth,int pixelHeight);void swap();}
 final FrameLayout root;final Host host;final float den;final SharedPreferences prefs;
 final FlightPictureInPicture model;final Panel panel;final TextView restore;
 private String lastBounds="";private boolean paused;private final Runnable delayed;
 FlightInsetControls(FrameLayout root,SharedPreferences prefs,Host host){
  this.root=root;this.prefs=prefs;this.host=host;den=root.getResources().getDisplayMetrics().density;
  model=new FlightPictureInPicture(null,new FlightPictureInPicture.Saved(prefs.getBoolean("inset-shown",false),prefs.getFloat("inset-x",1),prefs.getFloat("inset-y",0),prefs.getFloat("inset-size",.46f)));
  delayed=()->{FlightPictureInPicture.Result r=model.touch(FlightPictureInPicture.Event.TICK,-1,0,0,SystemClock.uptimeMillis());if(r.swap)host.swap();};
  panel=new Panel();panel.setFocusable(true);panel.setClickable(true);root.addView(panel,0,0);
  restore=new TextView(root.getContext());restore.setText("小窗");restore.setTextSize(12);restore.setTextColor(0xffffffff);restore.setGravity(Gravity.CENTER);
  restore.setBackground(Options.bg(0xb3273146,px(18)));restore.setFocusable(true);restore.setOnClickListener(v->toggle());root.addView(restore,0,0);
  panel.setVisibility(View.GONE);restore.setVisibility(View.GONE);
 }
 void setPaused(boolean value){if(paused==value)return;paused=value;cancel();apply(false);}
 void toggle(){model.show(!model.save().shown);apply(true);}
 void cancel(){panel.removeCallbacks(delayed);model.cancel();}
 int px(double dp){return (int)Math.round(dp*den);}
 static FlightPictureInPicture.Rect r(FlightHudLayout.Rect x){return new FlightPictureInPicture.Rect(x.left,x.top,x.right,x.bottom);}
 void layout(FlightHudLayout h){
  if(h==null)return;
  model.setWindow(new FlightPictureInPicture.Window(r(h.safe),r(h.route),r(h.exit),r(h.hudToggle),r(h.leftPad),r(h.rightPad),r(h.record),r(h.recordStatus)));apply(false);
 }
 void place(View v,FlightPictureInPicture.Rect r){
  if(r.empty()){v.setVisibility(View.GONE);return;}
  v.setVisibility(View.VISIBLE);FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)v.getLayoutParams();
  int w=px(r.right)-px(r.left),h=px(r.bottom)-px(r.top);
  if(lp.leftMargin==px(r.left)&&lp.topMargin==px(r.top)&&lp.width==w&&lp.height==h)return;
  lp.leftMargin=px(r.left);lp.topMargin=px(r.top);lp.width=w;lp.height=h;v.setLayoutParams(lp);
 }
 void apply(boolean save){
  FlightPictureInPicture.Layout l=model.layout();boolean suppressed=paused&&l.shouldDrawInset();
  place(panel,suppressed?FlightPictureInPicture.Rect.EMPTY:l.panel);
  place(restore,suppressed?new FlightPictureInPicture.Rect(l.panel.left,l.panel.top,l.panel.left+48,l.panel.top+48):l.restore);
  restore.setText(suppressed?"已暂停":"小窗");
  panel.setContentDescription(l.accessibilityState());restore.setContentDescription(suppressed?"低画质：小窗已暂停；轻点关闭小窗设置":l.display==FlightPictureInPicture.Display.NO_ROOM?"空间不足，小窗暂不显示；轻点关闭":l.toggleLabel());panel.invalidate();
  if(save){FlightPictureInPicture.Saved s=model.save();prefs.edit().putBoolean("inset-shown",s.shown).putFloat("inset-x",(float)s.x).putFloat("inset-y",(float)s.y).putFloat("inset-size",(float)s.size).apply();}
  int w=root.getWidth(),h=root.getHeight();if(w<1||h<1)return;
  int left=px(l.panel.left),top=px(l.panel.top),right=Math.min(w,px(l.panel.right)),bottom=Math.min(h,px(l.panel.bottom));
  String key=w+":"+h+":"+left+":"+top+":"+right+":"+bottom;
  if(!key.equals(lastBounds)){lastBounds=key;host.inset(!l.shouldDrawInset()||right<=left||bottom<=top?null:new FlightDualRecordingUi.Bounds((float)left/w,(float)top/h,(float)right/w,(float)bottom/h),Math.max(0,right-left),Math.max(0,bottom-top));}
 }
 final class Panel extends View{
  final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
  Panel(){super(root.getContext());}
  @Override protected void onDraw(Canvas c){
   int w=getWidth(),h=getHeight();paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(px(1));paint.setColor(0xb5f5cf96);c.drawRect(1,1,w-1,h-1,paint);
   paint.setStyle(Paint.Style.FILL);paint.setTextSize(px(17));paint.setColor(0xddeeeeee);c.drawText("×",w-px(22),px(21),paint);c.drawText("↙",px(6),h-px(6),paint);
  }
  @Override public boolean performClick(){super.performClick();if(model.accessibleSwap())host.swap();return true;}
  @Override public boolean onTouchEvent(MotionEvent e){
   int action=e.getActionMasked();
   if(action==MotionEvent.ACTION_CANCEL){cancel();return true;}
   int from=action==MotionEvent.ACTION_MOVE?0:e.getActionIndex(),to=action==MotionEvent.ACTION_MOVE?e.getPointerCount():from+1;
   FlightPictureInPicture.Event type=action==MotionEvent.ACTION_MOVE?FlightPictureInPicture.Event.MOVE:
     action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP?FlightPictureInPicture.Event.UP:FlightPictureInPicture.Event.DOWN;
   boolean used=false;int left=getLeft(),top=getTop();for(int i=from;i<to;i++){
     FlightPictureInPicture.Result r=model.touch(type,e.getPointerId(i),(left+e.getX(i))/den,(top+e.getY(i))/den,e.getEventTime());used|=r.consumed;if(r.swap)host.swap();
   }
   apply(type==FlightPictureInPicture.Event.UP);removeCallbacks(delayed);if(model.pendingTap())postDelayed(delayed,FlightPictureInPicture.DOUBLE_MS+8);
   return used;
  }
 }
}
