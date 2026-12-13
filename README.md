# 短距离系统 · 安卓 APP（公开源码仓）

把「小说里的自律系统」装进一部安卓手机：系统发布任务 → 用户提交证据 → 系统审核 → 通过后限时解锁娱乐软件。

- **本仓公开**：Android 源码、工程文件、设计与调研。
- **控制仓私密**：`short-range-system-relay`（私有），存 `state.json` 权威快照、任务与审核归档。公开仓不含任何凭据、私钥或用户数据。
- **当前阶段**：**阶段 1 完成**（CI 绿灯，出固定签名 APK），见 `STATE.md`。

## 固定身份（升级不卸载重装）

`applicationId = com.yuanbao.shortrange` · `versionCode = git rev-list --count HEAD` · 固定 PKCS12 签名（4 个 Actions Secrets，debug/release 共用）。证书 SHA-256 指纹见 ADR-0007。

## 构建

GitHub Actions `build-apk.yml`：单测 + `assembleRelease` + aapt 包名断言 + `apksigner verify --print-certs` + SHA256SUMS + artifact。push main 或 `workflow_dispatch` 触发；密钥未配置直接失败，拒绝临时签名包。细节见 `docs/ci-cd.md`。

## 工程文件索引（只信文件，不信上下文）

| 文件 | 作用 |
| --- | --- |
| `AGENTS.md` | 每次开工的读取顺序与收工写回规则 |
| `PROJECT.md` / `STATE.md` / `MEMORY.md` | 宪法 / 进度唯一真相 / 长期记忆 |
| `DECISIONS.md` + `docs/adr/` | ADR 0001–0009 |
| `CHANGELOG.md` | 每轮成果与验收留痕 |
| `docs/code-provenance.md` | 拿来主义：逐文件来源、许可、适配点 |
| `docs/implementation-notes.md` | 端到端实现说明（已装 APP/限制/发布/提交/审核/中转仓） |
| `docs/architecture.md` `sync-spec.md` `permissions.md` `collab-protocol.md` `ui-design.md` `security.md` `ci-cd.md` | 设计层 |
| `docs/research/2026-12-技术调研.md` | 两轮一手资料与开源项目 |
| `docs/plans/stage-1.md` `stage-2.md` | 计划与验收标准 |

## 一句话架构

```
我（系统）写私有仓 state.json → APP 条件请求发现变化 → TTS 播报 + 锁机引擎
→ 用户提交证据 → 我审核写回 → 通过则签发 Ed25519 解锁指令 → APP 验签后限时放行 → 过期自动回锁
```

## 边界

第三方 APP 无法真正锁死手机（拦不住 Home 手势、可被强停/卸载/ADB 撤销），定位是**自律摩擦**，保留紧急逃生通道。不收集、不上传任何用户数据到第三方服务器。阶段 3 前 `UnlockGate` 只做结构校验，**未验签一律不放行**。
