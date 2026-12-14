# CHANGELOG.md · 成果与验收留痕

格式：日期 / 阶段 / 改了什么 / 可核对证据 / 验收结果。不接受「完成了」式条目。

## 2026-12-14 · 阶段 0 第 1 轮（仓与初版方案）

- 建 `short-range-system-relay`（私密）与 `short-range-system-app`（当时私密）两仓；落初版方案、资料清单、state 示例、APP 规划 README。
- 证据：两仓 README、docs/方案设计.md、docs/资料与依据.md、protocol/example-state.json。
- 验收：文件可查；用户反馈技术深度不足、要求 app 仓公开、要求自行调研并落工程文件。→ 本轮整改。

## 2026-12-14 · 阶段 0 第 2 轮（工程化整改）

- app 仓转公开；relay 保持私密。
- 落工程文件体系：AGENTS / PROJECT / STATE / MEMORY / DECISIONS / CHANGELOG + ADR 0001–0006。
- 落设计文件 8 份：architecture、sync-spec、permissions、collab-protocol、ui-design、security、ci-cd、research/2026-12-技术调研。
- 落 `docs/plans/stage-1.md`、`.gitignore`、`.github/workflows/docs-check.yml`（工程校验 CI）。
- 私有仓落 `state.json` v1、`protocol/state.schema.json`、`docs/指令写入规范.md`、`docs/验收手册.md`、`docs/任务模板.md` 及各归档目录 README。
- 调研：3 轮检索（官方文档/2026 新资料/开源项目）+ Android 前台服务变更页精读，结论写入调研报告。
- 验收口径：以本仓与私有仓文件列表、commit 为准；`docs-check.yml` 绿灯为工程完整性信号。

## 2026-12-14 · 阶段 1（固定身份 + 拿来主义核心代码）

- 自查上下文：按 AGENTS.md 顺序读 STATE/MEMORY/PROJECT，再补 3 类检索 + GitHub API 按 pushed 时间筛 2026 新项目，下载 20 份源码到 `research_snippets/`（本地参考，不入库）。
- 新查到的 2026 项目：zspro/stopscrolling（2026-10，MIT）、KlayPeter/Halt（2026-11，MIT）、bhumax-m/Ascend（2026-12-11）、QuestPhone（2026-08，GPL-3.0）、mbpz/camPush（2026-10 CI 版本注入）、jarod360/Berry-FCM-OS7（2026-11 固定签名实践）。GPL/无许可项目只借鉴思路不复制代码。
- 固定身份：生成 PKCS12 keystore，4 个 Actions Secrets 经 sealed-box 加密配置；`app/build.gradle.kts` 写死 applicationId，CI 注入 `-PappVersionCode`；debug 与 release 共用固定 signingConfig。
- 落地 26 个代码/配置文件：Gradle/CI/Manifest/资源 + data/sync/engine/apps/tts/verify/ui 各层 Kotlin + 8 个 JVM 单测。
- 工程文件维护：STATE/CHANGELOG/MEMORY/DECISIONS、ADR 0007–0009、code-provenance、implementation-notes、调研报告增补、stage-1 打勾/stage-2 计划、ci-cd/architecture/permissions/collab-protocol/README 同步。
- 私有仓：新增 `docs/中转仓设计.md`、`docs/dry-run-端到端示例.md`，更新写入规范与 README。
- 验收：CI 首次红灯 → 靠失败日志 issue 定位 2 个 Kotlin 编译错误 → 修复 → 单测暴露 fail-open 漏洞 → 修复 → **run 49155387483 success**，artifact `short-range-system-0.1.N-N`。可核对路径：`.github/workflows/build-apk.yml`、`app/src/test/java/.../EnforcerTest.kt`、issue #1/#2（已关闭）。

## 2026-12-14 · 阶段 2 + 3（守护、唤醒、M3E UI、验签闭环）

- 补上下文：按 AGENTS.md 读 STATE/MEMORY，用 2 组关键词找 skill（技能市场无对口候选），转去 GitHub 按 pushed 时间筛 2026 设计类 Agent Skills 仓库，下载 12 份守护/ROM/通知源码 + 4 个 GitHub skill 的 SKILL.md 精读。
- 采用 GitHub 上的 `dinoy-raj/material-3-expressive-skill` v0.2.0（MIT）做 UI 准则，模式 map onto their theme，不升级依赖；ADR-0011 与 code-provenance 登记实际跑过的审查项。
- 用 Git Data API **一次 commit 批量推 25 个代码文件**（不再逐文件 PUT 触发一串 CI），CI run 49157112906 一次绿灯。
- 阶段 3 推 24 个文件（Ed25519 验签闭环、签发工具、工程文件与 GitHub 界面元数据），红灯 2 次：① `android.util.Base64` 在 JVM 单测是 stub → 全改 `java.util.Base64`（minSdk 26 可用）；②「设备指纹为空」测试用例用了带 hash 的测试向量 → 换对应 payload 的合法签名。issue #3/#4 已关，最终 run **49158004517 success**、artifact `short-range-system-0.1.79-79`、30 单测全过。
- relay 仓批量推 4 文件：`.github/workflows/wake.yml`（push state.json → 无语义 tick）+ 中转仓设计/写入规范/README 同步。
- 工程文件维护：STATE/CHANGELOG/MEMORY/DECISIONS、ADR 0010–0013、code-provenance、implementation-notes、research 第三轮、stage-2 打勾/stage-3 计划、README、docs-check 清单（≥13 ADR + tools/sign_unlock.py）、仓库 description + 10 topics。
- 验收可核对：commits `05676c4` / `f76a052` / `33b03be` / `cd4ce94`，CI runs 49157112906、49158004517，artifact 两次出包，公开仓敏感扫描不含任何私钥/token。

## 2026-12-14 · 发布与订阅通道（ADR-0014）

- 用户要在手机端 RSS/Atom 订阅器里填一个地址持续拿最新版 APK。查得此前只有 Actions artifact（30 天过期、下载需登录），不能做公开订阅源，故改 `build-apk.yml`：`permissions.contents: write` + `gh release create` 发 Release，asset 名固定 `short-range-system.apk` / `SHA256SUMS.txt`，tag `v0.1.<versionCode>`，已存在则 `--clobber` 覆盖。
- 固定 asset 名 ⇒ 官方稳定直链 `/releases/latest/download/short-range-system.apk`；官方 `releases.atom` 自动有 entry。
- 新增 `tools/update_release_feed.py`：生成 `feeds/release.atom`，每 entry 带 `rel="enclosure" type="application/vnd.android.package-archive"` 指向 APK 直链；CI 发版后用 `GITHUB_TOKEN` 回写，`[skip ci]` 不触发下游工作流（与踩坑备忘一致，本轮再次验证无循环出包）。
- 实测：CI run **49159061115 success**（12 步全绿，30 单测），Release `v0.1.81`、直链重定向到 `release-assets.githubusercontent.com`、官方 atom 1 条 entry、自建 feed 1 条 enclosure 全部核对通过。沙盒出口对 `release-assets.githubusercontent.com` 返回策略 403（与 maven central 相同的环境策略限制，非仓库配置问题），故直链以 GitHub 官方能力为准，未在本环境下载实体文件。
- 国内友好性：`cdn.jsdelivr.net/gh/...@main/feeds/release.atom` 实测 200 且 `content-type: application/atom+xml`（优于 raw 的 text/plain），列为首选订阅地址；`fastly.jsdelivr.net` 在本环境 403，不作推荐。
- 工程文件维护：ADR-0014、DECISIONS、README 订阅段、ci-cd、code-provenance、docs-check 清单（≥14 ADR + 两个工具）、STATE/CHANGELOG 本文件；仓库描述与 topics 上轮已同步。

