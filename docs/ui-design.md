# UI 设计规格

## 方向（ADR-0015）

UI 是**系统面板**，不是效率工具首页：宿主档案 → 系统公告 → 系统日志 → 奖惩状态。工程细节收进"终端诊断"次级区。角色与口吻规范见 `docs/系统设定.md`。

## 视觉基调

「系统终端」感：深色底（近黑）、单一强调色（冷青/琥珀）、大字号高对比、Material 3、少量弹性动效（参考 Brig 的 M3 Expressive 与 Halt 的呼吸冷静倒计时）。信息密度低、一眼看懂现在该干什么。

## 页面 / 组件清单

| 组件 | 内容 | 状态来源 |
| --- | --- | --- |
| `PermissionStatusRow` | 四项权限「已获取/未获取」+ 计数，ON_RESUME 即时刷新 | `PermissionChecker` |
| `BindingScreen` | 终端绑定：令牌密码输入、绑定/解除、权限状态、接收指令、同步结果卡 | `SyncStore` + `WorkManager` |
| `SyncResultCard` | 同步码 + 人话结果，1s 轻量轮询 | `SyncStore.lastSyncDetail()` |
| `HostStatusBar` | 宿主代号、等级、称号、XP 进度、连续完成、累计通过 | `system.host` |
| `TaskHomeScreen` | 系统公告大卡：编号/类型/难度、叙事、播报词、时限、证据、失败惩罚预告、成功奖励预告、XP、重播按钮 | `tasks[]` + `tts_line` |：标题、deadline 倒计时、证据要求 chips、「提交验收」按钮 | `tasks[]` 中 status=issued/in_progress |
| `TtsBanner` | 播报文案 + 重播按钮；静音时显示「TTS 不可用，已降级为通知」 | `tts[]` |
| `ReviewScreen` | approved/rejected 徽标 + `reason` 全文 + 重交入口 | `reviews[]` |
| `UnlockBar` | 剩余解锁时长进度条 + 已放行的应用名；归零自动回锁 | `unlocks[]`（验签后） |
| `LockOverlay` | 全屏遮罩：当前任务、冷静倒计时、返回专注按钮；不可简单划走 | `Enforcer.decide()=Block` |
| `SubmitSheet` | 选图/拍照/文字输入 + 提交状态（outbox 排队/已提交/失败） | 本地 outbox |
| `PermissionGuide` | 分级权限清单（L0/L1/L2）+ 机型识别的一键跳转 + 自检结果 | 权限探活 |
| `DiagnosticsScreen`（次级） | ETag、version、上次同步、剩余配额头、`WorkInfo`、后端存活；**不进入一级信息层** | 本地诊断 |
| 常驻通知 | 进行中任务 + 剩余时间；预警；服务存活状态 | 本地状态 |
| 锁屏 widget（Glance） | 当前任务 + 剩余时间，点击进 APP | Room Flow |

## 状态 → UI 映射

| 系统状态 | UI 表现 |
| --- | --- |
| 新任务 | TTS 播报 + 任务卡 + 高优先级通知 + widget 刷新 |
| 审核通过 | 通过页动效 + 解锁进度条开始 |
| 审核驳回 | 驳回页 + 理由 + 重交按钮，锁策略不变 |
| 解锁窗口过期 | 进度条归零，自动回 `LockOverlay` 就绪态 |
| 离线 / 配额耗尽 / 304 常态 | 无打扰；`DiagnosticsScreen` 才显示细节 |
| 后端全挂 | 高优先级通知「守护已失效，点击恢复」+ 保持锁定态 |

## 遮罩与锁屏交互

- 全屏 `TYPE_APPLICATION_OVERLAY` + `setShowWhenLocked(true)`（Brig 用于盖在系统 keyguard 上）；全屏 intent 通知作为无障碍服务掉线时的兜底。
- 冷静倒计时（10–30s）、呼吸动效、「返回专注」按钮；`performGlobalAction(HOME)` 把用户从娱乐 App 踢出去。
- 拨号、短信、系统设置、本 APP 永远白名单；遮罩不覆盖紧急呼叫。
- Android 15+ 注意：有 `SYSTEM_ALERT_WINDOW` 且**当前有可见叠加窗口**，才能从后台启动 FGS。

## 通知与 widget 纪律

- Glance `provideGlance` 在主线程，重活移后台；receiver 有严格 10 秒限制，超时委托 WorkManager；`updatePeriodMillis` 不要过频（建议 ≤1 次/小时，变化由 worker 主动 `updateAppWidgetState` 触发）。
- 通知渠道分级：守护状态（静默常驻）、任务提醒（高优先级/全屏 intent）、审核结果、预警。
- TTS 与通知互斥降级：TTS 可用就不重复轰炸通知；静音时反过来。

## 可访问性与容错

