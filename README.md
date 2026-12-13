# 短距离系统 · 安卓 APP 源码仓

私有仓。配套中转仓：`short-range-system-relay`。**本轮只建仓与方案，不写 APP 代码。**

## 打包方式：GitHub Actions 出 APK

`.github/workflows/build.yml`（写代码那一轮落地，现在放会红灯）：

```
on: push(main) + workflow_dispatch
runs-on: ubuntu-latest
steps:
  actions/checkout@v4
  actions/setup-java@v4 (Temurin 17)
  gradle/actions/setup-gradle@v4
  ./gradlew assembleDebug
  actions/upload-artifact@v4 → app/build/outputs/apk/debug/app-debug.apk
```

Release 签名：4 个 Actions Secrets（ANDROID_KEYSTORE_BASE64 / ANDROID_STORE_PASSWORD / ANDROID_KEY_ALIAS / ANDROID_KEY_PASSWORD），CI 解码到 runner 的 gradle.properties，keystore 永不提交。工作流显式声明 `permissions: contents: read`。触发用 push / workflow_dispatch，不用 schedule 做实时下发。

## 规划结构

```
app/src/main/
  data/       state.json 拉取与 ETag 缓存、Room/DataStore 本地状态
  sync/       WorkManager 条件请求 Worker、FCM/推送唤醒接收器
  engine/     锁机状态机（纯函数，可单测）、无障碍服务、遮罩、用量统计
  verify/     验收材料提交、Ed25519 验签、解锁窗口管理
  ui/         Compose 任务卡 / 审核结果 / 倒计时
  tts/        系统 TextToSpeech 封装
```

## 需要的权限

使用情况访问（PACKAGE_USAGE_STATS）、无障碍服务、悬浮窗（SYSTEM_ALERT_WINDOW）、通知、忽略电池优化；设备管理员用于一键锁屏。加 BootReceiver + 前台服务 + 15 分钟自检 + 厂商 ROM 白名单引导。

## 开发阶段

0. 方案与协议（本轮，见 relay 仓 docs/方案设计.md）✅
1. APP 骨架：状态拉取 + ETag 条件请求 + TTS + 状态机
2. 锁机引擎与保活
3. 验收提交与签名解锁闭环
4. CI 出包、真机灰度、凭据轮换

## 安全约定

- APP 里只放**只读细粒度 PAT**（仅授权 relay 仓、Contents: read）与 Ed25519 **公钥**。
- 写入凭据与签名私钥都不进本仓、不进 APK。
- 第三方 APP 无法真正锁死手机（拦不住 Home 手势、可被强停/卸载），定位是自律约束，保留紧急逃生通道。
