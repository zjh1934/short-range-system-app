# 短距离系统 · 系统面板（公开源码仓）

**像短剧/小说里的系统金手指那样运作**：我（系统）在对话窗口发布任务、收证据、审核裁决，通过发一串「时间券」密钥；宿主把密钥存进**藏宝箱**，点开被管的应用时弹窗选卡或粘贴，离线验签后放行指定应用指定时长，到点强制回封。APP 是我的手 + 我的面板，不是又一个效率工具。

**产品口径（ADR-0031）：单人自用**，宿主给高权限、不卸载；不做商业软件、不接广告 SDK、不做商店降级。角色契约见 `docs/系统设定.md`（ADR-0015），自用交互见 `docs/adr/0031-自用模式与藏宝箱闸门.md`。

- **本仓公开**：Android 源码、工程文件、设计与调研。
- **控制仓私密**：`short-range-system-relay`（私有），存 `state.json` 权威快照、任务与审核归档。公开仓不含任何凭据、私钥或用户数据。
- **当前阶段**：ADR-0035 把 CI 升级成探测器（20 个变异缺陷、20/20 杀死、SARIF 上传代码扫描）、宪章正向化、GitHub 平台能力全开（Dependabot / 产物来源证明 / 夜间深度扫描）；B23 遮罩内交作业合流落地。结构欠账 B24–B27 与真机走查见 `STATE.md`。

## 固定身份（升级不卸载重装）

`applicationId = com.yuanbao.shortrange` · `versionCode = git rev-list --count HEAD` · 固定 PKCS12 签名（4 个 Actions Secrets，debug/release 共用）。证书 SHA-256 指纹见 ADR-0007。**换签名会让 Shizuku / Dhizuku 的授权记录失效**，所以固定签名不只是安装问题，也是高权限后端的前提。

## 已落地的核心链路

| 环节 | 实现 |
| --- | --- |
| 发布任务公告 | 私有仓 `state.json` v2（type/难度/叙事/tts_line/惩罚预告/奖励预告/XP）+ 系统 TTS 播报「叮——」+ 面板大卡 |
| 唤醒 | relay `wake.yml` 发无语义 ntfy tick → APP `WakeReceiver` 接 `MESSAGE_RECEIVED` 广播 |
| 知道装了哪些 APP | `<queries>` + `QUERY_ALL_PACKAGES` + `queryIntentActivities` |
| 限制 APP | 无障碍事件 → `HandPolicy` 判定 → **令牌闸门**（选卡/粘贴就地兑换）→ 全屏遮罩 + 踢回桌面；到点 WindowClock 精确闹钟强杀、隐藏/挂起应用；防改时间 |
| 守护 | specialUse 前台服务 + 15 分钟自检 + 国产 ROM 白名单引导 |
| 高权限后端 | L0 无障碍 / L1 Shizuku / L2 Dhizuku·DO，自动降级 L2→L1→L0→仅通知 |
| 提交与审核 | 通道 A 聊天归档 + `docs/验收手册.md`；理由必填、幂等、只认证据 |
| 解锁 | **Ed25519 离线验签** + nonce 去重 + 撤销名单 + 有效期 + 设备绑定 → 限时放行、自动回锁 |
| 奖励密钥 / 藏宝箱 | 对话里发「抖音 30 分钟卡」→ `VaultStore` 三态（可用/已用/过期）+ 密文存储 → 闸门或宝箱「使用」→ `RewardRedeemer` 统一编排（ADR-0031） |
| 系统之手 | `hand` 放行规则 + 奖励密钥窗口共同决定「什么时候什么软件可用」（ADR-0017/0031） |
| HTML 面板 | 加载我下发的 `panel/index.html`，sha256 校验后才渲染；改前端不出包 |
| 详细日志 | JSONL 本地队列 → 批量上传中转仓 `logs/`；令牌脱敏、不记私钥 |
| 快照封印 | 整份 `state.json` Ed25519 验签，写日志凭据不能伪造系统指令（ADR-0018） |
| 激活闸门 | 未绑定/名单未确认一律不拦截；绑定屏 + 权限状态条 + 同步结果即时反馈（ADR-0016） |
| 宿主档案 | 等级 / 称号 / XP 进度 / 连续完成 / 累计通过（只绑 approved 提交） |

UI 按 GitHub 上的 skill `dinoy-raj/material-3-expressive-skill`（MIT, v0.2.0）的 M3E 准则改版，详见 ADR-0011。

## 拿最新版安装包

**订阅地址**（开「自动下载」必用：带 APK 附件直链、与安装包同一通道、无 CDN 缓存）：

```
https://github.com/zjh1934/short-range-system-app/releases/latest/download/release.atom
```

只看更新说明（GitHub 官方 atom，实时但**不含附件**）：

```
https://github.com/zjh1934/short-range-system-app/releases.atom
```

备选（GitHub Pages 镜像，部署延迟 1–2 分钟；raw 镜像国内可能不可达）：

```
https://zjh1934.github.io/short-range-system-app/feeds/release.atom

> 阅读器开「自动下载」时若订阅官方 `releases.atom`，会把 release 网页当文件抓，报「服务器返回了网页，而不是要下载的文件」且 0 B —— 这是官方源无 enclosure 导致的，**换成最上面那个主推订阅地址**即可（它挂的是带附件的 `release.atom` asset）。
```

**安装包直链**（永远指向最新版，浏览器/下载器直接打开）：

```
https://github.com/zjh1934/short-range-system-app/releases/latest/download/short-range-system.apk
```

每次 CI 绿灯会自动发一个 `v0.1.<versionCode>` Release，附件固定为 `short-range-system.apk` + `SHA256SUMS.txt`。固定签名 ⇒ **覆盖升级即可，不要先卸载**。发布通道决策见 ADR-0014。

## 构建

GitHub Actions `build-apk.yml`：单测 + `assembleRelease` + aapt 包名断言 + `apksigner verify --print-certs` + SHA256SUMS + artifact + 发 GitHub Release + 回写订阅源。push main 或 `workflow_dispatch` 触发；密钥未配置直接失败，拒绝临时签名包。细节见 `docs/ci-cd.md`。

## 工程文件索引（只信文件，不信上下文）

`AGENTS.md` / `PROJECT.md` / `STATE.md` / `MEMORY.md` / `DECISIONS.md` + `docs/adr/`（0001–0035）、`CHANGELOG.md`、`docs/code-provenance.md`、`docs/implementation-notes.md`、设计层 7 份、`docs/research/`、`docs/plans/`。

## 边界

单人自用前提下宿主愿意给高权限、不卸载；但第三方 APP 仍无法在系统层锁死手机（拦不住 Home 手势、可被强停/卸载/ADB 撤销，Android 17 高级保护可能撤销无障碍），保留紧急逃生通道。**全仓禁 VpnService**（宿主 VPN 常驻科学上网）。不收集、不上传任何用户数据到第三方服务器；任务与令牌走私有中转仓。L2 的 Binder 代理冻结、真机遮罩/剪贴板/Shizuku 回调走查仍记在 `docs/UI逐屏审查与缺口账本.md` 的 BACKLOG，不假装已完成。
