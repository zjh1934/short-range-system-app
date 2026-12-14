#!/usr/bin/env python3
"""本地静态自检（替代『改一点→推一次→等 CI→红灯→再推』的往返）。
挡：括号不配平、Compose 常用符号缺 import、SystemTokens 引用未定义、
    Activity/Worker 类名与文件不符、XML 合法性。
不替代 Gradle 编译，但能把之前两种红灯（漏 background import / Set-List 不匹配）拦在推送前。
用法：python3 tools/local_check.py
"""
import os, re, sys, subprocess, xml.dom.minidom as MD

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "app/src/main/java")
errors = []

# 符号 → 必须存在的 import（只列踩过坑和易漏的）
NEED_IMPORT = {
    "verticalScroll(": "androidx.compose.foundation.verticalScroll",
    "rememberScrollState(": "androidx.compose.foundation.rememberScrollState",
    "Modifier.background": "androidx.compose.foundation.background",
    ".clickable": "androidx.compose.foundation.clickable",
    "NavigationBar(": "androidx.compose.material3.*",
    "NavigationBarItem(": "androidx.compose.material3.*",
    "Checkbox(": "androidx.compose.material3.*",
    "ListItem(": "androidx.compose.material3.*",
    "LazyColumn(": "androidx.compose.foundation.lazy.LazyColumn",
    "items(": "androidx.compose.foundation.lazy.items",
    "Arrangement.": "androidx.compose.foundation.layout.*",
    "CoroutineWorker": "androidx.work.CoroutineWorker",
    "OneTimeWorkRequestBuilder": "androidx.work.OneTimeWorkRequestBuilder",
    "RequestBody.Companion.toRequestBody": "okhttp3.RequestBody.Companion.toRequestBody",
}
WILDCARD_OK = lambda imp, need: imp == need or (need.endswith(".*") and imp.startswith(need[:-1]))

kt_files = []
for base, _, fs in os.walk(SRC):
    for f in fs:
        if f.endswith(".kt"): kt_files.append(os.path.join(base, f))

for p in kt_files:
    s = open(p, encoding="utf-8").read()
    rel = os.path.relpath(p, ROOT)
    # 去掉字符串与注释里的花括号再配平
    stripped = re.sub(r"'('|\\.|[^'\\])'", "''", s)   # 先剥 Kotlin 字符字面量（如 '"'），避免干扰字符串剥离
    stripped = re.sub(r'"(?:\\.|[^"\\])*"', '""', stripped)
    stripped = re.sub(r'//[^\n]*', '', stripped)
    stripped = re.sub(r'/\*.*?\*/', '', stripped, flags=re.S)
    if stripped.count("{") != stripped.count("}"):
        errors.append(f"{rel}: 花括号不配平 {stripped.count('{')}/{stripped.count('}')}")
    if stripped.count("(") != stripped.count(")"):
        errors.append(f"{rel}: 圆括号不配平 {stripped.count('(')}/{stripped.count(')')}（挡住 forEach 块误用 }}) 收尾）")
    imps = set(re.findall(r'^import\s+([\w.]+)', s, re.M))
    for sym, need in NEED_IMPORT.items():
        if sym in s and not any(WILDCARD_OK(i, need) for i in imps):
            errors.append(f"{rel}: 用了 {sym} 但缺 import {need}")
    # remember(key) / 变量引用必须先声明再用（挡住本轮 "Unresolved reference tick"）
    lines = s.split("\n")
    decl_line = {}
    for i, line in enumerate(lines):
        for m in re.finditer(r'\b(?:val|var)\s+(\w+)', line):
            decl_line.setdefault(m.group(1), i)
    # Composable 的函数参数也是合法 remember key（如 ShotThumb(name: String) 里 remember(name)）；
    # 只扫 val/var 会把形参误报成「从未声明」，把签名里的参数名一并收进来。
    for line in lines:
        if re.search(r'\bfun\s+\w+\s*\(', line):
            for m in re.finditer(r'\b(\w+)\s*:\s*[\w.<>?,]+', line):
                decl_line.setdefault(m.group(1), 0)
    for i, line in enumerate(lines):
        for m in re.finditer(r'\bremember\(([\w, ]+)\)', line):
            for key in [k.strip() for k in m.group(1).split(",")]:
                if key and key.isidentifier() and key not in ("Unit",):
                    if key not in decl_line: errors.append(f"{rel}:{i+1}: remember key '{key}' 从未声明")
                    elif decl_line[key] > i: errors.append(f"{rel}:{i+1}: remember key '{key}' 在使用之后才声明")
        if re.search(r'arrayOf<Any>\(', line) and ", null" in line:
            errors.append(f"{rel}:{i+1}: arrayOf<Any> 不能含 null，用 arrayOf<Any?>")
    # 顶层声明名与文件名一致（object/class 主声明）
    declared = set(re.findall(r'^(?:object|class|interface|enum class)\s+(\w+)', s, re.M))
    stem = os.path.basename(p)[:-3]
    if declared and stem not in declared:
        errors.append(f"{rel}: 没有任何顶层声明叫 {stem}（有 {','.join(sorted(declared))}）")
    # SystemTokens.X 引用必须已定义
    tokens = open(os.path.join(SRC, "com/yuanbao/shortrange/ui/SystemTokens.kt"), encoding="utf-8").read()
    defined = set(re.findall(r'val\s+(\w+)\s*[:=]', tokens))
    for t in set(re.findall(r'SystemTokens\.(\w+)', s)):
        if t not in defined: errors.append(f"{rel}: SystemTokens.{t} 未定义")

