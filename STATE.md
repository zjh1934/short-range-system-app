# STATE.md · 当前状态唯一真相

> 每轮收工必须更新本文件。对话里的进度不算数。

- 更新日期：2026-12-14
- 当前阶段：**阶段 1 完成（CI 绿）→ 阶段 2 待开工**
- 仓库：公开 `zjh1934/short-range-system-app`，私密 `zjh1934/short-range-system-relay`
- 固定身份：`applicationId = com.yuanbao.shortrange`；`versionCode = git rev-list --count HEAD`；固定证书 SHA-256 `E4:C5:B1:92:71:02:FE:E3:A0:9A:F6:57:1A:0D:9E:ED:C0:0F:E6:97:8E:B5:DB:D9:E7:8D:8C:24:C1:CE:F2:98`
- CI 签名 Secrets 4 项已配置：SHORTRANGE_KEYSTORE_BASE64 / SHORTRANGE_STORE_PASSWORD / SHORTRANGE_KEY_ALIAS / SHORTRANGE_KEY_PASSWORD
- 凭据状态：写入凭据为 classic PAT（宽 scope，待轮换）；APP 侧只读细粒度 PAT 待生成；解锁签发根密钥在 workspace（权限 600，未入库未交付）

## 已完成

### 阶段 0
两仓建立、app 仓转公开；工程文件体系 + ADR 0001–0006；技术设计 8 份；私有仓 state.json v1 / Schema / 写入规范 / 验收手册 / 任务模板；docs-check CI。

### 阶段 1（本轮，CI 验收通过）
- 固定身份落地：applicationId 写死、versionCode 由提交数注入、debug/release 共用固定 PKCS12 签名 ⇒ **覆盖升级永不卸载重装**。[citation:12][citation:17]
- `build-apk.yml`：单测 + assembleRelease + aapt 包名断言 + apksigner 验签 + SHA256SUMS + artifact；失败时自动把 Gradle 日志报到 issue 便于验收定位。
- 拿来主义核心代码 26 个文件（Gradle/CI/Manifest/资源/Kotlin/单测），来源与许可见 `docs/code-provenance.md`。
- 端到端实现说明 `docs/implementation-notes.md`；中转仓设计在私有仓 `docs/中转仓设计.md`。
- CI 记录：`build-apk` run 49155387483 success（8 个单测全过、固定签名 APK 出包）。

## 下一步（阶段 2，见 docs/plans/stage-2.md）

1. 前台服务守护 + 15 分钟自检 + 国产 ROM 白名单引导（借鉴 stopscrolling / Halt）
2. L1 Shizuku 探活与降级、L2 Dhizuku/Device Owner 接入（`setApplicationHidden` 等）
3. ntfy 唤醒链路落地（推送只作唤醒）
4. 提交通道 A/B 拍板后的证据提交 UI + outbox
5. 阶段 3：Ed25519 验签接入（当前 UnlockGate 仅结构校验，不放行）

## 阻塞 / 待用户拍板

1. 验收材料通道 A（聊天发我，推荐）/ B（APP 内提交，需写权限）
2. 受管包名清单与每次奖励时长
3. 是否接受全套高权限激活（尤其 L2 零账号门槛）
4. classic PAT 何时轮换为细粒度 PAT / GitHub App
5. ntfy 通道选型：自建 / 公共 / 纯轮询兜底
