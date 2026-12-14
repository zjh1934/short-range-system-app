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

## 用户口径（本轮新增，已确认）

- 核心代码要「拿来主义」：多去 GitHub 看**新的**项目（太老的少看），把别人好的代码微调适配，不喜欢手搓；理由：训练语料对现实互联网有延迟，逻辑可以盘，资料要现查。
- APP 包名必须**一开始跑 CI 就固定**，且升级不能每次卸载重装（=固定 applicationId + 固定签名证书 + versionCode 递增）。
- 不是一次调研完：中间遇到拿不准/可能有更好方案，随时上网补最新资料与代码；上下文不够就读工程文件/上网补，不要硬猜着干。
- 工程文件每轮都要维护。

## 技术结论（本轮新增）

- 固定签名是「能升级的产品」的前提：不同签名覆盖安装会 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`；GitHub runner 各自的 debug key 每次不同，**debug 包绝不能分发**；4 个 Secrets + `apksigner verify --print-certs` 比对指纹是 2026 成熟做法。[citation:12][citation:17]
- versionCode 用 `git rev-list --count HEAD`（fetch-depth: 0）或 `github.run_number` 注入，不在源码里手改。[citation:3][citation:19]
- Android 11+ 包可见性：默认过滤已装应用；`QUERY_ALL_PACKAGES` 的官方允许用例含无障碍应用、设备管理应用；Play 政策会审，但本项目侧载分发。稳妥写法 `<queries>` + launcher intent + `queryIntentActivities`。[citation:1][citation:2][citation:13]
- 全屏 intent：targetSdk 29+ 需 `USE_FULL_SCREEN_INTENT` 权限 + `setFullScreenIntent`。[citation:6]
- 拿来主义素材（本轮实际下载精读）：stopscrolling 的 `AppInfoHelper`/`GuardAccessibilityService`/`RomCompat`；Halt 的 `Enforcer`/`OverlayController`/`ClockGuard`/`EnforcerTest`；camPush 的 `android.yml`；BerryFCM 的 `build-apk.yml` 与 SIGNING.md；Ascend 的 `SystemComponents`/`AppGuard`/`Model`（仅读思路）。
- Kotlin 坑：尾随 lambda 会落到**最后一个参数**（若最后是 `durationMs: Long` 就报 Function0→Long 类型不匹配），要用具名参数；Python 生成 Kotlin 源码时字符串里的 `\n` 会变成真实换行，必须写转义。
- 单测暴露的真问题：无缓存快照时若按「未受管放行」会 fail-open；改为拦非白名单应用并标 `OFFLINE`。

## 用户口径（本轮新增，已确认）

- **不要把工程文件/压缩包丢给用户看**：手机端看压缩包不方便，也没耐心看文件；成果落 GitHub 仓库即可，回复只讲结论与进度。
- 「GitHub 的界面推代码以后也要同步维护」：README、仓库描述、topics 等 GitHub 呈现随代码同步更新。
- 做 UI 时到 GitHub 找个 skill 用上（技能市场没对口的就直接读 GitHub 上 Agent Skills 仓库的 SKILL.md）。
- 之前的建议该用就用，但要有自己的判断；拿不准随时补资料；不要省 token，量大管饱，把活干漂亮。

## 技术结论（本轮新增）

- GitHub 上 2026 活跃的设计类 skill：`dinoy-raj/material-3-expressive-skill`（MIT, v0.2.0, 2026-11-16, 15★）最对口 Android Compose；`mazWaz/android-skill`、`csyxcsyx/frontend-design-skills`（MIT）、`JaimeJunr/claude-code-frontend-skills` 备选。
- M3E 用于现有 M3 app 的正确模式是 map onto their theme；material3 < 1.4 时用 MaterialTheme + token 化形状/间距/强调字/状态，不必升级依赖。
- ntfy 官方支持 `io.heckel.ntfy.MESSAGE_RECEIVED` 广播 + topic/base_url 等 extras，可接自动化；不必引入 UnifiedPush 客户端库。自建 ntfy 可 `auth-default-access: deny-all` + `up*` write-only ACL；topic 不易猜。
- 2026 可靠保活 = FGS(带通知) + WorkManager(干正事) + AlarmManager 低频兜底 + 引导自启动/后台锁定；双进程互拉、1 像素 Activity、监听锁屏广播拉 Service、START_STICKY 已失效。渠道重要性影响 FGS 是否被纳入后台管控；不要 startForeground 后再 startService；PendingIntent 必须 FLAG_IMMUTABLE。
- `android.util.Base64` 在 JVM 单测是 stub（返回 null/抛异常），minSdk 26 起可用 `java.util.Base64`；`RelayClient` 解 contents API 的 base64 用 `getMimeDecoder()`（自带换行）。
- Tink `tink-android:1.15.0` 的 `com.google.crypto.tink.subtle.Ed25519Verify` 在 CI 与 JVM 单测 classpath 都可用（本轮验证）。
- Git Data API（create tree with `base_tree` + commit + update ref）**一次 commit 批量推 N 个文件**，避免逐文件 PUT 触发一串 CI 与 concurrency cancel，是本项目后续推送的标准做法。
- Shizuku 授权按 UID + 应用签名绑定 ⇒ ADR-0007 的固定签名是 L1/L2 后端的前提，换签名要重新授权。
- Ed25519 验签顺序：公钥指纹多点校验 → canonical 串 → 验签 → 设备绑定（可空） → nonce → 撤销 → 有效期；`canonical` 含 deviceHash 字段，签发工具与 APP 必须逐字一致。

## 用户口径（方向纠偏，最高优先级）

- **这是小说/短剧里的「系统金手指」**：我（AI）扮演**系统**角色，用户是**宿主**，安卓 APP 是**系统面板**；核心是「系统发布任务 → 宿主执行提交证据 → 系统审核 → 奖励/惩罚 → 新任务」的循环与角色扮演感，不是普通自律工具/效率工具。大方向不许跑偏。
- 用户会直接指出跑偏并要我继续完善软件；纠偏后以"角色体验是否更完整"为验收标准之一，而非只报 CI/文件数。

## 技术结论（纠偏轮新增）

- 系统流结构（百度百科/起点）：系统发布任务、奖励/惩罚循环驱动成长；经验值/等级/积分把「变强」量化；面板数据化是一切功能前提；播报以「叮!」起头；系统立场可中性执行型。
- 2026 可参照产品形态：Life RPG（quest 四档难度 Easy/Medium/Hard/Legendary + XP/等级/streak/称号，GPL-3.0 只读思路）、System-SL（"Arise, Player"、Persona Builder、与系统对话、任务感知，GPL-3.0 只读）、LifeOS（8-bit Console 终端风主题）、Habit-Maker/Frequent Habits（奖励式打卡、streak/积分/成就）。
- 协议 v2 兼容策略：v1 全部必填字段保留，新字段（system/type/difficulty/narrative/tts_line/penalty/xp/reward 文案）均可选，APP `ignoreUnknownKeys` ⇒ 旧快照仍可解析，不破坏锁机/验签链路。
- Kotlin 坑：`"$DING中文"` 中中文字符会被并入标识符（Unresolved reference 'DING中文'），必须写 `"${DING}中文"`；已写进单测与 code-provenance 备忘。
- 系统播报去重：任务 id 集合 + 裁决 version 水位，避免每次 200 都念「叮」；`tts[]` 保留作 v1 兼容回退。

## 手与面板口径（2026-12-14，最高优先级方向修订）

- 用户明确：**APP 是系统的「手」**（我控制什么时候什么软件可用）+ **系统的「面板」**（加载我发布过的 HTML，前端交互做成 HTML 想怎么改就怎么改，改前端不发版）。详细日志上传中转仓。TTS 不做也行（代码保留、不作主通道）。
- 协议 v3 三件套：`hand`（default + 带时间窗 rules）、`panel`（path/version/sha256）、`seal`（整份快照 Ed25519 封印，规范化 `len-prefixed-v3`）。
- 安全因果链：GitHub 细粒度 PAT 的 `Contents: write` **不能按目录限权** ⇒ 日志上传用的只写令牌理论上能改 state.json ⇒ 必须给权威快照加签、给 HTML 加 sha256 校验，否则"能写仓"就等于"能给自己解封"。

## 技术结论（手与面板轮新增）

- WebView 只加载可信内容：关 `allowFileAccess`/`allowFileAccessFromFileURLs`/`allowUniversalAccessFromFileURLs`、`MIXED_CONTENT_NEVER_ALLOW`、`loadDataWithBaseURL` 指定源、`shouldOverrideUrlLoading` 拦外跳、JS 桥最小化。
- contents API 更新文件必须带 blob `sha`，409/422 重取一次 sha 重试；认证 5000 次/小时，15 分钟批量日志上传约 8 次/小时。
- JSON 签名必须先规范化（JCS/RFC8785 思路）；本仓用长度前缀叶子串避免两端 JSON 序列化差异，签名元数据本身不进被签内容但标识要校验防降级。

## 踩坑备忘（手与面板轮）

- Kotlin 报 `Syntax error: Missing '}'` 且位置在文件末尾 ⇒ 优先**逐行打印远端实际文件**，检查是不是生成脚本漏了闭合大括号；不要只盯着最后编辑的那一行的模板语法。本次 `TokenVault.kt` 从首次创建就缺 object 结尾 `}`，连续 7 次红灯。
- 单测里时间窗必须用与生产同口径的绝对 epoch 毫秒（`SignatureVerifier.untilMillis(ISO)`），别用 `h*3600_000L` 这种 1970 相对值。
- 跨语言签名规范化必须用**覆盖全字段的合成向量**在 CI 单测里对齐；只验默认空结构会漏掉字段顺序偏差，真机上会静默验签失败。
- `upload-artifact@v4` 偶发瞬时失败可 rerun 解决，不代表单测/打包失败；看 step 结论再判断。

## 人机交互口径（2026-12-14，ADR-0020）

- 用户判定旧界面「不是人用的 / 无从下手」：首启把 401、OFFLINE、ETag、后端守护失效全甩给宿主。**首屏必须是引导，不是状态仪表盘**。
- 2026 口径：onboarding 2–3 步上限、<2min 激活；权限用 primer（先解释为什么，再单按钮进系统设置）；进度条 + Step X of N；可跳过可恢复、跳过后不反复弹；空/错态按类型给原因 + 通俗语言 + 明确 CTA；Loading 与 Empty 分开。
- 实现：首启 `SetupFlow`，`setup_done/setup_step/setup_skipped` 本地持久化，ON_RESUME 回填权限；主面板工程细节默认折叠；错态 CTA 走 `SystemCopy.syncAction(code)`；按钮两列等权、短标签 + maxLines=1。
- 踩坑：改动 `SystemCopy` 文案后旧单测断言会跟着红，改文案必须同步改断言；`PanelScreen` 这类 Compose 文件新用 `dp` 要显式 import。

- 发布通道踩坑：CI 里 `continue-on-error` + 无 `set -e` 的 run 块会把脚本 NameError 吞成 success，表现为「Release 出了、feed asset 一直没挂」；必须 `set -o pipefail` + 失败日志直报 issue 才能看到 traceback。本轮真因是 `update_release_feed.py` 双写副本用了未定义变量 `new`（应为 `text`）。

## 界面硬约束（2026-12-14，ADR-0021）

- **动手前先画预览**：`docs/ui-preview/` 出 HTML 手机框稿，chromium 截图自查协调/美观/一屏可达，再改 Compose。
- **引导/设置页**：内容区必须 `verticalScroll(rememberScrollState())`，主操作必须固定 `bottomBar`；缺一不可，docs-check 已加静态防回退。
- **尺寸**：紧凑行 62dp、圆角 `ShapeMd`、`CompactHero` 取代 Space6+headlineSmall 大卡；说明单行 `maxLines=1`；4 项权限 + 底栏要在 360×780 一屏全可见。
- 用户判定「一次次卡住、根本用不了」，根因是布局不可达不是功能缺失：功能写出来但点不到，等于没有。

## 边界与推进口径（2026-12-14，ADR-0022）

- **APP 本体 = 原生 Kotlin/Compose + APK**；**系统发布的内容 = 一份 HTML**（中转仓 panel，sha256 + seal 保护，改前端不发版）；`docs/ui-preview/` 只是设计预览稿，不进 APK、不参与编译。别把这三者混成「把软件当网页写」。
- 分工落到桥上：HTML 的提交按钮调 `SystemBridge.submit()` 拉起原生 Compose 页，Kotlin Worker 负责上传。内容用 HTML，功能用原生。
- **功能推进看 `docs/功能总账与路线图.md`，不等用户逐项踢**；只有装包、给权限、填令牌、交证据、给名单这类物理操作才算宿主侧阻塞。
- 通道 B 已落地：`SubmissionPayload`/`SubmissionOutbox`/`SubmissionWorker`/`SubmissionScreen`；审核结论必带理由、幂等、写 `reviews[]` + `decisions/` 归档 + 重签 seal。未收到真实提交前不许伪造裁决。

## 界面与能力口径（2026-12-14，ADR-0023）

- **好用软件的界面**：3–5 个平级目的地用底部导航（标签常显、激活 indicator、位置固定），一级页面只放当前该做的一件事 + 一个主按钮，次要/工程信息默认折叠，颜色用角色且 primary 只给一两个该点的东西，触控目标 ≥48dp、状态不靠颜色单独表达。不能一个 LazyColumn 塞全部功能让人一屏屏翻。
- **应用列表的用途**：宿主在「应用」页勾选要锁哪些 → 本机名单 → 激活闸门与 Enforcer 判断。Shizuku 授权后还要真调 `setApplicationHiddenAsUser` 隐藏/恢复，不许只探活。
- **名字/视觉**：应用名「界限」，蓝调 M3 角色，墨绿退役；自适应图标 108dp/66dp 安全区 + monochrome。
- **资料不是集中看一波**：改界面前按官方规范逐条映射到组件并写进 research；先出预览稿截图自查再动 Compose；CI 静态防回退。
- 用户判定「是在写文档还是在做软件」：每轮必须有可安装的 APK 与真机可见变化，文档只是留痕。

## 干活方式（2026-12-14，ADR-0024）

- 「用代码画图看」= 动手前本地渲染截图自查，**不是再做一份 HTML 交付**：预览稿不入库、不 present、不写进成果清单、不进 CI 检查。
- **本地自检 → 单批推送 → 一次 CI**：`tools/local_check.py`（括号/易漏 import/token/XML/类型坑）本地与 docs-check 同一套；所有改动攒一批再推，杜绝「改一点→推→等→红→修→推→等」。
- 一轮的份量按**功能条目**算，不按文档字数算；交付物是可安装的 APK 与真机可见变化。

## 归属与图形化（2026-12-14，ADR-0025）

- **应用清单是给系统侧分析的**：APP 自动采集并回传 `inventory/{device}.json`（含图标），我在沙盒跑 `analyze_inventory.py` 分类、生成 `hand.rules`/`lock_policy` 并下发；宿主不勾选、不保存名单。
- 返回键走导航栈（BackHandler 无条件注册），今日页双击才退出。
- Shizuku 授权入口接不通的根因是缺 `ShizukuProvider` 与官方依赖，不是按钮没画；按官方 sticky 监听与状态化入口接齐。
- 界面主次靠图形（真实图标、色点、短标签）与底层代码，不靠解释性长句。

## 逐屏审查与欠账（2026-12-14，ADR-0026）

- 「一个页面一个页面画出来看」= 用代码按真实布局参数渲染每屏自查图（不入库/不交付/不当成果），逐张看、统计屏外控件、记录问题，**攒齐一次改完**。
- `docs/UI逐屏审查与缺口账本.md` 是长期账本：逐屏审查表 + 本轮修复清单 + BACKLOG（B1–B12）。没有这一节不算交差。
- 典型复发坑：普通 Column 无 `verticalScroll`/`bottomBar`、Unicode 当图标、大色块铺屏、按钮挤一行、Snackbar 盖底栏 —— 已全部进 `tools/local_check.py` 与 docs-check 防回退。

## 假按钮与状态驱动（2026-12-14，ADR-0027）

- **状态必须由真实事件驱动**：`RefreshBus` + `rememberAppRefresh()`，禁止每页 `delay(1000); poll++` 伪实时；Worker 成功/失败/拒绝与 Shizuku 回调都要 bump。
- **假按钮审计 16 条**已内建 `tools/local_check.py`：空 onClick、toast 冒充结果、硬编码绿点、死 busy 字段、<48dp 热区、Unicode 当图标、英文 eyebrow、WebView 每次 update 重载、`select(false,false,true)` 等。每轮开工必跑。
- 研究员审美硬线：深色 surfaceContainer 分级、一屏 1 个 primary、圆角官方刻度、48dp 触控、filled=当前、空态骨架（弱图标+短文案+唯一主按钮）。
- B8 死代码已清；新增 B13–B17 欠账（真机走查/浅色/宽屏/MotionScheme/200% 字体）。

## 闭环跑通（2026-12-14，ADR-0028）

- **编译通过 ≠ 系统跑通**：`GuardService` 曾调 `Enforcer`（忽略 hand.rules），导致系统下发的放行窗口全不生效。执行端唯一判定点是 `HandPolicy.decide`；`Enforcer` 只是离线回落纯函数。
- 受管语义：名单空绝不拦 → 放行规则窗口 → 验签解封窗口 → 受管默认拦 → default=block 时非受管也拦。名单镜像必须含 `hand.rules[].packages`。
- 签发侧 `sign_state.py` 必须逐字段复刻 `StateModels.kt` 默认值，否则少写可选字段 → APP 422 静默拒绝整份快照。改这两处后必跑 `consistency_check.py`（45 组）。
- 审核走 `relay/tools/review_submissions.py`（--apply 才写盘）；闭环验证走 `relay/tools/loop_check.py`（30 项，沙盒副本，不碰权威 state.json）。可用反向注入验证工具没放水。
- 仍待真机：B18 端到端、B19 无障碍事件可靠性。

## 开源借鉴、非VPN、到期强杀（2026-12-14，ADR-0030）

- **全仓禁 VpnService**：宿主 VPN 常驻科学上网，Android 只允许一个。检测=无障碍+UsageStats；软拦=HOME+常驻遮罩；硬拦=Shizuku `am force-stop`/`setApplicationHidden`/`setPackagesSuspended`。
- 一手源码：`KlayPeter/Halt`（MIT）的 Enforcer/GuardService/Allowance/ClockGuard，`zspro/stopscrolling`（MIT）的 GuardAccessibilityService/TimeChangeReceiver/GuardWatchdogReceiver；细节见 `docs/adr/0030-*`。
- 包名唯一来源是中转仓 `inventory/<device>.json`；系统侧 `manage_packages.py` 管「哪些包/放行多久/到期回收」，窗口契约 7 字段，`--apply` 重签 seal。
- 到期 = 单调钟 `expireElapsed`（WindowClock）+ 1s ticker + AlarmManager 精确闹钟双触发；执行序：遮罩→HOME→hardBlock 三层→清窗口→重排闹钟。改表即结算；放行开启先解冻再启动。
- `hand.rules` 与兑换窗口都走 `WindowClock.merge()`；`ShizukuExecutor.hardBlock/grantWindow` 是唯一硬拦入口。
- 闭环 80/80；B20 真机 Shizuku/APM/遮罩隐藏、B21 Dhizuku/DO 硬锁待做。

## 自用模式与藏宝箱（2026-12-14，ADR-0031）

- **产品口径**：单人自用、宿主给高权限、不卸、不做商业/广告/商店降级；之前商业闭环结论不适用。仍禁 VpnService。
- 主交互：点开受管应用 → 全屏遮罩「输令牌」闸门 → 藏宝箱选卡或粘贴 → 离线验签 → 放行窗口 → 到点强杀。遮罩不后台 startActivity、不调输入法、FLAG_NOT_FOCUSABLE、setGateMessage 就地反馈。
- 藏宝箱：`VaultStore` 三态（可用/已用/过期），密钥密文 AndroidKeystore，存卡验签**不消费 nonce**；`VaultScreen` 三 Tab + drawWithContent 缺口券面。
- **唯一编排入口 `RewardRedeemer`**：`apply(ctx,text,requirePkg)` / `stash(ctx,text)`；三处 UI/闸门共用，闸门必须校验卡包含被拦包。
- 首页 `TodayScreen` 是仪表盘（权限/后端/放行 + 唯一主按钮 + 折叠），底栏 5 项含「藏宝箱」，粘贴页是二级路由。
- 闭环 95/95、反向注入 3/3；B20/B22 真机遮罩、剪贴板、Shizuku 回调待验。

### CI 红灯复盘（ADR-0031 收尾）

- 静态自检原先只查花括号、不查圆括号 → 补圆括号配平（先剥 Kotlin 字符字面量，避免 `'"'` 干扰字符串剥离）。
- `InstalledApps` 的采集函数是 suspend；非协程的闸门/统一编排必须用同步 `launcherPackagesNow()`，不要 `runBlocking` 堵主线程。
- Material3 的 API 是 `TopAppBarDefaults.topAppBarColors`，不是 `topBarColors`。
- `forEach { ... }` 块以 `}` 收尾；写 `})` 是多余圆括号，Kotlin 直接语法错误。
- 重构后要同步改 docs-check 里的旧断言（曾仍 grep 已移走的 `onRewardApplied`）。

## 返回键与界面密度（ADR-0032）

- **真因**：targetSdk 35 下须显式 `android:enableOnBackInvokedCallback="true"`，否则系统忽略 OnBackInvokedCallback、Compose BackHandler 被旁路，返回键直接退出。用 `onBackPressedDispatcher.addCallback`（官方兼容入口）统一驱动纯状态机 `NavRouter`，Compose 不注册 BackHandler。
- 从服务用 FLAG_ACTIVITY_NEW_TASK 拉面板必须配 `singleTask` + CLEAR_TOP|SINGLE_TOP，否则 standard 每次新建实例「一层压一层」。
- 引导不要切 Activity 级 if/else 分支（组合树重建），作为二级页放进同一棵树。
- 首页信息预算硬约束：≤1 卡、≤2 按钮、0 折叠；公告/日志/诊断进「更多」二级页。
- 「模拟使用」= JVM 单测（NavRouterTest）+ `tools/ui_walkthrough.py` 交互轨迹，不是截图或 HTML 预览稿。

## 结构判断与真机截图驱动（ADR-0033）

- **最重要的产品判断**：宿主主动打开本 App 的频次趋近于零；唯一高频界面是「被拦那一秒」的遮罩。五平级 tab 把诊断面和动作面混在同一导航层级，是「主次不分/冗余」的根。正确分层是拦截态（用券/交作业）与终端态（面板/日志/清单/权限）。
- 被拦那一刻是唯一有动机的时刻：**交券与交作业应合流到遮罩**（B23）；面板应成为终端态默认首页（B24）。
- 日志是系统的眼睛不是给人看的功能：只暴露定时开关 / 立即补传 / 上次成功时间，不展示内容。手动上传必须 REPLACE，定时用 KEEP，互不干扰。
- 权限页是引导态：4 项收进一张卡的紧凑行；悬浮窗 intent 必须带 `package:` URI，通知设置必须带 `EXTRA_APP_PACKAGE`（+uid），否则跳到系统总列表。
- 证据选择器是通用模式（多选/缩略图/×/放大预览），抽象干净才能被遮罩复用；别在验收页写死。
- 面板直达的最低标准：底栏名字叫「面板」+ 第一屏唯一主按钮 + 设置/更多都能进，别藏在动态里。
- 「模拟使用」要覆盖本轮新增功能，不能只跑导航序列；改完一批再补资料、一次推、一次 CI。

## 工作宪章（ADR-0034，跨会话强制重读）

- **每一步都妙**是长期工作契约，已落 `WORKSTYLE.md` + `tools/workstyle_check.py` 退出码门禁；`AGENTS.md` 开工必读。
- 上下文只灌：结论、依据、证据指针、未完成项、用户原话的否定条件与验收标准。不灌：原始日志全文、大段源码、中间 grep、重复进度。结论立刻外置；摘要=导航层，原始=证据层；**错误信息比成功信息更不该压缩**。
- 动代码前先问「宿主什么时候会看到它 / 有没有更妙的一层抽象」，第一轮冒出来的方案默认平庸；想到好点子要上网核验并找更妙的对照。
- CI 只打包与单测，不试错；本地自检 + 模拟使用走查后才推；改动攒一批、单批推送、一次 CI；十几分钟回来交一坨 = 违规。
- 「我做了」不算完成，文件与退出码才算；没做的登记 B 编号欠账。
- 两处红灯的通用修法：符号 import 守卫 + Column/Row 参数区按括号配平白名单（不是补两行）。

- **编译器警告里的「用 X 版本」不等于当前依赖里存在 X**：`Icons.AutoMirrored.Filled.Article` 在本项目 compose 版本不存在，候选项只有 `Filled.Article`/`Outlined.Article`。改 API 前先核依赖版本与候选项（宪章第 2 条）。

## 质量工程与正向表述（ADR-0035）

- **绿灯只证明没踩过已知坑**；变异分数才证明门禁能杀死注入缺陷。存活变异体 = 下一批该补的断言清单。CI 是探测器，报错越多越有价值。
- 散装 grep 会漏（首轮 16/20 存活）；「源码应长成的形态」集中进 `tools/contracts.json`，四门禁共用。子串匹配要把**注释行与字符串字面量**排除，否则把一行代码注释掉仍算「形态还在」。
- 正向指令遵循率显著高于否定指令；形状类用配方、漏元素用结构模板、条件行为用谓词条件句、字面化禁令压短清单。完成型义务靠「未完成义务旗标 + 事实」。
- GitHub 不止 CI：SARIF 上传代码扫描、Dependabot、产物来源证明、rulesets、定时深度扫描、issue 表单，都能持续找错。
- 变异测试贵 → 夜间全量 + 分数只升不降；Android Lint/Detekt 引入走「报告态 → 基线 → 才让 CI 失败」三阶段。
- 本轮探测三轮：4/20 → 13/20 → 20/20，先暴露盲区再补掉，比直接宣布全绿可信。

## 导航分层与探测器自校准（ADR-0036）

- **状态不是页面，是三个目的地共享的一行**。导航列按 Android 官方 2026-12 规范只放 3–5 个同层级、同等重要的顶层目的地；清单/公告/诊断降为次要层（二级页）。目的地命名按「宿主在什么状态下会打开它」。
- 旧形态断言会随结构演进变成误报：新证据推翻旧规则时，更新合同、回归测试与长期规范，而不是放宽阈值。
- 探测器也要自校准：变异点未命中是 **STALE（探测面缩水）**，不是「门禁盲区」；`--check` 对 stale 直接红。
- 子串匹配要剥**行内注释**（先剥字符串字面量再剥 `//`/`#`），否则「把一行注释掉」会被当成形态还在。同一文件允许 text 契约（中文文案）与 code 契约（有效代码形态）并存。
- 2026 Dependabot：按 semver level 分组 + cooldown + major 人工；**Actions 标签 major-only，忽略 semver-major 会禁掉全部 Actions 更新**。冲突/红的 PR 关掉让平台重建（staleness）。
- 官方 actions v6/v7 用 node24、setup-java v4 与 Node 20 已弃用；强化实践是锁定完整 SHA（B30 待权衡）。
- 本轮探测三轮：26/29 → 28/29 → 29/29，先暴露盲区再补掉。
