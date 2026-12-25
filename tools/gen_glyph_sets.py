#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Writes core-font's table of the glyphs Google Fonts asks of a Latin font, and what each accented one is built from.

    python3 tools/gen_glyph_sets.py <folder of googlefonts/glyphsets>    # rewrite GoogleGlyphSetData.kt

The names and the sets come from googlefonts/glyphsets (Apache-2.0; the crate google-fonts-glyphsets 1.1.3 holds the
same files), the parts from Unicode's canonical decompositions with the few changes type design makes to them, below.
"""
import sys
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "core-font/src/commonMain/kotlin/com/asoc/candlepunch/core/font/glyphset/GoogleGlyphSetData.kt"
SETS = [("CORE", "GF_Latin_Core"), ("PLUS", "GF_Latin_Plus"), ("VIETNAMESE", "GF_Latin_Vietnamese")]

COMMA, CEDILLA, CARON = 0x326, 0x327, 0x30C
# Unicode decomposes these with a cedilla, for history's sake; the letters of Latvian, Livonian and Marshallese are drawn with a comma.
COMMA_LETTERS = set("ĢĶķĻļŅņŖŗ")
# A caron beside a letter with an ascender is drawn like an apostrophe.
SLIM_CARON = set("ďľťĽ")
# Not accents, but built from a glyph the font already has. "x2" is the glyph twice, "turned" is it turned half round.
FROM_GLYPHS = {
    0xA0: "0020", 0x2026: "002E x3", 0x201C: "2018 x2", 0x201D: "2019 x2", 0x201E: "201A x2", 0xAB: "2039 x2", 0xBB: "203A x2",
    0xA1: "0021 turned", 0xBF: "003F turned", 0x201A: "002C",
    # The accents on their own, from the ones that combine.
    0x60: "0300 alone", 0xB4: "0301 alone", 0x2C6: "0302 alone", 0x2DC: "0303 alone", 0xAF: "0304 alone", 0x2D8: "0306 alone",
    0x2D9: "0307 alone", 0xA8: "0308 alone", 0x2DA: "030A alone", 0x2DD: "030B alone", 0x2C7: "030C alone", 0xB8: "0327 alone",
    0x2DB: "0328 alone",
    # The letter without its dot, a drawing of its own.
    0x131: "0069 undotted", 0x237: "006A undotted",
}
# A combining mark, from the accent that stands alone, for a font that has only those.
for alone, how in list(FROM_GLYPHS.items()):
    if how.endswith(" alone"):
        FROM_GLYPHS[int(how.split()[0], 16)] = f"{alone:04X} combining"
FROM_GLYPHS[COMMA] = "002C combining"
BY_NAME = {"idotaccent": "0069"}


def codes_of(name_file: Path, nam_folder: Path) -> list[tuple[str, int | None]]:
    nice = [l.strip() for l in (name_file / "nice-names" / f"{nam_folder}.txt").read_text().splitlines() if l.strip() and not l.startswith("#")]
    production = [l.strip() for l in (name_file / "prod-names" / f"{nam_folder}.txt").read_text().splitlines() if l.strip() and not l.startswith("#")]
    from fontTools.agl import toUnicode

    rows = []
    for name, made in zip(nice, production, strict=True):
        text = "" if "." in made else toUnicode(made)
        rows.append((name, ord(text) if len(text) == 1 else None))
    return rows


def recipe(code: int) -> str:
    if code in FROM_GLYPHS:
        return FROM_GLYPHS[code]
    letter = chr(code)
    if letter == "ģ":  # The comma stands above the g, turned.
        return "0067+0326^"
    parts = [ord(c) for c in unicodedata.normalize("NFD", letter)]
    if len(parts) < 2 or not all(unicodedata.combining(chr(c)) for c in parts[1:]):
        return ""
    if letter in COMMA_LETTERS:
        parts = [COMMA if c == CEDILLA else c for c in parts]
    words = [f"{c:04X}" for c in parts]
    if letter in SLIM_CARON:
        words = [w + "'" if w == f"{CARON:04X}" else w for w in words]
    return "+".join(words)


def main(folder: str) -> None:
    base = Path(folder) / "data/results/txt"
    seen: dict[str, str] = {}
    blocks = []
    for constant, file in SETS:
        rows = []
        for name, code in codes_of(base, file):
            if name in seen:
                continue
            seen[name] = constant
            rows.append(" ".join(filter(None, [name, f"{code:04X}" if code is not None else "-", recipe(code) if code is not None else BY_NAME.get(name, "")])))
        lines, line = [], ""
        for row in rows:
            if len(line) + len(row) + 2 > 110:
                lines.append(line)
                line = ""
            line += row + ";"
        lines.append(line)
        blocks.append((constant, file, len(rows), lines))
    text = [
        "// SPDX-License-Identifier: Apache-2.0", "", "package com.asoc.candlepunch.core.font.glyphset", "",
        "// Written by tools/gen_glyph_sets.py from googlefonts/glyphsets (Apache-2.0) and Unicode's decompositions. Do not edit.",
        "// Each entry is `name code-point parts`; GoogleGlyphSet reads it.", "",
    ]
    for constant, file, count, lines in blocks:
        text.append(f"/** {file}: {count} glyphs" + (" that the sets above do not have. */" if constant != "CORE" else ". */"))
        text.append(f"internal const val {constant}_GLYPHS: String =")
        body = [f'    {"    " if i else ""}"{l}"' for i, l in enumerate(lines)]
        text.append(" +\n".join(body))
        text.append("")
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(text).rstrip() + "\n", encoding="utf-8")
    print("wrote", OUT.relative_to(ROOT), [(c, n) for c, _, n, _ in blocks])


if __name__ == "__main__":
    main(sys.argv[1])
