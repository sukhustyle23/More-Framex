# More FrameX — Promotional Video Production Guide

**Status:** Branded opening and closing cards are included and ready right now:
- `intro_card_16x9.png` / `outro_card_16x9.png` (`1920 × 1080`)
- `intro_card_9x16.png` / `outro_card_9x16.png` (`1080 × 1920`)

The final screen-recorded MP4 promotional videos (`more_framex_promo_16x9.mp4` and `more_framex_promo_9x16.mp4`) are **not** generated here because this container has no Android SDK, emulator, or running native Android device. Do **not** substitute recordings of the web workbench.

## Step 1: Record Genuine Android Clips

Install the compiled `com.thewayyer.moreframex` APK on a real Android device, enable USB debugging, and record each storyboard clip cleanly into `marketing/videos/raw_clips/`:

```bash
mkdir -p marketing/videos/raw_clips
# Example (repeat for each clip listed below):
adb shell screenrecord --bit-rate 16000000 --time-limit 10 /sdcard/clip.mp4
adb pull /sdcard/clip.mp4 marketing/videos/raw_clips/01_home_dashboard.mp4
adb shell rm /sdcard/clip.mp4
```

Required genuine clip filenames:
1. `01_home_dashboard.mp4` (4s used)
2. `02_video_import.mp4` (4s used)
3. `03_interpolation.mp4` (5s used)
4. `04_4k_120fps.mp4` (5s used — show real capability gating)
5. `05_enhancements.mp4` (4s used)
6. `06_live_capture.mp4` (4s used — real `MediaProjection` flow)
7. `07_tools_bench.mp4` (5s used — real benchmark / Redmi Y1 Safe Mode)

Optional licensed or original instrumental background music:
- Place at `marketing/videos/raw_clips/music.wav` or `music.mp3` (normalized to `-14 LUFS` automatically).

## Step 2: Assemble Both Videos

```bash
chmod +x marketing/videos/assemble_promo_videos.sh
EXPORT_FPS=30 ./marketing/videos/assemble_promo_videos.sh
```

Set `EXPORT_FPS=60` **only** if your source device recordings are genuinely 60 FPS.

## Strict Accuracy Checklist

- Match export FPS to actual recorded footage FPS.
- Never claim 120 FPS or 4K worked unless verified by `OutputQualityVerifier` on the recorded clip.
- Label any sped-up processing progress clearly as timelapse.
- Verify captions match `marketing/descriptions/captions_en.srt`.
