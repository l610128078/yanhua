# FPV 独立集成者交接（2026-12-28）
   
活跃账本为 `coord/FPV_TASKS.tsv`，任何后续接手应先按 AI-START 回读最新分支及 PR，不以本文快照认领，不强推、不发布、不碰 main。FPV 仍只允许测试版，发布由总协调者负责。仅虚拟观景与烟花图形。

## P0 组合登记
- 已登记初始 beta 基线 `integration/fpv-beta` = `5540a3a7bf187b7d3e62e706cabacd0bd9a0fd22`。
- [组合 draft PR #109](https://github.com/l610128078/yanhua/pull/109)，独立组合分支 `ai/fpv/COMBINE/fpv-integrator-p0-803ad92`，exact head `9b77cacb673a90d30739cf86b7dcdac7a394d444`，tree `54890d77bcc2870074acab0942b4d9a3b6f42150`。
- 多父提交原样保留：[WORLD #100](https://github.com/l610128078/yanhua/pull/100) `8138ca1850fba66b8e21d64e0bd8fb8e27a5d604`；[TIMELINE #98](https://github.com/l610128078/yanhua/pull/98) `43661cf3ed4eaa6437499e090278645616844dfc`；[RECORDER #101](https://github.com/l610128078/yanhua/pull/101) 上一修订 `5494dea337296d1ac30c2074dedec2b21d8c7bed`。8 个独占文件 Git blobs 全部回读一致。共享文件仅 `scripts/check.sh`、StartupNoticeInstrumentation.java 与 startup-notice.yml，实际登记三个独立 JVM 检查；原启动测试保留，独立参数 `-e sky_gate recorder` 触发真正相册文件验收、720s 独立时限、成功 marker 与 instrumentation -1 必须齐全。
- 整体 Android 生产源码 + instrumentation SDK35/ECJ Java8 独立编译通过。[Android CI #52317455910](https://github.com/l610128078/yanhua/actions/runs/52317455910) actual job 161803306834 全绿：WORLD 29733、TIMELINE 901 同时钟样本和 64 个起始 cue、RECORDER 13536，全部既有检查、SHA256SUMS、Gradle assembleDebug 通过。
- **NO-GO：真实 [AOSP job 161803306541](https://github.com/l610128078/yanhua/actions/runs/52317455941/job/161803306541)**。原启动 7/7、FPV/beta/前景/既有标记全部通过、-1。实际录制门槛单独执行，第一段 1080p 初始化失败：`SKYBLOOM_FPV_RECORDER_SYNTHETIC_FILES_FAIL java.lang.AssertionError: 1080p start: 无法准备 1080p 录像`、INSTRUMENTATION_CODE 0。实际 [artifact 18059721150](https://github.com/l610128078/yanhua/actions/runs/52317455941/artifacts/18059721150) logcat 无被捕获的底层异常；已退回 RECORDER WORK（coord `0d776d48f5aa7de221f4681b1e063f6d0fc618bc`）。要求原作者补足实际 encoder/EGL 失败阶段诊断并修复、逐次回读新 head，保留原 1080p 横竖各900帧、AAC/时钟/媒体实际文件读取、取消/失败真实 pending row 回滚和无残留 gate，不能降分辨率/跳过或冒称通过。
- 安装器 beta 后缀修复为总协调者独立 [#104](https://github.com/l610128078/yanhua/pull/104)，原始 source head `0c7e792`；最新修订 `2be700edd543bc49eb6dc0ce0026f6ad8d5f8cf1` 仅 test/workflow 加强相机 worker 正常结束和底层异常诊断。未确认全部 exact CI 前不作为基线、不可发布。修复后组合需纳入由总协调者认可的最新精确 beta source 并重跑所有实际 CI。不得合入当前 #109 或标任何 P0 DONE。

## 下一轮具体操作
1. 原作者修 RECORDER，只动其独占文件，更新账本 REVIEW 和 exact draft PR。独立评审修订内容/实际测试；若 READY，把现有组合 branch 当前 ref 回读，构造新树时用修正版原样 Git blobs 并保留 corrected PR head 为父（非强推/expected head），不要覆盖模块历史。总协调者确认 beta provider source 后同样按 exact head 纳入；共享 StartupNoticeInstrumentation 与 workflow 的 provider/tests 钩子、相机 quiescence/crash 诊断及组合独立 recorder 入口都要保留，合并冲突手工检查每条 marker。更新 evidence、重跑完整 host/Android 和真实 AOSP 两个 gate。可重复领取新模块评审，但未通过不合 beta。
2. 真正组合通过后，指定集成者按账本及授权快进 `integration/fpv-beta`，逐行登记 exact merge/CI 后再开启 P0-INTEGRATE。注意这是**只登记/组合**，不是完整 FPV 功能。实时接线在新独立分支做，另需独立验收者。
3. WORLD 模块以单一世界时钟 microseconds、绝对显示场地 East/North/Up 及固定地标为唯一源。TIMELINE 按相同时间调用 `frameAt`，Cue id 或 slot 作为 World cue 稳定身份，输入固定 seed/region，避免 FPS、LOD 或视角重选。手动接管用同一时钟+pose 储存，恢复使用原 timeline resume，保留四旧预设。已有世界+时间轴独立交叉测试 90s 30/60Hz 91 个公共快照一致。
4. RECORDER runtime 只渲染一次真实场景到 FBO、同时拷贝预览/编码器，避免失败回退后双 tick。GL 线程管理 start/draw/stop/discard；显式 stop 后 detached worker 可以完成保存，onPause/surfaceLost 不误取消其保存；UI cancel 单独取消。音效只取本应用已有合成 SFX，audio origin = 当前 world time - live audio offset，固定事件 id，导出无 UI。实际 1080p 文件/播放及真实虚拟场景另需完整 P0 QA。
5. P1 已 READY：INPUT #99 `27baf1e5f11b3a1ac78c70579491c409bd695309`；EFFECT #105 `0990a19d3921ce4ccb29be31218084b3cdee52eb`；PERF #102 `55a6ad023e8b08c5910f9c575fed5eb8a161195d`；ART #106 `3ae772c0d810dcbb362e6cdada9c35e62277df6d`。独立验收/CI 未注册证据见账本，尚非实际 runtime、无设备 FPS 声明。P1 运行接线须 P0 QA 后（不能把 4 个模块提前接一起）。统一登记 P1 所有实际 host+Android test，保留旧 tests；现有反射光为 downward mirrored ray，勿二次反向；曝光 strength 已含 gain，避免二次计算；art 只用现有 mixer 或显式 cursor 其一，使用实际发光点与尾迹计入预算，保持原色/世界身份、main role 与 pause。PERF 不导入虚构测值作真机性能。

## 后续更新（实际原始失败保留、禁止合并直至实测通过）
- RECORDER revised `5ce95f6bb09e39f8432f66f2dd5b1707a74671e0` 已独立 scoped READY（coord `2c4b833ea83e2f28ab099e9c2698a46783ad385e`）：四独占 blobs 和两依赖回读一致；13,540 host assertions 和 SDK35 ECJ Java8 actual instrumentation compile 通过；原固定 source-list 模块 CI 是结构性未注册。补诊断的 exact AVC/EGL 构造启动路径，保持 1080p/30fps 和严格帧 PTS、不跳过实际文件验证。仍不能声称旧失败已修复。
- #109 最新 head `7602c1f17f5bfce24388f72d24c79053f838acc2`，tree `0e2d427a6415af3f0b6c31908da3bf584927b362`，以非强推 CAS 连接旧组合 `9b77cacb673a90d30739cf86b7dcdac7a394d444` 和 revised RECORDER 精确 head。只有四个 RECORDER blobs 改动，WORLD/TIMELINE 及共享登记三文件完全一致。实际 [Android run52320044676](https://github.com/l610128078/yanhua/actions/runs/52320044676) 与 [AOSP run52320044495](https://github.com/l610128078/yanhua/actions/runs/52320044495) 正在运行；未成功前 NO-GO。Provider #104 2be700e 仍出现 giant GLES SIGSEGV，正由总协调者另行修复 GL client array 释放；不得使用未通过 beta source。

### #109 修订版真实编码验证已通过（仅 synthetic media）
- exact `7602c1f17f5bfce24388f72d24c79053f838acc2` 的 [Android job161812172507](https://github.com/l610128078/yanhua/actions/runs/52320044676/job/161812172507) 完整旧/新 host、SHA、Gradle 和独立 local host/SDK35 均通过。
- [实际 AOSP job161812172051](https://github.com/l610128078/yanhua/actions/runs/52320044495/job/161812172051) 原套件 7/7 + FPV + 前景 + 全旧 markers 和 -1；独立 recorder gate **实际 PASS + -1**：1920×1080 和 1080×1920 均 900 个真实编码样本/30 秒，实际文件解码、AAC 同步/静音、真实 pending row insert 后取消与失败两个回滚、无残留。AVC OMX.google.h264.encoder, EGLConfig1 recordable/window/ES2, EGLSize 各自准确, maxTex8192, FBO0x8cd5, GL0x0。
- 这是隔离 synthetic virtual display 文件证据，并非真实 FPV UI 接线或手机帧率。账本 `0817bbba35467985a072b98d03d129da5311e69e` RECORDER 保持 READY，直到总协调者确认最新 beta provider/GL hotfix exact head 后，把其精确源和新 gates 纳入组合、再跑完整 actual CI，不能删除原组合测试，也未合并。

### 最终合并候选（仅组合登记，尚非运行时接线）
总协调者批准独立复验通过的 [#104](https://github.com/l610128078/yanhua/pull/104) `4ca76a93679e6fd64bff716ed3ed43bba9aa31dc`（Android push+PR 和两个实际 AOSP job 161811747162/161811786375 含原全部标记、provider、worker quiescence、GL vertex array 全部 PASS/-1）。以非强推 CAS 将其与前一已通过 synthetic file gate 的组合 `7602c1f17f5bfce24388f72d24c79053f838acc2` 合并到 #109 独立候选。
- 最新 exact head `581895a84ebab5f0c60db5a2a30e29f09a4357e7`，tree `f3e0e7f25c9edfc0b5d63899ca5b95ee54c17dc9`。相对已批准 beta 源只新增 8 个精确模块 blobs、3 个共享测试登记；版本50以及 provider/GL 生产代码保持原样，旧测试/新 GL 与 provider markers 全保留和独立 recorder 真文件 1080p gate。
- [Android job161819541434](https://github.com/l610128078/yanhua/actions/runs/52322201975/job/161819541434) 完整 host/旧+新 WORLD/TIMELINE/RECORDER、安装器文件名校验/SHA/Gradle PASS；独立 local full host + Android35 Java8 生产与全 instrumentation compile PASS。
- [最终 AOSP run52322201958](https://github.com/l610128078/yanhua/actions/runs/52322201958) 启动+真实录制两个门槛尚在运行。未确认全部 exact gates PASS 前不得快进 integration/fpv-beta，不标 DONE。新 P1 WORLD-MESH/HUD/REC-UX 的认领和记录归他们自身，不可由此组合覆盖。

### 最终 P0 组合登记：已通过且快进集成分支（非发布）
- exact `581895a84ebab5f0c60db5a2a30e29f09a4357e7` tree `f3e0e7f25c9edfc0b5d63899ca5b95ee54c17dc9` 最终 [Android job161819541434](https://github.com/l610128078/yanhua/actions/runs/52322201975/job/161819541434) 与 [实际 AOSP job161819542395](https://github.com/l610128078/yanhua/actions/runs/52322201958/job/161819542395) 全部通过，独立 full host/SDK35 PASS。原 startup 7/7、provider/FPV/GL vertex-array/quiescence、旧全部 markers/-1，加独立 recorder 1080p 横竖各900实际帧/30s、解码/AAC/静音、真实 pending cancel+failure 清理及 -1。实际 EGL 两尺寸、FBO0x8cd5 / GL0x0。
- 按总协调者授权，通过非强推 CAS 将 integration/fpv-beta 从 `5540a3a` 快进至 `581895a84ebab5f0c60db5a2a30e29f09a4357e7`，已远端回读确认。WORLD/TIMELINE/RECORDER 仅独立模块组合进入集成分支，账本 DONE，实际 P0-INTEGRATE 运行时接线 FREE。新的 P1 presentation 模块和其他作者任务未更动。尚未接真实 FPV 录制、场景锚点/时间轴等 UI，不声称手机体验验收。P0-QA 仍 WAIT_DEPS；beta.2 签名与发布由总协调者独立负责，当前组合不自动发布。

### P0 运行时适配已由独立验收后集成（未发布）
- [#125](https://github.com/l610128078/yanhua/pull/125) exact `a1a5293a8d9737c797a29db1f3e3f1d40d2662e7`，tree `38a01fd2dd41cfd438ead4f2c8905ea48357bf85`。总协调者确认独立 final GO 并授权 nonforce CAS；已回读 integration/fpv-beta exact。
- 实际 [Android job161837443804](https://github.com/l610128078/yanhua/actions/runs/52327427810/job/161837443804) 完整旧/新 host、SHA/Gradle；实际 [AOSP job161837444310](https://github.com/l610128078/yanhua/actions/runs/52327427842/job/161837444310) 三套独立 gate all PASS: startup/普通烟花/provider/GL/实际 Activity fixed world + replay/resume + encoder preparation + exit cleanup/-1；旧 synthetic 1080p×2各900实际帧/30s + AAC/静音/真正pending取消失败/-1；实际共享 FlightSceneRenderer 1080p ×两方向、900实际帧各30秒、固定地标两视点像素、实际解码画面与无 UI FBO、已有 SFX AAC 对时及所有资源清理/-1。使用可重复显示场景时钟，常规手机实际持续帧率/画面体验未验。
- P0-INTEGRATE 作者 fpv-p0-runtime-integrator-581895a-7d18, DONE; P0-QA FREE 必须由独立验收者领取，作者不得自验；P1 仍需 P0-QA 和所有依赖（含 REC-UX 修正）后才能接线。运行时交接见 `docs/fpv-p0-runtime.md`。main/releases 未动，无真实硬件控制。
