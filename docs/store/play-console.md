# Typewright: Play Console answer sheet

> Only the **deltas** from `Personal-Tracker/store/HOUSE_DEFAULTS.md`.
>
> Written 2026-11-29 against branch `claude/default-store-listings-u991hc` (base `main` @
> `971a577`). Source read only: the build environment has no Android SDK, no device and no
> emulator, so nothing here was built, merged-manifest-checked or run. The csapp sheet
> (`csapp/docs/store/play-console.md`) is the model; Google's policy statements below are
> carried from it (fetched there 2026-11-04) and were not re-fetched for this sheet.

| | |
|---|---|
| applicationId | `com.asoc.typewright` (permanent once uploaded) |
| Version | `0.0.1` (versionCode `1`) |
| minSdk / targetSdk / compileSdk | `31` / `36` / `37` |
| Category | **Art & Design** (owner decision, see below) |
| Contact email | `typewright@asystemofcells.com` (does not exist yet) |
| Website | `https://asystemofcells.com/typewright` (does not exist yet) |
| Privacy policy | `https://asystemofcells.com/typewright/privacy` (working copy: `privacy-policy.md`; does not exist yet) |
| Licence | App: FSL-1.1-ALv2 (source-available, **not** open source; converts to Apache-2.0 two years after each release). Engine: Apache-2.0. Do not call the app "open source" anywhere in Console or the listing. (`docs/LICENSING.md`) |

## Where this stands

- Prompts P0 to P9 are built; P11's project engine is merged (`7ff4409`); a signed-release
  workflow was added in `971a577`. The README says plainly that no one can make a font with
  the app end to end yet.
- What the Android app actually shows today (from source): the one-sheet with a Draw and a
  Space room (demonstration content), the Learn screen (Lineages, Overlay, Lens, Scrapbook),
  and the Workbook (12 Latin tasks, all flagged SCAFFOLD). Reached through two small corner
  buttons. There is no Home, Capture, Trace, Check, Ship or Settings screen.
- The listing is written for that build and says so up front. The honest alternative is not
  to publish yet; see decision 1.
- Nothing has been submitted to Play. On-device behaviour is owner-verified only
  (`CLAUDE.md` law 4).

## Blockers before the first upload

### 1. Artifact and account

- **Upload lane exists, key does not.** `.github/workflows/release.yml` (manual or `v*` tag)
  runs `:app-android:bundleRelease` and `assembleRelease` with the four secrets
  `TYPEWRIGHT_UPLOAD_KEYSTORE_B64`, `_PASSWORD`, `_KEY_ALIAS`, `_KEY_PASSWORD`, and fails fast
  if one is missing. Whether those secrets are set is not recorded in the repo. Without
  `TYPEWRIGHT_KEYSTORE_PATH` Gradle leaves the release variant **unsigned**
  (`app-android/build.gradle.kts`). The workflow has never been run as far as the repo shows.
  Let Play manage the app signing key and keep this one as the upload key.
- **No launcher icon.** The manifest has no `android:icon` and `app-android` has no `res/`
  directory, so the installed app would carry the system default icon. The 512 px store icon
  and an adaptive launcher icon both need to exist. `TRADEMARKS.md` describes the icon (an
  isometric Doric-capital T) but no icon file is in the repo.
- **Label is hard-coded.** `android:label="Typewright"` in the manifest, not a string
  resource. Fine for one language; note it if the name changes.
- **Release build is untested.** No R8 or minify setting is configured (defaults apply). The
  only native code is whatever Compose and AndroidX bring in (for example the
  `androidx.graphics` path library); check 16 KB page alignment on the release AAB.
- **Account type and closed testing.** The csapp sheet records Google's rule that a personal
  developer account created after 2023-11-13 must run a closed test with at least 12 testers
  opted in for 14 days before production access, per app. Whether the A System of Cells
  account is personal or organisation is not recorded. Re-check Google's page before relying
  on this.
- **Store assets are missing**: icon, feature graphic, screenshots (`images/README.md`).

### 2. Code that makes the paperwork untrue or risky

Found by reading source; none was run.

