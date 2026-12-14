# STATE.md · 当前状态唯一真相

> 每轮收工必须更新本文件。对话里的进度不算数。

- 更新日期：2026-12-14
- 当前阶段：**ADR-0036 → B24 落地（底栏 3 个同层级目的地、面板默认首页、全局状态条、应用清单降二级页）、B25 权限 4/4 收起、B28 第一批 5 项 Actions 依赖合入/等价落地、Dependabot 分组 + cooldown、探测面扩到 29 个变异体（29/29，STALE 自校准）。契约 29 条、闭环 102/102、18 步走查、工作宪章门禁 23/23。（前序：ADR-0035 → CI 升级为探测器（20 个变异体、20/20 杀死）、宪章正向化、GitHub 平台能力全开（SARIF 上传 / Dependabot / attest 产物证明 / 夜间深度扫描 / issue 表单）；B23 遮罩内交券与交作业合流落地。契约守卫 23 条期望形态成立，闭环 102/102，18 步模拟走查，工作宪章门禁 23/23）**
- 平台能力：机密扫描 + 推送保护已开、CodeQL 默认扫描已配置、attest 产物证明生效；首轮抓到 10 项过期依赖（台账 + ⬜ B28 待分批复核）
- 最新出包：`v0.1.162`（固定签名，订阅源不变）；最新 HEAD 三工作流全绿
- 历史阶段（倒序，详见 CHANGELOG / DECISIONS）：
  - ADR-0035 CI 探测器、宪章正向化、平台能力全开
  - ADR-0034 工作宪章 + 退出码门禁；修三次 CI 红灯并复盘
  - ADR-0033 六张真机截图一次改完（多图证据 / 日志无声化 / 权限紧凑 / 面板直达 / 深色系统栏）
  - ADR-0032 返回键真因、单实例栈、首页 1 卡 2 按钮、模拟使用走查
  - ADR-0031 单人自用模式、藏宝箱 / 拦截闸门 / 统一编排
  - ADR-0030 一手开源借鉴、全仓非 VPN、包名单与到期强杀闭环
  - ADR-0028/29/30 沙盒闭环、反向注入、奖励密钥体系
- 唯一功能账本：`docs/功能总账与路线图.md`（开工必读，系统侧默认推进项不再等拍板）
- 中转仓：`panel/index.html` v3（5 区内容、同步蓝调）、`tools/publish_content.py`、`state.json` V5 / panel v3 sha256 `9ec8b144…`（seal 已重签并离线验签通过，改内容未出包）
- 参考：2026 onboarding 一手资料与优秀软件 UI 截图（第九轮调研），ADR 索引已到 0036
- 首启路由：`SetupFlow`（未完成设置时唯一入口），`SyncStore.setupDone/setupStep/setupSkipped` 持久化
- 方向：APP = 系统的手（执行放行规则）+ 系统的面板（加载我发布的 HTML）；改前端不发版
- 中转仓 `state.json` **v3 带 seal**，已发布 `panel/index.html` v1（sha256 校验通过）、`logs/` 规范与 `tools/sign_state.py`
- 凭据四把：只读 PAT（拉快照/HTML）、日志细粒度 PAT（只写 logs/）、CI 签名 Secrets、workspace 签发私钥
- 方向文件：`docs/系统设定.md`（我=系统、用户=宿主、APP=系统面板；核心循环发布→执行→提交→审核→奖惩→新任务）
- 私密仓 `state.json` v2 已发布第一条真实主线任务 `task-001 系统绑定确认`（截止 2026-12-15 23:59，证据 screenshot/text，50 XP + 称号初醒者），归档 `tasks/task-001.md`
- 最新发布：待本轮一次 CI 出包（上一版 `v0.1.133`）（CI run 49214570224 全绿，71 单测；ADR-0023 多界面/应用清单/Shizuku 实操已出包）（CI run 49206750406 全绿，67 单测；release.atom 已挂最新 Release；artifact `short-range-system-0.1.121-121`）
- ADR-0020 交互重做已出包：首启 `SetupFlow`、主面板去工程化、错态 CTA、控件溢出修复
- ADR-0021 纠偏：引导页内容区可滚动、主操作固定 bottomBar、权限行压缩到 62dp、预览稿 `docs/ui-preview/setup-step2.html` + docs-check 防回退检查（CI run 49163646258 attempt2 success，64 单测全过，artifact `short-range-system-0.1.103-103` 7,945,562 B）（CI run 49160777549 success，35 单测全过；订阅主推官方 `releases.atom`，CDN 备选有缓存滞后）
- 订阅地址（**自动下载主推，ADR-0019**）：`https://github.com/zjh1934/short-range-system-app/releases/latest/download/release.atom`（release asset，与 APK 同通道、带 enclosure、无缓存）
- 备选：`https://zjh1934.github.io/short-range-system-app/feeds/release.atom`（Pages 镜像，构建 built，沙盒出口 403）
- 只看更新说明：`https://github.com/zjh1934/short-range-system-app/releases.atom`（官方源实时但**不含附件**，开自动下载必失败）
- 已废弃：`cdn.jsdelivr.net/gh/...@main/feeds/release.atom`（purge 403、缓存卡在 v0.1.81）、`raw.githubusercontent.com`（国内不可达）
- 安装包直链：`https://github.com/zjh1934/short-range-system-app/releases/latest/download/short-range-system.apk`
- 仓库：公开 `zjh1934/short-range-system-app`（描述与 topics 已同步维护），私密 `zjh1934/short-range-system-relay`
- 固定身份：`applicationId = com.yuanbao.shortrange`；`versionCode = git rev-list --count HEAD`；固定证书 SHA-256 `E4:C5:B1:92:71:02:FE:E3:A0:9A:F6:57:1A:0D:9E:ED:C0:0F:E6:97:8E:B5:DB:D9:E7:8D:8C:24:C1:CE:F2:98`
- 解锁公钥指纹：`F2DB8F5ADFCBB4BD81BFD4A601F0234477FB3816639251276F54F12C3FDD8FC4`（公钥非机密，已进源码；私钥在 workspace 600，未入库未交付）
- CI 签名 Secrets 4 项已配置；ntfy 相关 3 个 Secrets 待用户侧配置
- 凭据状态：写入凭据为 classic PAT（宽 scope，待轮换）；APP 侧只读细粒度 PAT 待生成

