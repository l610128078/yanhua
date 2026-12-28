# FPV 任务分解、合同与验收（Issue #93）

## 事实与约束
- 原始 #91 的 `FlightActivity.java` 通过虚拟 GLSurfaceView 显示并用双摇杆接管；尚无 FPV 导出。 `Flight.java` 新烟花随视角/运动生成，已有烟花相对眼睛随移动重算；`BaySky.java` 只估算水面最近四朵烟花的反射。 `FlightCheck.java` 提供模拟覆盖，不是实机性能、完整录制或画面美感证明。
- 基线 #91 的 Android 与启动生命周期 CI 通过仅证明对应旧 head；最新稳定功能合并后的 beta 精确组合需重验。所有下面的模块属于虚拟画面，不与真实车辆、定位、硬件通信或飞控接口发生联系。
- Android APK 默认通知稳定更新，FPV 测试渠道单独签名/校验，需用户主动选择，禁默装/降级；稳定版本不得含 FPV。版本码、签名与渠道由统一发布者集中维护。早期测试版可分阶段发布（明确不足），正式版须最终完成门槛和用户授权。

## P0 · 第一阶段（模块可在 BASE DONE 后并行准备；集成串行）

| 编号 | 目标/独占新文件 | 本模块验收（与整机验收分开） |
|---|---|---|
| WORLD | `FlightWorld.java`, `tests/FlightWorldCheck.java`：原创虚拟海湾、固定岸线/灯光/桥/发射船位置与固定烟花区域；纯数据世界时间和地标 ID。 | 合成场地重复生成一致；虚拟相机静止、转身、移动、回访时地标及已生成虚拟烟花不重新锚定；世界时钟/对象寿命一致；左右边界、零时差与非正常输入安全。 |
| TIMELINE | `FlightTimeline.java`, `tests/FlightTimelineCheck.java`：约30秒预设可重复观景编排（沿虚拟海湾观光、上升/侧览/回眸/俯瞰/拉远），产出虚拟镜头和视觉事件，保留四条原有航线。 | 固定随机种子，各关键时间点和画面事件 30/60 FPS 比较一致且有明确误差报告；不以存在粒子代替构图；暂停/恢复、手动接管后重新观景、自然结束/循环、无画面突变。 |
| RECORDER | `FlightRecorder.java`, `FlightRecorderState.java`, `tests/FlightRecorderCheck.java`, 新 `FlightRecordingInstrumentation.java`：FPV 一键录制、隐藏控件、使用本应用生成的烟花音效、保存相册。 | 先验证状态机、重复操作、取消、失去渲染表面/暂停/异常后资源释放、合法 MediaStore 存储和失败无残留；真正的 1080p 30 FPS、9:16 与 16:9 导出必须经组合版测文件/实际播放（不能只跑 JVM 测试）；初期不包含麦克风/音乐导入。 |
| P0-INTEGRATE | 由指定集成者在 beta 组合分支接线，必要最小改动共享 `Flight.java/FlightActivity.java/BaySky.java/Show.java/Lens.java/Movie.java/Sound.java/Mix.java`，必要的 `scripts/check.sh` 新测试登记和 Android instrumentation 接入。 | 合并候选范围/回读；所有 P0 tests 实际执行，全量标准 检查脚本、Gradle/Android/AOSP CI、渲染离屏着色器、横竖屏有效帧、导出无控件、音画与保存、回归实景摄像/保存。主版本和旧设置选择不受影响。 |
| P0-QA | 独立验收者，不编写生产功能。生成经脱敏测试证据和实机待验清单。 | 30秒实际导出 2 个方向，记录文件时长/分辨率/帧数/音轨/同步、播放、实际画面截图、虚拟地标回访和接管；实机未具备须标未验证；如不通过返工，不标 DONE。 |

## P1 · 观感、操控兼容、性能和现有花型集成

