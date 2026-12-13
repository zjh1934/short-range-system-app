# 短距离系统 · 安卓 APP（公开源码仓）

把「小说里的自律系统」装进一部安卓手机：系统发布任务 → 用户提交证据 → 系统审核 → 通过后限时解锁娱乐软件。

- **本仓公开**：Android 源码、工程文件、设计与调研。
- **控制仓私密**：`short-range-system-relay`（私有），存 `state.json` 权威快照、任务与审核归档。公开仓不含任何凭据、私钥或用户数据。
- **当前阶段**：0 完成（设计与工程文件），未写 APP 代码。见 `STATE.md`。

## 工程文件索引（只信文件，不信上下文）

| 文件 | 作用 |
| --- | --- |
| `AGENTS.md` | 每次开工的读取顺序与收工写回规则 |
| `PROJECT.md` | 项目宪法：目标、不变量、信任模型 |
| `STATE.md` | 当前进度的唯一真相 |
| `MEMORY.md` | 长期记忆：已确认口径与踩坑结论 |
| `DECISIONS.md` / `docs/adr/` | 架构决策记录 |
| `CHANGELOG.md` | 每轮成果与验收留痕 |
| `docs/architecture.md` | 分层、模块、数据流、状态机、技术难点 |
| `docs/sync-spec.md` | 拉取频率、ETag 条件请求、退避与唤醒 |
| `docs/permissions.md` | 高权限分级（Shizuku / Dhizuku / 无障碍） |
| `docs/collab-protocol.md` | 任务发布—提交—审核—奖励 协作协议 |
| `docs/ui-design.md` | UI 页面、组件、状态映射 |
| `docs/security.md` | 密钥、验签、防重放、防作弊 |
| `docs/ci-cd.md` | GitHub Actions 打包与签名 |
| `docs/research/2026-12-技术调研.md` | 本轮一手资料与开源项目结论 |
| `docs/plans/stage-1.md` | 阶段 1 可执行清单与验收标准 |

## 一句话架构

```
我（系统）写私有仓 state.json → APP 条件请求发现变化 → TTS 播报 + 锁机引擎
→ 用户提交证据 → 我审核写回 → 通过则签发 Ed25519 解锁指令 → APP 验签后限时放行 → 过期自动回锁
```

## 构建

GitHub Actions 出 APK，详见 `docs/ci-cd.md`。本轮 `.github/workflows/docs-check.yml` 是能跑绿的工程校验，出包工作流在阶段 1 随源码一起落地。

## 许可与边界

第三方 APP 无法真正锁死手机（拦不住 Home 手势、可被强停/卸载/ADB 撤销），本工具定位是**自律摩擦**，保留紧急逃生通道。不收集、不上传任何用户数据到第三方服务器。
