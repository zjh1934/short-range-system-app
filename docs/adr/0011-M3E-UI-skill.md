# ADR-0011 UI 采用 GitHub 上的 Material 3 Expressive skill

- 状态：Accepted（2026-12-14）
- 背景：用户要求「做 UI 时到 GitHub 找个 skill 用上」。
- 选型：检索 GitHub 上 2026 年活跃的设计类 Agent Skills 仓库后，选 `dinoy-raj/material-3-expressive-skill` v0.2.0（SKILL.md 声明 MIT、15 stars、2026-11-16 更新），明确支持 Android Jetpack Compose；备选 `mazWaz/android-skill`（compose-ui-expert）、`csyxcsyx/frontend-design-skills`（MIT）。技能市场内无对口候选，故直接用 GitHub 上的 skill 正文。
- 模式：**map onto their theme**（skill 第 0 步）——不升级 compose 依赖（现有 material3 由 BOM 2024.12.01 提供，低于 M3E 要求的 1.4+），用现有 MaterialTheme 承载 M3E 行为，符合 skill 的 fallback 条款。
- 落地准则：`ui/SystemTokens.kt` 集中颜色角色/形状尺度/间距/强调字（Use tokens, never raw values）；Hub 模式单一 hero（任务卡）、eyebrow 大写标签、tonal containment 卡片、无分隔线/无边条、48dp+ pill 按钮、loading/empty/offline/approved/rejected 五态、句子式第二人称文案、spring 脉冲仅一个 expressive moment、200% 字体缩放用 sp、RTL 用 start/end 语义。
- 后果：UI 可审查、token 化；未升级依赖、未换品牌（skill 的 Don't 条款）。审查清单里"实际跑过的检查"记录在 `docs/code-provenance.md` 末尾。
