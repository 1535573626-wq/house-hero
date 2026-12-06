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

import argparse
import json
import os
import socket
import sys
import time
import urllib.request
import urllib.error
from pathlib import Path

# Tripo v3 全球端点（国内账号通常也适用）
BASE_URL = os.environ.get("TRIPO_API_ENDPOINT", "https://openapi.tripo3d.ai/v3")
TOKEN = os.environ.get("TRIPO_API_TOKEN", "")

# 网络超时（秒）：当前开发环境可能无法直连 Tripo，缩短超时避免长时间挂起
API_TIMEOUT = int(os.environ.get("TRIPO_API_TIMEOUT", "10"))
DOWNLOAD_TIMEOUT = int(os.environ.get("TRIPO_DOWNLOAD_TIMEOUT", "30"))
POLL_INTERVAL = 3
MAX_RETRIES = int(os.environ.get("TRIPO_MAX_RETRIES", "2"))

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


def api_request(path, method="GET", data=None, retries=MAX_RETRIES):
    url = f"{BASE_URL}{path}"
    headers = {
        "Authorization": f"Bearer {TOKEN}",
        "Accept": "application/json",
    }
    body = None
    if data is not None:
        body = json.dumps(data).encode("utf-8")
        headers["Content-Type"] = "application/json"

    last_error = None
    for attempt in range(retries + 1):
        try:
            req = urllib.request.Request(url, data=body, headers=headers, method=method)
            with urllib.request.urlopen(req, timeout=API_TIMEOUT) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except (urllib.error.URLError, socket.timeout, TimeoutError) as e:
            last_error = e
            print(f"  网络请求失败（尝试 {attempt + 1}/{retries + 1}）: {e}")
            if attempt < retries:
                time.sleep(1)
    raise RuntimeError(f"无法连接 Tripo API ({url}): {last_error}")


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
        try:
            resp = api_request(f"/tasks/{task_id}")
        except RuntimeError as e:
            print(f"  轮询任务状态失败: {e}，{POLL_INTERVAL} 秒后重试...")
            time.sleep(POLL_INTERVAL)
            continue
        data = resp.get("data", {})
        status = data.get("status", "").lower()
        if status in ("success", "completed"):
            return data["output"]["model_url"]
        if status in ("failed", "error", "cancelled"):
            raise RuntimeError(f"任务失败: {resp}")
        print(f"  任务 {task_id} 状态: {status}，等待 {POLL_INTERVAL} 秒...")
        time.sleep(POLL_INTERVAL)
    raise TimeoutError("任务轮询超时")


def download(url, output_path):
    req = urllib.request.Request(url, headers={"Authorization": f"Bearer {TOKEN}"})
    with urllib.request.urlopen(req, timeout=DOWNLOAD_TIMEOUT) as resp:
        output_path.write_bytes(resp.read())


def main():
    parser = argparse.ArgumentParser(description="批量生成 House Hero 所需 Tripo 3D 模型")
    parser.add_argument("--dry-run", action="store_true", help="只打印生成清单，不调用 API")
    args = parser.parse_args()

    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    print(f"输出目录: {OUTPUT_DIR}")
    print(f"API 端点: {BASE_URL}")
    print(f"预计消耗积分: 约 {len(MODELS) * 25}-{len(MODELS) * 50}（仅供参考）")
    print(f"网络超时: API={API_TIMEOUT}s, 下载={DOWNLOAD_TIMEOUT}s\n")

    if args.dry_run:
        print("--dry-run 模式，不调用 API")
        for idx, model in enumerate(MODELS, 1):
            print(f"[{idx}/{len(MODELS)}] {model['id']}: {model['prompt']}")
        return

    if not TOKEN:
        print("错误：请设置环境变量 TRIPO_API_TOKEN")
        print("例如：export TRIPO_API_TOKEN=你的_token")
        print("文档：https://developers.tripo3d.ai/zh")
        sys.exit(1)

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
        print("\n提示：如果全部失败且提示连接超时，请检查当前网络是否能访问 Tripo API 端点。")
        print("可尝试切换网络、使用代理，或在另一台能访问 openapi.tripo3d.ai 的机器上运行此脚本。")
        sys.exit(2)


if __name__ == "__main__":
    main()