# XML 合法性 + Manifest label
for base, _, fs in os.walk(os.path.join(ROOT, "app/src/main/res")):
    for f in fs:
        if f.endswith(".xml"):
            try: MD.parse(os.path.join(base, f))
            except Exception as e: errors.append(f"{f}: XML 非法 {e}")

# 已知的 Kotlin 类型坑
store = open(os.path.join(SRC, "com/yuanbao/shortrange/data/SyncStore.kt"), encoding="utf-8").read()
if "ActivationGate.of(hasToken(), managedPackages())" in store:
    errors.append("SyncStore: ActivationGate.of 需要 List，managedPackages() 是 Set")

# ADR-0025 架构防回退：返回键、Shizuku Provider、清单回传、宿主不勾选
root = ROOT
def read(p): return open(os.path.join(root, p), encoding="utf-8").read()
shell = read("app/src/main/java/com/yuanbao/shortrange/ui/AppShell.kt")
# ADR-0032：返回键统一由 Activity 层 OnBackPressedCallback 驱动 NavRouter；
# Compose 里不再注册 BackHandler（opt-in 缺失时会被系统旁路，用户实测直接退出）。
_main = read("app/src/main/java/com/yuanbao/shortrange/MainActivity.kt")
if "onBackPressedDispatcher.addCallback" not in _main or "NavRouter.back" not in _main:
    errors.append("MainActivity: 缺官方兼容返回入口 / NavRouter（返回键会直接退出）")
if 'android:enableOnBackInvokedCallback="true"' not in read("app/src/main/AndroidManifest.xml"):
    errors.append("Manifest: 未显式启用 OnBackInvokedCallback")
if 'android:launchMode="singleTask"' not in read("app/src/main/AndroidManifest.xml"):
    errors.append("Manifest: MainActivity 非 singleTask，遮罩拉起会一层压一层")
if "FLAG_ACTIVITY_CLEAR_TOP" not in read("app/src/main/java/com/yuanbao/shortrange/engine/GuardService.kt"):
    errors.append("GuardService: 拉面板缺 CLEAR_TOP，会叠 Activity")
man = read("app/src/main/AndroidManifest.xml")
if "rikka.shizuku.ShizukuProvider" not in man or "${applicationId}.shizuku" not in man:
    errors.append("Manifest: 缺 ShizukuProvider，binder 收不到，授权入口必然接不到")
grad = read("app/build.gradle.kts")
if "dev.rikka.shizuku:api" not in grad or "dev.rikka.shizuku:provider" not in grad:
    errors.append("build.gradle: 缺 Shizuku 官方依赖")
