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

## 8. 阶段 2/3 补记（2026-12-14）

- 守护：`GuardianService`（specialUse FGS）+ `GuardHealthWorker`（15 分钟自检，一小时最多一次提醒）+ `RomCompat` 机型白名单；WorkManager 后台不启动 FGS（Android 15 限制）。
- 唤醒：relay `wake.yml` → ntfy `tick` → `WakeReceiver` → 30s 节流 → `SyncWorker.enqueue`。推送伪造无权威。
- 后端降级：`BackendManager.select()` 纯函数 L2→L1→L0→NONE；Shizuku/Dhizuku 用反射软接入探活，避免可选高权限变成硬依赖；固定签名让"授权按 UID+签名绑定"成立。
- **解锁闭环**：`SyncWorker` 每次 200 后跑 `UnlockGate.evaluate` → `SignatureVerifier`（Ed25519 + nonce + 撤销 + 有效期 + 设备绑定）→ `SyncStore.markVerified` 写窗口 → `Enforcer` 在窗口内放行、过期回锁。签发用 `tools/sign_unlock.py`，私钥不入库不交付。
- UI：按 GitHub skill `dinoy-raj/material-3-expressive-skill`（MIT）的 M3E 准则改版，token 化、五态齐全、权限引导页。

## 9. 系统流角色纠偏（2026-12-14，ADR-0015）

- 方向：`docs/系统设定.md` 是产品宪法——我=系统、用户=宿主、APP=系统面板；核心循环发布→执行→提交→审核→奖惩→新任务。工程链路（ETag/锁机/验签/订阅）不变，改的是角色与呈现层。
- 协议 v2：`system`（人格/宿主档案/播报日志）+ 任务叙事字段（type/difficulty/narrative/tts_line/penalty/xp/reward 文案）；v1 字段全保留、新字段可选，`ignoreUnknownKeys` 兼容。
- 播报：`SystemCopy` 台词库（纯函数、单测）+ `SyncWorker` 新公告去重播报 / 裁决播报 / 兼容 `tts[]`；`SystemSpeaker.announce` 是语义入口；面板有「重播系统播报」按钮。
- 面板：宿主档案条（Lv/称号/XP/streak/累计通过）→ 系统公告大卡（编号/类型/难度/叙事/时限/证据/惩罚预告/奖励预告/XP）→ 系统日志/裁决 → 奖惩状态；工程细节下沉「TERMINAL DIAGNOSTICS」次级卡。
- 执行端口吻：遮罩「叮——封禁生效」、常驻通知「系统面板 · 执行中」、自检提醒「叮——系统执行端失效」。
- 第一条真实主线任务 `task-001 系统绑定确认` 已由系统下发到私密仓 v2 快照；APP 拉取后即播报并展示公告。

## 10. 真机可用性与激活闸门（2026-12-14，ADR-0016）

- 审计：`docs/真机可用性审计.md` 逐功能定位四个真机现象的根因。核心 bug：`Enforcer` 在 `snapshot == null` 时对**所有**非白名单包 `Block`，`GuardService` 随即踢 HOME + 遮罩；而 v2 快照 `lock_policy.packages=[]` 时反而全放行。
- 闸门：`engine/Activation.kt`（`NOT_BOUND / NO_POLICY / ACTIVE` 纯函数）；`Enforcer` 与 `GuardService` 双保险——未激活**一律 Allow、不拦不踢**；已激活离线回落只用 `SyncStore.lastKnownManaged()`。
- 令牌：`data/TokenVault.kt` 用平台 AndroidKeyStore AES-GCM（不走已废弃 security-crypto），`SyncStore.saveToken/token/tokenMasked/hasToken` 改走密文，只显示末 4 位。
- 绑定屏：`ui/BindingScreen.kt` —— 密码输入框、绑定/解除、权限状态条、接收指令按钮、同步结果卡；入口在面板一级按钮。
- 反馈：`ui/PermissionStatus.kt` 的 `rememberResumeTick()`（ON_RESUME 刷新，官方 Compose 生命周期思路）+ 1s 轮询同步结果；全局 Snackbar；`SyncWorker` 结果人话 `SystemCopy.syncResult`、失败 5 分钟节流通知、新公告 `taskNotification`；`GuardService`/`GuardianService` 口吻不变。
- 单测：`ActivationTest`（4）+ `EnforcerTest` 扩展（5）+ `SystemCopyTest` 扩展（2）。

## 11. 系统之手 / HTML 面板 / 详细日志（2026-12-14，ADR-0017/0018）

