# MEMORY.md · 长期记忆

只记「结论 + 依据 + 是否确认」，不记过程、不记凭据、不复述对话。未确认项必须标 `[待确认]`。

## 用户口径（已确认）

- 软件仓公开、中转仓私密。
- 「只信文件，不信上下文」：成果必须落文件；任务验收只信证据与审核结果，不信一句「完成了」。
- 要求高权限：Shizuku（口语常读作「租库/希祖库」）类权限与无障碍权限都要拿到，才能管住那些 APP。
- 打包方式：GitHub Actions 跑 CI 出 APK。
- 希望 AI 自己做技术调研（不委托研究员），查一手资料与 2026 年新资料、开源项目，高强度设计后再落文件。
- 控制方式：私有仓中转 + APP 内填 token + 定时/合适方式抓取；担心 GitHub API 每小时请求限制。
- 奖励 = 限时解锁娱乐软件；解锁密码只有系统侧知道，放 workspace。
- 任务播报要支持系统 TTS。

## 技术结论（已确认，来源见 docs/research/）

- 认证 REST 请求 5000 次/小时；`If-None-Match` 命中 304 **不计入主速率限制** ⇒ 瓶颈不是配额，是 Doze 下的实时性与耗电。
- 官方顺序：优先 webhook / 推送，避免轮询；必须轮询则固定节奏、遵守 `x-poll-interval`、只请求所需数据、条件请求。
- `x-ratelimit-remaining=0` 时按 `x-ratelimit-reset`（UTC 纪元秒）之后再试；二级限流用指数退避。
- Doze 下 JobScheduler/WorkManager 不运行、网络暂停；`setExactAndAllowWhileIdle` / `setAlarmClock` 可用于关键闹钟；WorkManager 周期下限 15 分钟且永不精确。
- Android 15：dataSync 前台服务有时长限制、`BOOT_COMPLETED` 不能启动部分 FGS、`SYSTEM_ALERT_WINDOW` 需**可见叠加窗口**才能从后台起 FGS；Android 16：FGS 启动的后台作业受运行时配额。
- 无障碍服务属于后台启动豁免项之一（Brig 用它监听锁屏并拉起 Activity），但会被 ROM 静默杀；`setShowWhenLocked(true)` + 全屏 intent 通知是常见兜底。
- FCM 在国内不可靠；2026 年 ADR 实践明确「UnifiedPush + 自建 ntfy 为主，推送不作为授权，app-open catch-up 才是权威」。
- Shizuku 共享 ADB/shell 能力（重启后可能需重新激活）；Dhizuku 2.13.x（2026-11 仍在更新）作为 Device Owner 代理，把 DO 能力委派给多个 App；激活要求设备**零账号**，可用 root / Shizuku / `adb shell dpm set-device-owner`。
- DO 级 API：`setApplicationHidden`、`setPackagesSuspended`、`setLockTaskPackages`、`setUninstallBlocked`、`setUserControlDisabledPackages`、`setAutoTimeEnabled` 等（可真正隐藏/冻结受管包并防自改时间）。
- 离线 Ed25519 许可体系要点：公钥 32B / 签名 64B、nonce 防重放、`expiresAt` + 单调时钟防回拨、设备指纹绑定、公钥指纹多点校验。
- 公开仓使用标准 GitHub 托管运行器免费；私有仓免费额度（Free 2000 分钟/月、500MB 制品）。
- 工程化：AGENTS.md 当索引用、5% 常驻上下文规则、活文档定期审计；ADR 只增不改。
- 开源参照：Halt（纯函数 Enforcer + 15 分钟自检 + BootReceiver）、QuestPhone（严格校验/AI Snap 拍照）、ZenLock（伙伴验证码）、StopScrolling（防改时间、ROM 适配）、Yike（承认拦不住 Home 手势）、GroundTruth（proof 图上传 → 后端校验 → 才发 XP）、Brig（Compose M3 锁屏 + 无障碍豁免）、知止（UsageStats 有 0.5–2s 延迟、国产 ROM 后台弹窗清单）。

## 踩坑备忘

- 私有仓文件不能用 `raw.githubusercontent.com` 直读，需走 `GET /repos/{owner}/{repo}/contents/{path}`（带 Bearer，可指定 raw media type）。
- `GITHUB_TOKEN` 做的 push 不会触发下游工作流；跨仓/外部触发需 PAT 或 GitHub App。
- Actions `schedule` 实测可延迟 8–14 小时甚至漏跑，只能做 nightly，不能做实时指令通道。
- 目录权限固定 777，改不动；敏感文件的隔离靠「不落仓、不回显、不交付」，别同步到别处。
