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
