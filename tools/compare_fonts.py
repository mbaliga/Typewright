#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Compare the font fontc built from a project with the one fontmake built from the same project.

    python3 tools/compare_fonts.py <name> <fontmake.ttf> <fontc.ttf>

The two compilers may write the same font in different bytes, so this compares what the fonts say: glyph order,
advance widths and side bearings, the character map, every kerning pair and mark position as a shaper would read them,
which features each script has, the name table, every field of head, hhea, OS/2 and post that describes the font, and
each glyph's outline (its box, and the area it fills). A difference that is known and explained below is printed with its
reason; any other is printed and fails the run (exit 1). Needs fontTools only.
"""
import argparse
import os
import sys

from fontTools.pens.areaPen import AreaPen
from fontTools.pens.boundsPen import BoundsPen
from fontTools.ttLib import TTFont

# Font units. Both compilers round the points of a converted curve to whole units, each in its own way.
BOX_TOLERANCE = 1
# Share of the em square. Each curve may be fitted with its own points within a thousandth of an em of the drawing.
AREA_TOLERANCE = 0.0005

# table.field -> why the two may differ there. Nothing else may.
EXPLAINED = {
    "name.5": "fontc writes its own version after the font's (\";fontc 2.0.1\"), so a font says what built it",
    "head.created": "the time of the build",
    "head.modified": "the time of the build",
    "head.checkSumAdjustment": "a checksum of the bytes",
    "head.fontRevision": "the same version, rounded to a 16.16 number a different way",
}
HEAD = ["unitsPerEm", "macStyle", "lowestRecPPEM", "flags", "fontRevision", "xMin", "yMin", "xMax", "yMax", "fontDirectionHint"]
HHEA = ["ascent", "descent", "lineGap", "advanceWidthMax", "minLeftSideBearing", "minRightSideBearing", "xMaxExtent",
        "caretSlopeRise", "caretSlopeRun", "caretOffset"]
POST = ["formatType", "italicAngle", "underlinePosition", "underlineThickness", "isFixedPitch"]


class Findings:
    def __init__(self) -> None:
        self.unexplained: list[str] = []
        self.explained: dict[str, str] = {}

    def differ(self, where: str, left, right) -> None:
        text = f"{where}: fontmake {left!r}, fontc {right!r}"
        if where in EXPLAINED:
            self.explained[where] = f"{text} ({EXPLAINED[where]})"
        else:
            self.unexplained.append(text)

    def compare(self, where: str, left, right) -> None:
        if left != right:
            self.differ(where, left, right)


def lookups_of(table, tags: set[str]):
    if table is None or not table.table.FeatureList:
        return []
    wanted = {i for f in table.table.FeatureList.FeatureRecord if f.FeatureTag in tags for i in f.Feature.LookupListIndex}
    return [table.table.LookupList.Lookup[i] for i in sorted(wanted)]


def subtables(lookup):
    for subtable in lookup.SubTable:
        yield getattr(subtable, "ExtSubTable", subtable)


def advance_of(value) -> int:
    return getattr(value, "XAdvance", 0) or 0 if value is not None else 0


def kerning(font: TTFont) -> dict[tuple[str, str], int]:
    """Every pair of glyphs that is kerned, with the sum over the kern feature's lookups, as a shaper applies them."""
    glyphs = font.getGlyphOrder()
    total: dict[tuple[str, str], int] = {}
    for lookup in lookups_of(font.get("GPOS"), {"kern"}):
        done: dict[tuple[str, str], int] = {}
        for subtable in subtables(lookup):
            if type(subtable).__name__ != "PairPos":
                continue
            covered = subtable.Coverage.glyphs
            if subtable.Format == 1:
                for first, pairs in zip(covered, subtable.PairSet):
                    for record in pairs.PairValueRecord:
                        done.setdefault((first, record.SecondGlyph), advance_of(record.Value1))
            else:
                classes1, classes2 = subtable.ClassDef1.classDefs, subtable.ClassDef2.classDefs
                for first in covered:
                    row = subtable.Class1Record[classes1.get(first, 0)].Class2Record
                    for second in glyphs:
                        done.setdefault((first, second), advance_of(row[classes2.get(second, 0)].Value1))
        for pair, value in done.items():
            total[pair] = total.get(pair, 0) + value
    return {pair: value for pair, value in total.items() if value}


