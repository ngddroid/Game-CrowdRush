#!/bin/zsh
# Builds the SoundForge synthesizer and regenerates every game sound into app/src/main/res/raw/.
# Usage: tools/soundforge/build_and_run.sh [extra soundforge args, e.g. --only ui_tap,coin_single]
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
BUILD="$HERE/build"
mkdir -p "$BUILD"

echo "Compiling SoundForge..."
swiftc -O -swift-version 5 -suppress-warnings \
  "$HERE/DSP.swift" "$HERE/Instruments.swift" "$HERE/SFX.swift" "$HERE/Music.swift" "$HERE/Spectro.swift" "$HERE/main.swift" \
  -o "$BUILD/soundforge"

"$BUILD/soundforge" --root "$ROOT" "$@"

echo
echo "afinfo summary:"
for f in "$ROOT"/app/src/main/res/raw/*.(wav|m4a)(N); do
  info="$(afinfo "$f")"
  fmt="$(print -r -- "$info" | grep -m1 'Data format' | sed 's/^ *Data format: *//')"
  dur="$(print -r -- "$info" | grep -m1 'estimated duration' | sed 's/.*duration: *//')"
  printf '%-22s %-70s %s\n' "$(basename "$f")" "$fmt" "$dur"
done
