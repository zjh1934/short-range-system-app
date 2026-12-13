# 阶段 4 计划 · 真机可用性与激活闸门（ADR-0016）

> 触发：用户真机反馈四条不可用现象。逐功能审计见 `docs/真机可用性审计.md`。

| # | 项 | 验收标准 | 状态 |
| --- | --- | --- | --- |
| 1 | 激活闸门 `Activation` + `Enforcer` 收口 | 未绑定/无名单 ⇒ 任何包 Allow；已激活离线回落只用已知名单 | ⬜ |
| 2 | 令牌加密存储 `TokenVault`（AndroidKeyStore AES-GCM） | 不回显全文、只显示末 4 位、不入库；不依赖已废弃 security-crypto | ⬜ |
| 3 | 「终端绑定」屏 | 有输入框、保存/清除按钮、绑定状态、下一步指引 | ⬜ |
| 4 | 权限状态 ON_RESUME 刷新 + 权限状态条 | 从系统设置返回立刻显示「已获取」，四项可见 | ⬜ |
| 5 | 同步反馈闭环 | 点按钮即时 Snackbar、结果码人话、失败节流通知、新公告通知 | ⬜ |
| 6 | 单测与 CI | `ActivationTest` + `EnforcerTest` 扩展全过，CI 绿出新包 | ⬜ |
| 7 | 工程文件与 GitHub 界面 | ADR-0016、审计文档、STATE/CHANGELOG/MEMORY/README/来源清单同步 | ⬜ |