## 2026-12-14 · 方向纠偏：系统流金手指（ADR-0015）

- 用户指出大方向不能跑偏：这是**小说/短剧里的系统金手指**，我扮演系统角色发布任务，不是"自律守护工具"。按 AGENTS.md 补上下文（STATE/MEMORY/PROJECT/schema/UI）并做第四轮资料：百度百科系统流词条、起点《【妄谈】系统流》《统治网文20年》、Life RPG（2026-10, GPL-3.0 只读思路）、System-SL、LifeOS、Habit-Maker/Frequent Habits。
- 设计先于代码：第一批 commit `389a0df` 落 `docs/系统设定.md`（产品宪法）、ADR-0015、PROJECT.md 角色不变量、ui-design 方向；relay commit `4cad680` 落协议 v2（schema v2 / example / 模板 / 写入规范 / 验收手册 / dry-run / 中转仓设计 / README）+ **真实第一条主线任务 task-001** 与归档。
- 第二批 commit `cc9ee91` 落 17 文件：`StateModels.kt` v2、`SystemCopy.kt` 台词库、`SystemScreen.kt` 系统面板（宿主档案条 + 系统公告大卡 + 系统日志 + 终端诊断下沉）、`SyncWorker` 去重播报/裁决播报、`SyncStore` 播报水位、`SystemSpeaker.announce`、执行端三处口吻、5 个新单测、工程文件全套；GitHub 界面 description/topics 同步。
- 红灯一次：Kotlin `"$DING验收通过"` 把中文当标识符导致 `Unresolved reference 'DING验收通过'`，改 `${DING}` 后 commit `7f671f4` 修复；issue #5 已关。
- **最终验收**：run **49160265924 success**，35 单测全过，Release `v0.1.86`、artifact `short-range-system-0.1.86-86`（7,896,215 B），订阅源由 CI 自动回写。订阅地址不变。
- 角色体验验收项：面板一级信息层无工程术语、播报以「叮——」起头、公告含惩罚/奖励预告与 XP、审核结论带理由、宿主档案只绑 approved、奖惩确定性执行。

- 订阅通道再完善：实测发版后仓库内 feed 立即更新但 jsDelivr `@main` 缓存滞后（仍显示旧版）⇒ 订阅**主推官方 `releases.atom`**（实时），CDN 版标注为国内备选；CI 增加 best-effort `purge.jsdelivr.net` 刷新步骤（失败只 warning），并把"条目/说明里的直链永远最新"写进 ADR-0014 补记。commit `35d7a37`，run **49160777549 success**（14 步全绿），Release `v0.1.89`。
- 本轮累计红灯一次（Kotlin `$DING中文` 模板歧义，issue #5 已关）、绿灯三次；工程文件与 GitHub 界面每轮同步，敏感扫描实质 CLEAN（命中项为 docs-check 的禁用文件名规则本身）。

## 2026-12-14 · 系统之手 / HTML 面板 / 详细日志（ADR-0017/0018）

- 用户新方案：APP 是「我的手」（控制什么时候什么软件可用）+「我的面板」（加载我发布的 HTML，前端随便改），日志上传中转仓，TTS 不做也行。
- 第六轮补资料：官方 WebView 不安全文件包含与构建 Web 应用、contents REST 端点（Contents: write + blob sha）、细粒度 PAT 权限模型、JCS/RFC8785 Ed25519 收据与审计链实践，以及 2026 年"contents:write 也能重写代码"的权限粒度风险文。
- relay commit `6b3932b`：state.json v3（含真实 Ed25519 seal）、`panel/index.html` 第一版、schema v3、`logs/README.md`、日志/面板规范、`tools/sign_state.py`、写入规范/中转仓设计/README 同步。
- app commit `630034d`：ADR-0017/0018、`docs/手与面板设计.md`、PROJECT 手与面板不变量、DECISIONS、stage-5 计划、docs-check。
- 代码轮：`StateModels` v3、`SnapshotSeal`（固定向量 6 单测，与签名工具对齐）、`HandPolicy`（9 单测）、`PanelRepository` + `PanelScreen`（官方 WebView 安全配置 + 4 方法 JS 桥）、`LogBook` + `LogUploadWorker`、`SyncWorker` 验签/日志、`GuardService` 接入手与日志、`MainActivity`/`SystemScreen`/`BindingScreen` 接线。
- 设计要点：写日志凭据不能按目录限权 ⇒ 整份快照 seal + 面板 sha256 双重兜底；验签失败拒绝整份快照并回落，不误拦所有应用；日志脱敏、只本地队列上限 500 行、成功才 ack。

- **红灯复盘（重要）**：`04b41b1` 起连续 7 个 commit 的 CI 全报 `TokenVault.kt ... Missing '}'`。前几轮误判为"Kotlin 模板歧义"，改 mask 行无效；逐行打印 GitHub 上的文件才发现**真因是 object 缺少闭合大括号**（生成脚本截断）。commit `c515e13` 补括号 → 编译通过 → 暴露 1 个单测时间口径错误（`nowWallMs` 用 1970 相对毫秒 vs `OffsetDateTime` 绝对 epoch），`4587853` 修复 → run 49163345819 success（61 单测）。
- 自查再加一层：新增 `SnapshotSealFullTest` 全字段合成向量（任务/规则/裁决/解封/播报/档案数值全覆盖），验证 Kotlin `canonical()` 与中转仓 `tools/sign_state.py` 顺序一致，`bc4f99c` 的 step 8 通过（64 单测）；该 run 仅 `upload-artifact` 瞬时失败，rerun attempt 2 全绿并发布 `v0.1.103`。
- 最终验收：relay v3 快照 seal 用 workspace 公钥离线验签 OK（公钥与 APK 内置常量一致）、`panel/index.html` sha256 与 `panel.sha256` 一致、公开仓 100+ 文件 / 18 ADR、订阅源、Release、topics、敏感扫描全部核对；issue 全关。
- 诚实边界：用户之前真机装的是 `v0.1.89` 之前的旧包（没有激活闸门，所以一开无障碍就全应用被踢）；**`v0.1.103` 是第一个同时含激活闸门 + 手 + HTML 面板 + 日志且 CI 全绿的版本**。

## 2026-12-14 · 订阅源纠偏（ADR-0019，用户截图反馈）

