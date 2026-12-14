# 代码来源清单（拿来主义登记簿）

> 本轮（2026-12-14）实际下载精读 20 份源码到本机 `research_snippets/`，不入库。
> 只以 MIT 项目为代码底稿；GPL / 无许可项目只读思路。所有适配代码在公开仓，可逐文件核对。

| 本仓文件 | 来源 | 许可 | 适配点 |
| --- | --- | --- | --- |
| `app/src/main/java/.../apps/InstalledApps.kt` | zspro/stopscrolling `data/AppInfoHelper.kt`（2026-10） | MIT | 去掉图标/启动次数，保留 launcher intent + `queryIntentActivities` 序列处理 |
| `app/src/main/java/.../engine/GuardService.kt` | zspro/stopscrolling `service/GuardAccessibilityService.kt`（2026-10） | MIT | 决策外置到纯函数 Enforcer；解锁窗口只认验签通过的包名；按包名防抖保留 |
| `app/src/main/java/.../engine/OverlayController.kt` | KlayPeter/Halt `guard/OverlayController.kt`（2026-11） | MIT | 系统终端配色与文案；TYPE_APPLICATION_OVERLAY 全屏遮罩结构保留 |
| `app/src/main/java/.../engine/ClockGuard.kt` | KlayPeter/Halt `guard/ClockGuard.kt`（2026-11） | MIT | 墙钟 vs elapsedRealtime 差值检测，简化存储键 |
| `app/src/main/java/.../engine/Enforcer.kt` | KlayPeter/Halt `enforcement/Enforcer.kt`（2026-11） | MIT | 输入从「额度」换成权威快照 + 解锁窗口 + 时钟异常；默认态是锁、离线回落 |
| `app/src/test/java/.../EnforcerTest.kt` | KlayPeter/Halt `EnforcerTest.kt`（2026-11） | MIT | 8 个用例改为本系统状态机边界（含离线 fail-open 回归用例） |
| `app/build.gradle.kts` | zspro/stopscrolling / KlayPeter/Halt 的 `app/build.gradle.kts` | MIT | 固定 applicationId、versionCode 注入、fixed signingConfig（ADR-0007） |
| `.github/workflows/build-apk.yml` | mbpz/camPush `android.yml`（2026-10）+ jarod360/Berry-FCM-OS7 `build-apk.yml`（2026-11） | 无许可 / NOASSERTION，仅借鉴结构 | 版本注入、4 Secret 解码、apksigner 验签、artifact；新增 aapt 包名断言与失败日志 issue 上报 |
| `app/src/main/java/.../ui/*.kt` | bhumax-m/Ascend `SystemComponents.kt`、QuestPhone `RewardDialog`/`HardLockDialog` 思路 | 无许可 / GPL-3.0，**未复制代码** | 系统终端风大字卡、任务/审核/解锁状态分区（自行实现 Compose） |
| `sync/RelayClient.kt` `SyncWorker.kt` | GitHub 官方 REST 最佳实践 + offline sync / WorkManager 可靠性实践 | 文档结论 | 单文件 ETag 条件请求、304 不解析、唯一工作 KEEP、退避交给 WorkManager |
| `tts/SystemSpeaker.kt` | Android 官方 TextToSpeech 文档 | 官方文档 | QUEUE_FLUSH、pendingUtterance、utteranceId |

## 许可与红线

- 本仓代码以 MIT/Apache 兼容方式自行编写与适配；GPL-3.0 项目（QuestPhone）与无许可项目（Ascend、camPush、BerryFCM）**没有被复制实现**，只参考结构与设计决策。
- 若后续直接引入某项目文件，需先核对该仓库 LICENSE 并在本表登记，必要时同步调整本仓 LICENSE。
- 抓取日期与来源 pushed 时间见 `docs/research/2026-12-技术调研.md` 第 4 节。

## 阶段 2/3 新增来源（2026-12-14）

