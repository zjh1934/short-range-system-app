# 阶段 5 计划（已完成，最终 CI run 49163646258 attempt2 success / Release v0.1.103 / 64 单测） · 手 / 面板 / 日志（ADR-0017/0018）

| # | 项 | 验收标准 | 状态 |
| --- | --- | --- | --- |
| 1 | 协议 v3 + seal + 面板 HTML + 日志规范 | relay 快照验签通过、HTML sha256 匹配 | ✅ |
| 2 | `SnapshotSeal` 与签名工具规范化串一致 | 单测固定向量通过 | ✅ |
| 3 | `HandPolicy` 放行规则判定 | 规则窗口内 Allow、过期回默认、未激活不拦 | ✅ |
| 4 | `PanelScreen` WebView 安全加载 | sha256 校验、文件访问关闭、JS 桥最小 | ✅ |
| 5 | `LogBook` + `LogUploadWorker` | 本地队列脱敏、批量 PUT 带 sha、成功清段 | ✅ |
| 6 | 绑定屏第二把令牌 + 面板/日志入口 | 可选配置，不填只本地记 | ✅ |
| 7 | 单测 + CI 出包 + 工程文件/界面同步 | CI 绿、Release 更新、文件与 topics 同步 | ✅ |
