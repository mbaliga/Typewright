#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Checks the Play listing under fastlane/metadata against Play's own limits and version.properties.

Fails when a text is missing, empty or over its limit, when the current version code has no release
notes, or when the icon is not a 512 x 512 PNG. It cannot judge whether a sentence is true.
"""
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LIMITS = {"title.txt": 30, "short_description.txt": 80, "full_description.txt": 4000}
NOTES_LIMIT = 500


def version_code(root: Path) -> str:
    for line in (root / "version.properties").read_text(encoding="utf-8").splitlines():
        if line.startswith("VERSION_CODE="):
            return line.split("=", 1)[1].strip()
    raise SystemExit("version.properties has no VERSION_CODE")


def problems(root: Path) -> list[str]:
    listing = root / "fastlane" / "metadata" / "android" / "en-US"
    limits = {**LIMITS, f"changelogs/{version_code(root)}.txt": NOTES_LIMIT}
    found = []
    for name, limit in limits.items():
        path = listing / name
        if not path.is_file():
            found.append(f"{name}: missing")
            continue
        text = path.read_text(encoding="utf-8").strip()
        if not text:
            found.append(f"{name}: empty")
        elif len(text) > limit:
            found.append(f"{name}: {len(text)} characters, Play allows {limit}")
    icon = listing / "images" / "icon.png"
    head = icon.read_bytes()[:24] if icon.is_file() else b""
    if head[:8] != b"\x89PNG\r\n\x1a\n" or struct.unpack(">II", head[16:24]) != (512, 512):
        found.append("images/icon.png: not a 512 x 512 PNG")
    return found


if __name__ == "__main__":
    bad = problems(ROOT)
    for line in bad:
        print("store listing:", line)
    if bad:
        sys.exit(1)
    print("Store listing OK: texts within Play's limits, release notes for this version code, icon 512 x 512.")
