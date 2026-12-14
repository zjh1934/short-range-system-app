# UI 逐屏审查与未完成账本

> 口径：本文件是**长期账本**，不是交差报告。开工读、收工更新。
> 自查手段：用代码按真实 Compose 布局参数（padding/高度/间距/圆角）渲染每屏到
> `/data/workspace/uicheck/*.png` 逐张看，**自查图不入库、不交付、不写进成果清单**（ADR-0024）。
> 「发现问题就记录」→「一次改完」→「没做的写进未完成账本」，三件事都在这份文件里闭环。
> 首次逐屏审查：2026-12-14（第八次真机反馈后）。

## 一、逐屏审查（8 屏，按代码近似渲染逐张看过）

| 屏 | 自查图 | 看到的问题 | 本轮 |
| --- | --- | --- | --- |
| 今日 | `1-today.png` | 深蓝 `PrimaryContainer` 铺半屏，违反「primary 只给一两个该点的东西」；英文 eyebrow（TERMINAL STATUS / MAIN TASK / task-001）当主信息；折叠符用文本「▾」显示成方块 | ✅ 改 |
| 应用 | `2-apps.png` | 5 个高权限按钮挤一行，每个约 60dp、触控目标远小于 48dp；状态条是三个小圆点+长串文字；图标列虽有真图标但整体仍像设置网页 | ✅ 改 |
| 动态 | `3-feed.png` | 又是一整块 `PrimaryContainer` 大色块；HAND 卡里还是「宿主在应用页勾选名单」的**过期文案**（ADR-0025 已改为系统侧决定） | ✅ 改 |
| 设置 | `4-settings.png` | 纯文字列表 + 文本箭头「›」，像 Web 设置页；无图标、无分组图形 | ✅ 改 |
| 终端绑定 | `5-binding.png` | **P0：普通 Column 无 `verticalScroll`、无 `bottomBar`**，「立即接收系统指令」「LOCAL LOG」「SYNC RESULT」共 3 个控件掉到屏外，点不到也拉不动 —— 与之前 SetupFlow 踩过的同一坑，本轮自查才抓到 | ✅ 改 |
| 验收提交 | `6-submission.png` | 结构 OK（可滚动 + 固定底栏）；但 hero 仍是 `PrimaryContainer` 大色块、英文 eyebrow；机器附证区三行解释文字偏多 | ✅ 改 |
| 权限引导 | `7-permissions.png` | LazyColumn 可滚动，末卡超屏不算 bug；但「去开启」按钮高 32dp，低于 48dp 触控目标；整行不可点 | ✅ 改 |
| 导航栏 | `8-nav.png` | **P1：用 Unicode 符号 ⌂ ▦ ◈ ⚙ 当图标**，渲染成小方块，不是 Material filled/outlined icon；active indicator 也没有 | ✅ 改 |

另查代码发现两处非视觉问题：
- `SnackbarHost` 挂在 MainActivity 全局 `BottomCenter`，会盖住 `NavigationBar`；应放进 `AppShell` 的 `Scaffold(snackbarHost=...)`。
- `OverlayController` 仍是旧墨绿 `#64D8CB` / `#0B1016`，与蓝调 token 割裂，遮罩是用户被拦时唯一看到的界面。

### 第二轮深挖（ADR-0027，2026-12-14 同日）

按「问题后面还有问题、审代码」逐文件再排一遍，并让研究员提供 2026 M3E 审美 + 16 条假按钮审计。发现 14 类新问题（详见 `docs/adr/0027-假按钮排雷与状态驱动重构.md` 第二节），摘关键：三处 `AssistChip(onClick={})` 假按钮；12 处按钮热区 36–44dp；「详情」假展开；**硬编码永远绿的「清单已回传」**；`busy` 死字段与无 loading 的同步按钮；6 页每秒轮询伪实时；`AndroidView.update` 反复重载 WebView；诊断区 `select(false,false,true)` 假后端；设置页日志令牌假导航；两个死代码文件仍带假 Chip；Shizuku 授权回调空 lambda；封印拒绝/失败分支不通知 UI；与 ADR-0025 矛盾的「宿主确认名单」过期文案；英文 eyebrow / Unicode 图标 / 非官方圆角。

