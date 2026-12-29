# PR #137 独立性能补充 · perf-coord-51abf020 · 2026-12-29

仅适用 [198e0fcb7692a913d847c3783060baebaf322834](https://github.com/l610128078/yanhua/pull/137)。范围限于单一渲染线程调用 publish 及读取已建快照，不构成完整验收或 READY 签字。

OpenJDK 21.0.13，source/target 8，ThreadMXBean 当前线程分配计数。预建同一时刻的两个不同快照交替发布，每个配置预热两轮后记录第三轮。用 0、1、128 个事件分别配 1、2、8 次读取，9 组每 100000 次快照切换各分配 2400000 字节（每次切换 24 字节）。同一快照反复读取 100000 次，三种事件数均为 0 字节。重复读返回同一帧对象，事件列表与原快照引用一致。实际接线应从 Flight.snapshot() 取当前快照，单次发布后传给两视角，避免各自重新构造 World.snapshot()。本测量不含快照构造、实际绘制、音频、编码或 Android 设备，不据此估算帧率。既有 Android 工作流的编译列表缺项仍待统一注册，未重跑 CI。

在精确提交根目录将下方源码存为临时 Probe.java，使用 JDK 21 执行（不改共享脚本）：

```bash
src=app/src/main/java/cn/sky/bloom
mkdir -p out/probe
javac -source 8 -target 8 -d out/probe "$src"/{ArtCollection,ArtHold,ArtMix,AudioTiming,CityLayer,Density,FieldAudio,Flight,FlightArtBridge,FlightSharedScene,FlightTimeline,FlightWorld,FlowerAudio,FlowerInfo,Flowers,Foreground,GiantShow,GroundEffects,GroundPlane,GroundShow,HorizonMask,IntensityPreset,MainArt,Mix,NearLayer,NewYear,Observation,Opening,Presets,Quality,Realism,Show,SparkArt,ViewControl}.java tests/Check.java Probe.java
java -cp out/probe cn.sky.bloom.Probe
```

```java
package cn.sky.bloom;
import java.util.*;
import java.lang.management.ManagementFactory;
public class Probe {
 static volatile FlightSharedScene.Frame sink;
 static com.sun.management.ThreadMXBean bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();
 static long bytes(){return bean.getThreadAllocatedBytes(Thread.currentThread().getId());}
 static void test(int n){
  FlightWorld.Scene s=new FlightWorld.Scene(11);
  FlightSharedScene adapter=new FlightSharedScene(s,new int[]{0,1,1,0,1,1,2,0,0,0,0,2,2,4,0,4},null);
  ArrayList<FlightWorld.Cue> q=new ArrayList<>();
  for(int i=0;i<n;i++)q.add(s.cue("s"+i,s.regions.get(0).id,i,0,5,100000,1));
  FlightWorld.Snapshot a=s.snapshot(11,q),b=s.snapshot(11,q);
  for(int r=0;r<3;r++){
   for(int views:new int[]{1,2,8}){
    long start=bytes();
    for(int i=0;i<100000;i++){
      FlightWorld.Snapshot snap=(i&1)==0?a:b;
      FlightSharedScene.Frame f=adapter.publish(snap);
      if(f.events!=snap.activeCues||f.events.size()!=n)throw new AssertionError();
      for(int j=1;j<views;j++)if(adapter.publish(snap)!=f)throw new AssertionError();
      sink=f;
    }
    long delta=bytes()-start;
    if(r==2)System.out.println(n+" cues, "+views+" views: "+delta+" B/100000 snapshot changes");
   }
  }
  long start=bytes();
  for(int i=0;i<100000;i++)sink=adapter.publish(b);
  long cached=bytes()-start;System.out.println("cached 100k bytes "+cached);
 }
 public static void main(String[] args){for(int n:new int[]{0,1,128})test(n);}
}
```
