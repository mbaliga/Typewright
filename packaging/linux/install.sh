#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
#
# Installs Candlepunch's Linux app-image directory (the output of
# `./gradlew :app-desktop:createDistributable`) under a prefix and writes a .desktop entry.
# Local copies only: no network, no root unless the prefix needs it.
#
#   install.sh [--prefix DIR] [APP_IMAGE_DIR]
#   install.sh --uninstall [--prefix DIR]
#
# APP_IMAGE_DIR is the directory holding bin/candlepunch and lib/ (default:
# app-desktop/build/compose/binaries/main/app/candlepunch). Default prefix: ~/.local.
set -euo pipefail

prefix="${HOME}/.local"
app_image="app-desktop/build/compose/binaries/main/app/candlepunch"
uninstall=0

while [ $# -gt 0 ]; do
  case "$1" in
    --prefix) [ $# -ge 2 ] || { echo "install.sh: --prefix needs a directory" >&2; exit 2; }
              prefix="$2"; shift 2 ;;
    --uninstall) uninstall=1; shift ;;
    -h|--help) sed -n '4,13p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    -*) echo "install.sh: unknown option $1" >&2; exit 2 ;;
    *) app_image="$1"; shift ;;
  esac
done

dest="${prefix}/lib/candlepunch"
link="${prefix}/bin/candlepunch"
entry="${prefix}/share/applications/candlepunch.desktop"
icon_src="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/icons/candlepunch.png"
icon="${prefix}/share/icons/hicolor/512x512/apps/candlepunch.png"

if [ "$uninstall" -eq 1 ]; then
  rm -rf "$dest"
  rm -f "$link" "$entry" "$icon"
  echo "Removed Candlepunch from ${prefix}"
  exit 0
fi

if [ ! -x "${app_image}/bin/candlepunch" ]; then
  echo "install.sh: ${app_image}/bin/candlepunch not found or not executable." >&2
  echo "Pass the app-image directory, or build it with ./gradlew :app-desktop:createDistributable" >&2
  exit 1
fi

mkdir -p "${prefix}/lib" "${prefix}/bin" "${prefix}/share/applications" "$(dirname "$icon")"
rm -rf "$dest"
cp -a "$app_image" "$dest"
ln -sfn "${dest}/bin/candlepunch" "$link"

if [ -f "$icon_src" ]; then cp "$icon_src" "$icon"; fi
# StartupWMClass is the AWT window class: the main class with dots as dashes (UNVERIFIED on a
# real desktop; it only affects taskbar grouping and the icon shown for the window).
cat > "$entry" <<DESKTOP
[Desktop Entry]
Type=Application
Name=Candlepunch
Comment=Hand-made letterforms to fonts of Google Fonts quality
Exec=${dest}/bin/candlepunch
Terminal=false
Icon=candlepunch
StartupWMClass=com-asoc-candlepunch-app-desktop-MainKt
Categories=Graphics;2DGraphics;VectorGraphics;
DESKTOP

echo "Installed Candlepunch to ${dest}"
echo "Launcher: ${link} (ensure ${prefix}/bin is on PATH)"