def marks(font: TTFont) -> dict[tuple[str, str], tuple[int, int]]:
    """Where each mark goes on each base or mark: the offset from the base's origin to the mark's."""
    placed: dict[tuple[str, str], tuple[int, int]] = {}
    for lookup in lookups_of(font.get("GPOS"), {"mark", "mkmk"}):
        for subtable in subtables(lookup):
            kind = type(subtable).__name__
            if kind == "MarkBasePos":
                mark_glyphs, mark_array = subtable.MarkCoverage.glyphs, subtable.MarkArray
                bases, records, field = subtable.BaseCoverage.glyphs, subtable.BaseArray.BaseRecord, "BaseAnchor"
            elif kind == "MarkMarkPos":
                mark_glyphs, mark_array = subtable.Mark1Coverage.glyphs, subtable.Mark1Array
                bases, records, field = subtable.Mark2Coverage.glyphs, subtable.Mark2Array.Mark2Record, "Mark2Anchor"
            else:
                continue
            for mark, mark_record in zip(mark_glyphs, mark_array.MarkRecord):
                for base, record in zip(bases, records):
                    anchor = getattr(record, field)[mark_record.Class]
                    if anchor is not None:
                        at = mark_record.MarkAnchor
                        placed.setdefault((base, mark), (anchor.XCoordinate - at.XCoordinate, anchor.YCoordinate - at.YCoordinate))
    return placed


def substitutions(font: TTFont) -> set[tuple]:
    """Every single and ligature substitution, with the feature it belongs to."""
    found = set()
    table = font.get("GSUB")
    if table is None or not table.table.FeatureList:
        return found
    for feature in table.table.FeatureList.FeatureRecord:
        for index in feature.Feature.LookupListIndex:
            for subtable in subtables(table.table.LookupList.Lookup[index]):
                for name in ("mapping", "ligatures", "alternates"):
                    for source, target in getattr(subtable, name, {}).items():
                        if name == "ligatures":
                            for ligature in target:
                                found.add((feature.FeatureTag, (source, *ligature.Component), ligature.LigGlyph))
                        else:
                            found.add((feature.FeatureTag, source, tuple(target) if isinstance(target, list) else target))
    return found


def features(font: TTFont, tag: str) -> set[tuple[str, str, str]]:
    table = font.get(tag)
    if table is None or not table.table.ScriptList:
        return set()
    records = table.table.FeatureList.FeatureRecord
    found = set()
    for script in table.table.ScriptList.ScriptRecord:
        systems = [("dflt", script.Script.DefaultLangSys)] + [(r.LangSysTag, r.LangSys) for r in script.Script.LangSysRecord]
        for language, system in systems:
            if system is not None:
                found |= {(script.ScriptTag, language, records[i].FeatureTag) for i in system.FeatureIndex}
    return found


def on_a_straight_side(coordinates, ends, flags) -> int:
    """How many on-curve points lie exactly on the line between two on-curve neighbours, where they draw nothing."""
    count, start = 0, 0
    for end in ends:
        ring = range(start, end + 1)
        for k in ring:
            before, after = ring[(k - start) - 1], ring[(k - start + 1) % len(ring)]
            if flags[before] & flags[k] & flags[after] & 1:
                (x0, y0), (x1, y1), (x2, y2) = coordinates[before], coordinates[k], coordinates[after]
                count += (x1 - x0) * (y2 - y1) == (x2 - x1) * (y1 - y0)
        start = end + 1
    return count