| # | Finding | Where | What it affects |
|---|---|---|---|
| 1 | **A path to a crash on Android with a hardware keyboard.** The command palette (Ctrl or Cmd+K) adds "New project..." and "Open project..." whenever a workspace exists, which is always on Android. They use `InMemoryProjectFolderPicker`, which returns an in-memory location. `AndroidStorageProvider.createChild` throws `IllegalArgumentException` for anything but a SAF tree, `ProjectWorkspace.create` does not catch it, and it runs in a coroutine on a `SupervisorJob` scope with no handler. The real `AndroidFolderPicker` and `MainActivity.pickProjectParentFolder()` have no caller outside an androidTest. | `ui/.../glass/CommandPalette.kt:405`, `app-android/.../AndroidStorageProvider.kt`, `project/.../ProjectWorkspace.kt:89`, `MainActivity.kt` | Android vitals / stability. Not reachable by touch alone (the palette needs a physical keyboard), so the listing does not describe it. Fix or hide the entries before a public track. |
| 2 | **Edge-to-edge is not handled.** targetSdk 36 forces edge-to-edge. `MainActivity` does not call `enableEdgeToEdge`, and no source file mentions `WindowInsets`, `safeDrawing` or `systemBars`. The Learn and Workbook corner buttons sit in the bottom-end corner. | `MainActivity.kt`, whole repo grep | Controls may sit under the gesture bar or status bar. Device check; screenshots must show a real phone. |
| 3 | **No About or licences screen.** `SCREENS_V1.md` S23 plans one and says bundled fonts are listed there. The Learn screen shows OFL-1.1 and Apache-2.0 typefaces (`data/learn-faces`), and nothing in the app names them. | `docs/SCREENS_V1.md` S23 | Attribution comfort, not a Play rule. Owner call. |
| 4 | **"Compare with..." and "Run the gate" in the palette are shown but unwired** (`run = null`), and the palette's own text promises Google Fonts comparison. | `CommandPalette.kt` header KDoc | Keeps law 3's two network calls out of the Android app today. |

### 3. Owner decisions this sheet does not make

1. **Publish a 0.0.1 prototype at all, and where.** The app cannot yet make a font, which is
   what the Play title would suggest to a reader. Options: internal testing only until
   capture, save and compile exist; or a closed track with the honest listing in `fastlane/`;
   or production with it. Play also judges "minimum functionality". The listing written here
   is honest about being an early build; it will not sell well and may draw a rating hit.
2. **Name.** `README.md`, `TYPEWRIGHT_BUILD_BRIEF.md` and `docs/TYPEWRIGHT_HANDOFF.md` all say
   "Working name, pending registry clearance", and `TRADEMARKS.md` says clearance is in
   progress. The applicationId `com.asoc.typewright` is **permanent once uploaded**. Decide the
   name first; the title, applicationId, hosted URLs and mailbox slug all follow it.
3. **Category.** **Art & Design** is recommended because the product is a font-design tool.
   The house table has "Authoring tools: Tools" and the build that exists today is mostly
   lessons, so Education is a defensible alternative. Whichever is chosen, keep target
   audience at 18+.
4. **Publisher entity.** `docs/LICENSING.md` says the licensor is Madhav Baliga as an
   individual and "A System of Cells" is a studio brand, not a registered entity. The policy
   and Console use "A System of Cells" as instructed. Confirm that Play's developer account
   name, the policy's publisher and the legal licensor line up, with the lawyer
   `LICENSING.md` already calls for.
5. **Hosting and mail.** Create the hosted privacy page at the URL above (HTTP 200 for a
   logged-out reader, not a login or private repo) and a working
   `typewright@asystemofcells.com` before submitting. Neither exists in any repo checked.
6. **Name of the licence in the listing.** The listing states the FSL licence in one short
   paragraph. Drop it if you would rather not have it on the store page.

## App access

**All functionality is available without special access.** No account, login, key or
credential exists in the app, and no feature is gated.

## Data safety

Derived from the manifest, the dependency list (`THIRD_PARTY.md`) and a source search.

- The app's own manifest declares **no** `uses-permission`, including no `INTERNET`.
- No dependency in `THIRD_PARTY.md` is an analytics, crash, ads, networking or sign-in SDK.
  The Android app has no HTTP client. The only `fetch()` calls in the repo are in
  `compile`'s Kotlin/Wasm web backend, which the Android app does not use.
- The Android app has no crash reporter (no `crash-recovery` or similar in the build).
- No camera, photo, microphone, location, contacts or account code exists.

