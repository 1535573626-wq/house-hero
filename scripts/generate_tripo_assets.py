#!/usr/bin/env python3
"""
批量生成 House Hero 所需 Tripo 3D 模型。

用法：
    export TRIPO_API_TOKEN=你的_token
    python3 scripts/generate_tripo_assets.py

生成完成后，GLB 文件会写入 app/src/main/assets/tripo/，Android 运行时优先加载本地 assets，
避免比赛现场网络波动导致模型缺失。

预算：18 个基础模型，每个约 25-50 积分，总计约 450-900 积分（远低于 5000 积分上限）。
"""

import json
import os
import sys
import time
import urllib.request
import urllib.error
from pathlib import Path

# Tripo v3 全球端点（国内账号通常也适用）
BASE_URL = os.environ.get("TRIPO_API_ENDPOINT", "https://openapi.tripo3d.ai/v3")
TOKEN = os.environ.get("TRIPO_API_TOKEN", "")

# 输出目录：Android assets/tripo/
SCRIPT_DIR = Path(__file__).parent.resolve()
OUTPUT_DIR = SCRIPT_DIR.parent / "app" / "src" / "main" / "assets" / "tripo"

# 生成参数：低面、游戏资源、居中、实心颜色，适合 MR 实时渲染
DEFAULT_PARAMS = {
    "model": "v3.1-20260211",
    "texture": True,
    "pbr": True,
    "face_limit": 30000,
    "auto_size": True,
    "geometry_quality": "standard",
}

# 需要生成的模型清单，与 Kotlin 的 TripoModelCatalog 一一对应
MODELS = [
    # 奖励
    {"id": "trophy_gold", "prompt": "shiny golden trophy, low poly, game asset, solid color, centered"},
    {"id": "trophy_silver", "prompt": "silver medal trophy, low poly, game asset, solid color, centered"},
    {"id": "trophy_bronze", "prompt": "bronze trophy, low poly, game asset, solid color, centered"},
    # 整理容器
    {"id": "container_bookshelf", "prompt": "small wooden bookshelf, low poly, game asset, solid color, centered"},
    {"id": "container_cup_tray", "prompt": "cup tray, low poly, game asset, solid color, centered"},
    {"id": "container_storage_box", "prompt": "storage box, low poly, game asset, solid color, centered"},
    {"id": "container_toy_box", "prompt": "toy box, low poly, game asset, solid color, centered"},
    {"id": "container_wardrobe", "prompt": "wardrobe shelf, low poly, game asset, solid color, centered"},
    # 污渍
    {"id": "stain_leaves", "prompt": "pile of autumn leaves, low poly, game asset, solid color, centered"},
    {"id": "stain_mud", "prompt": "mud blob, low poly, game asset, solid color, centered"},
    {"id": "stain_water", "prompt": "water puddle, low poly, transparent, game asset, centered"},
    {"id": "stain_magma", "prompt": "magma patch, low poly, glowing, game asset, centered"},
    {"id": "stain_dust", "prompt": "dust cloud, low poly, game asset, solid color, centered"},
    # 工具光标
    {"id": "tool_vacuum", "prompt": "vacuum cleaner, low poly, game asset, solid color, centered"},
    {"id": "tool_mop", "prompt": "mop bucket, low poly, game asset, solid color, centered"},
    {"id": "tool_cloth", "prompt": "cleaning cloth, low poly, game asset, solid color, centered"},
    # 家具
    {"id": "furniture_sofa", "prompt": "small sofa, low poly, game asset, solid color, centered"},
    {"id": "furniture_cabinet", "prompt": "wooden cabinet, low poly, game asset, solid color, centered"},
    {"id": "furniture_table", "prompt": "wooden table, low poly, game asset, solid color, centered"},
    {"id": "furniture_bed", "prompt": "bed, low poly, game asset, solid color, centered"},
]


def api_request(path, method="GET", data=None):
    url = f"{BASE_URL}{path}"
    headers = {
        "Authorization": f"Bearer {TOKEN}",
        "Accept": "application/json",
    }
    body = None
    if data is not None:
        body = json.dumps(data).encode("utf-8")
        headers["Content-Type"] = "application/json"

    req = urllib.request.Request(url, data=body, headers=headers, method=method)
    with urllib.request.urlopen(req, timeout=60) as resp:
        return json.loads(resp.read().decode("utf-8"))


def create_task(prompt):
    payload = {**DEFAULT_PARAMS, "prompt": prompt}
    resp = api_request("/generation/text-to-model", method="POST", data=payload)
    data = resp.get("data")
    if not data:
        raise RuntimeError(f"创建任务失败: {resp}")
    return data["task_id"]


def poll_task(task_id, timeout=180):
    deadline = time.time() + timeout
    while time.time() < deadline:
        resp = api_request(f"/tasks/{task_id}")
        data = resp.get("data", {})
        status = data.get("status", "").lower()
        if status in ("success", "completed"):
            return data["output"]["model_url"]
        if status in ("failed", "error", "cancelled"):
            raise RuntimeError(f"任务失败: {resp}")
        print(f"  任务 {task_id} 状态: {status}，等待 3 秒...")
        time.sleep(3)
    raise TimeoutError("任务轮询超时")


def download(url, output_path):
    req = urllib.request.Request(url, headers={"Authorization": f"Bearer {TOKEN}"})
    with urllib.request.urlopen(req, timeout=120) as resp:
        output_path.write_bytes(resp.read())


def main():
    if not TOKEN:
        print("错误：请设置环境变量 TRIPO_API_TOKEN")
        print("例如：export TRIPO_API_TOKEN=你的_token")
        sys.exit(1)

    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    print(f"输出目录: {OUTPUT_DIR}")
    print(f"预计消耗积分: 约 {len(MODELS) * 25}-{len(MODELS) * 50}（仅供参考）\n")

    success = 0
    failed = 0

    for idx, model in enumerate(MODELS, 1):
        output_path = OUTPUT_DIR / f"{model['id']}.glb"
        if output_path.exists() and output_path.stat().st_size > 0:
            print(f"[{idx}/{len(MODELS)}] {model['id']} 已存在，跳过")
            success += 1
            continue

        print(f"[{idx}/{len(MODELS)}] 生成 {model['id']}: {model['prompt']}")
        try:
            task_id = create_task(model["prompt"])
            model_url = poll_task(task_id)
            download(model_url, output_path)
            print(f"  -> 已保存 {output_path} ({output_path.stat().st_size / 1024:.1f} KB)")
            success += 1
        except Exception as e:
            print(f"  -> 失败: {e}")
            failed += 1

    print(f"\n完成: 成功 {success}/{len(MODELS)}, 失败 {failed}")
    if failed > 0:
        sys.exit(2)


if __name__ == "__main__":
    main()
