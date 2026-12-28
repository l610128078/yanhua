package cn.sky.bloom;

import android.app.Dialog;
import android.content.pm.PackageInfo;
import android.graphics.Typeface;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

/** In-app, local-only changelog; never contacts release services. */
final class HistoryDialog {
  static void open(Options a,boolean history){
    PackageInfo pkg=Updates.installed(a);long code=pkg.getLongVersionCode();
    List<ReleaseHistory.Entry> entries;
    boolean available=true;
    try(InputStreamReader reader=new InputStreamReader(a.getAssets().open(ReleaseHistory.ASSET),StandardCharsets.UTF_8)){
      entries=ReleaseHistory.read(reader);
    }catch(IOException e){entries=Collections.emptyList();available=false;}
    Dialog dialog=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
    LinearLayout root=new LinearLayout(a);root.setOrientation(1);root.setBackgroundColor(0xff0d101c);
    LinearLayout header=new LinearLayout(a);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(a.dp(10),a.dp(6),a.dp(10),a.dp(4));
    TextView back=a.row("‹ 返回",15,0xffffce92);back.setMinHeight(a.dp(48));back.setPadding(a.dp(6),a.dp(8),a.dp(12),a.dp(8));back.setOnClickListener(v->dialog.dismiss());
    TextView title=a.row(history?"历史版本更新日志":"本次更新日志",19,-1);title.setTypeface(null,Typeface.BOLD);title.setPadding(0,0,0,0);title.setGravity(Gravity.CENTER);
    header.addView(back);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));root.addView(header);
    TextView current=a.row("当前安装版本 v"+pkg.versionName+" · 可离线查看",14,0xffbfcce7);current.setPadding(a.dp(18),a.dp(6),a.dp(18),a.dp(10));current.setGravity(Gravity.CENTER);root.addView(current);
    ScrollView scroll=new ScrollView(a);scroll.setFillViewport(true);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    LinearLayout list=new LinearLayout(a);list.setOrientation(1);list.setPadding(a.dp(14),a.dp(4),a.dp(14),a.dp(18));
    scroll.addView(list,new ScrollView.LayoutParams(a.dp(ScreenLayout.settingsWidth(a.getResources().getConfiguration().screenWidthDp)),-2,Gravity.CENTER_HORIZONTAL));
    scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{int width=Math.min(r-l,a.dp(680));if(width>0&&list.getLayoutParams().width!=width){ScrollView.LayoutParams p=(ScrollView.LayoutParams)list.getLayoutParams();p.width=width;list.setLayoutParams(p);}});
    if(!available)list.addView(a.row("暂时无法读取本地更新日志。",16,0xffffce92));
    else if(history){
      List<ReleaseHistory.Entry> old=ReleaseHistory.previous(entries,code);
      android.widget.EditText filter=new android.widget.EditText(a);
      filter.setHint("搜索版本号或更新内容");filter.setSingleLine(true);
      filter.setTextColor(-1);filter.setHintTextColor(0xffbfcce7);filter.setMinHeight(a.dp(48));
      filter.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
      list.addView(filter);
      TextView summary=a.row("共 "+old.size()+" 个历史版本 · 点击展开查看",14,0xffbfcce7);
      list.addView(summary);
      int first=list.getChildCount();
      for(ReleaseHistory.Entry entry:old)add(a,list,entry,true);
      if(old.isEmpty()){filter.setVisibility(View.GONE);summary.setText("暂无更早的版本记录。");}
      filter.addTextChangedListener(new android.text.TextWatcher(){
        public void beforeTextChanged(CharSequence s,int start,int count,int after){}
        public void onTextChanged(CharSequence s,int start,int before,int count){}
        public void afterTextChanged(android.text.Editable text){
          String query=text.toString();int found=0;
          for(int i=0;i<old.size();i++){
            boolean match=old.get(i).matches(query);
            list.getChildAt(first+i).setVisibility(match?View.VISIBLE:View.GONE);
            if(match)found++;
          }
          summary.setText(found==0?"没有匹配的历史版本":"共 "+found+" 个历史版本 · 点击展开查看");
        }
      });
    }else{
      ReleaseHistory.Entry entry=ReleaseHistory.current(entries,code);
      if(entry==null)list.addView(a.row("当前版本暂无更新日志。",16,0xffbfcce7));
      else add(a,list,entry,false);
    }
    root.setOnApplyWindowInsetsListener((v,w)->{
      if(Build.VERSION.SDK_INT>=30){android.graphics.Insets safe=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());root.setPadding(safe.left,safe.top,safe.right,safe.bottom);}
      else root.setPadding(w.getSystemWindowInsetLeft(),w.getSystemWindowInsetTop(),w.getSystemWindowInsetRight(),w.getSystemWindowInsetBottom());return w;
    });
    dialog.setContentView(root);
    if(dialog.getWindow()!=null)dialog.getWindow().setSoftInputMode(
        android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|
        android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,-1);root.requestApplyInsets();
  }
  static void add(Options a,LinearLayout list,ReleaseHistory.Entry entry,boolean collapse){
    LinearLayout card=new LinearLayout(a);card.setOrientation(1);card.setBackground(Options.bg(0xff202b42,a.dp(14)));card.setPadding(a.dp(16),a.dp(4),a.dp(16),a.dp(6));
    String label=entry.title()+(collapse?"":" · 当前版本");
    TextView heading=a.row(label,17,0xffffce92);heading.setTypeface(null,Typeface.BOLD);heading.setPadding(0,a.dp(10),0,a.dp(10));heading.setMinHeight(a.dp(48));
    TextView body=a.row(entry.notes,15,0xffe3e8f6);body.setPadding(0,0,0,a.dp(10));body.setLineSpacing(a.dp(4),1);body.setTextIsSelectable(true);
    card.addView(heading);card.addView(body);
    if(collapse){
      body.setVisibility(View.GONE);heading.setText(label+"  ﹀");heading.setFocusable(true);
      heading.setContentDescription(label+"，展开更新内容");
      heading.setOnClickListener(v->{boolean expand=body.getVisibility()!=View.VISIBLE;body.setVisibility(expand?View.VISIBLE:View.GONE);heading.setText(label+(expand?"  ﹇":"  ﹀"));heading.setContentDescription(label+(expand?"，收起更新内容":"，展开更新内容"));});
    }
    list.addView(card,a.spaced(8));
  }
  private HistoryDialog(){}
}
