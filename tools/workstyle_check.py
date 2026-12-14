#!/usr/bin/env python3
"""把 WORKSTYLE.md 的可判定条款换成退出码（「声称不算事实」）。

开工 / 推送前跑：python3 tools/workstyle_check.py
失败即门禁红，不许用自然语言「我做到了」代替。
"""
import os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
def rd(p): return open(os.path.join(ROOT, p), encoding="utf-8").read()
def exists(p): return os.path.isfile(os.path.join(ROOT, p)) and os.path.getsize(os.path.join(ROOT, p)) > 0

errors, passed = [], []
def ck(cond, label):
    (passed if cond else errors).append(label)

# 条款 1 / 3 / 8：顶层宪章存在、开工必读、补上下文条款在位
ck(exists("WORKSTYLE.md"), "WORKSTYLE.md 顶层宪章在位")
ws = rd("WORKSTYLE.md") if exists("WORKSTYLE.md") else ""
ck("每一步都妙" in ws and "结构判断先行" in ws and "上下文卫生" in ws,
   "宪章含结构判断 / 上下文卫生 / 每一步都妙")
ag = rd("AGENTS.md")
ck("WORKSTYLE.md" in ag, "AGENTS.md 开工必读引用宪章（跨会话强制重读）")
ck("补上下文" in ag or "补资料" in ag, "AGENTS.md 含中途补上下文条款")

# 条款 1 / 2 / 6：本轮 ADR 的结构判断、依据、欠账登记
adr = rd("docs/adr/0034-每一步都妙-工作宪章与上下文卫生.md") \
    if exists("docs/adr/0034-每一步都妙-工作宪章与上下文卫生.md") else ""
ck("更妙在哪" in adr or "结构判断" in adr, "本轮 ADR 含「更妙在哪 / 结构判断」段")
ck("依据" in adr and ("2026" in adr or "官方" in adr), "本轮 ADR 含依据与一手来源（点子已上网核验）")
ck("⬜ B" in adr or "欠账" in adr, "本轮 ADR 登记未完成欠账，不假装完成")

# 条款 3 / 7：工程文件本轮同步维护
for f, key in [("STATE.md", "ADR-0034"), ("CHANGELOG.md", "ADR-0034"),
               ("MEMORY.md", "ADR-0034"), ("DECISIONS.md", "0034"),
               ("docs/功能总账与路线图.md", "0034")]:
    ck(exists(f) and key in rd(f), f + " 本轮已维护")
ck("⬜ B" in rd("docs/功能总账与路线图.md"), "功能总账保留欠账行（只信退出码）")

# 条款 3：原始日志 / 大段中间产物不入库
junk = []
for base, dirs, fs in os.walk(ROOT):
    dirs[:] = [d for d in dirs if d not in (".git", ".gradle", "build", "__pycache__")]
    for f in fs:
        if f.endswith((".log", ".hprof", ".apk", ".zip", ".p12", ".bin")):
            junk.append(os.path.relpath(os.path.join(base, f), ROOT))
ck(not junk, "仓库无原始日志 / 中间产物入库（实际：%s）" % (junk[:5] or "无"))

# 条款 5：一轮改够（本轮 ADR 改动清单 ≥8 个具体文件引用）
files = set(re.findall(r'`([\w./-]+\.(?:kt|py|md|yml|xml))`', adr))
ck(len(files) >= 8, "本轮改动清单 ≥8 个具体文件（实际 %d）" % len(files))

print("== 工作宪章门禁 ==")
for p in passed: print("  PASS", p)
for e in errors: print("  FAIL", e)
print("结果：%d PASS / %d FAIL" % (len(passed), len(errors)))
sys.exit(1 if errors else 0)
