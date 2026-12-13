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
