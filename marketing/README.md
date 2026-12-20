# More FrameX — Marketing Asset Package

**Brand:** More FrameX  
**Company:** Thewayyer  
**Application ID:** `com.thewayyer.moreframex`

This folder contains the complete visual identity, store copy, posters, icon set, video intro/outro cards, storyboard, captions, and native Android capture/assembly scripts for **More FrameX**.

## Status & Honesty Notice

| Deliverable | Status | Produced By |
| --- | --- | --- |
| App Icon Package (`icons/`) | Complete | Master SVG + rendered PNGs (`1024`, `512`, `192`, adaptive `432` fg/bg) |
| Logo Package (`logos/`) | Complete | Primary dark, light, mono white/dark, mark-only SVGs + PNGs + brand guidelines |
| Application Feature Poster (`posters/more_framex_feature_poster.png`) | Complete (`1080×1920`) | Generated optical-motion backdrop + vector SVG & HTML typography render |
| Google Play Feature Graphic (`posters/google_play_feature_graphic.png`) | Complete (`1024×500`) | Generated optical-motion backdrop + vector SVG & HTML typography render |
| Landscape Key-Art Poster (`posters/more_framex_poster_landscape.png`) | Complete (`1920×1080`) | Generated optical-motion backdrop + vector SVG & HTML typography render |
| Video Title & End Cards (`videos/*_card_*.png`) | Complete (`16:9` & `9:16`) | Vector SVG + generated backdrop rendered at `1920×1080` & `1080×1920` |
| Descriptions, Features & Storyboard (`descriptions/`) | Complete | Short description, detailed description, verified feature matrix, 38s storyboard, SRT captions |
| 11 Native Android Screenshots (`screenshots/`) | **Pending Real Device** | Requires compiled APK running on Android; script provided (`capture_android_screenshots.sh`) |
| 2 Promotional Videos (`videos/more_framex_promo_*.mp4`) | **Pending Real Device** | Requires genuine `adb shell screenrecord` clips; script provided (`assemble_promo_videos.sh`) |

**Why are the screenshots and screen-recorded videos not pre-filled here?**  
This build container does not include the Android SDK, JDK, Gradle, Android Emulator, or a connected physical Android device (e.g., Xiaomi Redmi Y1). In strict compliance with your requirement that promotional material represent the **actual working native Android application** — never the web workbench, fictional mockups, or AI-generated UI — no fake screenshots or simulated recordings were placed in `screenshots/` or `videos/`.

## Directory Layout

- `marketing/icons/`
  - `more_framex_icon.svg` — scalable vector master
  - `more_framex_icon_1024.png` — 1024×1024 master PNG
  - `play_store_icon_512.png` — 512×512 Google Play Store icon
  - `launcher_round_192.png` — 192×192 xxxhdpi round launcher icon
  - `android_adaptive_foreground_432.png` — 432×432 transparent adaptive icon foreground
  - `android_adaptive_background_432.png` — 432×432 adaptive icon background
- `marketing/logos/`
  - `more_framex_logo_primary.svg` / `.png` (1200×320 dark lockup)
  - `more_framex_logo_light.svg` / `.png` (1200×320 light lockup)
  - `more_framex_logo_mono_white.svg` / `.png` (1200×320 transparent white)
  - `more_framex_logo_mono_dark.svg` / `.png` (1200×320 transparent dark)
  - `more_framex_mark_only.svg` / `.png` (512×512 transparent emblem)
  - `brand_guidelines.md` — palette, typography, clear-space, and honesty rules
- `marketing/posters/`
  - `google_play_feature_graphic.png` (1024×500)
  - `more_framex_feature_poster.png` (1080×1920)
  - `more_framex_poster_landscape.png` (1920×1080)
- `marketing/descriptions/`
  - `short_description.md`
  - `full_description.md`
  - `verified_features.md`
  - `storyboard.md`
  - `captions_en.srt`
- `marketing/screenshots/`
  - `capture_android_screenshots.sh` (interactive `adb exec-out screencap -p` script)
  - `SCREENSHOT_MANIFEST.md`
- `marketing/videos/`
  - `intro_card_16x9.png`, `outro_card_16x9.png` (1920×1080)
  - `intro_card_9x16.png`, `outro_card_9x16.png` (1080×1920)
  - `assemble_promo_videos.sh` (`ffmpeg` 16:9 + 9:16 assembler with SRT captions & music loudness normalization)
  - `VIDEO_PRODUCTION_GUIDE.md`

## Completing Screenshots & Videos on a Real Android Device

1. Build and install the APK via Android Studio or GitHub Actions (`android-app/.github/workflows/android-build.yml`).
2. Capture all 11 genuine Android screens:
   ```bash
   ./marketing/screenshots/capture_android_screenshots.sh
   ```
3. Record genuine screen clips + optional licensed/original music (`marketing/videos/raw_clips/music.wav`) and assemble both promo videos:
   ```bash
   EXPORT_FPS=30 ./marketing/videos/assemble_promo_videos.sh
   ```
   Use `EXPORT_FPS=60` only if your source device recordings are genuinely 60 FPS.

## How Existing Visual Assets Were Produced

- Abstract dark obsidian/cobalt optical-motion backdrop plates were generated as text-free background artwork (zero UI, zero fake devices, zero numbers).
- Brand marks, stacked motion-frame icon, and logo lockups were authored as clean geometric SVGs.
- Final PNG posters, Google Play feature graphic, icons, and video intro/outro cards were composited in headless Chromium using `Plus Jakarta Sans` and `IBM Plex Mono` typography for crisp rendering at exact pixel dimensions.
