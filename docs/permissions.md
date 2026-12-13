# 高权限方案：拿住 APP 的三层后端

> 用户要求「Shizuku（口语常读作租库/希祖库）的权限和无障碍权限都要拿到」。
> 结论：**L0 必给、L1 推荐、L2 才是真正管得住**；三层可并存、探活、自动降级。

## L0 · 基础必给（开源锁机项目通用组合）

| 权限 | 用途 | 授权方式 |
| --- | --- | --- |
| 无障碍服务 `BIND_ACCESSIBILITY_SERVICE` | 监听前台应用切换；`performGlobalAction(HOME)` 踢回桌面；**后台启动 Activity 豁免**（Brig 靠它监听锁屏） | 设置 → 无障碍，手动开启 |
| `PACKAGE_USAGE_STATS` | 用量统计、实验性前台探测后端 | `Settings.ACTION_USAGE_ACCESS_SETTINGS` 手动开 |
| `SYSTEM_ALERT_WINDOW` | 全屏遮罩、倒计时胶囊；也是后台起 FGS 的前提之一 | 设置 → 显示在其他应用上层 |
| `POST_NOTIFICATIONS` | 预警、常驻状态、全屏 intent 通知兜底 | 运行时权限 |
| 忽略电池优化 / 自启动白名单 | 防系统杀服务 | 引导页一键跳转 |
| 设备管理员（可选） | 一键锁屏 | DeviceAdminReceiver |

**四个权限各管一件事**（Halt 的划分）：无障碍=知道前台是谁+踢出去；用量统计=今日统计；悬浮窗=遮罩；通知=预警与常驻状态。

## L1 · Shizuku（ADB/shell 级）

- 原理：Shizuku Service 以 ADB 授权在用户空间起系统服务，第三方 App 通过 Binder 调系统 API；可拿 `IActivityTaskManager.getTasks()` 等隐藏 API 精确取顶层 Activity、监听 Home/熄屏。
- 激活：开发者选项 + 无线调试/USB 调试，或 root 直接起；**重启后可能需要重新激活**（ADB 授权临时性）。
- APP 内：`Shizuku.pingBinder()` 探活 → 授权弹窗 → 未运行则**自动降级 L0**，不允许裸奔。
- 用途：更快更准的探测、辅助隐藏/冻结类操作（取决于可用 API），降低无障碍被 ROM 静默杀掉的风险。

## L2 · Dhizuku / Device Owner（真正的高权限）

- **Dhizuku**（v2.13.x，2026-11 仍在更新）：占住唯一的 Device Owner 槽位，通过 Binder 代理把 DO 能力委派给多个 App（Hail、Canta、App Manager 等已在用）；`Dhizuku.init()` → `requestPermission()` → `binderWrapper(DevicePolicyManager)`。
- 激活三条路：root（Magisk/KernelSU/APatch）、**Shizuku 激活**（无需 PC）、`adb shell dpm set-device-owner com.rosan.dhizuku/.server.DhizukuDAReceiver`。
- **硬门槛**：设备必须**零账号**（`dumpsys account` 无 `Account {...}` 行），否则报 `IllegalStateException: Not allowed to set the device owner because there are already some accounts on the device`；激活后可把账号加回来。v2.11+ 有「waiting for activation」问题，社区建议用 v2.10.1 或升级到 2.13.x 后排查。
- 可用的 DO 级 API（DevicePolicyManager）：
  - `setApplicationHidden` / `setPackagesSuspended` —— 隐藏/冻结受管娱乐包（比遮罩更彻底，Hail 即用此道）
  - `setUninstallBlocked`、`setUserControlDisabledPackages` —— 防用户强停/卸载/改权限
  - `setAutoTimeEnabled` —— 强制自动时间，配合单调时钟防「改时间重置额度」
  - `setLockTaskPackages` —— 锁定任务模式（自助服务终端式，仅 DPC 白名单应用可运行，需谨慎，容易把手机搞到不可用）
- 撤销/逃生：`dpm remove-active-admin` 或 Dhizuku 设置里 Deactivate Device Owner；安全模式、恢复出厂、ADB 仍是理论出口。**保留紧急逃生通道**是项目宪法，不追求绝对封锁。

## 2025–2026 系统变更（必须适配）

- Android 15：dataSync 前台服务有运行时长限制；`BOOT_COMPLETED` 不能再启动部分 FGS（含 dataSync / mediaProcessing）；有 `SYSTEM_ALERT_WINDOW` 也不够，必须**当前有可见叠加窗口**才能从后台起 FGS。
- Android 16：从 FGS 启动的后台作业（JobScheduler / WorkManager / DownloadManager）受各自运行时配额；「用户发起的数据传输作业」例外。
-  implication：开机自启不要指望 BOOT_COMPLETED 直接拉 dataSync FGS；用 `setAlarmClock` / 用户可见 overlay / 无障碍服务豁免 + 自检 worker 组合。FGS 必须声明 `foregroundServiceType` 及对应权限，否则 `SecurityException`。

## 国产 ROM 白名单（知止 / StopScrolling 的实测清单）

- 小米/红米/POCO：悬浮窗 +「后台弹出界面」+ 自启动
- OPPO/一加/realme：「允许后台弹出界面」「允许自启动」「允许关联启动」
- 华为/荣耀：应用启动管理改手动，打开三个子开关
- vivo/iQOO：「后台弹出界面」+ 自启动
- APP 权限引导页按机型识别，只显示本机对应步骤并给跳转按钮；跳转失败兜底到应用详情页。

## 后端管理状态机

```
L2 探活(Dhizuku/DO) ──挂──> L1 探活(Shizuku) ──挂──> L0 无障碍+UsageStats
      ↑                        ↑                          │
      └────── 15min 自检恢复 ←──┴──────────────────────────┘ 全挂 → 高优先级通知 + 默认锁定
```

## 诚实边界

- 无障碍属敏感权限，部分手机提示「谨防诈骗」；被系统静默杀掉**不会自动降级**，需重启或手动重开 → 必须 15 分钟自检 + 通知提醒。
- 第三方 App 拦不住 Home 手势；Yike 明确说锁机只是常驻遮罩近似实现，Brig 也承认 Home 可离开任何 App。
- UsageStats 前台识别有 0.5–2s 延迟（知止），AppLock 标为实验性后端（250ms 轮询），因此**关键拦截必须靠无障碍事件**。
- 用户仍可强停/卸载/ADB 撤销；L2 只是把成本抬高。定位是自律摩擦，不是监狱。


## 阶段 1 落地补记

- 已装应用发现：`<queries>` + launcher intent + `QUERY_ALL_PACKAGES`（官方允许用例含无障碍/设备管理应用；侧载分发不受 Play 审核），实现见 `apps/InstalledApps.kt`。[citation:1][citation:2]
- Manifest 已声明 INTERNET / POST_NOTIFICATIONS / SYSTEM_ALERT_WINDOW / PACKAGE_USAGE_STATS / QUERY_ALL_PACKAGES / FOREGROUND_SERVICE(_DATA_SYNC) / USE_FULL_SCREEN_INTENT / RECEIVE_BOOT_COMPLETED；无障碍服务配置 `res/xml/accessibility_config.xml` 不开 `canRetrieveWindowContent`（不读屏幕内容）。
- BootReceiver 只重建 WorkManager 调度，不直接起 dataSync FGS —— 正是绕开 Android 15 的 BOOT_COMPLETED 限制。
