#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Makes app-web's fonts/symbols.ttf: the signs the interface is drawn with that the browser build's own text font has not got.

Compose draws text itself in a browser and cannot reach the device's fonts, so a sign its bundled Roboto lacks would show as an empty box.
Usage: gen_symbols_font.py NotoSansSymbols2-Regular.ttf NotoSansMath-Regular.ttf <out.ttf>   (both from github.com/google/fonts, OFL 1.1)
"""
import sys

from fontTools.fontBuilder import FontBuilder
from fontTools.pens.basePen import DecomposingPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont

SIGNS = "●◐○◌◯✓✔✕✖⋯→←↑↓↗↘↙↖↔↕⇄⇧⌘⌥⌫⏎↵−■□▮▲▼▶◀◆◇★☰─"




class Flat(DecomposingPen):
    """Draws a sign built from others as one drawing of its own."""

    def __init__(self, pen, outlines):
        super().__init__(outlines)
        for step in ("moveTo", "lineTo", "curveTo", "qCurveTo", "closePath", "endPath"):
            setattr(self, step, getattr(pen, step))


glyphs, metrics, cmap = {}, {}, {}
sources = [TTFont(path) for path in sys.argv[1:3]]
for sign in " " + SIGNS:
    source = next((f for f in sources if ord(sign) in f.getBestCmap()), None)
    if source is None:
        sys.exit(f"neither font has {sign}")
    name = f"uni{ord(sign):04X}"
    scale = 1000 / source["head"].unitsPerEm
    outlines = source.getGlyphSet()
    drawn = source.getBestCmap()[ord(sign)]
    pen = TTGlyphPen(None)
    outlines[drawn].draw(Flat(TransformPen(pen, (scale, 0, 0, scale, 0, 0)), outlines))
    glyphs[name], cmap[ord(sign)] = pen.glyph(), name
    metrics[name] = (round(outlines[drawn].width * scale), 0)

made = FontBuilder(1000, isTTF=True)
order = [".notdef", *glyphs]
glyphs[".notdef"], metrics[".notdef"] = TTGlyphPen(None).glyph(), (500, 0)
made.setupGlyphOrder(order)
made.setupCharacterMap(cmap)
made.setupGlyf(glyphs)
made.setupHorizontalMetrics({n: (w, made.font["glyf"][n].xMin if made.font["glyf"][n].numberOfContours else 0) for n, (w, _) in metrics.items()})
made.setupHorizontalHeader(ascent=1069, descent=-293)
made.setupNameTable({
    "familyName": "Candlepunch Signs",
    "styleName": "Regular",
    "copyright": "Copyright 2022 The Noto Project Authors (https://github.com/notofonts/symbols, https://github.com/notofonts/math)",
    "licenseDescription": "This Font Software is licensed under the SIL Open Font License, Version 1.1.",
    "licenseInfoURL": "https://openfontlicense.org",
})
made.setupOS2(sTypoAscender=1069, sTypoDescender=-293, usWinAscent=1069, usWinDescent=293)
made.setupPost()
made.save(sys.argv[3])