- 协议 v3：`hand`（default + 带时间窗 rules）、`panel`（path/version/sha256）、`seal`（Ed25519 整份封印）；`StateModels.kt` 全加默认值，v1/v2 快照仍可解析。
- 手：`engine/HandPolicy.kt` 纯函数（9 个单测）+ `GuardService` 接入，判定写 `hand_decision` / `block` 日志；`Enforcer` 保留为 v2 兼容备用。
- 封印：`verify/SnapshotSeal.kt` 的 `len-prefixed-v3` 规范化与中转仓 `tools/sign_state.py` 固定向量对齐（6 个单测）；`SyncWorker` 验签失败即拒绝整份快照、回落最后已知已验签状态、写 `seal_reject`，不误拦所有应用。
- 面板：`sync/PanelRepository.kt`（拉 HTML + sha256 校验 + 缓存 + 日志）+ `ui/PanelScreen.kt`（AndroidView WebView，官方安全配置：关文件访问/混合内容、拦外跳、4 个 JS 桥方法、evaluateJavascript 注入 onHand/onStatus/onLog）。中转仓 `panel/index.html` 是第一版。
- 日志：`data/LogBook.kt`（JSONL 环形队列 500 行、令牌前缀脱敏、ack 只清已传段）+ `sync/LogUploadWorker.kt`（PUT contents API 带 blob sha、409 重取重试、成功才 ack）；绑定屏加第二把令牌与「立即上传」「最近日志」；面板/主面板/无障碍连接三处触发。
- 全字段合成向量单测确保两端规范化串一致；红灯复盘：前几轮 CI 是 `TokenVault.kt` 缺 object 闭合括号，补上后 64 单测全过。
- 事件类型：bind/unbind/permission_change/sync_result/hand_decision/block/panel_load/panel_reject/seal_reject/log_upload/panel_bridge 等，规范在 relay `logs/README.md` 与 `docs/日志规范.md`。

## 12. 人机交互重做（2026-12-14，ADR-0020）

- `ui/SetupFlow.kt`：4 屏（含欢迎过渡页）/ 实际 3 步；`SyncStore` 加 `setupDone/setupStep/setupSkipped` 持久化；`MainActivity` 首启按 `setupDone()` 路由。
- 权限 primer：4 张卡各写「为什么需要」+ 单按钮跳系统设置；`rememberResumeTick()` ON_RESUME 回填，已获取自动打勾。
- `ui/SystemScreen.kt` 整份重写：`ActionCard` 按 `SystemCopy.syncAction(code)` 给错态 CTA；诊断折叠；按钮 3 行 × 2 列等权；`HostStatusBar`/`SystemAnnouncement` 保留。
- `ui/PanelScreen.kt` 空态给两个可点动作；`ui/PermissionStatus.kt` 短标签 tile 修截断；`ui/SystemCopy.kt` 人话化 + 引导台词 + 错态 CTA 映射。
- 单测：`SystemCopyTest` 扩 3 个（错态映射、不含工程术语、引导台词齐备），共 67 个。

## 13. 原生提交通道 B 与内容 v2（2026-12-14，ADR-0022）

- 原生：`SubmissionPayload`（纯 Kotlin 载荷，可 JVM 单测）、`SubmissionOutbox`（SharedPreferences 队列 + UUID 幂等）、`SubmissionWorker`（Contents API PUT，GET 200 幂等确认、404 创建）、`SubmissionScreen`（Compose，可滚动 + 固定底栏）、`SystemBridge.submit(taskId)` 从 HTML 拉起原生页。
- 内容：中转仓 `panel/index.html` v2 五区 tab、`tools/publish_content.py` 一键更新指针 + 重签 seal；`state.json` V4、panel v2、`sha256=943689a3…`。
- 分工：APP 本体 Kotlin/APK；HTML 只是系统发布的内容层；`docs/ui-preview/` 是设计预览稿不进 APK。
- 功能总账与路线图落在 `docs/功能总账与路线图.md`，每轮开工必读，系统侧默认推进项不再等拍板。

## 14. M3 多界面与清单/Shizuku 实操（2026-12-14，ADR-0023）

- `AppShell`（NavigationBar 4 目的地）+ `TodayScreen`/`AppsScreen`/`FeedScreen`/`SettingsScreen`；二级页 `BindingScreen`/`PermissionGuideScreen`/`PanelScreen`/`SubmissionScreen` 从目的地进入且不显示底栏。
- `SyncStore.managedPackages`、`GuardInput.localManaged`、`Enforcer` 合并名单；`ShizukuExecutor.applyHidden` 走 BinderWrapper → IPackageManager 隐藏/恢复。
- `SystemTokens` 蓝调角色、Manifest label「界限」、108dp 自适应图标与 monochrome 层；预览稿 `docs/ui-preview/app-shell-v3.html`。
- 中转仓 panel v3 同步换色、快照 V5 重签；改内容未重新出包。

## 15. 证据能力与工作方式（2026-12-14，ADR-0024）

