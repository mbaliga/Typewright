# Candlepunch V1: features, journeys and screen requirements

Status: V1 design spec, 25 Sep 2026. It sits beside `UI_SPEC.md` and the explorer, and it
replaces both wherever it says so (§1). The mockups are the Design canvas "Candlepunch V1
screens": one phone artboard per screen ID below. Their sources are in
`ui/v1-screens/*.dc.html`. `Deck.dc.html` is the control deck of September, replaced by §2 on 25 Dec 2026. **Together with
this document they're the look source for law 6 for every V1 screen.** The explorer stays
the source only for what they don't show (the Lens, Overlay and Scrapbook tabs, and the
desktop frame). Every number in them comes from `fonts/HyleDeco-Regular.ttf` and
`data/node-economy-latin.json`.

Proposed UI faces (brief §15 item 6; OQ 9): **IBM Plex Sans and IBM Plex Mono** (OFL-1.1),
bundled. One family covers the sentences and the mono labels, and it fixes the web's
missing monospace. The mockups use them.

Application id: **`com.asoc.candlepunch`**.

---

## 1. Canon changes this spec makes

Record each of these in `CANDLEPUNCH_BUILD_BRIEF.md`, `UI_SPEC.md` and `CLAUDE.md`, in the
same PR, with this document as the written reason.

