#!/usr/bin/env bash
# extract_video_frames.sh — turn a screen recording into reviewable still frames.
#
# Vesper UI review tooling. Screen recordings of a TV UI are mostly long stretches
# of the same screen; instead of a fixed interval we default to *scene detection*
# so you get roughly one frame per screen/navigation step, which is what a design
# review actually needs.
#
# Usage:
#   ./docs/archive/scripts/extract_video_frames.sh IMG_6227.MOV                # scene detect (default)
#   ./docs/archive/scripts/extract_video_frames.sh IMG_6227.MOV --every 3      # one frame every 3 s
#   ./docs/archive/scripts/extract_video_frames.sh IMG_6227.MOV --every 2 --width 1280
#   ./docs/archive/scripts/extract_video_frames.sh *.MOV --out docs/archive/ui-review/frames
#
# Output: <out>/<video-name>/frame_0001.png ... plus index.txt with timestamps,
# so any frame can be cited in a review as "00:14 — Settings > Appearance".

set -euo pipefail

OUT_ROOT="docs/archive/ui-review/frames"
EVERY=""
WIDTH=1280
SCENE_THRESHOLD=0.12   # 0..1; lower = more sensitive, more frames
MAX_FRAMES=400

usage() { sed -n '2,20p' "$0" | sed 's/^# \{0,1\}//'; exit 0; }

# ---- locate an ffmpeg binary -------------------------------------------------
find_ffmpeg() {
  if command -v ffmpeg >/dev/null 2>&1; then command -v ffmpeg; return 0; fi
  # imageio-ffmpeg ships a static ffmpeg binary — handy on machines without brew/apt
  if command -v python3 >/dev/null 2>&1; then
    local p
    p="$(python3 - <<'PY' 2>/dev/null || true
try:
    import imageio_ffmpeg
    print(imageio_ffmpeg.get_ffmpeg_exe())
except Exception:
    pass
PY
)"
    if [[ -n "${p}" && -x "${p}" ]]; then echo "${p}"; return 0; fi
  fi
  return 1
}

FFMPEG="$(find_ffmpeg)" || {
  cat >&2 <<'EOF'
error: no ffmpeg found.

Install one of:
  macOS          brew install ffmpeg
  Debian/Ubuntu  sudo apt-get install ffmpeg
  any platform   pip install imageio-ffmpeg     # bundled static binary, no admin rights
EOF
  exit 1
}

VIDEOS=()
while [[ $# -gt 0 ]]; do
  case "$1" in
    --out)         OUT_ROOT="$2"; shift 2 ;;
    --every)       EVERY="$2"; shift 2 ;;
    --width)       WIDTH="$2"; shift 2 ;;
    --threshold)   SCENE_THRESHOLD="$2"; shift 2 ;;
    --max)         MAX_FRAMES="$2"; shift 2 ;;
    -h|--help)     usage ;;
    -*)            echo "unknown option: $1" >&2; exit 2 ;;
    *)             VIDEOS+=("$1"); shift ;;
  esac
done

[[ ${#VIDEOS[@]} -eq 0 ]] && usage

for video in "${VIDEOS[@]}"; do
  [[ -f "$video" ]] || { echo "skip (not a file): $video" >&2; continue; }

  name="$(basename "${video%.*}")"
  dest="${OUT_ROOT}/${name}"
  mkdir -p "$dest"

  echo "→ ${video}  →  ${dest}/"

  if [[ -n "$EVERY" ]]; then
    # fixed interval — predictable, good when something must be timed precisely
    filter="fps=1/${EVERY},scale=${WIDTH}:-2"
  else
    # scene detection — roughly one frame per screen change
    filter="select='gt(scene,${SCENE_THRESHOLD})',scale=${WIDTH}:-2"
  fi

  # -vsync vfr keeps the selected frames (not a resampled stream)
  "$FFMPEG" -hide_banner -loglevel error -i "$video" \
    -vf "$filter" -vsync vfr -frames:v "$MAX_FRAMES" \
    "${dest}/frame_%04d.png"

  count=$(find "$dest" -name 'frame_*.png' | wc -l | tr -d ' ')
  echo "   ${count} frames"

  # index.txt — timestamp per frame, so a finding can cite a moment
  : > "${dest}/index.txt"
  for f in "${dest}"/frame_*.png; do
    [[ -e "$f" ]] || continue
    n="$(basename "$f" .png)"
    idx=$((10#${n#frame_}))
    # frame N of an fps=1/k stream sits at N*k seconds
    if [[ -n "$EVERY" ]]; then
      secs=$(( idx * EVERY ))
    else
      secs=$(( idx * 1 ))
    fi
    printf '%s\t%02d:%02d\n' "$(basename "$f")" $((secs/60)) $((secs%60)) >> "${dest}/index.txt"
  done

  if [[ -f "${dest}/index.txt" ]]; then
    echo "   wrote index.txt (approximate timestamps)"
  fi
done

cat <<EOF

Done.

Next: review the frames, or hand them to me. Frames are cheap to commit if they
stay small (${WIDTH}px PNG ≈ 300–900 KB each; add --width 960 for a lighter set).
If you are committing them for a review, prefer:

  ./docs/archive/scripts/extract_video_frames.sh "IMG_6227.MOV" --every 2 --width 960 \\
      --out docs/archive/ui-review/frames

and keep the frame count in the low hundreds.
EOF
