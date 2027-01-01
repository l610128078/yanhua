package cn.sky.bloom;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;

public class Options extends Activity {
  static String[] labels = {
    "花型", "编排", "主花距离", "配色", "燃放节奏", "拖尾长度", "烟花音量", "风向", "取景", "方向校正", "镜像", "绽放直径", "火星粗细", "方位",
    "主花仰角", "燃放半径", "", "", "真实烟雾", "麦克风录音", "烟花秀", "烟花密集度", "视角控制", "画质", "声画同步", "观景位置", "地面相对高度", "楼顶相对高度", "山顶相对高度", "江畔相对高度", "自定义相对高度", "自定义主花距离", "地面发射效果", "近景燃放密度", "发射烟雾", "发射光照", "前景遮挡", "手动水平校准", "全城密集度", "城市远景", "燃放类型", "地面花型", "地面距离", "地面规模", "地面编排","点火动画","视频保留片头","烟花声音","拖尾粗细","拖尾密度","升空尾迹长度","升空尾迹粗细","升空尾迹密度","升空轨迹比例","巨型单发","巨型规格","巨型燃放方式","巨型配色","巨型拖尾","巨型观看距离","巨型发射间隔","","","巨型多选方式","爆开火星密度","自定义作品距离","","","画面风格","电影化配色","升空尾迹颜色"
  };
  static String[][] choices = {
    Flowers.names,
    {"单发", "三联", "盛典"},
    {"200 米", "300 米", "450 米"},
    {"缤纷", "香槟金", "冰蓝", "绯红", "青绿"},
    {"舒缓", "标准", "密集"},
    {"短", "标准", "悠长", "加长 · 1.95×", "特长 · 2.65×"},
    {"关闭", "轻声", "标准"},
    {"无风", "向左", "向右"},
    {"完整画面", "铺满屏幕"},
    {"自动", "顺时针 90°", "旋转 180°", "逆时针 90°"},
    {"关闭", "左右翻转"},
    {"5 号 · 150 米", "8 号 · 250 米", "10 号 · 280 米", "20 号 · 450 米"},
    {"纤细 · 0.90×", "原版 · 1.00×", "自然 · 1.35×", "丰厚 · 1.60×", "浓烈 · 1.85×"},
    {"正前方", "90° 扇形", "180° 半环", "360° 环绕", "360° 环绕＋头顶"},
    {"随距离自动", "60° 高空", "75° 近顶", "90° 正上方"},
    {"关闭 · 仅主花编排", "方圆 300 米", "方圆 500 米", "方圆 800 米", "方圆 1200 米", "方圆 1600 米"}, {}, {}, {"关闭", "自然", "浓郁"}, {"关闭（仅烟花声）", "开启（录像混入环境声）"}, {}, Density.names, {"跟随手机", "手指拖动"}, Quality.names, AudioTiming.names, Observation.names, Observation.heights(0), Observation.heights(1), Observation.heights(2), Observation.heights(3), Observation.heights(4), Observation.ranges(), GroundEffects.switching, GroundEffects.densityNames, GroundEffects.switching, GroundEffects.switching, HorizonMask.names, HorizonMask.offsets, Density.factors(), {"限于燃放半径","延伸到远处"}, GroundShow.modes, {}, GroundShow.ranges, GroundShow.sizes, GroundShow.patterns, {"直接燃放","跟随引信和首发烟花"}, {"不保留","保留"}, {"原有音效","真实声音 · 现场录音"}, {"纤细 · 0.8×","原版 · 1.0×","明显 · 1.5×","粗亮 · 2.0×","浓烈 · 2.6×"}, {"稀疏","较少","标准","密集","极密"}, {"短","标准","悠长","加长","特长"}, {"纤细","标准","明显","粗亮","浓烈"}, {"稀疏","较少","标准","密集","极密"}, {"0%","25%","50%","75%","100%"}, GiantShow.names, GiantShow.sizes, GiantShow.modes, GiantShow.colors, GiantShow.tails, {}, {}, {}, {}, GiantShow.layouts, GiantShow.densities, {"自动","自定义范围"}, {}, {}, CinematicStyle.names,CinematicStyle.paletteNames(), {"原版","每发随机色","跟随烟花颜色"}
  };
  static int[] def = {0, 1, 1, 0, 1, 1, 2, 0, 0, 0, 0, 2, 2, 4, 0, 4, 0, 0, 0, 0, 0, Density.DEFAULT, ViewControl.PHONE, Quality.STANDARD, AudioTiming.SYNC, Observation.GROUND,0,1,2,0,1,2,1,1,1,1,HorizonMask.AUTO,3,Density.DEFAULT_FACTOR,1,0,-1,1,1,0,0,0,0,1,2,1,1,2,4,0,1,0,0,1,0,8,0,0,1,2,0,ArtDistance.DEFAULT_MIN,ArtDistance.DEFAULT_MAX,0,0,Show.ASCENT_ORIGINAL};

  static int[] load(Context c) {
    int[] a = def.clone();
    for (int i = 0; i < a.length; i++)
      a[i] = c.getSharedPreferences("show", 0).getInt("k" + i, a[i]);
    for (int i=1;i<a.length;i++) {
      if(i==GiantShow.MASK||i==NewYear.MASK||i==ArtDistance.MIN||i==ArtDistance.MAX)continue;
      if(i==GiantShow.GAP||i==GiantShow.RANGE){
        a[i]=Observation.value(a,i,def[i],i==GiantShow.GAP?117:114);continue;
      }
      if(i==16||i==17||i==GroundShow.MASK||i==Presets.PRESET) continue;
      if(a[i]<0||a[i]>=choices[i].length) a[i]=def[i];
    }
    if(a[0]<0||a[0]>=Flowers.names.length+Flowers.group.length&&a[0]!=Flowers.CUSTOM) a[0]=0;
    if(a[Presets.PRESET]<0||a[Presets.PRESET]>Presets.all.length) a[Presets.PRESET]=0;
    if(!c.getSharedPreferences("show",0).contains("k63")&&Integer.bitCount(GiantShow.pool(a))>1)
      a[GiantShow.LAYOUT]=0; // preserve a pre-upgrade rotating selection
    if (a[0] == Flowers.CUSTOM && Flowers.mask(a) == 0 && NewYear.selection(a)==0) a[0] = 0;
    ArtDistance.normalize(a);
    return a;
  }

