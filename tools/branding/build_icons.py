#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Draws the Candlepunch icon and writes every size the apps ship.

The mark is a candle that is also a lowercase i: the stem and foot are a slab serif, the flag is a run of wax and the dot
is the flame. SMALL is the same mark drawn again for 48 px and under, with a larger flame, a longer run of wax and wider
gaps, so that it doesn't close up or read as an information sign.

Run it from anywhere: python3 tools/branding/build_icons.py (needs cairosvg and Pillow).
"""
import io
from pathlib import Path

import cairosvg
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
BLACK, WAX, FLAME, CORE = "#000000", "#EDEAE4", "#F5A524", "#FFE9A8"

# One flame, on a unit square: x from the wick, y up from it.
OUTLINE = [(.16, 1), (.10, .80, .50, .62, .49, .36), (.48, .15, .22, .02, .03, 0),
           (-.22, -.02, -.47, .13, -.50, .34), (-.54, .60, -.13, .70, .16, 1)]


def flame(x, y, w, h, colour):
    def at(a, b):
        return f"{x + a * w:.1f} {y - b * h:.1f}"
    d = "M" + at(*OUTLINE[0]) + "".join(" C" + " ".join(at(c[k], c[k + 1]) for k in (0, 2, 4)) for c in OUTLINE[1:])
    return f'<path fill="{colour}" d="{d} Z"/>'


def rounded(left, top, right, bottom, drip, stem, foot, serif):
    """The i without its dot. The drip hangs from the flag's left end; its right edge leaves a gap before the stem."""
    (drip_right, drip_end), (stem_left,), r = drip, stem, (drip[0] - left) / 2
    gap = stem_left - drip_right
    s = serif
    return (f'<path fill="{WAX}" d="M{left + 2.2 * r:.0f} {top} H{right} V{foot - s} Q{right} {foot} {right + s} {foot} '
            f'H{right + s * 1.35:.0f} V{bottom} H{stem_left - s * 1.35:.0f} V{foot} H{stem_left - s} Q{stem_left} {foot} {stem_left} {foot - s} '
            f'V{top + 120 + gap / 2:.0f} A{gap / 2} {gap / 2} 0 0 0 {drip_right} {top + 120 + gap / 2:.0f} V{drip_end - r:.0f} '
            f'A{r} {r} 0 0 1 {left} {drip_end - r:.0f} V{top + 2.2 * r:.0f} Q{left} {top} {left + 2.2 * r:.0f} {top} Z"/>')


# The mark on an 1100 square. The small one keeps its edges on sixteenths of it, so they stay sharp at 16 px.
LARGE = (ROOT / "docs/branding/mark.svg")
SMALL_MARK = (rounded(275, 550, 687, 1031, (412, 826), (481,), 893, 69)
              + flame(568, 512, 378, 446, FLAME) + flame(570, 498, 176, 214, CORE))


def picture(mark, size, scale=1.0, corner=0.0, ground=BLACK, inset=0.0):
    """mark on its ground. scale shrinks the mark about the middle; corner rounds the ground; inset leaves a clear margin."""
    box = 1100 * (1 - 2 * inset)
    at, k = 1100 * inset, 1 - 2 * inset
    plate = f'<rect x="{at}" y="{at}" width="{box}" height="{box}" rx="{corner * box}" fill="{ground}"/>' if ground else ""
    shift = 550 * (1 - scale * k)
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1100 1100">{plate}'
           f'<g transform="translate({shift} {shift}) scale({scale * k})">{mark}</g></svg>')
    png = cairosvg.svg2png(bytestring=svg.encode(), output_width=size, output_height=size)
    return Image.open(io.BytesIO(png)).convert("RGBA")


def main():
    text = LARGE.read_text()
    large = text[text.index("<g"):text.rindex("</g>") + 4]
    for_size = lambda s: SMALL_MARK if s <= 48 else large

    def save(image, path, flat=False):
        (image.convert("RGB") if flat else image).save(ROOT / path, optimize=True)

    round_ = 0.225
    save(picture(large, 1100, corner=round_), "docs/branding/app-icon.png")
    save(picture(large, 1024), "app-ios/iosApp/Sources/Assets.xcassets/AppIcon.appiconset/AppIcon.png", flat=True)
    # Android cuts its own shape and only promises to show the middle 66 of 108.
    save(picture(large, 432, scale=.68, ground=None), "app-android/src/main/res/drawable-nodpi/ic_launcher_foreground.png")
    save(picture(large, 512), "fastlane/metadata/android/en-US/images/icon.png")
    save(picture(large, 512, corner=round_), "app-web/src/wasmJsMain/resources/icon-512.png")
    save(picture(large, 180), "app-web/src/wasmJsMain/resources/icon-180.png", flat=True)
    save(picture(SMALL_MARK, 64, corner=round_), "app-web/src/wasmJsMain/resources/icon-64.png")
    save(picture(large, 512, corner=round_), "packaging/linux/icons/candlepunch.png")
    save(picture(large, 256, corner=round_), "packaging/ubuntu-touch/assets-icon.png")

    sizes = [16, 24, 32, 48, 64, 128, 256]
    frames = [picture(for_size(s), s, corner=round_) for s in sizes]
    frames[-1].save(ROOT / "docs/branding/candlepunch.ico", sizes=[(s, s) for s in sizes], append_images=frames[:-1])
    # A Mac icon sits inside a margin, as Apple's grid has it.
    mac = {s: picture(for_size(s), s, corner=round_, inset=.098) for s in (16, 32, 64, 128, 256, 512, 1024)}
    mac[1024].save(ROOT / "docs/branding/candlepunch.icns", append_images=[mac[s] for s in (16, 32, 64, 128, 256, 512)])


if __name__ == "__main__":
    main()
