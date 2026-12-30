# Home-screen widgets (Android)

Six standard Android App Widgets that any launcher can host: Pixel Launcher, One UI, Nova, the
owner's Orrery Home. Their look, sizes, states and copy are specified in
`docs/SCREENS_V1.md` §9, which was written first and is the source for law 6; this page is the
implementation map and the owner's checklist. Android only (minSdk 31), in `app-android`.

Nothing here has run on a phone. The widgets have been photographed on an Android 15 emulator, at
six sizes, in light, dark and 150% text, with made-up content (`widget-bench` in
Shared-Libraries-asoc). Taps, TalkBack, resizing by hand and redraw timing below are what the code
is written to do, not something seen (CLAUDE.md law 4). The owner-verify list at the end is what
still needs a phone.

This page is newer than `docs/SCREENS_V1.md` §9 in five places, all of them about text that was cut:
small has three shapes, Lineages' caption gets the lines its frame has room for, large Shortcuts is
one pad to a row, the starts below grow with the phone's text size, and the 2×1 widgets' previews show 2×1.

## The six widgets

| | Widget | Template | Small | Medium adds | Large adds | Tap |
|---|---|---|---|---|---|---|
| W1 | Approved | `progress` | `52 / 338` APPROVED and a bar (at two cells the label is above the count) | title "Your font", ◐ Unlocked for editing row (when any), as-of line | ✓ Approved · ◐ Unlocked for editing · ◌ Not yet approved rows | Candlepunch where you left it |
| W2 | Saved | `stat` | mark + word (✓ Saved, ◐ Saving, ● Save failed, ● Save conflict, ○ Read-only, ◌ Not confirmed) | title "Your font", then "saved 4 Nov, 14:02" or the as-of line, last | one sentence on what the state means, above that line | Candlepunch where you left it |
| W3 | Recent projects | `list` | label RECENT + the most recent row's title | three 48 dp rows ("338 glyphs" over "OPENED …", OPEN ink block on the open one) | five rows, "N more in Candlepunch" | a row opens that project; elsewhere Candlepunch |
| W4 | Workbook | `progress` | TASK 4 OF 12 (TASK 4/12 at two cells) + title | WORKBOOK · EARLY, "Task 4 · …", twelve-square strip (✓ ■ ◌), "3 of 12 done", as-of line | gate sentence, check counts one per line with marks, SCAFFOLD | the Workbook |
| W5 | Lineages | `card` | era name + date (under the name at two cells) | LINEAGES · n OF 10, caption (2 to 7 lines, as the height allows) | caption (5 lines), tags, "Made with …", SCAFFOLD | Learn |
| W6 | Shortcuts | `pads` | one pad, RESUME | RESUME · WORKBOOK · LEARN | one pad to a row, each with a line beside it: Your font or Candlepunch, current task, today's era | each pad its place |