**自查图复核**（`/data/workspace/uicheck/final/`）：8 屏屏外控件全 0；眯眼测试每屏唯一 primary 按钮 + 一条 4dp 细条，primary 填充约 5%（含文字色计入，实际填充更低）。

### 第三轮深挖（ADR-0028，同日：系统闭环跑通，非界面层）

按「这系统能跑通吗」逐文件审代码 + 沙盒跑完整业务链，发现 6 个编译期看不出的断点（详见 `docs/adr/0028-系统闭环跑通与执行端统一.md`）：**GuardService 实际调 Enforcer，系统下发的 hand.rules 放行窗口一条都不生效**；HandPolicy 与 Enforcer 两套语义冲突；签发侧规范化与 Kotlin 默认值差 20+ 处（少写可选字段→APP 422 静默拒绝整份快照）；审核只有文档 SOP 无工具；UnlockGate 双重写库；名单镜像漏 hand.rules 包。
一次改完并验证：执行端统一 HandPolicy、名单口径统一、解锁落库单点化、`sign_state.py` 逐字段对齐、`consistency_check.py` 45 组变异、`review_submissions.py` 审核工具化、`loop_check.py` 十环 30 项闭环（真实工具在沙盒副本实跑）。**闭环 30/30 PASS，反向注入 3/3 全被抓到**；线上 V5 seal 与面板 sha256 回归通过。

### 第四轮深挖（ADR-0029/0030，同日：开源借鉴与执行端机制）

按「别手搓、去 GitHub 找先进项目借鉴」「绝对不能用 VPN」「通过中转仓获取包名、脚本怎么管放行多久、时间到了怎么强杀」：实际拉下 Halt/stopscrolling 一手源码逐文件对照，发现名义借鉴下的 4 个真断点：事件体没有 ticker/到期结算、`forceStop()` 在 `IPackageManager` 上找不存在的方法（假强停）、兑换窗口只有墙钟表没有精确闹钟（用户停留不动就没人强杀）、包名单/放行时长只有文档口径没有可执行脚本。落地见 `docs/adr/0030-开源借鉴与非VPN到期强杀.md`，闭环 80/80。

### 第五轮（ADR-0031，同日：自用模式与主交互补齐）

按「我自己用，但软件不是人用的」：产品口径定死单人自用，把用户最初描述的「点开抖音弹窗输令牌、藏宝箱管卡券」真正落地。之前只有兑换页与拦截遮罩的「返回系统面板」，主交互缺一整段；首页仍是文档式信息堆叠。落地见 `docs/adr/0031-自用模式与藏宝箱闸门.md`，闭环 95/95、反向注入 3/3。

### 第六轮（ADR-0032，同日：返回键真因 + 界面去冗余 + 模拟使用）

用户实测三条：导航栏返回键直接退出、一层压一层、首页一堆冗余垃圾。逐条归因到分发机制 / launchMode / 信息密度，不是审美问题。修法与可执行走查见 `docs/adr/0032-返回键真因与界面去冗余.md`；`NavRouterTest` 6 个 JVM 单测与 `tools/ui_walkthrough.py` 12 步轨迹把「模拟使用」落进文件。

## 二、本轮一次改完的清单（P0 → P1）

