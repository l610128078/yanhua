"""Developer fault injection for ee844a3. Run from the candidate root with Python 3 and JDK 17+.
Uses real Main.ask/reset/end, Movie.save/cleanup, and SavePreviewPacer.
Android widgets, MediaStore, audio and codec boundaries are fakes. Not device or independent QA.
"""
from pathlib import Path
import tempfile, subprocess
src=Path('app/src/main/java/cn/sky/bloom')
main=(src/'Main.java').read_text(encoding='utf8')
movie=(src/'Movie.java').read_text(encoding='utf8')
def method(s,name):
    start=s.index('  void '+name+'(')
    return s[start:s.index('\n  }',start)+4]
assert 'volatile boolean exportingMovie;' in main
java=r'''
package cn.sky.bloom;
import java.io.*;
import java.util.concurrent.*;
import java.util.*;
class Faults {
  static void require(boolean ok){if(!ok)throw new AssertionError();}
  static class android {
    static class util { static class Log { static void e(String a,String b,Exception e){} } }
    static class os { static class ParcelFileDescriptor implements AutoCloseable {
      Object getFileDescriptor(){return this;} public void close(){}
    }}
  }
  static class Uri{}
  static class MediaStore {static class Video {static class Media {static Uri EXTERNAL_CONTENT_URI=new Uri();}}}
  static class ContentValues extends HashMap<String,Object>{}
  static class ContentResolver {
    int pending,deleted,published,attempts;
    String fault;
    Uri insert(Uri u,ContentValues v) {
      require(v.get("is_pending").equals(1) && pending==0);
      if(fault.equals("insert"))return null;
      pending++;return new Uri();
    }
    android.os.ParcelFileDescriptor openFileDescriptor(Uri u,String mode)throws IOException {
      if(fault.equals("open")) throw new IOException();
      return new android.os.ParcelFileDescriptor();
    }
    int update(Uri u,ContentValues cv,Object a,Object b) {
      require(cv.get("is_pending").equals(0)&&pending==1);
      if(fault.equals("publish"))return 0;
      pending--;published++;return 1;
    }
    void delete(Uri u,Object a,Object b){require(pending==1);pending--;deleted++;}
  }
  static class Context {
    File dir; ContentResolver cr=new ContentResolver();
    File getCacheDir(){return dir;} ContentResolver getContentResolver(){return cr;}
  }
  static class MediaExtractor {
    void setDataSource(String path){require(new File(path).isFile());}
    void selectTrack(int t){} void release(){}
  }
  static class MediaMuxer { MediaMuxer(Object fd,int fmt){} void release(){} }
  static class Movie {
    long last=12000000;
    File file; Movie mic; UI ui;
    Movie audio=this;
    CountDownLatch started,release;
    Movie(UI u,boolean ambient)throws Exception{
      ui=u; file=File.createTempFile("raw",".dat",u.dir);
      if(ambient)mic=new Movie(u,false);
    }
    boolean ambientCaptured(){return mic!=null;}
    void encode(File a,long us,File input)throws Exception{
      require(ui.exportingMovie && file.isFile() && (input==null||input.isFile()));
      ui.cr.attempts++;started.countDown();
      require(release.await(4,TimeUnit.SECONDS));
      if(ui.cr.fault.equals("encode"))throw new IOException();
    }
    void writeTracks(MediaMuxer m,MediaExtractor v,MediaExtractor s,long end)throws IOException{
      if(ui.cr.fault.equals("mux"))throw new IOException();
    }
    MOVIE_CODE
  }
  static class Widget {boolean enabled;String text;void setText(String s){text=s;}void setEnabled(boolean b){enabled=b;}void clear(){}}
  static class Session {boolean ready=true;void close(){ready=false;}}
  interface Action{void click(Object d,int i);}
  static class AlertDialog {
    static class Builder {
      UI u;Builder(UI a){u=a;}Builder setTitle(String s){return this;}Builder setMessage(String s){return this;}
      Builder setCancelable(boolean b){return this;}
      Builder setNegativeButton(String s,Action a){u.no=a;return this;}
      Builder setPositiveButton(String s,Action a){u.yes=a;return this;}
      void show(){require(!u.exportingMovie);u.dialogs++;}
    }
  }
  static class Toast{static Toast makeText(UI u,String s,int i){return new Toast();}void show(){}}
  static class UI extends Context {
    volatile boolean exportingMovie;
    boolean busy,recording,destroyed;int dialogs;
    Session session=new Session();
    Widget shutter=new Widget(),status=new Widget(),settings=new Widget(),positionLabel=new Widget(),viewModeLabel=new Widget(),dragGesture=new Widget();
    Action yes,no;
    boolean isFinishing(){return false;}boolean isDestroyed(){return destroyed;}
    void style(boolean on){} void showUpdateIfIdle(){}void overlayProminence(boolean b){}void hideOpeningGuide(){}
    BlockingQueue<Runnable> queue=new LinkedBlockingQueue<>();
    void runOnUiThread(Runnable r){queue.add(r);}
    UI_CODE
  }
  static void attempt(UI u,Movie m,String fault,int life)throws Exception {
    u.cr.fault=fault;
    m.started=new CountDownLatch(1);m.release=new CountDownLatch(1);
    u.yes.click(null,0);
    require(m.started.await(4,TimeUnit.SECONDS));
    require(u.exportingMovie&&u.busy&&!u.shutter.enabled);
    SavePreviewPacer p=new SavePreviewPacer();
    require(!p.skip(u.exportingMovie,0)&&p.skip(u.exportingMovie,1));
    if(life>0)u.end();
    if(life==2)u.session=new Session();
    if(life==3)u.destroyed=true;
    m.release.countDown();
    Runnable r=u.queue.poll(4,TimeUnit.SECONDS);
    require(r!=null&&!u.exportingMovie&&!p.skip(u.exportingMovie,2));
    r.run();
    require(u.cr.pending==0);
    require(u.dir.listFiles((dir,name)->name.startsWith("snd")).length==0);
  }
  public static void main(String[] args)throws Exception {
    int count=0;
    for(String fault:new String[]{"none","encode","insert","open","mux","publish"})
      for(int life=0;life<4;life++)for(boolean mic:new boolean[]{false,true})for(boolean retry:new boolean[]{false,true}){
        if((fault.equals("none")||life==3)&&retry)continue;
        UI u=new UI();u.dir=new File(args[0]);Movie m=new Movie(u,mic);
        u.ask(m);require(u.busy&&!u.exportingMovie&&u.dialogs==1);
        attempt(u,m,fault,life);
        boolean failed=!fault.equals("none");
        require(u.cr.deleted==(List.of("open","mux","publish").contains(fault)?1:0));
        if(failed&&life!=3){
          require(u.busy&&u.dialogs==2&&m.file.exists()&&(!mic||m.mic.file.exists())&&u.cr.published==0);
          if(retry)attempt(u,m,"none",0);else u.no.click(null,0);
        }
        require(u.cr.attempts==(retry?2:1)&&u.cr.published==(!failed||retry?1:0));
        require(!u.exportingMovie&&u.dir.list().length==0);
        if(life!=3)require(!u.busy&&u.settings.enabled&&u.shutter.enabled==(u.session!=null));
        else require(u.dialogs==1);
        count++;
      }
    System.out.println("PASS "+count+" host fault/lifecycle combinations");
  }
}
'''
code=movie[movie.index('  void cleanup()'):movie.index('  void drain(')]+method(movie,'save')+movie[movie.index('  static long targetEndUs'):movie.index('  // Both inputs')]
java=java.replace('MOVIE_CODE',code).replace('UI_CODE','\n'.join(method(main,n) for n in ('ask','reset','end')))
with tempfile.TemporaryDirectory() as d:
    p=Path(d)
    (p/'Faults.java').write_text(java,encoding='utf8')
    (p/'cache').mkdir()
    subprocess.run(['javac','-encoding','UTF-8','-d',d,str(src/'SavePreviewPacer.java'),str(p/'Faults.java')],check=True)
    subprocess.run(['java','-cp',d,'cn.sky.bloom.Faults',str(p/'cache')],check=True,timeout=40)
