#!/usr/bin/env bash
# Runs the instrumented Handnotes E2E test on a running emulator (API 36).
#
# Boot an emulator first, for example:
#   emulator -avd handnotes_api36 -no-window -no-audio -no-boot-anim -gpu guest
set -euo pipefail

export JAVA_HOME="${JAVA_HOME:-$HOME/.jdks/jdk21}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
ADB="$ANDROID_HOME/platform-tools/adb"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PACKAGE="io.github.atg13.handnotes"
FOLDER="Pictures/Handnotes"

if ! "$ADB" get-state >/dev/null 2>&1; then
  echo "No Android device/emulator connected. Boot an AVD first." >&2
  exit 1
fi

# Fresh state: clear app data, reset the folder, seed the three OCR fixture notes.
"$ADB" shell pm clear "$PACKAGE" >/dev/null 2>&1 || true
"$ADB" shell rm -rf "/sdcard/$FOLDER"
"$ADB" shell mkdir -p "/sdcard/$FOLDER"
"$ADB" push "$ROOT/scripts/e2e/notes/"*.png "/sdcard/$FOLDER/" >/dev/null

cd "$ROOT"
./gradlew :app:connectedDebugAndroidTest --console=plain
