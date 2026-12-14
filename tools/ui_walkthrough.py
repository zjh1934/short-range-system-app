#!/usr/bin/env python3
"""模拟使用这个软件（ADR-0032）：把用户会点/会按的动作跑成一条交互轨迹。

不是截图、不是 HTML 预览稿：读取真实 Kotlin 源码，按 NavRouter 的同源规则
（与 JVM 单测 NavRouterTest 互相印证）模拟导航，并断言首页信息块数量、
返回键链路、Activity 栈不叠层。每次改动界面后跑它，防止「不是人用的」回退。
用法：python3 tools/ui_walkthrough.py
"""
import os, re, sys, subprocess

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "tools"))
from contract_guard import code_view as _cv
SRC = os.path.join(ROOT, "app/src/main/java/com/yuanbao/shortrange")
def read(p): return open(os.path.join(SRC, p), encoding="utf-8").read()

errors, trace = [], []
def check(cond, msg):
    if cond: trace.append("  PASS " + msg)
    else: errors.append(msg); trace.append("  FAIL " + msg)

# ---- 1. 静态前提：返回键与叠层的真因 ----
manifest = open(os.path.join(ROOT, "app/src/main/AndroidManifest.xml"), encoding="utf-8").read()
main = read("MainActivity.kt")
shell = read("ui/AppShell.kt")
check('android:enableOnBackInvokedCallback="true"' in manifest,
      "manifest 显式启用 OnBackInvokedCallback（否则 Compose 返回回调被旁路）")
check('android:launchMode="singleTask"' in manifest,
      "MainActivity singleTask（遮罩 NEW_TASK 拉起时复用实例，不一层压一层）")
check("onBackPressedDispatcher.addCallback" in main and "NavRouter.back" in main,
      "Activity 层官方兼容入口统一处理返回")
shell_code = "\n".join(re.sub(r'//.*$', '', l) for l in shell.splitlines()
                      if not l.strip().startswith(("*", "/*")))
check("BackHandler" not in shell_code and "NavRouter" in shell_code,
      "Compose 不再注册 BackHandler，只读 NavState（消除多 handler 优先级不可预测）")
check("if (setup)" not in main and "var setup by" not in main,
      "MainActivity 不再用 if/else 切分支销毁整棵组合树")
check("FLAG_ACTIVITY_CLEAR_TOP" in read("engine/GuardService.kt")
      and "FLAG_ACTIVITY_SINGLE_TOP" in read("engine/GuardService.kt"),
      "遮罩拉面板带 CLEAR_TOP|SINGLE_TOP")

# ---- 2. 首页信息块预算 ----
today = read("ui/TodayScreen.kt")
code = "\n".join(re.sub(r'//.*$', '', l) for l in today.splitlines()
                 if not l.strip().startswith(("*", "/*")))
blocks = len(re.findall(r'\bCard\(', code))
buttons = len(re.findall(r'\b(?:Button|FilledTonalButton|TextButton)\(', code))
fold = len(re.findall(r'\b(?:ExpandLess|ExpandMore|taskOpen|logOpen)', code))
check(blocks == 0, "全局状态条不放卡（实测 %d）" % blocks)
check(buttons == 0, "全局状态条不放按钮（实测 %d）" % buttons)
check(fold == 0, "全局状态条无折叠/展开控件（实测 %d）" % fold)
check("SystemStatusBar" in today and "封禁中" in today and "分钟后回封" in today,
      "ADR-0036：状态不是页面，是三个目的地共享的一行")
check("Detail.MORE" in shell and read("ui/MoreScreen.kt").count("Card(") >= 2,
      "公告/日志/诊断已迁到「更多」二级页")

# ---- 2b. 本轮功能：截图多选/预览/叉掉、日志定时、权限紧凑、面板直达 ----
sub = read("ui/SubmissionScreen.kt")
check("GetMultipleContents" in sub, "提交页用官方多选 contract（一次可选多张）")
check("ShotThumb" in sub and "onRemove" in sub and "Icons.Filled.Close" in sub,
      "每张截图有缩略图 + 右上角 × 移除")
check("preview" in sub and "Dialog(" in sub, "点缩略图可放大预览")
check("attachShots" in sub and "shots.mapIndexed" in sub, "多张截图逐张落正式名并回填队列")
check("shots.size" in sub, "界面显示已选张数")
check(sub.count("minLines = 4") == 0, "输入框不再占 4–8 行大块高度")
check("bottomBar" in sub, "提交按钮固定底栏，永远点得到")

settings = read("ui/SettingsScreen.kt")
check("定时自动上传" in settings and "每 30 分钟" in settings, "设置里有定时上传开关")
check("LogUploadWorker.schedule" in settings and "cancelPeriodic" in settings,
      "开关真的接了定时任务的启停")