| 本仓文件 | 来源 | 许可 | 适配点 |
| --- | --- | --- | --- |
| `engine/GuardianService.kt` `GuardHealthWorker.kt` | KlayPeter/Halt `GuardianService.kt` `GuardHealthWorker.kt`（2026-11） | MIT | specialUse 类型、渠道分级、协程生命周期、自检不启动 FGS |
| `util/RomCompat.kt` | zspro/stopscrolling `RomCompat.kt`（2026-10） | MIT | 保留实测组件名与逐级 fallback，替换文案、加后台弹出界面入口 |
| `util/PermissionChecker.kt` `Notifications.kt` | stopscrolling `PermissionChecker.kt` `Notifications.kt`、Halt `Notifier.kt` | MIT | 四层探活、渠道分级、全屏 intent |
| `sync/WakeReceiver.kt` | ntfy 官方 Integrations / Automation apps 文档 | 官方文档 | `MESSAGE_RECEIVED` 广播 + extras 校验 + 30s 节流 |
| `engine/ShizukuBackend.kt` `DeviceOwnerBackend.kt` | ithelp《Day 8/9 把 Shizuku 接进专案》、Shizako API 指南、Dhizuku 2.13.1 | 文档 | 反射软接入探活，不引入额外依赖；授权按 UID+签名绑定 |
| `ui/SystemTokens.kt` `SystemScreen.kt` `PermissionGuideScreen.kt` | **GitHub skill** `dinoy-raj/material-3-expressive-skill` v0.2.0 SKILL.md | MIT（skill 内声明） | M3E token/形状/间距/强调字/屏幕模式/状态/可访问性准则 |
| `verify/SignatureVerifier.kt` | Ed25519 离线许可体系设计、Tink `Ed25519Verify` | 文档 / Apache-2.0 | 规范化串、指纹多点校验、验签顺序 |
| `tools/sign_unlock.py` | 本仓自写（私钥不入库） | 本仓 | 与 `canonical()` 完全一致的签发工具 |

### M3E skill 审查清单：实际跑过的检查
- [x] 单一 hero + Hub 模式；token 化颜色/形状/间距/字型；暗色主题；48dp+ pill 按钮；无分隔线/边条
- [x] loading / empty / offline / approved / rejected / pending-verify 状态都有对应 UI
- [x] 句子式第二人称文案、动词按钮、状态不只靠颜色（同时有文字标签）
- [x] 未升级依赖、未换品牌/字体库（skill 第 0 步与 Don't 条款）
- [ ] 亮色主题、expanded 布局（平板/折叠屏）、200% 字体缩放与 RTL 真机验证、haptics、形状库 morph —— 尚未真机验证，不做虚假勾选

## 发布通道新增（2026-12-14）

`tools/update_release_feed.py` 为本仓自写；`gh release create` 为 GitHub CLI 官方命令；`/releases/latest/download/<asset>` 与 `releases.atom` 均为 GitHub 官方公开能力，无第三方依赖、无新增许可义务。

## 角色纠偏轮新增来源（2026-12-14，ADR-0015）

| 本轮改动 | 依据 | 许可/性质 |
| --- | --- | --- |
| `docs/系统设定.md` 角色契约与口吻 | 百度百科「网络小说中主角获得特殊系统的设定类型」：系统发布任务→奖励/惩罚循环、面板数据化、经验值/等级 | 公开资料，引用观点 |
| 「叮——」播报钩子 | 起点中文网《【妄谈】系统流》：以「叮!」开头；系统给出主线目标-接受-发布任务-完成-奖励-新任务 | 公开资料，引用观点 |
| 四档难度 / XP / 称号 / streak | Life RPG（Fossdroid, 2026-10-27, GPL-3.0）quest 四档、XP、等级、连续打卡、称号（只读思路，不复制 GPL 代码） | GPL-3.0（仅参考） |
| Persona / 与系统对话 / 任务感知面板 | System-SL（GitHub, GPL-3.0-or-later, "Arise, Player"） | GPL-3.0（仅参考） |
| 终端风主题思路 | LifeOS（GitHub, Kotlin/Compose, 8-bit Console 等主题预设） | 仅参考 |
| `ui/SystemCopy.kt` `SystemAnnouncement` `HostStatusBar` | 本仓自写，按 M3E skill 准则与产品宪法落台词与面板 | 本仓 |

