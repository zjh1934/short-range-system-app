# 系统任务协作协议（我发布 / 你提交 / 我审核）

> 与「只信验收结果，不信一句完成了」对称：本系统里**没有任何一步靠自报生效**。

## 角色

| 角色 | 能力 | 限制 |
| --- | --- | --- |
| 系统（AI） | 发布任务、定义证据要求、审核、签发奖励/惩罚、写 `state.json` | 只在被唤起时行动；不直接操作手机 |
| 中转仓 | 承载唯一权威状态 | 私密，APP 只读 |
| APP | 播报、展示、锁机、验签执行、收集证据 | 不自我判定通过、不自行放行 |
| 用户 | 执行任务、提交证据、申诉 | 不能自行改状态/解锁 |

## 任务状态机

```
draft(任务池) → issued → in_progress → submitted → approved → rewarded
                  │            │            │          └→ rejected → in_progress（可重交）
                  └→ expired   └→ expired  └→ expired
```

- 每个状态迁移都由系统侧一次 commit 写 `state.json` 触发；APP 只做 `version` 单调校验后渲染。
- 任务字段：`id / title / tts / deadline / evidence[] / status / reward / issued_at`。
- **发布动作**：系统写 `tasks[]` + `tts[]`，`version+1` → 唤醒链路 → TTS 播报 + 任务卡 + 常驻通知。

## 证据类型（`evidence[]`）

| 类型 | 适合任务 | 判定要点 |
| --- | --- | --- |
| `text` | 读书笔记、总结、计划 | 与任务要求相关、达到字数/要素 |
| `photo` / `screenshot` | 运动、出门、整理、屏幕时长 | 内容与任务一致、非复用旧图（QuestPhone AI Snap / GroundTruth proof image） |
| `usage_stats` | 专注时长、限额达标 | 来自 `UsageStatsManager` 本地统计，单调时钟防改时间 |
| `health_connect` | 步数、运动 | QuestPhone 的 Health Connect 集成思路 |
| `check_in` | 低风险习惯 | Swift Mark 式轻打卡，仅作辅助，不单独触发解锁 |

**提交通道待拍板**：
- A（推荐先做）聊天里直接发给我 → 我归档到 `submissions/` 并审核。APP 不需要写权限，安全模型最干净。
- B：APP 内提交 → 需要写权限（或经系统侧 API 中转），`state.json` 的 `submissions[]` 与 outbox 幂等设计要多一层；阶段 3 再上。

## 审核准则（我侧必须遵守）

1. **只认证据**：逐条对照 `evidence[]` 要求，不接受「做完了」。
2. **结论必带理由**：`approved` / `rejected` 都写 `reason`；驳回给出可执行的重交指引。
3. **幂等**：同一 `task_id` + 同一 `submission_id` 只出一次结论；结论同时写 `state.json.reviews[]` 与 `decisions/` 归档。
4. **时效**：`submitted` 后尽量在下一个交互窗口内给结论；超时不自动通过（默认态是锁）。
5. **留痕**：归档文件人可读，含任务快照、证据索引、结论、理由、时间、version。

## 奖励与惩罚

- **奖励**：approved → 生成 `unlocks[]`（Ed25519 签名 + nonce + `until` + 包名白名单）→ APP 验签后限时放行 → 到点自动回锁。可叠加 XP / 连续天数 / 等级（GroundTruth 的「XP 只绑定到 approved submission」）。
- **惩罚/默认**：`lock_policy` 默认拦截受管包名；驳回、逾期、作弊嫌疑 → 锁策略不变或收紧（例如缩短下次解锁时长）；不搞「罚你不能用手机」这种影响基本通信的设计，拨号/短信/系统设置永远白名单。
- **申诉**：用户可提交补充说明 → 我重审 → 新 decision supersedes 旧结论。
- **紧急逃生**：解锁窗口超时自动放开受管包（可选，防止出问题时手机不可用）；保留 `setAlarmClock` 本地兜底与系统侧手动撤销/黑名单。

## 「系统感」怎么来（自动发布）

我只在被唤起时行动，所以：
1. 私有仓 `docs/任务模板.md` 预置任务池（早/晚/周末/阅读/运动等模板）。
2. 定时委托 / 外部定时器在指定时间唤起我发布任务（push 型，不用 Actions schedule 做准实时）。
3. relay 仓可选一个工作流按时间片从任务池写入 `state.json`（注意 schedule 延迟，仅做兜底）。
4. 固定作息先做 3–5 条，形成「系统每天下任务」的体感，再逐步扩展。

## TTS 文案模板

- 发布：「新任务已发布：{title}。截止时间 {deadline}，需要提交 {evidence}。」
- 驳回：「任务 {id} 审核未通过：{reason}。请重新提交。」
- 通过：「任务 {id} 验收通过。解锁 {packages} {minutes} 分钟。」
- 播报统一走 `QUEUE_FLUSH`，静音/引擎不可用时降级为高优先级通知 + 界面大字展示。


## 阶段 1 实现映射

发布任务→`state.json` 与 `SyncWorker`；提交证据→通道 A 聊天归档（阶段 3 才做 APP 内 outbox）；审核→`docs/验收手册.md` + `reviews[]`/`decisions/`；奖励→`unlocks[]`（阶段 3 前 UnlockGate 只做结构校验、不放行）；UI→`ui/SystemScreen.kt` 渲染任务/审核/解锁状态。端到端细节见 `docs/implementation-notes.md`，中转仓结构见私有仓 `docs/中转仓设计.md`。
