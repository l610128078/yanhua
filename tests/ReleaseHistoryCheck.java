package cn.sky.bloom;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
final class ReleaseHistoryCheck {
  static void require(boolean b,String m){if(!b)throw new AssertionError(m);}
  static void reject(String input)throws Exception{try{ReleaseHistory.read(new StringReader(input));throw new AssertionError("accepted malformed history");}catch(IOException expected){}}
  public static void main(String[] args)throws Exception{
    List<ReleaseHistory.Entry> rows;
    try(Reader source=Files.newBufferedReader(Paths.get("CHANGELOG.md"),StandardCharsets.UTF_8)){rows=ReleaseHistory.read(source);}
    String gradle=Files.readString(Paths.get("app/build.gradle"));
    java.util.regex.Matcher m=java.util.regex.Pattern.compile("versionCode\\s+(\\d+)").matcher(gradle);require(m.find(),"version code");long installed=Long.parseLong(m.group(1));
    ReleaseHistory.Entry current=ReleaseHistory.current(rows,installed);
    require(current!=null&&current==rows.get(0)&&gradle.contains("versionName \""+current.version+"\""),"current matches build, not online release");
    require(current.notes.contains("• ")&&current.notes.contains("接收测试版更新")&&current.notes.contains("双向覆盖切换"),"rendered notes");
    List<ReleaseHistory.Entry> old=ReleaseHistory.previous(rows,installed);
    require(current.matches("  V"+current.version+" ")&&current.matches("接收测试版更新")&&current.matches("")
        &&!current.matches("unmatched-term-09731"),"offline filtering");
    require(old.get(0).code==53&&old.get(0).matches("升空尾迹颜色")&&old.get(0).matches("跟随即将绽放"),"prior 1.14.20");
    require(old.stream().anyMatch(e->e.code==52&&e.matches("音画时长不一致")&&e.matches("后台预览资源竞争")&&e.matches("电影化")),"prior 1.14.19 remains searchable");
    require(old.stream().anyMatch(e->e.code==51&&e.matches("观看距离范围")&&e.matches("360° 环绕")),"prior 1.14.18 distance and 360 history remains searchable");
    require(old.stream().anyMatch(e->e.code==49&&e.matches("三羊开泰")),"prior stable release remains");
    require(old.stream().anyMatch(e->e.matches("卡片对齐")),"previous fix remains in history");
    require(old.stream().anyMatch(e->e.matches("更新日志")),"prior version keyword search");
    require(old.size()==rows.size()-1&&old.get(0).code<installed&&old.get(old.size()-1).code==1,"all earlier versions, newest first");
    require(ReleaseHistory.current(rows,9999)==null&&ReleaseHistory.previous(rows,1).isEmpty(),"unknown or oldest installed version");
    require(ReleaseHistory.previous(rows,35).stream().allMatch(e->e.code<35),"future entries never shown for older install");
    require(rows.stream().anyMatch(e->e.status.contains("内部版本")),"preserve labels for internal builds");
    List<ReleaseHistory.Entry> channels=ReleaseHistory.read(new StringReader("## 1.14.15-beta.1 · versionCode 48\n- 测试版更新\n## 1.14.14 · versionCode 47\n- 正式版"));
    require(channels.get(0).version.equals("1.14.15-beta.1")&&channels.get(1).version.equals("1.14.14"),"beta history is versioned separately");
    reject("## 1.1 · versionCode 2\n- one\n## 1.2 · versionCode 2\n- duplicate");
    reject("## 1.1 · versionCode 2\n- one\n## 1.2 · versionCode 3\n- unsorted");
    reject("## 1.1 · versionCode 2\n");reject("## wrong heading\n- invalid");
    System.out.println("PASS offline canonical version history: current and "+old.size()+" prior records, order, internal labels, no future claims, malformed input rejected");
  }
}
