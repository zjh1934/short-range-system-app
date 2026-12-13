# 端到端实现说明（回答「怎么知道/怎么限制/怎么发布/怎么提交/怎么审核/中转仓」）

## 1. 怎么知道你装了哪些 APP

`apps/InstalledApps.kt`：`queryIntentActivities(ACTION_MAIN + CATEGORY_LAUNCHER)` 拿可启动应用，按包名去重、取 label 排序；Manifest 里 `<queries>` 声明 launcher intent + `QUERY_ALL_PACKAGES`（Android 11+ 包可见性过滤下，无障碍/设备管理类属官方允许用例；本项目侧载分发）。UI 的「已装应用」页可直接列出包名与名称，供后续圈定受管清单。[citation:1][citation:2]

## 2. 怎么限制这些 APP

链路：`engine/GuardService.kt`（无障碍 TYPE_WINDOW_STATE_CHANGED，过滤 self/systemui/android.* 类名，按包名 3s 防抖）→ `Enforcer.decide()` 纯函数（白名单永远放行、受管包默认 Block、时钟异常拦截、验签解锁窗口放行、无快照离线回落锁定）→ `performGlobalAction(GLOBAL_ACTION_HOME)` 踢回桌面 + `OverlayController` 全屏遮罩。防改时间由 `ClockGuard` 用墙钟与 `elapsedRealtime` 差值检测。高权限三级 L0/L1/L2 见 `docs/permissions.md`（阶段 2 接 Shizuku / Dhizuku）。[citation:7][citation:33]

## 3. 怎么给你发布任务

系统侧一次 commit 写私有仓 `state.json`（`tasks[]` + `tts[]`，`version+1`）→ push 工作流发无语义 ntfy tick（阶段 2 落地）→ `SyncWorker` 条件请求发现 ETag 变化 → `RelayClient` 解析 base64 content 为 `Snapshot` → version 单调校验后 `SyncStore` 落库 → `SystemSpeaker` 用 `QUEUE_FLUSH` 播报 + UI 任务卡。当前阶段 1 已具备 15 分钟基线、开屏/手动 catch-up、304 不消耗配额、429 指数退避。[citation:31]

## 4. 你怎么提交任务结果

- **通道 A（推荐先做）**：聊天里把文字/截图/照片发我 → 我按 `docs/验收手册.md` 归档到 `submissions/`，APP 不持写权限，安全模型最干净。
- **通道 B（阶段 3）**：APP 内 `SubmitSheet` 选图/文字 → Room outbox 事务化 + `requestId` 唯一约束 → 经系统侧 API 中转写 `submissions/`。届时 APP 需要写权限或中转服务，另出 ADR。

## 5. 审核这一套

`docs/验收手册.md`：只认证据、逐条对照 `evidence[]`、结论必带 reason、幂等（同 task_id+submission_id 只出一次结论，覆盖用 supersedes）、逾期不自动通过、XP/解锁只绑 approved。结论同时写 `state.json.reviews[]` 与 `decisions/` 归档；APP 只渲染，不自我判定通过。approved 才生成带 Ed25519 签名的 `unlocks[]`。[citation:35]

## 6. 中转仓中间怎么设计

完整设计在私有仓 `docs/中转仓设计.md`（目录结构、字段、写入/读取/唤醒/归档/幂等/安全、dry-run 示例）。要点：`state.json` 唯一权威、归档目录只供人读、`version` 单调、快照 <100KB、写 `.github/workflows` 需 Workflows 权限、唤醒链路必须用 PAT/App 的 commit（GITHUB_TOKEN 的 push 不触发下游工作流）、推送只作唤醒。

## 7. 固定身份

见 ADR-0007：applicationId 固定、4 Secrets 固定签名、versionCode 提交数递增、CI 断言包名与证书指纹 —— 升级不卸载重装。
