package cn.sky.bloom;

import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** Shared, scrollable editor surface. The host library remains at its current scroll position. */
final class ArtPanel extends Dialog {
  static final int GOLD=0xffffcb88, INK=0xff171729, MUTED=0xffbdcbe4, RED=0xffffb6b1;
  final Options host;
  final LinearLayout body;
  ArtPanel(Options host,String title,String close){
    super(host,android.R.style.Theme_Material_Dialog_NoActionBar);
    this.host=host;
    setTitle(title);
    LinearLayout root=new LinearLayout(host);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackground(surface(host,0xff121a2b,0xff34425e,24));
    root.setPadding(dp(14),dp(6),dp(14),dp(12));
    LinearLayout top=new LinearLayout(host);
    top.setGravity(Gravity.CENTER_VERTICAL);
    TextView heading=label(title,19,-1);
    heading.setTypeface(null,Typeface.BOLD);
    top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
    TextView exit=host.row(close,15,GOLD);
    exit.setGravity(Gravity.CENTER);
    exit.setMinWidth(dp(56));exit.setMinHeight(dp(48));
    exit.setPadding(dp(8),0,dp(8),0);
    exit.setFocusable(true);exit.setOnClickListener(v->dismiss());
    top.addView(exit);root.addView(top);
    ScrollView scroll=new ScrollView(host);
    body=new LinearLayout(host);body.setOrientation(LinearLayout.VERTICAL);
    scroll.addView(body);
    root.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));
    setContentView(root);
    setCanceledOnTouchOutside(true);
    Window w=getWindow();
    w.setBackgroundDrawable(new ColorDrawable(0));
    w.setDimAmount(.6f);
    w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    int width=host.getResources().getConfiguration().screenWidthDp;
    w.setLayout(dp(Math.min(460,width-24)),WindowManager.LayoutParams.WRAP_CONTENT);
  }
  int dp(int v){return host.dp(v);}
  static GradientDrawable surface(Options h,int color,int edge,int radius){
    GradientDrawable bg=Options.bg(color,h.dp(radius));
    bg.setStroke(h.dp(1),edge);
    return bg;
  }
  TextView label(String name,int size,int color){
    TextView t=host.row(name,size,color);
    t.setPadding(dp(6),dp(6),dp(6),dp(6));
    return t;
  }
  void add(View v){
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
    lp.topMargin=dp(6);body.addView(v,lp);
  }
  void note(String text){add(label(text,13,MUTED));}
  static void style(Options h,TextView t,boolean active){
    t.setSelected(active);
    t.setTextColor(active?INK:0xffeef2ff);
    t.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x337893c8),
        surface(h,active?GOLD:0xff202e47,active?GOLD:0xff314362,14),null));
  }
  TextView action(String text,boolean active,Runnable task){
    TextView t=label(text,15,-1);t.setMinHeight(dp(48));t.setGravity(Gravity.CENTER);
    t.setFocusable(true);t.setOnClickListener(v->task.run());
    style(host,t,active);
    return t;
  }
  void danger(String name,Runnable task){
    TextView t=action(name,false,task);t.setTextColor(RED);
    t.setBackground(surface(host,0xff321f2d,0xff553040,14));add(t);
  }
  void pair(TextView a,TextView b){
    LinearLayout bar=new LinearLayout(host);
    LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-1,1);
    left.rightMargin=dp(6);bar.addView(a,left);
    bar.addView(b,new LinearLayout.LayoutParams(0,-1,1));add(bar);
  }
}
