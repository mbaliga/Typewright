# Linux desktop port: what exists, how it is proved, what is the owner's

Status as of 2026-12-22, for the 1.0.0 release candidate: `desktop-linux.yml` is green. On GitHub's x64 and arm64
runners it runs the desktop tests, builds the app image, checks what glibc it needs (2.35 at most), installs and removes
it, starts it under a virtual display, and packages it. **Nobody has run any of it on a real Linux desktop**, a Steam Deck
or Termux:X11. Evidence labels follow the porting plan (pull request 4) section 0: **BUILT-HERE** (run in the container
this was written in), **CI** (a run on GitHub's runners passed), **NEEDS-DEVICE-VALIDATION** (only a real machine can
answer).

Linux was already a target (`app-desktop`, Compose Desktop). This pass finishes the plan's LX-2 to LX-6.

## What exists

| Piece | Where | Evidence |
|---|---|---|
| `LinuxSandbox.detect` (Flatpak, Snap, none) and `pickerOrder`: inside a sandbox the folder picker skips `zenity` and `kdialog` (the runtime has neither) and uses Swing | `project/storage/src/desktopMain/.../LinuxSandbox.kt`, `DesktopFolderPicker.kt` | BUILT-HERE: the two files plus 6 tests compiled and run in a scratch JVM module (Kotlin 2.4.20, same sources): 6 tests, 0 failures. CI runs the module's own `:project:storage:desktopTest` |
| Shutdown flush: a JVM shutdown hook flushes the workspace (3 s bound), so SIGTERM, logout and `kill` no longer lose the last debounced edit; only the window close did before | `app-desktop/.../Main.kt` | CI (compiles; the save on SIGTERM itself is not tested) |
| `install.sh` now installs the icon and a `.desktop` entry with `Icon` and `StartupWMClass`; `test-install.sh` extended | `packaging/linux/` | BUILT-HERE (`test-install: ok`, `desktop-file-validate` clean on the installed entry). CI installs and removes a real app-image |
| `check-glibc.sh`: highest `GLIBC_x.y` the app-image's ELF files need, fails above `MAX_GLIBC` (2.35) | `packaging/linux/check-glibc.sh`, `test-check-glibc.sh` | BUILT-HERE against this host's binaries (logic only); CI on the real image |
| Flatpak manifest, `.desktop`, AppStream metainfo, app id `com.asoc.Candlepunch` (placeholder), `test-metadata.sh` | `packaging/linux/flatpak/` | BUILT-HERE: `desktop-file-validate` clean, `appstreamcli validate --no-net` passes (1 pedantic note), `flatpak-builder --show-manifest` parses. CI builds the bundle |
| `desktop-linux.yml`: `static`, `x64` (tests under xvfb, `createDistributable`, glibc check, install.sh, start check, `.deb`, `.rpm`), `arm64` (`ubuntu-24.04-arm`, tests plus arm64 app-image checks), `appimage` (one file, started once), `flatpak` (bundle), `release` (version tags: draft release only) | `.github/workflows/` | CI |
| Skiko arm64 pin for the test classpath | `gradle/libs.versions.toml`, `shape-preview/build.gradle.kts` (from the Ubuntu Touch pass) | CI |

## Not done, and why

- **A maintainer address in the `.deb`** and an RPM licence tag. `debMaintainer` needs an email that is the owner's to choose.
- **Portal-aware folder picker.** AWT and Swing are not portal-aware; the Flatpak grants `--filesystem=home`
  instead. Narrowing it is new code and an owner decision.
- **Flathub, Snap, OpenStore listings.** Blocked by the FSL-1.1-ALv2 question (plan OQ-4).

## Owner steps

1. Download `linux-appimage` from the latest `Desktop Linux` run and start it on your own desktop.
2. Give the Flatpak a `NAMES.md` row, then rename the three `com.asoc.Candlepunch.*` files together.
3. Run `docs/release/DEVICE_CHECKLIST_LINUX.md` on a real desktop and the Steam Deck.
4. Choose the sandbox filesystem grant, and whether Flathub / Snap is worth the FSL question.
