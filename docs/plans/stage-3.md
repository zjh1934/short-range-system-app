# 阶段 3 计划（闭环与真机）

| # | 任务 | 验收标准 |
| --- | --- | --- |
| 1 | Ed25519 验签闭环 | ✅ 已落地：`SignatureVerifier` + `UnlockGate` + `SyncWorker` 接入 + 12 个单测；ADR-0013 |
| 2 | 签发工具 | ✅ `tools/sign_unlock.py`，canonical 与 Kotlin 一致 |
| 3 | L2 Binder 代理冻结 | ⏳ 阶段 2.5：Dhizuku `binderWrapper(DPM)` 真实调用 `setApplicationHidden` 等 |
| 4 | 提交通道 B（APP 内 outbox） | ⏳ 待用户拍板：Room outbox + `requestId` 唯一约束 + 系统侧中转 |
| 5 | 真机验证 | ⏳ 用户侧：装 APK → 开权限 → 填只读 PAT → 配 ntfy → 发一条 dry-run 任务 → 完整闭环 |
| 6 | 凭据轮换 | ⏳ classic PAT → 细粒度 PAT / GitHub App |

## 阶段 3 验收记录（2026-12-14）

| # | 结果 | 证据 |
| --- | --- | --- |
| 1 Ed25519 验签闭环 | ✅ | `SignatureVerifier` 12 个单测 + `UnlockGate` + `SyncWorker` 接入 + `Enforcer` 窗口判定/过期回锁 |
| 2 签发工具 | ✅ | `tools/sign_unlock.py`，canonical 与 Kotlin 一致；私钥不入库 |
| 3–6 | ⏳ | 见 STATE.md「下一步」与「阻塞」 |

最终 CI：run **49158004517 success**，30 个单测全过，artifact `short-range-system-0.1.79-79`。

纠偏轮最终 CI：run **49160265924 success**，35 单测全过，Release `v0.1.86` / artifact `short-range-system-0.1.86-86`。

## 角色纠偏轮追加（2026-12-14，ADR-0015）

| # | 结果 | 证据 |
| --- | --- | --- |
| 7 系统流角色定位与产品宪法 | ✅ | `docs/系统设定.md`、ADR-0015、`PROJECT.md` 角色不变量 |
| 8 协议 v2 + 第一条真实主线任务 | ✅ | 私密仓 `state.json` v2 / schema / `tasks/task-001.md`；公开仓 `StateModels.kt` v2 |
| 9 系统播报与面板改版 | ✅ | `SystemCopy.kt` + 5 个单测、`SystemScreen.kt` 系统面板、`SyncWorker` 去重播报、执行端口吻统一 |
| 10 工程文件与 GitHub 界面 | ✅ | 本文件、DECISIONS、README、research 第四轮、code-provenance、仓库描述/topics |