if not os.path.exists(os.path.join(root,"app/src/main/java/com/yuanbao/shortrange/sync/InventoryWorker.kt")):
    errors.append("缺 InventoryWorker：应用清单回传不到沙盒")
if "InventoryWorker.enqueue" not in read("app/src/main/java/com/yuanbao/shortrange/sync/SyncWorker.kt"):
    errors.append("SyncWorker 未自动回传清单")
apps = read("app/src/main/java/com/yuanbao/shortrange/ui/AppsScreen.kt")
if "Checkbox(" in apps or "saveManagedPackages(" in apps:
    errors.append("AppsScreen: 又让宿主勾选/保存名单了（ADR-0025 禁止）")
if "asImageBitmap" not in apps: errors.append("AppsScreen: 未显示真实应用图标")
if "ShizukuBackend.requestPermission()" in read("app/src/main/java/com/yuanbao/shortrange/ui/PermissionGuideScreen.kt"):
    errors.append("PermissionGuideScreen: requestPermission 缺 context 参数")

# ADR-0026 逐屏审查防回退
shell = read("app/src/main/java/com/yuanbao/shortrange/ui/AppShell.kt")
if "snackbarHost" not in shell: errors.append("AppShell: Snackbar 没归 Scaffold，会盖住底栏")
if not any(k in shell for k in ["Icons.Filled.Article", "Icons.Filled.Inventory2"]) \
        or "material-icons-extended" not in read("app/build.gradle.kts"):
    errors.append("AppShell/build.gradle: 又退回 Unicode 占位符图标")
# ADR-0036 / B24：底栏 3 个同层级目的地与全局状态条（旧断言盯的是 5 tab 时代的 Home 图标）
_nav = read("app/src/main/java/com/yuanbao/shortrange/ui/NavRouter.kt")
if "enum class Dest { FEED, VAULT, SETTINGS }" not in _nav or "val dest: Dest = Dest.FEED" not in _nav:
    errors.append("NavRouter: B24 三目的地/默认面板形态被破坏")
if "SystemStatusBar(store)" not in shell or "topBar" not in shell:
    errors.append("AppShell: 全局状态条缺位（状态重新变成一个页面）")
bind = read("app/src/main/java/com/yuanbao/shortrange/ui/BindingScreen.kt")
if "verticalScroll" not in bind: errors.append("BindingScreen: 又退回不可滚动 Column（控件点不到）")
if "bottomBar" not in bind: errors.append("BindingScreen: 缺固定底栏")
for nm in ["TodayScreen","FeedScreen","SubmissionScreen"]:
    t = read("app/src/main/java/com/yuanbao/shortrange/ui/"+nm+".kt")
    if "containerColor = SystemTokens.PrimaryContainer" in t:
        errors.append(nm+": hero 又铺满 PrimaryContainer 大色块")
if "⌂" in shell: errors.append("AppShell: 仍有 Unicode 图标")
small = read("app/src/main/java/com/yuanbao/shortrange/ui/AppsScreen.kt")
if "chunked(3)" not in small: errors.append("AppsScreen: 高权限按钮又挤成一行")
if "SmallAction" in small: errors.append("AppsScreen: 残留 SmallAction 未清理")