- 现象：订阅器 6 个版本列表里 `0.1.103/0.1.101/0.1.92` 三条「失败」，详情「服务器返回了网页，而不是要下载的文件」「0 B」「HTTP github.com」。
- 逐项实测定位：官方 `releases.atom` 6 entry 与截图一一对应、**无 enclosure**，entry link 是 `type="text/html"` 的 tag 网页；阅读器「自动下载」抓网页当附件 → 0 B 失败。此前把官方源列为"主推"是口径错误。
- 顺带查实备选通道同样坏：`purge.jsdelivr.net` POST 返回 `403 policy_default_denied`，CDN `@main` 的 `age≈3398s`、内容停在 **v0.1.81**（1 条 entry），滞后 5 版；`raw.githubusercontent.com` 超时。若自动下载走 CDN 版会装回没有激活闸门的旧包，正是「开无障碍全被踢」的那类包。
- 修复：启用 GitHub Pages（legacy, `main:/docs`），feed 镜像到 `docs/feeds/release.atom`，对外 `https://zjh1934.github.io/short-range-system-app/feeds/release.atom`；`update_release_feed.py` 双写、CI 双 add、purge 步骤换「Verify Pages feed」best-effort；新增 `docs/index.html` 下载页；README / Release notes / STATE / DECISIONS / docs-check 口径全部改为「自动下载用 Pages 源，官方 atom 仅阅读」。
- 不改 APK：本轮是发布通道修复，`v0.1.103` 仍是最新可用包。

- 补一刀（ADR-0019 修正）：Pages 构建 `status: built` 但沙盒出口访问 `github.io` 403，国内可达性不保证 ⇒ **主推改为 release asset 同通道订阅源** `https://github.com/zjh1934/short-range-system-app/releases/latest/download/release.atom`：CI 发版步骤调 `update_release_feed.py` 后用 `gh release upload …#release.atom --clobber` 挂 asset，Pages 降为备选，`Verify feed asset` 兜底校验。已给 v0.1.103 补挂 asset，用户当下即可换源。

## 2026-12-14 · 人机交互重做（ADR-0020，用户真机 4 图 +「不是人用的 / 无从下手」）

- 用户要求找 26 年优秀软件截图作 UI 参考、把体验做好。第九轮补查：2026 onboarding 最佳实践（2–3 步 / <2min 激活）、floow.design 2026 playbook（permission priming）、Material《Onboarding》Quickstart、Appetite UI 图集（2026-10 核对 HIG）、2026-12《Onboarding v2 权限全量引导》（LinearProgressIndicator + 已授权 x/y + ON_RESUME）、官方空状态与 2026 空态四层模型、Material I/O 2026 / M3 Expressive、AppIntro（2026-12-08）、OnboardingScreen-JetpackCompose v2.0.0（2026-03-24，32 变体）。技能市场检索无对口 UI skill，沿用 ADR-0011 的 GitHub M3E skill 准则。
- 逐图诊断：首屏是 401/OFFLINE 仪表盘而非引导；错误码无人话无 CTA；「封禁维持」与激活闸门矛盾；权限 chip 截断换行；4 按钮挤一行出现小灰块；面板 HTML 页是死胡同；Snackbar 之后没有结果落点。
- 落地：`ui/SetupFlow.kt`（欢迎→只读钥匙→权限 primer→接收指令，进度条 + 持久化 + 跳过后可续 + ON_RESUME 回填）、`MainActivity` 首启路由、`SystemScreen` 整份重写（`ActionCard` 错态 CTA、诊断折叠、两列等权按钮）、`PermissionStatus` tile 修截断、`PanelScreen` 空态给两个动作、`SystemCopy` 人话化 + 引导台词 + CTA 映射；`SystemCopyTest` 扩 3 个（共 67）。
- 不引第三方 UI 库：AppIntro / OnboardingScreen 只作模式参考，保持固定签名与 CI 基线稳定。
- 红灯复盘：`PanelScreen` 漏 `dp` import（issue #12）、旧 404 断言仍查「私密仓」而新文案改「重新填」（issue #13），均已修并关 issue。

- **最终**：run **49206750406 success**，67 单测全过，Release **v0.1.121**（8,370,797 B APK + `release.atom` 26,123 B）；公开仓 119 文件 / 20 ADR，issue 全关。
- **发布通道连环红灯复盘（本轮新增，重要）**：为修 ADR-0019 订阅源，多次改 `build-apk.yml` 与 `tools/update_release_feed.py`。真因是加 Pages 双写副本时写了 `fp.write(new)`，而脚本里内容变量叫 `text` → `NameError`。因为 feed 上传步骤最初 `continue-on-error` 且 run 块无 `set -e`，该错误被 `echo` 兜底成 success，于是 **v0.1.112/114/117/119 四个版本都静默漏挂 `release.atom`**（`/releases/latest/download/release.atom` 会 404）。定位过程：拆出独立 best-effort 步骤 → 按 TAG 明确取 release 消除 latest 时序疑点 → 加 `set -o pipefail` + 失败日志直报 issue，从 issue #14 拿到 traceback 才锁死真因。修复 `fp.write(text)` 后 `Publish feed asset` 步骤真 success，v0.1.121 三个 asset 齐备。
- 教训：**best-effort 步骤不能没有 `set -e`/`pipefail`**，否则脚本挂了还显示绿；改脚本变量必须跑一次端到端（本次靠手动复现 `publish_feed_asset.py` 才确认能挂上）。

## 2026-12-14 · ADR-0021 界面预览与一屏可达性（真机「通知权限点不动、拉不动」）

- 真因：`SetupFlow` 内容区是普通 `Column` 无 `verticalScroll`，hero 大卡 + 进度卡 + 4 张权限大卡 + 按钮堆超屏，第 4 项「通知」的「去开启」与「继续下一步」落在屏外且不可滑动到达；`StepHero` 用 24dp 内边距 + headlineSmall + 28dp 圆角，块头过大层级糊。
- 用户明确要求「做按钮/功能前把前端画出来看一看协不协调、好不好用、美不美观」→ 新增 `docs/ui-preview/setup-step2.html`（360×780 手机框，深色 token 精确还原）+ chromium headless 截图自查，照稿改 Compose。
- 落地：内容区 `verticalScroll(rememberScrollState())`；主按钮 + 「稍后设置」固定 `bottomBar`；`CompactHero`（16dp 圆角 / titleLarge / bodySmall）；权限改 62dp 紧凑行（名称 + 单行 why + 右侧「已获取」或 32dp「去开启」）；文案压短；`docs-check.yml` 加 `verticalScroll`/`bottomBar`/预览稿静态防回退检查；ADR-0021、ui-design、stage-6、DECISIONS、STATE、MEMORY 同步。
- 口径：以后每改一个界面元素，先出预览稿截图自查，再动代码，不再拿用户真机当验收员。

- 最终：run **49208615031 success**，67 单测全过，Release **v0.1.125**（APK + SHA256SUMS + `release.atom`），docs-check 可达性检查通过，issue 全关。红灯一次为 `Modifier.background` 漏 import（issue #15/16，编译期即拦下），已修；顺手把 feed 步骤收窄到「发版成功才跑」，消除编译失败时的 404 噪音 issue。
- **流程口径变更**：`docs/ui-preview/` 预览稿 + 截图自查 + `docs-check` 可达性静态检查，从此是改界面的前置步骤，不再拿用户真机当验收员。

## 2026-12-14 · ADR-0022 原生/HTML 边界、验收提交通道 B、功能总账

