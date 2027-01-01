# Third-party software

Every dependency Candlepunch declares or pulls in, with its licence. Recorded at P0 (scaffold),
23 September 2026. **How each licence was verified** is in the last column: *POM* means the
`<licenses>` element of the artifact's own Maven POM (or its parent POM) in the Gradle cache;
*file* means the licence file shipped with the tool or, where the artifact ships none, the
licence file in the upstream repository. Update this file in the same change that adds,
removes or upgrades a dependency (CLAUDE.md).

GPL code is not linked (CLAUDE.md). Nothing here is telemetry or analytics.

## Shipped inside the apps

Resolved from `app-desktop` `testRuntimeClasspath` (a superset of its runtime classpath),
`app-android` `debugUnitTestRuntimeClasspath` (a superset of its debug runtime classpath; the
release variant declares the same dependencies) and `app-web` `wasmJsRuntimeClasspath`: 228
artifacts, all Apache-2.0 by their POMs except the two test-only ones listed further down.

| Component | Version | Licence | Verified |
|---|---|---|---|
| Kotlin standard library (`kotlin-stdlib`, `kotlin-stdlib-wasm-js`) | 2.4.20 | Apache-2.0 | POM |
| Compose Multiplatform: `org.jetbrains.compose.runtime`, `.foundation`, `.ui`, `.animation`, `.material` (ripple, pulled in by `desktop`), `.desktop` | 1.12.1 | Apache-2.0 | POM |
| Compose Multiplatform internals: `org.jetbrains.compose.collection-internal`, `.annotation-internal` | 1.10.0 | Apache-2.0 | POM |
| JetBrains ports of AndroidX: `org.jetbrains.androidx.lifecycle` 2.9.6, `.savedstate` 1.3.6, `.navigationevent` 1.1.0 | as listed | Apache-2.0 | POM |
| AndroidX (Android app, and a few desktop/web artifacts): `activity` 1.13.0 (`activity-compose`), `compose.*` 1.12.1, `lifecycle` 2.11.0, `savedstate` 1.4.0, `navigationevent` 1.1.1, `annotation`, `arch.core`, `autofill`, `collection`, `concurrent`, `core`, `customview`, `emoji2`, `graphics`, `interpolator`, `profileinstaller`, `startup`, `tracing`, `versionedparcelable`, `window` | as resolved | Apache-2.0 | POM |
| AndroidX CameraX (Android app only, for Capture's Camera): `camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view` (and `camera-video` and `auto-value-annotations`, which `camera-view` pulls in) | 1.6.2 | Apache-2.0 | POM. Linked into `app-android` only; not in the desktop or web builds. Compile-verified only: no phone here |
| kotlinx.coroutines | 1.9.0 | Apache-2.0 | POM. Since P9, `shape-preview` also declares `kotlinx-coroutines-core` directly (its own `wasmJsMain`/`wasmJsTest`, `gradle/libs.versions.toml`'s `kotlinx-coroutines` version), pinned to this same 1.9.0 rather than only reached transitively through `ui`'s Compose dependency as before, the same reason `skiko-awt` below already gives — `BrowserFontFaceVisualPreview.renderPng`'s one genuinely async step (`FontFace.load()`) uses its real `Promise<T>.await()` |
| kotlinx.serialization core | 1.7.3 | Apache-2.0 | POM |
| kotlinx-atomicfu | 0.28.0 | Apache-2.0 | POM |
| kotlinx-browser | 0.5.0 | Apache-2.0 | POM. Since P9, `shape-preview` also declares this directly (its own `wasmJsMain`, `gradle/libs.versions.toml`'s `kotlinx-browser` version), pinned to this same 0.5.0 for the same reason as `kotlinx-coroutines-core` above — `BrowserFontFaceVisualPreview`'s typed `Document`/`HTMLCanvasElement`/`CanvasRenderingContext2D` bindings (no Compose dependency of its own to pull them in). Its `org.w3c.dom` package has no `FontFace` binding at all (checked directly against its own 0.5.0 klib before writing that class), so `FontFace` itself is bound by hand in `BrowserFontFaceVisualPreview.kt` — see that file's own KDoc |
| `org.jetbrains:annotations` | 23.0.0 | Apache-2.0 | POM |
| JSpecify | 1.0.0 | Apache-2.0 | POM |
| Guava `listenablefuture` | 1.0 | Apache-2.0 | POM |
| AndroidX libraries the Android release variant also resolves, mostly through CameraX's `camera-view`: `appcompat` 1.1.0 and `appcompat-resources`, `cursoradapter`, `drawerlayout`, `fragment`, `viewpager`, `vectordrawable` and `vectordrawable-animated`, `exifinterface` 1.4.2, `media3-common`, `-container`, `-muxer` 1.9.0, `camera.featurecombinationquery` 1.6.2, `camera.viewfinder:viewfinder-core` 1.5.1 | as listed | Apache-2.0 | POM. Found by `tools/check_resolved_dependencies.py` against `app-android`'s `releaseRuntimeClasspath`, which the debug-test classpath above does not cover. Android only |
| Dagger 2.59 (`com.google.dagger:dagger`, from `camera-core`), `jakarta.inject:jakarta.inject-api` 2.0.1, `javax.inject:javax.inject` 1 | as listed | Apache-2.0 | POM. Android only |
| Annotation-only libraries behind `media3-common`: `com.google.code.findbugs:jsr305` 3.0.2 (Apache-2.0), `com.google.errorprone:error_prone_annotations` 2.28.0 (Apache-2.0), `com.google.j2objc:j2objc-annotations` 3.0.0 (Apache-2.0), `org.checkerframework:checker-qual` 3.43.0 (MIT) | as listed | Apache-2.0 and MIT, as named | POM. Android only |
| Skiko (`skiko`, `skiko-awt`, `skiko-awt-runtime-linux-x64`, `skiko-wasm-js`, `skiko-js-wasm-runtime`) | 0.150.1 | Apache-2.0 | POM; file (JetBrains/skiko `LICENSE`). Since P8, `shape-preview` also declares `skiko-awt`/`skiko-awt-runtime-linux-x64` directly (its own `desktopMain`/`desktopTest`, `gradle/libs.versions.toml`'s `skiko` version), pinned to this same 0.150.1 rather than only reached transitively through `ui`'s Compose dependency as before |
| `org.jetbrains.runtime:jbr-api` | 1.9.0 | Apache-2.0 | POM. Not declared by any module directly; pulled in transitively by Compose Multiplatform's desktop UI artifact (`org.jetbrains.compose.ui:ui-desktop`) onto `app-desktop`'s `runtimeClasspath` only (`./gradlew :app-desktop:dependencies --configuration runtimeClasspath`; a 1.5.0 constraint is raised to 1.9.0) — `app-android` and `app-web` never resolve it |
| xmlutil core (`io.github.pdvrieze.xmlutil:core`, `core-jvm`, `core-wasm-js`), used by `core-font`'s UFO 3 / glif reader | 1.0.2 | Apache-2.0 | POM. Resolved via `:core-font:dependencies`: the `jvm`/`wasmJs` platform artifacts pull in nothing beyond `kotlin-stdlib` — `core-font` uses xmlutil's raw pull-parser API, not `xmlutil-serialization`, so `kotlinx-serialization-core` 1.11.0 (declared only on xmlutil's common-metadata variant) is never resolved into a classpath and does not collide with Compose's 1.7.3 |
| kotlinx.serialization JSON (`org.jetbrains.kotlinx:kotlinx-serialization-json`, `-json-jvm`, `-json-wasm-js`; pulls in `kotlinx-serialization-core`, `-core-jvm`, `-core-wasm-js`), used by `qa:corpus`'s node-economy data loader (P1), directly on `jvmMain` only by `qa`'s `FontspectorCliChecker` to parse a `fontspector --json` report as a generic `JsonElement` tree (P1-qa; no `@Serializable` classes of its own, so `qa` does not apply the `kotlin-serialization` compiler plugin), by `learn:scenes`'s `LearnFaceResources` to parse `data/learn-faces/manifest.json` into `@Serializable LearnFaceEntry`/`LearnFaceManifestFile` (P6, Learn UI half), and since P9 by `compile`'s `HostedBuildProtocol` to encode/decode the hosted build endpoint's request/response JSON (`docs/HOSTED_BUILD_ENDPOINT.md`) | 1.11.0 | Apache-2.0 | POM. Resolved via `:qa:corpus:dependencies`, `:qa:dependencies`, `:learn:scenes:dependencies` and `:compile:dependencies` (`jvmRuntimeClasspath` and `wasmJsRuntimeClasspath`): only `kotlinx-serialization-core`/`-core-jvm`/`-core-wasm-js` 1.11.0 beyond `kotlin-stdlib` on both platforms, the same 1.11.0 xmlutil's common-metadata variant already names above, so none of them collide. `ui` depends on `qa`, `learn:scenes` and `compile` directly, all of which reach this artifact, so this reaches the apps' runtime classpath even though no app module names it directly |
| AppImage type 2 runtime (`AppImage/type2-runtime`), the small loader at the front of the Linux `.AppImage` file and in no other download | 20251108 | MIT; it statically links libfuse (LGPL-2.1), squashfuse (BSD-2-Clause), zstd (BSD-3-Clause), zlib (Zlib) and musl (MIT) | unverified: none of these licence files was opened here; read them before publishing an AppImage. Pinned by sha256 in `desktop-linux.yml`; its source is at `github.com/AppImage/type2-runtime` |

### Inside Skiko's native and Wasm binaries

Skiko's jars and klibs carry no licence or NOTICE files, but `libskiko-linux-x64.so`
statically contains Skia and Skia's third-party libraries. Presence was checked from symbols
in `libskiko-linux-x64.so` 0.150.1 (for example `SkShaper`, `hb_buffer_create`,
`FT_Init_FreeType`, `u_errorName`, `png_create_read_struct`, `inflateInit`,
`XML_ParserCreate`, `jpeg_CreateDecompress`, `WebPDecode`). The web build's `skiko.wasm` is
stripped of names, so its contents were not checked; assume the same set until they are.
The Android app does not use Skiko; it draws with the platform's own Skia. Licences were read
from each upstream repository's licence file, not from a versioned copy.

| Library | Licence | Verified |
|---|---|---|
| Skia | BSD-3-Clause | file (google/skia `LICENSE`) |
| HarfBuzz | "Old MIT" | file (harfbuzz `COPYING`) |
| ICU | Unicode License v3 | file (unicode-org/icu `LICENSE`) |
| FreeType | FreeType License (FTL) or GPL-2.0, at the user's choice; Candlepunch uses it under the FTL | file (freetype `LICENSE.TXT`) |
| libpng | PNG Reference Library License v2 | file (libpng `LICENSE`) |
| zlib | Zlib | file (zlib `LICENSE`) |
| Expat | MIT | file (libexpat `COPYING`) |
| libjpeg-turbo | IJG and BSD-3-Clause (plus zlib for part of the SIMD code) | file (libjpeg-turbo `LICENSE.md`) |
| libwebp | BSD-3-Clause | file (libwebp `COPYING`) |

The BSD-style licences and the FTL require their notices in the documentation of binary
distributions. About & licences (S23) shows every entry in this file, these nine included, in
the Android, desktop and web builds alike; it is generated from this file (`tools/gen_notices.py`).

## Inside the app's own font compiler (fontc) and checker (Fontspector)

`libcandlepunch_fontc.so` (`native/fontc-jni`) is fontc, Google's font compiler in Rust, and Fontspector, Google Fonts' own checks, with
every crate they link, in one library: in the Android app, and in the Linux app for a computer with no Python. The web app carries the same compiler as
`engine/compile.wasm`, and Google Fonts' own checks, Fontspector, as `engine/check.wasm` (`native/web-engine`). fontc's own
licence is MIT or Apache-2.0 and Fontspector's is Apache-2.0; they and every crate below that offers Apache-2.0 are used under it (the text is in `LICENSES/`). For a crate
that does not, the last column has the copyright line its MIT, Unicode or Zlib notice asks to keep; those three licence
texts follow the list, so the app shows them too, and are in `LICENSES/`. The list is generated from Cargo's own resolution
(`tools/gen_crate_notices.py`), and CI fails when it is out of date.

<!-- crates:begin (tools/gen_crate_notices.py) -->

| Crate | Version | Licence | Copyright, where Apache-2.0 is not on offer |
|---|---|---|---|
| `adler2` | 2.0.1 | 0BSD OR MIT OR Apache-2.0 |  |
| `aho-corasick` | 1.1.5 | Unlicense OR MIT | Copyright (c) 2015 Andrew Gallant |
| `allocator-api2` | 0.2.22 | MIT OR Apache-2.0 |  |
| `android_system_properties` | 0.1.7 | MIT OR Apache-2.0 |  |
| `ansi_term` | 0.12.1 | MIT | Copyright (c) 2014 Benjamin Sago |
| `arrayvec` | 0.7.9 | MIT OR Apache-2.0 |  |
| `base64` | 0.23.1 | MIT OR Apache-2.0 |  |
| `bitflags` | 2.13.2 | MIT OR Apache-2.0 |  |
| `borsh` | 1.9.0 | MIT OR Apache-2.0 |  |
| `bstr` | 1.14.0 | MIT OR Apache-2.0 |  |
| `bumpalo` | 3.20.4 | MIT OR Apache-2.0 |  |
| `bytecount` | 0.6.9 | Apache-2.0 OR MIT |  |
| `bytemuck` | 1.25.2 | Zlib OR Apache-2.0 OR MIT |  |
| `byteorder-lite` | 0.1.0 | Unlicense OR MIT | Copyright (c) 2015 Andrew Gallant |
| `bytes` | 1.12.2 | MIT | Copyright (c) 2018 Carl Lerche |
| `candlepunch-fontc` | 1.0.0 | Apache-2.0 |  |
| `candlepunch-gf-check` | 1.0.0 | Apache-2.0 |  |
| `cesu8` | 1.1.0 | Apache-2.0 OR MIT |  |
| `cfg-if` | 1.0.5 | MIT OR Apache-2.0 |  |
| `chrono` | 0.4.46 | MIT OR Apache-2.0 |  |
| `close_already` | 0.3.5 | MIT OR Apache-2.0 |  |
| `color_quant` | 1.1.0 | MIT | Copyright (c) 2016 PistonDevelopers |
| `combine` | 4.6.10 | MIT | Copyright (c) 2015 Markus Westerlind |
| `constant_time_eq` | 0.6.2 | CC0-1.0 OR MIT-0 OR Apache-2.0 |  |
| `crc32fast` | 1.5.6 | MIT OR Apache-2.0 |  |
| `crossbeam-channel` | 0.5.17 | MIT OR Apache-2.0 |  |
| `crossbeam-deque` | 0.8.8 | MIT OR Apache-2.0 |  |
| `crossbeam-epoch` | 0.9.21 | MIT OR Apache-2.0 |  |
| `crossbeam-utils` | 0.8.23 | MIT OR Apache-2.0 |  |
| `deranged` | 0.5.9 | MIT OR Apache-2.0 |  |
| `edit-distance` | 2.2.2 | Apache-2.0 |  |
| `either` | 1.19.0 | MIT OR Apache-2.0 |  |
| `equivalent` | 1.0.3 | Apache-2.0 OR MIT |  |
| `euclid` | 0.22.14 | MIT OR Apache-2.0 |  |
| `fdeflate` | 0.3.7 | MIT OR Apache-2.0 |  |
| `fea-rs` | 2.0.0 | MIT OR Apache-2.0 |  |
| `fixedbitset` | 0.3.2 | MIT OR Apache-2.0 |  |
| `flate2` | 1.1.11 | MIT OR Apache-2.0 |  |
| `fnv` | 1.0.7 | Apache-2.0  OR  MIT |  |
| `foldhash` | 0.2.0 | Zlib | Copyright (c) 2024 Orson Peters |
| `font-types` | 0.12.7 | MIT OR Apache-2.0 |  |
| `fontbe` | 2.0.0 | MIT OR Apache-2.0 |  |
| `fontc` | 2.0.1 | MIT OR Apache-2.0 |  |
| `fontdrasil` | 2.0.0 | MIT OR Apache-2.0 |  |
| `fontir` | 2.0.0 | MIT OR Apache-2.0 |  |
| `fontra2fontir` | 0.6.0 | MIT OR Apache-2.0 |  |
| `fontspector-checkapi` | 1.10.2 | MIT OR Apache-2.0 |  |
| `fontspector-profile-googlefonts` | 1.10.4 | Apache-2.0 |  |
| `fontspector-profile-opentype` | 1.9.2 | Apache-2.0 |  |
| `fontspector-profile-universal` | 1.10.3 | Apache-2.0 |  |
| `freetype-rs` | 0.39.0 | Apache-2.0 |  |
| `getrandom` | 0.2.17 | MIT OR Apache-2.0 |  |
| `getrandom` | 0.4.4 | MIT OR Apache-2.0 |  |
| `gf-metadata` | 0.2.5 | Apache-2.0 |  |
| `gif` | 0.14.2 | MIT OR Apache-2.0 |  |
| `glob` | 0.3.4 | MIT OR Apache-2.0 |  |
| `glob-match` | 0.2.1 | MIT | Copyright (c) 2023 Devon Govett |
| `glyphs-reader` | 2.0.0 | MIT OR Apache-2.0 |  |
| `glyphs2fontir` | 2.0.0 | MIT OR Apache-2.0 |  |
| `google-fonts-axisregistry` | 0.6.0 | Apache-2.0 |  |
| `google-fonts-glyphsets` | 1.1.3 | Apache-2.0 |  |
| `google-fonts-languages` | 0.7.12 | Apache-2.0 |  |
| `google-fonts-subsets` | 0.202602.1 | Apache-2.0 |  |
| `harfrust` | 0.13.3 | MIT | Copyright (c) HarfBuzz developers |
| `hashbrown` | 0.17.2 | MIT OR Apache-2.0 |  |
| `humansize` | 2.1.3 | MIT OR Apache-2.0 |  |
| `iana-time-zone` | 0.1.65 | MIT OR Apache-2.0 |  |
| `icu_collections` | 2.1.1 | Unicode-3.0 | Copyright © 2020-2024 Unicode, Inc. |
| `icu_locale_core` | 2.4.0 | Unicode-3.0 | Copyright © 2020-2024 Unicode, Inc. |
| `icu_properties` | 2.1.2 | Unicode-3.0 | Copyright © 2020-2024 Unicode, Inc. |
| `icu_properties_data` | 2.1.2 | Unicode-3.0 | Copyright © 2020-2024 Unicode, Inc. |
| `icu_provider` | 2.4.0 | Unicode-3.0 | Copyright © 2020-2024 Unicode, Inc. |
| `image` | 0.25.10 | MIT OR Apache-2.0 |  |
| `indexmap` | 2.15.0 | Apache-2.0 OR MIT |  |
| `interpolatable` | 2.0.0 | MIT OR Apache-2.0 |  |
| `itertools` | 0.13.0 | MIT OR Apache-2.0 |  |
| `itertools` | 0.15.0 | MIT OR Apache-2.0 |  |
| `itoa` | 1.0.19 | MIT OR Apache-2.0 |  |
| `jni` | 0.21.1 | MIT OR Apache-2.0 |  |
| `jni-sys` | 0.3.1 | MIT OR Apache-2.0 |  |
| `jni-sys` | 0.4.1 | MIT OR Apache-2.0 |  |
| `kurbo` | 0.13.2 | Apache-2.0 OR MIT |  |
| `lazy_static` | 1.5.1 | MIT OR Apache-2.0 |  |
| `libc` | 0.2.192 | MIT OR Apache-2.0 |  |
| `libm` | 0.2.16 | MIT | Copyright (c) 2018 Jorge Aparicio |
| `linesweeper` | 0.5.0 | MIT OR Apache-2.0 |  |
| `litemap` | 0.8.3 | Unicode-3.0 | Copyright © 2020-2024 Unicode, Inc. |
| `lock_api` | 0.4.14 | MIT OR Apache-2.0 |  |
| `log` | 0.4.35 | MIT OR Apache-2.0 |  |
| `matchers` | 0.2.0 | MIT | Copyright (c) 2019 Eliza Weisman |
| `matrixmultiply` | 0.2.4 | MIT OR Apache-2.0 |  |
| `memchr` | 2.8.4 | Unlicense OR MIT | Copyright (c) 2015 Andrew Gallant |
| `miniz_oxide` | 0.8.9 | MIT OR Zlib OR Apache-2.0 |  |
| `miniz_oxide` | 0.9.1 | MIT OR Zlib OR Apache-2.0 |  |
| `moxcms` | 0.8.2 | BSD-3-Clause OR Apache-2.0 |  |
| `munkres` | 0.5.2 | BSD-3-Clause | Copyright (c) 2015, Michael Neumann |
| `mutually_exclusive_features` | 0.1.0 | MIT OR Apache-2.0 |  |
| `ndarray` | 0.14.0 | MIT OR Apache-2.0 |  |
| `norad` | 0.19.2 | MIT OR Apache-2.0 |  |
| `nu-ansi-term` | 0.50.3 | MIT | Copyright (c) 2014 Benjamin Sago |
| `num-complex` | 0.3.1 | MIT OR Apache-2.0 |  |
| `num-conv` | 0.2.2 | MIT OR Apache-2.0 |  |
| `num-integer` | 0.1.47 | MIT OR Apache-2.0 |  |
| `num-traits` | 0.2.19 | MIT OR Apache-2.0 |  |
| `num_threads` | 0.1.8 | MIT OR Apache-2.0 |  |
| `once_cell` | 1.21.4 | MIT OR Apache-2.0 |  |
| `ordered-float` | 5.5.1 | MIT | Copyright (c) 2015 Jonathan Reem |
| `papergrid` | 0.18.0 | MIT | Copyright (c) 2021 Maxim Zhiburt |
| `parking_lot` | 0.12.5 | MIT OR Apache-2.0 |  |
| `parking_lot_core` | 0.9.12 | MIT OR Apache-2.0 |  |
| `phf` | 0.11.3 | MIT | Copyright (c) 2014-2022 Steven Fackler, Yuki Okushi |
| `phf_shared` | 0.11.3 | MIT | Copyright (c) 2014-2022 Steven Fackler, Yuki Okushi |
| `pin-project-lite` | 0.2.19 | Apache-2.0 OR MIT |  |
| `plist` | 1.11.0 | MIT | Copyright (c) 2015 Edward Barnard |
| `png` | 0.18.1 | MIT OR Apache-2.0 |  |
| `polycool` | 0.4.0 | MIT OR Apache-2.0 |  |
| `potential_utf` | 0.1.6 | Unicode-3.0 | Copyright © 2020-2024 Unicode, Inc. |
| `powerfmt` | 0.2.1 | MIT OR Apache-2.0 |  |
| `ppv-lite86` | 0.2.21 | MIT OR Apache-2.0 |  |
| `prost` | 0.13.5 | Apache-2.0 |  |
| `protobuf` | 3.7.2 | MIT | Copyright (c) 2019 Stepan Koltsov |
| `protobuf-support` | 3.7.2 | MIT | Copyright (c) 2019 Stepan Koltsov |
| `pxfm` | 0.2.3 | BSD-3-Clause OR Apache-2.0 |  |
| `quick-xml` | 0.42.0 | MIT | Copyright (c) 2016 Johann Tuffe |
| `rand` | 0.8.8 | MIT OR Apache-2.0 |  |
| `rand_chacha` | 0.3.1 | MIT OR Apache-2.0 |  |
| `rand_core` | 0.6.4 | MIT OR Apache-2.0 |  |
| `rawpointer` | 0.2.1 | MIT OR Apache-2.0 |  |
| `rayon` | 1.12.0 | MIT OR Apache-2.0 |  |
| `rayon-core` | 1.13.0 | MIT OR Apache-2.0 |  |
| `read-fonts` | 0.43.3 | MIT OR Apache-2.0 |  |
| `read-fonts` | 0.46.0 | MIT OR Apache-2.0 |  |
| `read-fonts` | 0.47.0 | MIT OR Apache-2.0 |  |
| `regex` | 1.13.2 | MIT OR Apache-2.0 |  |
| `regex-automata` | 0.4.19 | MIT OR Apache-2.0 |  |
| `regex-syntax` | 0.8.12 | MIT OR Apache-2.0 |  |
| `reqwest` | 0.12.28 | Apache-2.0 |  |
| `rustc-hash` | 2.1.5 | Apache-2.0 OR MIT |  |
| `ryu` | 1.0.23 | Apache-2.0 OR BSL-1.0 |  |
| `same-file` | 1.0.6 | Unlicense OR MIT | Copyright (c) 2017 Andrew Gallant |
| `scopeguard` | 1.2.0 | MIT OR Apache-2.0 |  |
| `scraper` | 0.29.0 | Apache-2.0 |  |
| `semver` | 1.0.28 | MIT OR Apache-2.0 |  |
| `serde` | 1.0.230 | MIT OR Apache-2.0 |  |
| `serde_core` | 1.0.230 | MIT OR Apache-2.0 |  |
| `serde_ignored` | 0.1.14 | MIT OR Apache-2.0 |  |
| `serde_json` | 1.0.157 | MIT OR Apache-2.0 |  |
| `serde_spanned` | 1.1.3 | MIT OR Apache-2.0 |  |
| `serde_yaml` | 0.9.34+deprecated | MIT OR Apache-2.0 |  |
| `serde_yaml_ng` | 0.10.0 | MIT | Copyright 2024 Antoine Catton |
| `shaperglot` | 1.2.2 | Apache-2.0 |  |
| `sharded-slab` | 0.1.7 | MIT | Copyright (c) 2019 Eliza Weisman |
| `simd-adler32` | 0.3.10 | MIT | Copyright (c) [2021] [Marvin Countryman] |
| `similar` | 3.3.0 | Apache-2.0 |  |
| `siphasher` | 1.0.6 | MIT OR Apache-2.0 |  |
| `skrifa` | 0.46.2 | MIT OR Apache-2.0 |  |
| `skrifa` | 0.49.0 | MIT OR Apache-2.0 |  |
| `skrifa` | 0.50.0 | MIT OR Apache-2.0 |  |
| `smallvec` | 1.16.7 | MIT OR Apache-2.0 |  |
| `smol_str` | 0.3.7 | MIT OR Apache-2.0 |  |
| `stable_deref_trait` | 1.2.1 | MIT OR Apache-2.0 |  |
| `stringcase` | 0.4.0 | MIT | Copyright (c) Takayuki Sato |
| `tabled` | 0.22.0 | MIT | Copyright (c) 2021 Maxim Zhiburt |
| `testing_table` | 0.3.0 | MIT | Copyright (c) 2021 Maxim Zhiburt |
| `thiserror` | 1.0.69 | MIT OR Apache-2.0 |  |
| `thiserror` | 2.0.21 | MIT OR Apache-2.0 |  |
| `thread_local` | 1.1.10 | MIT OR Apache-2.0 |  |
| `time` | 0.3.55 | MIT OR Apache-2.0 |  |
| `time-core` | 0.1.9 | MIT OR Apache-2.0 |  |
| `tinystr` | 0.8.5 | Unicode-3.0 | Copyright © 2020-2024 Unicode, Inc. |
| `tinyvec` | 1.13.3 | Zlib OR Apache-2.0 OR MIT |  |
| `toml` | 1.2.3+spec-1.1.0 | MIT OR Apache-2.0 |  |
| `toml_datetime` | 1.1.3+spec-1.1.0 | MIT OR Apache-2.0 |  |
| `toml_parser` | 1.1.7+spec-1.1.0 | MIT OR Apache-2.0 |  |
| `tracing` | 0.1.45 | MIT | Copyright (c) 2019 Tokio Contributors |
| `tracing-chrome` | 0.7.2 | MIT | Copyright (c) 2020 Thoren Paulson |
| `tracing-core` | 0.1.37 | MIT | Copyright (c) 2019 Tokio Contributors |
| `tracing-log` | 0.2.0 | MIT | Copyright (c) 2019 Tokio Contributors |
| `tracing-subscriber` | 0.3.24 | MIT | Copyright (c) 2019 Tokio Contributors |
| `typed-path` | 0.13.0 | MIT OR Apache-2.0 |  |
| `ufo2fontir` | 2.0.0 | MIT OR Apache-2.0 |  |
| `unicode-canonical-combining-class` | 1.0.0 | Apache-2.0 |  |
| `unicode-joining-type` | 1.0.0 | Apache-2.0 |  |
| `unicode-normalization` | 0.1.26 | (MIT OR Apache-2.0) AND Unicode-3.0 | Copyright (c) 2015 The Rust Project Developers |
| `unicode-properties` | 0.1.5 | (MIT OR Apache-2.0) AND Unicode-3.0 | Copyright (c) 2015 The Rust Project Developers |
| `unicode-script` | 0.5.9 | MIT OR Apache-2.0 |  |
| `unicode-width` | 0.2.3 | MIT OR Apache-2.0 |  |
| `unicode_names2` | 4.0.0 | (MIT OR Apache-2.0) AND Unicode-DFS-2016 | Copyright (c) 2014 Huon Wilson |
| `unsafe-libyaml` | 0.2.11 | MIT | no copyright line in the crate; by David Tolnay |
| `walkdir` | 2.5.1 | Unlicense OR MIT | Copyright (c) 2015 Andrew Gallant |
| `wasi` | 0.11.1+wasi-snapshot-preview1 | Apache-2.0 WITH LLVM-exception OR Apache-2.0 OR MIT |  |
| `weezl` | 0.1.12 | MIT OR Apache-2.0 |  |
| `winnow` | 1.0.5 | MIT | no copyright line in the crate; by an author it does not name |
| `write-fonts` | 0.52.0 | MIT OR Apache-2.0 |  |
| `write-fonts` | 0.55.0 | MIT OR Apache-2.0 |  |
| `write-fonts` | 0.56.0 | MIT OR Apache-2.0 |  |
| `writeable` | 0.6.4 | Unicode-3.0 | Copyright © 2020-2024 Unicode, Inc. |
| `yeslogic-unicode-blocks` | 0.2.0 | MIT | Copyright (c) 2024 YesLogic Pty. Ltd. |
| `yoke` | 0.8.4 | Unicode-3.0 | Copyright © 2020-2024 Unicode, Inc. |
| `zerocopy` | 0.8.66 | BSD-2-Clause OR Apache-2.0 OR MIT |  |
| `zerofrom` | 0.1.8 | Unicode-3.0 | Copyright © 2020-2024 Unicode, Inc. |
| `zeroize` | 1.9.2 | Apache-2.0 OR MIT |  |
| `zerotrie` | 0.2.5 | Unicode-3.0 | Copyright © 2020-2024 Unicode, Inc. |
| `zerovec` | 0.11.9 | Unicode-3.0 | Copyright © 2020-2024 Unicode, Inc. |
| `zip` | 9.10.1 | MIT | Copyright (c) 2014 Mathijs van de Nes |
| `zlib-rs` | 0.6.10 | Zlib | (C) 2024 Trifecta Tech Foundation |
| `zmij` | 1.0.23 | MIT | no copyright line in the crate; by David Tolnay |
| `zopfli` | 0.8.4 | Apache-2.0 |  |
| `zune-core` | 0.5.6 | MIT OR Apache-2.0 OR Zlib |  |
| `zune-jpeg` | 0.5.19 | MIT OR Apache-2.0 OR Zlib |  |

<!-- crates:end -->

The MIT License, which each crate above that says so is used under, with its own copyright line:

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
documentation files (the "Software"), to deal in the Software without restriction, including without limitation the
rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit
persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the
Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR
OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

The zlib License, for `foldhash` and `zlib-rs`:

This software is provided 'as-is', without any express or implied warranty. In no event will the authors be held
liable for any damages arising from the use of this software.

Permission is granted to anyone to use this software for any purpose, including commercial applications, and to alter
it and redistribute it freely, subject to the following restrictions:

1. The origin of this software must not be misrepresented; you must not claim that you wrote the original software. If
you use this software in a product, an acknowledgment in the product documentation would be appreciated but is not
required.

2. Altered source versions must be plainly marked as such, and must not be misrepresented as being the original
software.

3. This notice may not be removed or altered from any source distribution.

The Unicode License V3, for the crates whose line names Unicode, Inc.:

COPYRIGHT AND PERMISSION NOTICE

Copyright © 1991-2023 Unicode, Inc.

NOTICE TO USER: Carefully read the following legal agreement. BY DOWNLOADING, INSTALLING, COPYING OR OTHERWISE USING
DATA FILES, AND/OR SOFTWARE, YOU UNEQUIVOCALLY ACCEPT, AND AGREE TO BE BOUND BY, ALL OF THE TERMS AND CONDITIONS OF
THIS AGREEMENT. IF YOU DO NOT AGREE, DO NOT DOWNLOAD, INSTALL, COPY, DISTRIBUTE OR USE THE DATA FILES OR SOFTWARE.

Permission is hereby granted, free of charge, to any person obtaining a copy of data files and any associated
documentation (the "Data Files") or software and any associated documentation (the "Software") to deal in the Data
Files or Software without restriction, including without limitation the rights to use, copy, modify, merge, publish,
distribute, and/or sell copies of the Data Files or Software, and to permit persons to whom the Data Files or Software
are furnished to do so, provided that either (a) this copyright and permission notice appear with all copies of the
Data Files or Software, or (b) this copyright and permission notice appear in associated Documentation.

THE DATA FILES AND SOFTWARE ARE PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT
LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT OF THIRD PARTY
RIGHTS.

IN NO EVENT SHALL THE COPYRIGHT HOLDER OR HOLDERS INCLUDED IN THIS NOTICE BE LIABLE FOR ANY CLAIM, OR ANY SPECIAL
INDIRECT OR CONSEQUENTIAL DAMAGES, OR ANY DAMAGES WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN
AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF OR IN CONNECTION WITH THE USE OR
PERFORMANCE OF THE DATA FILES OR SOFTWARE.

Except as contained in this notice, the name of a copyright holder shall not be used in advertising or otherwise to
promote the sale, use or other dealings in these Data Files or Software without prior written authorization of the
copyright holder.

## Tests only (never shipped)

| Component | Version | Licence | Verified |
|---|---|---|---|
| `kotlin-test`, `kotlin-test-junit` | 2.4.20 | Apache-2.0 | POM |
| JUnit 4 (`app-android` host tests, via `kotlin-test-junit`) | 4.13.2 | EPL-1.0 | POM |
| `kotlinx-coroutines-test` (`project`'s common tests: virtual time for autosave; since P11 WP3, `project:storage`'s common tests too) | 1.9.0 | Apache-2.0 | POM; the same version as `kotlinx-coroutines-core` above |
| `androidx.test:runner`, `androidx.test:rules` (P11 WP3's `app-android` instrumented tests, `docs/PROJECT_MODEL.md` §13) | 1.7.0 | Apache-2.0 | POM |
| `androidx.test.ext:junit` (same) | 1.3.0 | Apache-2.0 | POM |
| `androidx.test.uiautomator:uiautomator` (same: drives S02's folder-picker dialog by resource id) | 2.4.0 | Apache-2.0 | POM |
| `androidx.test:orchestrator` (same: `app-android/build.gradle.kts`'s `testInstrumentationRunnerArguments["clearPackageData"]`/`androidTestUtil`) | 1.6.1 | Apache-2.0 | POM |
| Hamcrest core (via JUnit 4) | 1.3 | BSD-3-Clause ("New BSD License") | POM (parent) |
| Karma and launchers (`app-web` browser test), mocha: part of KGP's npm tooling below | — | MIT | package.json |

## Build tooling (never shipped)

| Component | Version | Licence | Verified |
|---|---|---|---|
| Gradle, including the committed wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/`) | 9.7.1 | Apache-2.0 | file (distribution `LICENSE`); the wrapper scripts carry Gradle's own Apache-2.0 notice and SPDX line |
| Kotlin Gradle plugin, Compose compiler Gradle plugin, Kotlin serialization compiler plugin (`org.jetbrains.kotlin.plugin.serialization`, applied by `qa:corpus` for its `@Serializable` data classes) | 2.4.20 | Apache-2.0 | POM |
| Compose Multiplatform Gradle plugin | 1.12.1 | Apache-2.0 | POM |
| Android Gradle plugin | 9.4.1 | Apache-2.0 | POM |
| Spotless Gradle plugin | 8.10.2 | Apache-2.0 | POM |
| ktlint (`ktlint-cli`, rule engine, standard rules), run by Spotless | 1.8.0 | MIT | POM |
| Node.js, downloaded by KGP from nodejs.org for Wasm builds and tests (npm comes with it) | 26.2.0 | MIT (plus the notices of its bundled components in the same file) | file (`LICENSE` in the Node distribution) |
| Binaryen (`wasm-opt`), downloaded by KGP from Binaryen's GitHub releases, or the npm package `binaryen` when `-Pcandlepunch.wasmOpt` points at it | version_130 | Apache-2.0 | file (WebAssembly/binaryen `LICENSE`) |
| KGP's npm tooling in `~/.kotlin/kotlin-npm-tooling`: webpack 5, webpack-cli, webpack-dev-server, Karma (JetBrains' fork, `github:Kotlin/karma#6.4.5`), mocha, TypeScript, sass and loaders, 415 packages | pinned by KGP | MIT 330, ISC 32, Apache-2.0 28, BSD-3-Clause 12, BSD-2-Clause 6, BlueOak-1.0.0 4, 0BSD 1, Python-2.0 1 (`argparse`), CC-BY-4.0 1 (`caniuse-lite`, data) | each package's `package.json` |
| XcodeGen, installed by `brew install` in the iOS workflow to generate the Xcode project from `app-ios/iosApp/project.yml` (build tooling on macOS runners only; not shipped, not pinned by version in the workflow) | unverified | MIT | not checked: this container has no Homebrew access; confirm at first run |
| appimagetool, downloaded by the Linux workflow to wrap the app-image into an `.AppImage` (pinned by sha256; not shipped) | 1.9.1 | MIT | unverified: licence file not opened |
| Clickable (`clickable-ut`), pip-installed in the Ubuntu Touch workflow to build clicks (build tooling only; not shipped) | 8.10.0 | GPL-3.0 (its PyPI metadata; not linked, only run as a tool) | unverified: licence read from the wheel metadata only, file not opened |
| Clickable CI Docker images `clickable/ci-ut24.04-1.x-arm64` and `-amd64`, used by that workflow to build and click-review (pinned by digest; not shipped) | digest of 2026-11-17 | unverified (image contents not inspected) | unverified |
| Skiko arm64 native runtime `skiko-awt-runtime-linux-arm64` (same pin as the x64 one; bundled in the Ubuntu Touch click's app-image on an arm64 host) | 0.150.1 | Apache-2.0 | POM (HTTP 200 on Maven Central; licence not re-read) |
| Skiko native runtimes for a Mac and Windows, `skiko-awt-runtime-macos-arm64` and `skiko-awt-runtime-windows-x64` (same pin; each bundled in that system's installer) | 0.150.1 | Apache-2.0 | POM (read on Maven Central, 23 December 2026) |
| Android command-line tools zip, downloaded by the Ubuntu Touch workflow on the arm64 runner (sha256 pinned) | 11076708 | Android Software Development Kit License Agreement | not re-read |
| GitHub Actions: `actions/setup-python` v6.3.0 (Ubuntu Touch workflow) | — | MIT | unverified (SHA read from the tag with `git ls-remote`) |
| Android SDK platform 37.0, build-tools 36.0.0 | — | Android Software Development Kit License Agreement | accepted in the SDK's `licenses/` |
| GitHub Actions: `actions/upload-artifact` v4.6.2 | — | MIT | unverified (SHA read from the tag with `git ls-remote`; licence file not opened) |
| GitHub Actions: `actions/checkout` v7, `actions/setup-java` v6 | — | MIT | file (`LICENSE`) |
| Rust 1.97.0 (rustc, cargo, clippy, rustfmt), installed by rustup, and the Android NDK's linker, which build `native/fontc-jni` | 1.97.0; the NDK on the runner | MIT OR Apache-2.0 for Rust; the Android SDK licence for the NDK. Rust's standard library is linked into the library | file (rust-lang/rust `LICENSE-APACHE`) |
| GitHub Actions: `actions/cache` v4, `ReactiveCircus/android-emulator-runner` v2 (`fontc` workflow; the cache in the iOS workflow too) | — | MIT; Apache-2.0 | file (each repository's `LICENSE`) |
| GitHub Actions: `gradle/actions/setup-gradle` v6, used with `cache-provider: basic` | — | MIT for the action and basic caching; its default "enhanced caching" is a proprietary component, which CI does not enable | file (`LICENSE`, `DISTRIBUTION.md`) |

Webpack writes its MIT-licensed runtime bootstrap into `candlepunch.js`. The production bundle
carries no licence banners, which is one more reason the web app needs a licences page.

## Python tools the desktop app runs (not bundled, not linked)

Check's layer one and the desktop compile run these as separate programs in the Python on the person's own
computer (`CANDLEPUNCH_PYTHON`, else `python3` on the PATH). Candlepunch installs none of them, ships none of them
in any app and links none of them; the apps only start them and read what they print. The versions below are the
ones `tools/requirements-golden-path.txt` pins, which CI installs into a virtualenv and the golden path runs.
Licences were read from each distribution's own metadata and licence file in that virtualenv.

| Component | Version | Licence | Verified |
|---|---|---|---|
| fontmake (`fontmake[pathops]`): compiles a UFO to a TTF | 3.12.2 | Apache-2.0 | package metadata |
| fontTools, which fontmake and Fontbakery both run on | 4.67.0 | MIT | package metadata |
| ufo2ft, the compiler fontmake drives | 3.9.1 | MIT | package metadata |
| skia-pathops (`pathops`), which removes overlaps and accepts quadratic outlines | 0.9.2 | BSD-3-Clause | package metadata |
| Fontbakery (`fontbakery[googlefonts]`), run as `python -m fontbakery check-googlefonts --skip-network` | 0.12.10 | Apache-2.0 | file (`LICENSE.txt` in the distribution) |
| The data packages Fontbakery's Google Fonts profile imports, pinned together because pip's resolver, left alone, picks a set that does not install: `gflanguages` 0.6.5, `glyphsets` 1.0.0, `axisregistry` 0.4.16, `shaperglot` 0.5.1, `gfsubsets` 2025.11.4 | as listed | Apache-2.0 | file (each distribution's licence file) |
| The other packages pip resolves for the above (for example ufoLib2, defcon, booleanOperations, compreffor, cffsubr, uharfbuzz, freetype-py, protobuf, beautifulsoup4) | as resolved | Apache-2.0, MIT or BSD-3-Clause, each as its own metadata says | package metadata; they are not enumerated here, and `pip list` in the virtualenv names them |
| ttfautohint, only if it is on the PATH, run as a separate program to hint the build | not installed here | FreeType License or GPL-2.0 (a separate program, never linked) | not checked here; recorded from its own project's documentation |

## Ported (reimplemented in Kotlin; not linked as a binary dependency)

| Component | Source | Licence | Notes |
|---|---|---|---|
| UFO glyph-name-to-file-name algorithm (`core-font`'s `com.asoc.candlepunch.core.font.ufo.userNameToFileName`, `handleFileNameClash1/2`) | `fontTools.ufoLib.filenames` (`fontTools` 4.66.0), itself copied from `ufoLib` (`unified-font-object/ufoLib`, commit `8747da7`) | MIT (fontTools) and BSD-3-Clause (ufoLib) | Ported line-for-line so `core-font`'s UFO writer produces exactly the `.glif` file names a real UFO tool (RoboFont, FontForge) would; both licences' notices (fontTools' MIT notice, copyright 2017 Just van Rossum, and ufoLib's BSD-3-Clause notice, copyright 2005-2016 the RoboFab developers: Erik van Blokland, Tal Leming, Just van Rossum) are reproduced in full in `GlyphFileNames.kt`'s own header, above its `package` line. |

## Fetched for Learn lesson content

Real webfonts, not code, so they get their own section rather than a row in "Shipped inside
the apps": the seventeen faces `data/scripts/fetch_learn_faces.py` fetches from
`google/fonts` for the Learn strand's scenes (CANDLEPUNCH_BUILD_BRIEF.md §9,
docs/LESSONS_SCAFFOLD.md §1 — "every example is a real font loaded at build time", never
bundled as an image of type). Ten are the Lineages on-stage faces (one per era, crossfaded
live on the scrubber); seven are the "identify-it" exercise-bank faces
(docs/LESSONS_SCAFFOLD.md §2's own list), never shown on stage before the learner is quizzed
on them. Files live under `data/learn-faces/<slug>/`, one directory per family, each with the
Regular-weight font file (static or variable — `METADATA.pb`'s own listed file, no static
instancing needed for lesson rendering) and that family's licence text
(`OFL.txt`/`LICENSE.txt`, whichever `METADATA.pb`'s `license:` field names). The exact
filename, copyright string, designer and source URL for every face are in
`data/learn-faces/manifest.json`, generated by the same script and never hand-edited (this
repository's `data/` convention). Fetched from **google/fonts commit
`23e54b51ddffbc7713c583748e3bd86f62b1fa4a`** (pinned via `git ls-remote`, the same method
`build_node_economy_corpus.py` uses — see that script's own `resolve_source_commit`), 24
September 2026.

| Family | Copyright | Licence |
|---|---|---|
| EB Garamond | Copyright 2017 The EB Garamond Project Authors | OFL-1.1 |
| Libre Baskerville | Copyright 2012 The Libre Baskerville Project Authors | OFL-1.1 |
| Playfair Display | Copyright 2017 The Playfair Display Project Authors, RFN "Playfair Display" | OFL-1.1 |
| Zilla Slab | Copyright 2017, The Mozilla Foundation | OFL-1.1 |
| Work Sans | Copyright 2019 The Work Sans Project Authors | OFL-1.1 |
| Limelight | Copyright (c) 2010 by Sorkin Type Co, RFN "Limelight" | OFL-1.1 |
| Jost | Copyright 2020 The Jost Project Authors | OFL-1.1 |
| Source Sans 3 | © 2023 Adobe, RFN "Source" | OFL-1.1 |
| Inter | Copyright 2016 The Inter Project Authors | OFL-1.1 |
| UnifrakturMaguntia | Copyright (c) 2010 j. 'mach' wust, RFN "UnifrakturMaguntia"; Copyright (c) 2009 Peter Wiegel | OFL-1.1 |
| Libre Bodoni | Copyright 2012 The Libre Bodoni Project Authors | OFL-1.1 |
| Poppins | Copyright 2020 The Poppins Project Authors | OFL-1.1 |
| Libre Franklin | Copyright 2020 The Libre Franklin Project Authors | OFL-1.1 |
| Roboto Slab | Copyright 2018 The Roboto Slab Project Authors | **Apache-2.0** (`METADATA.pb`'s `license:` field reads `"APACHE2"`, not `"OFL"` — the one family here that is not OFL-licensed; see `docs/OPEN_QUESTIONS.md` item 31) |
| Cormorant | Copyright 2015 The Cormorant Project Authors | OFL-1.1 |
| Open Sans | Copyright 2020 The Open Sans Project Authors | OFL-1.1 |
| Josefin Sans | Copyright 2010 The Josefin Sans Project Authors, RFN "Josefin Sans" | OFL-1.1 |

Verified from each family's own `METADATA.pb` at the pinned commit (`license:` field) and
its licence text file, fetched alongside the font and stored next to it — not hand-typed.
See `data/learn-faces/manifest.json` for the exact per-family source URLs, designer and
category fields, and SHA-256 of each downloaded file. A handful were spot-checked as real,
loadable sfnt fonts (not HTML error pages or truncated downloads) by
`learn/scenes/src/jvmTest/.../LearnFacesRealFontValidationTest.kt`, which in fact checks
every one of the seventeen through `core-font`'s own production `readSfntFont`.

## Embedded for the Brief's visual cues

The Brief shows each answer in a real typeface (docs/BRIEF.md). `data/scripts/build_brief_cues.py`
subsets the families fetched from `google/fonts` (the commit pinned in
`data/brief-cues/manifest.json`) to Basic Latin, instances variable fonts at the weight shown, and
renames each "Candlepunch Cue <Key>", a Modified Version under the SIL Open Font License 1.1
that keeps any Reserved Font Name off it. The bytes ship as base64 in
`ui/.../ui/brief/BriefCueFontData.kt` (classified OFL-1.1 in `tools/check_licences.py`);
each family's licence text is in `data/brief-cues/<family>-OFL.txt`. The generator
uses `fontTools`/`skia-pathops` as build tooling only, never shipped.

| Family | Copyright | Licence |
|---|---|---|
| Jost | Copyright 2020 The Jost Project Authors (https://github.com/indestructible-type/Jost) | OFL-1.1 |
| Work Sans | Copyright 2019 The Work Sans Project Authors (https://github.com/weiweihuanghuang/Work-Sans) | OFL-1.1 |
| Inter | Copyright 2016 The Inter Project Authors (https://github.com/rsms/inter) | OFL-1.1 |
| Source Sans 3 | Copyright 2010-2020 Adobe (http://www.adobe.com/), with Reserved Font Name 'Source' | OFL-1.1 |
| EB Garamond | Copyright 2017 The EB Garamond Project Authors (https://github.com/octaviopardo/EBGaramond12) | OFL-1.1 |
| Libre Baskerville | Copyright 2012 The Libre Baskerville Project Authors (https://github.com/impallari/Libre-Baskerville) | OFL-1.1 |
| Playfair Display | Copyright 2017 The Playfair Display Project Authors (https://github.com/clauseggers/Playfair-Display), with Reserved Font Name "Playfair Display" | OFL-1.1 |
| Zilla Slab | Copyright 2017, The Mozilla Foundation | OFL-1.1 |
| Limelight | Copyright (c) 2010 by Sorkin Type Co with Reserved Font Name Limelight. This Font Software is licensed under the SIL Open Font License, Version 1.1. T | OFL-1.1 |
| Poiret One | Copyright 2011 The Poiret One Project Authors (https://github.com/alexeiva/poiretone) | OFL-1.1 |
| Michroma | Copyright 2011 The Michroma Project Authors (https://github.com/googlefonts/Michroma-font) | OFL-1.1 |
| Orbitron | Copyright 2018 The Orbitron Project Authors (https://github.com/theleagueof/orbitron), with Reserved Font Name: "Orbitron". | OFL-1.1 |
| League Gothic | Copyright 2020 The League Gothic Project Authors (https://github.com/theleagueof/league-gothic) | OFL-1.1 |
| Varela Round | Copyright 2023 The Varela Round Project Authors (https://github.com/alefalefalef/Varela-Round-Hebrew/), with Reserved Font Names 'Varela' and 'Varela  | OFL-1.1 |
| Voltaire | Copyright 2011 The Voltaire Project Authors (https://github.com/SorkinType/Voltaire) | OFL-1.1 |
| Dancing Script | Copyright 2016 The Dancing Script Project Authors (https://github.com/googlefonts/DancingScript), with Reserved Font Name "Dancing Script". | OFL-1.1 |
| UnifrakturMaguntia | Copyright (c) 2010 j. 'mach' wust with Reserved Font Name UnifrakturMaguntia. Copyright (c) 2009 Peter Wiegel. This Font Software is licensed under th | OFL-1.1 |
| Abril Fatface | Copyright (c) 2011, Copyright (c) 2011, TypeTogether (www.type-together.com), with Reserved Font Names "Abril" and "Abril Fatface" | OFL-1.1 |
| Space Mono | Copyright 2016 The Space Mono Project Authors (https://github.com/googlefonts/spacemono) | OFL-1.1 |

## Embedded in the Brief prototype: IBM Plex

The V1 screens canvas (`ui/v1-screens/`) is set in IBM Plex Sans and IBM Plex Mono, so the Brief's
design prototype (`ui/v1-screens/brief/`, a design source, never shipped in the apps) embeds them
as base64 `@font-face` rules at build time. The six files in `ui/v1-screens/fonts/` are the
originals, byte for byte, from https://github.com/IBM/plex (`packages/plex-sans` and
`packages/plex-mono`, `fonts/complete/ttf`, Plex Sans 3.005 and Plex Mono 2.005). They are not
subset, instanced or renamed, so this redistributes the Original Version and keeps the Reserved
Font Name "Plex" intact (OFL-1.1 condition 3 applies to Modified Versions). The licence text, which
names the Reserved Font Name, is `ui/v1-screens/fonts/IBMPlex-OFL.txt`. The apps themselves do not
bundle Plex yet (`docs/OPEN_QUESTIONS.md` item 9 and 140).

| Family | Weights | Copyright | Licence |
|---|---|---|---|
| IBM Plex Sans | 400, 500, 600 | Copyright 2018 IBM Corp. with Reserved Font Name "Plex" | OFL-1.1 |
| IBM Plex Mono | 400, 500, 600 | Copyright 2017 IBM Corp. with Reserved Font Name "Plex" | OFL-1.1 |

## Embedded in the explorer

`ui/candlepunch-explorer.html` embeds 11 real fonts as base64 `@font-face` rules (licensing pass,
25 Sep 2026): Hyle Deco, this project's own font, and ten subsets of Google Fonts families
(20-22 glyphs each), subsetted to the explorer's own sample glyphs. Copyright lines are exactly
as each font's own name ID 0 states them; the full licence text for all 11 is
`ui/OFL-explorer-fonts.txt`, pointed to from an HTML comment at the top of the explorer file
itself. Four of the ten subsets started with a Reserved Font Name, which OFL-1.1 condition 3
forbids a Modified Version (a subset is one) from keeping — each was renamed inside its own
`name` table (only that table touched; every other table, and `head` apart from its
`checksumAdjustment`, verified byte-identical to the original subset).

| CSS alias | Family | Copyright | Licence | Notes |
|---|---|---|---|---|
| `HyleDeco` | Hyle Deco | Copyright 2026 The Hyle Deco Project Authors | OFL-1.1 | This project's own font (`fonts/OFL.txt`), not a Google Fonts subset. |
| `ex-garalde` | EB Garamond | Copyright 2017 The EB Garamond Project Authors | OFL-1.1 | |
| `ex-transitional` | Libre Baskerville | Copyright 2012 The Libre Baskerville Project Authors | OFL-1.1 | |
| `ex-didone` | Playfair Display, RFN "Playfair Display" | Copyright 2017 The Playfair Display Project Authors | OFL-1.1 | Renamed inside the font to "Explorer Didone". |
| `ex-geometric` | Jost | Copyright 2020 The Jost Project Authors | OFL-1.1 | |
| `ex-grotesque` | Work Sans | Copyright 2019 The Work Sans Project Authors | OFL-1.1 | |
| `ex-neogrotesque` | Inter | Copyright 2016 The Inter Project Authors | OFL-1.1 | |
| `ex-humanist` | Source Sans 3, RFN "Source" | © 2023 Adobe | OFL-1.1 | Renamed inside the font to "Explorer Humanist". |
| `ex-slab` | Zilla Slab | Copyright 2017, The Mozilla Foundation | OFL-1.1 | |
| `ex-artdeco` | Limelight, RFN "Limelight" | Copyright (c) 2010 by Sorkin Type Co | OFL-1.1 | Renamed inside the font to "Explorer Art Deco". |
| `ex-blackletter` | UnifrakturMaguntia, RFN "UnifrakturMaguntia" | Copyright (c) 2010 j. 'mach' wust; Copyright (c) 2009 Peter Wiegel | OFL-1.1 | Renamed inside the font to "Explorer Blackletter". |

## The template pack's Noto reference layers

`scripts/templates/hyle-all-templates.zip` (CC0-1.0, `scripts/templates/LICENSE`) is the owner's
own template pack and is never modified by this repository's tooling; its sha256 is recorded in
the `*-manifest.json` files beside it. Its non-Latin sheets each carry a `reference_delete_me`
layer, deleted before export (`HOW_TO_USE.md`), holding a faint reference glyph copied from a
Noto font — not CC0 like the rest of the sheet:

| Sheets | Source font | Copyright | Licence |
|---|---|---|---|
| Hiragana, Katakana | Noto Sans JP | (c) 2014-2021 Adobe (http://www.adobe.com/), with Reserved Font Name 'Source' | OFL-1.1 |
| Devanagari | Noto Sans Devanagari | Copyright 2022 The Noto Project Authors (`github.com/notofonts/devanagari`) | OFL-1.1 |
| Naskh | Noto Naskh Arabic | Copyright 2022 The Noto Project Authors (`github.com/notofonts/arabic`) | OFL-1.1 |
| Nastaliq (12 of 49 sheets) | Noto Nastaliq Urdu | Copyright 2022 The Noto Project Authors (`github.com/notofonts/nastaliq`) | OFL-1.1 |

Latin has no reference layer. Noto Sans JP's copyright verified from its own name ID 0, fetched
from `google/fonts` (`ofl/notosansjp/NotoSansJP[wght].ttf`, main branch, 25 Sep 2026, not
committed here); the other three are the same families already in `fonts/` (see below) and
Noto Nastaliq Urdu's copyright as given by the review that found this gap. Full licence text:
`scripts/templates/OFL.txt`.

## Already in the repository before P0

| Component | Licence | Notes |
|---|---|---|
| fontTools (used by `data/scripts/build_node_economy_corpus.py` and `data/scripts/build_script_node_economy_corpus.py`) | MIT | Not installed or run by the build. |
| Playwright (used by `tools/explorer-shots.mjs`) | Apache-2.0 | Resolved from the machine's global install, not a project dependency. |
| Hyle Deco Regular and Italic in `fonts/` (Copyright 2026 The Hyle Deco Project Authors) | OFL-1.1 | Verified from the fonts' name table (IDs 0 and 13); the full licence text is now in `fonts/OFL.txt`. Regular ships inside the app itself: `ui`'s `imports/BundledSampleFont.kt` embeds a byte-for-byte copy (base64 text, so every target can open it with no file access) in `ui`'s own main source set. It is read only when the person chooses "Try the sample" on Projects, through the same licence check as any font they bring, and opens as an ordinary project in their own folder; no other screen reads it, and a test (`NoFixtureFontInMainSourcesTest`) fails if any other main source file names it. It is also a test fixture (`core-font`'s `HyleDecoRegularTtfBase64.kt`, `commonTest`). Italic is not currently read by any module. |
| 37 signs from Noto Sans Symbols 2 and Noto Sans Math in `app-web/src/wasmJsMain/resources/fonts/symbols.ttf` (Copyright 2022 The Noto Project Authors, `github.com/notofonts/symbols` and `github.com/notofonts/math`) | OFL-1.1 | Fetched from `google/fonts` (`ofl/notosanssymbols2`, `ofl/notosansmath`, main branch, 24 Dec 2026) and drawn into one small font by `tools/gen_symbols_font.py`, renamed Candlepunch Signs; no Reserved Font Name is declared. The licence text is in `fonts/OFL.txt`. The web build shows them where its bundled Roboto has none. |
| Noto Sans Devanagari Regular and Noto Naskh Arabic Regular in `fonts/` (Copyright 2022 The Noto Project Authors, `github.com/notofonts/devanagari` and `github.com/notofonts/arabic`) | OFL-1.1 | Verified from the fonts' name table (IDs 0 and 13), same method as Hyle Deco above; the full licence text is now in `fonts/OFL.txt`. Added P8 as `SkikoShaperTest`'s real conjunct/joining fixtures (`shape-preview`, `desktopTest`) — the module `docs/ARCHITECTURE_REVIEW.md` section 4.3 already named these two families by name. Test fixtures only (Devanagari also embedded as a `wasmJsTest` fixture, `shape-preview`'s `EmbeddedNotoSansDevanagariBytes.kt`). |
