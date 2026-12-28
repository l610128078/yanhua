package cn.sky.bloom;

import android.app.Activity;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;

/** A normal overlay view, outside both the camera and the video encoder. */
final class UpdateStrip extends LinearLayout {
  private final TextView title;
  private final float density;
  private final Runnable timeout;
  long shownAt=-1,hiddenAt=-1; // monotonic actual view transition timing for diagnostics
  private int dp(int value){return Math.round(value*density);}
  UpdateStrip(Activity host,Runnable accept,Runnable expire){
    super(host);
    density=getResources().getDisplayMetrics().density;
    timeout=expire;
    setGravity(Gravity.CENTER_VERTICAL);
    setBackground(Options.bg(0xf21b2436,dp(18)));
    setPadding(dp(14),0,dp(6),0);
    setElevation(dp(6));setClickable(true);
    setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
    title=new TextView(host);title.setTextSize(14);title.setTextColor(-1);
    title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
    addView(title,new LayoutParams(0,-2,1));
    TextView action=new TextView(host);
    action.setText("更新");action.setTextColor(0xff201608);action.setTextSize(14);
    action.setGravity(Gravity.CENTER);action.setFocusable(true);
    action.setBackground(new android.graphics.drawable.InsetDrawable(
        Options.bg(0xffffcb88,dp(14)),0,dp(6),0,dp(6)));
    action.setOnClickListener(v->accept.run());
    addView(action,new LayoutParams(dp(62),dp(48)));
    setVisibility(GONE);
  }
  void position(int left,int top,int right,int width){
    FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(
        Math.min(dp(308),Math.max(1,width-left-right)),-2,Gravity.TOP|Gravity.LEFT);
    p.leftMargin=left;p.topMargin=top;p.rightMargin=right;
    setLayoutParams(p);
  }
  void display(String label){
    title.setText(label);
    removeCallbacks(timeout);
    shownAt=android.os.SystemClock.uptimeMillis();hiddenAt=-1;
    setVisibility(VISIBLE);
    postDelayed(timeout,LaunchNotice.DURATION);
  }
  void dismiss(){if(getVisibility()==VISIBLE)hiddenAt=android.os.SystemClock.uptimeMillis();removeCallbacks(timeout);setVisibility(GONE);}
  @Override protected void onDetachedFromWindow(){
    removeCallbacks(timeout);super.onDetachedFromWindow();
  }
}