- `UsageEvidence.today()`（UsageStatsManager 当日前台时长）、`EvidenceStore`（截图私有落盘）、`SubmissionWorker` 上传截图 base64 与 usage 附证、`SubmissionOutbox.attachShot`、`ShizukuExecutor.applySuspended/forceStop`、动态页 HAND 规则与窗口。
- `tools/local_check.py` 本地自检；`docs/ui-preview/` 移除；docs-check 改纯代码结构检查。

## 16. 导航栈/清单回传/授权入口（2026-12-14，ADR-0025）

- `BackHandler` 导航栈；`InstalledApps` 真图标、`InventoryPayload`/`InventoryWorker` 自动回传；中转仓 `analyze_inventory.py` 生成规则并 `--apply` 重签；`SyncWorker` 验签后写名单镜像；`AppsScreen` 图形化无勾选。
- Shizuku `api/provider:13.1.5` + manifest `ShizukuProvider` + 真 API 三监听；状态化授权入口。

## 17. 逐屏审查修复（2026-12-14，ADR-0026）

- `BindingScreen` 可滚动 + 底栏；`AppShell` snackbarHost + 真 Icons；`AppsScreen` 两行等权网格；三页 hero 退 surfaceContainer + 细条；中文标签与真折叠图标；`SetupFlow` 权限行 70dp/按钮 44dp；`OverlayController` 蓝调。
- `tools/local_check.py` 与 docs-check 加 6 项防回退；`docs/UI逐屏审查与缺口账本.md` 长期维护。

## 18. 假按钮排雷与状态驱动（2026-12-14，ADR-0027）

- `RefreshBus`/`rememberAppRefresh()`；`SyncStore` 快照缓存与 `markInventory`；各 Worker 与 Shizuku 回调 bump；`SyncWorker` 拒绝/失败分支补刷新。
- `InfoBadge`、`currentBackend()`、`SystemWebView.lastLoaded`、面板 M3 空态；48dp 全库统一；`SystemTokens` 官方圆角与新色角色；`StateCard.kt` 独立。
- `tools/local_check.py` 16 条反模式审计；`SystemScreen.kt`/`AppPickerScreen.kt` 删除。

## 19. 系统闭环（2026-12-14，ADR-0028）

- `GuardService` → `HandPolicy.decide`；`HandPolicy` 统一受管语义；`Enforcer` 只留作离线回落纯函数与单测向量。
- `SyncWorker` 名单镜像含 `hand.rules[].packages`；`UnlockGate` 只读、SyncWorker 单点 `markVerified`。
- 中转仓：`sign_state.py` Kotlin 默认值语义对齐、`consistency_check.py`、`review_submissions.py`、`loop_check.py`；`tools/local_check.py` 自动跑闭环模拟。

## 20. 开源借鉴、非 VPN、到期强杀（2026-12-14，ADR-0030）

- 一手源码：Halt（MIT）`Enforcer/GuardService/Allowance/ClockGuard`、stopscrolling（MIT）`GuardAccessibilityService/TimeChangeReceiver/GuardWatchdogReceiver`。
- 新增 `WindowClock/WindowStore/WindowAlarm/ExpireReceiver/EngineActions`；`GuardService` 重写事件体（current/ticker/HOME→BACK/循环压制）；`OverlayController.showBlocking` 常驻遮罩。
- `ShizukuExecutor.hardBlock`（强停→隐藏→挂起）与 `grantWindow`（先解冻）；修 `forceStop` 假强停：`am force-stop` shell 进程 + `IActivityManager` 回落。
- 中转仓 `manage_packages.py` 管包名/时长/回收；`AccessRule` 加 7 字段契约；`EngineActions.onSnapshot/onRewardApplied` 合并两类窗口。
- `tools/local_check.py` 与 docs-check 加禁 VPN / 到期强杀防回退；闭环模拟 80 项。

## 21. 自用模式：藏宝箱与拦截闸门（2026-12-14，ADR-0031）

- 产品口径单人自用；仍禁 VpnService。新增 `VaultStore`（三态卡券、密文、存卡不消费 nonce）、`VaultScreen`（三 Tab + drawWithContent 缺口券面）、`RewardRedeemer`（apply/stash 唯一编排、闸门 requirePkg 校验）。
- `OverlayController.showRedeemGate`：TYPE_APPLICATION_OVERLAY 常驻遮罩内选卡/粘贴，不后台 startActivity、不调输入法、`setGateMessage` 就地反馈；`EngineActions` 拦截与到期都弹闸门。
- `TodayScreen` 仪表盘化、`AppShell` 底栏「藏宝箱」+ `REDEEM_INPUT` 二级页、`SetupFlow` 进阶 Shizuku 行。
- 一手借鉴：Halt `PinGate.kt`/`OverlayController.kt`、stopscrolling `GatekeeperActivity.kt`、官方 BAL/IME/图形修饰符文档。
- 闭环模拟第 11b 环；本地自检与 docs-check 防回退指向统一编排。