| 级别 | 项 | 落点 |
| --- | --- | --- |
| P0 | 终端绑定可滚动 + 固定底栏，全部控件可达 | `ui/BindingScreen.kt` |
| P0 | Snackbar 不再盖底部导航 | `ui/AppShell.kt`、`MainActivity.kt` |
| P1 | 真 Material 图标（filled 激活 / outlined 未激活 + indicator） | `ui/AppShell.kt`、`build.gradle.kts` |
| P1 | 5 个高权限按钮改两行等权网格，≥44dp | `ui/AppsScreen.kt` |
| P1 | 三块大色块退成 `surfaceContainer` + 顶部细 primary 条，主按钮保留唯一 primary | `TodayScreen`/`FeedScreen`/`SubmissionScreen` |
| P1 | 英文 eyebrow 换中文短标签；文本折叠符/箭头换真图标 | 上述页 + `SettingsScreen` |
| P1 | 权限行整行可点、触控目标加大 | `PermissionGuideScreen.kt` |
| P1 | 遮罩同步蓝调与 M3 圆角 | `engine/OverlayController.kt` |
| P1 | 动态页过期文案改成「系统分析清单后下发」 | `FeedScreen.kt` |
| — | `tools/local_check.py` + docs-check 加防回退：绑定页可滚动/底栏、shell 有 snackbarHost、不用 Unicode 图标、hero 不再铺 PrimaryContainer | 两处检查 |

### 第二轮一次改完（ADR-0027，同批落地）

| 层 | 项 |
| --- | --- |
| 状态 | `RefreshBus` + `rememberAppRefresh()` 事件驱动；6 页删轮询；快照内存缓存；Worker/授权回调全链路 bump；`markInventory` 真实结果 |
| 交互 | `InfoBadge` 替假 Chip；删假详情；`busy`/`syncing` 真 loading 驱动文案与禁用；清单状态点读真实结果；设置页日志令牌直达展开；诊断区读真实后端 |
| 反馈 | SyncWorker 拒绝/失败分支补刷新；Shizuku 回调接总线 |
| 视觉 | 官方圆角刻度 + 10 个色角色；`darkColorScheme` 补齐 surfaceContainer*/outline/tertiary；全库 48dp；权限条去假 affordance；面板 M3 空态骨架 + 不重载；中文短标签与真图标全覆盖 |
| 清理 | 提取 `StateCard` 后删除 `SystemScreen.kt`/`AppPickerScreen.kt`（B8 完成）；`jsonString` 控制字符转义；过期文案纠正 |
| 自检 | `tools/local_check.py` 内建 16 条反模式审计 + 架构防回退，本地全绿才推送；CI 只用于打包与单测 |

## 三、未完成账本（BACKLOG，不许假装完成）

> 每轮收工必须更新：做掉的划到「已完成」，新的欠账追加到这里。**没有这一节就不算交差完成**。

| # | 欠账 | 状态 | 备注 |
| --- | --- | --- | --- |
| B1 | 真机 `inventory/` 清单尚未回传（需装本轮包），因此**没有下发任何真实受管规则** | ⬜ 待真机 | `analyze_inventory.py` 管线已用样例跑通，不编包名 |
| B2 | Shizuku 隐藏/冻结/强停只在编译与纯逻辑层验过，真机需 Shizuku 已装并授权 | ⬜ 待真机 | Provider 与三监听已按官方接齐 |
| B3 | Dhizuku / 设备所有者 Binder 代理真调（`setApplicationHidden` 等 DO 专属 API） | ⬜ 阶段 10 | 当前只有状态探测与策略清单 |
| B4 | `screenshot` / `usage_stats` 证据的**系统侧审核**尚未跑第一单 | 🟡 工具就绪 | ADR-0028 落地 `relay/tools/review_submissions.py`（模拟载荷已跑通 approved→签发→归档→重签）；等真机首单 |
| B5 | 每日任务池、支线/日常任务的自动发布节奏 | ⬜ | 目前只有主线 `task-001` |
| B6 | 限时解封窗口的真实签发（Ed25519 私钥在 workspace） | ⬜ | 验签/撤销/nonce 已就绪，等名单与奖励时长 |
| B7 | FCM 主通道不可用下的 ntfy 推送唤醒真机联调 | ⬜ | 设计与无语义 tick 已落，Secrets 未配 |
| ~~B8~~ | ~~旧 `SystemScreen.kt` / `AppPickerScreen.kt` 死代码清理~~ | ✅ ADR-0027 | 提取 `StateCard` 后删除；同时清掉 4 个假 Chip 与轮询 |
| B9 | 大屏 / 折叠屏适配（M3E NavigationRail 折叠/展开态） | ⬜ | 当前仅紧凑屏 NavigationBar |
| B10 | 动态配色 / 主题图标在真机各启动器形状下的验证 | ⬜ | 108dp/66dp 安全区与 monochrome 已做 |
| B11 | 应用页图标缓存与列表滚动性能 | 🟡 部分 | ADR-0027 改事件驱动重取 + 快照解析缓存；图标仍每次重解码，真机大量应用下测 |
| B12 | 中转仓 HTML 面板 v3 与本轮视觉改版的统一复核 | ⬜ | 面板走 sha256 校验，独立内容层 |