### 本轮 Kotlin 踩坑备忘
- `"$DING验收通过"` 中中文字符属于合法标识符字符，编译器找 `DING验收通过` 变量 ⇒ `Unresolved reference`；必须写 `"${DING}验收通过"`。已由 CI 红灯暴露并修复（issue #5）。

## 真机可用性轮新增来源（2026-12-14，ADR-0016）

| 本轮改动 | 依据 | 许可/性质 |
| --- | --- | --- |
| `rememberResumeTick()` ON_RESUME 刷新权限 | 官方《Jetpack Compose 中的生命周期》（LifecycleEventEffect/currentStateAsState）；android-remote-control-mcp `PermissionsSettingsScreen.kt` 的 ON_RESUME 逻辑 | 官方文档 / 开源实践参考 |
| `TokenVault` 用 AndroidKeyStore AES-GCM | 官方 `androidx.security.crypto` API 参考（2026-12-08 标注 EncryptedSharedPreferences/MasterKey deprecated，建议 KeyGenerator + AndroidKeyStore）；Netguru《AndroidX Security in 2026》 | 官方文档，未引入废弃库 |
| 同步结果反馈与 1s 轮询 | 官方《Observe intermediate worker progress》（WorkInfo/outputData/setProgress）；2026 实践文的 1 秒间隔去重思路 | 官方文档，采用等价本地状态路径 |
| `Activation` / `BindingScreen` / `PermissionStatusRow` / `SyncResultCard` | 本仓自写，按 ADR-0016 与产品宪法落 | 本仓 |

## 手与面板轮新增来源（2026-12-14，ADR-0017/0018）

| 本轮改动 | 依据 | 许可/性质 |
| --- | --- | --- |
| `PanelScreen` WebView 安全配置 | 官方《WebView - 不安全的文件包含》《在 WebView 中构建 Web 应用》 | 官方文档 |
| `loadDataWithBaseURL` 指定源 | 2026 实践文（空源 XHR 被拦） | 公开资料 |
| `LogUploadWorker` PUT contents 带 sha | 官方 REST contents 端点文档 | 官方文档 |
| `SnapshotSeal` 规范化与验签 | JCS/RFC8785 思路、微软 AI 代理加密收据、ADR-0047 证据签名、avr/1 收据、protect-mcp 审计链 | 公开资料，思路参考 |
| `HandPolicy` / `PanelRepository` / `LogBook` / `panel/index.html` | 本仓 / 中转仓自写 | 本仓 |

## 交互重做轮新增来源（2026-12-14，ADR-0020）

| 本轮改动 | 依据 | 许可/性质 |
| --- | --- | --- |
| `SetupFlow` 三步 + 进度条 | 2026 onboarding 最佳实践（2–3 步上限）、floow.design 2026 playbook（Step X of N）、Material《Onboarding》Quickstart | 公开资料 |
| 权限 primer 卡 + 单按钮 | 2026 permission priming 模式、Appetite UI 对 HIG/Android Developers 的 2026-10 核对 | 公开资料 |
| `LinearProgressIndicator` +「已授权 x/4」+ ON_RESUME | 2026-12 GitHub《Onboarding v2 — 权限全量引导》同构实践 | 开源实践参考 |
| 错态按类型 CTA、诊断折叠 | 官方《功能块(空白)状态》、2026 空态四层模型、Cove 离线 AI 空状态 | 官方文档 + 公开资料 |
| M3 视觉与进度组件 | Material I/O 2026 / M3 Expressive、ADR-0011 的 `dinoy-raj/material-3-expressive-skill`（MIT） | 官方 + MIT skill 准则 |
| 模式参考未引依赖 | AppIntro（Apache-2.0, 2026-12-08）、OnboardingScreen-JetpackCompose v2.0.0（2026-03-24, 32 变体） | 只读模式，不复制代码 |