- 用户质疑「把软件当网页写」「那些功能做了吗」「工程文件里一点计划都没有」。第十轮补查官方与 2026 一手资料（Compose 嵌 WebView、原生 vs WebView 壳路线对比、Contents API PUT、WorkManager 幂等、GitHub 私有仓双向通道）。
- 澄清并落文档：APP 本体是 Kotlin/Compose + Gradle 出 APK；HTML 只用于系统发布的内容层（中转仓 `panel/index.html`，sha256 + seal 保护）；`docs/ui-preview/` 是设计预览稿不进 APK。
- 中转仓：面板 v2 一份 HTML 承载任务详情/系统之手/系统日志/验收提交/关于五区；新增 `tools/publish_content.py`（算 sha256、更新指针、version+1、加广播、重签 seal）；`submissions/README.md` 定义真实提交格式与审核闭环；`docs/验收手册.md` 补我侧逐条审核步骤；`state.json` 升 V4、panel v2，seal 已重签并离线验签通过。
- 公开仓原生代码：`SubmissionPayload`（纯 Kotlin 单测 4 个）、`SubmissionOutbox`（持久化幂等队列）、`SubmissionWorker`（Contents API PUT，GET 200 幂等确认、404 创建、唯一工作+退避）、`SubmissionScreen`（Compose 可滚动+固定底栏）、`SystemBridge.submit(taskId)` 从 HTML 拉起原生页；`MainActivity` 接 SUBMISSION 屏、`SystemScreen` 加主色「提交验收材料」按钮。
- 新增 `docs/功能总账与路线图.md`（唯一进度账本：6 组功能状态 + 文件证据 + 阶段 7–10 路线图 + 系统侧默认推进/宿主侧必须动手分界），`AGENTS.md` 开工必读加它并写入「不等用户逐项踢」；`docs-check` 加总账与提交链路防回退检查；ADR 索引到 0022。
- **诚实边界**：`reviews[]` 仍为空，未伪造任何审核结论；阶段 7 等宿主真交第一份材料。`screenshot`/`usage_stats` 证据类型未做。

- 最终验收：`build-apk` run **49209813415 success**（71 单测全过）、Release **v0.1.128**、公开仓 128 文件 / 22 ADR、中转仓 V4 与 panel v2 sha256 实测一致、issue 全关。

## 2026-12-14 · ADR-0023 M3 多界面重做、应用清单与 Shizuku 真实执行

- 用户真机反馈「一个软件就一个界面吗」「该折叠不折叠、该多界面不多界面」「墨绿丑」「LOGO 和名字莫名其妙」「mui 规范看没看」「获取应用列表就是为了锁哪些应用」「Shizuku 权限能干那么多事不拿来干」「多去看 26 年资料」「在写文档还是做软件」。
- 第十一轮检索 2026 官方 M3 导航/insets/app bars/color roles/M3E rail/自适应图标几何与 Shizuku BinderWrapper 实操，逐条映射到组件（不是集中看一波凭记忆写）。
- 先出 `docs/ui-preview/app-shell-v3.html` 两屏预览稿并 chromium 截图自查，再动 Compose。
- 落地：`AppShell` NavigationBar 4 目的地（今日/应用/动态/设置）+ 二级页不显示底栏；`TodayScreen` 状态条 + 当前一件事 + 一个主按钮 + 折叠详情；`AppsScreen` 已装应用搜索/勾选/保存 + Shizuku 隐藏/恢复；`FeedScreen` 公告折叠 + HTML 面板入口；`SettingsScreen` 分组列表 + 折叠诊断。
- 名单链路：`SyncStore.managedPackages/saveManagedPackages`、`activation()` 改看宿主勾选、`GuardInput.localManaged`、`Enforcer` 合并本机与系统名单 —— 应用列表不再白拿。
- Shizuku 实操：`ShizukuExecutor` 用 `ShizukuBinderWrapper` 包装 package service → `IPackageManager.Stub.asInterface` → 反射 `setApplicationHiddenAsUser`，多签名 fallback、失败可读、结果写日志；未授权给请求入口。
- 视觉/身份：墨绿整体退役 → 蓝调 M3 角色；应用名改「界限」；108dp 自适应图标 + 66dp 安全区 + monochrome 单色层；Manifest/strings 同步。
- 中转仓 `panel/index.html` v3 同步蓝调，`publish_content.py` 重签至 `state.json` V5 / panel v3（sha256 `9ec8b144…`，离线验签通过）；**这次内容改版没有重新出包**。
- 工程文件：ADR-0023、功能总账新增 G 组与本轮状态、docs-check 加导航/清单/Shizuku/预览稿防回退、research 第十一轮、ui-design、README、STATE、MEMORY、DECISIONS 同步。
- 中间红灯一次：`ActivationGate.of` 要 List，本地名单是 Set（issue #17/18，编译期拦下），已修；最终 run **49214570224 success**、Release **v0.1.133**、71 单测全过。
- **诚实边界**：Shizuku 反射调用未在真机验（需 Shizuku 授权）；Dhizuku Binder 代理真调仍未做；旧 `SystemScreen`/`AppPickerScreen` 仍在库但未挂载，下轮清理。

## 2026-12-14 · ADR-0024 工作方式纠偏 + 一轮补齐证据与高权限能力

- 用户指出「用代码画图看」不是「再做个 HTML」、「一轮时间全去跑 CI」「一轮一轮只改一点点」。认两个问题：自查截图被当成交付物写进成果与 CI 检查；为漏 import 与 Set/List 类型不匹配各红一次、各等一次 CI。
- 工作方式：删 `docs/ui-preview/*.html`（不再入库/交付/检查）；新增 `tools/local_check.py` 本地静态自检（括号/易漏 Compose import/SystemTokens 引用/XML/已知类型坑），本地与 docs-check 同一套；**所有改动攒一批、一次推送、只等一次 CI**；AGENTS/MEMORY/ui-design 改口径。
- 本轮功能（一次批量交付，不再是皮肤小改）：截图证据真做（`EvidenceStore` + `SubmissionScreen` 选图 + `SubmissionWorker` base64 上传 `submissions/*-shot.jpg`）；用量证据真做（`UsageEvidence.today()` 取 UsageStatsManager 当日前台时长进载荷、应用页逐项显示）；Shizuku 加 `setPackagesSuspended` 冻结/解冻与 `forceStopPackage` 强停；动态页显示系统之手规则与已验签窗口有效期；载荷加 kind/evidence_files/usage（含单调时钟）；`SubmissionOutbox.attachShot` 保证截图名与 submission_id 一致；单测 8 个。
- 中转仓 `submissions/README.md` 同步图片附件格式与 usage 字段。
- 「是在写文档还是做软件」的答复：这轮文档只是留痕，交付的是 APK 里能点的功能。

## 2026-12-14 · ADR-0025 返回键/清单回传/授权入口/图形化

