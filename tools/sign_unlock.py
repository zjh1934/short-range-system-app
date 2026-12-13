#!/usr/bin/env python3
"""签发解锁指令（系统侧本地工具，私钥不入库、不交付）。

用法：
  python3 tools/sign_unlock.py \
    --key /data/workspace/short-range-system/signing/unlock_ed25519_private.bin \
    --id unlock-001 --task-id task-001 --packages com.a,com.b \
    --until "2026-12-14T21:30:00+08:00" --nonce "<随机16字节hex>" \
    --device-hash "<APP诊断页显示的deviceHash，可留空>"

输出可直接追加到私有仓 state.json 的 unlocks[]；签发后按《指令写入规范》
version+1、写 reviews[]/decisions/ 归档。规范化串必须与
app/src/main/java/.../verify/SignatureVerifier.kt 的 canonical() 一致。
"""
import argparse, base64, json, sys
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey

def canonical(id, task, packages, until, nonce, device):
    return "|".join([id, task, ",".join(sorted(packages)), until, nonce, device])

def main():
    ap = argparse.ArgumentParser()
    for k in ["key","id","task-id","packages","until","nonce","device-hash"]:
        ap.add_argument("--"+k, required=(k=="key"), default="" if k!="key" else None)
    a = ap.parse_args()
    priv = Ed25519PrivateKey.from_private_bytes(open(a.key,"rb").read())
    pkgs = [x.strip() for x in a.packages.split(",") if x.strip()]
    payload = canonical(a.id, getattr(a,"task_id"), pkgs, a.until, a.nonce, getattr(a,"device_hash"))
    sig = base64.b64encode(priv.sign(payload.encode())).decode()
    out = {"id":a.id,"task_id":getattr(a,"task_id"),"packages":pkgs,
           "until":a.until,"nonce":a.nonce,"deviceHash":getattr(a,"device_hash"),"sig":sig}
    print("canonical:", payload)
    print(json.dumps(out, ensure_ascii=False, indent=2))
    print("\n# 把上面对象追加到 state.json 的 unlocks[]，然后 version+1 一次 commit；私钥不要离开 workspace。")

if __name__ == "__main__":
    main()
