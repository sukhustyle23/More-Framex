# Genuine Android Screenshot Manifest

**Status:** Pending capture on a real Android device or emulator running the compiled `com.thewayyer.moreframex` APK.  
**Why not populated here?** This build environment does not contain the Android SDK, JDK, Gradle, emulator, or a connected physical Android device (e.g., Xiaomi Redmi Y1). In accordance with strict honesty requirements, **zero** fictional mockups or React web workbench captures are placed in this folder.

## Required Captures (11 Screens)

| # | Filename | Screen & Verification Criteria |
| --- | --- | --- |
| 1 | `01_home_dashboard.png` | More FrameX Home Dashboard showing real active profile and hardware readings |
| 2 | `02_video_processing.png` | Video Processing screen with a genuine local video imported via SAF |
| 3 | `03_4k_uhd_settings.png` | 4K Ultra HD preset and real `MediaCodecList` encoder capability limits |
| 4 | `04_120fps_settings.png` | 120 FPS frame generation preset showing real supported / offline / unsupported gating |
| 5 | `05_enhancement_controls.png` | Brightness, contrast, saturation, sharpness, and spatial denoise controls |
| 6 | `06_before_after_comparison.png` | Genuine before-and-after processed video comparison frame |
| 7 | `07_live_screen_processing.png` | Live Screen Capture running via official `MediaProjection` foreground service |
| 8 | `08_gaming_tools_device_info.png` | Real CPU, RAM, battery level/temperature, storage, and thermal readings |
| 9 | `09_performance_benchmark.png` | Genuine completed on-device `BenchmarkRunner` output (no edited numbers) |
| 10 | `10_processing_history.png` | Real export history including `OutputQualityVerifier` pass/fail result |
| 11 | `11_settings_compatibility.png` | Settings screen showing theme toggle, Redmi Y1 Safe Mode, and HTTPS update checker |

## How to Capture

1. Build and install the APK using Android Studio or the included GitHub Actions workflow (`android-app/.github/workflows/android-build.yml`).
2. Connect your Android 8.0–15 device (USB debugging enabled) and run:
   ```bash
   chmod +x marketing/screenshots/capture_android_screenshots.sh
   ./marketing/screenshots/capture_android_screenshots.sh
   ```
3. Inspect each PNG to verify:
   - Native device resolution (no stretching or cropping)
   - No debug overlays, Layout Inspector bounds, or FPS monitor cheats
   - Unsupported features are honestly labeled as unsupported/limited
