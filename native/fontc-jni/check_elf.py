#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Fail unless every ELF library named has its loadable segments aligned to 16 KB pages.

Google Play refuses an update whose native code is not. Reads the program headers itself, so it needs no NDK, and
tools/release/android_smoke.py uses the same function on the libraries inside the finished APK.
"""
import struct
import sys

PAGE = 16384
PT_LOAD = 1


def load_alignments(data: bytes) -> list[int]:
    """The alignment of each loadable segment of the ELF file in [data], 32-bit or 64-bit, little-endian."""
    if data[:4] != b"\x7fELF" or data[5] != 1:
        raise ValueError("not a little-endian ELF file")
    wide = data[4] == 2
    if wide:
        (offset,), (size, count) = struct.unpack_from("<Q", data, 32), struct.unpack_from("<HH", data, 54)
    else:
        (offset,), (size, count) = struct.unpack_from("<I", data, 28), struct.unpack_from("<HH", data, 42)
    found = []
    for i in range(count):
        at = offset + i * size
        if struct.unpack_from("<I", data, at)[0] == PT_LOAD:
            found.append(struct.unpack_from("<Q", data, at + 48)[0] if wide else struct.unpack_from("<I", data, at + 28)[0])
    return found


def main() -> int:
    bad = 0
    for path in sys.argv[1:]:
        with open(path, "rb") as f:
            data = f.read()
        alignments = load_alignments(data)
        ok = bool(alignments) and min(alignments) >= PAGE
        bad += not ok
        print(f"{'ok ' if ok else 'BAD'} {path}: {len(data)} bytes, segments aligned to {sorted(set(alignments))}")
    if not sys.argv[1:]:
        print("no libraries to check")
        return 1
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