## 四、维护规则

1. 每轮开工先读本文件 + `docs/功能总账与路线图.md`；收工更新本文件与 STATE/CHANGELOG。
2. 改界面前**先逐屏画出来看**，发现问题追加到「逐屏审查」表，攒齐再一次改完。
3. 任何没做的、只在编译层验过的、等真机的，一律写进 BACKLOG，不许在回复里说成「已完成」。
4. 每轮再按研究员 16 条反模式审一遍代码（`tools/local_check.py` 内建），「问题后面还有问题」，不等宿主提醒。
4. 本地自检 → 单批推送 → 一次 CI → 验 Release 与中转仓一致性，然后才回话。

### 第五轮新增欠账

| # | 欠账 | 状态 | 备注 |
| --- | --- | --- | --- |
| B22 | 真机验证遮罩在国产 ROM 是否被 `setHideOverlayWindows` 隐藏、Android 13+ 剪贴板读取的系统提示、Shizuku 授权回调刷新、全字符自绘键盘是否需要 | ⬜ 需真机 | 闸门目前靠选卡/粘贴两次点击 |

### 第四轮新增欠账

| # | 欠账 | 状态 | 备注 |
| --- | --- | --- | --- |
| B20 | 真机验证 Shizuku 授权链、国产 ROM 无障碍事件、`setHideOverlayWindows` 隐遮罩、Android 17 APM 撤销无障碍 | ⬜ 需真机 | 沙盒源码级验证替代不了 |
| B21 | Dhizuku/DeviceOwner 的 `setPackagesSuspended` / `lockNow()` 硬锁模式 | ⬜ | APM 用户与 adbd 回环收紧后的推荐兜底 |

### 第三轮新增欠账

| # | 欠账 | 状态 | 备注 |
| --- | --- | --- | --- |
| B18 | **真机端到端闭环**：装包 → 清单回传 → 我跑分析并推 state.json → APP 同步 → 放行规则真生效 → 提交 → 审核 → 限时解封 → 过期回封 | ⬜ 需真机参与 | 沙盒 30/30 只能证明逻辑与工具链通；这一环要真机与我把改过的 state.json 推到中转仓 |
| B19 | 无障碍 `TYPE_WINDOW_STATE_CHANGED` 事件在真机各 ROM 的前台包名可靠性 | ⬜ 真机 | 与 B13 同批 |

### 第二轮新增欠账

| # | 欠账 | 状态 | 备注 |
| --- | --- | --- | --- |
| B13 | 真机走查 6 项（深色、字体 200%、移除动画、按压态、宽屏、edge-to-edge inset） | ⬜ 待真机 | 研究员「grep 抓不到」清单；本地只有近似自查图 |
| B14 | 浅色主题导出（当前仅 `darkColorScheme`） | ⬜ | 官方要求 Light/Dark 双导出 |
| B15 | ≥600dp `NavigationSuiteScaffold` / NavigationRail 适配 | ⬜ | 当前仅紧凑屏 NavigationBar |
| B16 | M3E `MotionScheme.standard()/expressive()` 与 LoadingIndicator 骨架 | ⬜ | 依赖 BOM 升到 material3 1.5.0+；当前 BOM 2024.12.01 |
| B17 | 200% 字体缩放不裁切（`autoSize`/按密度分档） | ⬜ | 与 B13 同批真机验 |
