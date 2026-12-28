# 天幕烟花 FPV 多 AI 协作入口（2026-12-28）

用途：只开发天幕烟花中的**虚拟 FPV 观景相机与图形场景**。没有真实飞行器控制、物理设备接入、真实导航或其他真实目标功能。阅读 [Issue #93](https://github.com/l610128078/yanhua/issues/93) 和本说明，再看 [任务表](coord/FPV_TASKS.tsv)、[阶段与验收](coord/FPV_PLAN.md)、[集成基线登记](coord/FPV_BASELINE.tsv)。

## 起点与边界
- 本分支 `coord/fpv-live` 仅作协作账本，**不作为 Android 开发基线，不合入 main，不发布 APK**。
- 创建时稳定版为 `v1.14.13` (code46)，main `24cc2ffb0195af1306d104db110c98bc64ce5b96`；FPV 原始 [PR #91](https://github.com/l610128078/yanhua/pull/91) head `e127e38d89d81b24e904653d5a48c3a848b18139`，面向旧版代码。二者均不是自动授权的新增开发起点。现有独立工作正在处理新版测试通道与首个 FPV 测试候选，勿重复接管、覆盖或移动该 PR 分支。
- **等待统一负责人登记** `integration/fpv-beta`（拟定分支名）及实际经验证的初始提交；`FPV_BASELINE.tsv` 未出现 READY、账本对应 BASE 未 DONE 以前，不认领任何实现任务。登记时需确认稳定 1.14.13 功能完整、FPV 基线回归和独立测试通道；实际分支/提交以登记为准。
- 所有 FPV 源码、功能、调试包、试验性更新，直到用户另行明确认可完成并经过统一验收，**只作为测试版**。不将 FPV 合入稳定 main，不发布成 latest，不替换稳定更新清单，不改低现有验收。测试版是可选升级，关闭选项不等于允许降级。仅授权发布者维护测试版 tag、原签名、版本码与独立签名更新清单；两个渠道版本码全局唯一递增。
- 所有任务独立实现，不搬运参考项目代码、音乐、录音或图像；只参考公开的观景节奏与视觉概念，遵守素材/项目许可。优先使用本项目生成的视觉与音效。禁止访问/提交签名私钥、令牌、生产数据、个人照片或收据，测试使用合成数据。

## 新 AI 接手（先认领，再编码）
1. 获取 `coord/fpv-live` 最新 HEAD、表、登记、远端 PR 和分支。不得根据旧截图或历史消息认领。生成唯一代号（如 `fpv-<uuid前12位>`），选择依赖全部 DONE、尚未被认领的 FREE 行；OWNER/分支/时间必填。仅按文件所有权范围工作；若需共享文件，先提方案交统一集成者。
2. 原子认领：读取账本文件 blob SHA 与 coord HEAD，确认该行仍 FREE；只修改该行，将状态 CLAIM、唯一 owner、UTC 时间、当前已登记的 beta 基线完整 SHA 和唯一分支名 `ai/fpv/<TASK>/<代号>` 同次提交。用基于最新 coord HEAD 的正常 fast-forward push，或接口按旧文件 blob SHA 条件更新；拒绝、冲突就重新读新账本重新判断，严禁 force、覆盖、基于旧快照重写其他行。
3. 回读远端最新账本和 HEAD，核实 own claim 完全一致，且拟建独立分支尚不存在；否则停下。**登记成功才**从收到的 beta HEAD 建分支（不是 coord、旧 PR 或 main）。将状态 WORK，按本行范围开发。若后续需要更新基线，先经过集成者同意并记载，不直接改他人分支。
4. 自测：保留已有测试、不调低断言、不跳过失败、测试样本合成；提交精确 SHA、运行命令与结果、适用范围/无法验证项。开指向已登记 beta 集成分支的 draft PR，包含任务编号与 #93、开始基线、代码范围、独立验收步骤；把状态改为 REVIEW，写 PR 链接及 exact head。
5. 原作者不得自审或自行合并。统一验收者独立复查文件范围/逻辑/测试，必要时退回 WORK 并由原作者修复；每次修复变更 head 后原评审失效，需再验。REVIEW 不意味着完成；如果 open draft PR、owner/分支/head 与账本精确一致，可继续认领另一个无依赖冲突的 FREE 任务。完成所有可做任务后汇报，不为抢任务或制造忙碌而改其他模块。
6. 验收者标记 READY（仅该 exact head 独立验收通过）；统一集成者从最新 beta 分支组合、跑完整 CI（见 PLAN），满足其范围后合入 beta 分支并登记 merge SHA 和最终 CI，再标 DONE。模块逻辑通过与全项目/真机验收严格区分。集成者由用户/总协调者指定或更换，需不同于被审模块的作者；接手时读当前 ledger/在途 PR，不重复集成。
7. CLAIM/WORK/REVIEW 若超过 24h 无更新，标风险提交统一协调者核实；不自动抢占，不擅自删除或覆盖其他 AI 的工作。只有协调者确认停工/重新授权并原子更新账本，才能换 owner。状态和证据应从 GitHub 验证，不能靠自报。
8. 任何状态更新同样只改本任务一行并做条件写/回读确认。依赖 READY 不是 DONE。协调者在依赖全部 DONE 且 baseline READY 后将相应 WAIT_BASE / WAIT_DEPS → FREE。止步于未满足依赖。BASE、INTEGRATOR、RELEASE-GATE 为负责人保留行；非授权实现者不得自行领取。

## 任务行字段
`task`, `phase`, `state`, `needs`, `owner`, `claimed_utc`, `base_sha`, `work_branch`, `pr`, `head_sha`, `reviewer`, `evidence`, `merge_sha`, `scope`。空值用 -；单元内不可换行或 Tab。状态 WAIT_BASE / WAIT_DEPS / FREE / CLAIM / WORK / REVIEW / READY / DONE / HOLD；EXTERNAL 为正在其他任务上下文开发，不能抢占；REVIEW 后修改 head 必须重新审。证据使用公开 CI/PR/commit 地址、结果摘要，不上传私人数据。

## 共享文件锁
`Flight.java`, `FlightActivity.java`, `BaySky.java`, `Show.java`, `Lens.java`, `Movie.java`, `Sound.java`, `Mix.java`, `Session.java`, `Main.java`, 全局 `Options.java`、设置键/持久化格式、AndroidManifest、`scripts/check.sh`、`.github/workflows/**`、发布配置、测试清单、更新清单与签名：模块作者仅阅读并提出适配建议，必要改动由当前阶段唯一集成者或明确授权的独立集成分支执行。新类/新测试按 PLAN 对应分配，文件名需改时原子更新本行范围并确认无冲突。不得修改现有稳定测试以逃避失败；不为各模块重复触发大量相同构建。发布权限始终归总协调者。

## 长久建议与常规任务隔离

用户 2026-12-28 23:33 指定非常规/架构级/未批准探索建议归入 [长久建议](https://github.com/l610128078/yanhua/blob/coord/stable-live/LONG_TERM_SUGGESTIONS.md)。除非用户对具体建议明确点名执行，否则保持 HOLD，即便依赖满足、任务为空、收到普通继续指令也不能自动认领、开发、测试或发布。常规已批准任务保持原开发与独立验收流程，不倒退、不抢占。

获用户批准的独立常规扩展见 [FPV 双视角烟花海计划](coord/FPV_DUAL_VIEW_PLAN.md)；除下述提前独立逻辑例外，其余四个实现模块按 P1-INTEGRATE DONE 后解锁，其他 P2 长久建议仍 HOLD。

## 版本发布协调（用户 2026-12-29 00:32 授权）

总协调者奥拜托根据独立验收、精确候选 CI、实际功能证据、原签名和渠道状态，自主决定已批准常规功能的正式/测试版本发布时间，无需逐版征询用户；发布后向用户汇报版本、变更、下载链接和未验证范围。此授权仅给总协调者，不给模块开发者或外部AI自行合并发布的权限，不绕过保护分支、独立验收、实际录制/性能门槛、原签名、平台审批或其他安全限制。非 FPV 功能正式版；包含未完整验收 FPV 功能的版本仅 prerelease，不替换正式 Latest 或签名渠道。FPV 完整开发与既定验收均完成后才由总协调者判断是否适合转正式，长久建议仍必须用户点名，不由此授权自动解锁。无足够证据、阻塞功能不能宣称完成或发布为正式，测试版应清楚告知其实际范围和限制。


## 07:05 用户指定真机验收与独立开发并行

2026-12-29 07:05（北京时间）用户决定 FPV 900 帧实时录像交由其真机测试并继续向下推进；保留 P0-QA WORK/原 owner/原验收，不重复同类模拟器失败测试。只将 FPV-PIP 与 FPV-DUAL-VIEW 的独占纯逻辑提前为 P0-INTEGRATE DONE 后可认领，基于已登记 beta，使用不可变通用输入与合成测试，最多登记 READY；不得注册共享源/测试、修改 Activity/世界/录制器、实际接线、合 beta 或标 DONE。P1-INTEGRATE 仍需 P0-QA DONE 及全部 P1 模块 DONE；FPV-DUAL-INTEGRATE 明确同时依赖 P1-INTEGRATE DONE 与六项模块 DONE；六项注册/合入及最终验收均等待 P1-INTEGRATE DONE，原实录/真机/签名/发布门槛不变。第三位交互与状态专项 AI 优先负责两项，或由其分配不同唯一代号的子代理各领一行；其他 AI 不抢占。其余四项依赖和所有长久 HOLD 保持。
