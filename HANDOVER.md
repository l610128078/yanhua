# 天幕烟花 Android 开发交接

基线为 [l610128078/yanhua](https://github.com/l610128078/yanhua) 的 [v1.2 源码导入提交](https://github.com/l610128078/yanhua/commit/5880a6c32c199e9bf775ad2171304bc330e02bdc)。后续工程配置和交接文档以 main 为准。应用包名 cn.sky.bloom，v1.8.4 正式版，versionCode 14，最低 API 29，目标 API 35。项目无服务器、无账号体系，不依赖其他项目。

## 接手后先做什么

1. 从 main 拉取当前版本，确认工作区干净。保留 downloads 内的签名包作为对照，不要用重新构建的包覆盖该文件。
2. 在电脑执行下方的几何回归和应用构建。先用真机复现问题，再修改渲染、相机或录制中的一个环节。
3. 若需要接续现有安装，先核对证书，再试覆盖安装。仓库从 1.2 开始托管，CHANGELOG 中更早的版本仅供追溯功能。
4. 使用默认参数拍一段，再用 200 米、20 号、盛典和 4 倍做压力测试。记录机型、镜头、系统版本、实际视角和保存时长。

## 产品约定

- 竖屏打开后置相机，点火确定水平朝向，转动手机时画面里的物体沿相反方向移动。转回原方位应重新看到烟花。大礼花可以溢出边缘，避免自动缩放把整朵花塞进屏幕。
- 默认 10 号、主花 300 米、方圆 1200 米、热闹、随机混合。首发需要升空，声音按距离延迟。默认仅合成烟花声；用户主动开启麦克风录音并授权后，环境声会在本地合成进入视频。
- 预览和录制支持双指缩放，起始 1.25 倍，点倍率回到 1 倍，最高 4 倍。Android 11 及以上且后摄报告可用范围时允许低于 1 倍。
- 再次按键结束并询问是否保存。相册只显示取景内容。单段 180 秒，进入后台也会触发停止。桌面长按图标可进入设置，部分启动器不显示快捷方式时使用应用内入口。

## 构建和复现

首选 JDK 17、Android SDK Platform 35、Android Gradle Plugin 8.7.3、Gradle 8.9。首次同步需要访问依赖仓库。Windows 可在 Android Studio 打开根目录，使用 SDK Manager 配置 SDK。命令行设置 ANDROID_HOME 或在本地 local.properties 写入 sdk.dir。不要提交该文件。

```bash
git clone https://github.com/l610128078/yanhua.git
cd yanhua
git switch main
git pull --ff-only
git switch -c fix/camera-check
bash scripts/check.sh
./gradlew --no-daemon :app:assembleDebug
```

Windows 在 PowerShell 执行 `.\gradlew.bat :app:assembleDebug`。Shell 脚本可用 Git Bash 或 Linux。调试 APK 输出到 app/build/outputs/apk/debug/。直接用 Android Studio 运行时会采用本地调试证书。

**离线构建路径**用于当前无外部 Android 依赖的版本。准备 SDK Platform 35、Build Tools 35.0.0、JDK、Bash 和 zip。可通过 ECJ_JAR 指定 Eclipse 编译器 3.39.0。脚本读 app/build.gradle 中的版本号，包名及 SDK 固定在脚本内。若引入 AAR、资源合并或修改 SDK，请使用 Gradle 并同步调整脚本。

```bash
bash scripts/build-sdk.sh
bash scripts/sign.sh out/unsigned.apk /absolute/private/key.p12 out/update.apk
adb install -r out/update.apk
```

脚本会交互读取口令。输出路径必须尚不存在。Gradle 的 release 包可用 `./gradlew :app:assembleRelease` 生成，使用 scripts/sign.sh 时传入已对齐的未签名 APK。不要向公开 CI 注入私人签名文件。

## 签名和版本发布

| 项目 | 值 |
|---|---|
| 维护分支 | main |
| 密钥容器和别名 | PKCS12，sky |
| v1.2 至 v1.7.1 证书 SHA-256 | 45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211 |
| v1.2 APK SHA-256 | 00d2a28dbc774816f97cf36a3b8e3139fdbf6fa68c4d16c61865f21521f5e321 |

- 密钥和口令由所有者私下保管。口令与容器分开备份，切勿写进源码、工单、构建日志或压缩包。调试包与基线签名不同。遇到 INSTALL_FAILED_UPDATE_INCOMPATIBLE 时先检查包名和签名，避免直接卸载导致设置丢失。
- 修改 app/build.gradle 的 versionCode 和 versionName。下一版 versionCode 至少为 15。跑回归、检查升级和相册视频，再更新 CHANGELOG。通过 apksigner verify --print-certs 核对证书，用 sha256sum 核对文件。
- 建议后续把签名包、校验值和变更记录作为对应 tag 的 Release 附件。基线文件只读保留。若出现回归，回退代码并用更高 versionCode 重打包，避免要求用户降级。

## 发布更新

通过 main 根目录 update.properties 发布版本。每次发布同步修改 versionCode、versionName、notes，说明使用 UTF-8 单行文字与字面量 `\n` 换行，版本名为两段或三段数字。把同证书 APK 放到 downloads/SkyBloom-版本名.apk，更新 SHA256SUMS、README 和版本记录，运行 bash scripts/check.sh 后将清单与 APK 一起推送。普通提交、仅创建标签或 Release 不触发升级。

Release.java 按 versionCode 比较，固定从本仓库派生下载地址。Updates.java 优先读 GitHub Raw，失败后尝试 GitHub Contents API。自动检查只在相机就绪且空闲时发起，成功后间隔 6 小时。手动检查不限间隔。作者名取自本次发布时的 GitHub 资料，改名后在 Updates.java 更新。头像内置于 app/src/main/assets/author.jpg，换头像后在下次构建前替换该文件。系统下载管理器负责直接下载，应用不会自动安装。真机分别核对更新弹窗、关闭网络、录制时无打扰、两条下载路径和覆盖升级。

## 代码导航

Java 根目录为 app/src/main/java/cn/sky/bloom/。

| 模块 | 责任和修改入口 |
|---|---|
| Main.java | 权限、Surface 生命周期、手势、录像状态、保存和失败重试。UI 与视频分开绘制。 |
| Options.java | 选项文本、默认值和 SharedPreferences。快捷入口另见 res/xml/shortcuts.xml 和 AndroidManifest.xml。 |
| Session.java | 相机及传感器共用工作线程。选择后摄流，匹配旋转时间戳，跟踪镜头倍率，控制开始与停止。 |
| Framing.java | 计算取景尺寸、裁切和焦距投影，去除生产端可能已做的旋转，保留裁切。 |
| Lens.java | EGL 上下文、相机外部纹理、粒子着色器、预览和编码两个输出面。 |
| Show.java | 方位、仰角、发射时间、粒子位置、风、烟雾、亮度和音效触发。 |
| Sound.java | 读取 13 个 PCM，实时 AudioTrack 播放，记录时间、编号、增益并离线编码 AAC。 |
| Mix.java | 实时和导出共用 44.1 kHz 双声道混音器。按声音抵达时的手机朝向分配声像，混合不同速度的实录片段和多路衰减反射。 |
| Movie.java | H.264 编码、临时视频、音视频交错封装及 MediaStore 写入。 |

设置保存在 show，键名 k0 至 k11 依次对应花型、编排、水平距离、配色、燃放节奏、拖尾、音效、风向、取景、方向校正、镜像、直径。k12 至 k14 分别为火星粗细、水平范围、仰角，默认索引为 2、4、0。界面排序与存储下标无关。新增项应向后追加。删除或重排旧值要做迁移及越界保护。

## 花型与图鉴

k0 为 0 时全部混合，1–48 指定花型，49–54 对应六组随机。100 为自选模式，k16、k17 分别用低 24 位存储 1–24、25–48 的选中状态。提交时同时写入三项。Flowers.Bag 每轮无放回抽取，重复开启随机模式保留已保存的清单。保留原来的 1–5 编号。新增花型前要迁移分组随机的存储编号，避免旧偏好错位。Flowers.java 负责分组、名称、抽样与局部坐标，Show.Shell 负责三维投影、速度、次级爆开和音效。全随机模式按权重抽取，远处配花不选图案。花型包含实景常见类别及原创变体，名称为应用显示名。

在预览环境运行 bash scripts/atlas.sh 更新 app/src/main/assets/flowers.jpg，按 8 列 6 行排列。与视频脚本共用 out/particles，需分开执行。FlowersCheck 检查 48 种花型逐帧坐标、粒子预算和组内随机。真机需验证图片加载、滚动选择、重启保留和视频帧率。

外观分类参考 [土浦花火大会](https://www.city.tsuchiura.lg.jp/page/page000275.html)、[PBS](https://www.pbs.org/a-capitol-fourth/fireworks-fun/name-that-firework/) 和 [效果词典](https://greatlakesfireworks.com/pages/glossary)。图鉴由本项目的渲染器生成。

## 区域燃放与验收

k15 为半径索引，按关闭、300、500、800、1200、1600 米排列，默认 4。k1 在区域模式下显示疏朗、热闹、盛典，对应每区 2、3、4 层配花。自动仰角时主花距离取设定值和半径中的较小值，原偏好保留。

Show.district 按方位划分 1、3、6 或 12 区。每轮在各区按距离分层错时燃放。500 米起，热闹和盛典增加远处低空连发。360° 模式保留四个方向的主花，选择头顶后另加天顶。半径只约束花心的水平位置。无 GPS，移动脚步不会改变相对位置。

检查 FieldCheck 的半径上限、远中近分层、斜距与声音到达时间。真机用 1× 扫过低空、天顶和身后，重点看 1600 米密集盛典的帧率、延迟及保存回放。演示只模拟镜头运动。

## 关闭燃放半径后的环绕模式验收

固定 60°、75° 或 90° 时，主花的水平距离由仰角和高度计算。环绕模式有八个方位，「环绕＋头顶」多一处天顶。环绕选择 90° 时会保留约 60° 的侧环并增加天顶，避免所有花在同一点重叠。扇形和半环分别有三处和五处。多方向模式下编排调整节奏，方位数由范围决定。

用 1 倍镜头从正前方抬到天顶，再转身回落，核对烟花随相机旋转进出视野。戴耳机试听侧面爆响，保存后对照相册里的双声道。声像在各段声音触发时取样，已经播出的尾音不随转头重新定位。

## 投影与声音的验收基准

[日本烟火协会参考表](https://www.hanabi-jpa.jp/booklet2026/pageindices/index19.html)提供代表值。自动仰角下，程序按水平距离 D、观测高度 1.5 米、中心高度 H 计算仰角 atan2(H−1.5,D)。主花斜距 L = √(D²+(H−1.5)²)。爆响延迟约为 L / 343 秒。升空时间和烟雾是视觉模拟。

| 规格 | 高度 | 绽放直径 |
|---|---:|---:|
| 5 号 | 200 m | 150 m |
| 8 号 | 280 m | 250 m |
| 10 号 | 300 m | 280 m |
| 20 号 | 450 m | 450 m |

下表为 10 号主花、归一化水平焦距 2.73、1 倍、镜头对准中心时的球形包络估算。可见亮点会随花型和衰减改变。超过 100% 时允许裁切。

| 水平距离 | 仰角 | 占画宽 | 声音延迟 |
|---|---:|---:|---:|
| 200 m | 56.2° | 115.5% | 1.05 s |
| 300 m | 44.9° | 95.7% | 1.23 s |
| 450 m | 33.6° | 73.3% | 1.57 s |

相机时间戳为 REALTIME 时查最近的传感器样本，其他设备以约 50 ms 回推。测到快速转动漂移时先记录时差。画面横倒时检查生产端矩阵、传感器方向、显示旋转和用户校正，避免再次叠加 90°。倍率大于 1 时使用居中裁切。低于 1 时使用 Camera2 报告的变焦比。不要只改变粒子坐标而不更新取景矩阵。

## 验证与故障定位

| 场景 | 验收及排查 |
|---|---|
| 初次授权、拒绝后授权 | 不崩溃，返回时能开相机。检查 Main.begin 和 Session 生命周期。 |
| 窗框、圆盘或方格 | 物体方向与系统相机一致，圆不变椭圆。测完整、铺满、镜像、四种旋转。 |
| 点火后左右和上下转动 | 退出视野再转回，主花方位保持。持续录制期间在 1× 和 4× 间切换。 |
| 录 10 秒及 180 秒 | 检查声音延迟、画面是否重复旋转、时间戳、最后一帧和媒体库可见性。 |
| 保存、放弃、低存储 | 保存后 Movies/SkyBloom 有可播放 MP4。放弃后无相册条目。失败可重试。 |
| 后台、熄屏、重开 | 检查相机是否释放、是否重复弹出保存框、临时文件有无残留。 |
| 高密度金柳、最长拖尾 | 记录渲染耗时、掉帧、设备温度和峰值粒子数。缓冲区容量为 70000 点。 |

桌面测试采用测试专用 Sound 替身，不能与应用 Sound 一起编译。交接时通过 1024 个取景角点、四种规格与三个距离和三种编排的组合检查以及六组粒子压力测试。通过 SDK 工具链离线编译并以交付的加密密钥试签，证书与原 APK 一致。DomeCheck 检查八个方位、天顶投影、仰角、五档粗细、左右声道和延迟衰减。以上不涵盖真机 Camera2、手势、音频驱动、编解码器和相册兼容性。

## 资源与权限

相机和可选麦克风为危险权限。麦克风默认关闭，只有主动开启并授权且处于录像期间才采集音频，临时 PCM 不上传；应用不请求 GPS，仅检查更新和下载时需要网络，作者主页由外部应用打开。视频合成前暂存于应用缓存，失败重试时需要保留临时文件。请在分享截图和日志前删除可识别个人的信息。

- [Kamakura underwater fireworks 2.webm](https://commons.wikimedia.org/wiki/File:Kamakura_underwater_fireworks_2.webm)，CC0，重制时命名为 ref4.webm。
- [Fireworks.ogg](https://commons.wikimedia.org/wiki/File:Fireworks.ogg)，PDSounds 公有领域，重制时命名为 ref0.ogg。
- 根目录 sound.py 使用 FFmpeg、NumPy、SciPy 截取、滤波、混合为 44100 Hz、单声道、16 位小端 PCM。原始媒体不参与构建。已处理文件在 app/src/main/assets/，重制前保留版本对照。
- Linux 下使用 JDK、Python 3、NumPy、FFmpeg、Mesa EGL 和 GLESv2，运行 bash scripts/preview.sh，输出 out/preview.mp4。预览工具解析 Lens.java 的着色器字符串，修改源码排版后也需复测。
- Gradle Wrapper 来自 [Gradle v8.9.0](https://github.com/gradle/gradle/tree/v8.9.0)，见其 [许可说明](https://github.com/gradle/gradle/blob/v8.9.0/LICENSE)。

## 仓库维护与下一步

- .github/workflows/android.yml 为推送、PR 和手动运行准备了检查与调试构建，权限为只读，产物保留 14 天。以 Actions 实际记录为准。仓库另含按月检查依赖的配置及 Issue、PR 模板。
- 如果仓库 About 尚为空，所有者可在 GitHub CLI 登录后审阅并执行 bash scripts/configure-repo.sh。它只针对 l610128078/yanhua 添加简介、主题并开启 Issues，不改变可见性、协作者或分支规则。
- 优先验证多镜头切换和时间戳延迟，随后优化长视频合成耗时与密集烟花掉帧。相机对建筑物没有遮挡识别，手机平移不会产生真实视差。后续若引入深度识别或天空分割，请保留低端机回退模式。


## v1.8.0 新增模块与验收
- Presets.java：21 个原创虚拟主题，k18 烟雾（0关闭、1自然、2浓郁），k19 麦克风（0关闭、1开启），k20 主题（0自定义、1–21预设）。旧键、48 种花型及 24 位遮罩保持不变。改花型/编排相关参数会退出主题；相机、音效、烟雾和麦克风开关可独立调整。
- Show / Lens：独立透明烟雾粒子缓冲区，烟雾漂移与淡出、后续闪光照亮烟层；有烟雾时用独立 Alpha 混合绘制，再绘制原发光层。
- MicCapture / MicMix：默认不启动，权限不足自动回退。首次有效帧开始本地单声道 PCM 捕获，停止时关闭麦克风，AAC 导出叠加到原双声道；保存或放弃清理缓存。不同 Android 音频驱动的启动时间、回声消除与音量仍需真机实测。
- 仲夏花火夜预设参考 B 站 BV1JQuZzKEJX 的公开页面描述及开头的彩烟视觉，不是逐段精确复刻；不包含原视频或音乐。
- 自动测试：21 个主题配置、烟雾粒子投影及预算、烟雾关闭、环境声 PCM 混合和限幅。构建成功，APK 证书与 1.7.1 相同。仍需真机检查授权拒绝/撤销、前后台切换、麦克风音画同步、180 秒长录制、高密度烟雾性能、覆盖安装。
- 1.8.0、1.8.2、1.8.3 与 1.8.4 已正式发布；当前 main 更新清单为 1.8.4。发布新版本前应核对签名、版本号和 APK SHA-256。


## v1.8.1 真实性校准
- Realism.java 和 Show.java：用独立微小的非同步三维弯曲轨迹替代 29–31 号整朵旋转；点光燃尽、局部闪烁、粒子半径、路径方向和光晕更自然。显示名 30 号为「旋转星」，序号与自选遮罩不变。
- 默认随机侧重经典实际花型。所有 48 种仍可手动选取，图鉴已重新生成。
- 使用 RealismCheck 核对起点、局部曲率上限、独立性、3D 散布、预算和衰减；SPINNER=1 python3 scripts/preview.py 可渲染 RealismPreview 的独立虚拟样片（模拟背景，不是实拍）。
- 真实度仍受手机摄像头、传感器漂移、建筑遮挡、屏幕曝光与实际走位限制，需真实场景下对比。未接入烟花设备，所有效果为纯虚拟渲染。


## v1.8.2 花型预览
- Options 花型图鉴长按图块打开独立对话框。FlowerPreview 复用 Show 粒子引擎、Lens 光点着色器，单花、自动循环、重播，显示 FlowerInfo 逐项描述；短按逻辑不变。预览使用当前尺寸、颜色、粗细、拖尾，关闭布置/烟雾/声音及现实录音，仅演示单朵。
- 预览不访问相机/麦克风，不改选中值，页面退后台或关闭时停止渲染。动态预览需真机验证长按、返回、重播及停用资源释放。


## v1.8.3 密集度与预爆闪问题
- k21 为独立密集度，0–5，默认2（旧版自然密度）。Density.java 管理分层、配花数量、天空填充；预设选择与密集度互不覆盖。极密/满天的远处配花降低粒子密度以保留预算。
- Show.drawSmoke 仅在花球实际绽放后绘制。最后 0.24 秒升空火星按时间衰减，避免提前出现花心白点，正常爆开闪光不变。
- FlowerInfo 单朵预览固定自然密度；花型页顶部的长按说明常驻，不因选择改变。
- DensityCheck 验证六级单波数量非递减、最低不超过2朵、最高不少于15朵、半径上限、粒子预算及爆开前无花心烟雾。真机需要确认满天模式温度/帧率，白点消失及不同视角的覆盖感。


## v1.8.4 花型音效和远景
- FlowerAudio.java 各花型拥有独立的录音组合、音量、速度、后续声响和音效说明。现有13段现场烟花声不替换；新增18–21号为 scripts/flower-textures.py 使用既有录音再处理的非音乐音效，13–17仍是 Mix 动态生成的空间余响。
- Show.Shell 在各音效实际到达时采样观众朝向，按斜距传播、衰减并按密集度平衡音量；音轨仍通过同一 Mix 进入录像。FlowerAudition 在长按预览的试听按钮主动播放一次，离开页面停止；不使用麦克风。
- 高密度的远处花团增加完整绽放、适当抬高低空以外层次，主题预设也采用选定半径远近分布；仍按真实方位和透视缩小远景。模型中远景花团数量和低角度可见数量均有测试，全景极密的真机帧率需检验。
- AudioComparison 可导出6种代表花型的试听对比；不包含任何原演出音乐。48种音效均通过波形差异与传播时序测试。现场听感与手机音频驱动尚待真机验证。


## 许可证
软件按 PolyForm Noncommercial 1.0.0 许可；原创文档、演示素材按 CC BY-NC 4.0。二创须保留 NOTICE 中作者署名，禁止商业使用（另行取得授权除外）。第三方文件按自己的原许可，详见 THIRD_PARTY_NOTICES.md。
