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

## 三、未完成账本（BACKLOG，不许假装完成）

> 每轮收工必须更新：做掉的划到「已完成」，新的欠账追加到这里。**没有这一节就不算交差完成**。

| # | 欠账 | 状态 | 备注 |
| --- | --- | --- | --- |
| B1 | 真机 `inventory/` 清单尚未回传（需装本轮包），因此**没有下发任何真实受管规则** | ⬜ 待真机 | `analyze_inventory.py` 管线已用样例跑通，不编包名 |
| B2 | Shizuku 隐藏/冻结/强停只在编译与纯逻辑层验过，真机需 Shizuku 已装并授权 | ⬜ 待真机 | Provider 与三监听已按官方接齐 |
| B3 | Dhizuku / 设备所有者 Binder 代理真调（`setApplicationHidden` 等 DO 专属 API） | ⬜ 阶段 10 | 当前只有状态探测与策略清单 |
| B4 | `screenshot` / `usage_stats` 证据的**系统侧审核**尚未跑第一单 | ⬜ 阶段 7 | 通道与格式齐，等真实提交 |
| B5 | 每日任务池、支线/日常任务的自动发布节奏 | ⬜ | 目前只有主线 `task-001` |
| B6 | 限时解封窗口的真实签发（Ed25519 私钥在 workspace） | ⬜ | 验签/撤销/nonce 已就绪，等名单与奖励时长 |
| B7 | FCM 主通道不可用下的 ntfy 推送唤醒真机联调 | ⬜ | 设计与无语义 tick 已落，Secrets 未配 |
| B8 | 旧 `SystemScreen.kt` / `AppPickerScreen.kt` 死代码清理 | ⬜ 下轮 | 未挂载，不影响入口 |
| B9 | 大屏 / 折叠屏适配（M3E NavigationRail 折叠/展开态） | ⬜ | 当前仅紧凑屏 NavigationBar |
| B10 | 动态配色 / 主题图标在真机各启动器形状下的验证 | ⬜ | 108dp/66dp 安全区与 monochrome 已做 |
| B11 | 应用页图标缓存与列表滚动性能（当前每次 ON_RESUME 重取） | ⬜ | 38 个应用量级下未测 |
| B12 | 中转仓 HTML 面板 v3 与本轮视觉改版的统一复核 | ⬜ | 面板走 sha256 校验，独立内容层 |

## 四、维护规则

1. 每轮开工先读本文件 + `docs/功能总账与路线图.md`；收工更新本文件与 STATE/CHANGELOG。
2. 改界面前**先逐屏画出来看**，发现问题追加到「逐屏审查」表，攒齐再一次改完。
3. 任何没做的、只在编译层验过的、等真机的，一律写进 BACKLOG，不许在回复里说成「已完成」。
4. 本地自检 → 单批推送 → 一次 CI → 验 Release 与中转仓一致性，然后才回话。
