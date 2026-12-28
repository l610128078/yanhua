# 天幕烟花 Android 开发交接

## 最新正式版 v1.14.18（2026-12-28 23:37）

- [正式 Latest](https://github.com/l610128078/yanhua/releases/tag/v1.14.18) code51；APK 5462037 bytes SHA256 `b445fd4ee74e6150de3af1eb516d56d56d23e7ab8d6fa88865f2ff269ca595bd` blob `b865fb352261d4232c490e654bea51d85b03fe6b`，原证书 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`。用户明确非 FPV 内容直接正式发布，绝不把 FPV 源码混入 main。
- #110 exact final `2b0aef55415e314cc6538f01bc8c553f1fd89eca`，merge `54a5ffa8e109a17be92fcd48f87b90d4c209de7c` 同树 `43eb4e7d5d1009aad3ad04cb1917b9715a9ec6eb`，285 个 Git blob 精确核验、5680 专项、host/SDK/Java8 全通过。Android 52325314062/52325316570，实际 AOSP52325316545/job161830186011 7/7 + all markers；前一相同应用源码 ac318579 双 Android/AOSP 全通过。合并前原候选 84ddb3a push 旧前景 GLES crash 已以经验收的普通图形状态修正解决。
- #123 发布双 CI52326490777/52326479844，正式 tag `8690417066653f793518872d12da160453dc9feb`，Publish52327523104 成功；官方 + 三 CDN 四份真实 APK hash/size一致。稳定签名清单 blob `748a54b662926bb325ae8f2d223c3adf3c6e605b`，本次独立激活；beta 清单 code50 blob 22af8d73fc912fb326634931f5e1d21383651f3d 不变。FPV 测试用户可先保留 beta.2，等待高于51的新 beta。
- 实际系统安装器 QA（仅模拟器）run52324219107 原签名 49→50 成功，第一次 post-install 被原生安装成功弹窗挡住；针对修订第二次52325329212因公共 metadata 403早停；第三次52326145966 实际安装成功、Done、两项用户偏好均保留，最终 FPV入口专项因脚本误启普通录像而未尝试，独立 beta AOSP 入口实际通过，不代表本轮升级后入口已验证。无再重跑，绝不以adb安装冒充系统安装；真实手机未验。
- [正式版建议](https://github.com/l610128078/yanhua/tree/coord/stable-live)、[FPV 协作](https://github.com/l610128078/yanhua/tree/coord/fpv-live)、[长久建议](https://github.com/l610128078/yanhua/blob/coord/stable-live/LONG_TERM_SUGGESTIONS.md) 分轨。长久建议只在用户点名时执行，Rust等保持 HOLD。P0 runtime #125 独立验收中；非当前正式版内容。


## 当前独立 FPV 测试维护版 v1.14.17-beta.2（2026-12-28）

- [独立 prerelease](https://github.com/l610128078/yanhua/releases/tag/v1.14.17-beta.2) code50、APK 5462037 bytes，SHA256 `d98f5d9ec16994d2adf9f15582e1595eead7e610742f3ab04907ce8df5c13be0`、原证书 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`。正式 Latest 仍 v1.14.16 code49；本次主分支只切换签名 beta 清单与文档，不合 FPV 源码或 APK。
- #104 精确修订 `4ca76a93679e6fd64bff716ed3ed43bba9aa31dc`，Android 52319920669/52319933023，AOSP 52319921173/52319932895 全绿，实际 ContentResolver、camera workers quiescence、vertex-array state、既有 FPV/启动检查通过。此前失败候选不发布。真实应用内下载到系统安装器覆盖升级另列独立 QA，不把 resolver 测试冒充完整安装成功。
- 原签名 APK 与 282 个 Git blob 独立匹配，资产候选 39ea426ed734239ec980b3f20081925e46aeddf9 构建 52322555887 通过，实际 [Publish 52323034098](https://github.com/l610128078/yanhua/actions/runs/52323034098) 成功，tag `dc95aaa72276fb0d27f940641ee05c202f6b4f0a`，四线实际下载 SHA 和大小正确。签名 beta 清单 blob `22af8d73fc912fb326634931f5e1d21383651f3d`。
- [FPV 协作](https://github.com/l610128078/yanhua/tree/coord/fpv-live) 和 [正式版协作](https://github.com/l610128078/yanhua/tree/coord/stable-live) 两条任务表分开；#93 总建议入口。正式版后续自定义距离/独立方位 #110 待全量验收；beta 版本码始终全局递增。P0 #109 独立组合与实际虚拟场景接线未全部完成，故不可宣称正式完整版。

## 当前正式维护版 v1.14.16（2026-12-28）

- [正式 Release v1.14.16](https://github.com/l610128078/yanhua/releases/tag/v1.14.16) code49、APK 5453845 bytes SHA256 `b06b79f5ae36a9d1b128e09d9468e82c41acfc518e6acc30b83ea00bc3ee363c`，原证书 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`。
- 用户22:19报告应用内自动下载测试包解析失败，根因旧 UpdateFileProvider 仅匹配数字APK文件名。#103 exact head `71096a6498b7d4ea7f173e504212d88c1532b30d` merge `26482002ffd852e77f77a206a28432953261282e` same tree `f3126f6726803fcd1f0cea36b3be3bd389ae7e9b`。Release统一严格版本名语法，合法 beta suffix、规范单段content URI、读权限和canonical缓存文件；保留所有签名、哈希、包名、升级校验。
- Android52315445183/52315462725、AOSP52315445332/52315462582全绿；实际 ContentResolver 新marker UPDATE_PROVIDER 读取正常 stable/beta，拒非法/遍历/未完成/写入并清理；独立全量、SDK、复审与原证书通过。未真实手机覆盖安装。正式版不包含FPV。
- #107 双CI52316473518/52316486411，tag `9472203f5e6aeebd133daccbe79cb77a3390d81b`，[Publish 52316934280](https://github.com/l610128078/yanhua/actions/runs/52316934280) 成功，官方与三CDN实际APK大小/hash精确，稳定签名清单blob `b2b5ca8e71e717f565af3cd6ed86f5bb85052f54`。
- beta.2候选 #104 exact `0c7e7922fcb2c142159574507d52d719555475a2` code50，PR AOSP 52315531079 provider marker & old tests PASS，但push 52315495956/attempt1及attempt2在原ForegroundInstrumented.run实际process crash；HOLD，不发布、不更新beta清单、不重跑第三次。仍为beta.1 code48。用户已获手动安装链接与稳定维护版，保留beta.1者不应先升到不含FPV的稳定49，待通过更高beta。P0组合隔离开发，独立验收和全量CI不能跳过。

## 当前正式版 v1.14.14 与独立 FPV 测试版 v1.14.15-beta.1

- 正式版 [v1.14.14](https://github.com/l610128078/yanhua/releases/tag/v1.14.14) code47、APK 5453845 bytes SHA256 `36a3ca5a80143af469efde0c756519b2ed24001aa69b21f979578f7f8264df15`。#94 head `81b9b0e08c73b8bb96940cc616bed1d92c4656da` merge `de0233ca6dce18da9c13d2193516d6b5bec0f34f` tree `9fe2ac8224b4f51d5e17bd73ae4812a1000bccc3`；Android52309945915/52309972488、AOSP52309945761/52309972504，实际7/7与BETA_CHANNEL marker，独立测试3/3+签名矩阵12/12、全量检查、SDK正式构建通过。原证书 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`。
- 稳定版不含FPV，新增默认关闭的测试版更新、以签名版本名隔离、选择可信线路最高有效版本、关闭后丢弃迟到测试结果，禁止降级。发布 #96 双CI52311119907/52311130847，tag `3ae6595438834c7046e970918de1abb413897eb7`、Publish52311689637成功，正式四线APK大小和哈希一致。稳定清单blob `1b1cb16b02dd2ac09eefdcc3fb52e55608042ba5`。
- 独立 [FPV prerelease v1.14.15-beta.1](https://github.com/l610128078/yanhua/releases/tag/v1.14.15-beta.1)，code48、APK 5462037 bytes SHA256 `35e5fe2f380e604e176e7a87d70cf66133a39d01edf8a3aba19d315ec164e2db`，同一原证书。draft #95 exact source `5540a3a7bf187b7d3e62e706cabacd0bd9a0fd22` tree `8c54ed7169c227ee69f78707b21e9468cfbade45`，Android52310516078/52310528799、AOSP52310516038/52310528766 实际7/7、BETA_CHANNEL、FPV真实入口/GLES画面/预设/接管/返回及全部旧marker通过。独立复核GO，仅作为初期测试版；完整host、SDK、instrumentation编译与内置日志通过。资产提交 `1ee2906574e1b32fee3f0c136febabbcb08221d8` Android52311914338通过，发布 tag `739b676cd390994fdb434165cdef1d98104224d6` Publish52312351223成功，prerelease=true、latest仍v1.14.14；四线实际APK可下载且hash精确。独立测试清单blob `882a8ba9b9710f8f8eb730f5b1f6d27b7615df22`。
- 用户要求 FPV-bearing版本直到完整开发及独立验收前一律测试版，不合入main、不替代正式清单、不设为latest。两个渠道共用原签名且版本码全局唯一递增；关闭测试选项不会自动降级，未来正式替换须code>48。
- [协作账本](https://github.com/l610128078/yanhua/tree/coord/fpv-live)、[已验证基线](https://github.com/l610128078/yanhua/tree/integration/fpv-beta) 指向 exact `5540a3a7bf187b7d3e62e706cabacd0bd9a0fd22`；WORLD,TIMELINE,RECORDER P0 与INPUT P1 并行认领，独立评审通过后以完整组合CI与独立QA集成。真机性能、双指操作、固定世界、FPV录制与其他 P1 尚未完成。CHANGELOG.md 是正式签名构建输入，不修改已有签名版本。

## 历史正式发布 · v1.14.13（2026-12-28）

- [正式 Release v1.14.13](https://github.com/l610128078/yanhua/releases/tag/v1.14.13)，cn.sky.bloom versionCode 46、Android 10+，APK 5,453,845 字节，SHA256 `7da088ee34c9ca4b6edb9cc4b26c758ff2032c21e553dbbf6a67326e1c5ecda4`；原证书 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`。
- [PR #89](https://github.com/l610128078/yanhua/pull/89) head `3252c448c2f598da24c8595fbd792ff27f6e995b`，merge `054e33ef19363ccbbce41d0a28c08688ac5c9b88` 同 tree `a82f00da36abd3eeb9800ba88d1be1ab70e0f8b1`。Android 52301511299/52301495128、AOSP 52301511317/52301495080，实际7/7与既有marker通过。独立全量脚本、SDK构建、原签名及内置CHANGELOG一致；276 blob核对，仅Windows脚本CRLF归一化。
- SalvoCheck 验证30款同时齐放、普通混放、五档爆开火星密度、四轮重叠预算与57款花型六分类完整性。九款跨年花型归入原有类别，保留原完整秀。真机极近构图、密集混放、录像混音、低配性能和覆盖升级仍待实测。
- 发布 PR #90 双CI 52303787925/52303795517，tag `a13051d664b657ade8141d522d9180c2363d9a48`，Publish 52304268054 成功，官方与三个CDN实际下载大小、SHA256均一致。独立激活签名清单 `13a8c6e8b3321b35ac8a7d90b67a761ed0fc4cca`。CHANGELOG.md 是生产构建输入，不修改已签名版本。

## 历史正式发布 · v1.14.12（2026-12-28）

- [正式 Release v1.14.12](https://github.com/l610128078/yanhua/releases/tag/v1.14.12)，cn.sky.bloom versionCode 45、Android 10+，APK 5,355,476 字节，SHA256 `c1a4d6d980bdf801ff1557e14a959f263464452f82a3e0b1b9d3563bf73238a0`；原证书 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`。
- [PR #86](https://github.com/l610128078/yanhua/pull/86) head `ef67c223c38d4fa05eb23b782353729d6b4af594`，source merge `766cc1e0473eff0494e9da0c642478d218fbc8ce` 同一 tree `670b72a5d5c485536553380988c4390753507529`。Android 52295771635/52295756248，AOSP 52295771681/job161730077349 实际7/7和既有 marker 均通过；独立全量脚本、SDK构建、原签名、内置CHANGELOG字节一致。
- SeriesCheck：巨型独放一发保留，连续与混放可选4–120秒；多选洗牌轮放、重叠尾迹、五规格距离、声速延迟、长期混放边界、新旧花型存档隔离及9款跨年效果通过。真机近看构图、录制、混音导出、覆盖安装与低配性能待实测。
- 发布 PR #87 双CI 52297324861/52297332735，tag `307b95e33ee24ff0977b0a27a432ae9f40690379`，[发布任务 52297663135](https://github.com/l610128078/yanhua/actions/runs/52297663135) 成功；GitHub、jsDelivr cdn/Fastly/Gcore 四份APK实际大小及SHA256完全一致。本次激活签名清单 blob `f5be37aa05f04a5f9b4bd62dd3dc167ebd493dd1`。CHANGELOG.md 是生产构建输入，不修改已签名版本。

## 历史正式发布 · v1.14.11（2026-12-28）

- [正式 Release v1.14.11](https://github.com/l610128078/yanhua/releases/tag/v1.14.11)，cn.sky.bloom versionCode 44、Android 10+，APK 5,351,380 字节，SHA256 `c59d31c2c6d110fbed033a5d13f0e755f7e7cd64a11b17569a706ee541a96032`；原证书 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`，未实机覆盖安装。
- [PR #83](https://github.com/l610128078/yanhua/pull/83) head `c9561b049ac3c2e9c959a9726cd391224ffdeaa2` tree `5f71f8b7904a6100766ee7d1c5b1c49b6daf1940`，merge `23daaf6ddbd5d121659ac9e78a8dd0be8dd206fd` tree `caf622fe9f9eb8d00cc8e314f5653be2a5c5fd3d`，与候选仅差 README/HANDOVER/上一正式清单。Android 52291216589/52291208274、AOSP 52291216596 实际7/7与既有各 marker 均通过；独立全量脚本、正式 SDK 构建、原签名与内置 CHANGELOG.md 字节一致。
- NewYear 新增第22个原创虚拟粒子秀「2027 · 三羊开泰」。金色倒数、年份祝福、三只小羊、双尾流星、粉紫大柳；32秒循环、世界固定锚点，选择时退出仅地面与巨型独放、跳过常规片头。不包含参考视频、画面或音轨。NewYearCheck 三画质×横竖屏6组合，粒子峰值11120/16708/22256、151个音频事件，单循环提示、声画延迟、世界锚及预算通过；实际手机观看、相机、录像和低配帧率待实测。
- 发布 PR #84 双 CI 52292742500/52292730215，tag `924a90e8e2661a9d115ea20d0244235b6516bc78`，[发布任务 52293294049](https://github.com/l610128078/yanhua/actions/runs/52293294049) 成功，官方与 jsDelivr cdn/Fastly/Gcore 四份实际 APK 大小、SHA256 完全一致。独立激活使用签名清单 blob `7c4e53ac63a8c85a983778875874a4df070a2a44`。CHANGELOG.md 是生产构建输入，不修改已签名版本。

## 上一正式发布 · v1.14.10（2026-12-28）

- [正式 Release v1.14.10](https://github.com/l610128078/yanhua/releases/tag/v1.14.10)，cn.sky.bloom versionCode 43、Android 10+，APK 5,347,284 字节，SHA256 `1e36bb04d12b8ee05aafcaf187386a8dd73f1a2137bb1c93203de8c59b3a6076`；原证书 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`，未实机覆盖安装。
- [PR #79](https://github.com/l610128078/yanhua/pull/79) head `3bb66ce7e1edbe23af3988bcc67965d39bfcd173`，tree `ecd876521c00e81aaaa6202493e6834aa462f0e9`，merge `7fbfd94ea6ac7551909f43e58c2acfa06632356a` tree `fd51866d1107db1fed06e9addf6f1b6c546ba3cf`，与候选仅差上版发布元数据与文档。Android 52282372432/52282365423、双 AOSP 52282372572/52282365447 实际 7/7 及旧、GIANT_SETTINGS/GLES、TRAIL_SETTINGS marker 均绿；独立全量脚本、SDK 正式构建、内置 CHANGELOG.md 字节一致。
- 超巨型单发独立分类，30 种代表性虚拟花型、5 档虚拟规格，独放或混放一次/每24秒/40秒穿插，巨型配色、拖尾单独保存。新增7段现场长录音，升空、主爆和二次绽放对齐，并保留自然余响。声音共用34段录音，非八尺玉专属录音，第三方来源及许可见 THIRD_PARTY_NOTICES.md。混放、时间线、预览和预算回归通过；手机真实相机、声音、录像及低配帧率待实测。
- 发布 PR #81 CI 52289042141/52289027467，tag `bb10db9c2051981c30cea86de6f46b7ca5225712`，[发布任务 52289679800](https://github.com/l610128078/yanhua/actions/runs/52289679800) 成功，官方与 jsDelivr cdn/Fastly/Gcore 四份实际 APK 哈希、大小完全一致。独立激活使用签名清单 blob `40dd8cc414095ac7e21394ce7008d78cd4a313fb`。CHANGELOG.md 是生产构建输入，不修改已签名版本。

## 上一正式发布 · v1.14.9（2026-12-28）

- [正式 Release v1.14.9](https://github.com/l610128078/yanhua/releases/tag/v1.14.9)，cn.sky.bloom versionCode 42、Android 10+，APK 3,393,425 字节，SHA256 `bdc4d800375eb6f5bbc2e7404b0a3cb1f9d5b1b32eeceb2102f0928ffb886494`；原签名证书 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`；未实机覆盖安装。
- [PR #77](https://github.com/l610128078/yanhua/pull/77) 最终 head `00c7857637a9da84cafffd9ec2d8fb69b818e103`，merge `24be6946e6052499c79b8e382a15060557a8ea31`，tree `9fa85a63d9dcfa72e33f46d5a81ccada0ef9a92b`；独立全回归、正式 SDK 构建及 APK 内置 CHANGELOG.md 字节一致。Android 52278048143/52278038044、双 AOSP 52278048148/52278038067 真实 7/7、旧 marker、TRAIL_SETTINGS、GIANT_SETTINGS 和 GIANT_GLES 双输出通过；同 head 补充 CI 52280349043 成功。
- GiantShow 18 种代表性原创虚拟视觉花型、3 档虚拟规模、独立选择与长按预览。一次只演出一发，不混入普通、地面或全城烟花；世界锚点、投影适配、画质与方向回归通过。key53 普通升空尾迹比例，0/25/50/75/100，巨型与点火片头始终留升空光迹；key54/55 巨型花型与规模。实际手机画面、录像结束和低配帧率尚待实测。
- 发布 PR #78 双 CI 52280767885/52280760735，tag `e060a386205e2175f4bd8d55ea7c1a652841a5c6`，[发布任务 52281372638](https://github.com/l610128078/yanhua/actions/runs/52281372638) 成功；官方和 jsDelivr cdn/Fastly/Gcore 四条 APK 实际下载 SHA256 与大小一致。独立激活使用已验证签名清单 blob `2f2f08428e082d143b70b582ee5f6232db5a133c`。CHANGELOG.md 是生产构建输入，不修改已签名版本。

## 上一正式发布 · v1.14.8（2026-12-28）

- [正式 Release v1.14.8](https://github.com/l610128078/yanhua/releases/tag/v1.14.8)，cn.sky.bloom versionCode 41、Android 10+，APK 3,385,233 字节，SHA256 `d0548918524f008624d5d42d542eb874d4ba8d09dabeef797eb536fc0f618494`，原证书 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`；签名、包名、递增版号通过，未实机覆盖安装。
- [PR #74](https://github.com/l610128078/yanhua/pull/74) 最终 head `7a3daa8d17999446b10f615536757e66b5b2aa97`，merge `efc2f24b78ddec74e76c50e5928c833450f9a602`，tree `deacfef140640d04760af10081fd47b7be6f5694`；独立全回归、正式 SDK 构建、内置 CHANGELOG.md 字节一致，Android 52273967956/52273957884，双 AOSP 52273967751/52273958063 执行真实 7/7、前景 GLES 双输出、历史、作品库/卡片、升空轨迹屏幕与第二 EGL 输出及四项设置可选/持久化 marker 全部通过。
- CityLayer 每朵独立远景花团有同位置、同时间线升空光迹；烟雾、爆响及绽放灯光在爆点后；密集优先画升空尾迹。Lens 亚像素 streak 最小核心覆盖 2.4px、保持投影长度，首次真实 GLES 测试失败后修正通过。Show/Options key49 拖尾密度、keys50–52 升空长度/粗细/密度五档各自独立，默认兼容，低画质仍可调稀疏。916 个合成城景花团逐朵验证，三画质峰值预算及设置回归通过；真实设备帧率和实际相机场景仍待实测。
- 发布 PR #75 CI 52274585111/52274576982，tag `f6e2ebffe4ce9b5775eb3ff0626d4fb4fe4e642d`，发布 [52274897242](https://github.com/l610128078/yanhua/actions/runs/52274897242) 成功，四条实际 APK 下载 SHA256/大小一致，独立激活使用签名清单 blob `06e92b6bc02326bc2d8492c1ddd07fe650268f78`。CHANGELOG.md 为生产构建输入，不修改已签名版本。

## 上一正式发布 · v1.14.7（2026-12-28）

- [正式 Release v1.14.7](https://github.com/l610128078/yanhua/releases/tag/v1.14.7)，`cn.sky.bloom` versionCode 40、Android 10+、APK 3,385,233 字节，SHA256 `b9eca63f4fe863483e960e1d090aadc6bcb8d681c763d9479df00b5acbf6b2d7`；原证书 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`，签名及包名、版本验证通过，原密钥仅留用户私有备份。
- [PR #71](https://github.com/l610128078/yanhua/pull/71) 精确 head `aa891f6f559c896c292daef55cf0146aa2981d2c`，merge `ddde6c3172309f562fdf06ed7e8ebfaf2c194706`，tree `647ad19a0f773ef735b5c7b7ad482619d166718b`；最终独立 scripts/check.sh、SDK正式构建、APK内置CHANGELOG.md字节一致。Android CI 52244966778/52244960725 与双 AOSP 52244966819/52244960714 全绿（真实7/7、作品库、GLES双输出、历史及两宽度/1.5倍字号，卡片标题/状态/按钮齐平及无裁剪）。早期布局失败保留，显式刷新行布局后最终全部通过。
- `ArtEditor.TileRow` 按实际列宽重新排版、同一行动态最大字段高度、状态变化显式重排；空中烟花原拖尾长度三档兼容，新增1.95×/2.65×，独立粗细key48最高2.6×并提亮、默认原效果。TrailCheck 默认点位/能量一致、新最高密度预算通过。`Foreground/Lens` 无可信轮廓的平滑低光遮镜头不误遮，覆盖时弃旧遮罩，合成暗红渐变旧误遮20.9375%→0；恢复枝间与绿色叶间实际天空小孔隙、保留树干/叶片和真实墙体，地面仍要证据。二维估算不是语义/深度；真实深夜、复杂树枝、手持相机、手机录像和低配帧率、大陆网络仍需真机体验。
- 发布 PR #72 CI 52247615200/52247607351，tag `b62d9e91f2757bd46d469036cf1bd280383f5451`，发布工作流 [52248088183](https://github.com/l610128078/yanhua/actions/runs/52248088183) 与 Android 52248088115 成功；官方与 jsDelivr cdn/Fastly/Gcore 四份实际 APK 下载哈希和大小均一致，独立激活已核验签名清单 blob `a4062577a3a93be981786257487bb7b70e4b1473`。CHANGELOG.md是生产构建输入，保持已签名 APK 对应内容。

## 上一正式发布 · v1.14.6（2026-12-28）

- [正式 Release v1.14.6](https://github.com/l610128078/yanhua/releases/tag/v1.14.6)，`cn.sky.bloom` versionCode 39、Android 10+、APK 3,381,137 字节，SHA256 `38a665230f9421a2d7f3a80f1349b7551cd7341916c6242e7cf343b77220d973`；原证书 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`，原签名与递增版本核验通过，签名材料仅保留用户私有备份。
- [PR #67](https://github.com/l610128078/yanhua/pull/67) 原候选 96355d0de58c7d56ffe6611a8aded94cb977d67f，同步主线后 head `2e5854667af0eb3de6859ad22c117548068ad968`，merge `8e1f27c83e1b6b2f6ad6283c5af776961aff4a83`，tree `c75f6faf472d38a76ed171586468f3e93297f684`。独立 scripts/check.sh 全量通过（含地面四方向、楼沿、墙面、暗光和声音），两宽高比 GLES 合成亮墙测试、正式 SDK 构建、内置 CHANGELOG.md 字节一致；同步后 CI 52238540656/52238534697 和 AOSP 52238542299 通过。
- `Foreground` 与 `Lens` 按相机时间对齐姿态、多帧投票与当前画面匹配、按握持方向寻找天空，处理边缘及整体闪烁与横梁窗户遮挡；异常重建采样。`GroundPlane/GroundShow/NearLayer` 连续两次地面证据才放地面烟花，独立地面合成层，预览录像共享结果；不是深度测距，暗光近色及快速移动仍需真机确认。`ArtPanel/ArtEditor` 深色卡片面板、同页预览及调整时长主作品，文字输入、图片处理与危险操作确认统一。源开发对 534 帧合成视频报告旧版大幅遮挡变化6次、新版0次，无原始姿态和实拍Camera2流，不能等同真机。
- 发布 PR #69 CI 52239068979/52239052042，tag `6550925c02c41c247580db4898103e72f0501a26`，发布工作流 [52239340441](https://github.com/l610128078/yanhua/actions/runs/52239340441) 成功，官方与 jsDelivr cdn/Fastly/Gcore 四个实际下载 SHA 和大小均一致，独立激活已验证签名清单 blob `2ac5834c859c0bc0ea6877029421fa1587e280c5`。实际横屏、软键盘、大字号、真实相机和手机录像、复杂现实场景及大陆网络仍需实机验收。CHANGELOG.md 是生产构建输入，保留已签名版本对应内容。

## 上一正式发布 · v1.14.5（2026-12-28）

- [正式 Release v1.14.5](https://github.com/l610128078/yanhua/releases/tag/v1.14.5)，`cn.sky.bloom` versionCode 38、Android 10+、APK 3,372,945 字节，SHA256 `4349ca7b6f9f6ed2129ec454980efd4c4fc301d52c23376932498bb05c87da71`；原证书 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`，保留原签名、递增版本；签名材料不提交。
- [PR #65](https://github.com/l610128078/yanhua/pull/65) 原候选 8b83514dcba583fb5687f662b025a70bd6d4dde7，同步主线保留正式发布信息后 head `d60ecb5bfb717831d40ddb3aee8b1430f1022255`，merge `02fcac9d70cf9640ed7f390b7285b4ab682fcd13`，tree `3273247c92a54b487f3d0092d3f1b63022c177cc`。独立 scripts/check.sh 全量通过、两宽高比 GLES 合成屏保亮墙测试、SDK 正式构建、APK 内置 CHANGELOG.md 字节一致。同步后 CI 52233816705/52233810889，Android AOSP [52233816682](https://github.com/l610128078/yanhua/actions/runs/52233816682) 通过。
- 前景改用上部相连的天空和局部边缘、改进亮墙、窗户、树冠，转动和变焦重采样。主作品按实际笔画和轮廓选位，升空爆开后仍保持原空间。自定义库恢复暂停前选择、横屏滚动、框选容错；历史日志支持离线搜索。真实 Camera2/复杂近色和逆光、快速转身、FPS/录像编码及大陆网络仍需真机验收。
- 发布 PR #66 Android 52234254231/52234248526，tag `395cf4ff4b5fc9399c010b7dc653aed318c4872d`，发布任务 [52234545689](https://github.com/l610128078/yanhua/actions/runs/52234545689) 成功；GitHub 和 jsDelivr cdn/Fastly/Gcore 四份实际 APK 下载哈希与大小全部一致。独立激活清单使用验证过的签名 blob `119deaaf51637f34d722559296acbe2ad602b900`；CHANGELOG.md 为生产构建输入，保留与已签名 APK 一致。

## 上一正式发布 · v1.14.4（2026-12-28）

- 正式 [Release v1.14.4](https://github.com/l610128078/yanhua/releases/tag/v1.14.4)，`cn.sky.bloom` versionCode 37、Android 10+；APK 3,368,849 字节，SHA256 `5a08039d2d5d5329f1d90b264e603722ace1813f5f38273cba24af04502b4908`；原发布证书 SHA256 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`。原签名及递增版本核验，原密钥口令仅用户私有备份。
- [PR #62](https://github.com/l610128078/yanhua/pull/62) 最终 head `ecd4bcaaa88d92df8977c0a702ea0d8aa9fc2dbb`，merge `1f16f6a01a3d90a2617ad76b2092d2e56f3d83fe`，准确源码树 `2a91e006541d5c483f4d3ad1879b743b54a66fe2`。43 组回归、Android CI 52226921146/52226915628、两轮 AOSP 52226921162/52226915594（启动7/7、作品库、实际 GLES 双输出、历史日志及卡片交互均通过）；正式 SDK 构建及 APK 内置 CHANGELOG.md 逐字节一致验证。
- 主作品是普通的真实虚拟空间升空与爆开，成形后持续动态闪烁，保留世界坐标，转向、变焦、临时遮挡正确；不贴屏、不循环重复发射/声音，仅地面不额外发射主作品。自定义库卡片布局与单独设置、短按/长按预览，智能提取优化主体轮廓、孔洞和干扰、手动框选；已存作品须重新导入原图才应用新算法。关于与更新提供本次及历史版本离线日志。详见 `docs/art-hold.md`、`docs/history-grid-subject.md`。CHANGELOG.md 是生产构建输入，发布后不能在不提高版本的情况下重新构建覆盖原 APK。
- 发布 PR #63 的 Android CI 52231612451/52231608487，发布 tag `3ac48f07a5b0c69e37520d383cb1f0037370a354`，发布任务 [52231809814](https://github.com/l610128078/yanhua/actions/runs/52231809814) 成功。GitHub、jsDelivr cdn/Fastly/Gcore 实际下载四份 APK 均匹配签名包哈希和大小。此 PR 独立激活签名清单 blob `54d0dc90a0fe058bcda7fcb84528600ee7f2b1ea`。真实 Camera2、手机 FPS/录像编码、复杂真实图片与大陆设备的网络表现仍待真机验证。

## 上一正式发布 · v1.14.3（2026-12-28）

- 正式 [Release v1.14.3](https://github.com/l610128078/yanhua/releases/tag/v1.14.3)，`cn.sky.bloom` versionCode 36、Android 10+；APK 3,352,400 字节、SHA256 `c212806007315f16f122f31c827d105b1134b41468ea573fcdb1aff5a08844aa`；原发布证书 SHA256 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`。包名、签名、递增版号核验，可覆盖旧版；原密钥和口令保留用户私有备份，不提交。
- 组合 PR [#59](https://github.com/l610128078/yanhua/pull/59) 保留 #58，最终 head `55b7e98da9306fe40ed02e519216e8e452fc209f`、merge `b0094181321a2635c795c4ce33006808d50444f7`、tree `97be8f3fd0061f3b81c0993ec1c99e5dae3ff8be`。76 个正式构建输入与 Git blob 一致、41 组 JVM 回归与 SDK 正式构建通过。初轮 AOSP 52222875949 因测试接收 EGL RGBX 误用 RGBA 失败（artifact 18022000048），修正接收格式，不改生产行为或放宽断言；最终两轮 [52223285439](https://github.com/l610128078/yanhua/actions/runs/52223285439)、[52223291560](https://github.com/l610128078/yanhua/actions/runs/52223291560) 实际 GLES 两输出、日夜房屋树枝、孔洞、关闭/转向失效、启动7/7以及作品库交互全部通过；Android CI [52223285441](https://github.com/l610128078/yanhua/actions/runs/52223285441)、[52223291420](https://github.com/l610128078/yanhua/actions/runs/52223291420) 通过。前景估算宿主 160×160 200 帧 median 1.471ms、p95 3.065ms，非手机性能。
- 发布 PR #60 完整 Android CI [52223975252](https://github.com/l610128078/yanhua/actions/runs/52223975252)，tag `8ca65c16a70cf9d0c754bda5571d7e045352e4c9`，发布任务 [52224303532](https://github.com/l610128078/yanhua/actions/runs/52224303532) 通过。官方 Release 与 jsDelivr cdn/Fastly/Gcore 实际下载均与签名包逐字节相同；更新清单独立激活，其签名源为 blob `00f5c69fff9700aad642b15d2b08b27a250ddcb2`。
- `ArtCollection` v3 保留 v2、旧两份作品迁移；每份时长 3–10 秒、默认5；主文字、主图案各一、独立于普通混放、全局暂停生效；`MainArt` 采用动态火星、布局择位、低画质粒子预算及遮挡。`Foreground/Lens` 使用局部采样RGB、平滑天空与孔洞、GPU恢复实际相机像素、姿态重投影及画面变更失效。详见 `docs/art-hold.md`、`docs/foreground-fix.md`。保留实际真机 Camera2/编码、复杂逆光/色近场景、低配手机 FPS、大陆网络与覆盖安装体验的待验项；二维估算不是精确深度或语义分割。

## 上一正式发布 · v1.14.2（2026-12-28）

- 正式 [Release v1.14.2](https://github.com/l610128078/yanhua/releases/tag/v1.14.2)，包名 `cn.sky.bloom`、versionCode 35、Android 10+，APK 3,344,208 字节、SHA256 `c45d960f474a460324ff70c8e5205270329e15d3e3d291b4a253114a4f7fbf36`。原发布证书 SHA256 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211`，签名、包名、递增版本均校验，可覆盖旧正式版。备份仍由用户私下保存，不提交密钥或口令。
- 含 1.14.1 启动提醒（PR #53/#54；两轮 Android 隔离 7/7）；新混合方案 PR [#55](https://github.com/l610128078/yanhua/pull/55) 合入 9d8816e86595fa5762a7a4c86e020e7ad705996f，与真实 CI 的 tree e4235f2caa6b5bfeedb2794725ac16c7a57527d9 一致。74 个正式构建输入全部与远端 Git blob 匹配。独立 38 组回归、SDK 正式构建、原签名成功；Android CI [52215872152](https://github.com/l610128078/yanhua/actions/runs/52215872152) 及两轮 AOSP 启动与作品库实操 [52215866133](https://github.com/l610128078/yanhua/actions/runs/52215866133)、[52215872212](https://github.com/l610128078/yanhua/actions/runs/52215872212) 成功，包含七项启动检查与真实 UI 迁移/追加文字图片/停用/恢复/重开。空间回归覆盖 8 个方位、4 个景深区间、591 个自定义与 2364 个普通发射槽、城市混合，固定种子峰值 27261 绘制点（非真机 FPS）。
- 发布 PR #56 合入 tag 193682f9323ddb763664c3de558539b4bec5a863，CI [52216478385](https://github.com/l610128078/yanhua/actions/runs/52216478385)、发布作业 [52216769145](https://github.com/l610128078/yanhua/actions/runs/52216769145) 均成功。官方 Release、jsDelivr cdn / Fastly / Gcore 实际下载字节均与签名 APK 一致，更新签名清单独立激活。云端网络验证不等于中国大陆真机测试。
- 作品库 24 个独立文字/图片，旧版两份作品自动兼容；ArtMix 约 20% 常规空中槽和约 1/36 城市小花槽（随机位置、无额外事件），沿用世界坐标和原规格，远距离有界 LOD；缤纷主色随机，图片保留原色，单色统一着色。实际相册图片选择、摄像、录像、真机低配性能和覆盖安装体验仍需用户验证。


## 上一正式发布 · v1.14.0（2026-12-28）

- 当前正式 APK：[GitHub Release](https://github.com/l610128078/yanhua/releases/tag/v1.14.0)，Android 10+，`cn.sky.bloom` versionCode 33、3,340,112 字节，SHA256 `d065f9109076e9ecccd773ea20435322f81df90d1e25de0718f3fb31030653a9`。正式版可用原签名覆盖升级 1.12.4；不建议卸载。原发布证书 SHA256 `45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211` 保持不变。私有密钥和密码保留原用户备份，不上 GitHub。
- 源码合入：PR [#49](https://github.com/l610128078/yanhua/pull/49) 原声与前景遮挡、[#50](https://github.com/l610128078/yanhua/pull/50) 文字与图片烟花；合并 6f5c0bf19e3f74b4bf2e2133198db8913a511dc9（tree 4cc6fdb6aeaa24c878bcb9b0ab6dc82b98cdce17）；发布 tag e10aa3f3f096c6e8866570c426611189cac3b3ac，PR #51 完整 CI [52210810877](https://github.com/l610128078/yanhua/actions/runs/52210810877) 与发布任务 [52211038754](https://github.com/l610128078/yanhua/actions/runs/52211038754) 成功。独立实跑 36 组 `scripts/check.sh`、Android SDK 35 正式构建及原证书、包名、版本核验成功。官方 Release 与 jsDelivr cdn、Fastly、Gcore 三节点实际下载的 APK 字节完全相同；云端网络验证，非大陆真机实测。更新清单以已签名 v1.14.0 为准。
- 1.13：`FieldAudio / Sound / Mix` 用 27 段现场烟花录音按燃放动作及距离选择与立体声定位，保留同步/真实传播选项。没有每种独立录音、独立引信或哨声。素材 CC0 / CC BY-SA 4.0 原许可详见 THIRD_PARTY_NOTICES.md。 `Foreground / Lens / Movie` 采用二维前景估计与姿态重投影，暗光、复杂枝叶或近色可能误判，保留手动校准/关闭。
- 1.14：`ArtEditor / SparkArt / Subject` 在本地选图、智能简化/轮廓、彩色图案和两行文字，最多 1600 粒子、图案自动放大不超过 28%。仅保存粒子和编辑文本，原图不复制、不上传；菜单可预览、试听、关闭、清除。仅地面时暂停自定义。保留原更新、相机、录像与设置键。
- 真机待验：实际 Camera2、建筑/植物遮挡、耳机声像和音画同步、相册选择器、多机型性能、录像与原签名覆盖安装（签名包名版本已核验，未在真机实施）。若需回退，应从可靠源码修复并提高 versionCode，勿要求用户降级。


基线为 [l610128078/yanhua](https://github.com/l610128078/yanhua) 的 [v1.2 源码导入提交](https://github.com/l610128078/yanhua/commit/5880a6c32c199e9bf775ad2171304bc330e02bdc)。后续工程配置和交接文档以 main 为准。应用包名 cn.sky.bloom，当前源码版本 v1.14.8，versionCode 41（当前正式发布以 Releases 和 update.properties 为准），最低 API 29，目标 API 35。项目无服务器、无账号体系，不依赖其他项目。

## 1.14.2 混合自定义烟花

- ArtCollection 是最多 24 个作品的私有有界格式，单次保存保留旧文字、图片及开关迁移状态；ArtEditor 支持多作品添加、独立预览与启用/暂停、删除、全开/全关。SparkArt 与 Subject 保留原图提取规则，不保存源图。
- ArtMix 每 5 个常规空中燃放槽随机选择 1 个自定义作品，作品袋独立洗牌，普通烟花事件数不增加；CityLayer 独立每 36 个全城小烟花槽混合，按距离和画质选择固定上限的点阵 LOD。世界坐标、原槽规模和原几何投影保持一致，图片扩展量仍最多 28%，不按屏幕强制放大。开场不固定自定义主花、编辑预览仍单花展示；仅放地面时保留原地面编排。
- 新主色从现有随机色板选择，不给固定花型强制配色；图案颜色保留逻辑只在缤纷图片生效，固定颜色按用户选择。烟雾和火星热光等自然效果保留。
- ArtMixCheck 检验旧版迁移、最多 24 个条目、独立启用、作品袋、全 8 方位/4 深度区间、世界规格透视、图片原色、随机文字/空中/地面、城市点数与 70000 上限。模拟器测试同时覆盖已有启动提醒和作品库 UI 实际追加、迁移、关闭及重开。真实低配手机视觉可读性、相册实际选择与录制尚待真机实测。

## 1.14.1 启动更新提示

- 从设置返回、重新打开相机或结束拍摄不重复请求。使用 Activity non-configuration instance 保留 LaunchNotice，重建界面不发第二次请求；后台读取仅持有应用上下文，回调交给可重新绑定的启动状态，销毁旧界面时移除观察者。真实独立新启动（包括进程重启）仍检查一次。自动检查只取版本清单，可信新版才提示，5 秒到期即关闭。主动点击进入详情，后续仍走原有签名校验及安装确认。正式版用线上签名清单，验收包只提供设置内本地演示。
- 回归 LaunchNoticeCheck、ReleaseCheck、UpdateNetworkCheck。新增独立 startup-notice CI：Android 实际 Activity 冷启动/重建、临时生成测试密钥签名的更高版本响应、五秒计时、不下载、点击详情、关闭自动检查后手动检查、录制状态下不干扰。仅测试包以隔离 transport 和独立测试公钥替代实际线上响应，正式包仍走原发布证书认证；未假造线上更新清单或 APK。录制状态测试不是实际视频编码测试。真机检查关闭并重启、弱网、拍摄期间返回结果、提醒超时、横竖屏避让和点击路径。更新清单在正式签名发布后同步。

## v1.14.0 自定义主花

- ArtEditor 负责系统文件选择器、文字排版、预览确认和应用私有存储 sparkArt。SparkArt 的点阵上限为 1600，按实际内容边界等比缩放。仅保存编辑文字和粒子，不持有原图 URI。Subject 在 192 像素以内估计边缘底色、清理碎块、抽稀轮廓和内部色点。SparkArt.sizeFactor 依据主体长宽比及有效点数调整主花直径，上限 1.28 倍。
- 1.14.0 历史：Show.featured 曾在世界坐标生成主花，1.14.2 已改为 ArtMix 混合普通发射槽。Session 的首次演示和仅地面燃放不应用自定义。Opening 使用首份作品；后续按轮次继续。关闭自定义不影响原花型选择。
- SparkArtCheck 覆盖文字换行、图案采样、方向、存储、交替、音效、片头和地面隔离。真机检查系统选择器取消、横竖屏重建、透明 PNG、旋转 EXIF、密集场景性能及录制结果。此分支依赖 v1.13.0，正式发布前核对基线和签名。

## v1.13.0 原声与遮挡交接

- 保留 k36 三档，新增 k47 声源，0 为原有，1 为实拍。FieldAudio 按动作分组，Mix.readField 只读独立音库。按 THIRD_PARTY_NOTICES.md 的顺序下载三段原视频，执行 python scripts/field_audio.py 镰仓.webm --check 及 python scripts/field_extra.py EEIM.webm Almanta.webm --check。脚本核对视频 SHA-256 和逐字节 PCM。片段本身不适用仓库非商业限制。
- Lens 的取景采样只读相机，Foreground 根据上部天空色差估计遮挡，失败回退 HorizonMask。自动模式并未测量真实深度。建议真机录制楼顶、树枝、夜间灯窗和黑天空，测试横竖屏、变焦、镜像、快速摇摄、前景穿透和性能。检查蓝牙及有线耳机、录音权限、片头开关、放弃保存和导出同步。
- 执行 bash scripts/check.sh（含 RealityCheck）、SDK 构建和 CI。正式签名、更新清单与 Release 仍由发布流程处理。

## v1.12.4 一键燃放交接

- `IntensityPreset` 管理节奏、编排、主区半径和方向、空中及城市密度、城市远景、地面发射和近景密度、地空模式与地面编排。选最热闹会使用地空同放及环绕燃放，城市密度选中 500%，远景最远 3200 米；`Density.cityFactor` 保留省电 340% / 标准 430% / 高画质 500% 上限。
- `Options` 的设置首页在所有燃放类型下都显示一键模式。其显示状态由现有设置推导，保存/读取仍用原有 SharedPreferences 槽位，无需迁移。
- `Main.overlayProminence` 仅在实际燃放或首秀中减淡附属控件背景；状态文字与停止入口仍清晰，保留底部布局/点击面积和独立点火指引。结束与错误状态恢复原样。
- 回归先跑 `bash scripts/check.sh`，再构建 Debug APK。真机验收：从仅地面/只放空中和较低密集度切为最热闹，确认所有选项；重开设置确认状态；修改一个受管理项应显示自定义；选择标准后恢复日常编排，个人配置不变。转动设备观察四周、抬高看头顶，在不同画质下检查帧率及录制。正式签名与更新清单由发布流程审核后处理。

## 1.14.5 前景与自定义作品验收

- 运行 bash scripts/check.sh。在支持无界面 Mesa 的系统另运行 python scripts/check-foreground-gl.py，检查两种宽高比下亮墙不穿透、开阔天空保留火花。该脚本用二维纹理替代相机输入，真机仍需确认相机预览和导出。
- 前景采用上部天空种子、连通区域和局部边缘；满屏树冠时按绿色回退。主要局限为全黑、逆光、建筑与天空完全同色、快速转身出现的新画面。主作品启动时用实际笔画选择位置，之后保持世界坐标。
- 真机核验横屏滚动、暂停后恢复原选择、图片框选、主图案升空及离线更新日志搜索。正式签名与更新清单需由发布方同步。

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

Release.java 按 versionCode 比较，固定从本仓库派生下载地址。Updates.java 优先读 GitHub Raw，失败后尝试 GitHub Contents API。自动检查在 Main 创建时按 updates/checkOnLaunch 开关发起，默认开启。LaunchNotice 管理空闲显示、超时与主动点击，UpdateStrip 是屏幕覆盖层，不进入录制。手动检查不限间隔。作者名取自本次发布时的 GitHub 资料，改名后在 Updates.java 更新。头像内置于 app/src/main/assets/author.jpg，换头像后在下次构建前替换该文件。系统下载管理器负责直接下载，应用不会自动安装。真机分别核对更新弹窗、关闭网络、录制时无打扰、两条下载路径和覆盖升级。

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
- 1.8.0、1.8.2、1.8.3、1.8.4、1.8.5、1.8.6、1.8.7 与 1.8.8 已正式发布；该阶段更新清单为 1.8.8。发布新版本前应核对签名、版本号和 APK SHA-256。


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


## v1.8.5 设置说明
- SettingHelp.java 维护20个用户可见设置的顺序、中文功能说明与依赖状态提示。k16、k17 为内部位图，不显示。修改设置时更新说明与当前值；设置弹窗同样显示帮助。
- 当燃放半径大于零时，编排说明对应疏朗、热闹、盛典；固定主花仰角时，主花距离不可手动调节，并提示恢复方法。密集度与燃放节奏分别说明，麦克风隐私说明内置在对应设置。
- 通过全部13组自动测试和 Android SDK 编译、原签名验证，并通过 main 保护规则要求的 GitHub Actions verify。v1.8.5 正式 Release 已核对签名 APK、授权文件及 SHA-256；设置卡片与弹窗在不同屏幕尺寸和字体缩放下的显示、选择交互仍需真机验证。

## v1.8.6 更新下载优化
- UpdateNetwork 仅请求公开仓库的 HTTPS 更新清单、Release 资产及 jsDelivr CDN（cdn、fastly、gcore）上固定版本的同一 APK；不会传输账户、照片、视频、GPS 或访问令牌。拒绝任意域名、HTTP、超限响应与跨信任级别重定向，支持超时切换、进度和取消。在云环境实际下载旧版安装包并确认官方及三节点 SHA-256 一致，Java 更新器实际演练直连失败后 CDN 下载并校验成功；未使用中国大陆网络验证。
- Release 清单在原字段后增加 sha256、signature。SHA256withRSA 签名覆盖固定 UTF-8 格式、版本号、版本名、APK 哈希及解码后的更新说明。发布后一份签名清单保留在 main，旧版仍可识别原字段，新版拒绝不可信的新版本清单。CDN 的 main 分支可能短暂缓存旧版本。
- 使用已有的原发布密钥在私有环境中运行 `bash scripts/sign-update-manifest.sh /绝对路径/私钥.p12 sky /绝对路径/密码.txt /绝对路径/update.properties /绝对路径/SkyBloom-版本.apk`，脚本验证 APK 哈希与签名证书，成功生成 signature 后再提交清单。**任何私钥和密码不得进入 Git 或 Actions。** 正式发布 APK 后再激活清单；版本 APK 应同时保留在 Git tag 中 downloads/，旧版原始下载及 CDN 路线依赖此文件。
- Updates 下载至应用私有缓存，校验签名清单、SHA-256、包名、版本及原证书后才原子保存，向系统安装器授予单个 APK 的只读 URI；安装由用户确认。拒绝、取消或截断下载删除临时文件，已验证缓存可用于重试。首次启用安装来源由 Android 系统授权。
- UpdateNetworkCheck 使用隔离传输替身验证清单与 APK 防篡改、直连超时、CDN 接力、重定向限制、取消、截断及版本限制，实际设备安装流程仍需真机确认。

## v1.8.7 除夕万家齐放、视角和多设备适配
- 第七档 k21=6 对应 CityLayer，Show 的主花继续走旧满天强度，CityLayer 独立以24扇区、每扇区16个有随机位置及燃放间隔的虚拟街区产生前中后景小花；不访问或控制真实烟花装置。相对观察者高度可略低于地平线，仅为高处远眺模拟，不判断真实海拔。
- 保护现有前景粒子：城市背景使用5–27个星点/小花、低成本拖尾、视锥早剔除，最多16,000绘制点、2,400个活动事件，主花预算自适应。仅烟雾档位开启才有局部余烟和地平线温暖光晕；仅音量非零才播放少量距离延迟的远处爆响，且限制单帧新远处音效数。退场没有固定预闪点。
- IntensityPreset 保持一键模式只修改密集度、节奏、区域、方位、编排，退出特殊主题编排但保留已选花型、颜色、烟雾、音量、麦克风、相机与其它偏好。由持久化配置推导当前模式，强度字段手改后显示自定义。
- CityDensityCheck 固定随机种子、12个视角量化低空及远花覆盖：旧满天平均16.5朵可见，新万家齐放70.1朵，远花13.7→45.2，低花0.0→39.1；连续至少30朵覆盖100%，最高全局27,603点、城市层1,481点。生成8秒原始模拟并排静音演示，不含参考视频、音频或音乐。实际手机 GPU、相机画面和听感仍需实测。
- k22 视角控制默认传感器手机朝向；手指拖动模式切换瞬间继承当前方向，之后单指控制虚拟 yaw/pitch（有夹角限制），双指缩放独立，短按可点火、录制中点屏不结束；真实相机背景继续由手机实际位置决定。
- ScreenLayout 与 Lens/Session 处理横竖屏和窗口尺寸变化，按 display rotation 重映射传感器轴；录像期间冻结原 Framing 和编码尺寸，屏幕按新窗口比例等比拟合；停止后更新取景。设置页面宽度最多680dp，花型图鉴2/4/8列，短横屏动态预览分为左右两栏。9种手机/平板/折叠/多窗口尺寸、取景比例、拖动归一化、18组自动测试及 SDK 编译与原签名验证通过；不同尺寸的真实 Camera2、视频编码、旋转/折叠及触摸体验尚需 Android 真机验证。

## v1.8.8 独立画质
- Quality.java：k23=0省电、1标准（默认与旧配置一致）、2高画质。密集度与画质分离，强度快捷模式、主题应用不覆盖画质。原有花团生成数量、位置、颜色和独立时序不动。
- 省电对中远处粒子采样、短尾限制、光晕与余烟绘制减负；城市背景仍维持全部街区，限制低画质粒子与拖尾预算。标准逐点保留原渲染，高画质仍共享70,000点硬缓冲与16,000城市层上限，只适当增加细节，不增加燃放地点。
- 省电录像长边960px；标准/高画质1280px，取景与编码按比例，画面不拉伸。录制期间保持开录比例。屏幕实际 Camera2 画面仍由设备相机提供。
- QualityCheck 的固定种子最热闹+浓烟场景，同一可见地点/数量：平均绘制点省电6260.2 vs 标准16247.6（减少约61.5%），烟雾画点294.3 vs 799.1（减少约63.2%）；高画质18414.7。19组自动测试、原签名及 Android SDK 构建通过。云端纯 Java 粒子引擎两轮中省电中位帧1.32–1.37ms，标准2.46–3.40ms；不含实际手机GPU、Camera2、音频驱动、编码、温度与电池，真实低端机表现需真机测试。

## v1.8.9 底部小巧控制与中文文案
- Main 的视角与倍率快捷键从顶部移至点火键左右，短标签手机⇄/拖动⇄、倍率数字，34dp可见胶囊内保留48dp触摸高度和宽度。点击倍率仍恢复1倍，双指缩放不变；点击视角仍保留原切换逻辑，底层SurfaceView不接收按钮点击。
- BottomDock 以窗体实际 dp 与系统栏、DisplayCutout、mandatorySystemGestures 的安全区计算位置；极窄窗口两键位于点火键上方一排，状态置于整个操作区上方，宽平板仍围绕点火键聚拢。保留所有画质及 AR 渲染能力。
- BottomDockCheck 校验10种手机、平板、折叠分屏及横屏、左右/底部安全区，按钮、点火键、状态分离、触控尺寸及低位排布。仍需真实 Android 设备检查系统导航样式、字体缩放、点击与录像观感。
- 22项设置、48种花型与音效、21种烟花秀主题及更新/相机/录制提示统一为更简短的中文；功能与选项编号不变，保留录音授权、更新校验及原作者署名。

## 许可证
软件按 PolyForm Noncommercial 1.0.0 许可；原创文档、演示素材按 CC BY-NC 4.0。二创须保留 NOTICE 中作者署名，禁止商业使用（另行取得授权除外）。第三方文件按自己的原许可，详见 THIRD_PARTY_NOTICES.md。


## v1.9.0 · 仲夏花火夜

- 保留 1.8.9 的设置键和主题编号，主题 5 在非零星档按八段循环。Show.midsummer 负责主花、左右交叉和收尾。Shell.silverRain 使用独立速度与寿命，分画质限制采样。长尾保留余烬，普通烟雾取最多 12 个近期亮点按空间距离加权。
- [参考视频](https://www.bilibili.com/video/BV1JQuZzKEJX/)仅供观察色彩及效果，未包含其视频或音乐。scripts/midsummer.sh 使用 Java 粒子流、实际 GLES 着色器与独立绘制的城市示意背景生成 out/Midsummer.mp4。依赖与 city-preview.sh 相同，请为中间文件预留约 1 GB。
- 共 21 组检查。MidsummerCheck 覆盖三档画质、完整循环、烟雾关闭、扇面及粒子预算。真机重点复核横屏倍率、烟雾叠加、外放回声和录像帧率。签名私钥不得提交。

## v1.9.1 横屏验收

Orientation 读取 show 中独立的 screenMode 偏好（0 跟随系统、1 横屏、2 竖屏）。主界面在开始录制前锁定当前方向，结束、失败或重新进入预览时恢复偏好。烟花预设不改变屏幕方向。

真机检查请分别从桌面快捷方式和相机设置切换，左右横握对准有水平线的场景，检查预览、拖动、双指缩放和保存视频的方向及比例。录制时转动手机，结束后检查方向恢复。另测取消保存、切后台和再次打开。
