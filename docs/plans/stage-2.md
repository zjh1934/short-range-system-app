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
