# P0 独立 QA · 虚拟观景（fpv-qa-1a2bd5617cb-acecb7）

验收目标：#93 的 P0-QA；仅虚拟图像、现有应用内部音效与合成测试，不涉及现实设备、位置或飞行器。以下为独立查阅精确源码与已执行 AOSP 日志结果，不是本次重新执行录制。目标集成提交 `a1a5293a8d9737c797a29db1f3e3f1d40d2662e7`，树 `38a01fd2dd41cfd438ead4f2c8905ea48357bf85`，PR #125 已合并至 integration/fpv-beta。AOSP [run 52327427842/job 161837444310](https://github.com/l610128078/yanhua/actions/runs/52327427842/job/161837444310) 元数据结论 success，head SHA 及树与目标一致；已读取真实日志而非只查看脚本 grep 指令。

## 已证实（AOSP Android 30 / x86_64 / SwiftShader 模拟器）
- 15:38:32Z 输出 `SKYBLOOM_STARTUP_INSTRUMENTED_PASS 7/7`、`SKYBLOOM_FPV_INSTRUMENTED_PASS`、`SKYBLOOM_FPV_RUNTIME_ACTIVITY_PASS`、其余 beta/provider/foreground/art 等基线标记及 -1。精确 `StartupNoticeInstrumentation.java` (8f69914f40679089cefef45c23f109a491074111) 459–496 行打开实际 Activity，等待 GLES 粒子及地标、选择环绕预设、虚拟摇杆接管、恢复原航线时场景时间非回退、明确重播，点击录制验证编码器准备，随即退出；临时文件与 MediaStore baseline 集合一致。
- 15:40:30Z `SKYBLOOM_FPV_RECORDER_SYNTHETIC_FILES_PASS 1920x1080+1080x1920 900 frames each / 30s`、-1；真实 H.264/AAC 解码、音画、静音、取消及失败后真实 pending row 清理；是合成画面，不是 FPV 场景。
- 15:40:30–15:43:57Z 实际共享 `FlightSceneRenderer` 第三门槛：独立可见地标固定投影及视角平移检查，横/竖各 900 帧，分别保存并解码实际视频与音轨，日志在 15:43:57Z 返回 `SKYBLOOM_FPV_RUNTIME_SCENE_FILES_PASS actual shared FlightSceneRenderer 1920x1080+1080x1920 900 frames each / 30s` 与 -1。不是单纯场景逻辑或合成颜色块。
- 精确 `FlightSceneRecordingInstrumentation.java` (109a94e4e462e850a856deee426be56bd106191c) 的 `runClip` 调用与 Activity 共用 `FlightSceneRenderer`、`FlightRecorder`、`Sound`。固定脚本时间，每帧仅一次回调，实际粒子覆盖 ≥750/900，landmarkCount>30；自动停止恰好900，状态 SAVED 且 URI 非空；通过 MediaExtractor 验证两轨、实际分辨率、逐帧 PTS 单调且 30fps 偏差 ≤2ms，实际时长30秒±2ms。MediaMetadataRetriever 对 90/198/430/690/810 帧五个时点的 5×5、8×8 像素块比较共用 FBO 与解码画面（每时点平均 RGB 误差 ≤22），变化 >2 且峰值 >35；AAC 解码 stereo/采样率一致、实际帧总数30秒±3×1024 PCM帧、峰值>512及首音 onset 偏差≤120ms。结束删除测试媒体 URI，缓存/相册行集合回到基线。
- `FlightActivity.java` (ed3fb988bb3c5d46a84a1b8273786bd5991de178) 的录制长按入口重新播放、900帧 cap；recordChanged 通过 SAVED 与 URI 显示保存相册通知；源码与实际共用渲染器证据相符。