def first_differences(left: dict, right: dict, count: int = 5) -> str:
    keys = [k for k in {**left, **right} if left.get(k) != right.get(k)]
    shown = "; ".join(f"{k}: {left.get(k)} / {right.get(k)}" for k in sorted(keys, key=str)[:count])
    return f"{len(keys)} differ, {shown}"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("name")
    parser.add_argument("fontmake")
    parser.add_argument("fontc")
    args = parser.parse_args()
    left, right = TTFont(args.fontmake), TTFont(args.fontc)
    found = Findings()

    found.compare("tables", sorted(set(left.keys()) - {"GlyphOrder"}), sorted(set(right.keys()) - {"GlyphOrder"}))
    order = left.getGlyphOrder()
    found.compare("glyph order", order, right.getGlyphOrder())
    if order != right.getGlyphOrder():
        for line in found.unexplained:
            print("DIFFERENT", line)
        return 1

    found.compare("cmap", left.getBestCmap(), right.getBestCmap())
    for table, fields in (("head", HEAD), ("hhea", HHEA), ("post", POST)):
        for field in fields:
            found.compare(f"{table}.{field}", getattr(left[table], field), getattr(right[table], field))
    for field in sorted(k for k in vars(left["OS/2"]) if not k.startswith("_") and k not in ("tableTag", "panose")):
        found.compare(f"OS/2.{field}", getattr(left["OS/2"], field), getattr(right["OS/2"], field, None))
    found.compare("OS/2.panose", vars(left["OS/2"].panose), vars(right["OS/2"].panose))

    names = [{(n.nameID, n.platformID, n.platEncID, n.langID): n.toUnicode() for n in f["name"].names} for f in (left, right)]
    for key in sorted({**names[0], **names[1]}):
        if names[0].get(key) != names[1].get(key):
            found.differ(f"name.{key[0]}", names[0].get(key), names[1].get(key))

    if "gasp" in left and "gasp" in right:
        found.compare("gasp", left["gasp"].gaspRange, right["gasp"].gaspRange)
    if "prep" in left and "prep" in right:
        found.compare("prep", left["prep"].program.getBytecode(), right["prep"].program.getBytecode())

    for what, read in (("kerning pairs", kerning), ("mark positions", marks)):
        a, b = read(left), read(right)
        print(f"{args.name}: {what}: {len(a)} in fontmake's font, {len(b)} in fontc's")
        if a != b:
            found.unexplained.append(f"{what}: {first_differences(a, b)}")
    found.compare("substitutions", substitutions(left), substitutions(right))
    for tag in ("GPOS", "GSUB"):
        found.compare(f"{tag} features", features(left, tag), features(right, tag))

    em = left["head"].unitsPerEm
    sets = left.getGlyphSet(), right.getGlyphSet()
    worst_box = worst_area = 0.0
    points, idle = [0, 0], [0, 0]
    same = 0
    for glyph in order:
        found.compare(f"advance of {glyph}", left["hmtx"][glyph][0], right["hmtx"][glyph][0])
        boxes, areas = [], []
        for i, glyphs in enumerate(sets):
            box, area = BoundsPen(glyphs), AreaPen(glyphs)
            glyphs[glyph].draw(box)
            glyphs[glyph].draw(area)
            boxes.append(box.bounds)
            areas.append(area.value)
        for i, font in enumerate((left, right)):
            outline = font["glyf"][glyph]
            if outline.numberOfContours:
                coordinates, ends, flags = outline.getCoordinates(font["glyf"])
                points[i] += len(coordinates)
                idle[i] += on_a_straight_side(coordinates, ends, flags)
        same += left["glyf"][glyph] == right["glyf"][glyph]
        if (boxes[0] is None) != (boxes[1] is None):
            found.differ(f"outline of {glyph}", boxes[0], boxes[1])
            continue
        if boxes[0] is None:
            continue
        off = max(abs(a - b) for a, b in zip(*boxes))
        worst_box = max(worst_box, off)
        if off > BOX_TOLERANCE:
            found.differ(f"box of {glyph}", boxes[0], boxes[1])
        drift = abs(areas[0] - areas[1]) / (em * em)
        worst_area = max(worst_area, drift)
        if drift > AREA_TOLERANCE:
            found.differ(f"area of {glyph}", areas[0], areas[1])

    print(f"{args.name}: {len(order)} glyphs, {same} with the very same points; the largest box difference is {worst_box:g} units, "
          f"the largest area difference {worst_area:.6f} of an em square; {points[0]} points in fontmake's font, {points[1]} in fontc's, "
          f"of which {idle[0]} and {idle[1]} lie on a straight side; {os.path.getsize(args.fontmake)} and {os.path.getsize(args.fontc)} bytes")
    for text in found.explained.values():
        print("explained", text)
    for text in found.unexplained:
        print("DIFFERENT", text)
    print(f"{args.name}: {'the same font' if not found.unexplained else str(len(found.unexplained)) + ' unexplained differences'}")
    return 1 if found.unexplained else 0


if __name__ == "__main__":
    sys.exit(main())
