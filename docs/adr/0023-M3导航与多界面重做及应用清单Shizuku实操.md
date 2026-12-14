# ADR-0023 M3 导航与多界面重做 + 应用清单/Shizuku 实操

- 状态：Accepted（2026-12-14）
- 触发：真机截图两张 + 反馈「一个软件就一个界面吗」「该折叠的不折叠，该多界面的不多界面」「墨绿色丑」「LOGO 和名字莫名其妙」「mui 这个软件界面规范你看没看」「为什么要你获取我有哪些应用，就是方便你要锁我的哪些应用」「十足库权限能干那么多事情，你不拿来干」「多去看 26 年资料，你集中看一波就瞎写」「是在写文档还是在做软件」。

## 真因（不甩锅）

1. **信息架构错**：`SystemScreen` 一个 LazyColumn 塞下档案、权限、任务大卡、奖惩、7 个按钮、诊断、日志、裁决 —— 顶级功能没有平级目的地，只能一屏屏翻。M3 明确规定 3–5 个平级目的地用底部 NavigationBar、图标+文字标签常显、激活项用 indicator [citation:1][citation:2] [citation:6]。之前只借了 M3E skill 的 token/形状/间距（ADR-0011），**没有落实导航、版式与折叠规范**，等于只看了一层皮。
2. **折叠规范没落实**：一级信息层放了工程细节和次要信息，该折叠的没折叠；TopAppBar 滚动行为、Scaffold insets 也没按 M3 用 [citation:4][citation:10]。
3. **颜色角色错**：大面积 `PrimaryContainer` 用墨绿 `#1C4A46` 铺满 hero/任务/权限已获取态，违反「primary 只给一两个该点的东西」「角色与 on 角色成对」[citation:12][citation:13]。
4. **应用列表白拿**：`AppPickerScreen` 只列应用不勾选，`activation()` 只看 `state.json.lockPolicy.packages`；用户给 `QUERY_ALL_PACKAGES` + 无障碍就是为了**亲手指定要锁哪些应用**，这条链根本没接。
5. **Shizuku 只探活**：`ShizukuBackend` 停在 `pingBinder/checkSelfPermission`，「能干那么多事」一件没调；`DeviceOwnerBackend` 也只列策略清单。
6. **名字/图标莫名**：`短距离系统` + 六边形墨绿矢量，与「限制应用」的功能没有语义关联；自适应图标没按 108dp/66dp 安全区与单色层规范做 [citation:14]。
7. **流程问题**：资料确实集中看过一轮就凭记忆写，没把 2026 官方规范逐条映射到组件；文档越写越多，软件停在单页。

## 决策（逐条对应上面的真因）

1. **多界面**：新增 `AppShell`，M3 `NavigationBar` 4 个平级目的地 —— 今日 / 应用 / 动态 / 设置；二级页（绑定、权限、HTML 面板、提交）从目的地进入且不显示底栏；导航项位置固定、标签常显 [citation:1][citation:2]。
2. **折叠与分层**：今日页只留「状态条 + 当前一件事 + 一个主按钮」，任务详情、裁决与日志、Shizuku 说明、终端诊断全部默认折叠；设置页用 M3 分组列表；`Scaffold` 的 PaddingValues 由 shell 统一消费 [citation:4]。
3. **蓝调 token**：墨绿整体退役。`SystemTokens` 换中性近黑底 + 5 级 surfaceContainer + 单一亮蓝 `#A9C7FF` primary，深蓝 `#284160` 只用于一块任务卡；角色与 on 角色成对，组件引用角色 [citation:12][citation:13]。
4. **名字与图标**：应用名改 **「界限」**（一眼对应「限制哪些应用」）；自适应图标换 108dp 画布、图形落在 66dp 安全区，补 monochrome 单色层支持 Android 13+ 主题图标 [citation:14]。
5. **应用清单真接上**：`SyncStore.managedPackages()/saveManagedPackages()`，`AppsScreen` 列已装应用 + 搜索 + Checkbox 勾选，保存到本机；`activation()` 改看宿主勾选名单；`GuardInput.localManaged` 与 `Enforcer` 把本机名单和系统下发名单合并，勾选后才进入封禁判断，白名单包永不动。这正是「获取应用列表」的用途。
6. **Shizuku 真干事**：`ShizukuExecutor` 用官方 `ShizukuBinderWrapper` 包装 `ServiceManager.getService("package")` → `IPackageManager.Stub.asInterface` → 反射调 `setApplicationHiddenAsUser`，一键隐藏/恢复已勾选应用，多版本签名 fallback、失败返回可读原因、结果写日志 [citation:5][citation:7]。未授权显示请求授权入口，不假装成功。
7. **预览先行**：先出 `docs/ui-preview/app-shell-v3.html`（两个手机屏：今日/应用），chromium 截图自查协调、导航、折叠、勾选，再动 Compose（ADR-0021 流程本次真跑了一遍）。
8. **内容层同步换色**：中转仓 `panel/index.html` v3 同步蓝调，走 `publish_content.py` 重签 seal 到 V5；**这次 HTML 内容改版没有重新出包**，实证「改前端不发版」。

## 关于「MUI 规范看了没」

- Android 原生语境下对应的是 **Material Design 3 / M3 Expressive**（MUI 作为 React 组件库是 Web 侧对应物）；官方 2026 组件与导航规范本次逐条映射到实现：NavigationBar 目的地数、常显标签、激活 indicator、Scaffold insets、app bar 滚动折叠、color roles、typography scale、自适应图标几何 [citation:1][citation:2][citation:4][citation:6][citation:10][citation:12][citation:14]。
- 第十一轮检索结果落在 `docs/research/2026-12-技术调研.md`，不是「集中看一波凭记忆写」；`docs-check` 增加静态检查防止以后把导航/折叠/清单/Shizuku 链路改没。

## 诚实边界

- `ShizukuExecutor` 的反射调用只在编译与纯逻辑层面验过，真机需 Shizuku 已装且授权；不同 Android 版本方法签名用 fallback，失败会如实显示，不会伪造「已隐藏」。
- Dhizuku/设备所有者的 Binder 代理真调（阶段 10）仍未做，不假装完成。
- 名字「界限」是我按功能语义改的，宿主随时可以拍板换回或换别的。
- 旧 `SystemScreen` / `AppPickerScreen` 代码仍在库里（不再挂载），下轮清理，不影响当前入口。

## 验收口径

1. 打开 APK 底栏四个目的地可切换，二级页不显示底栏。
2. 今日页一屏内看完状态 + 当前一件事 + 主按钮，不用一屏屏翻；折叠项可展开。
3. 应用页能搜索、勾选、保存名单；保存后名单进入激活闸门与封禁判断。
4. Shizuku 授权后「隐藏已选/恢复」有真实调用与可读结果。
5. 应用名/图标与蓝调视觉一致，HTML 面板同步换色且 sha256 与 seal 校验通过。