# ============ ADR-0027：研究员「假按钮与低质交互」16 条静态审计 ============
# 白名单：token 文件允许 Color(0xFF...) 与 fontSize；细条 4.dp 不在 40–47 范围；
# BackHandler(enabled = true) 是官方推荐的无条件注册，不算硬编码假状态。
UI = os.path.join(SRC, "com/yuanbao/shortrange/ui")
ui_files = [os.path.join(b, f) for b, _, fs in os.walk(UI) for f in fs if f.endswith(".kt")]
AUDIT = [
    (r'onClick\s*=\s*\{\s*\}', "空 onClick 假按钮（审计#1）"),
    (r'Toast\.makeText', "toast 当主反馈（审计#2/#3）"),
    (r'var poll by remember', "伪实时每秒轮询（审计#15）"),
    (r'delay\(1000\); poll\+\+', "伪实时每秒轮询（审计#15）"),
    (r'▾|▴|"›"|⌂|▦', "Unicode/文本当图标（审计#9）"),
    (r'Text\("(?:SYSTEM|NO |APPROVED|REJECTED|BACKEND|HAND)', "英文 eyebrow 当主信息"),
    (r'· HTML', "标题/正文含工程术语 HTML"),
    (r'select\(false, false, true\)', "硬编码后端假状态（审计#5）"),
    (r'catch\s*\{\s*\}', "吞错误（审计#16）"),
    (r'CircularProgressIndicator', "转圈代替骨架（审计#13）"),
    (r'AlertDialog', "成功/结果用阻断弹窗（审计#14）"),
    (r'loadDataWithBaseURL', None),   # 单独在下面判是否受 lastLoaded 保护
]
for fp in ui_files:
    rel = os.path.relpath(fp, ROOT)
    if rel.endswith("SystemTokens.kt"): continue
    raw = open(fp, encoding="utf-8").read()
    # 去注释再审计：KDoc/行注释里讲反模式不算命中
    txt = "\n".join(re.sub(r'//.*$', '', l) for l in raw.split("\n")
                     if not l.strip().startswith("*") and not l.strip().startswith("/*"))
    for pat, msg in AUDIT:
        if msg and re.search(pat, txt): errors.append(f"{rel}: {msg}")
    if "Color(0xFF" in txt: errors.append(f"{rel}: 页面硬编码色值，走 SystemTokens（审计#11）")
    if re.search(r'fontSize\s*=', txt): errors.append(f"{rel}: 字面粉写 fontSize（审计#12）")
    if re.search(r'height\(4[0-7]\.dp\)', txt) and "Button(" in txt:
        errors.append(f"{rel}: 触控目标 <48dp（审计#10/#14）")
    if "enabled = true" in txt.replace("BackHandler(enabled = true)", ""):
        errors.append(f"{rel}: 硬编码 enabled=true 无禁用态（审计#7）")
    if "rememberAppRefresh()" not in txt and ("store.snapshot()" in txt or "readPermissions" in txt):
        errors.append(f"{rel}: 未接事件驱动刷新总线")
# WebView 重载保护
panel = read("app/src/main/java/com/yuanbao/shortrange/ui/PanelScreen.kt")
if "loadDataWithBaseURL" in panel and "lastLoaded" not in panel:
    errors.append("PanelScreen: WebView 会在每次 update 重载（丢滚动位置）")
# 架构防回退
for f in ["app/src/main/java/com/yuanbao/shortrange/ui/SystemScreen.kt",
          "app/src/main/java/com/yuanbao/shortrange/ui/AppPickerScreen.kt"]:
    if os.path.exists(os.path.join(root, f)): errors.append(f + ": 死代码文件又回来了（B8）")
if "RefreshBus.bump" not in read("app/src/main/java/com/yuanbao/shortrange/MainActivity.kt"):
    errors.append("MainActivity: Shizuku 授权回调没接刷新总线")
if "markInventory" not in read("app/src/main/java/com/yuanbao/shortrange/sync/InventoryWorker.kt"):
    errors.append("InventoryWorker: 清单结果没落库，AppsScreen 又会硬编码绿点")
if "cachedSnapshot" not in read("app/src/main/java/com/yuanbao/shortrange/data/SyncStore.kt"):
    errors.append("SyncStore: 快照解析缓存缺失")

# ============ ADR-0030：非 VPN 与到期强杀防回退 ============
import re as _re
_manifest = read("app/src/main/AndroidManifest.xml")
_allkt = ""
for _b, _, _fs in os.walk(SRC):
    for _f in _fs:
        if _f.endswith(".kt"): _allkt += open(os.path.join(_b, _f), encoding="utf-8").read()
if _re.search(r'import\s+android\.net\.VpnService|:\s*VpnService\s*\(|BIND_VPN_SERVICE', _allkt + _manifest):
    errors.append("ADR-0030: 出现 VpnService 实现/绑定，会顶掉宿主常驻的科学上网 VPN")
for _f in ["WindowClock.kt","WindowStore.kt","WindowAlarm.kt","ExpireReceiver.kt","EngineActions.kt"]:
    if not os.path.exists(os.path.join(SRC,"com/yuanbao/shortrange/engine",_f)):
        errors.append("ADR-0030: 缺少 "+_f)
