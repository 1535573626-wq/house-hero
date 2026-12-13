#!/usr/bin/env python3
"""
批量预生成 House Hero 污渍模型（4 种污渍 × 4 个形态）并放入 APK assets。

用法：
    python3 scripts/generate_tripo_assets.py

环境：
    TRIPO_API_TOKEN   - Tripo API Key（也可以写在 /tmp/tripo_token.txt）
    TRIPO_REGION      - ov（海外）或 cn（国内，默认）

说明：
    1. 在当前机器能访问 Tripo API 时运行。
    2. 生成 16 个污渍 GLB 到 app/src/main/assets/tripo/。
    3. 文件名与 StainType.variantAssetNames() 对应。
    4. 下次构建 APK 时这些模型会作为预置资源自动加载，游戏中随机散落不同形态。
"""

import json
import os
import sys
import time
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS_DIR = ROOT / "app" / "src" / "main" / "assets" / "tripo"
ASSETS_DIR.mkdir(parents=True, exist_ok=True)

REGION_ENDPOINTS = {
    "ov": "https://openapi.tripo3d.ai/v3",
    "cn": "https://openapi.tripo3d.com/v3",
}

MODELS = [
    ("stain_confetti_v1", "colorful party confetti strips, low poly, game asset"),
    ("stain_confetti_v2", "crumpled paper confetti pieces, low poly, game asset"),
    ("stain_confetti_v3", "spiral streamers on the floor, low poly, game asset"),
    ("stain_confetti_v4", "star shaped confetti scattered, low poly, game asset"),

    ("stain_leaves_v1", "pile of autumn maple leaves, low poly, game asset"),
    ("stain_leaves_v2", "dry oak fallen leaves, low poly, game asset"),
    ("stain_leaves_v3", "yellow ginkgo fallen leaves, low poly, game asset"),
    ("stain_leaves_v4", "brown mixed fallen leaves, low poly, game asset"),

    ("stain_mud_v1", "mud blob, low poly, game asset"),
    ("stain_mud_v2", "muddy footprint shape, low poly, game asset"),
    ("stain_mud_v3", "splattered mud pile, low poly, game asset"),
    ("stain_mud_v4", "dried cracked mud patch, low poly, game asset"),

    ("stain_cat_hair_v1", "clump of white cat hair, low poly, game asset"),
    ("stain_cat_hair_v2", "gray cat fur ball, low poly, game asset"),
    ("stain_cat_hair_v3", "orange cat hair tuft, low poly, game asset"),
    ("stain_cat_hair_v4", "black cat hair cluster, low poly, game asset"),
]

POLL_INTERVAL = 4
MAX_POLL_SECONDS = 240


def get_token():
    token = os.environ.get("TRIPO_API_TOKEN", "")
    tmp_file = Path("/tmp/tripo_token.txt")
    if not token and tmp_file.exists():
        token = tmp_file.read_text().strip()
    if not token:
        print("错误：找不到 TRIPO_API_TOKEN，请设置环境变量或写入 /tmp/tripo_token.txt")
        sys.exit(1)
    return token


def get_region():
    return os.environ.get("TRIPO_REGION", "cn")


def api_request(url, token, method="GET", data=None):
    headers = {
        "Authorization": f"Bearer {token}",
        "Content-Type": "application/json",
    }
    body = json.dumps(data).encode("utf-8") if data else None
    req = urllib.request.Request(url, data=body, headers=headers, method=method)
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def create_task(base_url, token, prompt):
    url = f"{base_url}/generation/text-to-model"
    payload = {
        "prompt": prompt,
        "model": "v3.1-20260211",
        "texture": True,
        "pbr": True,
        "face_limit": 30000,
        "auto_size": True,
        "geometry_quality": "standard",
    }
    resp = api_request(url, token, method="POST", data=payload)
    data = resp.get("data") or {}
    if "task_id" not in data:
        raise RuntimeError(f"创建任务失败: {resp}")
    return data["task_id"]


def poll_task(base_url, token, task_id):
    url = f"{base_url}/tasks/{task_id}"
    deadline = time.time() + MAX_POLL_SECONDS
    while time.time() < deadline:
        resp = api_request(url, token)
        data = resp.get("data") or {}
        status = data.get("status", "").lower()
        if status in ("success", "completed"):
            output = data.get("output") or {}
            return output["model_url"]
        if status in ("failed", "error", "cancelled"):
            raise RuntimeError(f"任务失败: {resp}")
        print(f"  任务 {task_id} 状态: {status}，继续等待...")
        time.sleep(POLL_INTERVAL)
    raise TimeoutError("轮询超时")


def download(url: str, dest: Path):
    req = urllib.request.Request(url, headers={"User-Agent": "house-hero-asset-bot/1.0"})
    with urllib.request.urlopen(req, timeout=60) as resp:
        dest.write_bytes(resp.read())


def main():
    token = get_token()
    region = get_region()
    base_url = REGION_ENDPOINTS.get(region)
    if not base_url:
        print(f"错误：不支持的 region {region}，请使用 ov 或 cn")
        sys.exit(1)

    print(f"使用 endpoint: {base_url}, region: {region}")
    print(f"输出目录: {ASSETS_DIR}")
    print(f"预计生成 {len(MODELS)} 个模型，请保持网络畅通...\n")

    success = 0
    failed = 0
    for asset_name, prompt in MODELS:
        print(f"[{success+failed+1}/{len(MODELS)}] 生成 {asset_name}")
        try:
            task_id = create_task(base_url, token, prompt)
            print(f"  任务ID: {task_id}")
            model_url = poll_task(base_url, token, task_id)
            dest = ASSETS_DIR / f"{asset_name}.glb"
            download(model_url, dest)
            size = dest.stat().st_size
            print(f"  已保存: {dest.name} ({size:,} bytes)")
            success += 1
        except Exception as e:
            print(f"  失败: {e}")
            failed += 1

    print(f"\n完成：成功 {success}，失败 {failed}。")
    if success > 0:
        print("请重新构建 APK 以打包新生成的模型。")


if __name__ == "__main__":
    main()