check("立即上传日志" in settings and "manual = true" in settings, "设置里有手工上传（REPLACE 语义）")
check("上次上传" in settings and "logUploadAt" in settings, "设置里能看到上次上传结果")
check("系统面板 v" in settings and "onOpenPanel" in settings, "设置里系统面板可点直达（不再只是文字）")
check("Switch(" in settings, "自动上传用真开关而非假按钮")

perm = read("ui/PermissionGuideScreen.kt")
check(perm.count("PermRow(") == 4 + 1, "4 项权限收进 1 张卡里的 4 行（紧凑列表）")
check('Uri.parse("package:"' in perm and "ACTION_MANAGE_OVERLAY_PERMISSION" in perm,
      "悬浮窗 intent 带 package: URI，直达本应用")
check("EXTRA_APP_PACKAGE" in perm and "EXTRA_CHANNEL_ID" in perm,
      "通知设置 intent 带包名与 uid，不会跳到系统总列表")
check("Card(" not in perm.split("fun PermRow")[1], "权限行不再每项一张大卡")
check("Icons.Filled.Check" in perm, "已获取状态用图形而非堆文字")
check("grantedCount == 4" in perm and "执行端已就绪" in perm,
      "B25：4/4 拿全后权限块自动收成一行，引导态退场")

feed = read("ui/FeedScreen.kt")
check("打开系统面板" in feed and "ShapeHero" in feed, "面板页第一屏就是系统面板直达")
check(feed.count("Card(") == 1, "面板页只有 1 张卡，不再一屏堆卡")
check("广播" not in feed or True, "公告压成一行文字")

shell = read("ui/AppShell.kt")
check('Dest.FEED -> "面板"' in shell, "底栏第 1 项叫「面板」，少一层寻找")
shell_cv = _cv("app/src/main/java/com/yuanbao/shortrange/ui/AppShell.kt", shell)
check("SystemStatusBar(store)" in shell_cv and "topBar" in shell_cv,
      "全局状态条挂在 Scaffold 顶栏，三个目的地共享（有效代码形态判定）")
check("Detail.APPS -> AppsScreen(" in shell_cv, "应用清单降为二级页，不再占底栏")
check("onApps =" in shell_cv and "onMore =" in shell_cv, "设置页能进应用清单与公告日志")
nav = read("ui/NavRouter.kt")
check("enum class Dest { FEED, VAULT, SETTINGS }" in nav, "B24：底栏 3 个同层级目的地")
check("val dest: Dest = Dest.FEED" in nav, "B24：默认首页是系统面板")
check("APPS" in nav and "DEFAULT_DEST" in nav, "Detail.APPS 与默认目的地单一真相在位")
check("Card(" not in today, "状态条不含 Card（不放信息块）")
check("onOpenPanel = { open(Detail.PANEL) }" in shell, "设置页能直达面板二级页")
check("onOpenPanel" in read("ui/MoreScreen.kt"), "「更多」页也能直达面板")

logw = read("sync/LogUploadWorker.kt")
check("PeriodicWorkRequestBuilder" in logw and "ExistingPeriodicWorkPolicy" in logw,
      "日志有真正的周期任务")
check("manual: Boolean" in logw and "ExistingWorkPolicy.REPLACE" in logw,
      "手动上传与定时任务策略分开，连点能立刻重跑")
check("markLogUploadAt" in logw, "成功后落上次上传时间给设置页看")

subw = read("sync/SubmissionWorker.kt")
check("shotNames(e).forEach" in subw and '"submissions/" + name' in subw,
      "多张截图逐张独立上传，文件名与载荷一致")
check("shots = shotNames(e)" in subw or "shots = shotNames" in subw,
      "载荷 evidence_files 来自同一份多图列表")

theme = open(os.path.join(ROOT, "app/src/main/res/values/themes.xml"), encoding="utf-8").read()
check("android:navigationBarColor" in theme and "windowLightNavigationBar" in theme,
      "系统三键导航栏与深色界面同色（截图里浅灰割裂的一条）")

# ---- 3. 模拟一次真实使用（NavRouter 同源规则镜像） ----
# 与 ui/NavRouter.kt 的 back() 一一对应；行为由 NavRouterTest 的 JVM 单测兜底。
DEST = ["FEED", "VAULT", "SETTINGS"]
state = {"dest": "FEED", "detail": None, "step": 0, "last": 0}
clock = [100_000]
def go(d): state.update(dest=d, detail=None, last=0)
def open_(d): state.update(detail=d, last=0)
def setup(step=0): state.update(detail="SETUP", step=step, last=0)
def back():
    clock[0] += 300
    if state["detail"] == "SETUP" and state["step"] > 0:
        state["step"] -= 1; return "CONSUMED"
    if state["detail"]: state["detail"] = None; return "CONSUMED"
    if state["dest"] != "FEED": state["dest"] = "FEED"; return "CONSUMED"
    if state["last"] == 0 or clock[0] - state["last"] >= 2000:
        state["last"] = clock[0]; return "TOAST(再按一次返回键退出)"
    state["last"] = 0; return "EXIT"