_eng = read("app/src/main/java/com/yuanbao/shortrange/engine/EngineActions.kt")
_se = read("app/src/main/java/com/yuanbao/shortrange/engine/ShizukuExecutor.kt")
_guard = read("app/src/main/java/com/yuanbao/shortrange/engine/GuardService.kt")
_redeem = read("app/src/main/java/com/yuanbao/shortrange/ui/RedeemKeyScreen.kt")
if "settleNow" not in _eng or "onRewardApplied" not in _eng: errors.append("ADR-0030: 到期结算/兑换窗口合并缺失")
if "fun hardBlock(" not in _se or "fun grantWindow(" not in _se or "shellForceStop" not in _se:
    errors.append("ADR-0030: 硬拦截三层或真实强停回落缺失")
if "startExpiryTicker()" not in _guard or "@Volatile var current" not in _guard:
    errors.append("ADR-0030: 1s ticker / 无障碍服务引用缺失")
if "EngineActions.onSnapshot" not in read("app/src/main/java/com/yuanbao/shortrange/sync/SyncWorker.kt"):
    errors.append("ADR-0030: 同步后没编译窗口/排闹钟")
_redeemer = read("app/src/main/java/com/yuanbao/shortrange/engine/RewardRedeemer.kt")
if "RewardRedeemer" not in _redeem or "EngineActions.onRewardApplied" not in _redeemer:
    errors.append("ADR-0030/0031: 兑换页没走统一编排 / 兑换窗口没并入到期结算")
_mp = os.path.join(os.path.dirname(ROOT), "relay", "tools", "manage_packages.py")
if os.path.exists(_mp) and "不在中转仓清单" not in open(_mp, encoding="utf-8").read():
    errors.append("ADR-0030: 包管理脚本放开手搓包名")

# ============ ADR-0031：本轮编译坑防回退（CI 红灯复盘） ============
# 复盘：上轮 CI 报 3 个 Kotlin 编译错误，静态自检没抓到，本段把同类坑变成硬断言。
for _f in ["engine/OverlayController.kt","engine/RewardRedeemer.kt","ui/VaultScreen.kt",
           "ui/RedeemKeyScreen.kt","ui/TodayScreen.kt","ui/AppShell.kt","ui/VaultScreen.kt"]:
    _t = read("app/src/main/java/com/yuanbao/shortrange/" + _f)
    if "TopAppBarDefaults.topBarColors" in _t:
        errors.append(_f + ": topBarColors 不存在，应为 TopAppBarDefaults.topAppBarColors")
_ov = read("app/src/main/java/com/yuanbao/shortrange/engine/OverlayController.kt")
_gate = _ov[_ov.find("cards.take(4).forEach"):_ov.find("val actions")]
if _gate and _gate.rstrip().splitlines()[-1].strip() == "})":
    errors.append("OverlayController: forEach 块误用 }) 收尾（语法错误历史坑）")
_rd = read("app/src/main/java/com/yuanbao/shortrange/engine/RewardRedeemer.kt")
if "InstalledApps.launcherApps(" in _rd or "suspend" in _rd:
    errors.append("RewardRedeemer: 非协程上下文调 suspend 采集（编译错误历史坑）")
if "launcherPackagesNow" not in _rd:
    errors.append("RewardRedeemer: 必须用同步 launcherPackagesNow 取包名候选")
if "fun launcherPackagesNow" not in read("app/src/main/java/com/yuanbao/shortrange/apps/InstalledApps.kt"):
    errors.append("InstalledApps: 同步包名查询缺失")

