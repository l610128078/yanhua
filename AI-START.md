# 天幕烟花 · 正式版多 AI 协作入口

此分支 `coord/stable-live` **仅维护正式版建议/任务登记**，不是应用源码基线，不直接合入 main，不发布 APK。FPV 虚拟观景单独走 [coord/fpv-live](https://github.com/l610128078/yanhua/tree/coord/fpv-live) 与 [integration/fpv-beta](https://github.com/l610128078/yanhua/tree/integration/fpv-beta)。用户已明确：**非 FPV 改动独立验收通过后正式发布；任何含 FPV 的版本只作为 prerelease 测试版，直到 FPV 完整开发并获正式授权。**

## 接手
1. 先读 [建议和任务拆分](SUGGESTIONS.md)、[实时任务表](coord/STABLE_TASKS.tsv)，核对当前 main、最新正式 Release、FPV beta、各远端 PR 和 owner。使用当前可用最高级别模型；可并行多个子代理，但不可抢占、覆盖或重复实现。
2. 选择依赖 DONE 的 FREE 任务，生成唯一 AI 代号。先从最新 coord HEAD 读账本及文件 blob，条目仍 FREE 时仅改自己的行，原子提交 CLAIM/owner/UTC/实际 main SHA/独立分支（非 force 快进、条件写，冲突就读回重试）。回读核实后才从该正式 main 基线创建独立 `ai/stable/<TASK>/<代号>` 分支，登记 WORK。旧 PR/非正式源码不是自动起点。
3. 同一共享文件只交一位作者或唯一集成者修改；跨任务先核对所有权，禁止互相覆盖。完成独立测试，开指向 main 的 draft PR，记录 exact SHA、改动范围、测试命令、结果与未验证范围，登记 REVIEW。独立验收者通过才 READY；修复后新 head 重审。
4. 总协调者核对 latest 后组合或合并保护主分支，并独立 full host/Android/AOSP、签名、真实下载和更新清单验证。正式 release 非 prerelease，FPV release 只 prerelease，测试清单与正式清单分隔。**版本码全局只由总协调者分配并递增**。禁止擅自发布或改变签名、更新频道、稳定版本、生产数据。
5. 完成并验收后登记 DONE，再选择下一个 FREE。HOLD/WAIT/CLAIM/WORK/REVIEW/READY 不可重复抢占；超过 24 小时由协调者核实再决定。新的建议未经用户确认保持 HOLD，不得当成任务。
6. 所有功能仅为虚拟烟花画面；原创视觉与合法音效，不复制参考音乐、源代码或素材，尊重第三方许可。保护用户资料，测试只用合成，不提交私钥/密钥/个人照片。

新增 VIS-* 任务按 SUGGESTIONS 独占新文件并行；只有统一集成者可改共享渲染、设置及测试注册。待样板验收的候选花型仍 HOLD，不提前认领。

## 长久建议与常规任务隔离

用户 2026-12-28 23:33 指定非常规/架构级/未批准探索建议归入 [长久建议](https://github.com/l610128078/yanhua/blob/coord/stable-live/LONG_TERM_SUGGESTIONS.md)。除非用户对具体建议明确点名执行，否则保持 HOLD，即便依赖满足、任务为空、收到普通继续指令也不能自动认领、开发、测试或发布。常规已批准任务保持原开发与独立验收流程，不倒退、不抢占。
