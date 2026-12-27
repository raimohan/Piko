#!/bin/bash
# Run on macOS with the Xcode Command Line Tools. No network or API credentials needed.
set -euo pipefail
cd "$(dirname "$0")"
app="$PWD/build/Piko.app"
archive="$PWD/build/Piko-macOS-Universal.zip"
if [[ "$(uname -s)" != Darwin ]]; then
  echo "Use this build script on macOS." >&2
  exit 1
fi
xcrun --sdk macosx --show-sdk-path
plutil -lint Info.plist
mkdir -p build
stage="$(mktemp -d "$PWD/build/.piko.XXXXXX")"
trap 'rm -rf "$stage"' EXIT
staged="$stage/Piko.app/Contents"
mkdir -p "$staged/MacOS" "$staged/Resources/UI"
cp Info.plist "$staged/"
cp LICENSE Resources/* "$staged/Resources/"
cp UI/* "$staged/Resources/UI/"
xcrun --sdk macosx clang -arch arm64 -arch x86_64 -mmacosx-version-min=13.3 \
  -fobjc-arc -fblocks -Os -fno-common -Wall -Wextra -Wno-unused-parameter \
  Sources/App.m Sources/Panel.m Sources/Speech.m Sources/Insertion.m \
  -framework Cocoa -framework WebKit -framework AVFoundation \
  -framework ApplicationServices -framework CoreGraphics -framework Carbon -framework Security \
  -Wl,-dead_strip -o "$staged/MacOS/Piko"
xcrun strip -x "$staged/MacOS/Piko"
xcrun lipo "$staged/MacOS/Piko" -verify_arch arm64 x86_64
codesign --force --sign - "$stage/Piko.app"
codesign --verify --strict --verbose=2 "$stage/Piko.app"
ditto -c -k --keepParent "$stage/Piko.app" "$stage/archive.zip"
if [[ -e "$app" ]]; then mv "$app" "$stage/previous.app"; fi
mv "$stage/Piko.app" "$app"
mv "$stage/archive.zip" "$archive"
printf 'Built %s\n' "$app" "$archive"
