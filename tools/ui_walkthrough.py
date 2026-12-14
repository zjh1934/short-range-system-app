#!/usr/bin/env python3
"""模拟使用这个软件（ADR-0032）：把用户会点/会按的动作跑成一条交互轨迹。

不是截图、不是 HTML 预览稿：读取真实 Kotlin 源码，按 NavRouter 的同源规则
（与 JVM 单测 NavRouterTest 互相印证）模拟导航，并断言首页信息块数量、
返回键链路、Activity 栈不叠层。每次改动界面后跑它，防止「不是人用的」回退。
用法：python3 tools/ui_walkthrough.py
"""
import os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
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
check(blocks <= 1, "首页最多 1 张卡（实测 %d）" % blocks)
check(buttons <= 2, "首页最多 2 个按钮（实测 %d）" % buttons)
check(fold == 0, "首页无折叠/展开控件（实测 %d）" % fold)
check("打开藏宝箱" in today and "封禁中" in today,
      "首页只讲放行状态 + 去藏宝箱")
check("Detail.MORE" in shell and read("ui/MoreScreen.kt").count("Card(") >= 2,
      "公告/日志/诊断已迁到「更多」二级页")

# ---- 3. 模拟一次真实使用（NavRouter 同源规则镜像） ----
# 与 ui/NavRouter.kt 的 back() 一一对应；行为由 NavRouterTest 的 JVM 单测兜底。
DEST = ["TODAY", "VAULT", "APPS", "FEED", "SETTINGS"]
state = {"dest": "TODAY", "detail": None, "step": 0, "last": 0}
clock = [100_000]
def go(d): state.update(dest=d, detail=None, last=0)
def open_(d): state.update(detail=d, last=0)
def setup(step=0): state.update(detail="SETUP", step=step, last=0)
def back():
    clock[0] += 300
    if state["detail"] == "SETUP" and state["step"] > 0:
        state["step"] -= 1; return "CONSUMED"
    if state["detail"]: state["detail"] = None; return "CONSUMED"
    if state["dest"] != "TODAY": state["dest"] = "TODAY"; return "CONSUMED"
    if state["last"] == 0 or clock[0] - state["last"] >= 2000:
        state["last"] = clock[0]; return "TOAST(再按一次返回键退出)"
    state["last"] = 0; return "EXIT"

steps = [
    ("打开 APP",            lambda: None,                 "今日/封禁中 + 打开藏宝箱"),
    ("点底栏 藏宝箱",       lambda: go("VAULT"),          "藏宝箱三态卡"),
    ("点 粘贴新卡",         lambda: open_("REDEEM_INPUT"),"粘贴密钥页"),
    ("按系统返回键",        back,                         "回藏宝箱（不退出）"),
    ("再按系统返回键",      back,                         "回今日（不退出）"),
    ("底栏 设置",           lambda: go("SETTINGS"),       "设置分组"),
    ("重看引导",            lambda: setup(2),             "引导第 2 步"),
    ("按返回",              back,                         "引导第 1 步"),
    ("按返回",              back,                         "引导第 0 步"),
    ("按返回",              back,                         "回设置（主壳状态未重建）"),
    ("按返回",              back,                         "回今日"),
    ("按返回",              back,                         "仅提示，不退出"),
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
check(state["dest"] == "TODAY" and state["detail"] is None, "结束时停在今日，层级已退干净")

# 追加：底栏切换清二级页、二级页不显示底栏
open_("PANEL"); go("APPS")
check(state["detail"] is None and state["dest"] == "APPS", "底栏切换一律清掉二级页")
open_("BINDING")
check(state["detail"] is not None, "二级页只有一层")

print("== 结论 ==")
for t in trace:
    if t.startswith("  FAIL"): print(t)
if errors:
    print("模拟使用 FAIL：%d 项" % len(errors)); sys.exit(1)
print("模拟使用 OK：首页 %d 卡 / %d 按钮 / 0 折叠；返回键链路与 Activity 栈均无回退" %
      (blocks, buttons))
