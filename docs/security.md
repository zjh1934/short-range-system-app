# 安全与信任模型

## 密钥清单（四把，互不复用）

| 凭据 | 存放 | 权限 | 绝不出现于 |
| --- | --- | --- | --- |
| 写入凭据（当前 classic PAT，待轮换） | 系统侧环境 | relay 仓 Contents: write | 公开仓、APK、日志 |
| APP 只读 PAT | APP 内加密存储（DataStore/Keystore） | 仅 relay 仓 Contents: read | Git、CI 日志 |
| Ed25519 签发私钥 | 本地 workspace（600） | 签发 unlock 指令 | 任何仓库、APK、聊天回显、交付文件 |
| CI 签名 Secrets ×4 | GitHub Actions Secrets | 构建 Release APK | 仓库文件、日志 |

> 用户给的 classic PAT 带 `repo` + `delete_repo` + `admin:org` 等宽 scope，等于账号下全部私有仓读写。**轮换为细粒度 PAT（Only select repositories → relay；Contents: read/write）或 GitHub App installation token 是阶段 1 前的高优先事项**。细粒度 PAT 有到期日、可单仓授权；GitHub App token 1 小时过期、随安装仓库数扩展配额，更适合长期自动化。

## 解锁指令验签流程（APP 侧，顺序不可省）

1. 规范化串 `id|task_id|packages|until|nonce|deviceHash`（字段顺序与长度固定，避免歧义编码）。
2. `Ed25519.Verify(pubKey, payload, sig)` —— 公钥 32B、签名 64B，常量时间实现。
3. **公钥指纹多点校验**：代码常量与资源各存一份指纹，启动时比对，防单点替换。
4. `deviceHash == SHA256(本机指纹)` —— 防跨机复用。
5. `issuedAt ≤ now ≤ expiresAt` 且 `now ≥ 单调时钟水位` —— 防回拨；`elapsedRealtime` + 开机次数交叉校验。
6. `nonce` 写入 Room 唯一约束表，重复即拒（防重放，覆盖连续点击/worker 重试/进程重启）。
7. 全过 → `UnlockManager` 在 `until` 前放行白名单包；到点自动回锁；撤销黑名单随快照下发。

## 默认态是锁（失效安全）

离线、404（=未授权）、401/403/429、验签失败、schema 不合法、服务被杀、配额耗尽、推送丢失 —— 全部回落到 `lock_policy` 默认拦截 + 高优先级通知，**绝不 fail-open**。

## 防绕过梯度

| 用户动作 | 防御 |
| --- | --- |
| 拆 APK 找密码 | 无明文 PIN/对称密钥，只有公钥 |
| 伪造推送 / 伪造快照 | 推送无权威；快照内解锁指令必须验签 |
| 重放旧解锁 | nonce 唯一约束 + expiresAt |
| 改系统时间 | elapsedRealtime + 开机次数；L2 `setAutoTimeEnabled` |
| 强停/卸载/关权限 | L2 `setUninstallBlocked` / `setUserControlDisabledPackages`；L0/L1 15min 自检 + 通知 |
| Home 手势 / 安全模式 / ADB | 承认为理论出口，靠摩擦成本与逃生设计，不做虚假承诺 |

## 公开仓红线

公开仓可被任何人读到：不写凭据、私钥、keystore、具体包名黑名单、任务内容、审核记录、设备指纹、ntfy topic/发布凭据。`.github/workflows/docs-check.yml` 每次 push 拦截敏感文件名；`.gitignore` 是最后一道防线。私有仓 404 语义要记住：看到 404 先怀疑授权不足，别误判「仓库不存在」。

## 泄露处置

只读 PAT 泄露 → 撤销重发（改不了任务，影响小）；写入凭据泄露 → 立即撤销轮换、检查 relay commit 历史；签发私钥泄露 → 生成新密钥对、更新 APP 内置公钥（需重装 APK）、把旧公钥列入撤销名单。