| Question | Answer |
|---|---|
| Collect or share any required user data types? | **No.** This is a verified-from-source answer for version 0.0.1, **not** a blanket claim: it must be re-answered the moment a version adds a network call, a camera or photo access, or any SDK. |
| Why "No" is defensible | Nothing leaves the device. Google defines collection as transmission off the device; there is none. Data the user saves into a folder they choose stays in that folder. |
| Gate on this answer | The merged manifest of the **release AAB** must show no `INTERNET` permission. Check with `bundletool dump manifest` or the Play Console's "App bundle explorer". If a library adds `INTERNET`, find out why before answering. |
| Encrypted in transit | Not applicable (no transmission). Do not answer Yes. |
| Data deletion | There is no account and the developer holds no data. Clearing storage or uninstalling removes everything the app stored. State that in the policy (done). |
| Ads / Advertising ID | **No / No.** Confirm before upload: `./gradlew :app-android:dependencies \| grep -i "play-services-ads\|AD_ID"` finds nothing. |

Planned network calls (`CLAUDE.md` law 3: fetching a Google Fonts family for comparison,
pushing to the user's GitHub, an opt-in hosted build on the web) are **not in this build**.
`docs/V1_SCOPE.md` §4 lists GitHub push and hosted builds as not in V1. Each, when it
ships, is user-initiated, and the Data safety form, the policy and this sheet must change in
the same release (Google Fonts request: the family name the user types; GitHub push: the
user's token and the project files, to GitHub).

## Permissions

| Permission | Source | Why |
|---|---|---|
| none | app manifest | The `<manifest>` has no `uses-permission` element |
| `com.asoc.typewright.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | expected, merged from `androidx.core` | App-private signature permission; the csapp debug APK showed the same. **Not observed here**: no merged manifest could be built. |

Nothing needs a declaration form or demo video. Exported components: only `MainActivity`
(launcher). Library components such as `androidx.profileinstaller`'s receiver may merge in;
check them on the release AAB.

## Camera and photo use

- **Requested:** nothing. No `CAMERA`, `READ_MEDIA_*`, `READ_EXTERNAL_STORAGE` or location
  permission, no `<uses-feature>`, and no source uses `MediaStore`, `TakePicture`,
  `PickVisualMedia`, `GetContent`, CameraX or `android.hardware.camera2`.
- **What exists instead:** a Storage Access Framework folder picker
  (`ActivityResultContracts.OpenDocumentTree`, then a persistable read+write grant on the
  chosen folder only) in `project/storage`. No screen calls it yet.
- **Scrapbook "+ photo"** adds a labelled placeholder pin and reads no image.
- **Planned:** `docs/SCREENS_V1.md` S08 (Capture) and S09 (Camera, Android) describe scanning
  or photographing letterforms. When built, expect a camera permission (or the system camera
  intent, which needs none) and photo reads. Then: add the permission rationale, update the
  policy's "What the app can access" section, and re-answer Data safety (images stay on the
  device unless the user shares them).

## Target API and platform behaviour

- `targetSdk 36` meets Google's rule (new apps and updates must target API 36 from
  2026-08-31). Re-check at submit time.
- `compileSdk 37` is required by Compose 1.12.1 (`docs/OPEN_QUESTIONS.md` item 12).
- `minSdk 31` (Android 12) because shape-preview needs `TextRunShaper`; Android 11 and older
  cannot install it (`OPEN_QUESTIONS.md` item 4). The listing says "Needs Android 12 or newer".
- Edge-to-edge and predictive back are on at target 36; see defect 2. The app declares no
  theme, so it takes the platform default; check status bar and navigation bar contrast on a
  device.

## Content rating, target audience and other App content

House defaults, with these notes:

- **Questionnaire:** category `Utility, Productivity, Communication, or Other`; every answer
  **No**, including user-generated content sharing and interaction. Typewright has no
  user-to-user surface. Expect Everyone; do not promise it (the rating is IARC's output).
- **Target audience:** **18 and over**, per house default. Not directed at children; no
  Families policy.
- **Ads:** No. **News / COVID / government / financial / health:** No.
- **AI-generated content:** the app contains no AI. State no generative AI feature.
- **Fonts and licences:** fonts a user makes are theirs (`docs/LICENSING.md` §1); the app
  makes none yet, so the listing says nothing about it.

## Listing gate

`HOUSE_DEFAULTS.md` §4.3 rule 4: never claim behaviour that is not device-verified. The copy
in `fastlane/` is drafted from source and is **not cleared** until the owner has opened the
app on a phone and ticked each row, or the matching sentence is cut.

| Listing claim | Owner device check |
|---|---|
| "does not ask Android for any permission and has no network access" | Install the release AAB's APK; Settings > Apps > Typewright > Permissions shows none; `bundletool dump manifest` has no `INTERNET`; the app works in airplane mode |
| Learn has four tabs: Lineages, Overlay, Lens, Scrapbook | Open each on a phone; confirm none shows an "not available on this target" note (the Overlay, Lens and Workbook screens show one if their bundled resources fail to load, `OverlayTab`, `LensTab`, `WorkbookScreen`; `OPEN_QUESTIONS.md` item 48 says the Android font loader compiles but was never run) |
| Lineages: scrubber through eras, then an identify-it quiz | Scrub; reach the last era; the quiz appears |
| Overlay: redline mode, colour and line pattern per layer | Toggle redline; each layer has a swatch and a dash pattern |
| Lens: definition on a drawn letter, measured value where one exists | Tap a term with and without a number |
| Scrapbook: "+ note" adds a note, "+ photo" adds a placeholder and reads no photo, nothing is saved | Add both; no picker opens; force-stop and reopen; the pins are gone |
| Workbook: twelve tasks, each marked SCAFFOLD | Step through all twelve |
| The sheet: Draw and Space rooms with demonstration content | Open; reach both rooms; confirm no screen implies a real font is open |
| "no photo capture, no import, no font export" | Look for any such control; there should be none |
| "Needs Android 12 or newer" | Matches `minSdk 31`; check Play's device catalogue count after upload |
| Controls reachable and not hidden under system bars (defect 2) | Look at the corner buttons on gesture and 3-button navigation |

Not in the listing on purpose: scripts support (Devanagari and others are a goal, not a
feature), "Google Fonts quality" as a present claim, "teaches what quality means" as a
present claim beyond the Learn tabs, GitHub, Google Fonts comparison, hosted builds,
the desktop and web apps, and the command palette.

## Pre-submit checklist

- [ ] Decide whether to publish 0.0.1 and on which track (decision 1)
- [ ] Decide the name; update `title.txt`, applicationId, URLs and mailbox together (decision 2)
- [ ] Decide category and publisher entity (decisions 3, 4)
- [ ] Add a launcher icon and a 512 px store icon; render the 1024x500 feature graphic
- [ ] Fix or hide the palette project entries on Android (defect 1); handle insets (defect 2)
- [ ] Set the four `TYPEWRIGHT_UPLOAD_*` secrets, run the Release workflow, download the AAB
- [ ] Inspect the AAB: merged manifest (no `INTERNET`), 16 KB alignment, versionCode 1
- [ ] Run the device checks in the Listing gate; cut what fails
- [ ] Take screenshots on a real phone of only the screens listed in `images/README.md`
- [ ] Host `privacy-policy.md` at the privacy URL; confirm 200; confirm the mailbox delivers
- [ ] Re-check Google's target-API rule, the closed-test rule and the live Data safety wording

## Contradictions found in the repo (not changed here)

- `CLAUDE.md` law 3 names Google Fonts fetch and GitHub push as the app's network calls;
  `docs/V1_SCOPE.md` §4 says GitHub push is not in V1; no Android code does either; the
  manifest has no `INTERNET`.
- `README.md` says the UI "has no import, save, capture or compile path" while P11 added a
  real project save engine and a SAF picker (not wired to any Android screen).
- `app-android/README.md` says the shell has "no logic of its own"; `TypewrightApplication`
  builds the workspace and `MainActivity` owns the picker.
- The name is "working, pending registry clearance" (README, brief, handoff) yet the
  applicationId, which cannot change after upload, is already fixed and `TRADEMARKS.md`
  forbids others from using it.
- `docs/LICENSING.md` says A System of Cells is not a registered entity; Play and the policy
  name it as publisher.
- `docs/OPEN_QUESTIONS.md` item 123: the V1 mockup sources named as the look authority by
  `CLAUDE.md` law 6 are not in the repo.
