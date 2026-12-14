# ADR-0022 原生本体与 HTML 内容边界 + 验收提交通道 B

- 状态：Accepted（2026-12-14）
- 触发：用户质疑「是不是把软件当网页写了」，并重申「我发布到软件里面的东西是一种 HTML，方便加载、能发布更丰富的内容；写软件就写软件，该用 Kotlin」「那些功能你做了吗」「工程文件里是不是一点计划都没有」。

## 澄清与决策

1. **本体是原生 Kotlin**：`app/src/main/` 全是 Kotlin/Compose，CI 用 Gradle 出 APK。权限、锁机、验签、同步、日志、提交队列、Worker、TTS 全部原生。`docs/ui-preview/*.html` 只是 chromium 截图自查的设计预览稿，不进 APK、不参与编译。
2. **HTML 只用于「系统发布的内容」**：中转仓 `panel/index.html`，APP 用 `AndroidView` 包 WebView 加载，sha256 由 `state.json.panel` 指针与整份 seal 保护。官方对 Compose 嵌 WebView 的做法就是 `AndroidView` 包装标准 WebView，定位是辅助内容层；把整个 APP 做成 WebView 壳是另一条路线，本项目明确不采用 [citation:1][citation:3][citation:5]。
3. **丰富内容靠 HTML 发布，不靠发版**：v2 一份 HTML 内分 5 个内容区（任务详情 / 系统之手规则 / 系统日志 / 验收提交 / 关于），新增 `tools/publish_content.py` 自动算 sha256、更新指针、version+1、加广播、重签 seal。以后发活动页、裁决公告、任务池说明，只改中转仓一次 commit。
4. **分工落在桥上**：HTML 的「提交验收材料」调 `SystemBridge.submit(taskId)` → 切主线程拉起**原生 Compose 提交页** → Kotlin Worker 写中转仓。内容用 HTML，功能用原生 [citation:4][citation:8]。
5. **提交通道 B 落地**（此前 collab-protocol 写「阶段 3 再上」、STATE 一直挂「待用户拍板」）：
   - `SubmissionPayload`（纯 Kotlin 单测）、`SubmissionOutbox`（SharedPreferences 持久化队列，UUID submission_id 只新建不覆盖）、`SubmissionWorker`（OkHttp + GitHub Contents API PUT，GET 200 视为已提交幂等、404 才创建，唯一工作 + 网络约束 + 指数退避）、`SubmissionScreen`（原生 Compose）。
   - 用第二把只写细粒度 PAT；`Contents: write` 不能按目录限权，但整份快照有 Ed25519 封印，写凭据改不了系统指令 [citation:4][citation:12]。
   - 中转仓 `submissions/README.md` 定义单文件格式与审核闭环；`docs/验收手册.md` 给出我侧逐条审核步骤；审核结论写 `reviews[]` + `decisions/` 归档 + 重签 seal。
6. **总账取代口头进度**：新增 `docs/功能总账与路线图.md` 作为唯一进度账本，列全部功能状态 + 文件证据 + 阶段 7–10 路线图 + 「系统侧默认推进 / 宿主侧必须动手」分界；`AGENTS.md` 开工必读加入它，并写入「功能推进看总账，不等用户逐项踢」。

## 后果

- 用户质疑的三点各有落点：本体语言（Kotlin/APK）、内容发布（HTML/中转仓）、功能缺失（提交/审核闭环代码 + 总账）。
- 通道 A（聊天发我）仍保留；通道 B 不再是「待拍板」，而是已落地待真机第一单。
- 不引第三方 UI 库、不改 v3 封印规范化串（只重签），固定身份与订阅通道不变。

## 诚实边界

- 本轮没有任何真实提交与裁决：`reviews[]` 仍为空。我不会伪造一份「验收通过」，第一单必须宿主真交材料。
- `screenshot` / `usage_stats` 证据类型仍未实现，当前只支持 `text` + 机器附证（权限状态/快照版本/单调时钟/设备前缀）。
- 通道 B 只在 CI 编译与单测层面验过；真机上传要宿主填第二把只写令牌。
