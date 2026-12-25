#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
#
# Runs install.sh and install.sh --uninstall against a fake app-image in a scratch prefix.
# Proves the script's file handling only; it says nothing about the real app-image or a desktop.
set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
scratch="$(mktemp -d)"
trap 'rm -rf "$scratch"' EXIT

fake="$scratch/candlepunch"
mkdir -p "$fake/bin" "$fake/lib"
printf '#!/bin/sh\necho fake\n' > "$fake/bin/candlepunch"
chmod +x "$fake/bin/candlepunch"
echo x > "$fake/lib/app.jar"
prefix="$scratch/prefix"

fail() { echo "test-install: FAIL: $1" >&2; exit 1; }

"$here/install.sh" --prefix "$prefix" "$fake" > /dev/null
[ -x "$prefix/lib/candlepunch/bin/candlepunch" ] || fail "binary not copied"
[ -f "$prefix/lib/candlepunch/lib/app.jar" ] || fail "lib not copied"
[ -L "$prefix/bin/candlepunch" ] || fail "launcher link missing"
grep -q "^Exec=$prefix/lib/candlepunch/bin/candlepunch\$" "$prefix/share/applications/candlepunch.desktop" \
  || fail ".desktop Exec line wrong"

[ -f "$prefix/share/icons/hicolor/512x512/apps/candlepunch.png" ] || fail "icon not installed"
grep -q "^Icon=candlepunch\$" "$prefix/share/applications/candlepunch.desktop" || fail ".desktop Icon line wrong"
if command -v desktop-file-validate >/dev/null; then desktop-file-validate "$prefix/share/applications/candlepunch.desktop" || fail "installed .desktop invalid"; fi

# A second install replaces the first.
echo stale > "$prefix/lib/candlepunch/stale"
"$here/install.sh" --prefix "$prefix" "$fake" > /dev/null
[ ! -e "$prefix/lib/candlepunch/stale" ] || fail "reinstall kept stale files"

"$here/install.sh" --uninstall --prefix "$prefix" > /dev/null
[ ! -e "$prefix/lib/candlepunch" ] || fail "lib dir left behind"
[ ! -e "$prefix/bin/candlepunch" ] && [ ! -L "$prefix/bin/candlepunch" ] || fail "launcher left behind"
[ ! -e "$prefix/share/applications/candlepunch.desktop" ] || fail ".desktop left behind"
[ ! -e "$prefix/share/icons/hicolor/512x512/apps/candlepunch.png" ] || fail "icon left behind"

# A missing app-image is refused.
if "$here/install.sh" --prefix "$prefix" "$scratch/nope" > /dev/null 2>&1; then fail "accepted a missing app-image"; fi

echo "test-install: ok"