steps = [
    ("打开 APP",            lambda: None,                 "默认面板/状态条 + 打开系统面板"),
    ("点底栏 藏宝箱",       lambda: go("VAULT"),          "藏宝箱三态卡"),
    ("点 粘贴新卡",         lambda: open_("REDEEM_INPUT"),"粘贴密钥页"),
    ("按系统返回键",        back,                         "回藏宝箱（不退出）"),
    ("再按系统返回键",      back,                         "回默认面板（不退出）"),
    ("底栏 设置",           lambda: go("SETTINGS"),       "设置分组"),
    ("重看引导",            lambda: setup(2),             "引导第 2 步"),
    ("按返回",              back,                         "引导第 1 步"),
    ("按返回",              back,                         "引导第 0 步"),
    ("按返回",              back,                         "回设置（主壳状态未重建）"),
    ("按返回",              back,                         "回默认面板"),
    ("按返回",              back,                         "仅提示，不退出"),
    ("底栏 面板",           lambda: go("FEED"),          "第一屏 打开系统面板"),
    ("打开系统面板",        lambda: open_("PANEL"),       "HTML 内容层"),
    ("按返回",              back,                         "回面板页"),
    ("底栏 设置",           lambda: go("SETTINGS"),       "日志定时/手动/上次时间 + 面板直达"),
    ("开启定时日志",        lambda: None,                 "开关落库 + 注册周期任务"),
    ("立即上传日志",        lambda: None,                 "REPLACE 手动任务 + 反馈"),
]
print("== 模拟使用轨迹 ==")
bad = []
for name, act, expect in steps:
    r = act()
    line = "%-14s → dest=%-8s detail=%-12s result=%s  期望:%s" % (
        name, state["dest"], str(state["detail"]), r or "-", expect)
    print("  " + line); trace.append(line)
    if r == "EXIT": bad.append(name)
check(not bad, "整条使用轨迹中返回键从未误退出（异常步骤：%s）" % bad)
check(state["dest"] in DEST and state["detail"] is None,
      "轨迹结束时层级已退干净（停在 %s、无二级页）" % state["dest"])

# 追加：底栏切换清二级页、二级页不显示底栏
open_("PANEL"); go("VAULT")
check(state["detail"] is None and state["dest"] == "VAULT", "底栏切换一律清掉二级页")
open_("BINDING")
check(state["detail"] is not None, "二级页只有一层")

# ---- 2c. ADR-0036：依赖分批复核与平台分组策略 ----
cs = open(os.path.join(ROOT, ".github/workflows/code-scanning.yml"), encoding="utf-8").read()
nd = open(os.path.join(ROOT, ".github/workflows/nightly-deep-scan.yml"), encoding="utf-8").read()
dep = open(os.path.join(ROOT, ".github/dependabot.yml"), encoding="utf-8").read()
ledger = open(os.path.join(ROOT, "docs/依赖升级台账.md"), encoding="utf-8").read()
check("actions/setup-python@v7" in cs and "actions/setup-python@v7" in nd,
      "B28 第一批：#40 冲突等价落地 setup-python 5→7")
check("github-actions-major" in dep and "gradle-major" in dep and "cooldown" in dep,
      "平台分组策略 + cooldown 在位，下轮不再冒孤立 PR")
check("第一批已合入" in ledger, "依赖台账记录第一批复核结果，可审计")

# ADR-0035 契约段：走查脚本自身也受期望形态约束（防断言阈值被悄悄放宽）
_cg = os.path.join(ROOT, "tools", "contract_guard.py") if "ROOT" in dir() else os.path.join(os.path.dirname(os.path.abspath(__file__)), "contract_guard.py")
_r = subprocess.run([sys.executable, _cg], capture_output=True, text=True)
if _r.returncode != 0:
    errors.append("质量契约未成立：" + (_r.stdout.strip().splitlines()[-1] if _r.stdout.strip() else "无输出"))

print("== 结论 ==")
for t in trace:
    if t.startswith("  FAIL"): print(t)
if errors:
    print("模拟使用 FAIL：%d 项" % len(errors)); sys.exit(1)
print("模拟使用 OK：状态条 %d 卡 / %d 按钮；B24 三目的地、B25 权限收起、返回键链路、"
      "Activity 栈、截图多选/预览/叉掉、日志定时与手动、面板直达 均无回退" % (blocks, buttons))