  static GradientDrawable bg(int color, float r) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(color);
    g.setCornerRadius(r);
    return g;
  }

  int dp(int n) {
    return Math.round(getResources().getDisplayMetrics().density * n);
  }

  TextView row(String s, int size, int color) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setGravity(19);
    t.setPadding(dp(18), dp(16), dp(18), dp(16));
    return t;
  }

  static String[] items(int j, int[] a) {
    if (j == 1 && a[15] > 0) return new String[] {"疏朗", "热闹", "盛典"};
    if(j==14){
      String[] labels=choices[j].clone();
      int[] candidate=a.clone();
      for(int i=1;i<labels.length;i++){
        candidate[14]=i;
        if(Show.adjusted(candidate)) labels[i]+="（实际 "+Math.round(Math.toDegrees(Show.elevation(candidate)))+"°）";
      }
      return labels;
    }
    return choices[j];
  }

  void saveAll(int[] a) {
    SharedPreferences.Editor e=getSharedPreferences("show",0).edit();
    for(int i=0;i<a.length;i++) e.putInt("k"+i,a[i]);
    e.apply();
  }

  View dialogHeading(String title, String description) {
    LinearLayout header = new LinearLayout(this);
    header.setOrientation(1);
    header.setPadding(dp(24), dp(22), dp(24), dp(10));
    TextView heading = row(title, 20, 0xff202124);
    heading.setPadding(0, 0, 0, dp(7));
    heading.setTypeface(null, Typeface.BOLD);
    // Use theme colors so this header works in both native light and dark dialogs.
    android.content.res.TypedArray colors =
        obtainStyledAttributes(new int[] {android.R.attr.textColorPrimary, android.R.attr.textColorSecondary});
    heading.setTextColor(colors.getColorStateList(0));
    TextView help = row(description, 14, 0xff5f6368);
    help.setTextColor(colors.getColorStateList(1));
    colors.recycle();
    help.setPadding(0, 0, 0, 0);
    help.setLineSpacing(dp(2), 1f);
    header.addView(heading);
    header.addView(help);
    return header;
  }

  void showPicker(int[] a,Runnable refresh) {
    String[] names=new String[Presets.all.length+1];
    names[0]="自定义 · 保留当前配置";
    for(int i=0;i<Presets.all.length;i++) names[i+1]=Presets.all[i].name+"\n"+Presets.all[i].desc;
    new AlertDialog.Builder(this).setCustomTitle(dialogHeading("选择烟花秀", SettingHelp.describe(Presets.PRESET,a)))
      .setSingleChoiceItems(names,a[Presets.PRESET],(d,k)->{
        Presets.apply(a,k); saveAll(a); refresh.run(); d.dismiss();
      }).setNegativeButton("取消",null).show();
  }

  FlowerPreview activePreview;
  void artDistance(int[] a,Runnable refresh){
    ArtPanel p=new ArtPanel(this,labels[ArtDistance.MODE],"取消");
    p.note(SettingHelp.describe(ArtDistance.MODE,a));
    int[] draft=a.clone();ArtDistance.normalize(draft);
    TextView automatic=p.action("自动",false,()->{}),custom=p.action("自定义范围",false,()->{});
    p.pair(automatic,custom);
    TextView low=p.label("",16,ArtPanel.GOLD),high=p.label("",16,ArtPanel.GOLD);
    SeekBar from=new SeekBar(this),to=new SeekBar(this);
    for(SeekBar bar:new SeekBar[]{from,to}){bar.setMax((ArtDistance.HIGH-ArtDistance.LOW)/ArtDistance.STEP);bar.setMinimumHeight(dp(48));}
    p.add(low);p.add(from);p.add(high);p.add(to);
    from.setProgress((draft[ArtDistance.MIN]-ArtDistance.LOW)/ArtDistance.STEP);
    to.setProgress((draft[ArtDistance.MAX]-ArtDistance.LOW)/ArtDistance.STEP);
    Runnable paint=()->{
      boolean on=ArtDistance.enabled(draft);
      ArtPanel.style(this,automatic,!on);ArtPanel.style(this,custom,on);
      from.setEnabled(on);to.setEnabled(on);
      low.setText("最近距离 · "+draft[ArtDistance.MIN]+" 米");
      high.setText("最远距离 · "+draft[ArtDistance.MAX]+" 米");
      from.setContentDescription(low.getText());to.setContentDescription(high.getText());
    };
    automatic.setOnClickListener(v->{draft[ArtDistance.MODE]=0;paint.run();});
    custom.setOnClickListener(v->{draft[ArtDistance.MODE]=1;paint.run();});
    SeekBar.OnSeekBarChangeListener listener=new SeekBar.OnSeekBarChangeListener(){
      public void onProgressChanged(SeekBar b,int progress,boolean user){
        if(!user)return;
        if(b==from&&progress>to.getProgress())to.setProgress(progress);
        if(b==to&&progress<from.getProgress())from.setProgress(progress);
        draft[ArtDistance.MIN]=ArtDistance.LOW+from.getProgress()*ArtDistance.STEP;
        draft[ArtDistance.MAX]=ArtDistance.LOW+to.getProgress()*ArtDistance.STEP;paint.run();
      }
      public void onStartTrackingTouch(SeekBar b){}
      public void onStopTrackingTouch(SeekBar b){}
    };
    from.setOnSeekBarChangeListener(listener);to.setOnSeekBarChangeListener(listener);
    p.add(p.action("确定",true,()->{
      for(int k=ArtDistance.MODE;k<ArtDistance.SIZE;k++)a[k]=draft[k];
      saveAll(a);refresh.run();p.dismiss();
    }));paint.run();p.show();
  }
  void giantSlider(int[] a,int key,Runnable refresh){
    boolean gap=key==GiantShow.GAP;
    ArtPanel p=new ArtPanel(this,labels[key],"取消");
    p.note(SettingHelp.describe(key,a));
    TextView label=p.label("",20,0xffffcd8a);p.add(label);
    SeekBar bar=new SeekBar(this);bar.setMax(gap?116:114-GiantShow.minStep(a));
    bar.setMinimumHeight(dp(48));p.add(bar);
    int[] draft=a.clone();
    Runnable paint=()->{
      int step=bar.getProgress();
      draft[key]=gap||step==0?step:step+GiantShow.minStep(a)-1;
      label.setText(gap?GiantShow.gap(draft)+" 秒":GiantShow.distanceLabel(draft));
    };
    bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
      public void onProgressChanged(SeekBar b,int v,boolean user){paint.run();}
      public void onStartTrackingTouch(SeekBar b){}
      public void onStopTrackingTouch(SeekBar b){}
    });
    bar.setProgress(gap?a[key]:a[key]==0?0:Math.max(1,a[key]-GiantShow.minStep(a)+1));
    paint.run();
    p.pair(p.action(gap?"默认 12 秒":"自动构图",false,()->bar.setProgress(gap?8:0)),
        p.action("确定",true,()->{a[key]=draft[key];saveAll(a);refresh.run();p.dismiss();}));
    p.show();
  }
  void giantMix(int[] a,Runnable refresh,Dialog source){
    ArtPanel p=new ArtPanel(this,"多种巨型混合","取消");
    int[] bits={GiantShow.pool(a)};
    int[] layout={a[GiantShow.LAYOUT]},mixed={GiantShow.mode(a)==0||GiantShow.mode(a)==4?0:1};
    TextView[] buttons=new TextView[4];
    for(int i=0;i<4;i++){
      final int k=i;
      buttons[i]=p.action(new String[]{"随机轮放","同时齐放","仅放巨型","加入普通编排"}[i],false,()->{
        if(k<2)layout[0]=k;else mixed[0]=k-2;
        for(int j=0;j<4;j++)ArtPanel.style(this,buttons[j],j==layout[0]||j==mixed[0]+2);
      });
      ArtPanel.style(this,buttons[i],i==layout[0]||i==mixed[0]+2);
    }
    p.pair(buttons[1],buttons[0]);p.pair(buttons[2],buttons[3]);
    p.note("点选花型，长按预览。应用后可调整间隔和爆开火星密度。");
    TextView apply=p.action("",true,()->{
      if(bits[0]==0)return;
      a[GiantShow.MASK]=bits[0];a[GiantShow.KEY]=Integer.numberOfTrailingZeros(bits[0])+1;
      a[GiantShow.LAYOUT]=layout[0];
      int old=GiantShow.mode(a);
      boolean many=Integer.bitCount(bits[0])>1;
      if(mixed[0]==1)a[GiantShow.MODE]=old>=2&&old!=4?old:many||old==4?5:1;
      else a[GiantShow.MODE]=many||old>=2?4:0;
      saveAll(a);refresh.run();p.dismiss();source.dismiss();
    });
    p.add(apply);
    TextView[] cards=new TextView[GiantShow.names.length];
    Runnable paint=()->{
      apply.setText("应用所选 · "+Integer.bitCount(bits[0])+" 种");
      apply.setEnabled(bits[0]!=0);apply.setAlpha(bits[0]!=0?1f:.45f);
      for(int i=1;i<cards.length;i++)ArtPanel.style(this,cards[i],(bits[0]&(1<<(i-1)))!=0);
    };
    p.pair(p.action("全选",false,()->{bits[0]=0x3fffffff;paint.run();}),
        p.action("清空",false,()->{bits[0]=0;paint.run();}));
    for(int i=1;i<cards.length;i++){
      final int id=i;
      cards[i]=p.action(GiantShow.names[i],false,()->{bits[0]^=1<<(id-1);paint.run();});
      cards[i].setOnLongClickListener(v->{previewFlower(GiantShow.PREVIEW_BASE+id,a);return true;});
      if(i%2==0)p.pair(cards[i-1],cards[i]);
    }
    paint.run();p.show();
  }
  void giantPicker(int[] a,Runnable refresh){
    Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
    LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xff0d101c);root.setPadding(dp(12),dp(12),dp(12),dp(14));
    TextView title=row("巨型单发",20,-1);root.addView(title);
    TextView tip=row("轻点单选，长按预览。多选可同时齐放，也可加入普通编排。",14,0xffc5cde2);root.addView(tip);
    TextView multi=row("多种巨型混合  ›",16,0xffffce92);
    multi.setGravity(Gravity.CENTER);multi.setPadding(dp(8),dp(10),dp(8),dp(10));
    multi.setOnClickListener(v->giantMix(a,refresh,dialog));root.addView(multi);
    ScrollView scroll=new ScrollView(this);LinearLayout list=new LinearLayout(this);list.setOrientation(1);scroll.addView(list);
    root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    for(int i=0;i<GiantShow.names.length;i++){
      if(i==1||i==6||i==10||i==14||i==19||i==24||i==30)
        list.addView(row(i==1?"经典大轮":i==6?"多重花芯":i==10?"千轮与花帘":i==14?"光环与星雨":i==19?"锦冠与二段花":i==24?"创意星轨":"幻想大轮",14,0xffffcb88));
      final int id=i;boolean chosen=id==0?!GiantShow.active(a):(GiantShow.pool(a)&(1<<(id-1)))!=0;
      TextView card=row((chosen?"✓  ":"")+GiantShow.names[id]+"\n"+GiantShow.notes[id],16,chosen?0xffffce92:0xffe6ebfc);
      card.setBackground(bg(chosen?0xff43352b:0xff202c45,dp(14)));
      LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(7);list.addView(card,lp);
      card.setContentDescription(GiantShow.names[id]+(chosen?"，已选":"，未选"));
      card.setOnClickListener(v->{a[GiantShow.KEY]=id;a[GiantShow.MASK]=0;saveAll(a);refresh.run();dialog.dismiss();});
      if(id!=0)card.setOnLongClickListener(v->{previewFlower(GiantShow.PREVIEW_BASE+id,a);return true;});
    }
    TextView close=row("返回",15,0xffffce92);close.setGravity(Gravity.CENTER);close.setOnClickListener(v->dialog.dismiss());root.addView(close);
    dialog.setContentView(root);dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,-1);
  }
  void groundPicker(int[] a,Runnable refresh){
    Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
    LinearLayout root=new LinearLayout(this);root.setOrientation(1);
    root.setBackgroundColor(0xff0d101c);root.setPadding(dp(12),dp(12),dp(12),dp(14));
    TextView title=row("地面花型",20,-1);title.setPadding(dp(10),dp(10),0,dp(8));root.addView(title);
    TextView tip=row("点选花型，长按预览和试听",14,0xffc5cde2);
    tip.setPadding(dp(10),0,0,dp(8));root.addView(tip);
    ScrollView scroll=new ScrollView(this);
    LinearLayout list=new LinearLayout(this);list.setOrientation(1);scroll.addView(list);
    root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    int[] bits={GroundShow.mask(a)};
    TextView[] cells=new TextView[GroundShow.names.length];
    LinearLayout buttons=new LinearLayout(this);
    TextView back=row("取消",15,-1),all=row("全选",15,-1),clear=row("清空",15,-1),apply=row("应用",15,0xff141a28);
    for(TextView b:new TextView[]{back,all,clear,apply}){
      b.setGravity(Gravity.CENTER);b.setPadding(0,dp(14),0,dp(14));buttons.addView(b,new LinearLayout.LayoutParams(0,-2,1));
    }
    root.addView(buttons);
    Runnable paint=()->{
      title.setText("地面花型 · 已选 "+Integer.bitCount(bits[0])+" 种");
      apply.setEnabled(bits[0]!=0);apply.setBackground(bg(bits[0]==0?0xff697082:0xffffcb88,dp(16)));
      for(int i=0;i<cells.length;i++){
        boolean on=(bits[0]&(1<<i))!=0;
        cells[i].setText((on?"✓  ":"")+GroundShow.names[i]);cells[i].setSelected(on);
        cells[i].setTextColor(on?0xffffce92:0xffe6ebfc);
        cells[i].setBackground(bg(on?0xff43352b:0xff202c45,dp(14)));
      }
    };
    for(int group=0;group<GroundShow.groups.length;group++){
      final int shift=group*4;
      TextView heading=row(GroundShow.groups[group]+"　·　整组选择",14,0xffa7bbdf);
      heading.setOnClickListener(v->{int m=15<<shift;bits[0]=(bits[0]&m)==m?bits[0]&~m:bits[0]|m;paint.run();});
      list.addView(heading);
      for(int k=0;k<4;k+=2){
        LinearLayout pair=new LinearLayout(this);list.addView(pair);
        for(int col=0;col<2;col++){
          final int id=shift+k+col;
          TextView b=cells[id]=row("",15,-1);b.setGravity(Gravity.CENTER);b.setPadding(dp(4),dp(14),dp(4),dp(14));
          LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),dp(3),dp(3),dp(3));pair.addView(b,lp);
          b.setOnClickListener(v->{bits[0]^=1<<id;paint.run();});
          b.setOnLongClickListener(v->{previewFlower(-id-1,a);return true;});
        }
      }
    }
    back.setOnClickListener(v->dialog.dismiss());
    clear.setOnClickListener(v->{bits[0]=0;paint.run();});
    all.setOnClickListener(v->{bits[0]=-1;paint.run();});
    apply.setOnClickListener(v->{if(bits[0]!=0){a[GroundShow.MASK]=bits[0];saveAll(a);refresh.run();dialog.dismiss();}});
    paint.run();dialog.setContentView(root);dialog.show();
    if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,-1);
  }
  Dialog flowerDialog;
  void stopAudition(){if(activePreview!=null)activePreview.stopAudio();}
  ArtEditor editor;
  @Override protected void onActivityResult(int request,int result,Intent data){
    super.onActivityResult(request,result,data);
    if(request==ArtEditor.PICK&&result==RESULT_OK&&data!=null&&data.getData()!=null)
      editor.image(data.getData());
  }
  static String flowerName(int id){return id>48?NewYear.names[id-49]:Flowers.names[id];}
  void previewFlower(int id,int[] a){previewFlower(id,a,null,null);}
  void previewFlower(int id,int[] a,SparkArt art,Runnable apply){
    if(flowerDialog!=null)flowerDialog.dismiss();
    Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
    flowerDialog=dialog;
    int wd=getResources().getConfiguration().screenWidthDp, hd=getResources().getConfiguration().screenHeightDp;
    boolean split=ScreenLayout.splitPreview(wd,hd),compact=hd<460;
    LinearLayout root=new LinearLayout(this);
    root.setOrientation(split?0:1);
    root.setPadding(dp(12),dp(compact?8:22),dp(12),dp(compact?8:18));
    root.setBackgroundColor(0xff090e1b);
    LinearLayout controls=split?new LinearLayout(this):root;
    if(split){controls.setOrientation(1);controls.setPadding(dp(12),0,0,0);}
    TextView title=row((art!=null?(art.color?"图片烟花"+(art.sizeFactor()>1.005f?"　+"+Math.round((art.sizeFactor()-1)*100)+"%":""):"文字烟花"):NewYear.previewID(id)?NewYear.names[id-NewYear.BASE]:GiantShow.previewID(id)?GiantShow.names[id-GiantShow.PREVIEW_BASE]:id<0?GroundShow.names[-id-1]:Flowers.names[id])+" · 动态预览",compact?18:22,-1);
    if(compact)title.setPadding(dp(8),dp(7),dp(8),dp(7));
    controls.addView(title);
    FlowerPreview preview=new FlowerPreview(this,a,id,art);
    activePreview=preview;
    if(split){
      root.addView(preview,new LinearLayout.LayoutParams(0,-1,11));
      root.addView(controls,new LinearLayout.LayoutParams(0,-1,9));
    }else root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
    TextView badge=row(art!=null?(art.color?"自定义图案":"自定义文字"):NewYear.previewID(id)?Flowers.group[NewYear.category[id-NewYear.BASE]]:GiantShow.previewID(id)?"巨型单发 · 虚拟实景":id<0?GroundShow.groups[(-id-1)/4]:FlowerInfo.stylized(id)?"创意花型":"实景花型模拟",13,0xffffcb88);
    if(compact)badge.setPadding(dp(8),dp(5),dp(8),dp(5));
    controls.addView(badge);
    ScrollView details=new ScrollView(this);
    details.setFillViewport(true);
    TextView desc=row(art!=null?"作品将与普通烟花混合，在不同方位和远近自然绽放。缤纷配色下，文字随机颜色、图片保留原色。管理作品时可以分别设置 3–10 秒显示时长，也可选一份主文字和一份主图案，正常升空爆开后在原位置持续闪烁。":NewYear.previewID(id)?(id-NewYear.BASE>=NewYear.RAINBOW_FIRST?"来自「七彩天幕 · 彩虹瀑布」。可独立选用或混合播放。":"来自「三羊开泰」。可单独选用，也可以与其他花型一起播放。"):GiantShow.previewID(id)?GiantShow.notes[id-GiantShow.PREVIEW_BASE]+"\n\n预览只演示一发，可重播。正式点火按「巨型燃放方式」独放或混放。":id<0?GroundShow.notes[-id-1]+"\n\n轻点试听音效，跟着画面听一遍。":FlowerInfo.describe(id)+"\n\n声音："+(Mix.field(a)?"现场原声，同类燃放动作共用录音":FlowerAudio.get(id).description)+"。\n预览默认没有声音，想听可以点试听。试听会跟着当前画面演示；选了真实声速时，远处烟花会晚一些响。预览不会改变你的选择。",15,0xffe0e5f1);
    if(compact)desc.setPadding(dp(8),dp(5),dp(8),dp(5));
    details.addView(desc);
    controls.addView(details,split?new LinearLayout.LayoutParams(-1,0,1):
      new LinearLayout.LayoutParams(-1,dp(compact?Math.max(72,hd/4):148)));
    LinearLayout actions=new LinearLayout(this);
    TextView replay=row("重播",15,0xffffcb88), listen=row("试听音效",15,0xffffcb88), close=row("返回选择",15,0xff141a28);
    replay.setPadding(dp(8),dp(13),dp(8),dp(13));listen.setPadding(dp(8),dp(13),dp(8),dp(13));close.setPadding(dp(8),dp(13),dp(8),dp(13));
    listen.setGravity(17);listen.setOnClickListener(v->{preview.listen();});
    close.setGravity(17);close.setBackground(bg(0xffffcb88,dp(18)));
    replay.setOnClickListener(v->{stopAudition();preview.replay();});
    close.setOnClickListener(v->dialog.dismiss());
    if(apply!=null){
      close.setText("保存并启用");
      close.setOnClickListener(v->{apply.run();dialog.dismiss();});
      TextView cancel=row("取消",15,0xffe0e5f1);cancel.setGravity(17);
      cancel.setPadding(0,dp(13),0,dp(13));cancel.setOnClickListener(v->dialog.dismiss());
      actions.addView(cancel,new LinearLayout.LayoutParams(0,-2,.72f));
      listen.setText("试听");close.setTextSize(13);
    }
    actions.addView(replay,new LinearLayout.LayoutParams(0,-2,1));
    actions.addView(listen,new LinearLayout.LayoutParams(0,-2,1));
    actions.addView(close,new LinearLayout.LayoutParams(0,-2,1));controls.addView(actions);
    dialog.setContentView(root);
    dialog.setOnDismissListener(d->{stopAudition();preview.suspend();if(activePreview==preview){activePreview=null;flowerDialog=null;}});
    dialog.show();
    if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,-1);
  }
  UpdateStrip sampleStrip;
  void previewNotification(){
    if(sampleStrip==null){
      sampleStrip=new UpdateStrip(this,()->{
        sampleStrip.dismiss();
        Toast.makeText(this,"仅预览提醒，未下载更新",Toast.LENGTH_SHORT).show();
      },()->sampleStrip.dismiss());
      addContentView(sampleStrip,new FrameLayout.LayoutParams(-2,-2));
    }
    android.graphics.Rect rect=new android.graphics.Rect();
    getWindow().getDecorView().getWindowVisibleDisplayFrame(rect);
    sampleStrip.position(dp(14),dp(16)+rect.top,dp(14),getWindow().getDecorView().getWidth());
    sampleStrip.display("新版提醒 · 预览");
  }
  @Override protected void onPause(){if(sampleStrip!=null)sampleStrip.dismiss();stopAudition();if(activePreview!=null)activePreview.suspend();super.onPause();}
  @Override protected void onResume(){super.onResume();if(activePreview!=null)activePreview.resumePreview();}
  @Override protected void onDestroy(){if(flowerDialog!=null)flowerDialog.dismiss();super.onDestroy();}

  void picker(int[] a, Runnable refresh) {
    Dialog dialog = new Dialog(this, android.R.style.Theme_Material_NoActionBar);
    LinearLayout root = new LinearLayout(this);
    int wd=getResources().getConfiguration().screenWidthDp,hd=getResources().getConfiguration().screenHeightDp;
    boolean compact=hd<450;
    int columns=ScreenLayout.flowerColumns(wd);
    root.setOrientation(1);
    root.setPadding(dp(12), dp(compact?8:24), dp(12), dp(compact?8:16));
    root.setBackgroundColor(0xff090e1b);
    TextView back = row("‹   选择花型", compact?18:22, -1);
    if(compact)back.setPadding(dp(7),dp(5),dp(7),dp(5));
    back.setOnClickListener(v -> dialog.dismiss());
    root.addView(back);
    TextView useHint=row("点击选中或取消，长按看预览和说明\n预览时可以试听。点击应用后，只燃放选中的花型。",14,0xffffce92);
    useHint.setBackground(bg(0xff1b263b,dp(12)));
    useHint.setPadding(dp(10),dp(compact?4:10),dp(10),dp(compact?4:10));
    root.addView(useHint);
    long[] draft = {Flowers.mask(a)|((long)NewYear.selection(a)<<48)};
    if (a[0] > 0 && a[0] < Flowers.names.length) draft[0] = Flowers.bit(a[0]);
    LinearLayout bar = new LinearLayout(this);
    TextView all = row("全选", 15, 0xffffcb88),
        clear = row("清空", 15, 0xffffcb88),
        apply = row("", 15, 0xff101729);
    apply.setGravity(Gravity.CENTER);
    if(compact){
      all.setPadding(dp(12),dp(6),dp(12),dp(6));
      clear.setPadding(dp(12),dp(6),dp(12),dp(6));
      apply.setPadding(dp(12),dp(6),dp(12),dp(6));
    }
    bar.addView(all);
    bar.addView(clear);
    bar.addView(apply, new LinearLayout.LayoutParams(0, -2, 1));
    root.addView(bar);
    TextView summary = row("", 13, 0xffc5cde8);
    if(compact)summary.setPadding(dp(8),dp(3),dp(8),dp(3));
    summary.setSingleLine(true);
    summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
    root.addView(summary);
    java.util.ArrayList<Runnable> paints = new java.util.ArrayList<>();
    Runnable paint =
        () -> {
          int count = Long.bitCount(draft[0]);
          apply.setEnabled(count > 0);
          apply.setText("应用自选 · " + count);
          apply.setBackground(bg(count == 0 ? 0xff697082 : 0xffffcb88, dp(18)));
          StringBuilder selected = new StringBuilder();
          for (int id = 1; id <= 48+NewYear.names.length; id++)
            if ((draft[0] & Flowers.bit(id)) != 0) {
              if (selected.length() > 0) selected.append("、");
              selected.append(flowerName(id));
            }
          summary.setText(count == 0 ? "短按选择，长按动态预览。" : selected.toString());
          for (Runnable repaint : paints) repaint.run();
        };
    all.setOnClickListener(
        v -> {
          draft[0] = (1L << (48+NewYear.names.length)) - 1;
          paint.run();
        });
    clear.setOnClickListener(
        v -> {
          draft[0] = 0;
          paint.run();
        });
    apply.setOnClickListener(
        v -> {
          if (draft[0] == 0) return;
          NewYear.save(a,draft[0]);saveAll(a);
          refresh.run();
          dialog.dismiss();
        });
    ScrollView scroll = new ScrollView(this);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout list = new LinearLayout(this);
    list.setOrientation(1);
    scroll.addView(list);
    View.OnClickListener choose =
        v -> {
          a[0] = (int) v.getTag();a[NewYear.MASK]=0;
          a[Presets.PRESET]=0; saveAll(a);
          refresh.run();
          dialog.dismiss();
        };
    TextView random = row("全部随机混合" + (a[0] == 0 ? "   ✓" : ""), 16, 0xffffcb88);
    random.setBackground(bg(0xff222c40, dp(15)));
    random.setTag(0);
    random.setOnClickListener(choose);
    list.addView(random);
    Bitmap extra=null;
    try(java.io.InputStream stream=getAssets().open("festival.jpg")){
      BitmapFactory.Options spec=new BitmapFactory.Options();spec.inSampleSize=2;
      extra=BitmapFactory.decodeStream(stream,null,spec);
    }catch(java.io.IOException ignored){}
    Bitmap rainbow=null;
    try(java.io.InputStream stream=getAssets().open("rainbow.jpg")){
      BitmapFactory.Options spec=new BitmapFactory.Options();spec.inSampleSize=2;
      rainbow=BitmapFactory.decodeStream(stream,null,spec);
    }catch(java.io.IOException ignored){}
    Bitmap atlas = null;
    try (java.io.InputStream stream = getAssets().open("flowers.jpg")) {
      BitmapFactory.Options spec = new BitmapFactory.Options();
      spec.inSampleSize = 2;
      atlas = BitmapFactory.decodeStream(stream, null, spec);
    } catch (java.io.IOException ignored) {
    }
    for (int g = 0; g < Flowers.ids.length; g++) {
      int shuffle = Flowers.names.length + g;
      LinearLayout header = new LinearLayout(this);
      header.setGravity(Gravity.CENTER_VERTICAL);
      TextView groupName=row(Flowers.group[g],wd<350?15:17,-1);
      if(wd<350)groupName.setPadding(dp(5),dp(8),dp(5),dp(8));
      header.addView(groupName, new LinearLayout.LayoutParams(0, -2, 1));
      int[] members = NewYear.members(g);
      TextView batch = row("整组", 13, 0xffa9ddff);
      batch.setPadding(dp(7), dp(14), dp(7), dp(14));
      long bits = 0;
      for (int id : members) bits |= Flowers.bit(id);
      final long groupMask = bits;
      batch.setOnClickListener(
          v -> {
            if ((draft[0] & groupMask) == groupMask) draft[0] &= ~groupMask;
            else draft[0] |= groupMask;
            paint.run();
          });
      paints.add(() -> batch.setText((draft[0] & groupMask) == groupMask ? "移除本组" : "选整组"));
      header.addView(batch);
      TextView mix = row(a[0] == shuffle ? "已选本组 ✓" : "本组随机", 14, 0xffffcb88);
      if(wd<350)mix.setPadding(dp(5),dp(8),dp(5),dp(8));
      mix.setTag(shuffle);
      mix.setOnClickListener(choose);
      header.addView(mix);
      list.addView(header);
      for (int r = 0; r < (members.length+columns-1)/columns; r++) {
        LinearLayout line = new LinearLayout(this);
        list.addView(line);
        for (int k = 0; k < columns; k++) {
          int ix = columns * r + k;
          if(ix>=members.length)break;
          int id = members[ix];
          LinearLayout tile = new LinearLayout(this);
          tile.setOrientation(1);
          tile.setGravity(Gravity.CENTER);
          tile.setTag(id);
          tile.setContentDescription(flowerName(id)+"，长按预览");
          tile.setOnLongClickListener(v->{previewFlower(id>48?NewYear.BASE+id-49:id,a);return true;});
          tile.setOnClickListener(
              v -> {
                draft[0] ^= Flowers.bit(id);
                paint.run();
              });
          tile.setPadding(dp(3), dp(3), dp(3), dp(6));
          boolean current = a[0] == id;
          tile.setBackground(bg(current ? 0xffffcb88 : 0xff141c2c, dp(10)));
          LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
          params.setMargins(dp(2), dp(3), dp(2), dp(3));
          line.addView(tile, params);
          Bitmap sheet=id>=49+NewYear.RAINBOW_FIRST?rainbow:id>48?extra:atlas;
          if (sheet != null) {
            ImageView image = new ImageView(this);
            boolean newRainbow=id>=49+NewYear.RAINBOW_FIRST;
            int size=sheet.getWidth()/(newRainbow?5:id>48?3:8);
            int col=newRainbow?id-49-NewYear.RAINBOW_FIRST:id>48?(id-49)%3:ix;
            int row=newRainbow?0:id>48?(id-49)/3:g;
            if((col+1)*size<=sheet.getWidth()&&(row+1)*size<=sheet.getHeight())
              image.setImageBitmap(Bitmap.createBitmap(sheet,col*size,row*size,size,size));
            image.setAdjustViewBounds(true);
            image.setMaxHeight(dp(116));
            tile.addView(image, -1, -2);
          }
          TextView label = row(flowerName(id), 13, current ? 0xff171729 : 0xfff1f4fe);
          label.setPadding(0, dp(6), 0, 0);
          label.setGravity(Gravity.CENTER);
          tile.addView(label);
          paints.add(
              () -> {
                boolean picked = (draft[0] & Flowers.bit(id)) != 0;
                tile.setSelected(picked);
                tile.setBackground(bg(picked ? 0xffffcb88 : 0xff141c2c, dp(10)));
                label.setTextColor(picked ? 0xff171729 : 0xfff1f4fe);
                label.setText((picked ? "✓ " : "") + flowerName(id));
              });
          if(ix==members.length-1&&members.length%columns!=0)
            for(int pad=members.length%columns;pad<columns;pad++)line.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
          if (current || a[0] == shuffle && ix == 0)
            scroll.post(() -> scroll.scrollTo(0, Math.max(0, line.getTop() - dp(72))));
        }
      }
    }
    paint.run();
    dialog.setContentView(root);
    dialog.show();
  }

  ScrollView settingsScroll;
  LinearLayout settingsHome;
  LinearLayout[] settingsPages;
  TextView settingsHeading, settingsBack;
  int settingsPage=SettingSections.HOME, homeScrollY;
  void openSettingsPage(int page, int y){
    if(settingsPage==SettingSections.HOME&&page!=SettingSections.HOME)homeScrollY=settingsScroll.getScrollY();
    settingsPage=SettingSections.hasPage(page)?page:SettingSections.HOME;
    boolean home=settingsPage==SettingSections.HOME;
    settingsHome.setVisibility(home?View.VISIBLE:View.GONE);
    for(int i=0;i<settingsPages.length;i++)settingsPages[i].setVisibility(i==settingsPage?View.VISIBLE:View.GONE);
    settingsHeading.setText(home?"烟花设置":SettingSections.TITLES[settingsPage]);
    settingsBack.setText(home?"‹  返回":"‹  设置");
    settingsBack.setContentDescription(home?"返回取景画面":"返回设置首页");
    settingsScroll.scrollTo(0,0);
    if(y>0){final int requested=settingsPage;settingsScroll.post(()->{if(settingsPage==requested)settingsScroll.scrollTo(0,y);});}
  }
  @Override public void onBackPressed(){
    if(SettingSections.hasPage(settingsPage))openSettingsPage(SettingSections.HOME,homeScrollY);
    else super.onBackPressed();
  }
  LinearLayout.LayoutParams spaced(int margin){
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
    p.bottomMargin=dp(margin);return p;
  }
  private TextView categoryCard(LinearLayout parent,int page){
    LinearLayout card=new LinearLayout(this);card.setOrientation(1);
    card.setPadding(dp(16),dp(12),dp(16),dp(12));
    card.setBackground(bg(0xff202b42,dp(14)));card.setFocusable(true);
    LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
    TextView title=row(SettingSections.TITLES[page],17,-1);
    title.setTypeface(null,Typeface.BOLD);title.setPadding(0,0,0,0);
    top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
    TextView arrow=row("›",24,0xffa8b6ce);arrow.setPadding(dp(8),0,0,0);top.addView(arrow);
    card.addView(top);
    TextView detail=row(SettingSections.DESCRIPTIONS[page],13,0xffbfcce2);
    detail.setPadding(0,dp(4),0,0);card.addView(detail);
    card.setContentDescription(SettingSections.TITLES[page]+"，"+SettingSections.DESCRIPTIONS[page]);
    title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    detail.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    card.setOnClickListener(v->openSettingsPage(page,0));
    parent.addView(card,spaced(7));
    return detail;
  }
  int[] currentOptions;
  Runnable refreshOptions;
  @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
    super.onRequestPermissionsResult(request,permissions,results);
    if(request==19 && (results.length==0||results[0]!=0)){
      if(currentOptions!=null){currentOptions[Presets.MIC]=0;saveAll(currentOptions);}
      if(refreshOptions!=null)refreshOptions.run();
      Toast.makeText(this,"未授权麦克风，仍可录制烟花音效",Toast.LENGTH_LONG).show();
    }
  }

  private void addOrientation(LinearLayout box) {
    TextView title = row("屏幕方向", 16, 0xffdce3f4);
    title.setPadding(dp(8), 0, 0, dp(8));
    box.addView(title);
    TextView help=row("选择取景和设置页面的屏幕方向。跟随系统时可随手机旋转。",13,0xffbfcce2);
    help.setPadding(dp(8),0,dp(8),dp(8));box.addView(help);
    LinearLayout buttons = new LinearLayout(this);
    buttons.setPadding(0, 0, 0, dp(16));
    box.addView(buttons);
    String[] names = {"跟随系统", "横屏", "竖屏"};
    TextView[] choices = new TextView[names.length];
    Runnable refresh = () -> {
      int selected = Orientation.selected(this);
      for (int i = 0; i < choices.length; i++) {
        TextView chip = choices[i];
        chip.setSelected(i == selected);
        chip.setTextColor(i == selected ? 0xff171c28 : 0xffe4eafa);
        chip.setBackground(bg(i == selected ? 0xffffcb88 : 0xff273450, dp(16)));
      }
    };
    for (int i = 0; i < names.length; i++) {
      final int mode = i;
      TextView chip = choices[i] = row(names[i], 15, -1);
      chip.setGravity(Gravity.CENTER);
      chip.setPadding(dp(3), dp(8), dp(3), dp(8));
      chip.setMinHeight(dp(48));
      LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
      params.setMargins(dp(3), 0, dp(3), 0);
      buttons.addView(chip, params);
      chip.setOnClickListener(v -> {
        getSharedPreferences("show", 0).edit().putInt(Orientation.KEY, mode).apply();
        refresh.run();
        Orientation.apply(this, false);
      });
    }
    refresh.run();
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    Orientation.apply(this, false);
    LinearLayout root=new LinearLayout(this);
    root.setOrientation(1);root.setBackgroundColor(0xff0d101c);
    LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
    header.setPadding(dp(10),dp(8),dp(10),dp(5));
    settingsBack=row("‹  返回",15,0xffffce92);settingsBack.setPadding(dp(5),dp(10),dp(8),dp(10));
    settingsBack.setMinHeight(dp(48));settingsBack.setOnClickListener(v->onBackPressed());
    settingsHeading=row("烟花设置",20,-1);settingsHeading.setTypeface(null,Typeface.BOLD);
    settingsHeading.setGravity(Gravity.CENTER);settingsHeading.setPadding(dp(3),0,dp(3),0);
    TextView done=row("完成",15,0xffffce92);done.setMinHeight(dp(48));done.setPadding(dp(10),dp(10),dp(10),dp(10));
    done.setOnClickListener(v->finish());
    header.addView(settingsBack);header.addView(settingsHeading,new LinearLayout.LayoutParams(0,-2,1));header.addView(done);
    root.addView(header);
    ScrollView scroll = new ScrollView(this); settingsScroll=scroll;
    scroll.setFillViewport(true);
    root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(1);
    int wd=getResources().getConfiguration().screenWidthDp;
    box.setPadding(dp(wd<335?10:16),dp(6),dp(wd<335?10:16),dp(20));
    scroll.addView(box,new ScrollView.LayoutParams(dp(ScreenLayout.settingsWidth(wd)),-2,Gravity.CENTER_HORIZONTAL));
    scroll.addOnLayoutChangeListener((v,l,t,r,bt,ol,ot,or,ob)->{
      int desired=Math.min(r-l,dp(680));
      if(desired>0&&box.getLayoutParams().width!=desired){
        ScrollView.LayoutParams p=(ScrollView.LayoutParams)box.getLayoutParams();p.width=desired;box.setLayoutParams(p);
      }
    });
    root.setOnApplyWindowInsetsListener((v,w)->{
      if(Build.VERSION.SDK_INT>=30){
        android.graphics.Insets safe=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
        root.setPadding(safe.left,safe.top,safe.right,safe.bottom);
      }else root.setPadding(w.getSystemWindowInsetLeft(),w.getSystemWindowInsetTop(),w.getSystemWindowInsetRight(),w.getSystemWindowInsetBottom());
      return w;
    });
    setContentView(root);
    root.requestApplyInsets();
    settingsHome=new LinearLayout(this);settingsHome.setOrientation(1);box.addView(settingsHome);
    settingsPages=new LinearLayout[SettingSections.TITLES.length];
    for(int k=0;k<settingsPages.length;k++){
      LinearLayout page=settingsPages[k]=new LinearLayout(this);page.setOrientation(1);box.addView(page);
      page.setVisibility(View.GONE);
    }
    addOrientation(settingsPages[SettingSections.CAMERA]);
    TextView replayShow=row("重播首次烟花秀",17,0xffffcb88);
    replayShow.setGravity(Gravity.CENTER);
    replayShow.setBackground(bg(0xff273450,dp(16)));
    replayShow.setOnClickListener(v->{
      getSharedPreferences("show",0).edit().putBoolean(Opening.REPLAY,true).apply();
      startActivity(new android.content.Intent(this,Main.class).addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP|android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP));
      finish();
    });
    settingsPages[SettingSections.OPENING].addView(replayShow,spaced(8));
    int[] a = load(this); currentOptions=a;
    Runnable[] rows = new Runnable[a.length];
    LinearLayout quick = new LinearLayout(this);
    quick.setOrientation(1);
    quick.setPadding(dp(18), dp(14), dp(18), dp(14));
    quick.setBackground(bg(0xff273450,dp(16)));
    TextView quickTitle=row("",18,-1);
    quickTitle.setTypeface(null,Typeface.BOLD);
    quickTitle.setPadding(0,0,0,dp(6));
    quick.addView(quickTitle);
    TextView quickHelp=row("最热闹：地空同放，近景密集，500% 全城密度，远景最远 3200 米。标准：恢复日常编排。两种模式都会退出当前烟花秀主题，保留花型、画质、声音、录像和视角；实际密度受画质限制。",14,0xffc5cde2);
    quickHelp.setPadding(0,0,0,dp(10));
    quick.addView(quickHelp);
    LinearLayout quickButtons=new LinearLayout(this);
    quickButtons.setOrientation(0);
    TextView hottest=row("",16,-1), standard=row("",16,-1);
    hottest.setGravity(Gravity.CENTER);
    standard.setGravity(Gravity.CENTER);
    hottest.setPadding(dp(6),dp(14),dp(6),dp(14));
    standard.setPadding(dp(6),dp(14),dp(6),dp(14));
    hottest.setFocusable(true);standard.setFocusable(true);
    LinearLayout.LayoutParams hotParams=new LinearLayout.LayoutParams(0,-2,1);
    hotParams.rightMargin=dp(7);
    quickButtons.addView(hottest,hotParams);
    quickButtons.addView(standard,new LinearLayout.LayoutParams(0,-2,1));
    quick.addView(quickButtons);
    LinearLayout.LayoutParams quickCard = new LinearLayout.LayoutParams(-1,-2);
    quickCard.bottomMargin=dp(8);
    settingsHome.addView(quick,quickCard);
    Runnable refreshQuick=()->{
      int mode=IntensityPreset.state(a);
      quickTitle.setText("一键燃放模式 · "+IntensityPreset.label(mode));
      hottest.setText((mode==IntensityPreset.HOT?"✓  ":"")+"最热闹\n除夕万家齐放");
      standard.setText((mode==IntensityPreset.STANDARD?"✓  ":"")+"标准\n平时的燃放效果");
      hottest.setBackground(bg(mode==IntensityPreset.HOT?0xffffcb88:0xff18253d,dp(13)));
      standard.setBackground(bg(mode==IntensityPreset.STANDARD?0xffffcb88:0xff18253d,dp(13)));
      hottest.setTextColor(mode==IntensityPreset.HOT?0xff151a29:0xffffd1a0);
      standard.setTextColor(mode==IntensityPreset.STANDARD?0xff151a29:0xffe0e5f1);
      hottest.setSelected(mode==IntensityPreset.HOT);
      standard.setSelected(mode==IntensityPreset.STANDARD);
      hottest.setContentDescription("最热闹，地空同放、近景环绕密集、500% 全城密度、1600米主区、3200米城市远景、360°环绕加头顶；实际密度受画质限制"+(mode==IntensityPreset.HOT?"，已选择":""));
      standard.setContentDescription("标准，原有编排、自然近景和密集度、标准节奏、热闹编排、1200米全环"+(mode==IntensityPreset.STANDARD?"，已选择":""));
    };
    TextView[] categoryDetails=new TextView[settingsPages.length];
    for(int k:new int[]{0,SettingSections.GIANT,1,2,3,4,5,6})categoryDetails[k]=categoryCard(settingsHome,k);
    TextView groundEmpty=row("当前只放空中。要调整地面效果，请先更改燃放类型。",14,0xffc5cde2);
    groundEmpty.setBackground(bg(0xff202b42,dp(14)));
    groundEmpty.setOnClickListener(v->openSettingsPage(SettingSections.SHOW,0));
    settingsPages[SettingSections.GROUND].addView(groundEmpty,spaced(8));
    editor=new ArtEditor(this);
    Runnable refresh = () -> {
      editor.refresh();refreshQuick.run();for(Runnable r:rows) if(r!=null) r.run();
      categoryDetails[SettingSections.GIANT].setText(GiantShow.active(a)?GiantShow.label(a)+" · "+GiantShow.sizes[GiantShow.size(a)]+" · "+GiantShow.modeName(a,GiantShow.mode(a)):SettingSections.DESCRIPTIONS[SettingSections.GIANT]);
      categoryDetails[SettingSections.SHOW].setText(GroundShow.modes[GroundShow.mode(a)]+" · "+SettingSections.DESCRIPTIONS[SettingSections.SHOW]);
      categoryDetails[SettingSections.CAMERA].setText(choices[ViewControl.KEY][a[ViewControl.KEY]]+" · "+SettingSections.DESCRIPTIONS[SettingSections.CAMERA]);
      categoryDetails[SettingSections.MEDIA].setText(Quality.names[a[Quality.KEY]]+" · "+SettingSections.DESCRIPTIONS[SettingSections.MEDIA]);
      categoryDetails[SettingSections.ABOUT].setText("v"+Updates.installed(this).versionName+" · 作者、检查更新与日志");
      for(int page=0;page<categoryDetails.length;page++){
        View card=(View)categoryDetails[page].getParent();
        card.setContentDescription(SettingSections.TITLES[page]+"，"+categoryDetails[page].getText());
      }
      groundEmpty.setVisibility(GroundShow.mode(a)==3?View.VISIBLE:View.GONE);
    };
    refreshOptions=refresh;
    hottest.setOnClickListener(v->{IntensityPreset.apply(a,IntensityPreset.HOT);saveAll(a);refresh.run();});
    standard.setOnClickListener(v->{IntensityPreset.apply(a,IntensityPreset.STANDARD);saveAll(a);refresh.run();});
    refreshQuick.run();
    LinearLayout author = new LinearLayout(this);
    author.setGravity(Gravity.CENTER_VERTICAL);
    author.setPadding(dp(16), dp(13), dp(16), dp(13));
    author.setBackground(bg(0xff1c253a, dp(18)));
    ImageView avatar = new ImageView(this);
    avatar.setBackground(bg(0xff354466, dp(28)));
    avatar.setClipToOutline(true);
    avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
    try (java.io.InputStream photo = getAssets().open("author.jpg")) {
      avatar.setImageBitmap(BitmapFactory.decodeStream(photo));
    } catch (java.io.IOException ignored) {
    }
    author.addView(avatar, dp(56), dp(56));
    LinearLayout identity = new LinearLayout(this);
    identity.setOrientation(1);
    TextView name = row("作者  " + Updates.AUTHOR, 16, 0xffffce92);
    name.setPadding(dp(13), 0, 0, dp(3));
    TextView user = row("@" + Updates.ACCOUNT, 14, 0xffbfcce7);
    user.setPadding(dp(13), 0, 0, 0);
    identity.addView(name);
    identity.addView(user);
    author.addView(identity, new LinearLayout.LayoutParams(0, -2, 1));
    TextView arrow = row("›", 26, 0xffbfcce7);
    arrow.setPadding(dp(4), 0, 0, 0);
    author.addView(arrow);
    author.setContentDescription("作者 " + Updates.AUTHOR + "，打开 GitHub 主页");
    author.setOnClickListener(v -> Updates.open(this, "https://github.com/" + Updates.ACCOUNT));
    LinearLayout.LayoutParams card = new LinearLayout.LayoutParams(-1, -2);
    card.bottomMargin = dp(8);
    settingsPages[SettingSections.ABOUT].addView(author, card);
    LinearLayout autoCard=new LinearLayout(this);
    autoCard.setOrientation(LinearLayout.VERTICAL);
    autoCard.setPadding(dp(18),dp(4),dp(18),dp(14));
    autoCard.setBackground(bg(0xff202b42,dp(16)));
    Switch automatic=new Switch(this);
    automatic.setText("启动时自动检查更新");
    automatic.setTextSize(16);automatic.setTextColor(-1);
    automatic.setMinHeight(dp(48));automatic.setSwitchPadding(dp(10));
    automatic.setChecked(Updates.autoEnabled(this));
    automatic.setOnCheckedChangeListener((button,on)->
        getSharedPreferences("updates",0).edit().putBoolean(LaunchNotice.KEY,on).apply());
    autoCard.addView(automatic,new LinearLayout.LayoutParams(-1,-2));
    TextView explanation=row("发现新版时在屏幕顶部提醒 5 秒。不点更新不会下载，关闭后仍可手动检查。",14,0xffc5cde2);
    explanation.setPadding(0,0,0,0);autoCard.addView(explanation);
    Switch beta=new Switch(this);
    beta.setText("接收测试版更新");beta.setTextSize(16);beta.setTextColor(-1);
    beta.setMinHeight(dp(48));beta.setSwitchPadding(dp(10));
    beta.setChecked(Updates.betaEnabled(this));
    beta.setOnCheckedChangeListener((button,on)->
        getSharedPreferences("updates",0).edit().putBoolean(Updates.BETA_KEY,on).apply());
    autoCard.addView(beta,new LinearLayout.LayoutParams(-1,-2));
    TextView betaHelp=row("关闭只检查正式版，开启只检查测试版。同代或更高版本可覆盖安装切换；低版本不会强制降级。测试版可能不稳定。",14,0xffc5cde2);
    betaHelp.setPadding(0,0,0,0);autoCard.addView(betaHelp);
    if("cn.sky.bloom.review".equals(getPackageName())){
      TextView sample=row("验收版仅可预览提醒 · 点击演示",14,0xffffcb88);
      sample.setPadding(0,dp(8),0,0);sample.setMinHeight(dp(48));
      sample.setOnClickListener(v->previewNotification());
      autoCard.addView(sample);
    }
    settingsPages[SettingSections.ABOUT].addView(autoCard,spaced(8));
    LinearLayout check = new LinearLayout(this);
    check.setOrientation(1);
    check.setPadding(dp(18), dp(14), dp(18), dp(14));
    check.setBackground(bg(0xff273450, dp(16)));
    TextView checkTitle = row("检查更新　 当前 v" + Updates.installed(this).versionName + "  ›", 16, -1);
    checkTitle.setPadding(0, 0, 0, dp(5));
    TextView checkHelp = row("从 GitHub 检查新版本，连不上会自动换备用线路。安装前会验证安装包，不会上传照片或视频。", 14, 0xffc5cde2);
    checkHelp.setPadding(0, 0, 0, 0);
    check.addView(checkTitle);
    check.addView(checkHelp);
    check.setContentDescription(checkTitle.getText() + "。" + checkHelp.getText());
    checkTitle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    checkHelp.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    check.setFocusable(true);
    check.setOnClickListener(v -> Updates.check(this, true));
    settingsPages[SettingSections.ABOUT].addView(check,spaced(7));
    LinearLayout logs=new LinearLayout(this);logs.setOrientation(1);logs.setBackground(bg(0xff202b42,dp(16)));
    TextView latestLog=row("本次更新日志",16,-1),pastLog=row("历史版本更新日志",16,-1);
    latestLog.setMinHeight(dp(48));pastLog.setMinHeight(dp(48));latestLog.setFocusable(true);pastLog.setFocusable(true);
    latestLog.setOnClickListener(v->HistoryDialog.open(this,false));pastLog.setOnClickListener(v->HistoryDialog.open(this,true));
    logs.addView(latestLog);View divider=new View(this);divider.setBackgroundColor(0xff354466);
    LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(1));line.leftMargin=dp(16);line.rightMargin=dp(16);logs.addView(divider,line);
    logs.addView(pastLog);settingsPages[SettingSections.ABOUT].addView(logs,spaced(8));
    try(java.util.Scanner credits=new java.util.Scanner(getAssets().open("recordings.txt"),"UTF-8")){
      TextView sources=row(credits.useDelimiter("\\A").next(),13,0xffbfcce2);
      sources.setTextIsSelectable(true);
      settingsPages[SettingSections.ABOUT].addView(sources,spaced(7));
    }catch(java.io.IOException ignored){}
    for (int category=0;category<SettingSections.KEYS.length;category++) {
    for (int i : SettingSections.KEYS[category]) {
      final int j = i;
      LinearLayout t = new LinearLayout(this);
      t.setOrientation(1);
      t.setPadding(dp(18), dp(14), dp(18), dp(14));
      t.setBackground(bg(0xff202b42, dp(14)));
      t.setFocusable(true);
      LinearLayout top = new LinearLayout(this);
      top.setGravity(Gravity.CENTER_VERTICAL);
      TextView title = row(labels[j], 17, -1);
      title.setTypeface(null, Typeface.BOLD);
      title.setPadding(0, 0, dp(8), 0);
      TextView selectedValue = row("", 15, 0xffffce92);
      selectedValue.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
      selectedValue.setPadding(0, 0, 0, 0);
      top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
      top.addView(selectedValue, new LinearLayout.LayoutParams(0, -2, 2));
      t.addView(top);
      TextView help = row("", 14, 0xffc5cde2);
      help.setPadding(0, dp(7), 0, 0);
      help.setLineSpacing(dp(2), 1f);
      t.addView(help);
      title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      selectedValue.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      help.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
      p.bottomMargin = dp(7);
      settingsPages[category].addView(t,p);
      rows[j] =
          () -> {
            String value = j==ArtDistance.MODE?ArtDistance.label(a):j==GiantShow.MODE?GiantShow.modeName(a,a[j]):j==GiantShow.RANGE?GiantShow.distanceLabel(a):j==GiantShow.GAP?GiantShow.gap(a)+" 秒":j==GiantShow.KEY?GiantShow.label(a):j==GroundShow.MASK?GroundShow.label(GroundShow.mask(a)):j==Density.KEY?Density.label(a): j == 20 ? (Presets.active(a)==null?"自定义":Presets.active(a).name) : j == 0 ? Flowers.label(a[0]) : items(j, a)[a[j]];
            if(j==14 && Show.adjusted(a)) value="自动 · "+Math.round(Math.toDegrees(Show.elevation(a)))+"°";
            if(j==Density.FAR_KEY && Density.extended(a)) value="延伸至 "+Density.farLimit(a)+" 米";
            boolean visible=SettingSections.visible(j,a);
            t.setVisibility(visible?View.VISIBLE:View.GONE);
            if (j == 0 && a[0] == Flowers.CUSTOM) {
              long selected = Flowers.mask(a)|((long)NewYear.selection(a)<<48);
              value =
                  Long.bitCount(selected) == 1
                      ? flowerName(Long.numberOfTrailingZeros(selected)+1)
                      : "自选混合 · " + Long.bitCount(selected) + " 种";
            }
            if(j==2&&Observation.mode(a)==Observation.CUSTOM)value="自定义观景距离";
            else if (j == 2 && a[14] > 0) value = Math.round(Show.targetRange(a))+" 米（实际）";
            else if (j == 2 && Show.mainRange(a) < Show.RANGE[a[2]])
              value = (int) Show.mainRange(a) + " 米（受半径限制）";
            t.setEnabled((j!=2||(a[14]==0&&Observation.mode(a)!=Observation.CUSTOM))&&(j!=14||Observation.mode(a)!=Observation.CUSTOM));
            title.setAlpha(t.isEnabled() ? 1f : .72f);
            selectedValue.setAlpha(t.isEnabled() ? 1f : .72f);
            selectedValue.setText(value + (t.isEnabled() ? "  ›" : ""));
            help.setText(SettingHelp.describe(j,a));
            t.setContentDescription(labels[j] + "，当前：" + value + "。" + help.getText());
          };
      rows[j].run();
      if(j==ArtDistance.MODE){t.setOnClickListener(v->artDistance(a,refresh));continue;}
      if(j==GiantShow.KEY){t.setOnClickListener(v->giantPicker(a,refresh));continue;}
      if(j==GiantShow.RANGE||j==GiantShow.GAP){t.setOnClickListener(v->giantSlider(a,j,refresh));continue;}
      if(j==CinematicStyle.MODE||j==CinematicStyle.PALETTE){
        t.setOnClickListener(v->{
          ArtPanel panel=new ArtPanel(this,labels[j],"返回");panel.note(SettingHelp.describe(j,a));
          for(int k=0;k<choices[j].length;k++){
            final int index=k;
            panel.add(panel.action(choices[j][k],k==a[j],()->{a[j]=index;saveAll(a);refresh.run();panel.dismiss();}));
          }
          panel.show();
        });continue;
      }
      if(j>=GiantShow.SIZE&&j<=GiantShow.SPARKS){
        t.setOnClickListener(v->{
          ArtPanel panel=new ArtPanel(this,labels[j],"返回");
          panel.note(SettingHelp.describe(j,a));
          for(int k=0;k<choices[j].length;k++){
            final int index=k;
            panel.add(panel.action(j==GiantShow.MODE?GiantShow.modeName(a,k):choices[j][k],k==a[j],()->{
              a[j]=index;saveAll(a);refresh.run();panel.dismiss();
            }));
          }
          panel.show();
        });continue;
      }
      if(j==GroundShow.MASK){t.setOnClickListener(v->groundPicker(a,refresh));continue;}
      if(j==Density.KEY){
        t.setOnClickListener(v->new AlertDialog.Builder(this)
            .setCustomTitle(dialogHeading("烟花密集度",SettingHelp.describe(j,a)))
            .setSingleChoiceItems(Density.uiNames,Density.uiIndex(a),(d,k)->{
              a[Density.KEY]=Density.UI_LEVELS[k];saveAll(a);refresh.run();d.dismiss();
            }).show());continue;
      }
      if(j==Density.CUSTOM_KEY){
        t.setOnClickListener(v->{
          LinearLayout body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(24),dp(12),dp(24),0);
          TextView value=row("",17,0xffc68a48);SeekBar slider=new SeekBar(this);slider.setMax(40);slider.setProgress(a[j]);
          value.setText(Density.factors()[slider.getProgress()]);body.addView(value);body.addView(slider);
          slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean user){value.setText(Density.factors()[p]);}
            public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}
          });
          new AlertDialog.Builder(this).setCustomTitle(dialogHeading("全城密集度",SettingHelp.describe(j,a))).setView(body).setNegativeButton("取消",null)
             .setPositiveButton("应用",(d,k)->{a[j]=slider.getProgress();saveAll(a);refresh.run();}).show();
        });continue;
      }
      if(j>=Observation.GROUND_HEIGHT&&j<=Observation.CUSTOM_HEIGHT){
        t.setOnClickListener(v->new AlertDialog.Builder(this).setCustomTitle(dialogHeading(labels[j],SettingHelp.describe(j,a)))
            .setSingleChoiceItems(items(j,a),a[j],(d,k)->{a[j]=k;saveAll(a);refresh.run();d.dismiss();})
            .setNeutralButton("恢复默认",(d,k)->{a[j]=Observation.DEFAULT_HEIGHT[j-Observation.GROUND_HEIGHT];saveAll(a);refresh.run();}).show());
        continue;
      }
      if(j==Presets.PRESET){ t.setOnClickListener(v->showPicker(a,refresh)); continue; }
      if (j == 0) {
        t.setOnClickListener(v -> picker(a, refresh));
        continue;
      }
      t.setOnClickListener(
          v ->
              new AlertDialog.Builder(this)
                  .setCustomTitle(dialogHeading(labels[j], SettingHelp.describe(j,a)))
                  .setSingleChoiceItems(
                      items(j, a),
                      a[j],
                      (d, k) -> {
                        a[j] = k;
                        if(Presets.affects(j)) a[Presets.PRESET]=0;
                        saveAll(a);
                        refresh.run();
                        d.dismiss();
                        if(j==Presets.MIC && k==1 && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0)
                          requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},19);
                      })
                  .show());
    }
    }
    refresh.run();
    int restored=b==null?SettingSections.HOME:b.getInt("settingsPage",SettingSections.HOME);
    openSettingsPage(restored,b==null?0:b.getInt("settingsScrollY"));
    if(b!=null)homeScrollY=b.getInt("settingsHomeScrollY");
  }
  @Override public void onSaveInstanceState(Bundle b){
    if(settingsScroll!=null)b.putInt("settingsScrollY",settingsScroll.getScrollY());
    b.putInt("settingsPage",settingsPage);
    b.putInt("settingsHomeScrollY",homeScrollY);
    super.onSaveInstanceState(b);
  }
}