- 按用户纠正：列表要拉到沙盒由系统决定管控、不是让宿主勾选；返回键不能一按退出；抓包名也要抓图标；Shizuku 授权入口要真接通；界面主次靠图形不是解释文字。第十二轮查官方 BackHandler、ShizukuProvider/监听与 getApplicationIcon 资料后一次改完。
- `BackHandler` 导航栈（二级页→目的地→今日→双击退出）；`InstalledApps` 采集真实图标与元信息、`InventoryPayload`/`InventoryWorker` 自动回传 `inventory/{device}.json`；中转仓 `analyze_inventory.py` 沙盒分类生成规则并 `--apply` 重签；本机名单改为系统下发镜像，应用页删 Checkbox、改图标列表 + 色点状态。
- Shizuku：补 `api/provider:13.1.5`、manifest `ShizukuProvider`、真 API 与三个 sticky 监听，入口按状态拉起管理端或请求授权。
- 文案压缩；local_check/docs-check 加架构防回退。单批推送，只等一次 CI。
- 边界：`inventory/` 尚无真机数据，未下发任何真实规则，不编造包名。

## 2026-12-14 · ADR-0026 逐屏审查 + 一次改完 + 未完成账本

- 按「一个页面一个页面画出来看」：用代码按真实 Compose 布局参数渲染 8 屏自查图（`/data/workspace/uicheck/*.png`，本地自查不入库不交付），逐张看并记录到 `docs/UI逐屏审查与缺口账本.md`。
- 抓到 P0 两项：绑定页普通 Column 无滚动/底栏，3 个控件掉屏外点不到；SnackbarHost 挂全局盖住底部导航。P1：Unicode 图标、5 按钮挤一行、三块 PrimaryContainer 大色块、英文 eyebrow、32dp 触控目标、旧墨绿遮罩、过期文案。
- **一次改完 12 项**：绑定页可滚动+固定底栏+次要卡折叠；Snackbar 归 Scaffold；`material-icons-extended` 真 filled/outlined 图标 + indicator；按钮两行等权网格 44dp；hero 退 surfaceContainer + 4dp 细 primary 条；中文短标签与真折叠/箭头图标；权限行 44dp；遮罩蓝调；动态页文案纠正。
- 建立长期 BACKLOG（B1–B12：真机清单/Shizuku 真机验/Dhizuku 真调/首单审核/每日任务池/解封签发/ntfy 联调/死代码/大屏适配/动态配色/图标缓存/HTML 面板复核），写进账本并加进 AGENTS 开工必读。
- local_check 与 docs-check 加 ADR-0026 防回退；DECISIONS/STATE/MEMORY/AGENTS/功能总账/ui-design/implementation-notes 同步。
- 边界：自查图是近似渲染不是真机截图；不宣称「软件能用了」，只宣称「8 屏看过、12 项改完、欠账全部记账」。

## 2026-12-14 · ADR-0027 假按钮排雷 + 状态驱动重构 + 审美规范落地

- 按「叫研究员提供审美」「假按钮那么多还要提醒」「问题后面还有问题，审代码」：委托研究 2026 M3 Expressive 视觉规范与 16 条假按钮审计（`ui_research.md`），然后逐文件审代码做**第二轮深挖**，14 类新问题全部记进 `docs/UI逐屏审查与缺口账本.md`。
- 状态层：`RefreshBus`(StateFlow) + `rememberAppRefresh()`；6 页删每秒轮询；`SyncStore.snapshot()` 内存缓存；`markInventory` 落真实结果；SyncWorker/InventoryWorker/SubmissionWorker/LogUploadWorker 与 Shizuku 回调全链路 bump（含封印拒绝与失败分支）。
- 假按钮清零：`InfoBadge` 替代 3 处 `AssistChip(onClick={})`；删 FeedScreen 假详情；`busy`/`syncing` 变真 loading 驱动按钮文案与禁用；清单状态点读 `inventoryCode()`；设置页「日志令牌」直达展开态；诊断区 `currentBackend()` 读真实权限。
- 视觉规范：官方圆角刻度（4/8/12/16/28/32/Full）+ 10 个新色角色；`darkColorScheme` 补齐 surfaceContainer*/outline/tertiary；全库按钮 48dp；`PermissionTile` 改中性方块 + 色点 + 状态字；面板换 M3 空态骨架、标题去「HTML」、WebView 仅 HTML 变化时 load；中文短标签/真 Material 图标全覆盖；`jsonString` 补控制字符转义；`Activation`/`Enforcer` 过期文案纠正。
- 清理：提取 `StateCard.kt` 后删除 `SystemScreen.kt`/`AppPickerScreen.kt`（B8 完成，顺带清掉 4 个假 Chip 与轮询）。
- 自检：`tools/local_check.py` 内建 16 条反模式审计（去注释匹配 + token/官方白名单）与架构防回退；8 屏自查图重画，屏外控件全 0，眯眼测试每屏唯一 primary。
- 边界：无本地 Android SDK，编译靠一次 CI（CI 只打包与跑单测，不用来试错）；真机走查 B13–B17 未做。

## 2026-12-14 · ADR-0028 系统闭环跑通（非界面层深挖）

- 按「这系统能跑通吗」逐文件审代码并在沙盒把整条业务链跑一遍，**不用编译通过当跑通证据**。发现 6 个真实断点，最致命的是 `GuardService` 调 `Enforcer.decide` 导致系统下发的 `hand.rules` 放行窗口在真机一条都不生效。
- 执行端统一 `HandPolicy.decide`（名单空绝不拦 → 规则窗口 → 验签窗口 → 受管默认拦 → default=block 全拦）；`Enforcer` 降为离线回落纯函数；`GuardService` 用 `managedOf` + 本机镜像 + 按窗口过滤的解锁集合；`HandPolicyTest` 补 5 条边界。
- `SyncWorker` 名单镜像含 `hand.rules[].packages`；`UnlockGate.evaluate` 只读，落库由 SyncWorker 单点做。
- 中转仓 `sign_state.py` 按 Kotlin 数据类默认值逐字段对齐（原 45 组变异仅 17 组通过 → 45/45）；新增 `consistency_check.py`（含必需字段拒绝）、`review_submissions.py`（SOP 工具化：审核→签发解封→归档→重签）、`loop_check.py`（十环 30 项，真实工具在沙盒副本实跑）。
- 验证：闭环 30/30 PASS；反向注入 3/3 全被抓到（执行端退回 Enforcer / 签发默认值回归 / 审核永远驳回），源码还原后仍全绿；线上 V5 seal 与面板 sha256 回归通过；权威 `state.json` 未被模拟器改动。
- `tools/local_check.py` 加 ADR-0028 执行端防回退 + 自动跑闭环模拟；docs-check 加同名防回退；ADR 数 28。
- 边界：沙盒模拟不是真机；`inventory/` 仍无真机清单，未下发真实规则/裁决；B18 真机端到端与 B19 无障碍事件可靠性新增欠账。

## 2026-12-14 · ADR-0029 奖励密钥体系（对话发奖 → 离线兑换）

- 新增 `verify/RewardKey.kt`（载荷 v1 + Ed25519 离线验签：版本/flags/签发与兑换截止/nonce/包名哈希+时长/设备绑定/防重放）、`ui/RedeemKeyScreen.kt`（粘贴兑换、内联结果、当前放行列表与剩余时长）、`AppShell`/`TodayScreen` 入口、`SyncStore.applyReward/redeemedNonces`，以及中转仓 `tools/issue_reward_key.py` 与 `docs/奖励密钥规格.md`。
- 分工明确：任务发布与验收在对话窗口；软件只管「哪个软件能用多久」。密钥自带应用清单与时长，一把一次，过期作废，改本机时间不认，同包重复兑换不叠加。闭环模拟第 11 环 14 项全通。