## 尚未证明 / HOLD（不要把完整 P0-QA 标 DONE）
- 真实 Activity 测例在编码器准备后明确立即退出（测试源第491–494行），**未**经实际 Activity 用户界面长按→完成900帧→SAVED→验证独立相册条目与实际播放。真实共享渲染器测试通过，但不是该完整 UI 流程。
- 第三门槛确实通过像素比较及机器解码，不等于人工画面观赏验收。仅归档 [artifact 18063643120](https://github.com/l610128078/yanhua/actions/runs/52327427842/artifacts/18063643120)，7008 B，SHA256 16cf0fd3727fb6ebb9d49705df9a9209d6a6ea0f17f7539da922748bc34f8fe3。workflow 仅归档 out/startup-ci 中日志；第三门槛在检查后删除媒体，未保存可独立审看截图或 MP4，不能宣称截图/实际播放验收完成。AOSP pixel sample 通过才是现有事实。
- P0-QA 完整门槛依赖实际横竖屏导出、可观察截图/播放、相册；建议后续专门的 QA 测试仅使用合成数据，在 Activity 中完成一次可验证的录制保存及另一路方向，保留经脱敏的代表帧/小型视觉证据、文件测量摘要；不修改生产逻辑，不跳过旧门槛，不伪称持久化结果。
- 测试脚本场景 30fps 时间轴不等于设备实时每秒30帧：日志显示分别约60–100秒耗时、software encoder，L30=true P30=false。真实手机低端/中端/平板的持续帧率、实际触摸交互、耗电/热降频、平台相册兼容、人眼视觉 QA 尚未验证；设备门槛不得自动放行。

结论：**现有 AOSP 执行结果与源码对应，实际虚拟场景双方向媒体、基线、清理均通过；完整 P0-QA 需要补实际 Activity 保存与可审看的画面证据，HOLD（仅文档提交，交总协调者判断）。** 不合并、不发布、不修改生产代码，不宣称真实设备性能。

## 额外实际 Activity 导出测试（独立 AOSP）— FAILURE / HOLD

- 精确 QA head `7e8d901867feaea29b4a1512c42c44d463e5da0a`（树 `a91fd98486796ebe33948063cdf81f3522287f28`，原生产源码完全不变，差异仅 QA 文档/测试 runner 加法入口/独立测试类/该分支限定的 workflow）。[run 52330922619 / job 161849498842](https://github.com/l610128078/yanhua/actions/runs/52330922619/job/161849498842)：Gradle application + AndroidTest instrumentation 编译成功，Disposable AOSP Android 30 步骤 FAILURE。15:57:28.748Z `Inspect actual Activity long-press replay record landscape`，15:57:31.414Z `SKYBLOOM_P0_ACTUAL_ACTIVITY_EXPORT_QA_FAIL java.lang.AssertionError: recording failed before screenshot`，`INSTRUMENTATION_CODE: 0`。测试实际通过 encoder prepared/900-cap 等待，随后在 ≥120 帧或提前终止的等待条件返回后不再处于 RECORDING，未证实 SAVED 或完成文件；未进入 portrait。无六张截图。
- [artifact 18063933910](https://github.com/l610128078/yanhua/actions/runs/52330922619/artifacts/18063933910) 实际下载并解压：result.txt 696 B、crash.log 0 B、logcat.txt 1671 B（AndroidRuntime startup/exit，无录制器错误原因）。断言行 148 没有带 terminal snapshot 的 phase/frames/reason，不能准确断言具体终态或异常。没有 native crash 证据。
- 源码相关：`FlightRecorderState.due` 按真实单调时钟计算 30Hz outstanding tick，`MAX_CATCH_UP=2`，pending>2 时固定原因“录像未能保持 30 帧/秒”进入 FAILED；`FlightRecorder.draw` 捕获异常时固定原因“录像未能持续 30 帧/秒，已停止”。实际 AOSP SwiftShader 的上一轮脚本渲染+编码 900帧横屏约69.5秒、竖屏约67.9秒（不是稳定实时30FPS）。所以软件模拟器过载是有依据的**假说**，不是已确认故障原因；surface loss/GL异常仍未排除。
- 如总协调者授权，下一步只做一次有针对性的测试诊断：记录同代 phase、frames、limitFrames、reason、成功准备次数与阶段，强化现有失败断言（不放宽任何标准，不更改生产代码/时钟，不用离屏脚本代替 Activity 用户流程）；第一方向失败后不重复第二方向；真实设备或正式性能优化仍需另验。此轮不重跑、不合并、不发布。P0-QA 完整验收仍 HOLD。

## 单次授权诊断结果（2026-12-29 00:03 UTC+8）— 确认真实时钟超时失败

精确 QA head `65e8ccea1dd99f4d98d4f8daeb6553ad8f6ad9bd`，树 `5ed84eba6947089b50b69108f0ef8eb22da7cafe`，仅原 QA test 终态/计时观察及该分支 workflow 日志标签变化。原应用完整生产源码/实时30fps限制/断言/900 cap 未修改。旧失败与日志保留；总协调者仅授权本次诊断。

[run 52332016019/job 161853248498](https://github.com/l610128078/yanhua/actions/runs/52332016019/job/161853248498) Gradle compile PASS，实际 AOSP FAIL。以下实验步骤取实际 UTC 时间戳 16:03：

| 相对实际 long-press 耗时 | 代次/状态 | 帧数/上限 | 证据 |
|---:|---|---|---|
| 218ms | gen0 IDLE | 0/5400 | starts0,replays0 |
| 318ms | gen1 PREPARING | 0/900 | 1920×1080, replays1 |
| 527ms | gen1 RECORDING | 0/900 | starts1，编码器准备通过，实际 UI 长按触发 |
| 738ms | gen1 FAILED | 1/900 | **reason=录像未能保持 30 帧/秒** |
| 739ms | gen1 FAILED | 1/900 | 原严格验收断言失败，`INSTRUMENTATION_CODE: 0` |

精确 `FlightRecorderState.due` 使用单调实际时间，在 pending frame count > MAX_CATCH_UP=2 时设置上面的唯一固定失败原因；本次日志实证是该 realtime overrun 状态，而不再是推测。上一轮共享场景脚本 900 帧在 landscape 约69.5秒、portrait约67.9秒，反映此类 AOSP/SwiftShader 条件下编码/绘制效率不足。不得把原因延伸为已诊断的硬件问题或已证明真机性能；目前仅确认本次模拟器未持续真实30Hz，不能具体区分 CPU、GPU 或编码开销瓶颈。录制在第一方向失败，未进入 portrait、未达 MediaStore SAVED/实际播放、未留代表 JPEG；归档 [artifact 18064589558](https://github.com/l610128078/yanhua/actions/runs/52332016019/artifacts/18064589558)。

结论：**P0-QA HOLD**。已证明严格真实 Activity 导出路径在模拟器不能完成，不是通过。原 P0 共用 renderer 脚本时钟下实际双方向900帧文件/解码/AAC/像素/清理结果仍为真实通过，但不足以代替本次 UI 实时时钟证据。建议：如产品坚持实时录制，保留现有严格约束并在目标实机/性能改进后独立验证；如明确批准使用独立离线渲染模式，应另行设计明确告知非实时、显示进度与取消，并验收真实用户触发和相册保存，不得通过调整测试时钟冒充实时成功。此次不重试、不改生产、不合并/发布，后续由协调者和原 P0 作者决定。
