#!/bin/zsh
# Builds and runs ArtForge, the procedural art generator for Jelly Legion: Crowd Rush.
# Usage: tools/artforge/run.sh [asset ...]     (no arguments = regenerate everything)
set -euo pipefail
HERE="${0:A:h}"
ROOT="${HERE:h:h}"
mkdir -p "$HERE/build" "$HERE/out"
swiftc -O -swift-version 5 -suppress-warnings \
  -framework AppKit -framework SceneKit -framework Metal -framework CoreImage -framework CoreText \
  "$HERE"/Sources/*.swift -o "$HERE/build/artforge"
"$HERE/build/artforge" "$ROOT" "$@"
