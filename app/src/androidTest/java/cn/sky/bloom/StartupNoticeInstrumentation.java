package cn.sky.bloom;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/**
 * Runs the actual Main lifecycle, update check, banner timer and details UI
 * in the target app. Only the transport/trust fixture is substituted; the
 * synthetic signature is generated for this run, never published or trusted
 * by the production reader. No production endpoint, asset or installer.
 */
public final class StartupNoticeInstrumentation extends Instrumentation {
  private volatile Main main;
  private volatile Options options;
  private volatile Probe probe;
  private int checks;
  private Context app;

  static final class Probe implements Updates.Reader {
    final AtomicInteger calls=new AtomicInteger(), manifests=new AtomicInteger(), assets=new AtomicInteger();
    final AtomicInteger completed=new AtomicInteger();
    final CountDownLatch gate;
    final KeyPair key;
    final byte[] signed;final boolean beta;
    Probe(boolean blocked)throws Exception{this(blocked,false);}
    Probe(boolean blocked,boolean beta) throws Exception {
      this(blocked,beta,99,beta?"1.14.99-beta.1":"1.14.99");
    }
    Probe(boolean blocked,boolean beta,long code,String name) throws Exception {
      this.beta=beta;
      gate=new CountDownLatch(blocked?1:0);
      KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA");
      generator.initialize(2048);key=generator.generateKeyPair();
      String sha=Release.digest("fixture only, no APK".getBytes(StandardCharsets.UTF_8));
      String properties="versionCode="+code+"\nversionName="+name+"\nnotes=仅限隔离验收\nsha256="+sha+"\n";
      Release unsigned=new Release(properties);
      Signature signer=Signature.getInstance("SHA256withRSA");
      signer.initSign(key.getPrivate());signer.update(unsigned.signingBytes());
      signed=(properties+"signature="+Base64.getEncoder().encodeToString(signer.sign())+"\n").getBytes(StandardCharsets.UTF_8);
    }
    @Override public Release read(Context context) throws IOException {
      boolean betaAtStart=Updates.betaEnabled(context);
      calls.incrementAndGet();
      try{
        if(!gate.await(90,TimeUnit.SECONDS))throw new IOException("Fixture not released");
        Release r=UpdateNetwork.check((route,isManifest)->{
          if(!isManifest){assets.incrementAndGet();throw new IOException("No APK during notice check");}
          manifests.incrementAndGet();
          if(route.beta!=beta)throw new IOException("No fixture for this channel");
          return new UpdateNetwork.Response(new ByteArrayInputStream(signed),signed.length,()->{});
        },key.getPublic(),Updates.installed(context).getLongVersionCode(),betaAtStart);
        completed.incrementAndGet();return r;
      }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}
    }
  }

  @Override public void onCreate(Bundle args){super.onCreate(args);start();}
  @Override public Activity newActivity(ClassLoader loader,String className,Intent intent)
      throws InstantiationException,IllegalAccessException,ClassNotFoundException {
    Activity a=super.newActivity(loader,className,intent);
    if(a instanceof Main){
      Main m=(Main)a;
      // Instance-only seam; the production constructor still uses Updates.read.
      m.startupReader=probe;main=m;
    }else if(a instanceof Options)options=(Options)a;
    return a;
  }

  private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
  private boolean ui(BooleanSupplier condition){
    AtomicReference<Boolean> result=new AtomicReference<>(false);
    AtomicReference<Throwable> failure=new AtomicReference<>();
    runOnMainSync(()->{try{result.set(condition.getAsBoolean());}catch(Throwable e){failure.set(e);}});
    if(failure.get()!=null)throw new AssertionError("UI check failed",failure.get());
    return result.get();
  }
  private void await(BooleanSupplier condition,long timeout,String message){
    long until=SystemClock.uptimeMillis()+timeout;
    while(SystemClock.uptimeMillis()<until){
      if(condition.getAsBoolean())return;
      SystemClock.sleep(40);
    }
    throw new AssertionError(message);
  }
  private boolean focused(Main m){return ui(()->m!=null&&m.resumed&&m.hasWindowFocus());}
  private boolean visible(Main m){return ui(()->m!=null&&m.strip!=null&&m.strip.isShown()&&m.strip.getVisibility()==View.VISIBLE);}
  private boolean textInTree(AccessibilityNodeInfo n,String expected){
    if(n==null)return false;
    try{
      if(n.getText()!=null&&n.getText().toString().contains(expected))return true;
      for(int i=0;i<n.getChildCount();i++)if(textInTree(n.getChild(i),expected))return true;
      return false;
    }finally{n.recycle();}
  }
  private boolean windowText(String text){return textInTree(getUiAutomation().getRootInActiveWindow(),text);}
  private Main launch(Probe p){
    probe=p;main=null;
    Intent intent=new Intent(app,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
    Main m=(Main)startActivitySync(intent);
    await(()->focused(m),20000,"Main did not gain focus");
    return m;
  }
  // Main destruction only schedules Session.shutdown on SkyCamera. Wait for
  // the actual worker(s) to terminate, not just the Activity/idle UI queue,
  // before starting another independent EGL fixture. Includes workers from
  // earlier Activity recreations; a leaked worker is a test failure.
  private void awaitCameraWorkers(){
    final long deadline=SystemClock.uptimeMillis()+15000;
    for(;;){
      Thread active=null;
      for(Thread worker:Thread.getAllStackTraces().keySet())
        if("SkyCamera".equals(worker.getName())&&worker.isAlive()){active=worker;break;}
      if(active==null)return;
      long remaining=deadline-SystemClock.uptimeMillis();
      if(remaining<=0)throw new AssertionError("SkyCamera worker did not terminate: "+active.getState());
      try{active.join(remaining);}
      catch(InterruptedException e){Thread.currentThread().interrupt();throw new AssertionError("Interrupted waiting for SkyCamera worker",e);}
    }
  }
  private void finishMain(Main m){
    runOnMainSync(m::finish);
    await(()->ui(m::isDestroyed),20000,"Main was not destroyed");
    waitForIdleSync();
    stage("await-camera-workers");
    awaitCameraWorkers();
  }
  private void noDownload(Probe p,String stage){
    require(!Updates.downloading.get(),stage+": downloader started unexpectedly");
    require(p.assets.get()==0,stage+": APK route opened");
    File[] files=UpdateFileProvider.directory(app).listFiles();
    require(files==null||files.length==0,stage+": unexpected APK or partial in cache");
  }
  @Override public boolean onException(Object obj,Throwable failure){
    android.util.Log.e("SkyBloom","Activity or main thread failure",failure);
    return super.onException(obj,failure);
  }
  private void stage(String message){
    Bundle progress=new Bundle();progress.putString("stream","\nInspect "+message+"\n");sendStatus(0,progress);
  }
  private void pass(String message){checks++;Bundle status=new Bundle();status.putString("stream","\nPASS "+message+"\n");sendStatus(0,status);}

  private boolean clickText(AccessibilityNodeInfo n,String expected){
    if(n==null)return false;
    try{
      if(n.getText()!=null&&n.getText().toString().equals(expected)){
        if(n.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
        AccessibilityNodeInfo parent=n.getParent();
        if(parent!=null)try{
          if(parent.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
        }finally{parent.recycle();}
      }
      for(int i=0;i<n.getChildCount();i++)if(clickText(n.getChild(i),expected))return true;
      return false;
    }finally{n.recycle();}
  }
  private void click(String expected){
    await(()->clickText(getUiAutomation().getRootInActiveWindow(),expected),8000,"Cannot click "+expected);
  }
  private boolean scrollForward(AccessibilityNodeInfo n){
    if(n==null)return false;
    try{
      if(n.isScrollable()&&n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))return true;
      for(int i=0;i<n.getChildCount();i++)if(scrollForward(n.getChild(i)))return true;
      return false;
    }finally{n.recycle();}
  }
  private void clickWorkOption(String text){
    for(int i=0;i<8;i++){
      if(clickText(getUiAutomation().getRootInActiveWindow(),text))return;
      scrollForward(getUiAutomation().getRootInActiveWindow());SystemClock.sleep(180);
    }
    click(text);
  }
  private boolean progress(AccessibilityNodeInfo n,String prefix,float value){
    if(n==null)return false;
    try{
      if(n.getContentDescription()!=null&&n.getContentDescription().toString().startsWith(prefix)){
        Bundle args=new Bundle();args.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,value);
        if(n.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),args))return true;
      }
      for(int i=0;i<n.getChildCount();i++)if(progress(n.getChild(i),prefix,value))return true;
      return false;
    }finally{n.recycle();}
  }
  private void artDistanceSettings(Options o){
    runOnMainSync(()->o.openSettingsPage(SettingSections.SHOW,0));
    actionOnDescription("自定义作品距离，当前：",AccessibilityNodeInfo.ACTION_CLICK);
    click("自定义范围");
    await(()->progress(getUiAutomation().getRootInActiveWindow(),"最近距离",20),8000,"Set minimum distance");
    await(()->progress(getUiAutomation().getRootInActiveWindow(),"最远距离",10),8000,"Set maximum distance");
    await(()->windowText("最近距离 · 300 米")&&windowText("最远距离 · 300 米"),8000,"Crossing sliders must remain ordered");
    click("确定");
    await(()->ArtDistance.enabled(Options.load(o))&&ArtDistance.min(Options.load(o))==300&&ArtDistance.max(Options.load(o))==300,8000,"Range not persisted");
    actionOnDescription("自定义作品距离，当前：",AccessibilityNodeInfo.ACTION_CLICK);
    click("自动");click("取消");
    require(ArtDistance.enabled(Options.load(o)),"Cancel changed persistent distance");
    actionOnDescription("自定义作品距离，当前：",AccessibilityNodeInfo.ACTION_CLICK);
    click("自动");click("确定");
    await(()->!ArtDistance.enabled(Options.load(o)),8000,"Automatic restore");
  }
  private boolean descriptionAction(AccessibilityNodeInfo n,String prefix,int action){
    if(n==null)return false;
    try{
      if(n.getContentDescription()!=null&&n.getContentDescription().toString().startsWith(prefix)&&n.performAction(action))return true;
      for(int i=0;i<n.getChildCount();i++)if(descriptionAction(n.getChild(i),prefix,action))return true;
      return false;
    }finally{n.recycle();}
  }
  private void actionOnDescription(String prefix,int action){
    await(()->descriptionAction(getUiAutomation().getRootInActiveWindow(),prefix,action),8000,"Cannot act on "+prefix);
  }
  private View findDescription(View v,String prefix){
    if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith(prefix))return v;
    if(v instanceof android.view.ViewGroup){
      android.view.ViewGroup g=(android.view.ViewGroup)v;
      for(int i=0;i<g.getChildCount();i++){View found=findDescription(g.getChildAt(i),prefix);if(found!=null)return found;}
    }
    return null;
  }
  private void trailSetting(Options o,String label,String option,int key,int value){
    stage(label);
    runOnMainSync(()->{
      View card=findDescription(o.settingsPages[key>=GiantShow.KEY&&key<=GiantShow.SPARKS?SettingSections.GIANT:SettingSections.AIR],label+"，当前：");
      require(card!=null&&card.getVisibility()==View.VISIBLE,"Missing actual setting "+label);
      card.requestRectangleOnScreen(new android.graphics.Rect(0,0,card.getWidth(),card.getHeight()),true);
    });
    actionOnDescription(label+"，当前：",AccessibilityNodeInfo.ACTION_CLICK);
    click(option);
    await(()->Options.load(o)[key]==value,8000,"Setting not saved "+label);
  }
  private void cinematicSettings(Options o){
    int[] before=Options.load(o);
    runOnMainSync(()->o.openSettingsPage(SettingSections.AIR,0));
    actionOnDescription("画面风格，当前：",AccessibilityNodeInfo.ACTION_CLICK);
    click("电影化");
    await(()->CinematicStyle.enabled(Options.load(o)),8000,"Cinematic setting not persisted");
    actionOnDescription("电影化配色，当前：",AccessibilityNodeInfo.ACTION_CLICK);
    click("冰晶银蓝");
    await(()->Options.load(o)[CinematicStyle.PALETTE]==CinematicPalette.ICE_BLUE.id,8000,"Independent palette not persisted");
    int[] current=Options.load(o);
    for(int k=0;k<ArtDistance.SIZE;k++)require(current[k]==before[k],"Cinema changed legacy setting "+k);
    actionOnDescription("电影化配色，当前：",AccessibilityNodeInfo.ACTION_CLICK);click("原配色");
    actionOnDescription("画面风格，当前：",AccessibilityNodeInfo.ACTION_CLICK);click("原版");
    await(()->!CinematicStyle.enabled(Options.load(o))&&Options.load(o)[CinematicStyle.PALETTE]==0,8000,"Legacy visual restore");
  }
  private void trailSettings(Options o){
    require(Options.def.length==Show.ASCENT_COLOR_KEY+1&&Options.labels.length==Options.def.length&&Options.choices.length==Options.def.length,"All settings arrays align");
    runOnMainSync(()->o.openSettingsPage(SettingSections.AIR,0));
    trailSetting(o,"拖尾密度","极密",Show.TRAIL_DENSITY_KEY,4);
    trailSetting(o,"升空尾迹长度","特长",Show.ASCENT_LENGTH_KEY,4);
    trailSetting(o,"升空尾迹粗细","粗亮",Show.ASCENT_WIDTH_KEY,3);
    trailSetting(o,"升空尾迹密度","较少",Show.ASCENT_DENSITY_KEY,1);
    trailSetting(o,"升空轨迹比例","50%",Show.ASCENT_RATIO_KEY,2);
    int[] before=Options.load(o);
    require(before[Show.ASCENT_COLOR_KEY]==Show.ASCENT_ORIGINAL,"Legacy default ascent color");
    trailSetting(o,"升空尾迹颜色","每发随机色",Show.ASCENT_COLOR_KEY,Show.ASCENT_RANDOM);
    trailSetting(o,"升空尾迹颜色","跟随烟花颜色",Show.ASCENT_COLOR_KEY,Show.ASCENT_FOLLOW);
    int[] saved=Options.load(o);
    for(int i=0;i<Show.ASCENT_COLOR_KEY;i++)require(saved[i]==before[i],"Color control changed existing setting "+i);
    require(saved[49]==4&&saved[50]==4&&saved[51]==3&&saved[52]==1&&saved[53]==2,"Settings don't overwrite each other");
    trailSetting(o,"升空尾迹颜色","原版",Show.ASCENT_COLOR_KEY,Show.ASCENT_ORIGINAL);
  }
  private void giantSettings(Options o){
    int[] before=Options.load(o);
    runOnMainSync(()->o.openSettingsPage(SettingSections.GIANT,0));
    actionOnDescription("巨型单发，当前：",AccessibilityNodeInfo.ACTION_CLICK);
    actionOnDescription("金丝大菊，未选",AccessibilityNodeInfo.ACTION_LONG_CLICK);
    await(()->windowText("金丝大菊 · 动态预览"),8000,"Giant long press preview");
    click("返回选择");
    actionOnDescription("金丝大菊，未选",AccessibilityNodeInfo.ACTION_CLICK);
    await(()->GiantShow.kind(Options.load(o))==1,8000,"Giant saved");
    actionOnDescription("巨型规格，当前：",AccessibilityNodeInfo.ACTION_CLICK);
    click("超巨型 · 虚拟");
    await(()->GiantShow.size(Options.load(o))==2,8000,"Giant size saved");
    trailSetting(o,"巨型燃放方式","混放 · 只加入一发",GiantShow.MODE,1);
    trailSetting(o,"巨型配色","冰蓝",GiantShow.COLOR,3);
    require(GiantShow.mixed(Options.load(o)),"Mixed settings were lost");
    runOnMainSync(()->o.openSettingsPage(SettingSections.GIANT,0));
    actionOnDescription("巨型单发，当前：",AccessibilityNodeInfo.ACTION_CLICK);
    click("多种巨型混合  ›");
    click("同时齐放");
    click("加入普通编排");
    click("赤金大菊");
    click("应用所选 · 2 种");
    await(()->GiantShow.pool(Options.load(o))==3&&GiantShow.mode(Options.load(o))==5,8000,"Giant mix and mode not saved");
    require(GiantShow.simultaneous(Options.load(o)),"Simultaneous selection lost");
    trailSetting(o,"巨型多选方式","随机轮放",GiantShow.LAYOUT,0);
    trailSetting(o,"巨型多选方式","同时齐放",GiantShow.LAYOUT,1);
    trailSetting(o,"爆开火星密度","密集 · 150%",GiantShow.SPARKS,3);
    trailSetting(o,"巨型发射间隔","确定",GiantShow.GAP,8);
    trailSetting(o,"巨型观看距离","确定",GiantShow.RANGE,0);
    runOnMainSync(()->o.openSettingsPage(SettingSections.GIANT,0));
    actionOnDescription("巨型单发，当前：",AccessibilityNodeInfo.ACTION_CLICK);
    actionOnDescription("关闭 · 普通烟花，未选",AccessibilityNodeInfo.ACTION_CLICK);
    await(()->!GiantShow.active(Options.load(o)),8000,"Return ordinary mode");
    int[] after=Options.load(o);for(int k=0;k<GiantShow.KEY;k++)require(before[k]==after[k],"Giant overwrote ordinary setting "+k);
  }
  private View findTextView(View v,String name){
    if(v instanceof android.widget.TextView&&((android.widget.TextView)v).getText().toString().equals(name))return v;
    if(v instanceof android.view.ViewGroup){
      android.view.ViewGroup g=(android.view.ViewGroup)v;
      for(int i=0;i<g.getChildCount();i++){View found=findTextView(g.getChildAt(i),name);if(found!=null)return found;}
    }
    return null;
  }
  private void scrollAboutTo(Options o,String name){
    runOnMainSync(()->{
      View item=findTextView(o.settingsPages[SettingSections.ABOUT],name);
      require(item!=null,"Missing setting "+name);
      item.requestRectangleOnScreen(new android.graphics.Rect(0,0,item.getWidth(),item.getHeight()),true);
    });
  }
  private void history(Options o)throws Exception{
    runOnMainSync(()->o.openSettingsPage(SettingSections.ABOUT,0));
    scrollAboutTo(o,"本次更新日志");click("本次更新日志");
    await(()->windowText("当前安装版本 v"+Updates.installed(app).versionName)&&windowText("接收测试版更新")&&windowText("同代同内部版本号"),8000,"Current actual version notes absent");
    click("‹ 返回");
    scrollAboutTo(o,"历史版本更新日志");click("历史版本更新日志");
    String prior="v1.14.20";
    await(()->windowText(prior),8000,"Prior version is not first visible");
    actionOnDescription(prior+"，展开更新内容",AccessibilityNodeInfo.ACTION_CLICK);
    await(()->windowText("升空尾迹颜色")&&windowText("跟随即将绽放"),8000,"Previous release must expand");
    await(()->enterText(getUiAutomation().getRootInActiveWindow(),"v1.14.18"),8000,"Cannot filter distance release");
    await(()->windowText("共 1 个历史版本")&&windowText("v1.14.18"),8000,"Exact distance release filter");
    actionOnDescription("v1.14.18，展开更新内容",AccessibilityNodeInfo.ACTION_CLICK);
    await(()->windowText("观看距离范围")&&windowText("360° 环绕"),8000,"Distance release must expand");
    await(()->enterText(getUiAutomation().getRootInActiveWindow(),"v1.14.16"),8000,"Cannot filter historical stable release");
    await(()->windowText("共 1 个历史版本")&&windowText("v1.14.16"),8000,"Exact historical stable version filter");
    actionOnDescription("v1.14.16，展开更新内容",AccessibilityNodeInfo.ACTION_CLICK);
    await(()->windowText("三羊开泰"),8000,"Previous 1.14.16 release must expand");
    await(()->enterText(getUiAutomation().getRootInActiveWindow(),"v1.14.3"),8000,"Cannot filter history");
    await(()->windowText("共 1 个历史版本")&&windowText("v1.14.3"),8000,"Exact version filter");
    actionOnDescription("v1.14.3，展开更新内容",AccessibilityNodeInfo.ACTION_CLICK);
    await(()->windowText("每份自定义作品独立设置"),8000,"Expanded previous notes absent");
    click("‹ 返回");
    try(java.io.InputStreamReader reader=new java.io.InputStreamReader(app.getAssets().open(ReleaseHistory.ASSET),StandardCharsets.UTF_8)){
      java.util.List<ReleaseHistory.Entry> records=ReleaseHistory.read(reader);
      long current=Updates.installed(app).getLongVersionCode();
      require(ReleaseHistory.current(records,current)!=null&&ReleaseHistory.previous(records,current).get(0).code==53&&ReleaseHistory.previous(records,current).get(1).code==52&&ReleaseHistory.previous(records,current).get(2).code==51&&records.get(records.size()-1).code==1,"Packaged full history through 1.0");
    }
  }
  private boolean enterText(AccessibilityNodeInfo n,String value){
    if(n==null)return false;
    try{
      if(n.isEditable()){
        Bundle args=new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);
        if(n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args))return true;
      }
      for(int i=0;i<n.getChildCount();i++)if(enterText(n.getChild(i),value))return true;
      return false;
    }finally{n.recycle();}
  }
  private SparkArt syntheticArt(boolean picture){
    SparkArt a=new SparkArt(80,picture);
    for(int i=0;i<a.rgb.length;i++){
      a.x[i]=-.8f+1.6f*(i%10)/9;a.y[i]=-.6f+1.2f*(i/10)/7;
      a.rgb[i]=picture?(i%2==0?0xff2200:0x11ff00):0xffffff;
    }
    return a;
  }
  private void gridAlignment(Options o){
    AtomicReference<Throwable> failure=new AtomicReference<>();
    runOnMainSync(()->{try{
      ArtCollection fixture=new ArtCollection();
      fixture.add("新年快乐",syntheticArt(false));
      fixture.add("一份更长的测试文字烟花",syntheticArt(false));
      fixture.main(0,true);fixture.azimuth(0,1);fixture.azimuth(1,2);
      for(int width:new int[]{320,600}){
        int cols=ScreenLayout.flowerColumns(width);
        ArtEditor.TileRow row=o.editor.tileRow();
        ArtEditor.Tile a=o.editor.new Tile(0,fixture.entries.get(0)),b=o.editor.new Tile(1,fixture.entries.get(1));
        row.addTile(a);row.addTile(b);
        for(int j=2;j<cols;j++)row.addView(new View(o),o.editor.tileParams());
        a.paint(fixture);b.paint(fixture);
        // Test the real layout classes at two row widths and 1.5x text size.
        for(int scale=0;scale<2;scale++){
          if(scale==1)for(ArtEditor.Tile tile:new ArtEditor.Tile[]{a,b})
            for(android.widget.TextView v:new android.widget.TextView[]{tile.title,tile.detail,tile.settings})
              v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,v.getTextSize()*1.5f);
          for(int state=0;state<3;state++){
            if(state==0){fixture.main(0,true);fixture.enabled=true;fixture.set(0,true);}
            if(state==1){fixture.main(1,true);fixture.enabled=false;}
            if(state==2){fixture.enabled=true;fixture.set(0,false);fixture.main(1,false);}
            a.paint(fixture);b.paint(fixture);
            row.measure(View.MeasureSpec.makeMeasureSpec(o.dp(width),View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            row.layout(0,0,row.getMeasuredWidth(),row.getMeasuredHeight());
            require(a.view.getTop()==b.view.getTop()&&a.view.getBottom()==b.view.getBottom(),"Tile row heights differ");
            require(a.title.getTop()==b.title.getTop()&&a.title.getBottom()==b.title.getBottom(),"Title rows differ");
            require(a.detail.getTop()==b.detail.getTop()&&a.detail.getBottom()==b.detail.getBottom(),"Status rows differ");
            require(a.settings.getTop()==b.settings.getTop()&&a.settings.getBottom()==b.settings.getBottom(),"Settings buttons are not aligned");
            require(a.settings.getHeight()>=o.dp(48)&&b.settings.getHeight()>=o.dp(48),"Settings touch target shrank");
            require(a.detail.getHeight()>=a.detail.getLayout().getHeight()+a.detail.getCompoundPaddingTop()+a.detail.getCompoundPaddingBottom()
                &&b.detail.getHeight()>=b.detail.getLayout().getHeight()+b.detail.getCompoundPaddingTop()+b.detail.getCompoundPaddingBottom(),
                "Status content clipped width="+width+" scale="+scale+" state="+state+" a="+a.detail.getHeight()+"/"+a.detail.getLayout().getHeight()+" b="+b.detail.getHeight()+"/"+b.detail.getLayout().getHeight());
          }
        }
      }
    }catch(Throwable error){failure.set(error);}});
    if(failure.get()!=null)throw new AssertionError("Grid alignment",failure.get());
  }
  private void artLibrary() throws Exception {
    android.content.SharedPreferences p=app.getSharedPreferences("sparkArt",0);
    // This is a disposable emulator: seed genuine old schema using synthesized points,
    // never use a real picture or data from the user's phone.
    require(p.edit().clear().putInt("mode",3).putString("caption","OLD")
        .putString("art1",android.util.Base64.encodeToString(syntheticArt(false).bytes(),android.util.Base64.NO_WRAP))
        .putString("art2",android.util.Base64.encodeToString(syntheticArt(true).bytes(),android.util.Base64.NO_WRAP))
        .commit(),"seed legacy catalog");
    Options o=(Options)startActivitySync(new Intent(app,Options.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
    await(()->ui(o::hasWindowFocus),15000,"Options did not gain focus");
    require(ArtEditor.collection(p).entries.size()==2&&ArtEditor.collection(p).activeCount()==2,"legacy two works visible");
    runOnMainSync(()->{o.openSettingsPage(SettingSections.SHOW,0);o.editor.card.performClick();});
    click("添加文字");
    await(()->enterText(getUiAutomation().getRootInActiveWindow(),"HELLO"),8000,"Text editor unavailable");
    click("预览");
    click("保存并启用");
    await(()->ArtEditor.collection(p).entries.size()==3,10000,"Text must append, not replace");
    require(ArtEditor.collection(p).activeCount()==3,"all three works enabled");
    runOnMainSync(()->o.editor.preview(syntheticArt(true),null));
    click("保存并启用");
    await(()->ArtEditor.collection(p).entries.size()==4,10000,"Image must append, not replace");
    ArtCollection c=ArtEditor.collection(p);
    int images=0,texts=0;
    for(ArtCollection.Entry e:c.entries)if(e.art.color)images++;else texts++;
    require(texts==2&&images==2&&c.activeCount()==4,"two texts and two pictures coexist");
    gridAlignment(o);
    // Real grid tile actions: tap toggles only one work; long press previews
    // without changing selection; direct per-work settings are accessible.
    actionOnDescription("OLD，已选",AccessibilityNodeInfo.ACTION_CLICK);
    await(()->ArtEditor.collection(p).activeCount()==3,8000,"Grid tap did not toggle one work");
    actionOnDescription("OLD，未选",AccessibilityNodeInfo.ACTION_CLICK);
    await(()->ArtEditor.collection(p).activeCount()==4,8000,"Grid re-enable missing");
    actionOnDescription("OLD，已选",AccessibilityNodeInfo.ACTION_LONG_CLICK);
    await(()->windowText("动态预览"),8000,"Grid long press did not open preview");
    click("返回选择");
    require(ArtEditor.collection(p).activeCount()==4,"Preview changed selection");
    // Check manual cropping reaches the actual live preview without auto-saving.
    int[] sample=new int[96*96];for(int y=22;y<74;y++)for(int x=20;x<76;x++)sample[y*96+x]=0xffff3366;
    runOnMainSync(()->o.editor.imageModes(sample,96,96));
    await(()->windowText("智能简化")&&windowText("轮廓线条"),8000,"Image modes missing");
    click("取消");
    runOnMainSync(()->o.editor.crop(sample,96,96));click("智能提取");
    await(()->windowText("动态预览"),8000,"Crop did not open preview");click("取消");
    require(ArtEditor.collection(p).entries.size()==4,"Crop preview must not auto-save");
    actionOnDescription("设置作品 OLD",AccessibilityNodeInfo.ACTION_CLICK);
    await(()->windowText("混放显示时长 · 5 秒"),8000,"Inline duration missing");
    click("8 秒");
    await(()->windowText("混放显示时长 · 8 秒"),8000,"Duration summary stale");
    await(()->ArtEditor.collection(p).entries.get(0).seconds==8,8000,"Per-work duration did not persist");
    require(ArtEditor.collection(p).entries.get(2).seconds==5,"Duration leaked to other work");
    clickWorkOption("360° 环绕");
    await(()->ArtEditor.collection(p).entries.get(0).azimuth==ArtDistance.CIRCLE,8000,"Work circle setting not saved");
    sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);runOnMainSync(()->o.editor.work(1));
    clickWorkOption("不环绕");
    await(()->ArtEditor.collection(p).entries.get(1).azimuth==ArtDistance.FRONT,8000,"Independent front setting not saved");
    require(ArtEditor.collection(p).entries.get(0).azimuth==ArtDistance.CIRCLE,"Work direction leaked");
    sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
    runOnMainSync(()->o.editor.work(0));
    clickWorkOption("设为主文字（持续显示）");
    await(()->ArtEditor.collection(p).main(false)!=null,8000,"Main text not saved");
    sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
    runOnMainSync(()->o.editor.work(1));
    clickWorkOption("设为主图案（持续显示）");
    await(()->ArtEditor.collection(p).main(true)!=null,8000,"Main picture not saved");
    require(ArtEditor.collection(p).main(false).seconds==8,"Main text selection lost");
    sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
    runOnMainSync(()->o.editor.work(2));
    clickWorkOption("设为主文字（持续显示）");
    await(()->ArtEditor.collection(p).entries.get(2).main,8000,"New main text not selected");
    require(!ArtEditor.collection(p).entries.get(0).main&&ArtEditor.collection(p).entries.get(1).main,"Only one main per kind");
    sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
    runOnMainSync(()->o.editor.work(0));
    click("退出普通混放");
    await(()->ArtEditor.collection(p).activeCount()==3,8000,"Single work disable did not apply");
    sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
    require(ArtEditor.collection(p).entries.size()==4,"Disable must not delete");
    runOnMainSync(()->o.editor.work(0));
    clickWorkOption("删除此作品");click("取消");
    await(()->windowText("作品设置"),8000,"Cancel should return to editor");
    require(ArtEditor.collection(p).entries.size()==4,"Cancel deleted work");
    click("完成");
    runOnMainSync(()->o.editor.menu());
    click("暂停全部，保留作品");
    await(()->ArtEditor.load(app)==null,8000,"Global pause not applied");
    require(ArtEditor.collection(p).entries.size()==4,"Pause lost works");
    runOnMainSync(()->o.editor.menu());
    click("恢复暂停前的选择");
    await(()->ArtEditor.collection(p).activeCount()==3,8000,"Restore prior selection only");
    require(!ArtEditor.collection(p).entries.get(0).enabled&&ArtEditor.collection(p).main(false)!=null,"Restore lost main or re-enabled disabled work");
    click("启用全部作品");
    await(()->ArtEditor.collection(p).activeCount()==4,8000,"Enable all did not apply");
    runOnMainSync(o::finish);
    await(()->ui(o::isDestroyed),15000,"Options did not close");
    Options reopened=(Options)startActivitySync(new Intent(app,Options.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
    await(()->ui(reopened::hasWindowFocus),15000,"Reopen Options");
    require(ArtEditor.load(app).length==4,"Works do not survive reopening");
    ArtCollection saved=ArtEditor.collection(p);
    require(saved.entries.get(0).seconds==8&&saved.entries.get(2).main&&saved.entries.get(1).main,
        "Duration or persistent main roles do not survive reopening");
    require(saved.entries.get(0).azimuth==ArtDistance.CIRCLE&&saved.entries.get(1).azimuth==ArtDistance.FRONT,"Directions do not survive reopening");
    stage("artDistanceSettings");artDistanceSettings(reopened);
    stage("cinematicSettings"); cinematicSettings(reopened);
    stage("trailSettings"); trailSettings(reopened);
    stage("giantSettings"); giantSettings(reopened);
    stage("history"); history(reopened);
    runOnMainSync(reopened::finish);
    await(()->ui(reopened::isDestroyed),15000,"Reopened Options did not close");
    waitForIdleSync();
    require(p.contains(ArtEditor.CATALOG),"New storage was not persisted");
  }


  private void rejectedProviderRead(android.content.ContentResolver resolver,android.net.Uri uri,String mode)throws Exception{
    try(android.os.ParcelFileDescriptor file=resolver.openFileDescriptor(uri,mode)){
      throw new AssertionError("Installer provider accepted forbidden path/mode: "+uri+" "+mode);
    }catch(java.io.FileNotFoundException expected){ }
  }
  private void rejectedProviderPath(android.content.ContentResolver resolver,android.net.Uri uri)throws Exception{
    try(android.database.Cursor cursor=resolver.query(uri,null,null,null,null)){
      require(cursor==null,"Installer provider returned a forbidden file: "+uri);
    }
    rejectedProviderRead(resolver,uri,"r");
  }
  private void updateFileProvider()throws Exception{
    // Actual target-app ContentResolver/ContentProvider IPC contract. These are
    // synthetically created payloads, not installable APKs or real user downloads.
    File dir=UpdateFileProvider.directory(app);
    boolean madeDirectory=!dir.exists();
    java.util.List<File> owned=new java.util.ArrayList<>();
    byte[] payload="synthetic provider fixture, no APK content".getBytes(StandardCharsets.UTF_8);
    String[] allowed={"SkyBloom-654321.987654.1.apk","SkyBloom-654321.987654.1-beta.7.apk"};
    String[] forbidden={"SkyBloom-654321.987654-beta.0.apk","SkyBloom-654321.987654-beta.01.apk",
        "SkyBloom-654321.987654-beta.1234567.apk","SkyBloom-654321.987654-beta.apk",
        "SkyBloom-654321.987654-beta.7-extra.apk","partial-SkyBloom-654321.987654.1-beta.7.apk",
        "SkyBloom-654321.987654.1-beta.7.apk.part","SkyBloom-654321.apk"};
    android.content.ContentResolver resolver=app.getContentResolver();
    try{
      require(!madeDirectory||dir.mkdir(),"Cannot create synthetic update fixture directory");
      require(dir.isDirectory(),"Update fixture directory unavailable");
      // Forbidden filenames exist too: a missing-file check cannot mask a weak filename gate.
      for(String[] names:new String[][]{allowed,forbidden})for(String name:names){
        File file=new File(dir,name);
        require(file.createNewFile(),"Refuse to overwrite a pre-existing fixture/download");
        owned.add(file);
        try(java.io.FileOutputStream stream=new java.io.FileOutputStream(file)){stream.write(payload);}
      }
      for(String name:allowed){
        android.net.Uri uri=UpdateFileProvider.uri(new File(dir,name));
        require(UpdateFileProvider.MIME.equals(resolver.getType(uri)),"Incorrect installer MIME");
        try(android.database.Cursor cursor=resolver.query(uri,null,null,null,null)){
          require(cursor!=null&&cursor.getCount()==1&&cursor.moveToFirst(),"Valid installer file not queryable");
          require(name.equals(cursor.getString(cursor.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME))),
              "Installer display name mismatch");
          require(cursor.getLong(cursor.getColumnIndexOrThrow(android.provider.OpenableColumns.SIZE))==payload.length,
              "Installer size mismatch");
        }
        try(android.os.ParcelFileDescriptor file=resolver.openFileDescriptor(uri,"r")){
          require(file!=null&&file.getStatSize()==payload.length,"Installer cannot open valid stable/beta file descriptor");
        }
        try(java.io.InputStream stream=resolver.openInputStream(uri)){
          require(stream!=null,"Installer cannot read valid stable/beta file");
          for(byte value:payload)require(stream.read()==(value&255),"Installer payload byte mismatch");
          require(stream.read()==-1,"Unexpected trailing installer payload");
        }
        for(String mode:new String[]{"w","rw","rwt","wa"})rejectedProviderRead(resolver,uri,mode);
        require(new File(dir,name).length()==payload.length,"Read-only provider modified fixture");
      }
      for(String name:forbidden)rejectedProviderPath(resolver,UpdateFileProvider.uri(new File(dir,name)));
      String base="content://"+UpdateFileProvider.AUTHORITY+"/", good=allowed[1];
      // These traversal spellings refer to an existing synthetic file if the path were naively resolved.
      for(String path:new String[]{"../verified-updates/"+good,"%2e%2e%2fverified-updates%2f"+good,
          "%2F"+good,"sub/"+good,good+"/nested",good+"?unexpected=1",good+"#unexpected"})
        rejectedProviderPath(resolver,android.net.Uri.parse(base+path));
    }finally{
      boolean clean=true;
      for(File file:owned)if(file.exists()&&!file.delete())clean=false;
      if(madeDirectory&&dir.exists()){
        File[] remaining=dir.listFiles();
        if(remaining==null||remaining.length!=0||!dir.delete())clean=false;
      }
      require(clean,"Synthetic update fixture cleanup failed");
    }
  }

  @Override public void onStart(){
    Bundle report=new Bundle();
    try{
      app=getTargetContext().getApplicationContext();
      stage("ordinary AR MP4 VFR tail: 33/300/600 ms native controls");
      MovieTailInstrumented.run(this);
      require("cn.sky.bloom".equals(app.getPackageName()),"Expected normal application id, not review APK");
      require(Updates.installed(app).getLongVersionCode()==54&&"1.14.21".equals(Updates.installed(app).versionName),"Expected stable candidate 1.14.21 / code 54");
      stage("updateFileProvider"); updateFileProvider();
      // Isolate the update flow from the separate first-run show. This is
      // an existing local preference in a disposable emulator install.
      require(app.getSharedPreferences("show",0).edit().putBoolean(Opening.SEEN,true)
          .putBoolean(Opening.REPLAY,false).commit(),"Disable first-run demo for this fixture");
      require(app.getSharedPreferences("updates",0).edit().remove(LaunchNotice.KEY).remove(Updates.BETA_KEY).commit(),"Reset preference");
      require(!Updates.betaEnabled(app),"Beta update default must be off");
      Probe first=new Probe(true);
      Main initial=launch(first);
      await(()->first.calls.get()==1,10000,"Default-enabled startup did not read");
      LaunchNotice original=initial.updates;
      runOnMainSync(initial::recreate);
      await(()->main!=null&&main!=initial&&focused(main),25000,"Activity recreation did not complete");
      Main recreated=main;
      require(recreated.updates==original,"Launch state was not retained");
      require(first.calls.get()==1,"Recreation triggered a duplicate check");
      pass("default-on real Activity start and retained in-flight request");
      first.gate.countDown();
      await(()->visible(recreated),25000,"Signed newer fixture did not reach top strip");
      // Measure actual UI transition timestamps, not a delayed observation
      // followed by Thread.sleep. A busy emulator may wake the test late.
      await(()->!visible(recreated),6600,"Banner failed to disappear after five seconds");
      require(ui(()->recreated.strip.shownAt>=0&&recreated.strip.hiddenAt>=0),"Missing actual banner transition");
      long elapsed=recreated.strip.hiddenAt-recreated.strip.shownAt;
      require(elapsed>=5000&&elapsed<=6300,"Banner duration out of bounds: "+elapsed);
      require(first.calls.get()==1&&first.manifests.get()==UpdateNetwork.checks().length&&first.completed.get()==1,"Expected all stable routes in one check, no beta requests");
      noDownload(first,"timeout");
      pass("newer signed response, ~5-second dismissal with no download");
      runOnMainSync(recreated::recreate);
      await(()->main!=null&&main!=recreated&&focused(main),25000,"Second recreation failed");
      Main afterTimeout=main;
      SystemClock.sleep(800);
      require(first.calls.get()==1&&!visible(afterTimeout),"Dismissed notice repeated after recreation");
      pass("no repeated notice after dismissal and recreation");
      finishMain(afterTimeout);

      Probe tapped=new Probe(false);
      Main next=launch(tapped);
      await(()->visible(next),25000,"Fresh launch did not show banner");
      require(tapped.calls.get()==1,"New genuine launch must check once");
      runOnMainSync(()->require(next.strip.getChildAt(1).performClick(),"Update button click failed"));
      await(()->windowText("直接下载"),8000,"Tap did not open update details");
      require(windowText("稍后"),"Update details lack defer action");
      noDownload(tapped,"details only");
      pass("explicit banner click opens details, not download or install");
      sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
      finishMain(next);

      require(app.getSharedPreferences("updates",0).edit().putBoolean(LaunchNotice.KEY,false).commit(),"Disable preference");
      Probe disabled=new Probe(false);
      Main off=launch(disabled);
      SystemClock.sleep(1200);
      require(disabled.calls.get()==0&&!visible(off),"Opt-out triggered a check or banner");
      noDownload(disabled,"opt-out");
      pass("disabled startup requests nothing");
      options=null;
      runOnMainSync(()->off.settings.performClick());
      await(()->options!=null&&ui(()->options.hasWindowFocus()),20000,"Settings did not open");
      Options settings=options;
      runOnMainSync(()->Updates.check(settings,true,disabled));
      await(()->windowText("直接下载"),10000,"Manual check blocked by startup opt-out");
      require(disabled.calls.get()==1&&disabled.manifests.get()==UpdateNetwork.checks().length,"Manual check did not read exactly once");
      noDownload(disabled,"manual check details");
      pass("manual checking still works while startup is disabled");
      sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
      runOnMainSync(()->settings.openSettingsPage(SettingSections.ABOUT,0));
      require(!Updates.betaEnabled(app),"Beta initially off");
      scrollAboutTo(settings,"接收测试版更新");click("接收测试版更新");
      await(()->Updates.betaEnabled(app),5000,"Beta checkbox did not persist on");
      click("接收测试版更新");
      await(()->!Updates.betaEnabled(app),5000,"Beta checkbox did not persist off");
      // Use the real manual check UI with a signed synthetic manifest for
      // the opposite channel at precisely the installed internal version.
      long localCode=Updates.installed(app).getLongVersionCode();
      String localName=Updates.installed(app).versionName;
      boolean targetBeta=!localName.contains("-beta.");
      String targetName=targetBeta?localName+"-beta.1":localName.split("-beta",2)[0];
      require(app.getSharedPreferences("updates",0).edit().putBoolean(Updates.BETA_KEY,targetBeta).commit(),"Choose opposite channel");
      Probe paired=new Probe(false,targetBeta,localCode,targetName);
      runOnMainSync(()->Updates.check(settings,true,paired));
      await(()->windowText("直接下载")&&windowText((targetBeta?"切换到测试版 v":"切换到正式版 v")+targetName),10000,"Equal-code channel switch missing");
      require(paired.manifests.get()==UpdateNetwork.checks(targetBeta).length,"Not exactly selected channel");
      noDownload(paired,"paired channel details only");
      sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
      require(app.getSharedPreferences("updates",0).edit().putBoolean(Updates.BETA_KEY,false).commit(),"Reset channel");
      runOnMainSync(settings::finish);
      await(()->focused(off),15000,"Return from settings failed");
      finishMain(off);

      require(app.getSharedPreferences("updates",0).edit().putBoolean(LaunchNotice.KEY,true).commit(),"Enable preference");
      Probe recording=new Probe(true);
      Main rec=launch(recording);
      await(()->recording.calls.get()==1,10000,"Recording fixture did not start");
      await(()->ui(()->rec.shutter.isEnabled()||rec.cameraFailed),20000,"Camera state did not settle");
      // Drive the same UI state transition as Session's recording callback;
      // this test does not claim to capture an actual Camera2 recording.
      runOnMainSync(()->rec.style(true));
      recording.gate.countDown();
      await(()->recording.completed.get()==1,10000,"Recording fixture not delivered");
      SystemClock.sleep(500);
      require(ui(()->rec.recording)&&!visible(rec),"Banner disrupted recording UI");
      runOnMainSync(()->{rec.style(false);rec.showUpdateIfIdle();});
      await(()->visible(rec),20000,"Pending notice did not appear once idle");
      noDownload(recording,"recording and idle transition");
      pass("recording-state suppression and idle retry without automatic download");
      finishMain(rec);
      require(checks==7,"Expected seven independent checks");
      // Real retained startup callback: turn off the channel while the
      // fixture request is in flight; the signed beta result must be discarded.
      require(app.getSharedPreferences("updates",0).edit().putBoolean(Updates.BETA_KEY,true).commit(),"Enable beta");
      Probe lateBeta=new Probe(true,true);Main betaMain=launch(lateBeta);
      await(()->lateBeta.calls.get()==1,10000,"Beta startup did not begin");
      require(app.getSharedPreferences("updates",0).edit().putBoolean(Updates.BETA_KEY,false).commit(),"Disable beta before callback");
      lateBeta.gate.countDown();
      await(()->lateBeta.completed.get()==1,10000,"Beta result did not complete");
      SystemClock.sleep(500);
      require(!visible(betaMain)&&lateBeta.manifests.get()==UpdateNetwork.checks(true).length,
          "Opt-out during request allowed test update notice");
      noDownload(lateBeta,"beta disabled during request");
      finishMain(betaMain);
      stage("artLibrary"); artLibrary();
      stage("await-camera-workers before independent EGL fixture");
      awaitCameraWorkers();
      stage("ForegroundInstrumented.run"); ForegroundInstrumented.run(this::stage);
      stage("cinematicSamples"); ForegroundInstrumented.cinematicSamples(new File(app.getCacheDir(),"cinema-samples"),this::stage);
      report.putString("stream","\nSKYBLOOM_STARTUP_INSTRUMENTED_PASS "+checks+"/7\nSKYBLOOM_BETA_CHANNEL_INSTRUMENTED_PASS default off, switch persistence, discarded signed beta after opt-out\nSKYBLOOM_UPDATE_PROVIDER_INSTRUMENTED_PASS stable/beta query and read, malformed/traversal/partial/write denied, fixtures removed\nSKYBLOOM_ART_LIBRARY_INSTRUMENTED_PASS legacy migration, append text/image, per-entry duration, unique main roles, coexistence, disable/pause/enable and reopen\nSKYBLOOM_FOREGROUND_INSTRUMENTED_PASS synthetic camera, actual GLES screen and second EGL output, day/night, holes, OFF and framing invalidation\nSKYBLOOM_HISTORY_GRID_INSTRUMENTED_PASS offline current/previous logs, grid tap/long press/settings, manual crop preview\nSKYBLOOM_ART_GRID_ALIGNMENT_PASS two widths, 1.5x text, main/pause/unselected, title/status/buttons\nSKYBLOOM_ASCENT_GLES_PASS distant precursor drawn on screen and second EGL target\nSKYBLOOM_TRAIL_SETTINGS_PASS six independently selectable/persisted controls including random/follow/default color\nSKYBLOOM_GIANT_SETTINGS_PASS long press preview, choose single mode, scale, return ordinary settings\nSKYBLOOM_GIANT_GLES_PASS single giant bloom in screen and second EGL target\nSKYBLOOM_CAMERA_WORKERS_QUIESCENT_PASS closed camera workers before each independent fixture\nSKYBLOOM_VERTEX_ARRAY_STATE_PASS balanced camera, smoke, lights, restore, screen and second EGL target arrays\nSKYBLOOM_ART_DISTANCE_SETTINGS_PASS independently persisted work direction and ordered distance sliders, cancel and automatic mode\nSKYBLOOM_CINEMATIC_SETTINGS_PASS opt-in and palette persist independently, all previous settings unchanged and default restored\nSKYBLOOM_CINEMATIC_SAMPLES_PASS same-seed willow/crown original and cinematic on real screen and second EGL targets, dense smoke visible; PNG evidence\nSKYBLOOM_CINEMATIC_GLOW_PASS real screen and second-target isolated light layers active, camera/matte unchanged; measured overlapping smoke opacity cap\nSKYBLOOM_CINEMATIC_FIDELITY_PASS same-world native near willow late marks and dense actual tracked crown ROI local peak; PNG and CSV evidence\n");
      finish(Activity.RESULT_OK,report);
    }catch(Throwable error){
      report.putString("stream","\nSKYBLOOM_STARTUP_INSTRUMENTED_FAIL "+android.util.Log.getStackTraceString(error)+"\n");
      finish(Activity.RESULT_CANCELED,report);
    }
  }
}