| 编号 | 目标/独占新文件 | 本模块验收 |
|---|---|---|
| INPUT | `FlightControls.java`, `tests/FlightControlsCheck.java`, 新 `FlightControlsInstrumentation.java`：虚拟相机双杆触控，选项切换/松手回正/环视，舒适度减弱选项、手势冲突隔离。 | 实际 Android 触控注入两指、单指松开、ACTION_CANCEL、多点切换、方向变化/后台和离开；无粘连、状态复位，UI 可访问；真机响应/操作舒适需实测。 |
| EFFECT | `FlightEffects.java`, `FlightReflection.java`, `tests/FlightEffectsCheck.java`：虚拟近景火星、烟雾、曝光约束、水面低分辨率反射（可选档位），同镜头对照。 | 同 seed/时间点对比；基础着色器编译、峰值/过曝/闪烁限制、无 NaN/异常；关闭反射及低档近似有回退；无保护音乐或外部素材。不得修改全局渲染或现有相机曝光。 |
| PERF | `FlightQuality.java`, `tests/FlightQualityCheck.java`, 新 `FlightPerformanceInstrumentation.java`：仅 FPV 的画质预算、帧耗采样、稳定降/升档，保留主视觉事件。 | 合成帧耗序列测试降档顺序、迟滞与恢复、设定不超过用户档位；运行时记录 GPU/CPU、长时间内存和实际设备热/掉帧；实验室测值不得冒充真机结论。 |
| ART | `FlightArtBridge.java`, `tests/FlightArtBridgeCheck.java`：接入现存自定义文字、图片、巨型烟花、全城编排的虚拟展示选择，复用已有生成/声画，避免更改其他模式。 | 已有作品库选择/预览/启停/原色、巨型齐放/密度、一键城市烟花、不同距离图案可读性；限制粒子预算和生命周期，不写原始图库，不新增隐私权限。 |
| P1-INTEGRATE | 统一集成者组合 P0 通过版本与上述模块，接共享渲染/界面/声音。 | 全量 Android/启动/既有截图、性能/内存/录制回归；不同档位手机和平板、横/竖屏、手动模式/观察模式；普通实景模式不回退。 |
| DEVICE-QA | 独立验收者汇总实机清单，验证相机体验舒适、相册与音画、触摸和资源。 | 实测至少低配与普通性能级别、横竖屏，多轮虚拟航线与自由观景、长时发热/掉帧、后台/旋转/退出/重进；低配未验证明确 HOLD。真机测试由有实际手机的用户/验收者提供，不以模拟器代替。 |

INPUT/EFFECT/PERF/ART 的独立逻辑可在 BASE 后提前准备但 P1 实际接线在 P0 通过后；共用生命周期/视角对象冲突只由指定集成者裁决。若还未明确 P0 数据合同，则先 HOLD 本模块，不能私设第二套世界系统。

## P2 / P3 · 用户反馈驱动
- ADV：`FlightAdvancedView.java`, `tests/FlightAdvancedViewCheck.java` 仅虚拟观景相机的俯仰/横滚展示、平滑与舒适选项；不实现真实设备控制、真实定位及无线通讯。用户认可 P1 后再领取；默认休闲模式不变。
- EDITOR：`FlightRouteEditor.java`, `tests/FlightRouteEditorCheck.java` 仅虚拟场景内部的观景路线编辑、预览与本地保存；用户同意后再开发，既有四条预设保持可用；非法数据安全拒绝，提供清晰取消/恢复。
- P2-INTEGRATE：独立测试/审核后按 beta 流程集成；不以实际导航接口作为验收。
- EXPLORE：P3 用户反馈/需求评估（摄像头手势和照片快闪，默认不进入实施且不新增摄像头/上传权限）；如用户之后明确授权，另立隐私与 UX 流程。不得通过后台采集、传输或生成受保护音乐。
- RELEASE-GATE：总协调者及独立 reviewer 确认用户选定的 P0/P1、批准实施的 P2 范围已经完整验收、真机缺陷有结论、无高风险/重现阻塞；用户另行确认前 **不合 FPV 到 main，不将任何 FPV 版改正式/Latest**。P3 评估不是上线硬性条件。

## 数据边界（合同，不锁死当前实现细节）
- 单一虚拟世界场景和单调的世界时钟；所有地标、虚拟烟花显示点使用约定坐标；镜头变换计算仅供显示，存量对象不能跟镜头漂移。独立模块以不可变快照或稳定 ID 通信；由 WORLD 定义数据实际签名，TIMELINE/EFFECT/ART 在集成前与其对齐。若并行先写纯逻辑，使用合成假对象/适配器测试，避免各自修改 Flight/Show。
- 视觉事件、虚拟镜头轨迹、帧渲染、导出时间轴、音效调度分开；同 seed/时间与画质变化不改主要编排事件；真实帧耗只能来自真实运行。录制提交时钟和渲染线程资源由统一集成者接线。
- 测试通道由另一个在做的外部任务建立，不得在本板重复做稳定开关、打包、更新清单或签名。所有 FPV 模块的 draft PR 目标只能是实际登记的 beta 集成分支；模块不自发布，不访问签名材料。
- 每个独立模块的新增测试名字唯一。模块作者可在独立分支运行自己的 JVM/Android 测试命令，全量脚本和 workflow 的新增注册统一由集成者处理；禁止使用“未注册测试通过”充当整体 CI。测试必须真正被执行，保留运行日志和必要脱敏证据。

