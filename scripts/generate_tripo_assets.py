#!/usr/bin/env python3
"""
批量预生成 House Hero 污渍模型并放入 APK assets。

用法：
    python3 scripts/generate_tripo_assets.py

环境：
    TRIPO_API_TOKEN   - Tripo API Key（也可以写在 /tmp/tripo_token.txt）
    TRIPO_REGION      - ov（海外，默认）或 cn（国内）

说明：
    1. 在当前机器能访问 Tripo API 时运行（海外 token 需要能连 openapi.tripo3d.ai）。
    2. 生成 4 个污渍 GLB：彩带、落叶、泥巴、猫毛。
    3. 输出到 app/src/main/assets/tripo/，文件名与 TripoModelCatalog 中 category.id 对应。
    4. 下次构建 APK 时这些模型会作为预置资源自动加载，无需运行时联网。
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
    ("stain_confetti", "colorful party confetti strips, low poly, game asset"),
    ("stain_leaves", "pile of autumn leaves, low poly, game asset"),
    ("stain_mud", "mud blob, low poly, game asset"),
    ("stain_cat_hair", "clump of cat hair, low poly, game asset"),
]

POLL_INTERVAL = 4
MAX_POLL_SECONDS = 180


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
    return os.environ.get("TRIPO_REGION", "ov")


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

    for asset_name, prompt in MODELS:
        print(f"\n生成 {asset_name}: {prompt}")
        try:
            task_id = create_task(base_url, token, prompt)
            print(f"  任务ID: {task_id}")
            model_url = poll_task(base_url, token, task_id)
            dest = ASSETS_DIR / f"{asset_name}.glb"
            download(model_url, dest)
            print(f"  已保存: {dest} ({dest.stat().st_size} bytes)")
        except Exception as e:
            print(f"  失败: {e}")

    print("\n完成。如果所有文件都已生成，请重新构建 APK。")


if __name__ == "__main__":
    main()
