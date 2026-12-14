#!/usr/bin/env python3
"""把带 enclosure 的 feeds/release.atom 作为 `release.atom` 挂到最新 Release（ADR-0019/0020）。

不依赖 gh CLI 的 file#label 语法；直接用 REST uploads 端点，同名 asset 先删再传，幂等。
CI 里由 GH_TOKEN（GITHUB_TOKEN）调用；本地 GH_TOKEN=... python3 tools/publish_feed_asset.py 可复现。
"""
import base64, json, os, urllib.request, urllib.error

OWNER, REPO = "zjh1934", "short-range-system-app"
TOKEN = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
HDR = {"Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28"}
if TOKEN:
    HDR["Authorization"] = "Bearer " + TOKEN

def api(method, path, data=None, base="https://api.github.com"):
    req = urllib.request.Request(base + path, data=data, headers=HDR, method=method)
    with urllib.request.urlopen(req, timeout=30) as r:
        return r.status, json.loads(r.read() or b"{}")

def main():
    # 明确用本次发版的 TAG，避免 /releases/latest 在 CI 里尚未切到新 tag 的时序问题
    tag = os.environ.get("TAG", "").strip()
    path = f"/repos/{OWNER}/{REPO}/releases/tags/{tag}" if tag else f"/repos/{OWNER}/{REPO}/releases/latest"
    st, rel = api("GET", path)
    tag, rid = rel["tag_name"], rel["id"]
    print("target release", tag, "id", rid)
    for a in rel.get("assets", []):
        if a["name"] == "release.atom":
            api("DELETE", f"/repos/{OWNER}/{REPO}/releases/assets/{a['id']}")
            print("deleted old release.atom from", tag)
    if os.path.exists("feeds/release.atom"):
        body = open("feeds/release.atom", "rb").read()
    else:
        # 本地工作副本没有该文件时，从仓库 contents API 兜底拉（私有/公开仓同一路径）
        st, d = api("GET", f"/repos/{OWNER}/{REPO}/contents/feeds/release.atom?ref=main")
        body = base64.b64decode(d["content"])

    h = dict(HDR); h["Content-Type"] = "application/atom+xml"
    req = urllib.request.Request(
        f"https://uploads.github.com/repos/{OWNER}/{REPO}/releases/{rid}/assets?name=release.atom",
        data=body, headers=h, method="POST")
    with urllib.request.urlopen(req, timeout=30) as r:
        out = json.loads(r.read())
    print("published", out["name"], out["size"], "->", tag, out["browser_download_url"])

if __name__ == "__main__":
    main()