## 2026-12-14 · ADR-0030 开源借鉴、非 VPN 到期强杀

- 按「不要手搓，去 GitHub 找先进项目」：用 GitHub API 列目录 + raw 实际拉下 KlayPeter/Halt（MIT）与 zspro/stopscrolling（MIT）的一手源码（`oss_research.md` + `oss/`），逐文件对照后重写事件体。之前只在注释里写「借鉴」，实际没有 ticker/到期结算，且 `forceStop()` 在 `IPackageManager` 上找 `forceStopPackage`（该接口无此方法）是假强停。
- **非 VPN 硬约束**：全仓禁 `VpnService`/`BIND_VPN_SERVICE`，manifest 与设置页写明不影响宿主常驻网络工具；检测走无障碍+UsageStats，软拦走 HOME+常驻遮罩，硬拦走 Shizuku shell 级 API。
- 新增 `engine/WindowClock.kt`（单调钟编译/改表校验）、`WindowStore.kt`（窗口落盘）、`WindowAlarm.kt`（精确闹钟）、`ExpireReceiver.kt`（到点结算）、`EngineActions.kt`（执行序编排）；`GuardService` 借 stopscrolling 的 current/三重短路/HOME→BACK 回落 + Halt 的 1s ticker/息屏解锁复核；`OverlayController.showBlocking` 常驻遮罩。
- `ShizukuExecutor` 新增 `hardBlock`（强停→隐藏→挂起三层）与 `grantWindow`（先解冻再允许启动），修掉假强停：`am force-stop` shell 进程 + `IActivityManager` 反射回落。
- 中转仓 `tools/manage_packages.py`：包名只从 `inventory/` 清单来（清单外包名直接拒绝），`--allow/--minutes/--status/--expire/--revoke/--apply` 管放行窗口，产出 7 字段契约（duration_ms/expire_at_wall/wall+monotonic 基准/risk_level），改 `state.json` 后重签 seal。`AccessRule` 补对应字段，canonical 不变（45/45 一致性回归通过）。
- 两条窗口链路合一：`hand.rules` 下发窗口与「奖励密钥兑换」写入的 `unlockWindows()` 都由 `WindowClock.merge()` 合成到期点，用户停留不动也会到点强杀（旧逻辑只能等下一个窗口事件）。
- 验证：闭环 **80/80 PASS**（真实 `manage_packages.py --apply` 在沙盒副本实跑 + 源码级执行序/双触发/无 VPN 校验）；`WindowClockTest` 6 条 JVM 单测；反向注入 3/3 被抓到（恢复 VPN / 删 hardBlock / 放开手搓包名）。
- 边界：沙盒模拟非真机；`inventory/` 仍无真机清单；Dhizuku/DeviceOwner 硬锁与 APM 兜底记为 B21。

## 2026-12-14 · ADR-0031 自用模式：藏宝箱 + 拦截闸门 + 界面重做

- 产品口径：宿主单人自用、权限全给、不卸、不接广告 SDK、不做商店降级；商业闭环结论（`commercial_breakthrough.md`）归档为不适用。全仓仍禁 VpnService。
- 新增 `data/VaultStore.kt`（藏宝箱三态：可用/已用/过期；密钥全文 AndroidKeystore 加密；存卡验签但不消费 nonce）、`ui/VaultScreen.kt`（三 Tab + `drawWithContent` 券面缺口 + 面额/兑换截止 + 使用/移除/清理过期）、`engine/RewardRedeemer.kt`（兑换页/宝箱/闸门三处统一编排，闸门 `requirePkg` 杜绝拿抖音卡开红果）。
- `engine/OverlayController.kt` 重写为 `showRedeemGate`：点开受管应用就地选卡或粘贴密钥，不后台 startActivity、不调系统输入法（官方 BAL/IME 文档 + Halt PinGate 自绘思路），`setGateMessage` 就地反馈；`GuardService`/`EngineActions` 接闸门，兑换成功撤遮罩并排到期强杀。
- `ui/TodayScreen.kt` 重做自用仪表盘（执行端权限/后端档位/放行数量、当前放行剩余分钟、唯一主按钮「打开藏宝箱」、公告与日志折叠）；`AppShell` 底栏改「藏宝箱」+ 粘贴二级页；`SetupFlow` 加进阶 Shizuku 状态行；引导与系统文案改自用口径。
- 一手资料：Halt `PinGate.kt`/`OverlayController.kt`、stopscrolling `GatekeeperActivity.kt`、Android 官方 BAL/IME 可见性、Compose 图形修饰符与 M3 1.5 发布说明。
- 验证：闭环 **95/95 PASS**（新增第 11b 环 14 项）；反向注入 3/3 被抓（删越权校验 / stash 消费 nonce / 遮罩后台起 Activity）；`RewardKeyTest` 补 expiryOf/labelOf 3 条 JVM 单测；本地自检与 docs-check 防回退指向统一编排。
- 边界：真机遮罩可靠性、剪贴板在 Android 13+ 的系统提示、Shizuku 回调刷新记 B22；`inventory/` 仍无真机清单（B1）、真机端到端（B18）未做。闸门目前靠选卡/粘贴，无全字符自绘键盘；撤遮罩后不自动 `am start`。

### 同日 · CI 红灯复盘与修复（ADR-0031 收尾）

首推 commit `202518b` 触发 build-apk / docs-check 双红，失败日志直报 issue #21/#22 后精确定位 4 处：

1. `OverlayController.kt` 的 `cards.take(4).forEach` 块误用 `})` 收尾（多余圆括号）→ 改 `}`；
2. `RewardRedeemer.kt` 非 suspend 上下文调 `InstalledApps.launcherApps()` → 在 `InstalledApps` 增同步 `launcherPackagesNow()`（不解码图标），统一编排改用它，避免主线程 runBlocking；
3. `VaultScreen.kt` 误写 `TopAppBarDefaults.topBarColors` → `topAppBarColors`；
4. `docs-check.yml` 的 ADR-0030 断言仍 grep `RedeemKeyScreen` 里的 `onRewardApplied` → 改为「兑换页走 RewardRedeemer + RewardRedeemer 调 EngineActions.onRewardApplied」。

**防回退**：`tools/local_check.py` 新增「ADR-0031 编译坑」段（API 拼写、forEach 收尾、非协程 suspend 误用、同步包名查询必须存在），并在通用括号检查中补**圆括号配平**（先剥 Kotlin 字符字面量再剥字符串，避免 `'"'` 误报）。三处反向注入 3/3 被自检抓到，源码已还原。

- 收尾：commit `8ea9bd5` 推送后 CI run 49233308378 全绿，docs-check 全绿，发布 `v0.1.152`（APK 12.7 MB），订阅源 20 条带附件，issue #21/#22 关闭；README 与 GitHub 界面口径同步到 ADR-0031 自用模式。

## 2026-12-14 · ADR-0032 返回键真因、单实例栈与首页去冗余

