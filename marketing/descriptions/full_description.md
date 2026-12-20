# More FrameX — Detailed Application Description

**Developer:** Thewayyer  
**Package ID:** `com.thewayyer.moreframex`  
**Minimum Android:** Android 8.0 (API 26)  
**Target SDK:** Android 15 (API 35)  
**Primary Compatibility Reference:** Xiaomi Redmi Y1 (Snapdragon 435, Adreno 505, 4 GB RAM, Android 12 custom ROM)

## Overview

More FrameX is a native Kotlin and Jetpack Compose video-processing, live screen preview, and hardware diagnostic toolkit engineered for honest, measurable performance on Android devices.

Every visible control connects to a real processing pipeline or official Android API. Features that are restricted by Android security policies or exceed a device's hardware codec limits are clearly labeled as limited, offline/slow, or unsupported — never simulated.

## Core Systems

### 1. Video Frame Interpolation & Enhancement Engine
- Import local videos via the Android system file picker (Storage Access Framework).
- Inspect real container metadata, resolution, duration, MIME type, and codec using `MediaMetadataRetriever` and `MediaExtractor`.
- Generate intermediate frames using **block-matching SAD motion estimation and motion compensation** — not simple frame duplication.
- Includes a clearly labeled **Frame Blending Fallback** option for lower CPU load on older processors.
- Adjustable output resolutions from **480p** and **720p HD** up to **1080p Full HD**, **1440p QHD**, and **2160p 4K UHD** where supported by device `MediaCodec` encoders.
- Target frame-rate options from **Original FPS**, **24**, **30**, **60**, **90**, and **120 FPS**, with `1×–4×` frame generation (`30→60`, `30→90`, `30→120`, `60→120`).
- Enhancement filter chain: **Brightness**, **Contrast**, **Saturation**, **Sharpness**, and **Spatial Noise Reduction**.
- Selectable **H.264 (AVC)** and **H.265 (HEVC)** encoders with configurable bitrate, dynamic storage preflight checks, cancellation, and audio track passthrough via `MediaMuxer`.
- **Hardware Encoder Capability Probe:** Inspects `MediaCodecList` and `VideoCapabilities` before export to gate all 7 presets (`Full HD 60`, `Full HD 120`, `2K 60`, `2K 120`, `4K 30`, `4K 60`, `4K 120`) honestly as `Supported`, `Offline · Slow`, or `Unsupported`.
- **Final Output Quality Verification:** Inspects the real exported MP4's width, height, duration, codec, bitrate, sample presentation timestamps, measured output FPS, and audio track sync delta before marking an export passed.

### 2. Live Screen Capture & Preview
- Official Android `MediaProjection` consent workflow.
- Properly declared foreground service with persistent notification and clean Start, Pause, Resume, and Stop lifecycle controls.
- Displays measured preview resolution and processing rate; releases all virtual display and reader buffers when stopped.

### 3. Gaming Tools, Profiles & Diagnostics
- Accessible CPU details, RAM usage, battery level and temperature (API 26+), thermal status (API 29+), free storage (`StatFs`), and display refresh rate.
- Repeatable on-device processing benchmark measuring frame throughput and milliseconds per frame.
- Built-in **Battery Saver**, **Balanced**, and **Performance** profiles plus **Redmi Y1 Safe Compatibility Mode** (clamping to 480p / 16×16 blocks / 30 FPS cap / max 30% denoise).

## Important Platform Limitations

- **No third-party game frame injection:** Android does not provide a public API for injecting interpolated frames into another app's rendering pipeline.
- **No root-level CPU/GPU overclocking:** Profiles configure More FrameX's own processing engine only.
- **Display refresh rate vs. encoded FPS:** Exporting a 120 FPS file does not turn a 60 Hz display into a 120 Hz screen.
- **Hardware-dependent 4K/120 FPS:** Budget and older SoCs (such as Snapdragon 435 on Redmi Y1) cannot encode or process 4K/120 FPS in real time. Unsupported presets are disabled automatically.
