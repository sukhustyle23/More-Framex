# More FrameX — Verified Feature Matrix

Status legend:
- **Verified (Native Android Code):** Implemented in `/android-app/` Kotlin source using official Android APIs. Physical device verification is still required after compiling the APK via Gradle / GitHub Actions.
- **Hardware-Limited:** Functional where the device's `MediaCodec` encoder, RAM, thermal headroom, or API level allows; automatically clamped or gated otherwise.
- **Unsupported by Android OS:** Intentionally not claimed or simulated.

## Video Processing & 4K / 120 FPS

| Feature | Status | Details |
| --- | --- | --- |
| SAF Video Picker & Metadata Read | Verified | Uses `MediaMetadataRetriever` and `MediaExtractor` |
| SAD Motion-Compensated Interpolation | Verified | Reusable-buffer block matching & warping (`MotionFrameEngine.kt`) |
| Frame Blending Fallback | Verified | Clearly labeled fallback — never marketed as AI interpolation |
| Enhancement Filters (5 Controls) | Verified | Brightness, contrast, saturation, sharpness, spatial noise reduction |
| Resolution Options (480p–2160p 4K) | Hardware-Limited | Requires encoder `VideoCapabilities.areSizeAndRateSupported()` |
| Frame Rate Options (Original–120 FPS) | Hardware-Limited | Requires encoder timestamp/rate support; `1×–4×` generation |
| H.264 (AVC) & H.265 (HEVC) Selection | Hardware-Limited | Probed via `MediaCodecList` with explicit fallback handling |
| Configurable Bitrate & Storage Check | Verified | Dynamic `StatFs` check with 25% container/buffer headroom |
| Audio Sync Preservation | Hardware-Limited | Remuxed via `MediaExtractor` + `MediaMuxer` where source audio exists |
| 7 High-Spec Presets (FHD/2K/4K) | Hardware-Limited | Gated as `Supported`, `Offline · Slow`, or `Unsupported` |
| Post-Export Output Verification | Verified | Inspects actual width, height, codec, bitrate, duration, timestamps & audio sync |
| Redmi Y1 Safe Mode Clamp | Verified | Clamps to `480p`, `16×16` blocks, `±8 px` radius, `30 FPS`, `30%` denoise |

## Live Screen Capture

| Feature | Status | Details |
| --- | --- | --- |
| Official `MediaProjection` Consent | Verified | Standard Android screen capture permission dialog |
| Foreground Service & Notification | Verified | Start, Pause, Resume, Stop lifecycle + clean resource release |
| Live Processing Resolution & Rate | Verified | Reports measured capture/process FPS |
| Frame Injection Into Other Games | Unsupported by Android OS | Android provides no public API for injecting frames into third-party games |

## Gaming Tools & Diagnostics

| Feature | Status | Details |
| --- | --- | --- |
| CPU / RAM / Storage Diagnostics | Verified | Standard `ActivityManager`, `StatFs`, and `/proc` where accessible |
| Battery Level & Temperature | Verified | `BatteryManager` / sticky broadcast (API 26+) |
| Thermal Status | Hardware-Limited | `PowerManager.currentThermalStatus` on Android 10+ (API 29+) |
| GPU Utilization % (Adreno 505) | Unsupported by Android OS | Not exposed to non-root Android apps |
| Repeatable Frame Benchmark | Verified | Real timed stages (`BenchmarkRunner.kt`), no fake scores |
| OS CPU Governor / Clock Control | Unsupported by Android OS | Profiles adjust More FrameX engine parameters only |

## Security, Privacy & Updates

| Feature | Status | Details |
| --- | --- | --- |
| On-Device Processing Only | Verified | No video uploads, no hidden analytics, no telemetry SDKs |
| HTTPS Release Manifest Checker | Verified | Opt-in `HttpURLConnection` HTTPS check (`UpdateChecker.kt`); no auto-install |
