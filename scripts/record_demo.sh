#!/bin/bash
# House Hero 演示录制脚本
# 自动启动 emulator、安装 APK、连续截图保存关键帧

set -e

PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
APK_DEBUG="$PROJECT_DIR/app/build/outputs/apk/debug/app-debug.apk"
APK_RELEASE="$PROJECT_DIR/app/build/outputs/apk/release/app-release.apk"
OUTPUT_DIR="$PROJECT_DIR/docs/demo_frames"
PACKAGE="com.roomhero.app"

mkdir -p "$OUTPUT_DIR"

echo "[1/5] 启动 PICO Emulator（如已在运行则跳过）"
pico-cli emulator start || true

echo "[2/5] 编译并安装 Debug APK"
cd "$PROJECT_DIR"
./gradlew :app:assembleDebug
pico-cli app install "$APK_DEBUG"

echo "[3/5] 启动应用"
pico-cli app launch "$PACKAGE"
sleep 8

echo "[4/5] 连续截图保存到 $OUTPUT_DIR"
for frame in welcome clean organize furniture settings challenges; do
    pico-cli capture screenshot "$OUTPUT_DIR/${frame}_$(date +%s).png" || true
    sleep 3
done

echo "[5/5] 完成。关键帧已保存，请手动挑选用于演示视频。"
ls -la "$OUTPUT_DIR"
