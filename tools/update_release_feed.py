#!/usr/bin/env python3
"""从公开仓的 Releases 生成带 APK <link rel="enclosure"> 的 Atom 订阅源。

产物 feeds/release.atom 通过 raw.githubusercontent.com 公开可读，无需登录、无需 token。
CI 每次发版后调用；本地也可 `GH_TOKEN=... python3 tools/update_release_feed.py` 复现。
"""
import json, os, sys, urllib.request, html
from datetime import datetime, timezone

OWNER, REPO = "zjh1934", "short-range-system-app"
ASSET = "short-range-system.apk"
LATEST_URL = f"https://github.com/{OWNER}/{REPO}/releases/latest/download/{ASSET}"
FEED_ID = f"tag:github.com,2008:https://github.com/{OWNER}/{REPO}/releases"
OUT = "feeds/release.atom"
OUT_PAGES = "docs/feeds/release.atom"
MAX_ITEMS = 20

def api(path):
    h = {"Accept": "application/vnd.github+json", "User-Agent": "short-range-feed-generator"}
    if os.environ.get("GH_TOKEN"):
        h["Authorization"] = "Bearer " + os.environ["GH_TOKEN"]
    with urllib.request.urlopen(urllib.request.Request(
        "https://api.github.com" + path, headers=h)) as r:
        return json.loads(r.read() or b"{}")

def esc(s): return html.escape(str(s), quote=True)

def main():
    releases = api(f"/repos/{OWNER}/{REPO}/releases?per_page={MAX_ITEMS}")
    if not isinstance(releases, list): releases = []
    now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    updated = releases[0]["published_at"] if releases else now
    lines = [
        '<?xml version="1.0" encoding="UTF-8"?>',
        '<feed xmlns="http://www.w3.org/2005/Atom">',
        f'  <id>{FEED_ID}</id>',
        f'  <title>短距离系统 · 安装包更新</title>',
        f'  <subtitle>固定签名 Release APK，每个条目附可直接下载的附件直链</subtitle>',
        f'  <link type="text/html" rel="alternate" href="https://github.com/{OWNER}/{REPO}/releases"/>',
        f'  <link type="application/atom+xml" rel="self" href="https://raw.githubusercontent.com/{OWNER}/{REPO}/main/{OUT}"/>',
        f'  <updated>{updated}</updated>',
        f'  <author><name>短距离系统 CI</name></author>',
    ]
    for r in releases:
        tag = r.get("tag_name", "")
        assets = {a["name"]: a for a in r.get("assets", [])}
        apk = assets.get(ASSET)
        if apk:
            apk_url = apk["browser_download_url"]
            size = apk.get("size", 0)
        else:
            apk_url, size = LATEST_URL, 0
        title = r.get("name") or tag
        body = r.get("body") or ""
        published = r.get("published_at") or now
        lines += [
            '  <entry>',
            f'    <id>tag:github.com,2008:https://github.com/{OWNER}/{REPO}/releases/tag/{esc(tag)}</id>',
            f'    <title>{esc(title)}</title>',
            f'    <updated>{published}</updated>',
            f'    <published>{published}</published>',
            f'    <link type="text/html" rel="alternate" href="{esc(r.get("html_url", ""))}"/>',
            f'    <link type="application/vnd.android.package-archive" rel="enclosure" '
                f'href="{esc(apk_url)}" length="{size}" title="{esc(ASSET)}"/>',
            '    <content type="html">' + esc(
                f'<p>安装包直链：<a href="{apk_url}">{ASSET}</a></p>'
                f'<p>永远最新：<a href="{LATEST_URL}">{LATEST_URL}</a></p>'
                f'<pre>{body[:4000]}</pre>') + '</content>',
            '  </entry>',
        ]
    lines += ['</feed>', '']
    os.makedirs("feeds", exist_ok=True)
    os.makedirs("docs/feeds", exist_ok=True)
    text = "\n".join(lines)
    old = open(OUT, encoding="utf-8").read() if os.path.exists(OUT) else ""
    if old == text:
        print("feed unchanged")
        return 0
    open(OUT, "w", encoding="utf-8").write(text)
    print(f"feed written: {len(releases)} entries -> {OUT}")
    # GitHub Pages 副本：CI 与订阅器之间不再经过 jsDelivr 缓存（ADR-0019）
    try:
        with open(OUT_PAGES, "w", encoding="utf-8") as fp: fp.write(text)
        print(f"pages mirror written -> {OUT_PAGES}")
    except OSError as e:
        print("pages mirror skipped:", e)
    return 0

if __name__ == "__main__":
    sys.exit(main())