## 统一验收与发布门槛
1. 只使用实际 ledger 中 owner/head、可读到的 draft PR 和最新 beta 分支。审核 diff、共享文件、已有测试是否保留，独立 reviewer 不等于原作者。修复后再审 exact head。
2. 模块级逻辑/局部渲染测试；验收意见写明环境、样本、命令、数量/错误和限制。只有逻辑测试的模块不声称 UI、持久化、相册或录制完成。
3. 用最新 beta 组合分支验证全量 `bash scripts/check.sh`、`sha256sum -c SHA256SUMS`（如对应已登记版本适用）、`./gradlew --no-daemon :app:assembleDebug`，Android SDK 构建、startup lifecycle/AOSP instrumentation；精确组合 head 的必要 workflow 均真实成功，失败时复查错误与原断言，原作者修复，禁止跳过或降标准。
4. 关键 FPV 设备/录制验收需真实文件/截图/操作；远端 CI 上无真实手机不写“真机通过”。Beta 可在明确局限后供用户测试；正式必须达到已批准范围和真实验收要求。
5. 统一发布者核对实际 tag+release 状态为 pre-release，不能成为稳定 Latest；正式与测试 APK 同时校验当前版本码、包名、SHA256、原签名，测试更新清单仅面向 opted-in 客户端。直接下载线路与应用内更新的验证分别记录；不因 GitHub Actions 配额降低测试标准或泄露私人资料。
6. 每阶段完成都更新 `coord/FPV_TASKS.tsv` 的证据（CI URL/merge SHA/独立 reviewer）、当前基线登记与简短交接说明。统一负责人可交接，但未完成工作/权限和锁不能随意抢占。

## 模块组合注册（防止共享测试脚本冲突）

现有 `scripts/check.sh` 固定 Java 源列表、同时编译 `tests/*.java`。按账本新增独占源和顶层测试的独立 draft PR，可能在完整 CI 遇到新类尚未统一登记的真实编译失败。作者只运行明确包含自己新源和测试的独立编译/测试，保存真实结果；不修改共享脚本、不搬走/跳过测试、不把红 CI 说成通过。独立评审的 READY 只代表通过局部范围审核，不能宣称合入或整体通过。若还有其他实际失败，先交原作者修复。

各 P0 模块达到 READY 后，指定集成者从最新已登记的 beta 集成 HEAD 建一条独立组合分支，合入每个经独立验收的精确 head，集中登记新增源码及测试入口，再实际跑旧测试与所有新模块测试、Android 构建、完整 AOSP CI。所有门槛通过前不合入 beta、不标 DONE；组合通过合入 beta 后逐行登记 exact merge 和 CI，才允许 P0-INTEGRATE 领取运行时接线任务，再走独立评审及完整组合 CI。P1 按同样机制。此组合登记不允许偷偷接线或关闭测试，也不触发正式发布。

## P1 增补：可独立并行的虚拟展示模块

以下三项仅依赖已验收 BASE；从当前登记 beta 起点认领。不得修改其他作者文件或引入未合入的源作为强依赖。定义不可变通用输入，使用合成数据验证；统一集成者负责真实接线与全量验收。P0 验收路径保持不变。

| 任务 | 独占文件与范围 | 验收 |
|---|---|---|
| WORLD-MESH | `FlightLandmarkMesh.java`、`tests/FlightLandmarkMeshCheck.java`：原创海湾岸线、桥、船只及建筑的虚拟装饰几何；稳定 ID 与局部几何包围盒，配合 WORLD 的世界坐标契约；不实现真实导航或硬件连接 | 几何有限、固定 ID 与可重复生成、不同视角/画质预算一致、边界输入、仅使用虚拟装饰数据 |
| HUD | `FlightHudLayout.java`、`tests/FlightHudLayoutCheck.java`：手机/平板横竖屏紧凑虚拟观景 HUD，双摇杆与录制控件安全区和隐显布局；不改共享 Activity/现有 INPUT | 不同窗口、系统安全区、字体比例及单手可达性；按钮不重叠/出屏；录制隐显不影响其他控制 |
| REC-UX | `FlightRecordingUi.java`、`tests/FlightRecordingUiCheck.java`：虚拟观景录制按钮、时长/状态、隐藏控件、保存/取消/错误反馈的纯界面状态映射；禁止改 RECORDER 实现或共享 Activity | 状态转换、重复点击防护、取消/失败恢复、无隐私数据、横竖屏与录制隐藏控件映射 |
