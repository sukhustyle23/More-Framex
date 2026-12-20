# Physical Device Testing Checklist — Xiaomi Redmi Y1

Hardware: Snapdragon 435 · Adreno 505 · 4 GB RAM · Android 12 Custom ROM

Note: Physical Redmi Y1 hardware is unavailable in the build environment. Run these checks manually after installing `MoreFrameX-debug.apk`:

- [ ] App installs cleanly without root or bootloader changes.
- [ ] Cold launch completes under 3 seconds with zero ANR or crash.
- [ ] Light and dark themes render with readable contrast.
- [ ] Import a short 720p H.264 MP4 and verify metadata (resolution, duration, codec, size).
- [ ] Run **Balanced** profile (480p clamp, 16×16 motion estimation) and record actual `measuredFps`.
- [ ] Cancel an active export mid-run and confirm partial MP4 file is deleted.
- [ ] Export a clip with AAC audio and confirm output playback stays synchronized.
- [ ] Test corrupt/unsupported file import and verify clear error banner (no crash).
- [ ] Launch Live Capture, deny permission once (verify message), then accept once.
- [ ] Verify persistent foreground notification appears during capture and disappears on Stop.
- [ ] Rotate device during Live Capture and confirm zero crash or leaked projection.
- [ ] Open Tools tab and verify battery temperature and thermal status report real sensor values.
- [ ] Run 320×180 Benchmark twice and compare consistency.
- [ ] Test offline Update Check and confirm safe error handling.
