# CI/CD：GitHub Actions 出 APK

> 用户设想「在 GitHub 跑 CI 就可以打包了」——成立，且公开仓用标准托管运行器**免费**（私有仓 Free 套餐 2000 分钟/月、500MB 制品）。

## 出包工作流（阶段 1 随源码落地，此处为定稿草案）

```yaml
name: build-apk
on:
  push: { branches: [main] }
  workflow_dispatch:
permissions:
  contents: read          # 工作流级地板，按 job 收窄
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
        with: { fetch-depth: 0 }        # versionCode = git rev-list --count origin/main
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '17' }
      - uses: gradle/actions/setup-gradle@v4
      - run: ./gradlew assembleDebug
      - uses: actions/upload-artifact@v4
        with:
          name: app-debug
          path: app/build/outputs/apk/debug/app-debug.apk
```

Release 签名：4 个 Repository Secrets（ANDROID_KEYSTORE_BASE64 / ANDROID_STORE_PASSWORD / ANDROID_KEY_ALIAS / ANDROID_KEY_PASSWORD），CI 里 `base64 -d` 解码并追加到 runner 的 `gradle.properties`，构建结束随 runner 销毁；keystore 永不提交。本地构建时这些值放 `~/.gradle/gradle.properties`。`push tag v*` 可自动创建 Release 并附 APK + SHA256SUMS。

## 触发策略

- **push / workflow_dispatch 可靠**；`schedule` 只用于 nightly，且避开整点 —— 实测新账号/低流量免费仓可延迟 8–14 小时甚至整天漏跑，**绝不用于准实时指令或每日必达构建**。
- `GITHUB_TOKEN` 做的 push 不会触发下游工作流（防循环）；需要跨仓触发用 PAT / GitHub App 的 `repository_dispatch`（`client_payload` 顶层属性 ≤10）。
- Fork 的 PR 只有只读 token、无 secrets；`pull_request_target` 不 checkout PR head。

## 唤醒工作流（relay 私密仓，草案）

`on: push(paths: [state.json])` → 读取推送配置（Secrets）→ 向自建 ntfy 主题发**无语义 tick**。消息不含任务、包名、解锁指令；topic 与发布凭据放 Secrets。这是 ADR-0002 的落地。

## 本仓已有 CI

`.github/workflows/docs-check.yml`：检查 14 份工程文件齐全、无凭据类文件入库、ADR ≥6 份。阶段 0 就能绿灯，作为「工程文件完整性」的验收信号，不假装能出 APK。

## 产物分发

Actions Artifact（默认保留期）→ 手动下载安装；稳定后走 GitHub Release 附 APK + SHA256SUMS。侧载分发，不上 Play（无障碍权限用途在 Play 政策下受限）。国内下载慢可在 Release 里同时放镜像链接，但镜像不承载任何权威状态。


## 阶段 1 已落地（取代上方草案）

`.github/workflows/build-apk.yml` 已生效：push main / workflow_dispatch，JDK 17 + `gradle/actions/setup-gradle@v4`(8.9) + `android-actions/setup-android@v4`；`Compute version` 用 `git rev-list --count HEAD` 注入 `-PappVersionCode/-PappVersionName`；`Decode fixed signing key` 从 4 Secrets 解码到 `$RUNNER_TEMP`；`:app:testDebugUnitTest :app:assembleRelease`；`aapt dump badging` 断言包名、`apksigner verify --print-certs` 验签、`sha256sum`；artifact 保留 30 天。**失败时自动把 Gradle 日志报到 issue**（`issues: write`），本轮靠它定位 2 个编译错误 + 1 个单测漏洞。

证书 SHA-256（公开可核对）：`E4:C5:B1:92:71:02:FE:E3:A0:9A:F6:57:1A:0D:9E:ED:C0:0F:E6:97:8E:B5:DB:D9:E7:8D:8C:24:C1:CE:F2:98`。keystore 本地在 `signing/`（不入库、不交付、需离线备份）；丢失则无法再发可覆盖升级的包。

CI 验收：run 49155387483 success。GitHub annotation 提示 setup-java@v4 已弃用、Node20 被强制迁到 Node24，后续可迁 v5，不影响当前构建。


## 角色纠偏轮最新验收

run **49160265924 success**（commit `7f671f4`），35 个单测全过，Release `v0.1.86` / artifact `short-range-system-0.1.86-86`（7,896,215 B）。红灯一次为 Kotlin 模板歧义（`$DING中文`），已修复并关 issue #5。订阅源由 CI 自动回写，`[skip ci]` 未触发循环出包。

## 阶段 3 最新验收

run **49158004517 success**（commit `cd4ce94`），artifact `short-range-system-0.1.79-79`（7,882,580 B），30 个 JVM 单测全过。本轮起改用 Git Data API 一次批量 commit 推送多文件，避免逐文件 PUT 触发一串 CI 被 concurrency 取消。

## 发布与订阅（ADR-0014）

CI 绿灯后同一 job 发 Release（tag `v0.1.<versionCode>`，asset 名固定 `short-range-system.apk`），再跑 `tools/update_release_feed.py` 回写 `feeds/release.atom`。订阅地址 `releases.atom`，附件直链 `/releases/latest/download/short-range-system.apk`。artifact 保留 30 天仅作内部留痕。本轮验收：run 49159061115 success，Release `v0.1.81`（APK 8,288,877 B）、官方 atom 1 entry、自建 feed 1 enclosure；回写 feed 的 `[skip ci]` commit 未触发循环出包。


## 订阅源纠偏补记（ADR-0019）

官方 `releases.atom` 不含 enclosure，只适合阅读；**开启自动下载的订阅器必须订阅 `https://github.com/zjh1934/short-range-system-app/releases/latest/download/release.atom`**（每次发版把 `feeds/release.atom` 作为 `release.atom` asset 挂上，与 APK 同通道、无缓存）；Pages 镜像 `main:/docs` 仅备选。jsDelivr purge 接口已 403、`@main` 缓存实测滞后到 v0.1.81，不再作为订阅通道；`raw` 仅作镜像。CI 的「Verify Pages feed」允许 1–2 分钟部署延迟，只 warning 不红灯。


## 交互重做轮补记（ADR-0020）

仅 UI/引导层改动，不改协议与打包流程。红灯两次均为编译/单测断言口径（漏 `dp` import、404 文案断言），由失败日志上报 issue 定位并关闭。
