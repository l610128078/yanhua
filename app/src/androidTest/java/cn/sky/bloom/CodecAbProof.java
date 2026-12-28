package cn.sky.bloom;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.*;
import android.os.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;
/** AAC scheduling experiment only, locked to an isolated synthetic emulator. */
final class CodecAbProof {
 static final int FRAMES=531015;
 static void ok(boolean c,String s)throws IOException{if(!c)throw new IOException(s);}
 static String hex(byte[] b){char[] digit="0123456789abcdef".toCharArray(),out=new char[2*b.length];int n=0;
  for(byte x:b){out[n++]=digit[(x>>>4)&15];out[n++]=digit[x&15];}return new String(out);}
 static void text(File f,String s)throws Exception{try(Writer w=new OutputStreamWriter(new FileOutputStream(f),"UTF-8")){w.write(s);}}
 static void loadHits(Sound s,File src)throws Exception{
  try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(src)))){
   ok(in.readInt()==0x51414231&&in.readInt()==FRAMES,"fixture header");int count=in.readInt();ok(count>=1000&&count<=1500,"size");
   for(int i=0;i<count;i++){Mix.Hit h=new Mix.Hit();h.start=in.readInt();h.end=in.readInt();h.id=in.readInt();
    h.speed=Float.intBitsToFloat(in.readInt());h.left=Float.intBitsToFloat(in.readInt());h.right=Float.intBitsToFloat(in.readInt());
    h.leftDelay=in.readInt();h.rightDelay=in.readInt();ok(h.start>=0&&h.end>h.start&&h.id>=0&&h.id<s.samples.length&&s.samples[h.id]!=null&&h.speed>0&&h.speed<2&&Float.isFinite(h.left)&&Float.isFinite(h.right),"invalid hit");
    ok(i==0||h.start>=s.events.get(i-1).start,"event order");s.events.add(h);}
   ok(in.read()==-1,"fixture trailing bytes");
  }
 }
 static void run(Instrumentation ins,String label)throws Exception{
  ok(label.matches("A0|B1|B2|A3"),"bad arm");
  ok(Build.FINGERPRINT.contains("generic")||Build.HARDWARE.contains("ranchu")||Build.HARDWARE.contains("goldfish"),"virtual device required");
  Context ctx=ins.getTargetContext().getApplicationContext();ok("cn.sky.bloom".equals(ctx.getPackageName()),"wrong target");
  File home=new File(ctx.getCacheDir(),"codec-ab"),dir=new File(home,label);ok((dir.isDirectory()||dir.mkdirs()),"fixture directory");
  ok(ctx.getSharedPreferences("updates",0).edit().putBoolean("checkOnLaunch",false).putBoolean("includeBetaUpdates",false).commit(),"prefs");
  ok(ctx.getSharedPreferences("show",0).edit().putBoolean("openingDemoSeen",true).putInt("screenMode",1).putInt("k68",1)
      .putInt("k23",1).putInt("k19",0).putInt("k45",0).putInt("k47",0).putInt("k6",2).putInt("k22",1)
      .putInt("k0",2).putInt("k2",0).putInt("k8",1).putInt("k36",1).commit(),"show prefs");
  Main main=(Main)ins.startActivitySync(new Intent(ctx,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
  Sound.QueueAB q=new Sound.QueueAB(label.startsWith("B"),FRAMES);
  File target=new File(dir,"actual.m4a");ok(!target.exists(),"arm must run only once");boolean complete=false;String detail="";
  try{
   long until=SystemClock.uptimeMillis()+30000;AtomicBoolean ready=new AtomicBoolean();int[] dims=new int[2];
   while(SystemClock.uptimeMillis()<until&&!ready.get()){
    ins.runOnMainSync(()->{dims[0]=main.view.getWidth();dims[1]=main.view.getHeight();
      ready.set(main.resumed&&main.hasWindowFocus()&&main.shutter!=null&&main.shutter.isEnabled()&&dims[0]>dims[1]);});
    if(!ready.get())SystemClock.sleep(100);
   }
   ok(ready.get(),"real standard landscape preview not ready");
   int[] opts=Options.load(ctx);ok(opts[23]==1&&opts[47]==0,"fixture configuration");
   Sound s=new Sound(ctx,opts);loadHits(s,new File(home,"frozen.bin"));s.qaQueue=q;s.exportOffset=0;
   try{
    q.start();try{s.encode(target,(FRAMES*1000000L+Mix.RATE-1)/Mix.RATE,null);}finally{q.finish();}
   }finally{s.qaQueue=null;s.close();}
   ok(q.encodeNs<=75000000000L,"75s observed AAC gate");ok(q.parallel,"expected two-lane mixer");
   ok(q.submissions==(FRAMES+1023)/1024+1&&q.eosIn==1&&q.eosOut==1&&q.format==1,"terminal counters");
   ok(q.treatment?q.extraTry==q.eligible:q.extraTry==0,"extra eligibility");
   ok(q.extraData<=q.extraTry,"extra count");
   detail="synthetic preview "+dims[0]+"x"+dims[1]+"; frozenEvents="+s.events.size();complete=true;
  }finally{
   try{
    MessageDigest full=MessageDigest.getInstance("SHA-256"),each=MessageDigest.getInstance("SHA-256");int offset=0;
    try(PrintWriter out=new PrintWriter(new File(dir,"inputs.tsv"),"UTF-8")){
     for(int i=0;i<q.submissions;i++){int n=q.sizes[i];each.update(q.input,4*offset,4*n);
      out.println(i+"\t"+offset+"\t"+n+"\t"+q.pts[i]+"\t"+q.flags[i]+"\t"+q.caps[i]+"\t"+hex(each.digest()));offset+=n;}}
    full.update(q.input,0,offset*4);
    JSONObject o=new JSONObject();o.put("arm",label).put("complete",complete).put("detail",detail).put("codec",q.codec)
      .put("parallel",q.parallel).put("frames",offset).put("sampleRate",Mix.RATE).put("inputs",q.submissions)
      .put("inputSha",hex(full.digest())).put("format",q.format).put("eosIn",q.eosIn).put("eosOut",q.eosOut)
      .put("released",q.released).put("payload",q.data).put("config",q.config).put("empty",q.empty)
      .put("inTryAgain",q.inMiss).put("paired",q.eligible).put("pairedInputNs",q.pairInputNs).put("extra",q.extraTry)
      .put("extraPayload",q.extraData).put("extraMiss",q.extraMiss).put("nextCount",q.subsequent).put("nextReady",q.subsequentReady)
      .put("nextInputWaitNs",q.followingInputNs).put("wallNs",q.encodeNs).put("saveCpuNs",q.cpuNs);
    JSONArray stage=new JSONArray();String[] names={"input","mixMic","capture","pcmPutAndQueue","output","extraOutput","handle"};
    for(int i=0;i<names.length;i++){
      JSONArray bins=new JSONArray();for(long v:q.hist[i])bins.put(v);
      stage.put(new JSONObject().put("stage",names[i]).put("n",q.callN[i]).put("wallNs",q.wallNs[i]).put("maxNs",q.maxNs[i]).put("hist",bins));
    }
    JSONArray limits=new JSONArray();for(long v:q.upperUs)limits.put(v);o.put("histogramUpperUs",limits);
    o.put("stages",stage);text(new File(dir,"metrics.json"),o.toString(2));
   }finally{ins.runOnMainSync(main::finish);}
  }
 }
}