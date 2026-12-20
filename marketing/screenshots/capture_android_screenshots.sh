#!/usr/bin/env bash
set -euo pipefail

# More FrameX — Genuine Native Android Screenshot Capture Helper
# Requires: Android Platform Tools (`adb`) + physical device (e.g., Redmi Y1) or Android Emulator
# running the compiled `com.thewayyer.moreframex` APK (debug or release build without dev overlays).

OUT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PKG="com.thewayyer.moreframex"

if ! command -v adb >/dev/null 2>&1; then
  echo "Error: adb not found. Install Android SDK Platform Tools and reconnect your device." >&2
  exit 1
fi

adb wait-for-device
echo "Connected device: $(adb shell getprop ro.product.model | tr -d '\r') (Android $(adb shell getprop ro.build.version.release | tr -d '\r'))"

# Optional: clean status bar via Android System UI Demo Mode (revert at end)
adb shell settings put global sysui_demo_allowed 1 || true
adb shell am broadcast -a com.android.systemui.demo -e command enter || true
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200 || true
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false || true
adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 || true
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false || true

cleanup() {
  adb shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null 2>&1 || true
}
trap cleanup EXIT

capture() {
  local file="$1"
  local prompt="$2"
  echo ""
  echo "-> Navigate to: $prompt"
  read -r -p "   Press ENTER when the screen is ready (no debug overlays)..." _
  adb exec-out screencap -p > "$OUT_DIR/$file"
  echo "   Saved $OUT_DIR/$file"
}

adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true

capture "01_home_dashboard.png"          "1. Home Dashboard (active profile + real diagnostics)"
capture "02_video_processing.png"        "2. Video Processing screen (real imported video metadata)"
capture "03_4k_uhd_settings.png"         "3. 4K Ultra HD settings / Encoder Capability limits"
capture "04_120fps_settings.png"         "4. 120 FPS frame generation settings & preset gating"
capture "05_enhancement_controls.png"    "5. Video enhancement filter controls"
capture "06_before_after_comparison.png" "6. Before-and-after processed video comparison"
capture "07_live_screen_processing.png"  "7. Live Screen Capture & Processing (MediaProjection)"
capture "08_gaming_tools_device_info.png" "8. Gaming Tools & real device information"
capture "09_performance_benchmark.png"   "9. Performance Benchmark (real completed run)"
capture "10_processing_history.png"      "10. Processing History (real output verification entries)"
capture "11_settings_compatibility.png"  "11. Settings & Redmi Y1 Safe Compatibility Mode"

echo ""
echo "Done. Verify resolution and ensure no development overlays appear in any PNG."
