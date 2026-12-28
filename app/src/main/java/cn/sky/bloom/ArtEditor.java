package cn.sky.bloom;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.util.Base64;
import android.widget.*;
import android.view.*;
import android.os.Build;
import java.util.ArrayList;
import java.io.IOException;

/** Only bounded spark coordinates and the editable caption are saved locally. */
final class ArtEditor {
  static final int PICK=710;
  static final String CATALOG="catalog-v3",PREVIOUS_CATALOG="catalog-v2";
  final Options host;
  final SharedPreferences prefs;
  final TextView card;
  Dialog libraryDialog;
  ScrollView libraryScroll;
  LinearLayout libraryList;
  TextView libraryTitle,resume;
  final ArrayList<Tile> libraryTiles=new ArrayList<>();
  final ArrayList<TextView> groupActions=new ArrayList<>();
  ArtEditor(Options host){
    this.host=host;
    prefs=host.getSharedPreferences("sparkArt",0);
    card=host.row("",16,0xffffd299);
    card.setBackground(host.bg(0xff25344a,host.dp(14)));
    card.setOnClickListener(v->menu());
    host.settingsPages[SettingSections.SHOW].addView(card,host.spaced(8));
    refresh();
  }
  static SparkArt get(SharedPreferences p,int slot){
    try{
      String encoded=p.getString("art"+slot,"");
      if(encoded.length()>4*((5+12*SparkArt.LIMIT+2)/3))return null;
      return SparkArt.read(Base64.decode(encoded,Base64.NO_WRAP));
    }
    catch(IOException|IllegalArgumentException ex){return null;}
  }
  static ArtCollection collection(SharedPreferences p){
    String saved=p.getString(CATALOG,null);
    if(saved==null)saved=p.getString(PREVIOUS_CATALOG,null);
    if(saved!=null){
      if(saved.length()>4*((ArtCollection.MAX_BYTES+2)/3))return new ArtCollection();
      try{return ArtCollection.read(Base64.decode(saved,Base64.NO_WRAP));}
      catch(IOException|IllegalArgumentException bad){return new ArtCollection();}
    }
    return ArtCollection.legacy(p.getInt("mode",0),get(p,1),p.getString("caption",""),get(p,2));
  }
  static SparkArt[] load(Context ctx){return collection(ctx.getSharedPreferences("sparkArt",0)).active();}
  void refresh(){
    refresh(collection(prefs));
  }
  void refresh(ArtCollection c){
    String value=c.entries.isEmpty()?"未添加作品":c.activeCount()+" 个启用 / "+c.entries.size()+" 个作品";
    if(!c.enabled&&!c.entries.isEmpty())value="已暂停 · 保留 "+c.entries.size()+" 个作品";
    int mains=(c.main(false)==null?0:1)+(c.main(true)==null?0:1);
    if(mains>0)value+=" · "+mains+" 个主作品";
    if((c.activeCount()>0||mains>0)&&GroundShow.mode(host.currentOptions)==GroundShow.ONLY)value+=" · 仅地面时暂停";
    card.setText("自定义文字与图片　›\n"+value);
  }
  void toast(String s){Toast.makeText(host,s,Toast.LENGTH_LONG).show();}
  boolean save(ArtCollection c){
    try{
      String encoded=Base64.encodeToString(c.bytes(),Base64.NO_WRAP);
      if(!prefs.edit().putString(CATALOG,encoded).commit()){toast("保存失败，请重试");return false;}
      refresh(c);refreshLibrary(c);return true;
    }catch(IOException ex){toast("保存失败，请重试");return false;}
  }
  boolean room(){
    if(collection(prefs).entries.size()<ArtCollection.MAX)return true;
    toast("最多保留 "+ArtCollection.MAX+" 个作品，请先删除一个。");return false;
  }
  int dp(int n){return host.dp(n);}
  TextView button(String name,int color,Runnable action){
    TextView t=host.row(name,14,color);t.setMinHeight(dp(48));t.setGravity(Gravity.CENTER);t.setPadding(dp(4),dp(10),dp(4),dp(10));t.setFocusable(true);t.setOnClickListener(v->action.run());return t;
  }
  void selectImage(){
    if(!room())return;
    try{host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),PICK);}
    catch(ActivityNotFoundException e){toast("未找到图片选择器");}
  }
  void all(boolean enabled){
    ArtCollection c=collection(prefs);
    if(enabled){if(c.entries.isEmpty()){toast("请先添加作品");return;}c.all();}else c.enabled=false;
    save(c);
  }
  void clearAll(){
    if(collection(prefs).entries.isEmpty())return;
    confirm("清除全部作品","所有文字与图片烟花都将删除，无法恢复。相册原图会保留。","清除全部",()->save(new ArtCollection()));
  }
  void menu(){manage();}
  void manage(){
    if(libraryDialog!=null&&libraryDialog.isShowing()){refreshLibrary(collection(prefs));return;}
    Dialog dialog=new Dialog(host,android.R.style.Theme_Material_NoActionBar);libraryDialog=dialog;
    LinearLayout root=new LinearLayout(host);root.setOrientation(1);root.setBackgroundColor(0xff0d101c);root.setPadding(dp(10),dp(10),dp(10),dp(10));
    LinearLayout header=new LinearLayout(host);header.setGravity(Gravity.CENTER_VERTICAL);
    TextView back=button("‹ 返回",0xffffce92,dialog::dismiss);
    libraryTitle=host.row("自定义烟花库",19,-1);libraryTitle.setGravity(Gravity.CENTER);libraryTitle.setTypeface(null,Typeface.BOLD);libraryTitle.setPadding(0,0,0,0);
    TextView done=button("完成",0xffffce92,dialog::dismiss);
    header.addView(back);header.addView(libraryTitle,new LinearLayout.LayoutParams(0,-2,1));header.addView(done);root.addView(header);
    libraryScroll=new ScrollView(host);libraryScroll.setFillViewport(true);
    root.addView(libraryScroll,new LinearLayout.LayoutParams(-1,0,1));
    LinearLayout content=new LinearLayout(host);content.setOrientation(1);libraryScroll.addView(content);
    TextView tip=host.row("轻点作品加入或退出混放，长按预览。",14,0xffc5cde2);tip.setGravity(Gravity.CENTER);tip.setPadding(dp(5),0,dp(5),dp(8));content.addView(tip);
    LinearLayout add=new LinearLayout(host);add.setGravity(Gravity.CENTER_VERTICAL);
    TextView text=button("添加文字",0xffffce92,()->{if(room())edit();}),picture=button("从相册添加图片",0xffffce92,this::selectImage);
    for(TextView b:new TextView[]{text,picture}){ArtPanel.style(host,b,false);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(2),dp(3),dp(2));add.addView(b,p);}content.addView(add);
    LinearLayout tools=new LinearLayout(host);tools.addView(button("启用全部作品",0xffffce92,()->all(true)),new LinearLayout.LayoutParams(0,-2,1));
    tools.addView(button("暂停全部，保留作品",0xffc5cde2,()->all(false)),new LinearLayout.LayoutParams(0,-2,1));
    content.addView(tools);
    resume=button("恢复暂停前的选择",0xffffce92,()->{
      ArtCollection c=collection(prefs);
      c.enabled=true;
      if(c.activeCount()==0&&c.main(false)==null&&c.main(true)==null){toast("请先选择作品");return;}
      save(c);
    });
    content.addView(resume);
    libraryList=new LinearLayout(host);libraryList.setOrientation(1);content.addView(libraryList);
    TextView clear=button("清除全部作品",0xfff3afab,this::clearAll);content.addView(clear);
    root.setOnApplyWindowInsetsListener((v,w)->{
      if(Build.VERSION.SDK_INT>=30){android.graphics.Insets safe=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());root.setPadding(dp(10)+safe.left,dp(8)+safe.top,dp(10)+safe.right,dp(8)+safe.bottom);}
      else root.setPadding(dp(10)+w.getSystemWindowInsetLeft(),dp(8)+w.getSystemWindowInsetTop(),dp(10)+w.getSystemWindowInsetRight(),dp(8)+w.getSystemWindowInsetBottom());return w;
    });
    dialog.setContentView(root);dialog.setOnDismissListener(d->{if(libraryDialog==dialog){libraryDialog=null;libraryTiles.clear();groupActions.clear();libraryScroll=null;libraryList=null;libraryTitle=null;resume=null;}});
    dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,-1);root.requestApplyInsets();refreshLibrary(collection(prefs));
  }
  // Measure each cell at its actual column width before aligning each field
  // to the tallest natural height in that row. No fixed pixel or font assumption.
  final class TileRow extends LinearLayout {
    final ArrayList<Tile> cells=new ArrayList<>();
    TileRow(){super(ArtEditor.this.host);setBaselineAligned(false);}
    void addTile(Tile tile){cells.add(tile);addView(tile.view,tileParams());}
    int naturalSize(int mode,int offered){return mode==MeasureSpec.UNSPECIFIED?host.getResources().getDisplayMetrics().widthPixels:offered;}
    int naturalFieldHeight(TextView field,int width){
      // TextView can keep an old Layout when the status changes in a fixed
      // height cell. Reflow the current text at the exact final text width.
      int pad=field.getCompoundPaddingTop()+field.getCompoundPaddingBottom();
      int inner=Math.max(1,width-field.getCompoundPaddingLeft()-field.getCompoundPaddingRight());
      CharSequence value=field.getText();
      android.text.StaticLayout.Builder builder=android.text.StaticLayout.Builder.obtain(value,0,value.length(),field.getPaint(),inner)
          .setIncludePad(field.getIncludeFontPadding())
          .setLineSpacing(field.getLineSpacingExtra(),field.getLineSpacingMultiplier())
          .setBreakStrategy(field.getBreakStrategy()).setHyphenationFrequency(field.getHyphenationFrequency())
          .setUseLineSpacingFromFallbacks(field.isFallbackLineSpacing());
      if(field.getMaxLines()>0)builder.setMaxLines(field.getMaxLines());
      if(field.getEllipsize()!=null)builder.setEllipsize(field.getEllipsize()).setEllipsizedWidth(inner);
      int expected=builder.build().getHeight()+pad;
      return Math.max(field.getMeasuredHeight(),Math.max(field.getMinHeight(),expected));
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
      int width=naturalSize(MeasureSpec.getMode(widthSpec),MeasureSpec.getSize(widthSpec));
      int count=getChildCount(), space=width-getPaddingLeft()-getPaddingRight();
      for(int i=0;i<count;i++){LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)getChildAt(i).getLayoutParams();space-=p.leftMargin+p.rightMargin;}
      space=Math.max(0,space);
      for(Tile cell:cells){
        for(TextView field:new TextView[]{cell.title,cell.detail,cell.settings}){
          field.getLayoutParams().height=ViewGroup.LayoutParams.WRAP_CONTENT;
          field.forceLayout();
        }
        cell.view.forceLayout();
      }
      int titleHeight=0,detailHeight=0,settingsHeight=0;
      // Assign column widths before the text measures; weight-based LinearLayout
      // can otherwise first measure text at the wrong width or old row height.
      for(int i=0;i<count;i++){
        View child=getChildAt(i);
        int column=space*(i+1)/count-space*i/count;
        child.measure(MeasureSpec.makeMeasureSpec(column,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
      }
      for(Tile cell:cells){
        int inner=cell.view.getMeasuredWidth()-cell.view.getPaddingLeft()-cell.view.getPaddingRight();
        titleHeight=Math.max(titleHeight,naturalFieldHeight(cell.title,inner));
        detailHeight=Math.max(detailHeight,naturalFieldHeight(cell.detail,inner));
        settingsHeight=Math.max(settingsHeight,naturalFieldHeight(cell.settings,inner));
      }
      for(Tile cell:cells){
        cell.title.getLayoutParams().height=titleHeight;
        cell.detail.getLayoutParams().height=detailHeight;
        cell.settings.getLayoutParams().height=settingsHeight;
        cell.title.forceLayout();cell.detail.forceLayout();cell.settings.forceLayout();
        cell.view.forceLayout();
      }
      int height=0;
      for(int i=0;i<count;i++){
        View child=getChildAt(i);
        int column=space*(i+1)/count-space*i/count;
        child.measure(MeasureSpec.makeMeasureSpec(column,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
        LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)child.getLayoutParams();
        height=Math.max(height,p.topMargin+child.getMeasuredHeight()+p.bottomMargin);
      }
      setMeasuredDimension(resolveSize(width,widthSpec),resolveSize(height+getPaddingTop()+getPaddingBottom(),heightSpec));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
      boolean rtl=getLayoutDirection()==View.LAYOUT_DIRECTION_RTL;
      int x=rtl?r-l-getPaddingRight():getPaddingLeft();
      for(int i=0;i<getChildCount();i++){
        View child=getChildAt(i);
        LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)child.getLayoutParams();
        int w=child.getMeasuredWidth(),y=getPaddingTop()+p.topMargin;
        int left=rtl?x-p.rightMargin-w:x+p.leftMargin;
        child.layout(left,y,left+w,y+child.getMeasuredHeight());
        x+=rtl?-(p.leftMargin+w+p.rightMargin):p.leftMargin+w+p.rightMargin;
      }
    }
  }
  TileRow tileRow(){return new TileRow();}
  LinearLayout.LayoutParams tileParams(){
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);
    p.setMargins(dp(3),dp(3),dp(3),dp(3));return p;
  }
  void refreshLibrary(ArtCollection c){
    if(libraryDialog==null||!libraryDialog.isShowing())return;
    // Keep the current scroll position and existing tiles when only selections,
    // durations or main roles change. Rebuild only on actual add/delete.
    boolean same=libraryTiles.size()==c.entries.size();
    if(same)for(Tile t:libraryTiles)if(t.index>=c.entries.size()||!t.label.equals(c.entries.get(t.index).label)||t.art!=c.entries.get(t.index).art&&!sameArt(t.art,c.entries.get(t.index).art)){same=false;break;}
    if(!same||libraryList.getChildCount()==0){
      int y=libraryScroll.getScrollY();libraryList.removeAllViews();libraryTiles.clear();groupActions.clear();
      if(c.entries.isEmpty())libraryList.addView(host.row("还没有作品，先添加一份文字或图片吧。",16,0xffc5cde2));
      int cols=ScreenLayout.flowerColumns(host.getResources().getConfiguration().screenWidthDp);
      for(boolean images:new boolean[]{false,true}){
        ArrayList<Integer> indices=new ArrayList<>();for(int i=0;i<c.entries.size();i++)if(c.entries.get(i).art.color==images)indices.add(i);
        if(indices.isEmpty())continue;
        LinearLayout line=new LinearLayout(host);line.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading=host.row((images?"图片":"文字")+"烟花 · "+indices.size()+" 个",16,0xffa7bbdf);heading.setPadding(dp(6),dp(10),0,dp(10));line.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        TextView group=button("整组选取",0xffffce92,()->toggleGroup(images));group.setTag(images);line.addView(group);groupActions.add(group);libraryList.addView(line);
        for(int row=0;row<indices.size();row+=cols){
          TileRow tiles=tileRow();
          for(int j=0;j<cols;j++){
            LinearLayout.LayoutParams p=tileParams();
            if(row+j<indices.size()){int index=indices.get(row+j);Tile tile=new Tile(index,c.entries.get(index));libraryTiles.add(tile);tiles.addTile(tile);}
            else tiles.addView(new View(host),p);
          }libraryList.addView(tiles);
        }
      }
      libraryScroll.post(()->{if(libraryScroll!=null)libraryScroll.scrollTo(0,y);});
    }
    resume.setVisibility(!c.enabled&&!c.entries.isEmpty()?View.VISIBLE:View.GONE);
    libraryTitle.setText("自定义烟花库 · "+c.entries.size()+"/"+ArtCollection.MAX);
    for(Tile tile:libraryTiles)tile.paint(c);
    for(TextView group:groupActions){boolean images=(Boolean)group.getTag(),all=true;for(ArtCollection.Entry e:c.entries)if(e.art.color==images&&!e.enabled)all=false;group.setText(all?"整组取消":"整组选取");group.setContentDescription((images?"图片":"文字")+(all?"整组取消":"整组选取"));}
  }
  static boolean sameArt(SparkArt a,SparkArt b){return a.color==b.color&&java.util.Arrays.equals(a.rgb,b.rgb)&&java.util.Arrays.equals(a.x,b.x)&&java.util.Arrays.equals(a.y,b.y);}
  void toggleGroup(boolean images){
    ArtCollection c=collection(prefs);boolean all=true;for(ArtCollection.Entry e:c.entries)if(e.art.color==images&&!e.enabled)all=false;
    for(int i=0;i<c.entries.size();i++)if(c.entries.get(i).art.color==images)c.set(i,!all);save(c);
  }
  void toggle(int index){ArtCollection c=collection(prefs);if(index<c.entries.size()){c.set(index,!c.entries.get(index).enabled);save(c);}}
  void viewWork(int index){ArtCollection c=collection(prefs);if(index<c.entries.size())host.previewFlower(41,host.currentOptions,c.entries.get(index).art,null);}
  final class Tile {
    final int index;final String label;final SparkArt art;final LinearLayout view;final TextView title,detail,settings;
    Tile(int i,ArtCollection.Entry item){
      index=i;label=item.label;art=item.art;view=new LinearLayout(host);view.setOrientation(1);view.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);view.setPadding(dp(4),dp(4),dp(4),dp(4));view.setFocusable(true);
      view.setOnClickListener(v->toggle(index));view.setOnLongClickListener(v->{viewWork(index);return true;});
      view.addView(new Glyph(art),new LinearLayout.LayoutParams(-1,dp(88)));
      title=host.row("",13,-1);title.setGravity(Gravity.CENTER);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setPadding(dp(2),dp(5),dp(2),0);title.setMinHeight(dp(34));view.addView(title,new LinearLayout.LayoutParams(-1,-2));
      detail=host.row("",12,0xffc5cde2);detail.setGravity(Gravity.CENTER);detail.setPadding(0,dp(2),0,dp(3));view.addView(detail,new LinearLayout.LayoutParams(-1,-2));
      settings=button("设置",0xffffce92,()->work(index));settings.setContentDescription("设置作品 "+label.replace('\n',' '));ArtPanel.style(host,settings,false);view.addView(settings,new LinearLayout.LayoutParams(-1,-2));
      title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);detail.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void paint(ArtCollection c){
      ArtCollection.Entry e=c.entries.get(index);boolean chosen=e.enabled;
      view.setSelected(chosen);view.setBackground(host.bg(chosen?0xffffcb88:0xff141c2c,dp(10)));
      title.setText((chosen?"✓ ":"")+e.label.replace('\n',' '));title.setTextColor(chosen?0xff171729:0xfff1f4fe);
      String state=e.main?(e.art.color?"主图案":"主文字"):"";
      detail.setText((e.enabled?e.seconds+" 秒":"未混放")+(state.isEmpty()?"":" · "+state+"常驻")+(e.azimuth==ArtDistance.INHERIT?"":" · "+ArtDistance.directions[e.azimuth])+(c.enabled?"":" · 暂停"));detail.setTextColor(chosen?0xff453221:0xffbfcce7);
      view.setContentDescription(e.label.replace('\n',' ')+"，"+(chosen?"已选":"未选")+(c.enabled?"":"，全局暂停")+"，"+e.seconds+"秒"+(state.isEmpty()?"":"，"+state)+"，"+ArtDistance.directions[e.azimuth]+"，短按选择，长按预览");
      // Fixed-height fields can change text without invalidating the parent.
      // Every paint is caused by a library edit, so request this row reflow.
      view.requestLayout();
      if(view.getParent() instanceof TileRow)((TileRow)view.getParent()).requestLayout();
    }
  }
  final class Glyph extends View {
    final SparkArt art;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);float ex=.08f,ey=.08f;
    Glyph(SparkArt a){super(host);art=a;for(int i=0;i<a.rgb.length;i++){ex=Math.max(ex,Math.abs(a.x[i]));ey=Math.max(ey,Math.abs(a.y[i]));}setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
    @Override protected void onDraw(Canvas c){
      float w=getWidth(),h=getHeight();paint.setColor(0xff111827);c.drawRoundRect(0,0,w,h,dp(8),dp(8),paint);
      float scale=.42f*Math.min(w/ex,h/ey),radius=Math.max(1,dp(1));int n=Math.min(400,art.rgb.length);
      for(int k=0;k<n;k++){int i=ArtMix.sourceIndex(art,k,n);paint.setColor(art.color?0xff000000|art.rgb[i]:0xffffce92);c.drawCircle(w*.5f+art.x[i]*scale,h*.5f-art.y[i]*scale,radius,paint);}
    }
  }
  void confirm(String title,String message,String action,Runnable task){
    ArtPanel p=new ArtPanel(host,title,"取消");
    p.note(message);
    p.danger(action,()->{p.dismiss();task.run();});
    p.show();
  }
  void work(int index){
    ArtCollection current=collection(prefs);
    if(index<0||index>=current.entries.size())return;
    ArtCollection.Entry item=current.entries.get(index);
    boolean image=item.art.color;
    String type=image?"主图案":"主文字";
    ArtPanel p=new ArtPanel(host,"作品设置","完成");
    LinearLayout hero=new LinearLayout(host);hero.setGravity(Gravity.CENTER_VERTICAL);
    hero.addView(new Glyph(item.art),new LinearLayout.LayoutParams(dp(98),dp(74)));
    LinearLayout info=new LinearLayout(host);info.setOrientation(1);
    TextView name=p.label(item.label.replace('\n',' '),16,-1);
    name.setTypeface(null,Typeface.BOLD);info.addView(name);
    TextView status=p.label("",13,ArtPanel.GOLD);info.addView(status);
    hero.addView(info,new LinearLayout.LayoutParams(0,-2,1));p.add(hero);
    TextView preview=p.action("预览并启用",true,()->{
      p.dismiss();
      host.previewFlower(41,host.currentOptions,item.art,()->{
        ArtCollection c=collection(prefs);
        if(index<c.entries.size()){c.set(index,true);save(c);}
      });
    });
    TextView mix=p.action("",false,()->{});
    p.pair(preview,mix);
    TextView duration=p.label("",14,ArtPanel.MUTED);
    p.add(duration);
    TextView[] times=new TextView[8];
    TextView main=p.action("",false,()->{});
    TextView[] azimuth=new TextView[ArtDistance.directions.length];
    Runnable render=()->{
      ArtCollection c=collection(prefs);
      if(index>=c.entries.size()){p.dismiss();return;}
      ArtCollection.Entry e=c.entries.get(index);
      status.setText((e.enabled?"普通混放":"未混放")+(e.main?" · "+type+"常驻":"")+(c.enabled?"":" · 已暂停"));
      mix.setText(e.enabled?"退出普通混放":"加入普通混放");
      duration.setText("混放显示时长 · "+e.seconds+" 秒");
      main.setText(e.main?"取消"+type:"设为"+type+"（持续显示）");
      for(int i=0;i<times.length;i++)ArtPanel.style(host,times[i],i+3==e.seconds);
      for(int i=0;i<azimuth.length;i++)ArtPanel.style(host,azimuth[i],i==e.azimuth);
    };
    mix.setOnClickListener(v->{toggle(index);render.run();});
    int cols=host.getResources().getConfiguration().fontScale>1.4f?2:4;
    LinearLayout line=null;
    for(int i=0;i<times.length;i++){
      if(i%cols==0){line=new LinearLayout(host);p.add(line);}
      final int seconds=i+3;
      TextView choice=times[i]=p.action(seconds+" 秒",false,()->{
        ArtCollection c=collection(prefs);
        if(index<c.entries.size()){c.duration(index,seconds);if(save(c))render.run();}
      });
      LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
      if(i%cols!=0)lp.leftMargin=dp(5);
      line.addView(choice,lp);
    }
    main.setOnClickListener(v->{
      ArtCollection c=collection(prefs);
      if(index<c.entries.size()){c.main(index,!c.entries.get(index).main);if(save(c))render.run();}
    });
    p.add(main);
    p.note(type+"在原地持续闪烁，不受混放时长限制。每类仅保留一个，选择后替换同类主作品。");
    p.add(p.label("燃放方位",14,ArtPanel.MUTED));
    LinearLayout directions=new LinearLayout(host);
    boolean stack=host.getResources().getConfiguration().fontScale>1.3f;
    if(!stack)p.add(directions);
    for(int i=0;i<azimuth.length;i++){
      final int position=i;
      azimuth[i]=p.action(ArtDistance.directions[i],false,()->{
        ArtCollection c=collection(prefs);
        if(index<c.entries.size()){c.azimuth(index,position);if(save(c))render.run();}
      });
      if(stack)p.add(azimuth[i]);else{
        LinearLayout.LayoutParams dp=new LinearLayout.LayoutParams(0,-1,1);
        if(i>0)dp.leftMargin=host.dp(4);directions.addView(azimuth[i],dp);
      }
    }
    p.note("仅影响此作品。不环绕时沿用整体的前方范围；整体环绕时改为前方半环。主作品第一次优先安排在适合观看的位置。");
    p.danger("删除此作品",()->confirm("删除作品","删除「"+item.label.replace('\n',' ')+"」后无法恢复。","删除",()->{
      ArtCollection c=collection(prefs);
      if(index<c.entries.size()){
        c.entries.remove(index);if(c.entries.isEmpty())c.enabled=false;
        if(save(c))p.dismiss();
      }
    }));
    render.run();p.show();
  }
  void edit(){
    ArtPanel dialog=new ArtPanel(host,"文字烟花","取消");
    EditText input=new EditText(host);
    input.setHint("例如  新年快乐");input.setMinLines(2);
    input.setTextSize(22);input.setGravity(Gravity.CENTER);
    input.setTextColor(-1);input.setHintTextColor(0xff95a6c5);
    input.setBackground(ArtPanel.surface(host,0xff0d1322,0xff58698a,16));
    input.setPadding(dp(10),dp(12),dp(10),dp(12));
    input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
    dialog.add(input);
    dialog.note("每行最多 6 个字，共两行。超过 6 个字会自动换行。");
    dialog.add(dialog.action("预览",true,()->{
      try{
        String s=SparkArt.lines(input.getText().toString());
        String[] parts=s.split("\n");
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(64);
        paint.setTextAlign(Paint.Align.CENTER);
        float width=0;
        for(String line:parts)width=Math.max(width,paint.measureText(line));
        int w=(int)Math.ceil(width)+20,h=parts.length*88+10;
        Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);
        for(int j=0;j<parts.length;j++)canvas.drawText(parts[j],w*.5f,49+88*j-(paint.ascent()+paint.descent())*.5f,paint);
        int[] pixels=new int[w*h];bitmap.getPixels(pixels,0,w,0,0,w,h);bitmap.recycle();
        SparkArt art=SparkArt.sample(pixels,w,h,false,false);
        dialog.dismiss();preview(art,s);
      }catch(IllegalArgumentException e){input.setError("请输入可见文字，每行最多 6 个字，最多两行");}
    }));
    dialog.show();
  }
  void preview(SparkArt art,String caption){
    host.previewFlower(41,host.currentOptions,art,()->{
      ArtCollection c=collection(prefs);
      String label=art.color?"图案 "+(c.entries.size()+1):caption;
      if(!c.add(label,art)){toast("作品库已满，请先删除一个");return;}
      if(save(c)){
        toast(GroundShow.mode(host.currentOptions)==GroundShow.ONLY?
            "已添加。切换地空同放或空中燃放后生效。":"已添加，将和其他烟花混合燃放。");
      }
    });
  }
  void imageModes(int[] pixels,int w,int h){
    ArtPanel p=new ArtPanel(host,"图片烟花","取消");
    Bitmap thumbnail=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
    ImageView image=new ImageView(host);
    image.setImageBitmap(thumbnail);
    image.setAdjustViewBounds(true);image.setMaxHeight(dp(128));
    image.setScaleType(ImageView.ScaleType.FIT_CENTER);
    image.setBackground(host.bg(0xff0d1322,dp(12)));
    p.add(image);
    p.note("选择处理方式，预览满意后再保存。");
    String[] names={"智能简化","手动框选主体","彩色图案","轮廓线条"};
    String[] hints={"保留主体和关键线条","适合背景复杂的照片","适合透明图标和插画","适合明暗对比强的照片"};
    for(int i=0;i<names.length;i++){
      final int mode=i;
      TextView t=p.action(names[i],i==0,()->{
        p.dismiss();
        if(mode==1){crop(pixels,w,h);return;}
        try{preview(mode==0?new Subject(pixels,w,h).simplify():SparkArt.sample(pixels,w,h,true,mode==3),null);}
        catch(IllegalArgumentException ex){toast("没有清晰图案，请框选主体或直接用选区");crop(pixels,w,h);}
      });
      android.text.SpannableString s=new android.text.SpannableString(names[i]+"\n"+hints[i]);
      int start=names[i].length()+1;
      s.setSpan(new android.text.style.RelativeSizeSpan(.84f),start,s.length(),0);
      s.setSpan(new android.text.style.ForegroundColorSpan(i==0?0xff513b24:ArtPanel.MUTED),start,s.length(),0);
      t.setText(s);t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
      t.setPadding(dp(16),dp(10),dp(16),dp(10));p.add(t);
    }
    p.show();
  }
  void crop(int[] pixels,int w,int h){
    Dialog dialog=new Dialog(host,android.R.style.Theme_Material_NoActionBar);
    LinearLayout root=new LinearLayout(host);root.setOrientation(1);root.setPadding(dp(12),dp(12),dp(12),dp(12));root.setBackgroundColor(0xff0d101c);
    TextView title=host.row("框选主体",20,-1);title.setGravity(Gravity.CENTER);root.addView(title);
    TextView hint=host.row("在图片上拖出矩形，只保留想做成烟花的部分。",14,0xffc5cde2);root.addView(hint);
    CropView view=new CropView(pixels,w,h);root.addView(view,new LinearLayout.LayoutParams(-1,0,1));
    LinearLayout buttons=new LinearLayout(host);
    buttons.addView(button("取消",0xffc5cde2,dialog::dismiss),new LinearLayout.LayoutParams(0,-2,1));
    for(boolean smart:new boolean[]{true,false}){
      TextView action=button(smart?"智能提取":"直接用选区",0xffffce92,()->{
        int[] box=view.selection();int cw=box[2]-box[0],ch=box[3]-box[1];
        if(cw<8||ch<8){toast("请框选稍大一点的区域");return;}
        int[] crop=new int[cw*ch];for(int y=0;y<ch;y++)System.arraycopy(pixels,(box[1]+y)*w+box[0],crop,y*cw,cw);
        try{SparkArt art=smart?new Subject(crop,cw,ch).simplify():SparkArt.sampleMasked(crop,cw,ch);dialog.dismiss();preview(art,null);}
        catch(IllegalArgumentException error){toast("选区内没有清晰主体，可重新框选或直接用选区");}
      });
      ArtPanel.style(host,action,smart);
      LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(5);
      buttons.addView(action,lp);
    }
    root.addView(buttons);root.setOnApplyWindowInsetsListener((v,insets)->{
      if(Build.VERSION.SDK_INT>=30){android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());root.setPadding(dp(12)+safe.left,dp(6)+safe.top,dp(12)+safe.right,dp(6)+safe.bottom);}
      else root.setPadding(dp(12)+insets.getSystemWindowInsetLeft(),dp(6)+insets.getSystemWindowInsetTop(),dp(12)+insets.getSystemWindowInsetRight(),dp(6)+insets.getSystemWindowInsetBottom());return insets;
    });
    dialog.setContentView(root);dialog.setOnDismissListener(d->view.bitmap.recycle());dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,-1);root.requestApplyInsets();
  }
  final class CropView extends View {
    final Bitmap bitmap;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);final RectF dest=new RectF();final int w,h;
    float ax=0,ay=0,bx=1,by=1,startX,startY;
    boolean drawing;
    CropView(int[] p,int w,int h){super(host);this.w=w;this.h=h;bitmap=Bitmap.createBitmap(p,w,h,Bitmap.Config.ARGB_8888);setContentDescription("拖动选取图片主体");}
    float clamp(float f){return Math.max(0,Math.min(1,f));}
    int[] selection(){return new int[]{(int)Math.floor(Math.min(ax,bx)*w),(int)Math.floor(Math.min(ay,by)*h),Math.min(w,(int)Math.ceil(Math.max(ax,bx)*w)),Math.min(h,(int)Math.ceil(Math.max(ay,by)*h))};}
    @Override protected void onDraw(Canvas c){
      if(bitmap.isRecycled())return;
      float s=Math.min(getWidth()/(float)w,getHeight()/(float)h),dw=w*s,dh=h*s;
      dest.set((getWidth()-dw)/2,(getHeight()-dh)/2,(getWidth()+dw)/2,(getHeight()+dh)/2);
      paint.setStyle(Paint.Style.FILL);paint.setColor(0xffffffff);c.drawBitmap(bitmap,null,dest,paint);
      float l=dest.left+Math.min(ax,bx)*dw,r=dest.left+Math.max(ax,bx)*dw,t=dest.top+Math.min(ay,by)*dh,b=dest.top+Math.max(ay,by)*dh;
      paint.setColor(0x99101828);c.drawRect(dest.left,dest.top,dest.right,t,paint);c.drawRect(dest.left,b,dest.right,dest.bottom,paint);c.drawRect(dest.left,t,l,b,paint);c.drawRect(r,t,dest.right,b,paint);
      paint.setColor(0xffffce92);paint.setStrokeWidth(dp(2));paint.setStyle(Paint.Style.STROKE);c.drawRect(l,t,r,b,paint);paint.setStyle(Paint.Style.FILL);
    }
    @Override public boolean onTouchEvent(MotionEvent e){if(dest.width()<=0||dest.height()<=0)return false;
      float x=clamp((e.getX()-dest.left)/dest.width()),y=clamp((e.getY()-dest.top)/dest.height());
      if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
        if(!dest.contains(e.getX(),e.getY()))return false;
        startX=x;startY=y;drawing=false;return true;
      }
      if(e.getActionMasked()==MotionEvent.ACTION_MOVE||e.getActionMasked()==MotionEvent.ACTION_UP){
        if(!drawing&&Math.abs(x-startX)*w>=8&&Math.abs(y-startY)*h>=8)drawing=true;
        if(drawing){ax=startX;ay=startY;bx=x;by=y;invalidate();}
        if(e.getActionMasked()==MotionEvent.ACTION_UP)performClick();
        return true;
      }
      return e.getActionMasked()==MotionEvent.ACTION_CANCEL;
    }
    @Override public boolean performClick(){super.performClick();return true;}
  }
  void image(Uri uri){
    if(!"content".equals(uri.getScheme())){toast("请选择相册或文件中的图片");return;}
    toast("正在提取图案…");
    new Thread(()->{
      try{
        Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(host.getContentResolver(),uri),(decoder,info,src)->{
          int w=info.getSize().getWidth(),h=info.getSize().getHeight();
          double ratio=Math.min(1,256.0/Math.max(w,h));
          decoder.setTargetSize(Math.max(1,(int)Math.round(w*ratio)),Math.max(1,(int)Math.round(h*ratio)));
          decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
        int w=b.getWidth(),h=b.getHeight();int[] pixels=new int[w*h];
        b.getPixels(pixels,0,w,0,0,w,h);b.recycle();
        host.runOnUiThread(()->{
          if(host.isFinishing()||host.isDestroyed())return;
          imageModes(pixels,w,h);
        });
      }catch(IOException|RuntimeException|OutOfMemoryError e){
        host.runOnUiThread(()->{if(!host.isDestroyed())toast("图片读取失败，请换一张较小的图片");});
      }
    },"SparkArtDecode").start();
  }
}