字号跟随系统、对比度达标、按钮有内容描述；所有关键状态同时有视觉 + 文字（不靠颜色单通道）；深色/浅色双主题；错误态给可操作出口而不是空白页。

## 手与面板轮（ADR-0017）

新增 `PanelScreen`（WebView 宿主）、`BindingScreen` 的日志通道区、主面板「HAND · 系统之手」摘要与「系统面板 HTML / 上传日志」按钮。**前端主体改为中转仓 `panel/index.html`**，本仓 Compose 只做终端/绑定/诊断与 WebView 宿主；改交互不再出包。

## 交互重做轮（ADR-0020）

真机截图判定「无从下手」后重排：**首启进 `SetupFlow` 三步引导**（欢迎 → 只读钥匙 → 执行端权限 primer → 接收指令），`LinearProgressIndicator` + 「第 X 步 / 共 3 步」+「已授权 x/4」，每屏单一主按钮、可跳过可续、ON_RESUME 回填。主面板 `SystemScreen` 去工程化：同步码/ETag/后端/锁策略收进默认折叠的「终端诊断」，错态按类型给可点 CTA（401→重新填写令牌、-1→重试接收），按钮改两列等权。`PermissionStatusRow` 改短标签两列 tile + maxLines=1，修掉真机截断的小灰块。`PanelScreen` 空态加「去完成设置 / 接收系统指令」。全部沿用现有 material3，不引第三方 UI 依赖。

## ADR-0021 · 预览先行与一屏可达性（真机卡住后追加）

**流程硬约束**：改任何界面元素前，先在 `docs/ui-preview/` 出 HTML 手机框预览稿并截图自查，协调了再动 Compose；CI `docs-check.yml` 静态检查 `SetupFlow.kt` 必须同时含 `verticalScroll` 与 `bottomBar`。
**布局硬约束**：内容区可滚动、主操作固定底栏、4 项权限 62dp 紧凑行 + 单行说明、`ShapeMd` 圆角、`CompactHero` 取代大 hero 卡。目标：360×780 一屏看全 4 项权限 + 底部主按钮。

## ADR-0022 边界补记

`docs/ui-preview/` 的 HTML 是**设计预览稿**（chromium 截图自查用），不进 APK、不参与编译；APP 本体是 Kotlin/Compose。系统发布的内容层是中转仓 `panel/index.html`，由 `AndroidView`/WebView 加载并校验 sha256。三者互不混同。

## ADR-0023 · M3 导航与多界面（真机「一个界面吗」纠偏）

- **信息架构**：`AppShell` + `NavigationBar` 4 个平级目的地（今日/应用/动态/设置），二级页从目的地进入且不显示底栏；导航项位置固定、图标+文字标签常显、激活项用 indicator。
- **折叠**：今日页只留状态条 + 当前一件事 + 一个主按钮；任务详情、裁决日志、Shizuku 说明、终端诊断默认折叠；设置页用分组列表；Scaffold insets 由 shell 统一消费。
- **颜色**：墨绿整体退役，蓝调 M3 角色成对（中性近黑底 + 5 级 surfaceContainer + 单一亮蓝 primary），primary 只给一两个该点的东西。
- **名字/图标**：应用名「界限」，108dp 自适应图标、66dp 安全区、monochrome 单色层。
- **预览**：`docs/ui-preview/app-shell-v3.html` 两屏截图自查后再改 Compose。
- **规范来源**：官方 Navigation bar / Compose NavigationBar / M3 insets / app bars / color roles / adaptive icons（见 research 第十一轮）。

## ADR-0024 · 预览稿口径修正

`docs/ui-preview/` 的 HTML 已从公开仓移除。「用代码画出来看」指本地渲染截图自查协调性，是内部手段，不是交付物、不是成果、不进 CI 检查。ADR-0021 的 `verticalScroll`/`bottomBar`、ADR-0023 的 `NavigationBar`/清单/Shizuku 代码结构防回退继续有效，改由 `tools/local_check.py` 与纯代码 grep 检查。

## ADR-0025

返回键走导航栈；应用页以真实图标 + 色点状态为主，解释性长句删除；Shizuku 入口按状态给动作。

## ADR-0026 逐屏审查

改界面前用代码按真实布局参数渲染每屏自查（不入库不交付）；审查发现与欠账记 `docs/UI逐屏审查与缺口账本.md`。本轮修：真 Material 图标、无大色块、中文短标签、≥44dp 触控目标、绑定页可滚动+固定底栏、Snackbar 归 Scaffold、遮罩蓝调。

## ADR-0027 审美规范落地

委托研究员出的 2026 M3E 规范（`ui_research.md`）：深色 surfaceContainer 分级、一屏唯一 primary、圆角官方刻度、48dp 触控、filled/outlined 语义、空态骨架。`SystemTokens` 与 `darkColorScheme` 补齐角色；面板空态、权限条中性块、全库 48dp 已落。16 条假按钮审计进本地自检。
