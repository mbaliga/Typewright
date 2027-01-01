<!-- SPDX-License-Identifier: Apache-2.0 -->
# native/fontc-jni

[fontc](https://github.com/googlefonts/fontc), Google's font compiler in Rust, behind one call: a UFO's path in, a TrueType font out. `:compile`'s `FontcBackend` calls it on Android, on iPhone and iPad, and on a desktop whose Python has no fontmake.

- `src/lib.rs`: `compile(source, output)` returns a report (written, failed or broken down, plus fontc's warnings); two JNI functions put it in front of `FontcNative.kt`, and on iOS three C functions (`include/candlepunch_fontc.h`) in front of the app's Swift shell, which hands them to `IosFontc`. Nothing panics across the boundary: every build runs under `catch_unwind`, and fontc's own jobs report a panic as an error. A running build cannot be interrupted, because fontc offers no way to; see `FontcBackend` for what cancelling does instead.
- `tests/compile.rs`: real builds of a two-glyph UFO, a broken one and a missing one.
- `build.sh android|desktop [--optional]`: builds the libraries into `out/`. Android libraries are for arm64-v8a, armeabi-v7a and x86_64, linked for 16 KB pages, and `check_elf.py` refuses one that is not.
- `build.sh ios`: static libraries for iPhones and for the simulator, one a time from Xcode's build (`app-ios/iosApp/project.yml`).
- `Cargo.lock` is checked in and every build uses it (`--locked`). `rust-toolchain.toml` pins the compiler.

The crates it links are listed in `THIRD_PARTY.md` by `tools/gen_crate_notices.py`; after a version change run that, then `tools/gen_notices.py`.

## Size

Built by CI on 22 December 2026 with fontc 2.0.1, Rust 1.97.0 and the release profile above (optimised for size, one
unit, stripped):

| ABI | Library |
|---|---|
| arm64-v8a | 13.1 MB |
| armeabi-v7a | 9.0 MB |
| x86_64 (emulators, Chromebooks) | 15.6 MB |

The library is stored uncompressed, as Android asks, so that is also what it takes once installed; a phone gets one of
the three from Play, and compressed for the download it is about 5 MB. The universal release APK, which carries all
three, went from 9.3 MiB to 45.4 MiB. The `fontc library` job prints the current sizes and what they are made of in its
summary (`.github/workflows/fontc.yml`).

## Moving to another fontc

Change the version in `Cargo.toml`, run `cargo update -p fontc --precise <version>`, then let the `fontc` workflow run: its parity job compares fonts built with it against fontmake's.
