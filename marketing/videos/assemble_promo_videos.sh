#!/usr/bin/env bash
set -euo pipefail

# More FrameX — Promotional Video Assembler (16:9 Landscape + 9:16 Vertical)
# Assembles genuine Android `adb shell screenrecord` MP4 clips placed in ./raw_clips/
# together with the included More FrameX intro/outro cards, timed captions, and
# your licensed or original background music track (`./raw_clips/music.wav` or `.mp3`).

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
RAW="$DIR/raw_clips"
SRT="$DIR/../descriptions/captions_en.srt"
FPS="${EXPORT_FPS:-30}" # Set EXPORT_FPS=60 only when source clips are genuine 60 FPS recordings

if ! command -v ffmpeg >/dev/null 2>&1; then
  echo "Error: ffmpeg is required." >&2
  exit 1
fi

REQUIRED=(
  "01_home_dashboard.mp4"
  "02_video_import.mp4"
  "03_interpolation.mp4"
  "04_4k_120fps.mp4"
  "05_enhancements.mp4"
  "06_live_capture.mp4"
  "07_tools_bench.mp4"
)

for clip in "${REQUIRED[@]}"; do
  if [[ ! -f "$RAW/$clip" ]]; then
    echo "Missing genuine Android recording: $RAW/$clip" >&2
    echo "See VIDEO_PRODUCTION_GUIDE.md for adb shell screenrecord commands." >&2
    exit 1
  fi
done

build_variant() {
  local tag="$1"
  local w="$2"
  local h="$3"
  local intro="$DIR/intro_card_${tag}.png"
  local outro="$DIR/outro_card_${tag}.png"
  local out="$DIR/more_framex_promo_${tag}.mp4"
  local tmp="$DIR/.tmp_${tag}"
  mkdir -p "$tmp"

  # Normalize intro/outro cards (3s intro, 4s outro)
  ffmpeg -y -loop 1 -i "$intro" -t 3 -r "$FPS" -vf "scale=${w}:${h}:flags=lanczos,format=yuv420p" -c:v libx264 -crf 18 -an "$tmp/00_intro.mp4"
  ffmpeg -y -loop 1 -i "$outro" -t 4 -r "$FPS" -vf "scale=${w}:${h}:flags=lanczos,format=yuv420p" -c:v libx264 -crf 18 -an "$tmp/08_outro.mp4"

  local idx=1
  local durations=(4 4 5 5 4 4 5)
  for i in "${!REQUIRED[@]}"; do
    local clip="${REQUIRED[$i]}"
    local dur="${durations[$i]}"
    local padded
    padded=$(printf "%02d" "$idx")
    # Center native phone recording cleanly over matching dark canvas with subtle frame
    ffmpeg -y -i "$RAW/$clip" -t "$dur" -r "$FPS" \
      -vf "scale=${w}:${h}:force_original_aspect_ratio=decrease,pad=${w}:${h}:(ow-iw)/2:(oh-ih)/2:color=#090D16,format=yuv420p" \
      -c:v libx264 -crf 18 -an "$tmp/${padded}_${clip}"
    idx=$((idx + 1))
  done

  : > "$tmp/concat.txt"
  for f in "$tmp"/*.mp4; do
    echo "file '$f'" >> "$tmp/concat.txt"
  done

  ffmpeg -y -f concat -safe 0 -i "$tmp/concat.txt" -c:v libx264 -crf 18 -pix_fmt yuv420p "$tmp/video_no_audio.mp4"

  local audio_args=(-an)
  if [[ -f "$RAW/music.wav" ]]; then
    audio_args=(-i "$RAW/music.wav" -shortest -af "loudnorm=I=-14:TP=-1.5:LRA=11" -c:a aac -b:a 192k -ar 48000)
  elif [[ -f "$RAW/music.mp3" ]]; then
    audio_args=(-i "$RAW/music.mp3" -shortest -af "loudnorm=I=-14:TP=-1.5:LRA=11" -c:a aac -b:a 192k -ar 48000)
  fi

  ffmpeg -y -i "$tmp/video_no_audio.mp4" "${audio_args[@]}" \
    -vf "subtitles='${SRT}':force_style='FontName=DejaVu Sans,FontSize=20,PrimaryColour=&H00F8FAFC&,OutlineColour=&H80090D16&,BorderStyle=3,Outline=2,MarginV=48'" \
    -c:v libx264 -preset medium -crf 18 -movflags +faststart "$out"

  rm -rf "$tmp"
  echo "Built: $out"
}

build_variant "16x9" 1920 1080
build_variant "9x16" 1080 1920
