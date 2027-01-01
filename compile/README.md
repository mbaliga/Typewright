# compile

Font compilation behind the `CompileBackend` interface: fontmake and fontTools through the Python on a Linux desktop, fontc (Google's compiler in Rust) built into the app on Android and on a desktop with no Python, and the same fontc as WebAssembly in the browser. No caller may depend on Python being present, a backend that cannot compile returns an explicit result with a plain sentence rather than any output, and every finished font says which compiler made it (`CompileResult.Success.compiler`).

## Desktop: `SystemPythonFontmakeBackend`

Real. It finds a Python (`CANDLEPUNCH_PYTHON`, else `python3`; a relative path is made absolute when it is found), checks that fontmake, ufo2ft and fontTools import, copies the project's UFO into a temporary directory under plain ASCII names (so an accented family builds in a Java run with `LANG=C`), runs `python -m fontmake -u <ufo> -o ttf --output-path <font>`, streams each output line to `onLog` as it arrives, and returns the `.ttf` bytes under the project's own file name. A cancelled or timed-out build kills fontmake and everything it started, and the temporary directory is deleted either way. The project's own files are never written to.

- **Quadratic outlines.** A font opened from a TTF keeps its outlines as quadratic `qcurve` points. fontmake's default overlap remover cannot read them, so the build copy is first rewritten as cubic (`prepareUfoForFontmake`, using the exact degree elevation in `core-geometry`) and the log says how many glyphs were rewritten. The project is not changed.
- **Overlaps and hinting.** With `skia-pathops` installed, overlaps are removed; without it they are kept and the log warns, naming the pip command. `ttfautohint` is used when it is on the PATH; otherwise the font is not hinted and the log says so.
- **Failures** are one sentence a person can act on (`FailureExplanation.kt`): Python missing, a package missing (with the pip command), a glyph or segment fontmake cannot read, a timeout, or fontmake's own last error line.

## Checking `features.fea`: `FeaChecker`

The Space page's `.fea` editor asks `platformFeaChecker()` to read its text with the language's own parser. On the desktop `SystemPythonFeaChecker` hands the text and the font's glyph names to fontTools' feaLib in the same Python the build uses (`PythonLocator`), parses the text with those names as the glyph set, builds the lookups into an empty font, and returns the first problem feaLib stops at with its line and column (a glyph the font does not have is reported at the line it first appears on). `include` statements are not followed, since the project has no other files. The Python that was found is remembered; one that was not found is looked for again after half a minute. Nothing is installed and nothing leaves the computer. On Android and the web there is no parser to run yet (fontc reads the feature file only as part of a build), so `platformFeaChecker()` answers `Unavailable` with the reason and the editor falls back to its own quick shape check, labelled as that. `FeaCheckerPythonIntegrationTest` and `KerningFeaturePythonIntegrationTest` (part of `:compile:pythonIntegrationTest`) run the real feaLib and the real fontmake: the second checks that a hand-written `feature kern` without a `# Automatic Code` marker makes fontmake leave out the kerning set on the Kerning page, which is what the Space page tells the person.

## The phone, and a desktop with no Python: `FontcBackend`

Real. `native/fontc-jni` is a small Rust crate around fontc 2.0.1 (pinned, `Cargo.lock` checked in) that builds to `libcandlepunch_fontc.so`; `FontcNative` calls it over JNI. A build:

1. reads the project's UFO and prepares the same copy fontmake gets (quadratic outlines as cubic, plain ASCII file names);
2. joins overlapping contours in that copy with `removeOverlaps` in `engine-construct`, because fontc has no overlap step; only glyphs whose contours cross, cover one another or run the wrong way are rewritten, and one that cannot be resolved is built as drawn with a warning that names it;
3. writes the copy to a temporary folder and runs fontc on it, on a thread of its own;
4. gives the font the Google Fonts fix-ups in Kotlin (`SfntFixes`, the same changes as the Python script, the same words in the log);
5. returns the font under the project's own file name. A failure is one sentence that names the glyph or the file, never the temporary path; a panic inside fontc comes back as a failure too.

**Cancelling.** The outline work stops at once. fontc cannot be interrupted once it runs (its scheduler has no way to be stopped), so a cancelled build is left behind on its thread: the caller is free immediately, the result is thrown away and the folder is removed when fontc ends. The next build waits for it.

**Which one the desktop uses** (`DesktopCompileBackend`): fontmake wherever the Python has it, fontc where it does not and for every font of several weights. `CANDLEPUNCH_COMPILER=fontc` or `=fontmake` fixes the choice. The library is found in the installed app's resources folder, or where `CANDLEPUNCH_FONTC_LIBRARY` points.

**Building the library.** `native/fontc-jni/build.sh android|desktop` needs Rust (rustup) and, for Android, the NDK. Gradle runs it for `app-android` and `app-desktop`. A debug build on a machine without them goes on without the library and the app says it was built without its compiler; a release build of `app-android` fails instead.

Not hinted: ttfautohint is a separate program that only the fontmake route runs.

## Web

`BrowserFontcBackend` builds the font in the tab with fontc as WebAssembly; nothing is sent. A copy of the site without that module says so. `HostedEndpointBackend` is not used by the app; it is real only when an endpoint is configured: it uploads the project over a `fetch()` POST and decodes the response. With none configured, which is the default, it answers `NotImplemented` with "The web preview does not compile (D4); export the UFO and Ship folder and build on the desktop app." `docs/HOSTED_BUILD_ENDPOINT.md` documents the wire contract and the zero-retention policy, and says plainly that no endpoint is deployed anywhere yet. It has not been run against a server from this repository (law 4).

## Tests

`./gradlew :compile:desktopTest` runs everything that needs no Python (a fake process runner answers the Python probe, and a small shell script stands in for Python and fontmake wherever a real process is needed). `./gradlew :compile:pythonIntegrationTest` runs fontmake for real and needs `CANDLEPUNCH_PYTHON` to name a Python with the packages in `tools/requirements-golden-path.txt` (it fails, with the pip command, when it does not); CI's golden-path job runs it. `FontcBackendTest` runs the fontc backend around a stand-in library on both the desktop and Android's host JVM. `:golden-path:fontcParity` builds real projects with both real compilers and compares the fonts (`tools/compare_fonts.py`), and `app-android`'s `FontcDeviceTest` compiles a project on an emulator; both run in `.github/workflows/fontc.yml`. `CompileBackendStubTest` pins the web stub's answer from common code. See `docs/CHECK_AND_COMPILE.md`.
