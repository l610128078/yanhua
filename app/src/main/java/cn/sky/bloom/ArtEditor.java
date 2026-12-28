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
  static final String[] modes={"关闭","文字烟花","图片烟花","文字与图片轮放"};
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
    try{return SparkArt.read(Base64.decode(p.getString("art"+slot,""),Base64.NO_WRAP));}
    catch(IOException|IllegalArgumentException ex){return null;}
  }
  static SparkArt[] load(Context ctx){
    SharedPreferences p=ctx.getSharedPreferences("sparkArt",0);
    int mode=p.getInt("mode",0);
    if(mode==0)return null;
    SparkArt text=mode==2?null:get(p,1),image=mode==1?null:get(p,2);
    if(text!=null&&image!=null)return new SparkArt[]{text,image};
    if(text==null&&image==null)return null;
    return new SparkArt[]{text!=null?text:image};
  }
  void refresh(){
    int mode=prefs.getInt("mode",0);
    String value=modes[mode];
    if(mode!=0&&GroundShow.mode(host.currentOptions)==GroundShow.ONLY)value+=" · 仅地面时暂停";
    card.setText("自定义文字与图片　›\n"+value);
  }
  void toast(String s){Toast.makeText(host,s,Toast.LENGTH_LONG).show();}
  void select(int mode){
    prefs.edit().putInt("mode",mode).apply();refresh();
    if(mode!=0&&GroundShow.mode(host.currentOptions)==GroundShow.ONLY)
      toast("已保存。将燃放类型切换为地空同放或空中燃放后生效。");
  }
  void menu(){
    String caption=prefs.getString("caption","").replace('\n',' ');
    String[] actions={"输入文字","从相册选图","使用已存文字"+(caption.isEmpty()?"":" · "+caption),
        "使用已存图片","文字与图片轮放","关闭自定义，保留内容","清除文字和图片"};
    new AlertDialog.Builder(host).setTitle("自定义主花").setItems(actions,(dialog,k)->{
      if(k==0){edit();return;}
      if(k==1){
        try{host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),PICK);}
        catch(ActivityNotFoundException e){toast("未找到图片选择器");}
        return;
      }
      if(k==5){select(0);return;}
      if(k==6){
        new AlertDialog.Builder(host).setMessage("清除已存的文字和图片烟花？相册原图不会被删除。")
          .setNegativeButton("取消",null).setPositiveButton("清除",(d,i)->{prefs.edit().clear().apply();refresh();}).show();
        return;
      }
      SparkArt text=get(prefs,1),picture=get(prefs,2);
      if(k!=3&&text==null){toast("请先输入并保存文字");return;}
      if(k!=2&&picture==null){toast("请先选择并保存图片");return;}
      if(k==4){select(3);return;}
      host.previewFlower(41,host.currentOptions,k==2?text:picture,()->select(k-1));
    }).show();
  }
  void edit(){
    EditText input=new EditText(host);
    input.setHint("例如  新年快乐");input.setMinLines(2);
    input.setText(prefs.getString("caption",""));input.setSelection(input.length());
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
      int slot=art.color?2:1;
      try{
        SharedPreferences.Editor edit=prefs.edit().putString("art"+slot,Base64.encodeToString(art.bytes(),Base64.NO_WRAP));
        if(slot==1)edit.putString("caption",caption);
        edit.apply();select(slot);
      }catch(IOException ex){toast("保存失败，请重试");}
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
