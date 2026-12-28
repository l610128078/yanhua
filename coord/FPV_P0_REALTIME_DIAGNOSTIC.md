# P0 实时 30 FPS 录像诊断（只测量；未经批准不修改生产）

## 范围、真相
- 当前 beta 运行时 exact `a1a5293a8d9737c797a29db1f3e3f1d40d2662e7`；之前 #125 已通过 2×900 帧共享实际场景 renderer、实际媒体验证（脚本显示时钟，不是墙钟实时 FPS）。
- 独立 P0-QA 实际 Activity [run52332016019/job161853248498](https://github.com/l610128078/yanhua/actions/runs/52332016019/job/161853248498)：真实墙钟，STANDARD/音量2/1920×1080，Activity 编码器启动成功；527ms 观察 RECORDING 0 帧，到738ms FAILED 1/900，`录像未能保持 30 帧/秒`。实际 QA HOLD，明确不是成功。
- 总协调者一次性批准的隔离测量分支 `ai/fpv/P0-DIAG/fpv-timing-a1a5293-01`，exact head `542ba57d66f90fb5fbad367cee21857809cdca54` tree `53e8501cbc95b3c5bab167a15de42b67024b2adf`，直接父 a1a5293a8d9737c797a29db1f3e3f1d40d2662e7。只有测试 runner、一次分支限制 CI、预分配 timestamp hooks，无 glFinish、无每帧日志、无人工延时；FlightRecorderState/Flight/Show/settings/manifest/version 不变，不修改 MAX_CATCH_UP=2 或真实时钟。不得合并到任何产品分支。
- 实际测量 [run52334289771/job161861023493](https://github.com/l610128078/yanhua/actions/runs/52334289771/job/161861023493)，Android30 x86_64 pixel_4、SwiftShader 4GB/2cores，无 GPU passthrough、无 camera/mic 权限。Gradle/build PASS；唯一一次严格 actual STANDARD、音量2、1080p landscape/30fps/900 真实尝试失败 frame1/900，同样原因，code0。日志保留1天，未上传任何视频、APK、截图。

## 真实测量（ms）
仅 1 个成功提交的帧后失败，不是假设连续 FPS；调用者墙钟时长非 GPU query，异步渲染工作可能在后续 EGL call 中被等待。
| 阶段 | 时长 |
|---|---:|
| Replay 重置（早于 READY） | 77.544 |
| 音效准备（早于 READY） | 95.313 |
| 录像准备（早于 READY） | 367.127 |
| 其中 Video/Target 初始化 | 200.140 / 165.548 |
| READY→第一个 onDrawFrame | 0.081 |
| 第一帧完整 callback | **410.602** |
| 第一帧录制 tick | 375.467 |
| FBO 整体 scene callback | 5.729 |
| 其内世界同步 CPU | 0.408 |
| 其内 Show 点数据生成 CPU（13 points） | 0.097 |
| 其内背景/地标/粒子 GL 提交 | 0.044 / 0.700 / 0.014 |
| 编码 target 提交总计 | **340.312** |
| 其内 encoder makeCurrent | 3.984 |
| 其内 FBO texture blit | 105.590 |
| 其内 presentation+eglSwapBuffers | 167.841 |
| 其内 restore preview context | 62.856 |
| Video.drain | 29.414 |
| Preview retained texture blit | 34.146 |
| 第一个 callback return→下次 callback | 47.811 |
| READY→第二次 due | 458.504 |
| 第二次 due | -1 |
| abort cleanup | 182.093 |

结论：首帧编码 surface 交换/GL 工作等待占完整 callback 约83%，而虚拟世界同步和 Show 点数据 CPU 小于0.6ms（首帧仅13点，不代表盛大烟花所有帧）。不能单凭这次说“编码芯片一定慢”：没有 GPU 计时，异步工作可能在 blit/swap/current/restore 等处等待。旧 LOW 脚本场景900帧真实输出约68–69s（约13fps）的软模拟器证据表明不仅可能首帧惰性初始化，还有持续吞吐不足；STANDARD 实际后续帧无数据、真机无数据，不能外推手机或声称流畅。

## 建议（未批准实施，明确优先级）
1. **低风险保真候选**：单次预热惰性 blit shader/FBO/recordable EGL 相关路径于 PREPARING→READY 之前，**不** swap codec surface、不提交 dummy/额外 PTS sample、不走真实世界/声画 time 或事件；画面完全覆盖时删除冗余 clear（保持 letterbox 黑边），BaySky 反射只计算非零 tint 项（原无效灯计算结果为零）；先通过同 seed/时间的像素/示例回归，原 1080p/30/900、旧测试及真实媒体 gate 保持，P1 EFFECT/PERF/MESH 协作避免重复和覆盖。首帧交换仍可能过慢且不能保证软 emu 持续30fps。
2. **中高风险结构候选**（只在真机诊断/总协调者与用户明确批准后）：同一场景/FBO，独立 encoder EGL 共享 context/worker、有界 texture/fence queue，将 codec backpressure 和 preview 分离；生产/消费均必须真实 30fps，禁止补重复帧或悄悄丢帧，队列不可无界，不改 MAX_CATCH_UP。通过 actual Activity 横竖、保留用户控制/UI-free 画面、audio sync、后台/退出、断开/清理、真机。仅预览减少冗余交换也是单独权衡，不能偷偷降低编码分辨率、fps 或主画面质量。
3. **可选另一个用途**：若用户明确批准，新增独立说明“慢速生成30秒预设视频”（脚本场景逐帧真实编码，输出仍900/30s，可耗时>30s，有进度，非实时操控）。不得替换真实实时录制，不把脚本时钟作为实际实时验收的替代。用户真实实时功能遇到不足须明确失败原因。
4. **必要门槛**：独立真实手机测量的实际 1080p/30fps/900，不用软件模拟器的失败声称真实手机一定不行；也不用模拟器脚本时钟成功声称真实手机流畅。P0-QA HOLD，禁止将该诊断分支合入、发布、重复盲目 CI、放宽时序标准。P1 依当前批准任务/依赖，未经授权不抢占。
