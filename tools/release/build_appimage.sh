#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
#
# Wraps the Linux app image Gradle builds (JRE bundled by jpackage) into one AppImage file.
#
#   ./gradlew :app-desktop:createDistributable
#   APPIMAGETOOL=/path/to/appimagetool-x86_64.AppImage tools/release/build_appimage.sh [output-dir]
#
#   APP_IMAGE          the app-image directory (default: Gradle's own output)
#   APPIMAGE_RUNTIME   a runtime file to embed, so appimagetool downloads nothing itself
#
# Nothing is downloaded here: the `appimage` job of .github/workflows/desktop-linux.yml fetches both files at a
# pinned version and checks their SHA-256. Python, fontmake and Fontbakery are not inside the AppImage; the app
# finds them on the machine it runs on (docs/release/LINUX_PACKAGING.md).
set -euo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
image="${APP_IMAGE:-$root/app-desktop/build/compose/binaries/main/app/candlepunch}"
out="${1:-$root/app-desktop/build/release}"
version="$(sed -n 's/^VERSION_NAME=//p' "$root/version.properties")"
tool="${APPIMAGETOOL:-}"
runtime="${APPIMAGE_RUNTIME:-}"
icon="$root/packaging/linux/icons/candlepunch.png"

[ -d "$image/lib/runtime" ] || { echo "No app image at $image. Run ./gradlew :app-desktop:createDistributable first." >&2; exit 1; }
[ -n "$tool" ] && [ -x "$tool" ] || { echo "Set APPIMAGETOOL to an executable appimagetool (see this script's header)." >&2; exit 1; }
[ -z "$runtime" ] || [ -f "$runtime" ] || { echo "APPIMAGE_RUNTIME is not a file: $runtime" >&2; exit 1; }

appdir="$(mktemp -d)/Candlepunch.AppDir"
trap 'rm -rf "$(dirname "$appdir")"' EXIT
mkdir -p "$appdir/usr" "$out"
cp -a "$image/." "$appdir/usr/"
cp "$icon" "$appdir/candlepunch.png"
cp "$icon" "$appdir/.DirIcon"

cat > "$appdir/candlepunch.desktop" <<'DESKTOP'
[Desktop Entry]
Type=Application
Name=Candlepunch
Comment=Hand-made letterforms to fonts of Google Fonts quality
Exec=candlepunch
Icon=candlepunch
Categories=Graphics;
Terminal=false
DESKTOP

cat > "$appdir/AppRun" <<'APPRUN'
#!/bin/sh
here="$(dirname "$(readlink -f "$0")")"
exec "$here/usr/bin/candlepunch" "$@"
APPRUN
chmod +x "$appdir/AppRun"

file="$out/Candlepunch-$version-$(uname -m).AppImage"
args=(--no-appstream)
[ -z "$runtime" ] || args+=(--runtime-file "$runtime")
# --appimage-extract-and-run lets appimagetool itself run where FUSE is not available (a CI container).
ARCH="$(uname -m)" "$tool" --appimage-extract-and-run "${args[@]}" "$appdir" "$file"
echo "Wrote $file"