Sizes are the space Android 12+ really gives a widget, not the legacy `70n − 30` minimums: on a
typical portrait phone a 2×1 is about 130 × 102 dp, a 4×1 about 276 × 102, a 4×2 about
276 × 220, a 4×3 about 276 × 337 (Android's sizing table; landscape rows are about 51, 117 and
183 dp). Each size starts where its layout fits at font scale 1, with every optional part shown
(`WidgetSizes.contentHeight` adds the layout's parts up; a test checks every start against it):

| Widget | Medium from | Large from | So, in portrait |
|---|---|---|---|
| W1 Approved | 180 × 150 dp | 180 × 250 dp | 2×1, 2×2, 4×1 small · 3×2, 4×2 medium · 4×3 up large |
| W2 Saved | 180 × 110 dp | 180 × 250 dp | the same |
| W3 Recent projects | 180 × 185 dp | 180 × 305 dp | the same |
| W4 Workbook | 180 × 150 dp | 180 × 310 dp | the same |
| W5 Lineages | 180 × 110 dp | 180 × 275 dp | the same |
| W6 Shortcuts | 270 × 48 dp | 270 × 175 dp | 2×1, 3×1 one pad · 4×1 three pads · 4×2 up three pads with lines |

Small comes in three shapes (`SmallShape`): **narrow** at two cells (a label over a line of up to three
short lines), **row** from 180 dp wide and at least 70 dp tall (a label over one line), and **strip**
below that height, a landscape row (one line, no padding above or below: "52 of 338 approved",
"Recent · 338 glyphs", "Task 4 · Control characters").

The provider hands the launcher all of these as one size-to-layout map
(`RemoteViews(Map<SizeF, RemoteViews>)`, built by `WidgetSizes.layouts`), so resizing never wakes the
app. Defaults: W1 and W2 2×1, W3–W5 4×2, W6 4×1; every one resizes down to 2×1 and up freely.

**Large text.** Two things keep words whole. Titles, labels, counts and pads shrink to the width they
get (`autoSizeText`, in `widget_styles.xml`) before they would end in an ellipsis; sentences wrap. And
the starts above grow with the font scale, so at 150% a 4×3 whose large layout no longer fits shows
medium. Each small shape has its own layout name (`values/widget_layouts.xml`), so a text that shrank at two
cells is drawn afresh in a wider frame. A change of text size shows at a widget's next redraw. A sentence can still end in an
ellipsis: Lineages' caption at 4×2 and 150%.

## Where the data comes from

| Widget | Source | Class |
|---|---|---|
| W1, W2, W4, W6 (first and second pad lines) | the open project, as last published | `WidgetPublisher` → `WidgetSnapshotStore` (`noBackupFilesDir/widgets/open-project.properties`) |
| W1 | glyphs in every master; `locked` locks = approved, `unlocked` locks = unlocked for editing | `ProjectWidgetSnapshots.openProject` over `FontState.locks` |
| W2 | `ProjectSession.saveStatus` | `ProjectWidgetSnapshots.saveStateOf`, `savedView` |
| W4 | the twelve tasks (`workbook-latin.yaml`), each gate run on the default master, the project's own style class when the corpus has it (else `sans-geometric`), confirmed tasks from `candlepunch.json` | `WorkbookSummaries` over `:campaign`'s `runAllWorkbookGates` and `campaignProgress` |
| W3 | the app's `recent-projects.json`, read fresh on every redraw; OPEN from the running process's open project | `ProjectWorkspace.loadRecentProjects()` (added for this) |
| W5, W6 (third pad line) | the ten Lineages era scenes, one per local day, in play order | `LineagesResources.loadEraScenes()`, `lineageFor` |

The publisher waits until the open project has been still for one second, then checks which
widgets are placed (`publishPlan`). With none that reads the snapshot (W1, W2, W4, W6) it writes
nothing and removes the old snapshot, so an editing session pays nothing for widgets nobody
placed; the Workbook gates run only while a W4 or W6 is placed, and otherwise the snapshot says
the Workbook was not worked out. The first widget of a snapshot kind to be placed asks the
publisher to publish again (`onEnabled` → `WidgetPublisher.republish`). Closing the project
writes "no project open". A process that starts with nothing open (a widget redraw, a cold
start) writes nothing, so the last snapshot keeps its as-of time, which is printed with its
date so it stays true without a redraw. If a save was still pending when Candlepunch stopped, W2
says ◌ Not confirmed rather than ◐ Saving: the snapshot names the process that wrote it, and a
later process knows the writer is gone; the save check below is what makes a later process
redraw W2.

## Redraws

- **Pushed:** `CandlepunchWidgets.refresh(context, kinds)` sends each provider an explicit
  `APPWIDGET_UPDATE` with its own ids. The publisher calls it after each snapshot (every widget
  but W5) and whenever the recent list changes (W3).
- **Midnight:** W5 and W6 (whose large layout names today's era) each set the same inexact,
  non-waking `AlarmManager.set(RTC, …)` for a minute after local midnight when they redraw; it
  redraws both, and is cancelled only when neither is placed (`WidgetAlarms`).
- **Save check:** when the publisher writes a snapshot whose save is still waiting, and a W2 or
  W3 is placed, it sets one more such alarm about two minutes ahead (and cancels it on the next
  publish that isn't waiting). It redraws W2 and W3 and, if this same process is still saving,
  looks again two minutes later. If Candlepunch was stopped meanwhile, the alarm starts a new
  process: W2 then shows ◌ Not confirmed and W3 drops its OPEN block.
- No exact-alarm permission, no `updatePeriodMillis` (it is 0 everywhere), no WorkManager or
  JobScheduler.
- **System:** every provider also redraws on `TIME_SET`, `TIMEZONE_CHANGED` and
  `LOCALE_CHANGED`, because it prints dates and its own words.
- Work runs off the main thread in `goAsync()`, on the application's coroutine scope, with an
  eight-second timeout; a failure draws the widget's own error state.

## Taps

Every tap is an immutable `PendingIntent` for `MainActivity` with an explicit component, the
action `com.asoc.candlepunch.action.OPEN_FROM_WIDGET`, a destination extra (HOME, WORKBOOK,
LEARN, PROJECT) and a request code unique to the widget id and slot. No URL scheme, no
broadcast that changes anything: no widget edits a project (law 1).

- **HOME** brings Candlepunch forward where you left it, overlays included; a fresh start
  shows the sheet, and the app reopens the last project itself, as on any launch.
- **WORKBOOK** and **LEARN** open those overlays (`CandlepunchAppNavState`).
- **PROJECT** (a W3 row) carries an opaque key, the first 128 bits of a SHA-256 of the
  project's location, never the folder or URI. The app looks the key up in its own recent
  list, checks the folder is reachable, opens the tapped project, and only then closes the one
  it replaces (`ProjectWorkspace.open` leaves that to its caller), with Learn and the Workbook
  closed. Until it has, the activity shows the plain canvas instead of the app, so the app's
  own reopen-last can't race it. A folder that moved, a lost grant, a folder that is no longer
  a project or a damaged project is said in one line (a toast), and the open project stays
  open, undo history included. The replaced project's recent-list summary isn't refreshed on
  this path (it is when a project is closed from the palette).
- A relaunch from Overview carries `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` and the task's first
  intent; it is not taken as a tap, so an old widget tap never replays.

## Privacy

The widgets show counts, dates and times, and the Workbook's and Learn's bundled text. They
**withhold project names** (`WidgetPrivacy.projectNames = WITHHELD`): a project's name is the
family name its maker typed and also its folder's name (`ProjectWorkspace.create` makes
`<name>/`; the palette's new project is `Untitled/`), and a home screen is public. The open
project is "Your font"; a recent project is its glyph count over the time it was opened. If the
owner allows names (`docs/OPEN_QUESTIONS.md` item 236), that one value changes; the content
functions take the setting and are tested both ways. The snapshot file holds the name (for that
switch) and otherwise only counts and times (a test checks it carries no glyph name, master path
or save-failure text); it lives under `noBackupFilesDir`, and the app also has
`allowBackup="false"`. W3 rows never carry a folder (a test checks that too), and withheld rows
carry no name. No network, no
new permission, no telemetry, no new dependency: `app-android` gained a project dependency on
`:campaign` (which brings `:qa`, `:qa:corpus` and `:learn:scenes`, already in the APK through
`:ui`).

## Colour and shape

Paper by day and Black by night (`values/` and `values-night/widget_colors.xml`), following the
phone's setting. No violet, cyan, red or green anywhere: nothing on a home screen is selected or
snapped to, and the one red belongs to the deck. Every state is one of the explorer's five
marks, traced into vector drawables (`widget_mark_pass/warn/fail/info/todo`), or the ink block
(`widget_mark_block`), always next to its word. All text is fg: Paper's muted token is 4.45:1 on
its canvas, under UI_SPEC §6's 4.5:1 floor (`docs/OPEN_QUESTIONS.md` item 149). Inside the frame
everything is square; the outer corner is the launcher's own.

## Files

- `app-android/src/main/kotlin/com/asoc/candlepunch/app/android/widget/`:
  `WidgetCatalogue.kt` (kinds, sizes, marks), `WidgetContent.kt` (what each widget shows per
  state and size), `ProjectWidgetSnapshot.kt`, `WorkbookSummary.kt`, `WidgetLaunch.kt` (tap
  extras and the recent key) — all plain Kotlin, unit-tested — and `WidgetPublisher.kt`,
  `WidgetSnapshotStore.kt`, `WidgetRenderer.kt`, `WidgetProviders.kt` (with `WidgetAlarms`),
  `CandlepunchWidgets.kt` (the Android side).
- `CandlepunchApplication.kt` (scope, publisher, opening a tapped project) and `MainActivity.kt`
  (landing a tap).
- `res/layout/widget_*.xml` (six widgets, Shortcuts' large layout, six picker previews, one loading frame),
  `res/xml/widget_info_*.xml`, `res/drawable/widget_*.xml`, `res/values*/widget_*.xml`, and the
  six receivers in `AndroidManifest.xml`.
- Tests: `app-android/src/test/kotlin/com/asoc/candlepunch/app/android/widget/` (58 tests) and two
  new cases in `project/src/commonTest/.../ProjectWorkspaceTest.kt`.

## Known gaps

- **W3's OPEN block can outlive Candlepunch.** It is drawn from the running process at each
  redraw. After Candlepunch is swiped away with nothing waiting to save, nothing redraws W3, so
  OPEN stays until the next redraw (Candlepunch reopens that project when it next starts). With a
  save waiting, the save check clears it.
- **No mockup boards** for W1–W6 (`docs/OPEN_QUESTIONS.md` item 239); §9 is text only.
- **WORKBOOK in the three-pad row** can't grow with the phone's text size: a pad at 4×1 has room for it at
  its usual size and no more.
- The picker's fallback `previewImage` is a plain vector, not the app's mark.

## Owner-verify (needs the phone)

1. Each widget appears in the launcher's picker with its name, description and preview, in
   Pixel Launcher, One UI, Nova and Orrery Home. W1's and W2's previews are their 2×1 layout, the size they
   are placed at.
2. Each widget at 2×1, 2×2, 3×1, 4×1, 3×2, 4×2, 4×3 and 5×4 shows the layout the size table says,
   with nothing clipped at font scale 1.0, 1.3 and 2.0, in English and an RTL language. Check the real sizes on each launcher: the
   breakpoints assume Android's sizing table, and a denser grid can give a 4×3 less than 305 dp.
3. W6 in a landscape one-row cell keeps 48 dp pads; WORKBOOK fits its pad at 4×1.
4. Paper by day, Black by night, switching with the system dark theme; no colour other than the
   canvas and fg.
5. W1/W2/W4 after opening a project, editing a glyph and waiting a second: the counts, save word
   and as-of time update; after closing the project: "No project open". No widget shows a
   project's name.
6. W2 after force-stopping (or swiping away) Candlepunch mid-save shows ◌ Not confirmed within a
   few minutes (allow for Doze); after a clean save, ✓ Saved with its time.
7. W3: rows in most-recently-opened order; tapping a row opens that project from cold and from
   warm; a project whose folder was deleted, or a folder that is no longer a project, gives the
   one-line message and leaves the open project open with its undo history.
8. W4 and W5 open the Workbook and Learn; W6's three pads each land where they say; RESUME and
   W1/W2 return to Learn or the Workbook if that is where you left the app. Relaunching
   Candlepunch from Overview after a reboot doesn't replay the widget tap that started it.
9. W5 and W6's era line turn to the next era after local midnight (allow for Doze: it may come
   when the phone next wakes), with only W6 placed too, and after changing the time zone or
   language.
10. Placing a W4 while a project is open shows its Workbook within a second or two; with no
    widgets placed, editing doesn't write `noBackupFilesDir/widgets/open-project.properties`.
11. TalkBack reads every widget's words, each strip square ("Task 4, current"), and each W3 row
    ("Open recent project. 338 glyphs. opened …").
12. OEM battery managers (One UI, RedMagic) don't stop the redraws or the two alarms after the
    app is swiped away; on Android 15+, a force-stopped app's widgets grey out until it is opened
    (system behaviour).
