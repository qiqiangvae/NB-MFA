#!/usr/bin/env bash
# 构建 release 并直接安装到已连接的手机（USB 或无线调试）
set -euo pipefail
cd "$(dirname "$0")"

export JAVA_HOME=/Users/muan/dev-tools/amazon-corretto-21.jdk/Contents/Home
export ANDROID_HOME=/Users/muan/dev-tools/android-sdk
ADB="$ANDROID_HOME/platform-tools/adb"

if ! "$ADB" devices | grep -q "device$"; then
  echo "没有找到已连接的设备。"
  echo "1) USB：手机打开「开发者选项 → USB 调试」，插上数据线，手机上点允许"
  echo "2) 无线：手机「无线调试」→ 使用配对码配对（先跑一次 adb pair），再 adb connect"
  exit 1
fi

./gradlew assembleRelease
"$ADB" install -r app/build/outputs/apk/release/app-release.apk
"$ADB" shell monkey -p com.nbmfa.authenticator -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
echo "已安装并启动。"