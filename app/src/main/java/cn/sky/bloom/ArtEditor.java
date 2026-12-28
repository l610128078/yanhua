package cn.sky.bloom;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.util.Base64;
import android.widget.*;
import java.io.IOException;

/** Only bounded spark coordinates and the editable caption are saved locally. */
final class ArtEditor {
  static final int PICK=710;
  static final String CATALOG="catalog-v3",PREVIOUS_CATALOG="catalog-v2";
  final Options host;
  final SharedPreferences prefs;
  final TextView card;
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
    ArtCollection c=collection(prefs);
    String value=c.entries.isEmpty()?"未添加作品":c.activeCount()+" 个启用 / "+c.entries.size()+" 个作品";
    if(!c.enabled&&!c.entries.isEmpty())value="已暂停 · 保留 "+c.entries.size()+" 个作品";
    int mains=(c.main(false)==null?0:1)+(c.main(true)==null?0:1);
    if(mains>0)value+=" · "+mains+" 个主作品";
    if(c.activeCount()>0&&GroundShow.mode(host.currentOptions)==GroundShow.ONLY)value+=" · 仅地面时混放暂停";
    card.setText("自定义文字与图片　›\n"+value);
  }
  void toast(String s){Toast.makeText(host,s,Toast.LENGTH_LONG).show();}
  boolean save(ArtCollection c){
    try{
      String encoded=Base64.encodeToString(c.bytes(),Base64.NO_WRAP);
      if(!prefs.edit().putString(CATALOG,encoded).commit()){toast("保存失败，请重试");return false;}
      refresh();return true;
    }catch(IOException ex){toast("保存失败，请重试");return false;}
  }
  boolean room(){
    if(collection(prefs).entries.size()<ArtCollection.MAX)return true;
    toast("最多保留 "+ArtCollection.MAX+" 个作品，请先删除一个。");return false;
  }
  void menu(){
    ArtCollection c=collection(prefs);
    String[] actions={"添加文字","从相册添加图片","管理作品（"+c.entries.size()+"/"+ArtCollection.MAX+"）",
        "启用全部作品","暂停全部，保留作品","清除全部作品"};
    new AlertDialog.Builder(host).setTitle("自定义烟花库").setItems(actions,(dialog,k)->{
      if(k==0){if(room())edit();return;}
      if(k==1){
        if(!room())return;
        try{host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),PICK);}
        catch(ActivityNotFoundException e){toast("未找到图片选择器");}
        return;
      }
      if(k==2){manage();return;}
      ArtCollection now=collection(prefs);
      if(k==3){if(now.entries.isEmpty()){toast("请先添加作品");return;}now.all();save(now);return;}
      if(k==4){now.enabled=false;save(now);return;}
      new AlertDialog.Builder(host).setMessage("清除所有已存的文字与图片烟花？相册原图不会被删除。")
          .setNegativeButton("取消",null).setPositiveButton("清除",(d,i)->save(new ArtCollection())).show();
    }).show();
  }
  void manage(){
    ArtCollection c=collection(prefs);
    if(c.entries.isEmpty()){toast("还没有作品，先添加文字或图片吧");return;}
    String[] rows=new String[c.entries.size()];
    for(int i=0;i<rows.length;i++){
      ArtCollection.Entry e=c.entries.get(i);
      rows[i]=(i+1)+". "+(e.art.color?"图片 · ":"文字 · ")+e.label.replace('\n',' ')+" · "+e.seconds+" 秒"+(e.main?" · 主作品":"")+"   "+(e.enabled&&c.enabled?"混放中":e.enabled?"已选 · 暂停":"未混放");
    }
    new AlertDialog.Builder(host).setTitle("作品库").setItems(rows,(d,i)->work(i)).setNegativeButton("返回",null).show();
  }
  void work(int index){
    ArtCollection current=collection(prefs);
    if(index<0||index>=current.entries.size())return;
    ArtCollection.Entry item=current.entries.get(index);
    String type=item.art.color?"主图案":"主文字";
    String[] actions={"预览并启用",item.enabled?"暂不燃放":"启用此作品",
        "显示时长 · "+item.seconds+" 秒",item.main?"取消"+type:"设为"+type+"（持续显示）","删除此作品"};
    new AlertDialog.Builder(host).setTitle(item.label.replace('\n',' ')).setItems(actions,(d,k)->{
      if(k==0){
        host.previewFlower(41,host.currentOptions,item.art,()->{
          ArtCollection c=collection(prefs);
          if(index<c.entries.size()){c.set(index,true);save(c);}
        });
      }else if(k==1){
        ArtCollection c=collection(prefs);
        if(index<c.entries.size()){c.set(index,!c.entries.get(index).enabled);save(c);manage();}
      }else if(k==2){
        duration(index,item.seconds);
      }else if(k==3){
        ArtCollection c=collection(prefs);
        if(index<c.entries.size()){
          boolean on=!c.entries.get(index).main;
          c.main(index,on);
          if(save(c))toast(on?type+"会在画面上方持续动态显示":"已取消"+type);
          manage();
        }
      }else new AlertDialog.Builder(host).setMessage("删除这个作品？")
          .setNegativeButton("取消",null).setPositiveButton("删除",(dd,ii)->{
            ArtCollection c=collection(prefs);
            if(index<c.entries.size()){
              c.entries.remove(index);if(c.entries.isEmpty())c.enabled=false;
              if(save(c)&&!c.entries.isEmpty())manage();
            }
          }).show();
    }).show();
  }
  void duration(int index,int current){
    String[] values=new String[8];
    for(int i=0;i<values.length;i++)values[i]=(i+3)+" 秒"+(i==2?"（默认）":"");
    new AlertDialog.Builder(host).setTitle("混放显示时长")
        .setSingleChoiceItems(values,current-3,(d,k)->{
          ArtCollection c=collection(prefs);
          if(index<c.entries.size()){c.duration(index,k+3);save(c);}
          d.dismiss();manage();
        }).setNegativeButton("取消",null).show();
  }
  void edit(){
    EditText input=new EditText(host);
    input.setHint("例如  新年快乐");input.setMinLines(2);
    input.setText("");
    input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
    AlertDialog dialog=new AlertDialog.Builder(host).setTitle("文字烟花")
        .setMessage("最多两行，每行 6 个字。超过 6 个字会自动换行。")
        .setView(input).setPositiveButton("预览",null).setNegativeButton("取消",null).show();
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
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
    });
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
  void image(Uri uri){
    if(!"content".equals(uri.getScheme())){toast("请选择相册或文件中的图片");return;}
    toast("正在提取图案…");
    new Thread(()->{
      try{
        Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(host.getContentResolver(),uri),(decoder,info,src)->{
          int w=info.getSize().getWidth(),h=info.getSize().getHeight();
          double ratio=Math.min(1,192.0/Math.max(w,h));
          decoder.setTargetSize(Math.max(1,(int)Math.round(w*ratio)),Math.max(1,(int)Math.round(h*ratio)));
          decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
        int w=b.getWidth(),h=b.getHeight();int[] pixels=new int[w*h];
        b.getPixels(pixels,0,w,0,0,w,h);b.recycle();
        host.runOnUiThread(()->{
          if(host.isFinishing()||host.isDestroyed())return;
          new AlertDialog.Builder(host).setTitle("图片烟花")
              .setItems(new String[]{"智能简化 · 优先保留主体和关键线条","彩色图案 · 适合透明图标和插画","轮廓线条 · 适合对比明显的照片"},(d,k)->{
                try{preview(k==0?new Subject(pixels,w,h).simplify():SparkArt.sample(pixels,w,h,true,k==2),null);}
                catch(IllegalArgumentException ex){toast("未识别到清晰图案，请尝试彩色图案或换图");}
              }).show();
        });
      }catch(IOException|RuntimeException|OutOfMemoryError e){
        host.runOnUiThread(()->{if(!host.isDestroyed())toast("图片读取失败，请换一张较小的图片");});
      }
    },"SparkArtDecode").start();
  }
}
