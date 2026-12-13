# STATE.md · 当前状态唯一真相

> 每轮收工必须更新本文件。对话里的进度不算数。

- 更新日期：2026-12-14
- 当前阶段：**阶段 0 完成 → 阶段 1 待开工**
- 仓库：公开 `zjh1934/short-range-system-app`，私密 `zjh1934/short-range-system-relay`
- 凭据状态：写入凭据为 classic PAT（宽 scope，待轮换）；APP 侧只读细粒度 PAT 待生成；解锁签发根密钥在 workspace（权限 600，未入库未交付）

## 已完成（阶段 0）

- 两仓建立、app 仓转公开、relay 仓保持私密
- 工程文件体系：AGENTS / PROJECT / STATE / MEMORY / DECISIONS / CHANGELOG + ADR 0001–0006
- 技术设计 8 份：架构、同步、权限、协作协议、UI、安全、CI、调研报告
- 私有仓落 `state.json` v1 实例、JSON Schema、指令写入规范、验收手册、任务模板
- 公开仓落可跑绿的 `docs-check.yml`（工程文件完整性 + 敏感文件拦截）
- 本轮技术调研：3 轮检索 + 官方文档精读，结论见 `docs/research/2026-12-技术调研.md`

## 下一步（阶段 1，见 docs/plans/stage-1.md）

1. Android 工程骨架（Kotlin / Compose / Gradle / Room + DataStore + WorkManager）
2. `SyncWorker`：单文件条件请求、ETag 持久化、退避、幂等落库
3. `TextToSpeech` 封装（初始化竞态、QUEUE_FLUSH、utteranceId）
4. 状态机纯函数 `Enforcer.decide()` + 单元测试
5. 出包工作流（assembleDebug → artifact）

## 阻塞 / 待用户拍板

1. 验收材料通道：聊天提交 vs APP 内提交（后者需要写权限，安全模型多一层）
2. 受管包名清单与每次奖励时长
3. 是否接受 Shizuku + Dhizuku（设备所有者）+ 无障碍 + 悬浮窗 + 电池优化白名单全套激活
4. classic PAT 何时轮换为细粒度 PAT / GitHub App
5. 推送通道选型：自建 ntfy（推荐，国内可用）/ 公共 ntfy / 纯轮询兜底
