#!/usr/bin/env python3
"""契约守卫（ADR-0035）：读 tools/contracts.json，把「源码应长成的形态」换成退出码。

更妙的一层：普通子串匹配会把**注释里、字符串字面量里出现过**误判成「形态还在」——
把一行代码注释掉、或把变量名改掉，子串仍可能在别处以文本出现，门禁就瞎了。
这里改成「有效代码形态」判定：跳注释行，对 .kt/.py 再剥掉字符串字面量，
只在真正会被执行/被解析的文本里核对 required / absent。
文档与 heredoc 内容用 `"mode": "text"` 保留全文核对。

用法：python3 tools/contract_guard.py     # 违反期望形态则 exit 1
      from contract_guard import violations
"""
import json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CFG = os.path.join(ROOT, "tools", "contracts.json")


def code_view(rel, text):
    """返回「有效代码形态」文本：注释行不算，源码里的字符串字面量内容不算。"""
    strip_literals = rel.endswith((".kt", ".py"))
    out = []
    for line in text.splitlines():
        st = line.strip()
        if st.startswith(("#", "//", "/*", "*", "<!--")):
            continue
        if strip_literals:
            # 顺序要紧：先把字符串字面量替换成空串，再剥行内注释；
            # 否则 URL 里的 // 会被当成注释开头、注释里的代码会被当成有效形态。
            line = re.sub(r'"(?:[^"\\]|\\.)*"', '""', line)
            line = re.sub(r"'(?:[^'\\]|\\.)*'", "''", line)
            line = re.sub(r"//.*$", "", line) if rel.endswith(".kt") else line
            line = re.sub(r"#.*$", "", line) if rel.endswith(".py") else line
        out.append(line)
    return "\n".join(out)


def violations():
    """返回违反期望形态的说明列表；空列表表示契约成立。"""
    cfg = json.load(open(CFG, encoding="utf-8"))
    out = []
    for c in cfg["contracts"]:
        rel, desc = c["file"], c["desc"]
        p = os.path.join(ROOT, rel)
        if not os.path.isfile(p):
            out.append("%s：文件缺失（期望 %s）" % (rel, desc)); continue
        raw = open(p, encoding="utf-8").read()
        t = raw if c.get("mode") == "text" else code_view(rel, raw)  # code / 默认都走有效代码形态
        for tok in c.get("required", []):
            if tok not in t:
                out.append("%s：缺期望形态 `%s`（%s）" % (rel, tok[:70], desc))
        for tok in c.get("absent", []):
            if tok in t:
                out.append("%s：出现非期望形态 `%s`（%s）" % (rel, tok[:70], desc))
    return out


def main():
    v = violations()
    n = len(json.load(open(CFG, encoding="utf-8"))["contracts"])
    print("== 质量契约守卫（有效代码形态判定） ==")
    for x in v: print("  FAIL", x)
    print("结果：%d 条期望形态检查 / %d 条违反" % (n, len(v)))
    return 1 if v else 0

if __name__ == "__main__":
    sys.exit(main())
