#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Writes a font's outlines, widths and code points as a UFO, for tests that need a real source (needs fontTools).

    python3 tools/ttf_to_ufo.py fonts/HyleDeco-Regular.ttf deco.ufo
"""
import sys
from types import SimpleNamespace

from fontTools.pens.pointPen import SegmentToPointPen
from fontTools.ttLib import TTFont
from fontTools.ufoLib import UFOWriter


def main(source: str, target: str) -> None:
    font = TTFont(source)
    drawn, codes = font.getGlyphSet(), {}
    for code, name in font.getBestCmap().items():
        codes.setdefault(name, []).append(code)
    os2 = font["OS/2"]
    ufo = UFOWriter(target, formatVersion=3)
    ufo.writeInfo(
        SimpleNamespace(
            familyName=font["name"].getBestFamilyName(),
            styleName=font["name"].getBestSubFamilyName(),
            unitsPerEm=font["head"].unitsPerEm,
            ascender=font["hhea"].ascent,
            descender=font["hhea"].descent,
            xHeight=os2.sxHeight,
            capHeight=os2.sCapHeight,
        )
    )
    glyphs = ufo.getGlyphSet()
    for name in font.getGlyphOrder():
        record = SimpleNamespace(width=font["hmtx"][name][0], unicodes=codes.get(name, []))
        glyphs.writeGlyph(name, record, lambda pen, name=name: drawn[name].draw(SegmentToPointPen(pen)))
    glyphs.writeContents()
    ufo.writeLayerContents(["public.default"])
    ufo.writeLib({"public.glyphOrder": font.getGlyphOrder()})


if __name__ == "__main__":
    main(*sys.argv[1:3])