# ============ ADR-0033：本轮新增 Compose/WorkManager 符号 import 防回退 ============
# 复盘：上轮两处红灯都出在「用了符号但缺 import / 类名不符」，静态自检原先只查踩过坑的旧符号。
# 本轮一次改了 9 个界面与 6 个数据/Worker 文件，把新增符号全列进 NEED_IMPORT 的等价检查。
NEW_SYMBOLS = {
    "rememberLauncherForActivityResult(": "androidx.activity.compose.rememberLauncherForActivityResult",
    "GetMultipleContents": "androidx.activity.result.contract.ActivityResultContracts",
    "LazyRow(": "androidx.compose.foundation.lazy.LazyRow",
    "Dialog(": "androidx.compose.ui.window.Dialog",
    "RoundedCornerShape(": "androidx.compose.foundation.shape.RoundedCornerShape",
    ".clip(": "androidx.compose.ui.draw.clip",
    "asImageBitmap": "androidx.compose.ui.graphics.asImageBitmap",
    "ContentScale": "androidx.compose.ui.layout.ContentScale",
    "BitmapFactory": "android.graphics.BitmapFactory",
    "PeriodicWorkRequestBuilder": "androidx.work.PeriodicWorkRequestBuilder",
    "ExistingPeriodicWorkPolicy": "androidx.work.ExistingPeriodicWorkPolicy",
    "SimpleDateFormat": "java.text.SimpleDateFormat",
    "Uri.parse": "android.net.Uri",
    "Settings.ACTION_": "android.provider.Settings",
    "Intent(action)": "android.content.Intent",
    "LocalContext.current": "androidx.compose.ui.platform.LocalContext",
    "re.findall": "__builtin__",   # 占位，不参与检查
}
for p_, s_ in [(k, v) for k, v in NEW_SYMBOLS.items() if v != "__builtin__"]:
    pass
for _p, _t in [(p, open(p, encoding="utf-8").read()) for p in kt_files]:
    _rel = os.path.relpath(_p, ROOT)
    _imps = set(re.findall(r'^import\s+([\w.]+)', _t, re.M))
    for _sym, _need in NEW_SYMBOLS.items():
        if _need == "__builtin__": continue
        if _sym in _t and not any(WILDCARD_OK(i, _need) for i in _imps):
            errors.append(f"{_rel}: 用了 {_sym} 但缺 import {_need}")
# 本轮结构约束：防止「改一点点」回退
_perm = read("app/src/main/java/com/yuanbao/shortrange/ui/PermissionGuideScreen.kt")
if _perm.count("PermRow(") < 4: errors.append("权限页：4 项权限未收进紧凑行")
_settings = read("app/src/main/java/com/yuanbao/shortrange/ui/SettingsScreen.kt")
for _k in ["定时自动上传", "立即上传日志", "上次上传", "onOpenPanel", "Switch("]:
    if _k not in _settings: errors.append("设置页缺 " + _k)
_sub = read("app/src/main/java/com/yuanbao/shortrange/ui/SubmissionScreen.kt")
for _k in ["GetMultipleContents", "ShotThumb", "onRemove", "Dialog(", "attachShots"]:
    if _k not in _sub: errors.append("提交页缺 " + _k)
_logw = read("app/src/main/java/com/yuanbao/shortrange/sync/LogUploadWorker.kt")
for _k in ["PeriodicWorkRequestBuilder", "manual: Boolean", "markLogUploadAt"]:
    if _k not in _logw: errors.append("日志 Worker 缺 " + _k)

# ============ ADR-0034：布局参数白名单（CI 49238024008 红灯复盘） ============
# 复盘：FeedScreen.kt 给 Column 写了 horizontalArrangement（Column 只有 verticalArrangement），
# 连带一串「@Composable invocations can only happen from...」连锁报错。物理门禁该在推送前拦住。
def _call_args(text, start, name):
    """从 name( 起按括号配平取出调用参数区；只检查参数区，避免把后续嵌套 Row 误判成 Column 参数。"""
    i = text.find(name + "(", start)
    if i < 0: return None
    j = i + len(name); depth = 0
    while j < len(text):
        if text[j] == "(": depth += 1
        elif text[j] == ")":
            depth -= 1
            if depth == 0: return text[i:j + 1]
        j += 1
    return text[i:]
