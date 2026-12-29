# PR #137 · 198e0fc 选择兼容性复核（2026-12-29）

perf-coord-51abf020，独立主机检查，不涉及 Android 实绘。原版 Options 接受 Flowers.names.length + 0..5，Flowers.choose 按组随机。NewYear.save 把第 49–57 位存在 o[62]，Show.frame 单独执行 NewYear.selection。当前共享配置在第 75 行拒绝所有组，第 33–34 行仅保留 Flowers.mask 的低 48 位，未传递 NewYear.selection。单独选择跨年花型时，普通低位集合可以为空，但共享场景仍须能还原选择并按原规则调度，不能让空集合进入普通 Bag。混选金柳时也必须保留跨年花型。保留巨型独放、仅地面规则与非法输入保护。

以 [198e0fc](https://github.com/l610128078/yanhua/commit/198e0fcb7692a913d847c3783060baebaf322834) 为准，按 PR 独立编译步骤构建 out/scene（含 Check.java）。将下方源码保存到临时目录，执行 `javac -source 8 -target 8 -cp out/scene -d out/scene /tmp/SelectionParity.java && java -cp out/scene cn.sky.bloom.SelectionParity`。计数为原实现出现的症状，退出 0 只代表探针完成。新实现如采用独立字段，应断言它与 NewYear.selection 逐位一致。不要只判断 ordinaryEnabled。

JDK 21，两模式下 48 个旧单选及 48 个旧单花自选逐一保留，两份作品混合及巨型混放标志符合预期。实测如下。

```
giantMix=false groupRejected=6/6 newYearOnlyDisabled=511/511 combinedMaskOnlyWillow=511/511
giantMix=true groupRejected=6/6 newYearOnlyDisabled=511/511 combinedMaskOnlyWillow=511/511
```

```java
package cn.sky.bloom;
import java.util.*;
public final class SelectionParity {
  static final FlightWorld.Scene scene=new FlightWorld.Scene(137);
  static final FlightWorld.Snapshot snapshot=scene.snapshot(0,Collections.emptyList());
  static final ArtCollection library=new ArtCollection();
  static int[] options(boolean mixed){
    int[] a=Arrays.copyOf(new int[]{0,1,1,0,1,1,2,0,0,0,0,2,2,4,0,4},65);
    if(mixed){a[GiantShow.KEY]=4;a[GiantShow.MODE]=1;a[GiantShow.MASK]=9;a[GiantShow.LAYOUT]=1;}
    return a;
  }
  static FlightSharedScene.Config read(int[] a){
    int[] before=a.clone();
    FlightSharedScene.Config c=new FlightSharedScene(scene,a,library).publish(snapshot).config;
    if(!Arrays.equals(a,before)||c.mixed.size()!=2||c.giant.mixed!=GiantShow.mixed(a))throw new AssertionError();
    return c;
  }
  public static void main(String[] args){
    library.enabled=true;
    for(int i=0;i<2;i++)library.entries.add(new ArtCollection.Entry("art"+i,new SparkArt(32,i==1),true,3+7*i,true));
    for(boolean mixed:new boolean[]{false,true}){
      for(int id=1;id<=48;id++){
        int[] a=options(mixed);a[0]=id;
        if(read(a).flower!=id)throw new AssertionError();
        Flowers.save(a,Flowers.bit(id));
        if(read(a).flowerMask!=Flowers.bit(id))throw new AssertionError();
      }
      int groups=0,all=0,omitted=0,plain=0;
      for(int g=0;g<Flowers.group.length;g++){
        int[] a=options(mixed);a[0]=Flowers.names.length+g;
        for(int i=0;i<16;i++)Flowers.choose(a[0],new Random(i),1f);
        try {read(a);}catch(IllegalArgumentException ex){if(!"unknown flower".equals(ex.getMessage()))throw ex;groups++;}
      }
      for(int bits=1;bits<=NewYear.ALL;bits++){
        int[] a=options(mixed);NewYear.save(a,((long)bits)<<48);
        if(NewYear.selection(a)!=bits)throw new AssertionError();
        FlightSharedScene.Config c=read(a);
        if(!c.ordinaryEnabled && c.flowerMask==0)omitted++;
        NewYear.save(a,(((long)bits)<<48)|Flowers.bit(2));
        FlightSharedScene.Config d=read(a);
        if(d.ordinaryEnabled&&d.flowerMask==Flowers.bit(2))plain++;
        all++;
      }
      System.out.printf("giantMix=%s groupRejected=%d/6 newYearOnlyDisabled=%d/%d combinedMaskOnlyWillow=%d/%d%n",mixed,groups,omitted,all,plain,all);
    }
  }
}
```
