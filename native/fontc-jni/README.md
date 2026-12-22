<!-- SPDX-License-Identifier: Apache-2.0 -->
# native/fontc-jni

[fontc](https://github.com/googlefonts/fontc), Google's font compiler in Rust, behind one JNI call: a UFO's path in, a TrueType font out. `:compile`'s `FontcBackend` calls it on Android, and on a desktop whose Python has no fontmake.

- `src/lib.rs`: `compile(source, output)` returns a report (written, failed or broken down, plus fontc's warnings); two JNI functions put it in front of `FontcNative.kt`. Nothing panics across the boundary: every build runs under `catch_unwind`, and fontc's own jobs report a panic as an error. A running build cannot be interrupted, because fontc offers no way to; see `FontcBackend` for what cancelling does instead.
- `tests/compile.rs`: real builds of a two-glyph UFO, a broken one and a missing one.
- `build.sh android|desktop [--optional]`: builds the libraries into `out/`. Android libraries are for arm64-v8a, armeabi-v7a and x86_64, linked for 16 KB pages, and `check_elf.py` refuses one that is not.
- `Cargo.lock` is checked in and every build uses it (`--locked`). `rust-toolchain.toml` pins the compiler.

The crates it links are listed in `THIRD_PARTY.md` by `tools/gen_crate_notices.py`; after a version change run that, then `tools/gen_notices.py`.

## Size

Filled in from the `fontc library` job's summary (`.github/workflows/fontc.yml`).

## Moving to another fontc

Change the version in `Cargo.toml`, run `cargo update -p fontc --precise <version>`, then let the `fontc` workflow run: its parity job compares fonts built with it against fontmake's.