- **真因**：manifest 未显式 `enableOnBackInvokedCallback`，系统忽略 OnBackInvokedCallback，Compose `BackHandler` 被旁路 → 导航栏返回键直接 finish；`FLAG_ACTIVITY_NEW_TASK` + standard launchMode 从服务拉面板每次新建实例 → 一层压一层；`MainActivity` 用 if/else 切引导分支导致组合树重建。
- 新增纯 Kotlin `ui/NavRouter.kt`（NavState + back 优先级）与 `NavRouterTest`（6 个 JVM 单测模拟完整使用序列）；`MainActivity` 用 `onBackPressedDispatcher.addCallback` 统一驱动，Compose 不再注册 BackHandler；manifest 加 opt-in 与 `singleTask`，遮罩 intent 补 CLEAR_TOP|SINGLE_TOP。
- `SetupFlow` 改受控组件，引导作为 `Detail.SETUP` 二级页渲染在同一棵树；重看引导返回后主壳状态不丢。
- 首页 `TodayScreen` 从 7 个视觉块砍到「1 行状态 + 1 块 hero + 1 主按钮 + 1 个更多文本按钮」，无折叠无 badge 堆叠；公告/裁决/日志/诊断迁入 `ui/MoreScreen.kt`。
- 新增 `tools/ui_walkthrough.py`：读真实源码 + 12 步交互轨迹 + 首页信息预算断言；`tools/local_check.py`、`relay/tools/loop_check.py`、docs-check 的旧断言同步改指向新架构。
- 验证：本地自检、交互走查、闭环模拟全绿；CI 跑 JVM 单测并出包。
- 边界：不同 ROM 三键/手势返回、singleTask 与 NEW_TASK 组合的真实任务栈、200% 字体 hero 不裁切，仍待真机（B13/B20/B22）。

### ADR-0032 首推 CI 红灯复盘

commit `3bae856` 双红。日志直报 issue #23/#24 后定位两处：

1. `AppShell.kt` 仍留 `private enum class Dest`，与纯 Kotlin `NavRouter.kt` 的 public `Dest` **同包重名** → 一串 `private-in-file` / Redeclaration 编译错误。删掉私有枚举，图标与文案改成 `Dest.label()` / `Dest.icon()` 扩展函数（保持 NavRouter 不依赖 Compose）。
2. docs-check 的 ADR-0025 旧断言仍 grep `AppShell` 里的 `BackHandler(enabled = true)` → 改为 grep `MainActivity` 的 `NavRouter.back`。

防回退：`tools/local_check.py` 新增跨文件同名 enum 扫描，这类错误在推送前红灯。

## 2026-12-14 · ADR-0033 六张真机截图一次改完

**先定结构判断**：宿主主动打开频次应趋近于零，唯一高频界面是「被拦那一秒」的遮罩；五平级 tab 把诊断面与动作面混在一层才是「主次不分」的根。分成拦截态 / 终端态，并把没做完的三条明确记成 B23–B25，不假装完成。

- **证据选择器**：`GetMultipleContents` 多选 + `EvidenceStore.copyFrom(index)` 不覆盖 + `SubmissionOutbox.shots` + `SubmissionPayload.evidence_files` 多项 + `SubmissionWorker` 逐张独立 PUT；UI 缩略图 / 右上角 × / 点开 Dialog 放大 / 固定底栏 / 真 loading。抽象为通用组件，供遮罩内交作业复用。
- **日志无声化**：`PeriodicWorkRequestBuilder(30min)` + KEEP 定时、`enqueue(manual=true)` REPLACE 手动、`markLogUploadAt()` 上次成功；设置页独立分组只暴露开关/立即上传/令牌/上次时间，不展示日志内容。删掉旧的单行「上传日志」。
- **权限引导态**：4 项 L0 收进 1 张卡 4 行 `PermRow`；修真缺陷——悬浮窗 intent 补 `package:` URI、通知设置补 `EXTRA_APP_PACKAGE` + uid。进阶与 ROM 白名单同样紧凑化。
- **面板直达**：底栏第 4 项改「面板」，`FeedScreen` 重写为一块 hero + 唯一「打开系统面板」；公告与系统之手压成一行文字；设置页与「更多」页均可直达。
- **首页/兑换页/系统栏**：首页状态并进 hero eyebrow；兑换页输入框压到 2–4 行、按钮固定底栏、粘贴即时反馈、禁用态给原因；`themes.xml` 深色导航栏消掉浅灰割裂带。
- **验证**：走查扩到 18 步并覆盖本轮全部结构约束；`local_check` 加 14 个新增符号 import 防回退与结构硬断言，修 `remember key` 形参假阳性；`NavRouterTest` 连续返回测试改成正确语义；docs-check 的 `VAULT(` 旧断言改 `Dest.VAULT`。
- **上轮红灯复盘**：commit `90bd681` 双红真因是 docs-check 里 ADR-0031 的 `VAULT(` grep 与新枚举不符、以及 `连续按十次返回` 单测语义错误（真实用户退出后不会再按），均已修且加防回退。

## 2026-12-14 · ADR-0034 每一步都妙：把「怎么干活」写进工程系统

宿主明确：这是长期工作契约，不是某一轮的方法。

- 新增 `WORKSTYLE.md` 顶层宪章（8 条，跨会话开工强制重读、不进压缩管线）：结构判断先行 / 点子上网核验找更妙的 / 上下文卫生（只灌结论·依据·证据指针，原始日志与大段源码不回灌，可逆压缩，错误信息不过度压缩）/ 不拿真机当验收员 / 敢想不保守一轮改够 / 只信文件与退出码 / 每轮维护工程文件与 GitHub 界面 / 中途补上下文不闷头杠。
- 新增 `tools/workstyle_check.py`：把 1/2/3/5/6/7/8 条可判定部分换成退出码（宪章在位、AGENTS 引用、ADR 含结构判断与依据、5 份工程文件本轮维护、无原始日志入库、改动清单 ≥8 文件、欠账登记）。**宪章第 6 条自己先成立**，不只是一篇散文。
- `AGENTS.md` 开工必读引用宪章 + 补上下文条款 + 推送前必跑 workstyle_check。
- **红灯复盘（CI 49238024008）**：`FeedScreen.kt` 给 Column 写了不存在的 `horizontalArrangement`，`RedeemKeyScreen.kt` 用 `LocalContext` 缺 import，连带一串 @Composable 连锁报错。修法不是补两行：`tools/local_check.py` 新增通用 Compose 符号 import 守卫（含 `LocalContext.current`）与「Column/Row 参数区按括号配平」白名单检查；`MoreScreen.kt`、`PermissionStatus.kt` 的全限定 LocalContext 调用统一改短调用。反向注入两种破坏均被抓到，源码还原。
- 依据：本轮检索 2026 上下文工程与 AI-Native 工程治理一手资料（结论外置/源头裁剪/可逆压缩、四层外置、宪章+物理门禁、少写规则多设计系统、规格驱动三轮、完成声明只含独立证据的 Claim），逐条核对后压成 8 条，不写厚说明书。
- 欠账仍为 B23/B24/B25/B18/B20/B22，未假装完成。

### ADR-0034 第二次红灯复盘（CI 49238907221）