| # | Was | Now |
|---|---|---|
| C1 | Rooms switch by header swipe, edge marks and the map. The header carries the room name. | Rooms switch through the **navbar** (§2). The header carries the page title. Edge marks and the Map are removed. ← → stay. |
| C2 | §6: "no rounded corners except the puck". | **Round means thumb instrument.** The puck, the navbar's two bands and its two buttons are round. Everything else stays square, flat and shadowless. |
| C3 | Law 8: never red as meaning. | **One red, one use.** Red (#D0342C on light grounds, #FF5A4E on dark) is only ever the fill of the navbar's left button in its **Close** state, with a white ✕. The ✕ shape carries the meaning; red reinforces it. Nothing else may be red, and themes can't reassign it (§3). |
| C4 | §5.3: grid, metric lines and grain dissolve near the glass. | **Construction stays visible.** Only the grid and the grain dissolve. Metric lines, guides and construction geometry (circles, offsets, skeletons, tangents, Hobby control polygons) are drawn at full strength everywhere, including under the glass. Draw's header has a Construction switch, on by default. |
| C5 | Meaning colours are fixed (violet selected, cyan snap). | The **roles** are fixed and the **values** are themeable (§3). Every role also has a shape, so colour is never the only signal. |
| C6 | Economy is a separate station. | Economy is a switch inside Check (Report · Economy). |
| C7 | The command palette is on Ctrl/⌘ K only. | The palette is also the first item of every ⋯ menu, so touch users can reach it. |

---

## 2. The navbar and the page header

Redrawn on 25 December 2026 to the owner's reference of an arc dock ("make sure the two levels of navbar and
the two floating buttons are used meaningfully"). The reference gives the shape only: the marks, colours and
jobs are Candlepunch's own. This section replaces the control deck of September; `ui/deck/` is the code.

```
               ◜  view · view · view  ◝                 ← upper band: the views of the open place
       ( W )                              ( ✓ )         ← the two buttons
    ◜  Font   Capture   Draw   Space   Finish  ◝        ← lower band: the five places
```

**Four parts, four jobs, no two alike.**

| Part | Its one job |
|---|---|
| Lower band | **Where you are in making the font.** Font · Capture · Draw · Space · Finish, always all five in sight, each an icon over its name. A place with work left carries its status: ● to refit, ○ not started, ✓ done. |
| Upper band | **The views of the open place**, and nothing else: Sheets · Boxes · Trace, Check · Export, Overview · Letters · Weights · Info. A page with no views has no upper band. |
| Left button | **The font in real words** (§2.3), from any page and back again. While something unfinished is open it is the red **Close**. |
| Right button | **The page's one main action**: save a font to try, add a sheet, accept, approve, suggest, run again, build. A page with none has no right button. |

**A part with no job is not drawn.** No empty hairline, no menu dressed up as a button.

**Geometry.** Both bands are arcs of concentric rings whose centre lies below the screen, at most 460 dp
across and centred. The pill under the open place and the pill under the open view slide along their bands.
Targets are at least 44 dp. On a screen under 480 dp high and at least 600 dp wide (a phone on its side) the
places and the views share one ring, so the navbar takes half the height.

### 2.1 Places (lower band)

- **Font** (overview, letters, info) · **Capture** (Capture, Trace) · **Draw** · **Space** · **Finish**
  (Check, Ship). A tap goes to the room of that place that was open last.
- Learn, the Workbook, Projects and Settings are in the page's menu: they are about the work, not steps of it.
- While a flow that commits nothing until it finishes is open (new project, import audit, camera) the places
  are dimmed, and a tap says why.
- Keys: ← → step between places, 1–5 go to one, [ and ] step between views, W shows the words, Esc leaves.
  They are ignored while a text field, a list or a radio group has the focus.

### 2.2 The page header

- ‹ where a page has one above it, the title with its sentence under it, and ⋯.
- **⋯ is the page's menu**, always in the same corner, and hangs from it. The page's own items come first,
  then Projects, Learn, Workbook and Settings.
- A page's **switches** (Outline · Fill, Construction, Plain · Raw, Raster) change how it draws, not where you
  are, so they are in the header and never in the navbar.
- System back does what ‹ does, or Close while there is something to lose.

### 2.2a When work is not saved

An ink block under the header, on whichever page is open, and never a dialog in the way of drawing. It says which file and
why, in two sentences, and offers the ways out as words:

- **a save failed:** Try again · Save a copy · Later. The app also tries by itself after 5 s, 30 s and 2 min.
- **another app changed the files:** Keep mine · Load the other · Save a copy · Later. Nothing is written until one is chosen.
- **leaving with work that cannot be saved** (another project, closing it, the window's close button): the page is covered, and Try
  again (or Keep mine) · Save a copy · Leave without saving · Stay have to be answered first.

Later puts it away, and "Not saved" at the head of the page's menu brings it back. It goes by itself when a save works.

### 2.3 The font in words

The left button sets the font in **words** from wherever you are: Words · With the open letter · Alphabet ·
Figures. The type runs large to small, dark on light and light on dark, with Before to flip to in place. The
same button goes back to where you were, with the page as you left it.

### 2.4 Right button

| Page | Right button |
|---|---|
| Projects | + a new project |
| Font | save a font to try; on Glyphs, + characters; on Weights, + a weight |
| Capture | + a sheet |
| Trace | ✓ accept, then the next letter |
| Draw | ✓ approve the letter, or unlock an approved one |
| Space | suggest spacing or kerning |
| Check | ↻ run again |
| Ship | ↑ build and write the folder |
| Camera | the shutter |
| New project, Brief | → next, ✓ when it is done |

An action that cannot be taken yet stays in sight, dimmed, and a tap says why.

### 2.5 What stays on the page above the navbar

- **Puck** (Draw, Trace hand-edit): pinned mid-height to the left or right edge.
- **Inspector row** (Draw, Space): one row 12 dp above the navbar.

### 2.6 Every width its own layout

| Width | What changes |
|---|---|
| Under 640 dp (phone, narrow split view) | One column. The larger part first, unless there is nothing to show yet. |
| 640 dp and up (phone on its side, foldable, iPad, computer) | **Two parts side by side** (`TwoPanes`), each scrolling by itself: the letters and what to do about them; the drawing and its settings; the checklist and the folder it writes; the findings and their count; the list of tasks and the task. Switches stand beside the title from 560 dp. |
| 900 dp and up in Draw | The tool rail and the inspector column. The column gives way so that the navbar never lies over it. |

Grids fit as many columns as the width holds instead of a fixed number: letters at 50 dp on a phone and 70 dp
on a wider page, captured cells at 104 dp. In Space the string is set up to 170 dp to the em where there is
room.

---

## 3. Theme system (app-level)

**Settings → Appearance → Theme:** System (Paper by day, Black by night) · Paper · Vellum ·
Blueprint · Black · White · **Custom…**. The theme is app-level only, never per project.

### 3.1 Custom theme editor (S22)

A theme is a small JSON file (`themes/<name>.json` in the app's config), so you can export
it, import it and share it (law 7). What you can set:

| Group | Roles | Shape that always goes with the colour |
|---|---|---|
| Ground | canvas colour · grain (0–40%) · grid opacity · light or dark chrome (derived, overridable) | — |
| Ink | ink · muted | — |
| **Accent** | selection in live geometry, action links, the Trace scrubber thumb, the user's point on box plots | ink block for UI selection (never accent) |
| **Nodes** | on-curve corner · on-curve smooth · off-curve handle · handle line · selected node (defaults to accent) · snap target | square corner · round smooth · small hollow circle off-curve · thin handle line · selection ring · cyan-role crosshair |
| **Lines** | metric lines · guides · **construction lines** · grid | solid · long dash · short dash plus centre marks · dots |
| Comparison layers 1–4 | the Overlay and Space comparisons | solid · dashed · dotted · dash-dot |

The editor previews everything live on the Hyle Deco `o`, with its box plot, one check item
and the deck.

### 3.2 Guardrails (enforced, and explained in one line each)

- Text (ink and muted) must reach at least 4.5:1 against the canvas. Geometry colours must
  reach at least 3:1.
- Selected node, snap target and accent must differ from each other and from the node
  colours by at least 25 in OKLab lightness × 100 **or** ΔE ≥ 30. Otherwise the save button
  explains which two collide.
- No role may sit within ΔE 20 of the close red (C3). The editor offers the nearest
  allowed colour instead.
- "Reset role" and "Reset theme" always exist. Built-in themes are read-only: you
  duplicate one to edit it.

---

## 4. V1 feature inventory

| Area | Feature | Where | Built today? |
|---|---|---|---|
| Projects | New from drawings, open TTF/OTF/UFO, recent projects, autosave, reopen where you left | S01 S02 S03 | no |
| Projects | Import licence and attribution audit | S03 | no |
| Projects | Font info: names, version, vertical metrics, designer, licence | S06 | no |
| Capture | Print sheets with corner marks (new: 5 Latin sheets of 24). Export the existing SVG template pack (120 Latin, 112 Kana, 68 Devanagari, 49 Naskh) | S07 | the SVG pack exists; the sheets don't |
| Capture | Camera with fiducial lock (Android). Gallery, file or scan import (all targets). **SVG drawings named by template**, which skip the raster stages and start at Fit | S09 S08 | no |
| Capture | Perspective fix, cell detection, the uncertain-cell review grid | S08 | no (the chain after a clean raster exists) |
| Trace | The eight-stage chain as a scrubber, 3 stages by default. The count collapsing on a log scale with a live box plot. Accept locks the glyph | S10 | engine yes, screen no |
| Draw | Sheet, puck, radial, pen, Hobby curves, primitives, booleans, transforms with numeric entry, guides at any angle, layers, palette commands | S11 S12 | yes (the sheet) |
| Draw | Construction lines visible and toggleable | S11 | partly |
| Draw | Undo/redo everywhere. Unlock-to-edit with a stored diff (law 1) | S11 | no |
| Space | Sidebearings, kerning pairs, groups, .fea view, before/after | S13 | yes |
| Check | Layer two (always). Layer one where a runtime exists. A plain-language report with fixes | S14 | logic yes, screen no |
| Check | Economy box plots, worst-first, the 30 faces, style chips with n | S15 | logic yes, screen no |
| Ship | Compile to TTF locally. Write the Google Fonts repo folder, or a zip on web. Blocked while there are fails | S16 S17 | generators yes, compile no |
| Learn | Lineages, Overlay, Lens, Scrapbook on the open project | S18 | yes, but on Hyle Deco only |
| Workbook | 12 Latin tasks with real gates, reflections saved to the project; labelled **Early** | S19 | yes, in memory only |
| Scripts | Kana, Devanagari, Naskh in Draw and Space with shaping preview; labelled **Preview** | S04 S13 | yes |
| App | Settings, theme and custom theme, haptics, reduced motion, input hints | S21 S22 | no |
| App | About, licences, notices, privacy statement, support link | S23 | no |
| App | Map of sections, command palette | S24, palette | partly |
| Brief | Find the ethos by pictures, measured targets, tensions, drift, plan | S25 S26 S27 | partly (the web build has no atlas yet) |
| App | Home-screen widgets on Android: Approved, Saved, Recent projects, Workbook, Lineages, Shortcuts | W1–W6 (§9) | yes (owner decision, 4 Nov 2026) |

---

## 5. User journeys (V1)

Each step names the screen it happens on. A journey is done when a new user can finish it
on every V1 target without help.

**J1 · From paper to a font (the letterer).**
S01 → S02 (source: *Draw on paper*, brief: sans/display/geometric) → S07 print the Latin
sheets → draw them off-app → S08 **+** → S09 photograph, fiducials lock, shutter → S08 the
Cells view flags 2 uncertain cells, relabel them → S10 trace each glyph, scrub, **✓** →
S11 fix the `a` → S13 space `n o H O` → S14 run Check, 3 fails → fix them from their actions →
S16 **↑** build → S17 the build writes the repo folder.

**J2 · Rescue a font that failed review (the submitter; Hyle Deco's own story).**
S01 → open `HyleDeco-Regular.ttf` → S03 audit (OFL, reserved name none) → S04 the Specimen
shows 38 outliers → S14 Report: "Node economy · 38 of 52 basic glyphs are outliers" → S15
Economy: T 1,763 against a box of 8–12.5 → open the T row → "Tidy with live count" in S11
takes the T to 8 → S14 re-run → S16 build and write the repo.

**J3 · Learn why an `o` isn't good enough (the learner).**
S04 → the taskcard "Task 4 · Control characters" → S19 → the gate shows `o` failing →
"Compare" → S18 Overlay: your `o` against Jost and Work Sans with the redline probe → Lens
for the vocabulary → back ‹ → S11 on the `o` → S19 the gate passes and the reflection saves.

**J4 · Start a Devanagari font (the multi-script designer).**
S02 (scripts: Latin plus Devanagari, marked Preview) → S07 Devanagari sheets → capture and
trace → S13 shaping preview of conjuncts → Check reports layer-two items only, and says so.

**J5 · Come back tomorrow.**
Launch → S01 lists the project with its specimen strip in its own font → tap → it reopens
on the section and glyph where you left off.

**J6 · Make it yours (theming).**
S21 → Theme → Custom… → S22 duplicate Blueprint, set the accent to amber and construction
lines to dotted white, and the guardrail flags the snap colour as too close → pick the
offered colour → **✓** → the whole app re-themes live.

**J7 · Desktop power path.**
Ctrl K "open" → pick a UFO → V/P/S tool keys → `=xheight` in the inspector → Ctrl K "check" →
Enter builds.

---

## 6. Screen requirements

Each screen lists: **Purpose · Entry · Deck** (left / toggles / right, with the section
highlighted) **· Content · States · Actions · Data · Done when**. The **Deck** rows were written for the
deck of September. Where one differs from §2, §2 holds: what a row calls toggles is a view on the upper band or
a switch in the header, its ⋯ is the menu in the header, and its left ‹ is in the header too.

### S01 Projects
- **Purpose:** choose, open or start a project. The only screen without a section, and the
  app's root.
- **Entry:** first launch; Back from Home.
- **Deck:** left hidden; toggles Recent · All; right **+**. The section arc is dimmed to
  30% and inert until a project is open.
- **Content:** a header "Candlepunch" with the mono app version. Each project is a row with a
  specimen strip ("Hamburgefonstiv") rendered **in its own font**, then its name, the mono
  line "338 glyphs · 38 outliers · edited 2 h ago", and its folder path muted.
  Under the list, always, are the ways to start from something the person has, as ink text: *Start from
  drawings* · *Open a font* · *Open a UFO* · *Open a Candlepunch project* · *Try the sample (Hyle
  Deco)*, and *Save a copy* of the open project.
- **States:** empty (the same choices, each with a line about it); missing folder ("moved or deleted, Locate…"); no storage
  permission yet on Android (asks through SAF, in one line).
- **Actions:** tap to open; the cross at a row's end (or a long press) takes it off the list, after a
  question. A project the browser itself keeps is deleted instead, after a question that says so, because off
  the list nothing could reach it.
- **Data:** the recent-projects list in the app config; each project's `candlepunch.json`.
- **Done when:** a project opens on the section and glyph where it was left (J5).

### S02 New project (3 steps on one screen)
- **Purpose:** create a project directory with a declared brief. This is Workbook Task 1
  done up front.
- **Entry:** the right **+** on S01; the S01 empty state.
- **Deck:** left **Close** (red ✕), which discards nothing on disk until Create; toggles
  empty; right **→** on steps 1–2, **✓** on step 3.
- **Content:**
  1. *Source:* Draw on paper · Open a font · Start blank.
  2. *Brief:* drawn on the canvas as `NewProject` (`ui/v1-screens/NewProject.dc.html`): a step
     strip, **Name**, **Scripts** (Latin, plus Kana · Devanagari · Naskh marked Preview),
     **Intent** (Serif · Sans, Text · Display), **Closest class · what you will be measured
     against** (each class with its corpus count, as in *Art deco · n 8*, then *Not sure*), a
     line under them, and **One line about it**, optional. These are the Brief's own Style and
     Use doors asked the short way (docs/HANDOFF_BRIEF_FOLD.md, decision D18: one record, one
     reader): a class chip sets the ethos's genre, Text and Display set its main use, and Serif
     and Sans narrow which classes are offered. *Not sure* leaves for the other doors (S25).
     There is no separate intent or class picker. The canvas's in-page step tabs (Source · Brief ·
     Metrics) are the toggle arc's seats instead (§2.4); a later step opens once the earlier
     ones are valid, and there is no in-page tab row.
  3. *Metrics:* UPM 1000; x-height, cap, ascender and descender prefilled from the class
     median, each editable and each showing that median (not yet built: the atlas carries no
     absolute metric to prefill from, OPEN_QUESTIONS 138); the folder location.
- **States:** a name clash; a folder that isn't writable.
- **Data:** writes `<name>/` with `<name>-Regular.ufo`, `candlepunch.json` (the declared
  style) and empty `scrapbook/`, `lessons/` and `comparisons/` folders.
- **Done when:** the UFO passes ufoLib validation and the project opens on Capture (paper),
  S03 (a font) or the Brief's doors (blank).

### S03 Import audit (modal ink block)
- **Purpose:** the licence and attribution check on import (§4.5 of the brief). One of
  only two modal states in the app.
- **Deck:** left **Close** (cancels the import); toggles empty; right **✓** "Import".
- **Content:** the font's name, its licence as read (OFL 1.1 · Apache · proprietary ·
  unknown), its copyright line, any Reserved Font Name, its designer and vendor URL, then
  a verdict in words with a shape: ✓ fine to modify · ◐ modify but rename (a Reserved Font
  Name applies) · ● not licensed for modification (Import stays disabled, and the screen
  says why).
- **Done when:** the verdict for every OFL corpus face is ✓ or ◐ and correct, and a
  proprietary test font is refused.

### S04 Home (specimen)
- **Purpose:** the font as it is right now. The project's home.
- **Deck:** Home at the apex; left ‹ (to Projects); toggles **Specimen · Glyphs**; right ⋯
  (Font info · Templates · Export UFO · Project folder · Settings).
- **Content (Specimen):** the header (family, "Regular · 1.000"); script chips with
  coverage ("◑ Latin 116/324 · ◌ Kana"); the hero word at 54 sp in the user's font; a
  pangram; in plain words, how the letters' points compare ("● 38 with too many points ◐ 7 with a few to
  spare ✓ 7 as they should be"), what they are compared with and which part of that is our own estimate;
  **Tidy these first** (the five heaviest letters with their counts); the next task of the Workbook; and
  where Capture, Trace and Check stand, each a line that opens it. On a wide page the letters fill the left
  and all of this stands on the right.
- **Content (Glyphs):** a grid of glyph cells, as many across as the page holds, with each glyph's count and severity
  shape (UI_SPEC's specimen grid); filter chips (All · Outliers · Unfinished · Locked);
  search by character or name.
- **Actions:** tap a glyph to open Draw on it; tap the counts to open Check › Economy; tap
  the taskcard to open Workbook.
- **Done when:** every number comes from the open project, never the fixture.

- **Content (Weights):** each drawn weight, lightest first, as the same word with its name under it, the open one's name in an ink block; a tap
  opens a weight, and every page then shows it. Under them, with two weights or more, the word at any weight between, over a slider whose line
  thickens from light to heavy: a ring at each drawn weight, a notch at each named one. Beside or under that, how the open weight matches the
  other: "✓ Every letter matches Regular", or "● 12 letters do not match Regular yet" with each letter in both weights and what is
  different; a tap opens it in Draw. "Line up n letters" mends the ones that only start or run another way, and moves no point.
- **The weight switch**, in the header of every page of the font once there are two weights: the open weight's name beside one bar a weight,
  as thick as the weight is heavy. A tap goes to the next. In Draw the other weight stands behind the letter as a dashed line, middle on
  middle; the menu hides it.

### S05 (merged into S04's Glyphs toggle)

### S06 Font info
- **Entry:** Home ⋯.
- **Deck:** left ‹; toggles empty; right ⋯ (Reset to class medians).
- **Content:** family and style names; version; UPM; vertical metrics with a live
  line-spacing preview in the user's font; designer, URL, copyright; licence; the name-table
  preview ID 1/2/4/6/16/17. Mono labels, 15 sp values; each value opens numeric entry.
- **Done when:** the values round-trip through UFO fontinfo.plist and the compiled name
  table.

### S07 Templates
- **Entry:** New project (Draw on paper); Home ⋯; Capture ⋯.
- **Deck:** left ‹; toggles **Latin · Kana · Devanagari · Naskh**; right **↓** (export the
  sheets as a PDF).
- **Content:**
  - *Print sheets:* 24 cells a sheet with four corner marks, as thumbnails with their glyph
    ranges (Latin: 5 sheets); paper size (A4 · Letter); guides (light · none).
  - *SVG templates:* export the existing per-glyph pack (`scripts/templates`) for vector
    tools. Drawings come back through Capture › + › File.
  - A line saying the templates are CC0 and your drawings are yours.
- **Done when:** the printed sheets are detected by S09 at ≥ 95% cell accuracy (P16).

### S08 Capture
- **Deck:** Capture; left ‹; toggles **Sheets · Cells**; right **+** (Camera · Gallery ·
  File; on desktop and web, File only, plus drag and drop).
- **Content (Sheets):** one row per captured sheet (a thumbnail, "Sheet 1 · A–X", "2 need
  you · 22 read", and its source: photographed or a file). SVG drawings appear as one row per
  batch. The cross at a row's end removes it, and *Put it back* returns it. A sheet that was here already stays
  beside the new photograph, and a card asks: *Keep both* · *Remove the earlier one*.
- **Content (Cells):** the 4-column cell grid (UI_SPEC's capture cells) with uncertain cells
  as ink blocks; tapping one opens a glass relabel list, sorted by how likely each glyph
  name is.
- **States:** no sheets (an ink-text hint plus the template link); a failed perspective
  fix, which names the missing fiducial and offers a retake.
- **Done when:** J1's capture steps pass on the fixture photos.

### S09 Camera (Android)
- **Deck:** section arc hidden; left **Close**; toggles **Flash** ‖ **Grid**; right
  **shutter**, disabled until all 4 fiducials lock. There's a manual override behind a
  long-press.
- **Content:** a full-bleed viewfinder; four corner marks that turn into ink blocks as each
  fiducial locks; a mono status line ("3 of 4 corners · hold steady").
- **Done when:** the owner-verified capture of a printed A4 sheet in room light succeeds.

### S10 Trace
- **Deck:** Trace; left ‹; toggles **Simple · All stages** ‖ **Raster**; right **✓**
  accept, then go to the next untraced glyph.
- **Content:** the header "T · 1,763 points", with the sheet and cell muted; the glyph's box
  plot, with the live count as the accent point; the raster underneath (Raster toggle);
  construction and metric lines at full strength; the scrubber (Clean · Fit · Review, or all
  eight), whose thumb is the accent; per-stage parameters (corner detection, fit tolerance,
  snap band) as inspector values; a one-sentence result per stage. "Hand edit" opens Draw on
  this glyph.
- **States:** a flat-topped round glyph (the brief's "overshoot does not apply" line); a
  locked glyph shows its lock and "Unlock to re-trace" (law 1).
- **Done when:** T goes 1,763 → 8, and o 80 → 16 on · 16 off, with the fixtures unchanged.

### S11 Draw
- **Deck:** Draw; left ‹ (or **Close** while an edit mode is active: knife, measure, or
  numeric entry); toggles **Outline · Fill** ‖ **Construction**; right ⋯ (Command… · Undo
  history · Unlock glyph · Layers · Guides · Add extremes · Tidy with live count · Reverse ·
  Correct direction).
- **Content:** the sheet with the grid (dissolving under the glass), metric lines with
  labels, **construction lines at full strength**, the glyph with its nodes in the node
  roles' colours and shapes, the puck pinned mid-left, and the inspector row above the deck
  (x · y · on · off · the selected node's type). Plus the glyph's live box plot as a thin
  strip under the header.
- **States:** a locked glyph (the outline muted, a lock in the header, and Unlock in the ⋯
  menu); an empty glyph ("Draw with the pen, or trace a cell").
- **Done when:** the P17 edit fuzz test passes, and the construction lines never fade.
- **Built so far (tools).** *Pen* (P): a click is a corner, a drag from empty canvas pulls
  symmetric handles out of a smooth point, a click on the ringed first point closes the path
  (a drag while closing sets the incoming handle), Esc drops the path and undo steps back one point
  before it touches history; contours are always closed in the model, so an open path is only a
  preview and goes in as one undo step when it closes. *Split the contour here* (⌃⇧K, the SPLIT
  sector of the node ring): with two nodes (or a node and a spot on a side) selected it cuts the
  contour in two along a straight line; with fewer it arms the knife, which takes taps on the
  outline (a second tap cuts, the same place twice only adds a node, Esc puts the knife down). The
  board's "opens the contour" cannot be shown because open contours are not in the model. *Tidy with
  live count* (⌃⇧Y, TIDY in the segment ring): shows "n → m nodes · outline within 1.5 units (our
  heuristic)" with a cross on every node that would go, and applies on Apply as one step, after
  re-checking that the outline still gives the same count (crosses are thinned to one per 22 dp, and the bar
  says how many carry one). *Make tangent* (⌃⇧T) turns a selected handle in line with the other side of its node;
  *Level the handle* runs it along the metric line its node sits on. *Hobby curve* (H) replaces the handles
  between three or more neighbouring selected nodes with the Hobby spline's. *Primitives* (S) drags out a
  circle, ellipse, rectangle or rounded rectangle as a real closed contour (4, 4, 4, 8 on-curve points),
  snapped to the metric lines. *Measure* (M) reads distance and angle between two places and edits nothing.
  The economy strip under the header is the glyph's live box plot against its style class (class, n and
  "our heuristic" named). The desktop frame (900 dp and up) has the rail with the shapes under Primitives,
  the inspector column, and a Layers panel the rail's heading opens. The radial and the puck list only
  tools that do something: Select, Pen, Primitives, Measure. Not built: Boolean, Stroke, Anchors, Metrics.

### S12 Draw: the radial (a state of S11)
- The tool radial on a puck hold, or the object radial on a hold on a node or contour,
  exactly as UI_SPEC's radial dial. While it's open, the deck dims to 30%.

### S13 Space
- **Deck:** Space; left ‹; toggles **Spacing · Kerning** ‖ **Before · After**; right ⋯
  (Groups · .fea · Control strings · Shaping preview).
- **Content:** the control string in the user's font, with sidebearings as numbers under
  each glyph (Spacing) or pair values between glyphs (Kerning); the selected pair as an ink
  block; the inspector (left · right · advance · group · space, or the pair's); a proof under it in words the
  drawn letters can spell, at four sizes on a large screen.
- **Done when:** kerning groups and .fea round-trip through the UFO.

### S14 Check: Report
- **Deck:** Check; left ‹; toggles **Report · Economy** ‖ **Plain · Raw**; right **↻**.
- **Content:** the counts ("4 to fix · 4 to look at · 6 fine" of the 16 checks of our own on every
  platform; plus Google Fonts' own where they run), with a severity bar (solid, then a
  hatched pattern, never colour); groups (Outlines · Metrics · Provenance · Names · Licence); each item as a
  severity shape, what is the matter in plain words, what to do about it, how many letters, and an accent
  action. **Details** opens the trade's name for it, the font's own numbers, whose rule it is, the plot and the
  reviewer quote; Raw opens them all and adds the tool's lines. A last section, "What these checks do not
  measure"; a line that says whose checks ran ("Candlepunch's own checks, and Google Fonts' with Fontspector
  0.x in this browser").
- **Done when:** J2 passes, and the fail count matches a direct fontbakery run on desktop.

### S15 Check: Economy
- **Deck:** as S14, with Economy selected. Plain · Raw is hidden. Right **↻**.
- **Content:** style chips with n ("geometric sans · 30"); a sort order (Worst first ·
  A–Z) inside the page; a sticky log axis (3 → 3,000); rows as in UI_SPEC's box plot rows; an
  open row with the 30 faces and the fewest and most named; the legend and the fence
  sentence.
- **Done when:** the real sans-geometric data shows T 1,763 against 8 / 8 / 8 / 12.5 / 28
  (min / Q1 / median / Q3 / max) and the verdict "outlier".

### S16 Ship
- **Deck:** Ship; left ‹; toggles **Google Fonts · Own licence**; right **↑** build (at 35%
  while Check has fails).
- **Content:** a checklist of shapes and words: Check has no fails · names are unique ·
  OFL.txt with your copyright line · DESCRIPTION.en_us.html · the METADATA and upstream
  files · compiled on this device. The target folder, and a zip on web. The **Own licence**
  toggle drops the Google Fonts-only items and lets you pick a licence (OFL · proprietary ·
  other) and a vendor ID.
- **States:** blocked (lists the fails, each linking to Check); web preview ("builds need
  the desktop or Android app for now", with Export UFO + folder as a zip).
- **Done when:** the written folder passes fontbakery's googlefonts profile with no FAIL.

### S17 Ship: building (a state of S16)
- **Deck:** left **Close** (cancels the build safely); toggles empty; right hidden.
- **Content:** a streamed step list (make the UFO · fontmake · re-run Check on the binary ·
  write the repo), each ○ → ◐ → ✓ or ●; the elapsed time; errors in plain language with
  "Show fontmake output".
- **Done when:** cancelling leaves the project untouched, and a failure names its cause.

### S18 Learn
- **Deck:** Learn; left ‹; toggles **Lineages · Overlay · Lens · Scrapbook**; right ⋯.
- **Content:** P6's four tabs as they are today, but on the **open project**, and the
  tab row moves into the toggle arc. With no project open, Overlay and Lens say "open a
  project to compare your own letters". The mockup shows Lineages. Overlay, Lens and
  Scrapbook keep the explorer's look.
- **Done when:** J3 passes on a font other than Hyle Deco.

### S19 Workbook
- **Deck:** Workbook; left ‹; toggles **This task · All tasks**; right ⋯ (Reset task · About
  the lessons).
- **Content:** the header "Task 4 · Control characters" with an **Early** chip; why ·
  demonstration · task · gate (real) · reflection. "All tasks" is the progress list (done /
  current / todo). "Trace again with Fit" goes to S10.
- **Done when:** the reflections persist in `lessons/` across restarts.

### S20 The ⋯ menu (a state of any screen)
- A column rising from the right circle on the glass. Rows are mono labels with their
  shortcut letters; "Command…" comes first; destructive rows sit last, as ink text with a ●
  mark. Tap outside, or the left circle (now **Close**), dismisses it.

### S21 Settings
- **Entry:** Home ⋯; S01 ⋯ (long-press the +).
- **Deck:** the section arc keeps the last section, dimmed; left ‹; toggles empty; right ⋯
  (Export settings · Import settings).
- **Content, in groups:**
  - *Appearance:* Theme; Custom…; puck side (left / right); UI text size.
  - *Input:* haptics on or off; hold delay; the finger loupe on or off; stylus hover
    snapping.
  - *Motion:* reduced motion (follows the system, can be overridden); ambient room tone
    (off by default, [SCAFFOLD]).
  - *Building:* the compile runtime status (desktop: python3 and fontmake versions, found or
    missing with the pip command); layer-one runtime status.
  - *Storage:* the default projects folder.
  - *About & licences.*
- **Done when:** every setting persists and applies without a restart.

### S22 Theme editor
- **Deck:** left **Close** when there are unsaved changes, otherwise ‹; toggles **Light ·
  Dark** preview (for a theme duplicated from System); right **✓**.
- **Content:** a live preview at the top (the `o` with nodes and construction, a box plot
  row, one check item, a mini deck), then the role groups from §3.1 as rows (a swatch, a
  role name, a hex, and the paired shape shown). The guardrail messages appear inline under
  the offending row, and the ✓ circle stays dimmed until the collision is resolved.
- **Done when:** the guardrails block a collision, and an exported theme reimports
  identically.

### S23 About & licences
- **Deck:** left ‹; toggles empty; right ⋯ (Copy version info).
- **Content:** the name and version; "A System of Cells"; the Candlepunch licence in one
  sentence (FSL-1.1-ALv2 app; Apache-2.0 engine; your fonts are yours); the privacy
  statement ("Candlepunch collects nothing. The only network use is what you ask for:
  fetching a comparison font, and builds you start."); a support link, on desktop and web
  builds only (see LICENSING); third-party notices (every THIRD_PARTY.md entry plus the
  Skia and FreeType notices); fonts used and their licences.
- **Done when:** the notices are complete against THIRD_PARTY.md, and a CI check fails
  when a dependency lacks an entry.

### S24 Map (a state)
- **Entry:** long-press the section arc; pinch out past the specimen; M.
- **Content:** UI_SPEC's map, with the sections as 44 sp ink blocks. Tap one to fly there.
  The deck shows only the left **Close**.

### S25 Brief: Ask
- **Deck:** Brief; left ‹ (Back goes to the previous question, then the doors, then Home);
  toggles **Ask · Brief · Guide**; right ⋯ (Command… · Use the example letters, prototype only ·
  Start over).
- **Content:** six doors, each a cue-face specimen with a one-line caption (Style, Use,
  References, Feeling, Mirror, Blank). Choosing one opens its questions, one at a time, with the
  header's mono line saying the door and "question N" (the questions adapt to the answers, so no
  running total). Each answer is a row of type, no box: the cue-face specimen (a real typeface that
  measures as that answer), the answer's word and a short phrase, and under it how many of the
  genre's measured faces give it. The chosen answer is an ink block with paper text (§3: ink block
  for UI selection, never the accent). Skip and "I'm not sure" sit under the answers; neither is a
  failure. The References door opens on well-known faces set in their own typeface, with a search
  over every measured face. The Mirror door with nothing drawn offers **Start drawing**.
- **The wrap-up** (the end of every door, never a dead end): the brief in one sentence in the
  genre's face; "N targets · N things to settle"; **Draw first** (or **Draw next**, once letters
  exist) with the letters large and why; **See your guide** (ink block) and **Read the brief**;
  then up to three tensions "to settle, now or later", each with **Keep as signature** and
  **Change answer**; then **Ask N more** (the dimensions the door left out) and **Try another door**
  (answers carry over).
- **Revisiting one answer** (from a tension or a drift item): the header says "Changing one answer ·
  the others stay"; Back or **Keep my answer** returns without a change.
- **Done when:** a brief can be built by pictures alone, every door reaches the wrap-up, and the
  sentence changes with every answer. `FlowCompletenessTest` and the prototype's walk check both.

### S26 Brief: the Brief
- **Content:** the sentence (set large, in the cue face of the genre), the targets (feature ·
  target · origin; "our heuristic" where no measurement stands behind it), the tensions (a rule on
  the left, no box; each with its source kind and **Keep as signature** / **Change answer**), the
  faces already in the atlas that fit, and **Next: See your guide**.
- **Done when:** every number shown can be traced to the style atlas or is labelled a heuristic.

### S27 Brief: Guide
- **Content:** items grouped by kind (Next · Requirement · Tension · Drift · Craft · Learn), then the
  drawing plan with its letters set in the cue face. With no letters drawn: "Draw some letters
  and the guide will measure them". Drift items say what the brief asks, what the drawing
  measures, and what to move, with **Or change the brief**. The Next item and the end of the page
  carry **Start drawing**, which closes the Brief onto the sheet's Draw room; the Brief keeps its
  answers, door and tab, so coming back lands where the person left, with the guide measuring what
  they drew.
- **Done when:** a drifting letter produces advice naming the feature and the letters to change,
  and the page always ends in Start drawing.

The prototype for S25–S27 is `ui/v1-screens/brief/`: the real engine compiled to JavaScript
behind one page (`python3 ui/v1-screens/brief/build.py`).

---

## 7. Out of V1 (don't design yet)

GitHub push; hosted builds; nib tools; interpolation and masters; Derive (M6); the vertical
margin and proof axis; iOS; ambient sound content.

## 8. Small things for Madhav to confirm on the mockups

1. The section order: pipeline first, then Learn and Workbook at the far end of the arc.
2. Whether Home belongs on the arc, or only behind Back.
3. The exact close red: #D0342C (light) and #FF5A4E (dark) are proposals.
4. Whether the primary-action circle should be filled, to tell it apart from the ⋯ ring.
5. Whether a project's name may show on the home screen (§9.1 Privacy). A project's name is
   also its folder's name, so until this is answered the widgets withhold it and say "Your
   font"; they never show a folder path, a file or anything else the user wrote.

---

## 9. Home-screen widgets (Android)

Added 4 Nov 2026 on Madhav's decision: every app gets at least five standard Android App
Widgets that any launcher can host, written here first and then built from this section (law
6). There are no mockup boards for them; this section is their look source, and it borrows
only from §2–§3, UI_SPEC §2 and the explorer's `mk-*` marks. Android only: desktop and web
have no home screen.

### 9.1 Rules for every widget

- **A widget is a window onto the app, not a screen of it.** It has no control deck, no back
  circle, no toggles and no menu. Every tap opens Candlepunch on a screen that has the deck.
- **It never changes anything.** No widget approves, unlocks, saves or deletes (law 1: the
  drawing is the source of truth, and a home screen is no place to approve one).
- **Ground and ink.** The System theme's pair (§3): **Paper** by day (canvas `#EFE9DC`, ink
  `#17150F`, fg `#1B1915`, muted `#6F6A5E`) and **Black** by night (canvas `#000000`, ink
  `#F3F3F0`, fg `#ECECEA`, muted `#8E8E89`), following the phone's day/night setting. A custom
  in-app theme doesn't reach the home screen. No grain, no grid, no bloom. **All text is fg**:
  Paper's muted measures 4.45:1 on its canvas, under UI_SPEC §6's 4.5:1 floor, so on a widget
  secondary text is set apart by type (mono, size), never by muted ink.
- **No meaning colour.** Nothing on a home screen is selected or being snapped to, so violet
  and cyan never appear, and there is no red at all (C3's one red belongs to the deck). Green
  never carries meaning. Emphasis is an **ink block** (§2.1's selection language): fg fill with
  canvas text.
- **Every state is a shape and a word.** The shapes are the explorer's five marks plus the ink
  block, at 14 dp next to their word:

  | Shape | Mark | Means on a widget |
  |---|---|---|
  | ✓ | `mk-pass` | done: approved, saved, a task done, a check passing |
  | ◐ | `mk-warn` | part way: unlocked for editing, a change waiting to save, a check warning |
  | ● | `mk-fail` | needs you: a save failed or conflicts, a check failing |
  | ○ | `mk-info` | for information: read-only, an information check |
  | ◌ | `mk-todo` | not started, or not known: not yet approved, a task to do, a save not confirmed |
  | ■ | ink block | the current one: the task you're on, the project open now |

- **Square, flat, shadowless (C2).** No surface inside a widget is round: the bar, the ink
  blocks and the pads are square, and the explorer's state marks are glyphs, not surfaces. The
  outer corner follows the system widget radius (Android 12 and later clip every widget to it);
  the widget draws no outline, divider or card (S1).
- **Type.** Titles are sans 15 sp semibold (§2.5's header). Sentences are sans 14 sp. Labels
  and numbers are mono, uppercase, 0.14 em tracking, tabular, at 12 sp, and the main number of
  a `stat` or `progress` widget is mono 22 sp. These are UI_SPEC's sizes raised to a home
  screen's reading distance; nothing is under 12 sp. Every text has a line limit and ends in an
  ellipsis, so no text runs out of the side of the frame.
- **Three sizes each.** Each widget has a small, a medium and a large layout, and the launcher
  picks the largest one that fits the space it really gives the widget. That space is Android's
  own: on a typical phone in portrait a 2×1 is about 130 × 102 dp, a 4×1 about 276 × 102, a 4×2
  about 276 × 220 and a 4×3 about 276 × 337 (landscape rows are much shorter, about 51, 117 and
  183 dp). Each size starts where its layout fits at font scale 1, with every optional part
  shown, so a 2×1 or 2×2 is small, a 3×2 or 4×2 medium, and a 4×3 and up large:

  | Widget | Medium from | Large from |
  |---|---|---|
  | W1 Approved | 180 × 135 dp | 180 × 250 dp |
  | W2 Saved | 180 × 110 dp | 180 × 250 dp |
  | W3 Recent projects | 180 × 185 dp | 180 × 305 dp |
  | W4 Workbook | 180 × 150 dp | 180 × 310 dp |
  | W5 Lineages | 180 × 110 dp | 180 × 275 dp |
  | W6 Shortcuts | 270 × 48 dp | 270 × 110 dp |

  Small is everything below; Shortcuts' small is under 270 dp wide. At a larger font scale a
  layout can be taller than its frame: then its content is cut at the bottom of its space and
  the as-of line, pinned last, stays. Small is always one tap target, the widget's own
  destination; it never squeezes in a control.
- **Taps are at least 48 dp** and every tappable part has a spoken name. Marks sit beside
  their word, and TalkBack reads the word; a mark that stands alone (the Workbook strip) has
  its own spoken name.
- **States.** Every widget can say, in words: **no project open** ("No project open", with
  "Candlepunch reopens your last project when it starts" beneath: on Android, opening any other
  project needs a keyboard until S01 is built, so no state sends you after it); **empty** (each
  widget's own words below); **as of** (from medium up, every number about the open project
  prints "as of 4 Nov, 14:02": the time Candlepunch last published it, with the date, so it stays
  true without a redraw; it is the last line, pinned to the bottom); **not confirmed** (a save
  that was waiting when Candlepunch stopped); and **error** ("Couldn't read the project's
  widget data", or the Workbook's own line below). A small layout is a one-glance summary and
  leaves the as-of line out, for want of room at two cells; a tap opens the app, and a larger
  size shows it.
- **Privacy.** A home screen is public. Widgets show counts, times, and the Workbook's and
  Learn's own bundled text. A project's name is the family name you typed, and it is also its
  folder's name (a new project is made as `<name>/`), so the widgets **withhold names**: the
  open project is "Your font", and a recent project is its glyph count and the time it was
  opened. Whether names may show is the owner's call (§8 item 5); until then they don't. Widgets
  never show a folder path, a file name, a glyph's drawing, a reflection, a scrapbook note, a
  licence line or a designer's name. Recent projects' folders stay in the app.
- **Data.** "The open project" means the project Candlepunch has open, as it last published
  it; a fixture never stands in for it. Candlepunch writes a small snapshot a second after each
  change to the open project, to app storage that is never backed up, and the widgets read
  that. With no widget placed that reads it, Candlepunch writes no snapshot and removes the old
  one, and it runs the Workbook gates for the widgets only while a W4 or W6 is placed. Recent
  projects are read from the app's own recent-projects list each time a widget redraws. Nothing
  goes over the network; nothing is counted about you.
- **Redraws are pushed.** A widget redraws when Candlepunch publishes, when the recent list
  changes, when the language, time or time zone changes, and when a widget of its kind is first
  placed. Two redraws are timed, each one inexact alarm that doesn't wake the phone: Lineages
  and Shortcuts once just after local midnight (both name today's era), and Saved and Recent
  projects about two minutes after Candlepunch publishes a save still waiting, again while that
  same Candlepunch is still saving, so a Candlepunch that stopped shows ◌ Not confirmed. There is
  no polling.
- **No engagement mechanics.** No streaks, no "you haven't opened", no unread counts, no
  urgency. A count is shown because it answers a question, never to pull you back.

### 9.2 The widgets

#### W1 Approved (`progress`)
- **Purpose:** how much of the open project is approved and locked (law 1).
- **Default size** 2×1; resizes from 2×1 to the whole screen.
- **Small:** the count as approved / glyphs, e.g. `52 / 338` (mono 22 sp), the label
  APPROVED, and a 4 dp square bar: fg for approved, line colour for the rest.
- **Medium:** adds the title "Your font" (the project's name, once names may show), the ◐
  Unlocked for editing row with its count (only when there are any), and the as-of line.
- **Large:** adds three rows, each a mark, a word and a count: ✓ Approved · ◐ Unlocked for
  editing · ◌ Not yet approved; then the as-of line.
- **States:** no project open; empty ("No glyphs yet", with "Draw or trace your first letter"
  beneath).
- **Tap:** opens Candlepunch where you left it.
- **Data:** the open project's glyphs in every master; approved = a lock in the `locked`
  state; unlocked for editing = a lock in the `unlocked` state (an approved glyph with an open
  diff).
- **Done when:** the counts match `candlepunch.json`'s locks for the open project.

#### W2 Saved (`stat`)
- **Purpose:** is my work on disk?
- **Default size** 2×1.
- **Small:** a mark and a word, in the header's own words: ✓ Saved · ◐ Saving · ● Save
  failed · ● Save conflict · ○ Read-only, plus ◌ Not confirmed. (The web's ○ In this tab only
  can't happen on Android.)
- **Medium:** adds the title ("Your font", as W1) and, last, "saved 4 Nov, 14:02" (Saved) or
  the as-of line.
- **Large:** adds one sentence above that line: Saved "Your changes are in the project folder." · Saving "A
  change is waiting to be written." · Save failed "The last save failed. Open the project to see
  why; your change is still there while Candlepunch runs." · Save conflict "A file changed
  outside Candlepunch. Open the project to choose which to keep." · Read-only "This project is
  open elsewhere or was made by a newer Candlepunch; changes here aren't saved." · Not
  confirmed "Candlepunch stopped while a change was waiting to save. Open the project to check."
- **Not confirmed** replaces ◐ Saving when the Candlepunch process that published it is no
  longer running. The save check (§9.1 "Redraws") is what redraws W2 after that process stops.
- **States:** no project open.
- **Tap:** opens Candlepunch where you left it.
- **Data:** the open project's save status (`ProjectSession.saveStatus`).

#### W3 Recent projects (`list`)
- **Purpose:** S01's recent list, at a glance.
- **Default size** 4×2.
- **Small:** the most recent project's row title, with the label RECENT.
- **Medium:** the label RECENT and three rows, each 48 dp tall. **Large:** five rows, then "4
  more in Candlepunch" when there are more.
- **Row:** while names are withheld (§9.1 Privacy), the glyph count, "338 glyphs" (sans 15 sp
  semibold, one line), over a mono line, "OPENED 4 NOV 14:02"; a project the list has no count
  for is "Opened 4 Nov, 14:02". Once names may show: the name over "338 GLYPHS · OPENED 4 NOV
  14:02". The project open in a running Candlepunch carries an OPEN ink block at the row's end.
  Most recently opened first.
- **States:** empty: "No projects yet", with "Projects you open in Candlepunch show here"
  beneath; error: "Couldn't read your recent projects", with "This list redraws when
  Candlepunch next opens a project".
- **Tap:** a row opens that project, as S01's row does. The open project is closed only once
  the tapped one has opened, so one whose folder has moved, whose access was lost, or that
  can't be read says so in the app, in one line, and the app stays as it was, undo history
  included. The label opens Candlepunch where you left it.
- **Known gap:** OPEN is drawn from the running Candlepunch at each redraw. If Candlepunch is
  swiped away with nothing waiting to save, nothing redraws W3, so OPEN stays on that row until
  the next redraw; Candlepunch reopens that project when it next starts.
- **Data:** the app's `recent-projects.json` (glyph count from its summary). Its outlier
  count isn't measured yet, so no widget shows it (law 5). No folder or path is ever shown.

#### W4 Workbook (`progress`)
- **Purpose:** where the open project stands in the Latin Workbook (S19).
- **Default size** 4×2.
- **Small:** the label TASK 4 OF 12 and the task's title.
- **Medium:** the label WORKBOOK · EARLY, the title "Task 4 · Control characters", a strip of
  twelve squares (✓ done, ■ current, ◌ to do; each one spoken, "Task 4, current"), and "3 of
  12 done".
- **Large:** adds the current task's gate in up to two lines ("Gate · node economy against
  the box"), then its checks, one per line, each a mark and a count, most urgent first ("● 3
  fail", "✓ 1 pass"; a check Candlepunch can't measure, such as a judgment call, shows "◌ 1 not
  measured"), and SCAFFOLD when the task's text is scaffold.
- **States:** no project open (§9.1); error ("Couldn't run the Workbook gates"); not worked
  out ("Workbook not worked out yet", with "Candlepunch works it out the next time it has a
  project open": no W4 or W6 was placed when the project was last published); as-of line on
  medium and large.
- **Tap:** opens the Workbook.
- **Data:** the twelve tasks (`workbook-latin.yaml`), each gate run for real on the open
  project's default master, against the project's own style class when the corpus has it
  (else `sans-geometric`), plus the confirmed tasks in `candlepunch.json`. The same rule as
  S19: tasks are done in order.

#### W5 Lineages (`card`)
- **Purpose:** one era from Learn's Lineages, a different one each day.
- **Default size** 4×2.
- **Small:** the era's name (title) and its date (mono), e.g. "Didone · C. 1790".
- **Medium:** adds the label LINEAGES · 4 OF 10 and the caption, two lines.
- **Large:** the caption up to five lines, the three feature tags as a mono line, "made with
  the pointed pen, then the compass", and SCAFFOLD when the scene is scaffold.
- **Which era:** the ten era scenes in their play order, one per local day, in turn. It
  doesn't track whether you read it.
- **States:** none beyond error; it needs no project.
- **Tap:** opens Learn.
- **Data:** `scenes/lineages/*.yaml`, the same scenes the Lineages tab plays.

#### W6 Shortcuts (`pads`)
- **Purpose:** one tap to the three places Candlepunch has.
- **Default size** 4×1. Small is anything under 270 dp wide (three pads need it: WORKBOOK in
  mono with its tracking is about 71 dp); medium starts at 270 × 48 dp; large starts at
  270 × 110 dp. Shortcuts has no top or bottom padding, so its pads keep 48 dp in a one-row
  widget.
- **Small:** one pad, RESUME.
- **Medium:** three pads in a row: RESUME · WORKBOOK · LEARN, each a square ink block
  (canvas text), at least 48 dp tall.
- **Large:** the same three pads, each with a mono line beneath: YOUR FONT when a project is
  open (its name, once names may show) or CANDLEPUNCH, the current task ("TASK 4 · CONTROL
  CHARACTERS", or "LATIN WORKBOOK"), and today's era ("LINEAGES · DIDONE"), which turns just
  after local midnight with W5.
- **Tap:** RESUME opens Candlepunch where you left it; WORKBOOK opens the Workbook; LEARN opens
  Learn.
- **Data:** as W1, W4 and W5.

### 9.3 Picker previews

Each widget's picker preview is its medium layout with the mockups' sample (338 glyphs, Task 4
· Control characters, Didone), drawn as the widget draws it today, names withheld ("Your font",
recent projects by glyph count), shown only in the launcher's widget picker and never on a home
screen.
