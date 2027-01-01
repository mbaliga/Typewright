#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Checks Candlepunch's licence split (docs/LICENSING.md).

1. Every source file names its licence in an SPDX line: the first line, or the second after a
   shebang. App directories carry FSL-1.1-ALv2; engine, build and tooling directories carry
   Apache-2.0 -- except the handful of files listed by exact path in LICENCE_BY_FILE, third-party
   material embedded directly in a source file (font bytes, ported code), which carry that
   material's own licence instead of their directory's.
2. No Apache-2.0 module depends on an FSL-1.1-ALv2 module, in any source set, tests included.

Every Gradle module and every source file must fall under a directory listed below, so a new
module can't silently inherit a licence.

Run from the repository root:
    python3 tools/check_licences.py          # check; exit 1 on any problem
    python3 tools/check_licences.py --fix    # add missing SPDX lines, then check
"""
import re
import subprocess
import sys
from pathlib import Path

FSL = "FSL-1.1-ALv2"
APACHE = "Apache-2.0"
OFL = "OFL-1.1"
UFO_PORT = "Apache-2.0 AND MIT AND BSD-3-Clause"

# Directory -> licence. The longest matching directory wins.
LICENCE_BY_DIR = {
    "ui": FSL,
    "learn": FSL,  # includes learn/scenes
    "brief": FSL,
    "campaign": FSL,
    "app-android": FSL,
    "app-desktop": FSL,
    "app-web": FSL,
    "app-ios": FSL,  # SwiftUI shell, Xcode spec and the Kotlin framework module
    "core-geometry": APACHE,
    "core-font": APACHE,
    "engine-trace": APACHE,
    "capture-testkit": APACHE,  # test support: synthetic photographs for the capture tests and the golden path
    "engine-construct": APACHE,
    "qa": APACHE,  # includes qa/corpus
    "scripts": APACHE,  # generator and pipeline scripts; scripts/templates is called out below
    # scripts/templates: its only source files are the *-manifest generator *.py scripts, which
    # are Apache-2.0; the sheets, HOW_TO_USE.md and the manifests themselves are CC0 data
    # (scripts/templates/LICENSE), and data files carry no SPDX line.
    "scripts/templates": APACHE,
    "shape-preview": APACHE,
    "compile": APACHE,
    "project": APACHE,  # includes project/storage
    "golden-path": FSL,
    "build-logic": APACHE,
    "tools": APACHE,
    "packaging": APACHE,  # distribution scripts (packaging/linux)
    "native": APACHE,  # native/fontc-jni: fontc, the font compiler, behind JNI for :compile
    # The browser's compiler and checker as the page calls them: engine code, whichever app serves it.
    "app-web/src/wasmJsMain/resources/engine": APACHE,
    "data/scripts": APACHE,
}
# Other people's source, kept as its authors published it but for what its README-CANDLEPUNCH.md names: no header is added.
VENDORED = "native/vendor/"
ROOT_BUILD_FILES = {"settings.gradle.kts": APACHE, "build.gradle.kts": APACHE}

# Exact repo-relative path -> SPDX expression. This exists for the rare source file that is not
# Candlepunch's own code under its directory's licence: third-party material embedded directly in
# a source file (font bytes encoded as a base64 constant, or an algorithm ported line-for-line
# from another project). It overrides LICENCE_BY_DIR, so licence_for() checks it first.
LICENCE_BY_FILE = {
    # Hyle Deco Regular, base64-embedded as core-font's own commonTest cross-check fixture.
    "core-font/src/commonTest/kotlin/com/asoc/candlepunch/core/font/sfnt/HyleDecoRegularTtfBase64.kt": OFL,
    # Hyle Deco Regular, base64-embedded and shipped in the app itself as the "Try the sample" font.
    "ui/src/commonMain/kotlin/com/asoc/candlepunch/ui/imports/BundledSampleFont.kt": OFL,
    # The Brief's cue faces, subset and renamed Modified Versions of OFL families (THIRD_PARTY.md).
    "ui/src/commonMain/kotlin/com/asoc/candlepunch/ui/brief/BriefCueFontData.kt": OFL,
    # Hyle Deco Regular, base64-embedded wasmJsTest fixture for the browser shaping preview.
    "shape-preview/src/wasmJsTest/kotlin/com/asoc/candlepunch/shape/preview/EmbeddedTestFontBytes.kt": OFL,
    # Noto Sans Devanagari Regular, base64-embedded wasmJsTest fixture (real conjunct shaping).
    "shape-preview/src/wasmJsTest/kotlin/com/asoc/candlepunch/shape/preview/EmbeddedNotoSansDevanagariBytes.kt": OFL,
    # UnifrakturMaguntia Book, base64-embedded wasmJsTest fixture (Learn face font resolution).
    "ui/src/wasmJsTest/kotlin/com/asoc/candlepunch/ui/learn/EmbeddedTestFontBytes.kt": OFL,
    # Line-for-line port of fontTools.ufoLib.filenames (MIT) and ufoLib (BSD-3-Clause); both
    # notices are reproduced in full in the file's own header, above its package line.
    "core-font/src/commonMain/kotlin/com/asoc/candlepunch/core/font/ufo/GlyphFileNames.kt": UFO_PORT,
}

COMMENT_BY_SUFFIX = {".kt": "//", ".kts": "//", ".mjs": "//", ".cjs": "//", ".js": "//", ".py": "#", ".sh": "#", ".swift": "//", ".rs": "//"}


def spdx_line(comment: str, licence: str) -> str:
    return f"{comment} SPDX-License-Identifier: {licence}"


def licence_for(path: str) -> str | None:
    if path in LICENCE_BY_FILE:
        return LICENCE_BY_FILE[path]
    if path in ROOT_BUILD_FILES:
        return ROOT_BUILD_FILES[path]
    best = None
    for directory, licence in LICENCE_BY_DIR.items():
        if path.startswith(directory + "/") and (best is None or len(directory) > len(best[0])):
            best = (directory, licence)
    return best[1] if best else None


def repo_files() -> list[str]:
    out = subprocess.run(
        ["git", "ls-files", "--cached", "--others", "--exclude-standard"],
        check=True, capture_output=True, text=True,
    ).stdout
    return sorted({line for line in out.splitlines() if line and not line.startswith(VENDORED) and Path(line).is_file()})


def check_headers(files: list[str], fix: bool) -> list[str]:
    problems = []
    for path in files:
        comment = COMMENT_BY_SUFFIX.get(Path(path).suffix)
        if comment is None:
            continue
        licence = licence_for(path)
        if licence is None:
            problems.append(f"{path}: not under any directory in LICENCE_BY_DIR; classify it")
            continue
        expected = spdx_line(comment, licence)
        text = Path(path).read_text(encoding="utf-8")
        lines = text.split("\n")
        header_index = 1 if lines and lines[0].startswith("#!") else 0
        actual = lines[header_index] if len(lines) > header_index else ""
        if actual == expected:
            continue
        if "SPDX-License-Identifier" in actual:
            problems.append(f"{path}: has '{actual.strip()}', expected '{expected}'")
            continue
        if fix:
            lines[header_index:header_index] = [expected, ""]
            Path(path).write_text("\n".join(lines), encoding="utf-8")
        else:
            problems.append(f"{path}: missing '{expected}' (run with --fix)")
    return problems


def gradle_modules() -> list[str]:
    """Module directories from settings.gradle.kts, e.g. ':qa:corpus' -> 'qa/corpus'."""
    settings = Path("settings.gradle.kts").read_text(encoding="utf-8")
    return sorted({m.replace(":", "/").strip("/") for m in re.findall(r'"(:[\w:-]+)"', settings)})


def check_dependency_direction() -> list[str]:
    problems = []
    for module in gradle_modules():
        licence = licence_for(module + "/build.gradle.kts")
        if licence is None:
            problems.append(f"module :{module.replace('/', ':')} is not classified in LICENCE_BY_DIR")
            continue
        if licence != APACHE:
            continue
        build_file = Path(module) / "build.gradle.kts"
        if not build_file.is_file():
            continue
        for dep in re.findall(r'project\("(:[\w:-]+)"\)', build_file.read_text(encoding="utf-8")):
            dep_dir = dep.replace(":", "/").strip("/")
            if licence_for(dep_dir + "/build.gradle.kts") == FSL:
                problems.append(
                    f":{module.replace('/', ':')} is Apache-2.0 but depends on FSL module {dep} "
                    f"(docs/LICENSING.md: an Apache module may never depend on an FSL module)"
                )
    return problems


def main() -> int:
    fix = "--fix" in sys.argv[1:]
    problems = check_headers(repo_files(), fix) + check_dependency_direction()
    for problem in problems:
        print(problem, file=sys.stderr)
    if problems:
        print(f"\n{len(problems)} licence problem(s).", file=sys.stderr)
        return 1
    print("Licence split OK: every source file has its SPDX line, and no Apache module depends on FSL.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
