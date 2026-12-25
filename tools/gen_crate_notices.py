#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""The crates inside libcandlepunch_fontc.so and the browser's compile.wasm and check.wasm, for THIRD_PARTY.md.

    python3 tools/gen_crate_notices.py            # rewrite the generated part of THIRD_PARTY.md
    python3 tools/gen_crate_notices.py --check    # exit 1, printing what it should say, when it is out of date

Asks cargo for the crates native/fontc-jni and native/web-engine link on every platform they ship for (normal dependencies only: a build
script, a procedural macro or a test's dependency is not in the library), and writes one row each with its version and
the licence its own manifest states, between the two markers in THIRD_PARTY.md. A crate offered under Apache-2.0 is
used under it; a crate that is not, has its copyright line read from the licence file it ships. Run
tools/gen_notices.py afterwards, which puts THIRD_PARTY.md in the app's About page.
"""
import json
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FONTC = ROOT / "native" / "fontc-jni" / "Cargo.toml"
WEB = ROOT / "native" / "web-engine" / "Cargo.toml"
NOTICES = ROOT / "THIRD_PARTY.md"
BEGIN = "<!-- crates:begin (tools/gen_crate_notices.py) -->"
END = "<!-- crates:end -->"
SHIPPED = [
    *((FONTC, target, "default") for target in ["aarch64-linux-android", "armv7-linux-androideabi", "x86_64-linux-android", "x86_64-unknown-linux-gnu"]),
    (WEB, "wasm32-wasip1", "compile,check"),
]
# What this repository may link (CLAUDE.md: no GPL). A crate that offers none of these stops the check.
ALLOWED = {"Apache-2.0", "MIT", "MIT-0", "BSD-2-Clause", "BSD-3-Clause", "Zlib", "Unicode-3.0", "0BSD", "ISC", "CC0-1.0", "Unlicense", "BSL-1.0"}


def shipped(manifest: Path, target: str, features: str) -> dict[str, dict]:
    metadata = json.loads(
        subprocess.run(
            ["cargo", "metadata", "--locked", "--format-version", "1", "--manifest-path", str(manifest), "--features", features, "--filter-platform", target],
            check=True, capture_output=True, text=True, cwd=manifest.parent,
        ).stdout
    )
    packages = {p["id"]: p for p in metadata["packages"]}
    nodes = {n["id"]: n for n in metadata["resolve"]["nodes"]}
    root = metadata["resolve"]["root"]
    seen, queue = set(), [root]
    while queue:
        at = queue.pop()
        if at in seen:
            continue
        seen.add(at)
        for dep in nodes[at]["deps"]:
            macro = any("proc-macro" in t["kind"] for t in packages[dep["pkg"]]["targets"])
            if not macro and any(k["kind"] is None for k in dep["dep_kinds"]):
                queue.append(dep["pkg"])
    return {i: packages[i] for i in seen if i != root}


def licence_in_file(package: dict) -> str:
    """The licence of a crate whose manifest names a file instead: read from the file, and only Apache-2.0 is known here."""
    if not package["license_file"]:
        return ""
    text = (Path(package["manifest_path"]).parent / package["license_file"]).read_text(encoding="utf-8", errors="replace")
    return "Apache-2.0" if re.match(r"\s*Apache License\s+Version 2\.0", text) else ""


def copyright_of(package: dict) -> str:
    folder = Path(package["manifest_path"]).parent
    for path in sorted(folder.glob("LICEN*")) + sorted(folder.glob("COPYING*")):
        if path.is_file():
            for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
                if re.match(r"\s*(\(c\)|copyright)\s.*(\d{4}|©|\(c\))", line, re.I):
                    return re.sub(r"\s+", " ", line).strip().replace("|", "\\|")
    authors = [re.sub(r"\s*<[^>]*>", "", author) for author in package["authors"]]
    return "no copyright line in the crate; by " + (", ".join(authors) or "an author it does not name")


def render() -> str:
    crates: dict[str, dict] = {}
    for manifest, target, features in SHIPPED:
        crates.update({(p["name"], p["version"]): p for p in shipped(manifest, target, features).values()})
    rows, problems = [], []
    for p in sorted(crates.values(), key=lambda p: (p["name"], p["version"])):
        licence = (p["license"] or licence_in_file(p)).replace("/", " OR ")
        offered = set(re.findall(r"[A-Za-z0-9.\-]+", licence)) - {"OR", "AND", "WITH", "LLVM-exception"}
        if not offered & ALLOWED:
            problems.append(f"{p['name']} {p['version']}: licence {licence or 'not stated'}")
        note = "" if "Apache-2.0" in offered and " AND " not in licence else copyright_of(p)
        rows.append(f"| `{p['name']}` | {p['version']} | {licence} | {note} |")
    if problems:
        sys.exit("crates with a licence this repository does not link:\n  " + "\n  ".join(problems))
    return "\n".join([BEGIN, "", "| Crate | Version | Licence | Copyright, where Apache-2.0 is not on offer |", "|---|---|---|---|", *rows, "", END])


def main() -> int:
    text = NOTICES.read_text(encoding="utf-8")
    start, stop = text.find(BEGIN), text.find(END)
    if start < 0 or stop < 0:
        print(f"THIRD_PARTY.md has no {BEGIN} … {END}")
        return 1
    section = render()
    updated = text[:start] + section + text[stop + len(END):]
    if "--check" in sys.argv[1:]:
        if updated != text:
            print("THIRD_PARTY.md's crate list is out of date. Run python3 tools/gen_crate_notices.py, then tools/gen_notices.py. It should say:")
            print(section)
            return 1
        print("THIRD_PARTY.md names every crate in libcandlepunch_fontc.so.")
        return 0
    NOTICES.write_text(updated, encoding="utf-8")
    print(f"wrote the crate list in {NOTICES.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
