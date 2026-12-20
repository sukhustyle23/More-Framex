# More FrameX (Native Android)

Company: **Thewayyer** · Application ID: `com.thewayyer.moreframex`  
Primary Target: **Xiaomi Redmi Y1** (Snapdragon 435, Adreno 505, 4 GB RAM, Android 12 custom ROM)  
Minimum SDK: **API 26 (Android 8.0)** · Compile/Target SDK: **API 35**

## Features Implemented
- **Video Processing (`engine/video/`)**: SAF import, `MediaMetadataRetriever`/`MediaExtractor` metadata reader, reusable-buffer SAD block-matching motion estimation & bidirectional interpolation, clearly labeled linear frame blending fallback, brightness/contrast/saturation/sharpness/denoise filters, `MediaCodec` H.264 export + `MediaMuxer` audio track passthrough, storage headroom check, cancellation & cleanup.
- **Live Screen Capture (`engine/capture/ScreenCaptureService.kt`)**: Official `MediaProjection` consent flow, foreground service + notification, `VirtualDisplay` + `ImageReader`, measured FPS, pause/resume/stop, complete resource teardown. Does **not** claim to inject frames into external games.
- **Diagnostics & Benchmark (`engine/diagnostics/`)**: CPU cores/ABI, RAM (`ActivityManager`), battery level & temperature, thermal status (API 29+), storage (`StatFs`), display refresh rate, network status, repeatable `MotionFrameEngine` benchmark.
- **Profiles & Persistence (`data/storage/`)**: Battery Saver, Balanced, Performance + custom profiles persisted via SharedPreferences JSON with Redmi Y1 safety clamp mode.
- **Update Architecture (`data/update/`)**: HTTPS-only manifest checker with offline safety and semver comparison. No silent auto-installs.

## Build & Download APK via GitHub Actions
1. Push the repository to GitHub. The root workflow **`.github/workflows/main.yml`** automatically detects `android-app/` (or `.` if `android-app/` is pushed as its own repo root), verifies the Gradle 8.9 wrapper, runs unit tests and lint, builds and verifies the debug APK, and uploads artifacts.
   *(A standalone workflow is also kept at `android-app/.github/workflows/android-build.yml`.)*
2. Open the **Actions** tab and run **More FrameX Android Build & APK** (or push to `main` / `master`).
3. When the workflow succeeds, download `MoreFrameX-debug-apk` (contains `MoreFrameX-debug.apk`) and `MoreFrameX-reports`.
4. To build a **signed release APK**, configure all 4 repository secrets:
   - `KEYSTORE_BASE64`
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`
   - `KEY_PASSWORD`

## Local Build (Android Studio / CLI)
Requires JDK 17 and Android SDK Platform 35 (uses the included, SHA-256 verified Gradle 8.9 wrapper):
```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`.

## Honest Platform Limitations
- Android does **not** allow injecting interpolated frames into another game's rendering pipeline.
- Adreno 505 GPU utilization % is unavailable via public non-root Android APIs.
- Real-time CPU interpolation is **not** guaranteed on Snapdragon 435; use **Battery Saver (360p blend)** or **Balanced (480p 16×16)** for stable exports.