for _p, _t in [(p, open(p, encoding="utf-8").read()) for p in kt_files]:
    _pos = 0
    while True:
        _a = _call_args(_t, _pos, "Column")
        if _a is None: break
        _pos = _t.find("Column(", _pos) + 7
        if "horizontalArrangement" in _a:
            errors.append(os.path.relpath(_p, ROOT) + ": Column 参数区出现 horizontalArrangement（应为 verticalArrangement）")
    _pos = 0
    while True:
        _a = _call_args(_t, _pos, "Row")
        if _a is None: break
        _pos = _t.find("Row(", _pos) + 4
        if "verticalArrangement" in _a:
            errors.append(os.path.relpath(_p, ROOT) + ": Row 参数区出现 verticalArrangement（应为 horizontalArrangement）")

# ============ ADR-0032：同包重名坑防回退（CI 红灯复盘） ============
# 复盘：AppShell.kt 仍留 private enum class Dest，与 NavRouter.kt 的 public Dest 同包重名，
# 导致「private-in-file 参数类型暴露」一串编译错误。跨文件同名类型在这一层就该被发现。
# 只查「同包 + 顶层」类型：object 内嵌套的 enum class State 各有作用域，不算重名。
_all_enum = {}
for _b, _, _fs in os.walk(os.path.join(SRC, "com/yuanbao/shortrange")):
    for _f in _fs:
        if not _f.endswith(".kt"): continue
        _t = open(os.path.join(_b, _f), encoding="utf-8").read()
        for _m in re.finditer(r'(?m)^(?:private\s+|public\s+)?enum\s+class\s+(\w+)', _t):
            _key = (os.path.relpath(_b, SRC), _m.group(1))
            _all_enum.setdefault(_key, []).append(os.path.relpath(os.path.join(_b, _f), ROOT))
for (_pkg, _name), _files in _all_enum.items():
    if len(_files) > 1:
        errors.append("同包顶层同名 enum %s.%s 出现在 %s（会导致 Redeclaration / private-in-file）"
                      % (_pkg, _name, _files))

# ============ ADR-0028：执行端闭环防回退 ============
guard = read("app/src/main/java/com/yuanbao/shortrange/engine/GuardService.kt")
hand = read("app/src/main/java/com/yuanbao/shortrange/engine/HandPolicy.kt")
syncw = read("app/src/main/java/com/yuanbao/shortrange/sync/SyncWorker.kt")
gate = read("app/src/main/java/com/yuanbao/shortrange/verify/UnlockGate.kt")
if "HandPolicy.decide(" not in guard: errors.append("GuardService: 又退回 Enforcer，hand.rules 放行窗口不会生效")
if "if (p in managed) return Verdict.Block" not in hand: errors.append("HandPolicy: 受管名单默认拦截语义丢失")
if "managed.isEmpty()" not in hand: errors.append("HandPolicy: 名单为空绝不拦的闸门丢失")
if "r.snapshot.hand.rules.flatMap" not in syncw: errors.append("SyncWorker: 名单镜像漏了放行规则涉及的包")
if "store.markVerified(u.id" in gate: errors.append("UnlockGate: 又出现双重写库")
# 沙盒里若中转仓工具在，跑一次端到端闭环模拟（CI 上不存在则跳过）
loop = os.path.join(os.path.dirname(ROOT), "relay", "tools", "loop_check.py")
if os.path.exists(loop):
    import subprocess as _sp
    r = _sp.run([sys.executable, loop], capture_output=True, text=True)
    if r.returncode != 0: errors.append("闭环模拟未全绿：" + (r.stdout + r.stderr).strip().splitlines()[-1][:120])
    print("闭环模拟：", r.stdout.strip().splitlines()[-1] if r.stdout.strip() else "无输出")
# ADR-0035 契约段：与其余三个物理门禁共用同一份「期望形态」真相
_cg = os.path.join(ROOT, "tools", "contract_guard.py")
_r = subprocess.run([sys.executable, _cg], capture_output=True, text=True)
if _r.returncode != 0:
    for _l in (_r.stdout + _r.stderr).splitlines():
        if "FAIL" in _l: errors.append("质量契约：" + _l.strip()[6:])
print("本地自检：", len(kt_files), "个 kt 文件 + 16 条假按钮审计 + 闭环模拟 + 非VPN/到期强杀防回退 + 质量契约")
if errors:
    print("FAIL")
    for e in errors: print(" -", e)
    sys.exit(1)
print("OK：括号/import/token/XML/类型坑 全过，可一次推送")
