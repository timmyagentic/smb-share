#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
out="${1:-$PWD/../artifacts/mac}"
mkdir -p "$out"
out=$(cd "$out" && pwd)
work=$(mktemp -d "$out/build.XXXXXX")
app="$work/SMB Share Setup.app"
mkdir -p "$app/Contents/MacOS" "$app/Contents/Resources" "$work/Setup.iconset"
cp Info.plist "$app/Contents/"
cp setup.zsh "$app/Contents/Resources/"
chmod 644 "$app/Contents/Resources/setup.zsh"
for arch in arm64 x86_64; do
  xcrun swiftc -parse-as-library -O -target "$arch-apple-macos13.0" Setup.swift -o "$work/$arch"
done
xcrun lipo -create "$work/arm64" "$work/x86_64" -output "$app/Contents/MacOS/Setup"
sed '/^@main struct Setup:/,$d' Setup.swift > "$work/Preview.swift"
xcrun swiftc -parse-as-library -target "$(uname -m)-apple-macos13.0" "$work/Preview.swift" Render.swift -o "$work/render"
"$work/render" "$work/Setup.iconset" --icon
iconutil -c icns "$work/Setup.iconset" -o "$app/Contents/Resources/Setup.icns"
"$work/render" "$out"
if [[ -n "${DEVELOPER_ID:-}" ]]; then
  codesign --force --sign "$DEVELOPER_ID" --timestamp --options runtime "$app"
else
  codesign --force --sign - "$app"
fi
codesign --verify --deep --strict "$app"
archive="$out/SMB-Share-Setup-1.1.zip"
ditto -c -k --keepParent "$app" "$archive"
if [[ -n "${NOTARY_PROFILE:-}" && -n "${DEVELOPER_ID:-}" ]]; then
  xcrun notarytool submit "$archive" --keychain-profile "$NOTARY_PROFILE" --wait
  xcrun stapler staple "$app"
  xcrun stapler validate "$app"
  spctl --assess --type execute "$app"
  ditto -c -k --keepParent "$app" "$archive"
fi
printf '%s\n' "$app" > "$out/bundle-path.txt"
