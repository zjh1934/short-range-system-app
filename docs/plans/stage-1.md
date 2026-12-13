# 阶段 1 计划（APP 骨架）与验收标准

> 规则：每项交付必须给出可核对的文件/commit/测试输出，不接受「写好了」。

| # | 任务 | 产出 | 验收标准 |
| --- | --- | --- | --- |
| 1 | Android 工程骨架 | `settings.gradle.kts`、`build.gradle.kts`、`app/src/main/AndroidManifest.xml`、Compose 主题 | `./gradlew :app:assembleDebug` 成功产出 APK |
| 2 | 本地数据层 | Room 实体/DAO（快照、nonce、单调水位、outbox）+ DataStore（ETag/version/只读 PAT） | 单元测试覆盖 version 单调与 nonce 唯一约束 |
| 3 | `SyncWorker` | 单文件条件请求、ETag/304 处理、退避表、唯一工作 KEEP | 单测：200 落库 / 304 不动 / 404 保持锁定 / 429 按 reset 退避；`WorkInfo` 不作业务事实来源 |
| 4 | `SystemSpeaker` | TTS 封装：初始化竞态缓存、QUEUE_FLUSH、utteranceId | 静音与引擎缺失下降级为通知，不丢开场播报 |
| 5 | `Enforcer.decide()` | 纯函数状态机 Allow/Block | 单测：白名单放行、默认拦截、到期回锁、离线回落 |
| 6 | 权限引导页 | L0 权限清单 + 探活 + 机型跳转 | 权限横幅在回到前台自动刷新状态 |
| 7 | 出包工作流 | `.github/workflows/build-apk.yml` | Actions 绿灯，`app-debug` artifact 可下载 |
| 8 | 凭据轮换 | 细粒度 PAT / GitHub App 替换 classic PAT 写入凭据 | 用 `curl` 验证「授权仓 200、未选私有仓 404/403」，不回显 token |

阶段 1 完成条件：1–7 全绿且 `STATE.md` / `CHANGELOG.md` 有对应留痕；阶段 2（锁机引擎与保活）另排。

## 阶段 1 验收记录（2026-12-14）

| # | 结果 | 证据 |
| --- | --- | --- |
| 1 工程骨架 | ✅ | `settings.gradle.kts` / `app/build.gradle.kts` / Manifest / Compose 主题，CI 编译通过 |
| 2 本地数据层 | ✅（按 ADR-0009 调整为 SharedPreferences） | `data/SyncStore.kt`；单测覆盖 version 单调与 nonce 去重逻辑 |
| 3 SyncWorker | ✅ | `sync/RelayClient.kt` / `SyncWorker.kt` / `BootReceiver.kt`；304 不解析、429 retry、404 不空转 |
| 4 SystemSpeaker | ✅ | `tts/SystemSpeaker.kt`，初始化竞态缓存 + QUEUE_FLUSH |
| 5 Enforcer | ✅ | 8 个 JVM 单测全过；其中「离线回落」用例发现并修掉 fail-open 漏洞 |
| 6 权限引导页 | ⏳ 部分 | Manifest 权限与无障碍配置齐；引导页/机型跳转留阶段 2 |
| 7 出包工作流 | ✅ | `build-apk.yml` run 49155387483 success，artifact + SHA256SUMS |
| 8 凭据轮换 | ⏳ | 经典 PAT 仍在用，待用户拍板 |

阶段 1 完成条件：1–5、7 全绿；6 部分、8 待拍板，已在 STATE.md 标注。
