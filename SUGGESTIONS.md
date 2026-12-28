# 正式版建议列表及任务拆分（2026-12-28）

来自用户已明确需求，实时状态以 [任务表](coord/STABLE_TASKS.tsv) 为准，不在此重复写动态状态。现有正式版 v1.14.16/code49，不含 FPV；独立 FPV beta lane 见 [Issue #93](https://github.com/l610128078/yanhua/issues/93)。

| 任务 | 内容 | 依赖/所有权 | 验收 |
|---|---|---|---|
| ART-RANGE | 自定义烟花的虚拟空间距离上下限；默认关闭、保留原随机行为；主作品与普通/城市混放遵守范围，不改变画面缩放。 | 与 ART-360 同作者/同分支，涉及 Show/Art/Options 共用设置 | 上下限及持久化迁移、近远和主/混放、普通/地面/巨型不受影响、横竖屏 |
| ART-360 | 每个自定义作品可独立选择跟随总设定、360° 或仅当前编排范围，不影响其他作品、普通烟花；保持世界锚点。 | 与 ART-RANGE 统一提交，避免同一共享文件并行冲突 | 混放多个不同选项，总设定开/关的对照，默认迁移，空间/预算 |
| ART-REVIEW | 以上联动由独立审查人验收；不通过退原作者修订。 | 两项开发 draft PR | exact source、full host/Android/AOSP、无FPV源码、原签名与四线下载 |
| ART-RELEASE | 合格后正式发布；独立 beta 后续需验证移植且 versionCode 高于稳定版及前一 beta。 | ART-REVIEW 通过；仅授权发布者 | 双渠道准确、稳定/latest 保持 FPV-free |
| UPDATE-PROVIDER | 正确处理 beta APK 名称的应用内安装入口。 | 正式维护 1.14.16 已发布 | 实际 resolver fixture，通过正式版CI；实际系统安装链路另见下项 |
| INSTALL-SMOKE | 经授权的独立 AOSP 正式版→beta 应用内升级验证，不能以手动安装充数。 | 等待独立 beta 回归全绿/独立发布，既有 FPV QA | 下载→系统安装器→新版启动/保留设置，记录实际结果 |
| RENDER-STABLE | 共享 GLES 绘制状态维护建议，先等 FPV 修复的充分实测证据再由协调者决定独立正式版修复范围。 | HOLD，不会自动认领或混入 FPV | 不降验收、不改变画质；独立测试 |

任务可以并行，但 ART-RANGE 与 ART-360 共用核心代码以及存档，已分配同一开发者以避免冲突。新增建议由用户确认后拆分为 FREE，底层共享文件必须明确锁定。各阶段均使用独立复验，不将局部断言通过当成完整功能。

## Issue #93 第四节 · 正式版视觉模块

以下 8 项已拆为可并行认领的独立视觉算法/数据适配模块，仅开发数字烟花显示，不涉及真实材料、真实发射装置等。每位作者只新增所列源/测试文件，以不可变通用数据和合成样本检查；不改现有 `Show/Lens/Options/Quality/Flowers/GiantShow/GroundEffects` 等共享文件，不引入其他未合入模块。真实渲染接线、全量测试注册与设置/持久化统一归 VIS-STYLE 集成者；与正在进行的 ART-RANGE/ART-360 共享区域不得冲突。兼容已有默认参数、花型/距离/时间和画质档位。

| 任务 | 独占新文件与范围 | 验收 |
|---|---|---|
| VIS-SPARK | `CinematicSpark.java`、`tests/CinematicSparkCheck.java`：火星亮芯、彩色主体、光晕与原创碎屑显示参数 | 固定样本金柳分层清晰、寿命和透明度有界、无额外全局粒子分配 |
| VIS-TRAIL | `CinematicTrail.java`、`tests/CinematicTrailCheck.java`：拖尾连续性、粗细长度、冷却色和虚拟风向；兼顾升空尾迹显示参数 | 同样本与旧轨迹对照，尾迹渐细、无跳变或凭空出现；不改燃放位置或事件 |
| VIS-GLOW | `CinematicGlow.java`、`tests/CinematicGlowCheck.java`：独立辉光与曝光曲线，亮部和暗部细节保留 | 多花叠加有界、不误提亮相机背景；默认与关闭档兼容 |
| VIS-SMOKE | `CinematicSmoke.java`、`tests/CinematicSmokeCheck.java`：虚拟烟雾膨胀漂移、残烟受后续色光、地面发射烟雾与光照参数 | 红蓝两次虚拟色光对照、生命周期与叠加预算、关闭时旧画面不变 |
| VIS-PALETTE | `CinematicPalette.java`、`tests/CinematicPaletteCheck.java`：阶段配色和预设：皇家鎏金、冰晶银蓝、樱花绯红、翡翠流金、紫罗星河、赤焰金雨、极光幻彩、香槟玫瑰 | 确定性、固定色/缤纷与图片原色保真、旧预设不变 |
| VIS-BLOOM | `CinematicBloom.java`、`tests/CinematicBloomCheck.java`：普通花型视觉分层、错时点亮、余烬回闪的纯显示编排 | 同 seed 的事件与花型轮廓不变、普通金柳对照、生命周期有界 |
| VIS-GIANT | `CinematicGiant.java`、`tests/CinematicGiantCheck.java`：超巨型单发虚拟画面样板的多阶段视觉、拖尾与余烬表现；保留尺寸、选择与密度设定 | 巨型金冠/万丈鎏金显示样板、近远透视一致、多选/混放不退化 |
| VIS-BUDGET | `CinematicBudget.java`、`tests/CinematicBudgetCheck.java`：普通实景烟花绘制预算，按真实帧耗候选降档、迟滞恢复 | 合成帧耗序列可复测；主花型和时间保持；设备 GPU/CPU 实测另列验收 |

- VIS-STYLE：独立各模块通过精确审查后，由统一集成者组合登记、完整 CI，再接线。新增「电影化」风格，默认保留旧观感，辉光等属性使用现有入口或新增必要且有说明的设置。
- VIS-QA：相同 seed、机位和时间点进行普通金柳/巨型金冠对照，AR、预览、录像、横竖屏、低配与普通设备；无实机证据须明确写未验证。FPV 兼容另在 beta 分支验收。
- VIS-RELEASE：通过独立验收及正式发布门槛后由协调者发布；不包含 FPV。版本号集中分配。
- VIS-FLOWERS：候选千轮菊海、银河星瀑、极光星环、碎金流苏、冰晶爆闪、樱花漫天、星云漩涡、七彩变色菊、流星穿云。样板通过后逐项拆分，优先升级已有相近花型，暂 HOLD。

独立新增测试可能因现有固定源码注册列表导致单模块完整 CI 编译红；不能声称全部通过。先明确执行独立源及测试，提交真实证据。统一集成者组合所有经审查的准确提交，注册全部测试并运行完整检查后才登记 DONE；禁止为了绿灯删测试或改断言。