`NavRouterTest > 连续按十次返回` 仍红在 `assertEquals(1, exits)`。真因不是状态机，是**测试自身**：
`return@repeat` 只从本次 lambda 返回，循环继续；退出后 `lastBack=0`，再按两次又凑出第二个 Exit。
改成 `for ... break`（真实用户退出即离开），并在注释里写死原因，避免下次重踩。
顺手把 `AppShell.kt` / `PanelScreen.kt` 的 deprecated `Icons.Filled.Article` 换成 AutoMirrored 版本，
清掉每次构建刷屏的警告（警告也是上下文垃圾）。

### ADR-0034 第三次红灯复盘（CI 49239678223）

把 deprecated 警告里的「Use the AutoMirrored version at Icons.AutoMirrored.Filled.Article」当成
**API 一定存在**直接改，未核验当前 compose 版本；编译日志明确列出候选项只有
`Icons.Filled.Article` / `Icons.Outlined.Article`，`Icons.AutoMirrored` 组里没有 Article → 编译红。
按宪章第 2 条（点子须上网核验，不凭警告文本推断 API）回退到原图标，deprecated 警告无害、不阻断。
教训写进 MEMORY：编译器建议 ≠ 当前依赖里存在该符号。

## 2026-12-14 · ADR-0035 CI 升级为探测器、宪章正向化、平台能力全开

**结构判断**：绿灯只证明没踩过已知坑。CI 该主动制造错误，用「能抓到多少」度量质量；
存活变异体就是下一批该补的断言。散装断言 → 可配置契约；只在 Actions 里找错 → 平台持续找错。

- **质量探测器** `tools/quality_gate.py`：20 个真实缺陷变异体，逐个注入 → 跑四门禁 → 还原 →
  输出 `docs/质量探测报告.md` 与 `results.sarif`；分数只升不降；`OBLIGATIONS` 未完成义务旗标。
- **探测三轮如实记**：4/20（16 存活）→ 落 `tools/contracts.json` + 四门禁共用契约段 → 13/20 →
  升级「有效代码形态判定」（跳注释行、剥字符串字面量、按形态分 code/text）→ **20/20，存活 0**，
  契约守卫正常源码 0 违反、SARIF 0 告警。先挖出 16 个盲区再补掉，比直接宣布全绿可信。
- **平台能力**：`.github/dependabot.yml`、`code-scanning.yml`（upload-sarif）、
  `nightly-deep-scan.yml`、`ISSUE_TEMPLATE/quality-finding.yml`；`build-apk.yml` 加
  `actions/attest@v4` 产物来源证明与权限，并修 `Verify feed asset` 步骤 `$TAG` 未定义。
- **宪章正向化**：8 条改配方 / 结构模板 / 谓词条件句，字面化禁令压成 5 条短清单并配正向规则；
  新增「质量来自主动找错」「平台能力都用起来」「未完成义务旗标」条款。
- **B23 落地**：`OverlayController.showRedeemGate` 有主线任务时渲染「交这份作业的证据」；
  `GuardService` 从快照取任务；`MainActivity` 用 `EXTRA_SUBMIT` + onNewIntent 跨态拉起提交页。
  被拦那一刻合流「交券 / 交作业 / 看公告」，无任务时按钮数不增。
- `workstyle_check.py` 改为自动发现最新 ADR，并加探测报告满分、平台能力在位、契约配置在位判定；
  `local_check.py` / `ui_walkthrough.py` / `loop_check.py` / `workstyle_check.py` 共用契约段。
- 调研落 `docs/research/2026-质量工程前沿.md`（变异测试、正向指令、GitHub 平台能力、Android 静态分析分层）。
- 欠账新增 B26（B23 真机走查）、B27（Android Lint / Detekt 报告态）；B24/B25/B18/B20/B22 仍在。

### ADR-0035 收尾：平台能力开启与首轮抓错

- 通过 GitHub API 开启 **机密扫描 + 推送保护**（公共仓可用），配置 **CodeQL 默认代码扫描**
  （actions / java-kotlin / python），topics 换成质量工程相关 10 项；`actions/attest@v4`
  在 build-apk 中实际执行成功（产物来源证明与仓库/工作流/commit 绑定）。
- 平台**首轮自动抓到 10 项过期依赖**（PR #33–#42），全部登记 `docs/依赖升级台账.md`，
  按「低风险 Actions → 中风险 Kotlin 库 → 高影响 AGP/Compose BOM」分批复核；
  记 ⬜ B28，不盲目合大版本（此前 AutoMirrored 翻车即版本差异）。
- 最终验证：build-apk / docs-check / code-scanning 三工作流在 HEAD `ba2cf4e` 全绿，
  CodeQL Setup success，Release `v0.1.162`（APK + SHA256SUMS + release.atom 齐备），
  code-scanning alerts 0、secret-scanning alerts 0、attest 步骤 success。
- 历史 issue #23 关闭。

## 2026-12-14 · ADR-0036 状态不是页面与依赖分批复核

**结构判断**：目的地从「信息分类」改成「宿主在什么状态下会打开它」；状态从整屏页面降级成
三个目的地共享的一行。对齐 Android 官方 2026-12 版面与导航模式（导航列 3–5 个同层级、
同等重要的顶层目的地，不该用于单一任务；FAB 一次一个动作）。

- **B24**：`NavRouter` Dest 收成 FEED/VAULT/SETTINGS，默认 FEED，`DEFAULT_DEST` 单一真相，新增 `Detail.APPS`；
  `AppShell` 把 `SystemStatusBar` 挂 Scaffold 顶栏（3 目的地共享、0 卡 0 按钮），应用清单降二级页；
  `TodayScreen.kt` 整屏 hero 重写为状态行；`SettingsScreen` 加「受管应用」「公告与日志」入口。
- **B25**：`PermissionGuideScreen` 拿全 4/4 后权限块收成一行「执行端已就绪」；未拿全仍是紧凑 4 行。
- **B28 第一批**：合入 #33/#34/#36/#37（setup-java 6、upload-artifact 7、checkout 7、gradle/actions 5）；
  #40 与 #36 同文件 squash 冲突，按 staleness policy 关闭并把 setup-python 5→7 随本轮一批落地。
  台账 `docs/依赖升级台账.md` 记录逐项结果与 commit。
- **平台分组**：`.github/dependabot.yml` 加 semver 分组（github-actions-major / gradle-major /
  gradle-minor-patch）+ cooldown 7 天；major 仍人工分批。核验要点：Actions 标签是 major-only，
  忽略 semver-major 会连带禁掉全部 Actions 更新，所以分组而不禁用。
- **探测器自校准**：M21–M29 九个新变异体扩面到 29；`contract_guard.code_view` 增行内注释剥离、
  同文件 text/code 双契约；`quality_gate` 增加 STALE 独立口径与「过期变异体红灯」，
  避免把「自己过期」误报成「门禁瞎了」。三轮：26/29 → 28/29 → **29/29，存活 0、过期 0**。
- **旧规则随结构升级**：`local_check` 的「Home 图标」守卫改 B24 形态守卫；`loop_check` 的
  「首页一块 hero」拆成「全局状态条零卡」与「默认面板唯一 hero」两个独立 Claim。
  `NavRouterTest` 与 `ui_walkthrough` 同源镜像同步，`docs-check` 满分判定改动态（分母随探测面扩大）。
- 调研落 `docs/research/2026-导航与平台分组.md`。
- 欠账新增 B29（分组策略下一轮生效性）、B30（Actions 锁定完整 SHA）。
