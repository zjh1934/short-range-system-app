# 阶段 2 计划（锁机引擎与高权限）

| # | 任务 | 验收标准 |
| --- | --- | --- |
| 1 | 前台服务守护 + `GuardHealthWorker` 15 分钟自检 + BootReceiver 重建 | 服务被杀后有高优先级通知、点击直达设置页 |
| 2 | `RomCompat` 国产 ROM 白名单引导（借鉴 stopscrolling 2026-10 版） | 按机型只显示对应步骤，跳转失败兜底应用详情页 |
| 3 | L1 Shizuku 探活/授权/降级 L0 | Shizuku 未运行自动降级，不裸奔 |
| 4 | L2 Dhizuku / Device Owner 接入 `setApplicationHidden` 等 | 零账号激活流程文档化，失败有明确指引与逃生通道 |
| 5 | ntfy 唤醒链路（relay push 工作流 → 无语义 tick → APP 立即条件请求） | 伪造推送不产生授权，app-open catch-up 仍权威 |
| 6 | 权限引导页 + 全屏 intent 通知兜底 | 权限横幅回前台自动刷新状态 |
| 7 | 每轮维护工程文件与 ADR | CHANGELOG/STATE 有留痕 |

## 阶段 2 验收记录（2026-12-14）

| # | 结果 | 证据 |
| --- | --- | --- |
| 1 FGS + 自检 + BootReceiver | ✅ | `engine/GuardianService.kt`、`GuardHealthWorker.kt`、`sync/BootReceiver.kt`，CI 编译通过 |
| 2 RomCompat 白名单 | ✅ | `util/RomCompat.kt` + 权限引导页「本机型白名单入口」 |
| 3 L1 Shizuku 探活降级 | ✅（软接入） | `engine/ShizukuBackend.kt` 反射 ping/授权状态，`BackendManager` 纯函数降级链 5 个单测 |
| 4 L2 DO 接入 | ⏳ 部分 | `DeviceOwnerBackend` 状态探测 + 策略清单 + 零账号激活指引；**Binder 代理冻结能力留阶段 2.5**，未假装完成 |
| 5 ntfy 唤醒链路 | ✅ | relay `wake.yml` + APP `WakeReceiver` + `WakeThrottle` 4 个单测 |
| 6 权限引导页 + 全屏 intent | ✅ | `ui/PermissionGuideScreen.kt`、`util/Notifications.kt` |
| 7 工程文件维护 | ✅ | 本文件、ADR 0010–0012、STATE/CHANGELOG 等 |

阶段 2 CI：run 49157112906 success（一次批量 commit 出包，17 个单测全过）。
