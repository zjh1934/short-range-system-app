# DECISIONS.md · 决策索引

ADR 只增不改；新决策用 `Supersedes` 指向旧编号。

| 编号 | 决策 | 状态 |
| --- | --- | --- |
| 0001 | 单文件 state.json + ETag 条件请求作为唯一同步协议 | Accepted |
| 0002 | 推送只作唤醒，授权只来自带签名的权威快照 | Accepted |
| 0003 | Ed25519 非对称签名解锁，替代「只有系统知道的密码」 | Accepted |
| 0004 | 权限分级 L0/L1/L2：无障碍 → Shizuku → Dhizuku/Device Owner | Accepted |
| 0005 | 双仓边界：源码公开、控制私密；凭据三把钥匙分离 | Accepted |
| 0006 | 工程文件即状态：AGENTS/STATE/MEMORY/CHANGELOG/ADR 体系 | Accepted |
| 0007 | 固定 applicationId + 固定签名证书 + versionCode 提交数注入 | Accepted |
| 0008 | 拿来主义：以 MIT 新项目为核心素材微调适配，逐文件登记来源与许可 | Accepted |
| 0009 | 阶段 1 存储层用 SharedPreferences，Room outbox 延后到阶段 3 | Accepted |
| 0010 | ntfy MESSAGE_RECEIVED 广播作为唤醒通道，tick 无语义 | Accepted |
| 0011 | UI 采用 GitHub 上的 Material 3 Expressive skill（map onto their theme） | Accepted |
| 0012 | specialUse FGS + 15 分钟自检 + ROM 白名单引导 | Accepted |
| 0013 | Ed25519 验签闭环落地，deviceHash 为可选增强绑定 | Accepted |
| 0014 | 安装包分发用 GitHub Release + Atom 订阅，asset 名固定 | Accepted |
| 0015 | 系统流金手指角色定位纠偏（我=系统/用户=宿主/APP=系统面板），协议 v2 | Accepted |
| 0016 | 激活闸门：未绑定不拦截 + 真机可用性反馈闭环 | Accepted |
| 0017 | 系统之手（hand 规则）与 HTML 面板分离，改前端不发版 | Accepted |
| 0018 | 日志上传中转仓 + 整份快照 Ed25519 封印，写凭据不能伪造指令 | Accepted |
| 0019 | 订阅源纠偏：自动下载必须走带 enclosure 的无缓存 Pages 源 | Accepted |
| 0020 | 三步首次引导与人机交互重做（真机「无从下手」纠偏） | Accepted |
| 0021 | 界面预览先行与一屏可达性（真机「卡住/拉不动」纠偏） | Accepted |
| 0022 | 原生本体与 HTML 内容边界 + 验收提交通道 B + 功能总账 | Accepted |
| 0023 | M3 导航与多界面重做、应用清单勾选与 Shizuku 真实执行 | Accepted |
| 0024 | 工作方式纠偏（本地自检/单批推送/预览不交付）与证据能力补齐 | Accepted |
| 0025 | 返回键导航栈、应用清单回传沙盒由系统侧分析、Shizuku 授权接通 | Accepted |
| 0026 | 逐屏审查（代码画图自查）、一次改完、未完成账本长期维护 | Accepted |
| 0027 | 假按钮 16 条排雷、RefreshBus 状态驱动、M3E 审美规范落地、死代码清理 | Accepted |
| 0028 | 系统闭环跑通：执行端统一 HandPolicy、跨语言规范化一致、审核工具化、闭环模拟器 | Accepted |
| 0029 | 奖励密钥体系：对话发奖 → 离线兑换 → 按密钥自带包名/时长放行 → 到点回封 | Accepted |
| 0030 | 开源一手借鉴（Halt/stopscrolling）、非 VPN 硬约束、中转仓包名单与放行时长脚本、到期强杀 | Accepted |
| 0036 | 状态不是页面：导航收成 3 个同层级目的地、B25 权限收起、B28 第一批、探测器自校准（29 变异体） | Accepted |
| 0035 | CI 升级为探测器（变异测试 + 契约守卫 + SARIF）、宪章正向化、GitHub 平台能力全开、B23 交作业合流 | Accepted |
| 0034 | 把「每一步都妙」变成可判定资产：工作宪章 + 上下文卫生 + 物理退出码门禁（跨会话强制重读） | Accepted |
| 0033 | 拦截态/终端态分层判断、证据选择器多选预览叉掉、日志定时+手工无声化、权限紧凑行与正确 intent、面板直达 | Accepted |
| 0032 | 返回键真因（OnBackInvokedCallback opt-in + Activity 兼容入口）、singleTask 防叠层、首页去冗余、模拟使用走查 | Accepted |
| 0031 | 单人自用模式：藏宝箱三态卡券、拦截闸门就地输令牌、统一兑换编排、首页仪表盘重做 | Accepted |
