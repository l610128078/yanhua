# 蓝金主题独立花型模型 · BLUE-LIBRARY-DESIGN

仅为天幕烟花原创数字视觉。参考公开链接
[Japan Explorers — 大洗海上花火大会 2026 压轴](https://www.youtube.com/watch?v=NzYJKvn_Xk0)
的发布者描述：鲜明蓝色、金色细轨、扇形以及重叠的立体构图。
本工作未播放或逐帧查看视频，不声称逐个识别原视频中的具体花型，
没有下载原视频、音乐或音轨，没有复制原节目编排、素材或代码。
以下均是独立创作的可选花型，目标是更丰富、更鲜明且保持软件性能，
非对原表演效果的实测比较，也不是物理烟花制作或操作。

| ID | 原创名称 | 视觉结构 |
|---:|---|---|
| 201 | 深蓝重瓣 | 双层 3D 花球、钴蓝外瓣与亮冰蓝内瓣 |
| 202 | 蓝芯鎏金冠 | 金色垂坠外冠、蓝中层、冰蓝内芯 |
| 203 | 蓝金光环 | 两个相反倾角及旋转的环绕蓝芯 |
| 204 | 苍蓝星瀑 | 两层下垂蓝色弧幕与细密光瀑 |
| 205 | 蓝金开屏 | 宽窄两层交错扇形，蓝翼金芯 |
| 206 | 三叠蓝华 | 三层同心立体渐亮蓝花（不是把现有花型改名） |
| 207 | 蓝海二绽 | 主蓝花之后金外轮，在同一事件寿命内点亮 |
| 208 | 星穹蓝钻 | 蓝色大轮包围七组深度分布的冰蓝/金色星簇 |

蓝色采用有亮度的钴蓝到冰蓝，而非把所有像素涂成暗纯蓝。
金色作为内外层对比。每层图案可因低点数降档保持轮廓。
模型用已有点预算生成归一化坐标，没有新增着色器、物理世界、播放音频，
没有创建另一时间轴或新增事件/点数。强度乘数不超过原强度；尾长建议
乘数仅限 <=1.18，现有画质及用户拖尾设置的上限最终权威。

## 接入契约（由唯一集成者执行，当前 PR 不修改这些共享文件）

基线 bce6c08b2486d07db83bb29a68328d3b206b939d。

- 当前 `Flowers.names` 是 0..48，`ids` 六个各八组，`Flowers.choose`
  49..54 代表旧随机组；`Flowers.CUSTOM==100`，`Flowers.bit()` 和
  `mask/save` 由 opt[16]/[17] 各 24 位组成，已满 48 项。
  **不要 append 旧 names/ids 后把 49..54 的旧设定改义，或把 201..208
  直接送入旧 bit/mask/choose。** 新 `BlueFireworks` ID 就在 201..208；
  巨型另有 `GiantShow.PREVIEW_BASE=1000`、30 位 MASK，亦不要改义。
  新持久化独立字段须由集成者在检查当前 `Options/Presets` 最新 key 后分配；
  默认 0/关闭，原选择保持原字节语义。新 UI 分组“蓝金主题”通过
  `style(id).name/description` 展示，独立选择、长按预览、可混放；
  复位和关闭返回旧花型池。独立 mask 的 8 位由 `bit(id)`、`mask(input)`、
  `pick(mask,eventSeed,eventOrdinal)` 提供；每个 cycle 选中项各出现一次。
  需要与旧 48 种混放时，只在显式新组选中时，由既有事件选择入口挑选
  原池或新池；旧池仍走旧逻辑，不能迁移、截断或覆盖旧 mask。
- `FlowerInfo.describe/previewOptions`、`FlowerPreview` 与花型面板
  必须先区分 `BlueFireworks.isBlue(id)`，不得将该 ID 当成已有
  `Flowers.label/choose/number/split/waitTime` 的有效下标。
  `FlowerAudio.get` 对新 ID 用既有合法显示声音类别兜底；
  不引入参考视频音乐、音轨或新真实声音事件。
- `Show.Shell` 构造已有 right/up/depth 基向量。新类型在原 type
  解析后（仅当 design==null；自定义图片/文字优先）用
  `geometry(id,i,n,eventSeed,reusablePoint)` 得归一化坐标、layer、delay、
  weight；转换到现有世界 basis，既有 radius、距离、用户大小、坡度和
  统一世界位置不变。每 shell 选一个确定 eventSeed，优化为只在生成
  已有星记录时调用 geometry；一对象复用，不在逐帧每星重复申请对象。
  固定帧、同 seed 正交/横竖、普通/全城均必须保持一次统一世界采样。
  新花型走 `style.longTail`、`style.tailScale`（在既有质量及用户尾迹
  上限内）、`style.lifeScale` <=1（绝不强增旧寿命），不要让原
  `type>=34` 图案分支误把所有新花型都视为平面图形或截成 156/300。
  从原粒子数和当前剩余点预算调用 `heads` 、 `trails`，
  保持聚合预算 `heads * (1 + trails) <= availablePointSlots`。
  若使用独立的新 head/trail 编排，不双重调用旧 head 样本；
  电影化已有可选粉尘和辉光仍受同一总预算约束。
- `Point.delay` 是 [0,1] 内视觉年龄分数，不是事件、声效或真实时间。
  绘制延迟层之前不显示；根据该层局部年龄
  `max(0, t - Point.delay * individualLife)` 在已有寿命内展开，
  历史尾迹只采样该层开始后。 `emphasis(point, age)` 乘旧亮度，
  在 delay 之前、结束时归零，不能复生成烟花或延长原寿命。
  逐帧热路径可将 layer/delay/weight 预存入已有粒子槽的紧凑字段，
  仍受同一 head 数量上限；禁止为了次级光点另开粒子池。
- 新主题提供独立“花型原配色”时才传 `ORIGINAL`。如现有全局
  颜色是“缤纷”，由既有引擎每轮选好 resolvedRgb 后传 `RANDOM`；
  明确指定色则 `FIXED`；图片原色单独 `IMAGE`，函数精确保留
  resolvedRgb（包括 alpha），禁止逐像素闪动或覆写作品色。
  新 `ASCENT-COLOR` 工作完成后，跟随色应该从新花型在实际模式下
  已解析的 representative 主色取得，不能重新抽取随机；
  原色可取主蓝层、固定/缤纷应取已有 resolvedRgb。
  对电影化 palette 的优先级需独立验收，明确覆盖方式；不可默认
  把蓝金原配色覆盖掉或改变旧烟花默认效果。
- 组合预设 `cueCount()/cue(index)` 描述原创蓝金主题的归一化
  视觉阶段与左右/尺寸相对关系。可由既有编排器在相同事件总预算中
  选用，用户可一键启用，前段双扇、立体花球、环形/星瀑、钻簇，
  蓝金冠收束；不得直接按该表增加真实事件数或另外开世界/录制路径。
  巨型真实选项如需增加，由集成者在新选中类型和原独立尺寸、
  距离、独放/齐放配置的契约上接线；本 PR 尚未加入运行时巨型库。

## 独立验证

```bash
# JDK javac 或 ECJ Java 8 target:
java -jar ecj-3.41.0.jar -1.8 -proc:none -encoding UTF-8 -d out \
  app/src/main/java/cn/sky/bloom/BlueFireworks.java tests/BlueFireworksCheck.java
java -cp out cn.sky.bloom.BlueFireworksCheck
java -cp out cn.sky.bloom.BlueFireworksCheck --sample > sample.csv
```

测试实际覆盖 8 个新 ID、旧 ID 不变，所有 256 个 mask、每轮
选中集合/极端 seed 和 ordinal，固定/随机/图片色保真，快照重复确定性，
极端点数及粒子/拖尾预算、几何有限性和稀疏轮廓、延迟与寿命。
独立 host 检查通过 3,739,916 项。 `--sample` 输出统一 seed=42、
608 点的静态归一化位置与 RGB，仅是后续原生渲染对照依据。
没有实际 GLES / Android UI / 真机画帧或录像证据，
没有修改共享 `scripts/check.sh`。原固定文件注册列表可能导致本
独立 PR 的 CI 红；由唯一集成者注册，新版本在同 seed 原生 GLES
横竖图、独选/混放/旧设置迁移，低中高画质、原音画/相册全门之后才可发布。
