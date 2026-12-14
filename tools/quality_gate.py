#!/usr/bin/env python3
"""质量探测器（ADR-0035）：把 CI 从「验证器」升级成「探测器」。

绿灯只证明没踩过已知坑；覆盖率只证明代码被执行过。**变异测试衡量的是：门禁能不能杀死
被刻意注入的缺陷**。存活变异体 = 门禁盲区 = 下一批该补的检查清单，报错越多越有价值。

三件事一次做完：
1. 逐条注入 MUTANTS → 跑物理门禁 → 还原源码 → 记录 killed / survived；
2. 生成 `docs/质量探测报告.md`（基线分数只升不降）与 `results.sarif`（存活体进 GitHub
   代码扫描面板，让盲区在平台界面上持续可见）；
3. 「未完成义务」旗标：本轮声明要跑的检查若没跑完，收尾直接失败（事实比提示可靠）。

用法：python3 tools/quality_gate.py            # 探测 + 报告
      python3 tools/quality_gate.py --check    # 探测 + 基线只升不降（CI / 推送前用）
"""
import json, os, re, shutil, subprocess, sys, tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RELAY = os.path.join(os.path.dirname(ROOT), "relay")
PY = sys.executable
GATES = {
    "local": [PY, os.path.join(ROOT, "tools/local_check.py")],
    "walk": [PY, os.path.join(ROOT, "tools/ui_walkthrough.py")],
    "loop": [PY, os.path.join(RELAY, "tools/loop_check.py")],
    "workstyle": [PY, os.path.join(ROOT, "tools/workstyle_check.py")],
}

# (id, 说明, 文件, 变异前, 变异后, 期望抓到的门禁)
MUTANTS = [
    ("M01", "恢复 VpnService 声明", "app/src/main/AndroidManifest.xml",
     "<!-- 本应用不创建 VpnService", "<service android:name=\".VpnBlocker\" />\n    <!-- 本应用不创建 VpnService", "local"),
    ("M02", "验签永远通过", "app/src/main/java/com/yuanbao/shortrange/verify/RewardKey.kt",
     'if (!ok) return Result.Failure("密钥不是系统签发的，或已被改动")',
     'if (false) return Result.Failure("密钥不是系统签发的，或已被改动")', "local"),
    ("M03", "Column 错写 horizontalArrangement", "app/src/main/java/com/yuanbao/shortrange/ui/FeedScreen.kt",
     "verticalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {",
     "horizontalArrangement = Arrangement.spacedBy(SystemTokens.Space2)) {", "local"),
    ("M04", "缺 LocalContext import", "app/src/main/java/com/yuanbao/shortrange/ui/RedeemKeyScreen.kt",
     "import androidx.compose.ui.platform.LocalContext\n", "", "local"),
    ("M05", "提交页去掉多选 contract", "app/src/main/java/com/yuanbao/shortrange/ui/SubmissionScreen.kt",
     "ActivityResultContracts.GetMultipleContents()", "ActivityResultContracts.GetContent()", "walk"),
    ("M06", "日志定时周期删掉", "app/src/main/java/com/yuanbao/shortrange/sync/LogUploadWorker.kt",
     "PeriodicWorkRequestBuilder<LogUploadWorker>(30, TimeUnit.MINUTES)",
     "OneTimeWorkRequestBuilder<LogUploadWorker>()", "local"),
    ("M07", "权限 intent 丢包名", "app/src/main/java/com/yuanbao/shortrange/ui/PermissionGuideScreen.kt",
     'i.putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)', '// i.putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)', "walk"),
    ("M08", "面板直达改回藏在动态", "app/src/main/java/com/yuanbao/shortrange/ui/AppShell.kt",
     'Dest.FEED -> "面板"', 'Dest.FEED -> "动态"', "walk"),
    ("M09", "闭环：执行端退回旧 Enforcer", "app/src/main/java/com/yuanbao/shortrange/engine/GuardService.kt",
     "val v = HandPolicy.decide(", "val v = Enforcer.decide(", "loop"),
    ("M10", "闭环：到期强杀清空", "app/src/main/java/com/yuanbao/shortrange/engine/EngineActions.kt",
     "forceStop", "noopForceStop", "loop"),
    ("M11", "工作宪章被删", "WORKSTYLE.md", "# 工作宪章 · 每一步都妙", "# 空文件", "workstyle"),
    ("M12", "AGENTS 漏开工必读", "AGENTS.md", "读 `WORKSTYLE.md`", "读 `STATE.md`", "workstyle"),
    ("M13", "返回键测试回归 return@repeat", "app/src/test/java/com/yuanbao/shortrange/ui/NavRouterTest.kt",
     "for (n in 0 until 10) {", "repeat(10) {", "local"),
    ("M14", "底栏 5 tab 结构断言被弱化", "tools/ui_walkthrough.py",
     'check(blocks == 0, "全局状态条不放卡', 'check(blocks <= 99, "全局状态条不放卡', "walk"),
    ("M15", "欠账登记被抹掉", "docs/功能总账与路线图.md", "| ⬜ B23", "| ✅ B23", "workstyle"),
    ("M16", "固定签名校验删掉", ".github/workflows/build-apk.yml",
     '"$APKSIGNER" verify --print-certs', '# "$APKSIGNER" verify --print-certs', "local"),
    ("M17", "发布订阅源改回无附件页", ".github/workflows/build-apk.yml",
     'https://github.com/zjh1934/short-range-system-app/releases/latest/download/release.atom',
     'https://github.com/zjh1934/short-range-system-app/releases/latest/download/releases.atom', "local"),
    ("M18", "APK 产物溯源证明删除", ".github/workflows/build-apk.yml",
     "uses: actions/attest@v4", "uses: actions/checkout@v4", "workstyle"),
    ("M19", "拦截遮罩交作业入口删除", "app/src/main/java/com/yuanbao/shortrange/engine/OverlayController.kt",
     "onSubmit", "onSubmitRemoved", "walk"),
    ("M20", "质量探测器自身被绕过", "tools/quality_gate.py",
     "MUTANTS = [", "MUTANTS_DISABLED = [", "workstyle"),
    # ---- ADR-0036 新增探测面：结构升级、权限收起、依赖分批复核、平台分组 ----
    ("M21", "B24 回退到 5 个平级 tab", "app/src/main/java/com/yuanbao/shortrange/ui/NavRouter.kt",
     "enum class Dest { FEED, VAULT, SETTINGS }", "enum class Dest { TODAY, VAULT, APPS, FEED, SETTINGS }", "local"),
    ("M22", "默认首页不再是面板", "app/src/main/java/com/yuanbao/shortrange/ui/NavRouter.kt",
     "val dest: Dest = Dest.FEED", "val dest: Dest = Dest.VAULT", "local"),
    ("M23", "全局状态条被摘掉", "app/src/main/java/com/yuanbao/shortrange/ui/AppShell.kt",
     "SystemStatusBar(store)", "// SystemStatusBar(store)", "walk"),
    ("M24", "应用清单又占回底栏", "app/src/main/java/com/yuanbao/shortrange/ui/AppShell.kt",
     "Detail.APPS -> AppsScreen(", "Detail.APPS -> VaultScreen(", "walk"),
    ("M25", "B25 权限 4/4 不再收起", "app/src/main/java/com/yuanbao/shortrange/ui/PermissionGuideScreen.kt",
     "if (perms.grantedCount == 4)", "if (false)", "walk"),
    ("M26", "setup-python 退回 v5", ".github/workflows/code-scanning.yml",
     "actions/setup-python@v7", "actions/setup-python@v5", "walk"),
    ("M27", "Dependabot 分组策略被删", ".github/dependabot.yml",
     "github-actions-major", "github-actions-single", "workstyle"),
    ("M28", "依赖台账抹掉第一批复核记录", "docs/依赖升级台账.md",
     "第一批已合入", "第一批未合入", "walk"),
    ("M29", "契约守卫自身被改名绕过", "tools/contract_guard.py",
     "def violations", "def violationsOff", "workstyle"),
]

