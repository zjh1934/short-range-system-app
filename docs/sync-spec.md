# 同步协议与拉取频率规格（核心文档）

> 用户问「定时抓取还是怎么抓更合适、API 一小时有限制」——这份是答案。
> 结论先行：**配额几乎不是瓶颈，实时性与耗电才是**。认证请求 5000 次/小时，而 `If-None-Match` 命中 304 **不计入主速率限制**。

## 1. 唯一端点

```
GET https://api.github.com/repos/{owner}/short-range-system-relay/contents/state.json?ref=main
Authorization: Bearer <APP_READ_PAT>          # 仅授权该私有仓、Contents: read
Accept: application/vnd.github.raw+json       # 或默认 +json 取 content(base64)
If-None-Match: "<上次的 etag>"
X-GitHub-Api-Version: 2022-11-28
```

私有仓**不能**用 `raw.githubusercontent.com` 直读（需 token 的场景走 contents API）。响应处理：

| 状态 | 含义 | 动作 |
| --- | --- | --- |
| 200 + ETag | 有变更 | 解析 → `version > last_applied_version` 才落库 → 存 ETag/version/commit |
| 304 | 无变更 | 不解析、不记失败、不动退避，配额≈0 |
| 404 | 多数情况是**令牌未授权该私有仓**（GitHub 对私有资源用 404 代替 403） | 提示重新配置只读 PAT，保持锁定态 |
| 401/403/429 | 凭据或限流 | 读 `x-ratelimit-remaining` / `x-ratelimit-reset`（UTC 纪元秒）/ `Retry-After` → 退避 |
| 5xx | 暂时故障 | WorkManager `Result.retry()` 指数退避 |

## 2. 频率矩阵（具体数字）

| 层 | 触发源 | 间隔 | 说明 |
| --- | --- | --- | --- |
| 基线 | WorkManager `PeriodicWorkRequest` | **15 分钟**（系统下限，永不精确） | 带网络约束；条件请求，绝大多数 304 |
| 事件 | 开屏 / 解锁 / APP 进前台 / 插电 / 网络恢复 | 立即，**节流 60s** | `enqueueUniqueWork("sync", KEEP)` 防抖 |
| 推送 | ntfy / UnifiedPush 的 tick | 立即，**节流 30s** | 只唤醒，消息不含业务内容 |
| 活跃窗口 | 锁机前台服务常驻期间（存在未到期任务或解锁窗口） | **60–120s** 条件请求 | 窗口结束即降回基线，省电 |
| 本地闹钟 | `setAlarmClock` / `setExactAndAllowWhileIdle` | 任务 deadline 前 N 分钟 | Doze 下也能触发，触发后立即拉 |
| 退避 | 429/403/5xx | 30s → 1m → 5m → **15m 封顶** | 按 `x-ratelimit-reset` 绝对值计算，不用存储时长 |

**配额算例**：基线 4 次/h + 事件 20 次/h + 活跃窗口 60 次/h ≈ 84 次/h，即使全部 200 也只占 5000 的 1.7%；实际 95% 以上是 304，配额消耗接近 0。真正要控的是唤醒次数与电量，不是 API 次数。

## 3. 官方优先级（按这个顺序设计）

1. **优先 webhook / 推送**，避免轮询（官方最佳实践第一条）。
2. 必须轮询时：**固定节奏**、遵守 `x-poll-interval` 头（若响应包含，至少等待指定秒数）、**只请求所需数据并保持响应稳定**（单文件快照的全部意义）、**认证的条件请求**。
3. `x-ratelimit-remaining=0` → 等 `x-ratelimit-reset` 之后再试；否则至少等 1 分钟；二级限流持续失败要指数退避并达次数后报错。

## 4. 唤醒链路（国内可用）

```
系统侧 commit state.json（用 PAT，非 GITHUB_TOKEN）
  → relay 仓 push 事件触发工作流（push 触发可靠；schedule 不可靠：实测可延迟 8–14h/漏跑）
  → POST 到自建 ntfy 主题：无语义、有界、不含任务/解锁内容的 tick
  → APP 的 UnifiedPush distributor 收到 → WakeReceiver → 立即条件请求
```

- FCM 依赖 Google 服务，在中国大陆不可作为主通道；2026 年 ADR 实践同样选择「UnifiedPush + 自建 ntfy 为主，FCM 可选」。
- **推送即授权是禁区**：伪造推送最多让 APP 多拉一次 304；权威永远来自带签名的 `state.json`。
- APP 打开时的 catch-up 是权威路径；推送丢失、ROM 强杀都有 15 分钟基线兜底。
- 可选增强：公开仓放只含 `version`/`updated_at` 的 `tick.json`，APP 用免费无配额的 raw 检测版本变化再决定是否拉私有仓；代价是多一次请求，列为阶段 3 优化。

## 5. 幂等、落库与离线

- Room 单一事务写「快照 + ETag + version + last_applied_version + nonce 表」，UI 观察 Room Flow；`WorkInfo` 只作调度信息，不是业务事实来源。
- 唯一工作名 + `ExistingWorkPolicy.KEEP`；`setBackoffCriteria(EXPONENTIAL, 30s)`；`Result.retry()` 交给平台，进程死亡/重启后仍生效；永久失败 dead-letter 不拖垮整个 worker。
- 证据/提交类外发用 outbox 模式：业务写入与 outbox 条目同一 `@Transaction`，`requestId` 唯一约束防重复。
- **离线行为**：本地缓存快照继续按 `deadline`/`until` 自行生效；配额耗尽或网络断开一律回落锁定策略（默认态是锁），解锁窗口过 `until` 自动回锁，不依赖网络。

## 6. 写入端约束（与我侧协作）

- `state.json` 一次 commit 更新整份快照，`version` 严格自增；归档目录（`tasks/` `submissions/` `decisions/`）只供人读审计，不参与 APP 决策。
- 单次快照建议 <100KB；`tts[]` 只放待播文本的稳定结构，避免频繁无意义变更破坏 304 命中率。
- 写 `.github/workflows` 需要 `Workflows: write`；`GITHUB_TOKEN` 的 push 不触发下游工作流，所以唤醒链路必须用 PAT / GitHub App 的 commit。
