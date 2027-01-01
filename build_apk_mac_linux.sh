#!/usr/bin/env bash
set -euo pipefail

echo "=== Note8 BT 리모컨 Android APK 로컬 빌드 ==="
command -v java >/dev/null 2>&1 || { echo "[오류] JDK 17이 필요합니다."; exit 1; }
command -v gradle >/dev/null 2>&1 || { echo "[오류] Gradle 8.x가 필요합니다. GitHub Actions를 이용하세요."; exit 1; }

if [[ -z "${ANDROID_HOME:-}" && -n "${ANDROID_SDK_ROOT:-}" ]]; then
  export ANDROID_HOME="$ANDROID_SDK_ROOT"
fi
if [[ -z "${ANDROID_HOME:-}" && -d "$HOME/Library/Android/sdk" ]]; then
  export ANDROID_HOME="$HOME/Library/Android/sdk"
fi
if [[ -z "${ANDROID_HOME:-}" && -d "$HOME/Android/Sdk" ]]; then
  export ANDROID_HOME="$HOME/Android/Sdk"
fi
if [[ -z "${ANDROID_HOME:-}" ]]; then
  echo "[오류] ANDROID_HOME을 찾지 못했습니다."
  exit 1
fi

gradle assembleDebug --no-daemon
echo "[완료] APK 경로: app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  echo "설치 명령: adb install -r app/build/outputs/apk/debug/app-debug.apk"
fi