OBLIGATIONS = ["local", "walk", "loop", "workstyle"]


def run_gate(name):
    r = subprocess.run(GATES[name], capture_output=True, text=True, cwd=ROOT, timeout=180)
    return r.returncode != 0, (r.stdout + r.stderr)[-400:]


def mutate_and_probe(m):
    mid, desc, rel, old, new, gate = m
    path = os.path.join(ROOT, rel)
    if not os.path.isfile(path):
        return dict(id=mid, desc=desc, gate=gate, killed=False, stale=True,
                    note="文件不存在", sarif=None)
    src = open(path, encoding="utf-8").read()
    if old not in src:
        return dict(id=mid, desc=desc, gate=gate, killed=False, stale=True,
                    note="变异点未命中（源码已演进，需更新变异体）", sarif=rel)
    backup = src
    killed, out = False, ""
    try:
        open(path, "w", encoding="utf-8").write(src.replace(old, new, 1))
        caught, out = run_gate(gate)
        killed = caught
    finally:
        open(path, "w", encoding="utf-8").write(backup)
    return dict(id=mid, desc=desc, gate=gate, killed=killed, stale=False,
                note=("被 %s 抓到" % gate) if killed else "存活：门禁盲区", sarif=rel)


def baseline_score():
    p = os.path.join(ROOT, "docs/质量探测报告.md")
    if not os.path.isfile(p): return 0
    m = re.search(r"\*\*探测分数：(\d+)/(\d+)\*\*", open(p, encoding="utf-8").read())
    return int(m.group(1)) if m else 0