## 已完成

### 阶段 0 / 1
两仓、工程文件体系、8 份设计、私有仓协议与 schema、固定身份与出包 CI、拿来主义核心代码（详见 CHANGELOG）。

### 阶段 2（本轮）
- `GuardianService`（specialUse FGS）+ `GuardHealthWorker`（15 分钟自检、一小时限一次提醒）+ `BootReceiver` 重建调度；WorkManager 后台不启动 FGS。
- `RomCompat`（MIT 微调，五类国产 ROM 组件名 + 逐级 fallback）、`PermissionChecker`、`Notifications`（渠道分级 + 全屏 intent）。
- `BackendManager` 纯函数降级链 L2→L1→L0→NONE；`ShizukuBackend` / `DeviceOwnerBackend` 反射软接入探活（不引额外依赖）。
- ntfy 唤醒链路两端齐：relay `wake.yml` 发无语义 tick；APP `WakeReceiver` 接 `MESSAGE_RECEIVED` 广播 + 30s 节流。
- 权限引导页、UI 按 GitHub skill `dinoy-raj/material-3-expressive-skill`（MIT, v0.2.0）M3E 准则改版（ADR-0011）。
- CI：run 49157112906 success，17 个单测。

### 阶段 3（本轮）
- 生成 Ed25519 密钥对；`SignatureVerifier`（Tink Ed25519Verify、公钥指纹多点校验、规范化串、设备绑定、nonce、撤销、有效期）、`UnlockGate`、`DeviceIdentity`、`SyncWorker` 接入、`SyncStore` 已验签窗口、`Enforcer` 窗口判定与过期回锁。
- `tools/sign_unlock.py` 本地签发工具（私钥不入库）；ADR-0013 记录 deviceHash 为可选增强绑定的自主判断。
- GitHub 界面同步维护：仓库 description、10 个 topics、README 三阶段状态。
- **最终 CI：run 49158004517 success**，artifact `short-range-system-0.1.79-79`（7,882,580 B），30 个单测全过。

## 下一步

1. 真机配置（用户侧）：订阅/直链拿 APK → 装 APK → 开 L0 权限 → 填只读 PAT → 配 ntfy Secrets/topic → 发一条 dry-run 任务 → 完整闭环
2. 阶段 2.5：Dhizuku `binderWrapper(DPM)` 真实调用 `setApplicationHidden` 等（目前只有状态探测与策略清单，不假装完成）
3. 阶段 3 剩余：提交通道 B（Room outbox）、凭据轮换、亮色/大屏/200% 字体真机验证
4. 用户拍板后启用任务池模板与定时发布

## 阻塞 / 待用户拍板

1. 验收材料通道 A（聊天发我）/ B（APP 内提交，需写权限）
2. 受管包名清单与每次奖励时长、诊断页的 deviceHash
3. 是否接受全套高权限激活（尤其 L2 零账号门槛）
4. classic PAT 何时轮换为细粒度 PAT / GitHub App
5. ntfy 通道选型与 3 个 Secrets 配置
