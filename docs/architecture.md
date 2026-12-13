# 架构设计（阶段 0 定稿，指导阶段 1 编码）

## 分层与模块

| 层 | 模块 | 职责 | 不做什么 |
| --- | --- | --- | --- |
| data | `SnapshotRepository` | 唯一入口：条件请求、ETag/version 持久化、Room 落库 | 不做业务决策 |
| data | `LocalStore`（Room + DataStore） | 快照缓存、nonce 去重表、单调时钟水位、外发 outbox | 不直接发网络 |
| sync | `SyncWorker` / `WakeReceiver` / `BootReceiver` | WorkManager 周期与事件调度、推送唤醒、开机重建 | 不解析业务语义 |
| engine | `Enforcer.decide()`（纯函数） | 输入状态 → Allow/Block 决策，可单测 | 不碰 Android 对象 |
| engine | `GuardService`（无障碍）/ `OverlayController` / `UsageProbe` | 探前台、全屏遮罩、踢回桌面、用量统计 | 不签发解锁 |
| engine | 权限后端 `L0/L1/L2` + `BackendManager` | 探活、授权、降级链 | 不静默失效 |
| verify | `SignatureVerifier` / `UnlockManager` / `EvidenceUploader` | Ed25519 验签、nonce、窗口、证据提交 | 不放行未验签指令 |
| ui | Compose 页面 / `LockActivity` | 任务卡、审核结果、倒计时、权限引导 | 不读远端 |
| tts | `SystemSpeaker` | 系统 TTS 封装、初始化竞态、队列 | 不决定播什么 |

依赖方向单向：`ui → data ← sync`、`sync → engine → verify`，禁止反向调用。

## 数据流（一次任务闭环）

1. 系统侧写私有仓 `state.json`，`version+1`，一次 commit。
2. push 触发 relay 工作流 → ntfy 发**无语义 tick**（只唤醒）。
3. APP `WakeReceiver` / 周期 worker 发 `GET .../contents/state.json` + `If-None-Match`。
4. 200 → `SnapshotRepository` 事务落库：校验 `version > last_applied_version`、解析 schema、更新 ETag；304 → 结束。
5. `Enforcer.decide()` 依据新快照重算锁策略；新任务触发 `SystemSpeaker` 播报 + 常驻通知 + UI 更新。
6. 用户提交证据（通道待拍板）→ 归档 `submissions/`。
7. 系统侧审核 → 写 `reviews[]`（approved/rejected + 理由）与 `decisions/` 归档。
8. approved → 生成 `unlocks[]`（Ed25519 签名 + nonce + until）→ APP 验签、nonce 去重、单调时钟检查 → 限时放行 → 过期自动回锁。
9. 任何异常（离线、429、验签失败、服务被杀）→ 回落默认锁定策略 + 高优先级通知。

## 状态机

- **Sync**：Idle → Fetching → (Applied | NotModified | Backoff | DeadLetter)
- **Task**：`issued` → `in_progress` → `submitted` → `approved` | `rejected` → `rewarded` | `expired`（`rejected` 可回到 `in_progress` 重交）
- **Unlock**：`pending` → `verified` → `active(until)` → `expired` | `revoked`；`nonce` 已用即拒
- **LockDecision**：`Allow` | `Block(reason, until, overlayType)`；纯函数，输入=快照+本地水位+前台包名+单调时钟

## 12 个核心技术难点与对策

| # | 难点 | 对策 | 依据 |
| --- | --- | --- | --- |
| 1 | API 配额 | 单文件 + ETag 条件请求，304 不计费 | GitHub 最佳实践 |
| 2 | Doze 失时 | ntfy 唤醒 + setAlarmClock 关键闹钟 + FGS 常驻期提频 | Android Doze 文档 |
| 3 | 前台应用探测 | 无障碍事件为主；UsageStats 250–500ms 轮询为实验性后端；Shizuku 隐藏 API 为进阶 | Halt / AppLock / 知止 |
| 4 | 保活 | FGS + START_STICKY + WorkManager 15min 自检 + BootReceiver + 电池优化白名单 + 国产 ROM 白名单 | StopScrolling / Halt |
| 5 | 遮罩被绕 | 全屏 overlay + `performGlobalAction(HOME)`；`setShowWhenLocked(true)`；全屏 intent 通知兜底 | Brig / Halt |
| 6 | 用户自关权限 | L2 DO：`setUninstallBlocked` / `setUserControlDisabledPackages` / `setApplicationHidden`；L1/L0 探活降级 + 高优先级通知 | Dhizuku / DPM |
| 7 | 改系统时间作弊 | `elapsedRealtime` + 开机次数交叉校验；DO 可用 `setAutoTimeEnabled`；单调时钟水位 | StopScrolling / Ed25519 许可 |
| 8 | 指令伪造/重放 | Ed25519 验签 + nonce 唯一约束 + expiresAt + deviceHash + 公钥指纹多点校验 | 离线许可体系 |
| 9 | 离线可用 | 本地快照按 until/deadline 自行生效；默认态是锁；外发 outbox 事务化 | offline sync 实践 |
| 10 | TTS 竞态 | 缓存 pendingUtterance，等 isTtsReady；QUEUE_FLUSH + utteranceId | Android TTS 文档 |
| 11 | 幂等 | version 单调 + last_applied_version + 唯一工作名 KEEP + Room 唯一约束 | WorkManager/Room 实践 |
| 12 | 国产 ROM 兼容 | 机型识别 → 自启动/后台弹出界面/关联启动一键跳转；失败兜底通知 | 知止 / StopScrolling |

## 技术栈（阶段 1 起）

Kotlin + Jetpack Compose（Material 3）、Room + DataStore、WorkManager、OkHttp + kotlinx.serialization、android.speech.tts.TextToSpeech、Jetpack Glance（锁屏 widget）、Ed25519 验签用成熟库（Tink / BouncyCastle，公钥内置）、Shizuku / Dhizuku API 作为可选后端。JDK 17（CI 用 Temurin 17，与主流开源项目一致）。


## 阶段 1 代码落地映射（2026-12-14）

`data/`（StateModels、SyncStore）→ `sync/`（RelayClient、SyncWorker、BootReceiver）→ `engine/`（Enforcer、GuardService、OverlayController、ClockGuard）→ `tts/`、`apps/`、`verify/`、`ui/`。依赖方向单向；纯函数 `Enforcer` 与数据类不依赖 Android，8 个 JVM 单测通过。**存储层按 ADR-0009 调整为 SharedPreferences**，Room outbox 延后阶段 3。来源逐文件见 `docs/code-provenance.md`。