def write_sarif(results):
    """存活变异体 → GitHub code scanning 告警（upload-sarif 官方契约，v2.1.0）。"""
    rules, res = [], []
    for r in results:
        if r["killed"] or r.get("stale"): continue
        rid = r["id"]
        rules.append({"id": rid, "name": "GateBlindSpot/" + rid,
                      "shortDescription": {"text": "门禁盲区：" + r["desc"]},
                      "fullDescription": {"text": "注入缺陷后 %s 门禁未报错，说明该检查缺少对应断言。" % r["gate"]},
                      "defaultConfiguration": {"level": "warning"},
                      "help": {"text": "补一条可判定断言杀死该变异体，再跑 tools/quality_gate.py。"},
                      "properties": {"tags": ["quality", "mutation", "gate"]}})
        res.append({"ruleId": rid, "level": "warning",
                    "message": {"text": "存活变异体 %s：%s（%s）" % (rid, r["desc"], r["note"])},
                    "locations": [{"physicalLocation": {
                        "artifactLocation": {"uri": r["sarif"] or "WORKSTYLE.md"},
                        "region": {"startLine": 1}}}]})
    sarif = {"$schema": "https://json.schemastore.org/sarif-2.1.0.json",
             "version": "2.1.0",
             "runs": [{"tool": {"driver": {"name": "shortrange-quality-gate",
                                            "semanticVersion": "1.0.0", "rules": rules}},
                       "results": res}]}
    with open(os.path.join(ROOT, "results.sarif"), "w", encoding="utf-8") as f:
        json.dump(sarif, f, ensure_ascii=False, indent=2)
    return len(res)


def write_report(results, score, total, prev):
    lines = ["# 质量探测报告（ADR-0035）", "",
             "> 绿灯证明没踩过已知坑；本报告证明**门禁能不能杀死被注入的缺陷**。",
             "> 存活变异体 = 下一批该补的断言清单。报错越多，这份清单越值钱。", "",
             "**探测分数：%d/%d**（杀死/注入，基线 %d，只升不降）" % (score, total, prev), "",
             "| 变异体 | 注入的缺陷 | 期望门禁 | 结果 |", " --- | --- | --- | --- |"]
    for r in results:
        lines.append("| %s | %s | `%s` | %s |" %
                     (r["id"], r["desc"], r["gate"], "✅ 杀死" if r["killed"] else "⬜ 存活 · 待补断言"))
    lines += ["", "## 存活体处置", ""]
    s = [r for r in results if not r["killed"] and not r.get("stale")]
    stale = [r for r in results if r.get("stale")]
    if s:
        for r in s: lines.append("- %s：%s（%s）→ 补 `%s` 的可判定断言" % (r["id"], r["desc"], r["note"], r["gate"]))
    else:
        lines.append("- 无。本轮注入的缺陷全部被门禁杀死；下一轮继续加入新变异体扩大探测面。")
    if stale:
        lines += ["", "## 过期变异体（探测面缩水，必须更新）", ""]
        for r in stale: lines.append("- %s：%s（%s）" % (r["id"], r["desc"], r["note"]))
    lines += ["", "## 义务清单（收尾前核对）", ""]
    for o in OBLIGATIONS: lines.append("- `%s`：%s" % (o, "已跑" if o in _ran else "⬜ 未跑"))
    lines += ["", "> 生成：`python3 tools/quality_gate.py`；SARIF 同步写入 `results.sarif`，",
              "> 由 `.github/workflows/code-scanning.yml` 上传 GitHub 代码扫描面板。", ""]
    open(os.path.join(ROOT, "docs/质量探测报告.md"), "w", encoding="utf-8").write("\n".join(lines))


_ran = set()

def main():
    check = "--check" in sys.argv
    results = []
    for m in MUTANTS:
        r = mutate_and_probe(m)
        results.append(r)
        _ran.add(r["gate"])
    # 义务旗标：声明的门禁跑齐才允许收尾（完成型义务靠事实判定）
    missing = [o for o in OBLIGATIONS if o not in _ran]
    score, total = sum(1 for r in results if r["killed"]), len(results)
    prev = baseline_score()
    blind = write_sarif(results)
    write_report(results, score, total, prev)
    print("== 质量探测器 ==")
    for r in results:
        st = "KILLED" if r["killed"] else ("STALE" if r.get("stale") else "SURVIVED")
        print("  %-4s %-9s %s" % (r["id"], st, r["desc"]))
    stale = [r for r in results if r.get("stale")]
    print("探测分数：%d/%d（基线 %d）· 存活 %d · 过期 %d · SARIF 告警 %d"
          % (score, total, prev, total - score - len(stale), len(stale), blind))
    if missing:
        print("未完成义务（收尾被拦）：", missing); return 1
    if check and score < prev:
        print("探测分数低于基线，质量回退：%d < %d" % (score, prev)); return 1
    if check and stale:
        print("过期变异体 %d 个 → 探测面缩水，先更新变异点" % len(stale)); return 1
    if check and any(not r["killed"] and not r.get("stale") for r in results):
        print("存活变异体 → 先补断言再说完成"); return 1
    return 0

if __name__ == "__main__":
    sys.exit(main())
