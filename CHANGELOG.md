# Changelog

All notable changes to Candlepunch (called Typewright until 24 December 2026) are listed here, newest first. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the version numbers follow
[Semantic Versioning](https://semver.org/). The version is written once, in `version.properties`.

On-device behaviour (Android) and behaviour in a real browser were not run by whoever wrote this file; the
build environment has no phone, no emulator and no display (`CLAUDE.md` law 4). Items marked "owner-verified
only" are built and compile-checked and wait for the owner to try them.

## [Unreleased]

### Changed: the way in, for somebody who has never made a font

- **A new font asks for its name, and then says what comes first.** The page that does so never showed: the list of projects stayed over it, and it
  came up later, under the Brief. Everything on it but the name is optional and in plain words.
- **No page of a font without letters is a dead end.** Overview, Letters, Weights, Draw, Space, Check and Export each say what they are for and lead
  to the two ways to begin: pick a letter and draw it, or draw on paper and add photos.
- **An empty letter opens with the pen in hand** and a line that says how to draw with it. A new font has the heights of the printed sheets, so there
  are lines to draw between. Draw has Undo on its page and not only in its menu.
- **Export begins with the font file**, ready to install, and says what to do with it. Publishing on Google Fonts comes after it. The page was called Ship.
- **The round buttons say what they do**, in a word over each.
- Letters, and not glyphs, in the menus and messages; "done", and not approved; Shapes, Combine and Heights for the tools Primitives, Boolean and
  Metrics; Boxes for the cells of a sheet. Keys are shown where there has been a sign of a keyboard. In a question before something is lost, the answer
  that loses nothing is the bold one.
- **Undoing a closed shape gives the path back**, open and one point from closing, and not an empty page.
- An empty letter cannot be marked as done, unless it is a space. A new font starts with the room between lines that Google Fonts asks for, so Check
  does not fault a font for what its maker never chose.
- The Workbook speaks of steps, of what to do and of whether it is done, and says how a step that is yours to judge gets marked.
- A font file chosen where a zip was asked for opens as the font it is. Any other file is refused in plain words.
- **The saved font file has the name the font has now**, and not the one its folder was made with. So does the list of projects. In a browser the
  header says "saved in this browser", because clearing the browser's data clears the font too.
- Marking a letter as done offers another one. The tools say what they are for, under their names, where there is height for it.
- Add letters counts the alphabet first and the whole set after it. What can be built can be taken out again with one press on the page.
- Export and Check say that the part for Google Fonts is not needed for a font of one's own.
- The list of fonts counts a letter once, however many weights it is drawn in, and the open font as it is now.
- Learn's views are Styles, Compare, Parts and Scrapbook, and the twelve steps have names that need no teaching.
- The space between words comes along with a font's first letter, since nobody thinks to ask for it. Undo says "Add a letter" and not "Add glyph".
- With no fonts yet, a wide page has what to begin with in its middle and not in its corner.

### Fixed

- **An SVG comes in as it is drawn.** Rounded corners of a rectangle were squared, and hidden shapes were filled in. Corners stay round now, what is
  hidden stays out, and a stroke round a filled shape, which a font cannot hold, is said for each file on Capture and in Trace.
- **Nothing is cut off on Windows.** Check said that a font's Windows heights cut off its tallest letters, and nothing could change them. Font
  info now makes room for every letter in one step.
- **A font for code can say that it is one.** Font info marks a font as monospaced, which is how programs find it, an opened font keeps its
  mark, and Check asks about a font of one width that has none.
- **One character, one letter.** In a font whose glyphs have names like uni0031, Trace made a second glyph for the same character, and no build
  worked after it. The drawing now goes to the letter that is there. A UFO that already gives one character to two letters says so.
- **A zip that is no project is turned away** in the browser version before anything of it is kept.
- A letter cannot be made narrower than nothing. An opened font says when its kerning is in a table that is not read. A weight whose letters were
  only spaced, not drawn, still says that it is a copy.
- **A project whose folder is gone is not half saved.** When the folder was moved, renamed or deleted while the font was open, a save left a new
  one there with only the files that had changed, and said it was saved. The app now says that the folder is gone, and offers to try again, to
  write the whole project there again or to save a copy. "Keep mine" after another app's change makes every file yours, not only the ones
  that differ in your last edit.
- **A font of several weights is built where fontmake is installed.** The app handed it to fontmake, which it runs on one weight only, and stopped.
  Its own fontc builds it now.
- **A new build follows the font.** A description or licence that nobody had touched counted as written by hand once the font had changed, and
  stayed as it was. Only what you wrote is left alone now. Files an earlier build made under another name or licence are named, not deleted.
- **A UFO beside a project opens.** One folder holds one project, so a second UFO in it was refused. It comes in as a whole copy in a folder of
  its own, other layers and pictures too, and any UFO can be opened that way.
- **Feature code you typed and did not save** is kept with the project when the app closes or another font is opened.
- Renaming or deleting a letter follows it through the lists a UFO keeps by name, and deleting says when features still name it. A UFO whose curves
  have one handle or none opens. An import says when feature code takes in another file.
- **A kerning group is renamed and deleted in every weight.** Its pairs were changed in the open weight only, so the others lost theirs.
- **Trace asks before it takes the place of your own drawing.** Accepting a trace replaced a letter you had changed by hand and not yet
  approved. It now shows yours dashed over the trace and asks which to keep, and goes on to letters that nobody has worked on.
- **What you wrote stays when you build again.** The description, the authors and a licence of your own were written over with a new draft.
  They are kept and named, and the first build into a folder that holds a copy says what it replaces before it writes.
- **Your own font opens, whatever its licence tells others.** A font under a closed licence was refused, and one that reserves its name had to
  be renamed, also by the person who made it. The import now asks whose it is. A font begun in Candlepunch may reserve its own name too, and
  only Google Fonts' folder minds.
- **Letters from a sheet fit a font on 2048 units**, or any other number. They came in at 1000 and were half as tall as the rest.
- **A letter can be deleted and renamed**, from the menu in Draw: in every weight, with its kerning, and undone in one step. Letters built from
  it keep their shape.
- **A letter with nothing drawn is found.** Check names every character that would show a gap, and no build goes out with one.
- **One damaged file no longer shuts the project.** A list of photographs, a scrapbook or lesson answers that cannot be read start empty, with
  the damaged file kept beside them. A folder that cannot be written to opens to look at.
- **A path you began is still there** when you come back to the pen or to the letter.
- "Put back" returns every drawing a batch replaced. A project opened while another window had it can be opened again once that window lets go.
  On a phone the drawing hints no longer speak of keys. A font under the Apache licence goes out with the whole licence.
- **Google Fonts' folder never calls a font open that is not.** Its metadata and its request named the Open Font License whatever the font
  itself stated. The folder now waits until the font is under that licence, which one press on Ship can choose, and the text is written from
  what the font says.
- **A font that began as a Light gets its Regular.** Adding one was refused, with a sentence about a glyph. Any drawn weight can now be the
  one the font opens on, so the first can also be taken out.
- **An italic is not taken in as an upright weight.** It is refused, with the way to open it as a font of its own.
- **Renaming in Font info renames the whole font.** The family's name changes in every place that holds it and in every weight, and a style
  name that is a weight sets the weight with it.
- **An undo shows what it undid.** When the change was in another letter or another weight, Draw goes there and says what it was; Space says it too.
- A name that is long only for Google Fonts no longer stops a font under your own licence. A letter traced again keeps the white that was set
  on both its sides. A project open in another window is not deleted. "Save a font to try" keeps what the font says about embedding. Labels
  are never smaller than 10 sp, and our own estimates are called that.
- **A letter drawn partly from another letter is safe.** A UFO can keep an Ø as an O with a bar drawn beside it. Such a letter is opened as one
  drawing, and its file now says so from the first save. It still pointed at the O, so renaming the O left a project that did not open, and
  redrawing the O gave a font that did not look like the screen.
- **A font with several weights works under any licence.** Under a designer's own licence it was built without the names programs make their
  style menus from, and with strokes that could show holes where they cross. A font under the OFL can be embedded, whoever publishes it.
- **A copy is not a Bold.** Weights, Ship and "Save a font to try" say which letters of a weight are still those it was copied from, and a
  weight nobody has drawn on is not shipped.
- **Scans belong to a weight.** Sheets for a Bold no longer count as second photographs of the Regular's, and Trace offers a letter only the
  drawings of its own weight.
- **Turning a font's curves into ones to draw with turns every weight**, point for point, so weights that matched still do.
- **Google Fonts' folder can be built past our own estimates.** When all Check has left is an estimate, "I looked, and it is meant so" builds the
  folder and the request says so. Rules of Google's, names and licences still stop it.
- A UFO with an unfinished path is refused with the names of the letters that hold it. Positions between whole units are said to be rounded.
  A weight added from a file says what it leaves out. An opened font is sent to Draw and not to an empty Trace. The navbar no longer slides
  where the device asks for less motion.
- **Exporting into the folder that holds the font's own sources keeps them whole.** Ship wrote its copy of the UFO over the one that was
  there, and the layers, pictures and data that Candlepunch does not read went with it. They now stay, and the exported UFO carries them.
- **A crash report holds no text from the project.** It could quote the message of the fault, which can name a file or a letter. It now holds
  the place in the code, the version and the device's system.
- **Opening an existing font loses less.** A zipped UFO brings its other layers, pictures and data. Kerning is read for every script in a font
  file, not only the first, and a second weight brings its own. What is not read is named before the import. A font file stays marked as one
  after its curves are turned, and so does a weight copied from it.
- **A letter named by hand on a sheet can be typed.** It had a name and no character. Capture now asks for the letter itself.
- **Ship checks every weight** that goes into the font file, and says which weight a fault is in. It looked only at the first.
- **A font under your own licence is no longer stopped by rules it does not have to follow.** Only a missing name or licence stops it; the
  rest is shown for you to judge.
- **A screen reader can reach the drawing tools on a phone.** The round tool button is now a button to it, with every tool as an action.
- When several photographs could not be read, all of them are named, not only the last. The note about points fits on a small phone.
  Deleting a project in the browser leaves no copy under the app's former name.
- **Working on a UFO in its own folder leaves everything in it that Candlepunch does not read.** The first save on a computer deleted
  the UFO's other layers, its pictures and its data, which the app had said it would leave alone, and its list of layers named only one.
  They now stay as they are and stay listed, and a copy of the project takes them along. Phones and browsers work on a copy and were
  never affected.
- **Letters from a sheet are spaced by their shapes.** They all came in as wide as their boxes, so a font made on paper looked like a
  typewriter's until every letter was spaced by hand. A letter now gets its sides as it is accepted, and the earlier ones follow while nobody
  has set them. Space can do the same for a whole font, and Check says when every letter still has one width.
- **A new font has a name.** A project started as Untitled stayed Untitled in every menu it was installed into, and a second one took the
  first one's place. Saving a font now asks for the name first, naming the project in New project names the font, and Check fails "Untitled".
- **Photographing a sheet again no longer throws the earlier photograph away.** Both stay, and Capture asks which to use; a letter that is
  only on the earlier one can still be traced. A sheet that is removed can be put back.
- **The projects page always shows how to open a font, a UFO or another project**, and how to save a copy. They went away with the first
  project.
- **A screen reader and the Tab key no longer go through the drawing page while another page is open.**
- Links, rows and chips are larger, a finger that lands just beside one still presses it on every device, and every row that can be removed
  shows a cross. A screen reader now reads the whole of Ship's checklist, with its links.
- The store text says which font files open: TrueType `.ttf`, and UFO. It said OpenType too, which the app refuses.
- A UFO whose default layer goes by another name than `public.default`, as some tools write it, opens.
- **A save that failed half way no longer blocks every later one.** The app took its own half-written files for somebody else's change
  and stopped saving. It now goes on where it stopped, tries again by itself, and says on screen what is wrong, with ways out: try again,
  keep mine, load the other version, save a copy. Closing the window or opening another project asks first when something is not saved.
- An edit made while a save was running is saved too, a drag that is let go of leaves no trace in the files, and pictures in the project
  survive a full rewrite.
- **On Android, leaving the app saves at once.** It used to wait for the autosave's pause of up to ten seconds.
- **The privacy policy says what the browser version keeps** (projects stay in the browser after the tab is closed) and how to remove it.
  A project kept by a browser can now be deleted there; taking it off the list used to leave it behind.
- **A font made from scanned sheets has a space.** No sheet has a box for it, so it was missing and words ran together. It comes with the
  first letter accepted, is sized from the font's own letters as they arrive, and stays as it is once you set or approve it.
- A space started from the character set is as wide as a space, not as an n.
- The store text no longer says that Google Fonts' checks need the Linux version.

### Changed

- **Check says what is the matter in plain words, and what to do about it.** "Some curves are made of short straight lines", not "Curves are
  polygons". The term, the font's own numbers, whose rule it is and what a reviewer once wrote are under Details, and Raw is as it was. The two
  sets of checks are called what they are: Candlepunch's own, and Google Fonts'.
- **Space uses the room of a large screen.** The string is as large as the page allows, and the proof sets real words from your own letters at
  four sizes. The width of the space between words is a number of its own beside the letter's.

### Added

- **A font can have several weights.** The Font place has a Weights view: every drawn weight with the same word in it, a slider that shows
  any weight in between, and the letters that do not match yet with what is different about each. A weight starts as a copy to draw on, or
  comes from a file of the same font. The header says which weight is open and goes to the next one on every page; Draw shows the other
  weight as a thin line behind the letter. Where every letter matches, "Save a font to try" and Ship make one font file with every weight
  in it, with the drawings, the designspace and the builder's settings in Ship's folder. Nothing thickens a letter by itself: a bold is drawn.
- **A new navbar.** Two curved bands and two buttons, each with one job. The lower band is where you are in making the font: Font,
  Capture, Draw, Space, Finish, all five always in sight. The upper band is the views of the open place. The left button shows the font in
  real words from any page and goes back again; the right button is the page's one main action. A part with no job is not drawn. The page's
  menu is in the header, always in the same corner.
- **A layout for each screen size.** From 640 dp (a phone on its side, a foldable, an iPad, a computer) a page puts its two parts side by
  side: the letters and what to do about them, the drawing and its settings, the checklist and the folder. The letters grid, the captured
  cells and the string in Space use the width there is. An empty Capture shows the sheets to print, and an empty Trace what tracing does.
- **Home speaks plainly.** "38 with too many points" instead of outliers and fences, what the letters are compared with, and which part of
  that is our own estimate.
- **Copy, cut and paste in Draw**, within a letter, between letters and between projects (Ctrl C, X and V, and in the menu for touch).
  With one curve copied, or a few in a row, Paste gives its shape to as many curves of another letter: their nodes stay where they are, so
  a stem keeps its width, and the curve is mirrored or read from its other end to suit the place. Contours can be flipped and turned.
- **Draw marks what is worth a second look** while the letter is open: a side almost level or upright, a node just off a metric line or in
  the middle of a straight side, two nodes nearly on top of each other, a curve with no node at its furthest point. A count under the
  header goes round them one at a time and says what is wrong.
- **Ctrl D duplicates a contour**, and in an italic the accents stand along the font's slant.
- **The Workbook's lessons are written for the person learning**, in plain words, with nothing about this repository in them.
- **Home has a Proof**: your own words in the letters as they stand, from 64 down to 11, dark on light and light on dark, with a Before to
  flip to in place (the font as it was opened, or as you last kept it). Characters not drawn yet are named.
- **Ship saves a font to try.** "Save a font to try" builds the project as it stands and saves the one .ttf, also while Check has fails:
  the release stays blocked, trying the font does not.
- **Google's checks run in the phone and tablet apps.** Fontspector, with Google Fonts' profile, is linked into the app's own library beside
  fontc, and runs on a computer that has no Python or Fontspector too. Nothing is sent; the checks that would ask a server are skipped.
- **The pen holds the font's own slope.** Points and handles catch on level, upright, 45 degrees and the slopes the font's own straight
  strokes already have (68 degrees in Hyle Deco), as well as on its metric lines.
- **The browser version opens Learn and the Workbook** and compares letters with the measured faces; its data files are fetched beside the app.
- **The browser version builds and checks fonts.** Google's compiler (fontc 2.0.1) and its checker (Fontspector) run inside
  the page, in a worker, on the visitor's own device. Projects are kept in the browser, and a project can be saved and opened
  as a `.zip`. Nothing is uploaded.
- **Built glyphs.** An accented letter is its base and its mark, placed by their anchors and redrawn when either changes.
  A glyph edited by hand stops being built.
- **Character set**: the font against Google Fonts' own Latin lists, everything that can be built from what is drawn in one
  press, and the glyphs left to draw, the most useful first.
- **The Stroke tool draws curves.** It lays a pen path (a tap is a corner, a drag a curve), closes into a ring, cuts its ends
  square, level, upright or round, and starts at the width of the font's own stem.
- **Suggested spacing and kerning** from the white between the font's own letters, shown before and after.
- **Opening a TTF keeps its kerning and its accents' attachment places** (`GPOS`), and one step turns its TrueType outlines
  into cubic curves with a node at each corner and extreme.
- **A UFO opens from a `.zip`** on phones, tablets and in the browser.

### Changed

- **The app has its own icon**: a candle that is also a lowercase i, with the flame for its dot, drawn again for the smallest sizes.
- **The app is called Candlepunch.** It was Typewright, a name another font editor already had. Its application id is now
  `com.asoc.candlepunch`. Projects, themes and settings saved by Typewright still open; a project's `typewright.json` becomes
  `candlepunch.json` the first time it is saved.
- A composite in an opened TTF stays built from its parts where the file's own numbers allow it.

## [1.0.0-rc1] - not tagged yet

**This release candidate must not be tagged until the name "Candlepunch" has been cleared (decision D2;
`docs/release/RELEASE_CHECKLIST.md`).** No tag, store listing or GitHub release exists.

### Added

- **Open a font you bring** (a TrueType `.ttf` or a UFO folder) and work on it as a project. Its outlines are locked as
  approved until you unlock them (law 1).
- **Projects as plain files**: a project is a directory of UFO 3 and JSON, with autosave and undo and redo. It is
  written to be opened in FontForge, Glyphs and RoboFont (the UFO is checked with fontTools' own ufoLib in CI).
- **Capture and Trace**: print Candlepunch's template sheets (Latin, plus Devanagari, kana and Arabic Naskh
  packs), draw on paper, then photograph or scan them. Cells are found from the sheet's markers, flagged when
  uncertain, traced, fitted to curves and reviewed on a scrubber before you accept each glyph. SVG drawings can be
  imported too. The Android camera is compile-checked only (owner-verified only).
- **Draw**: pen, knife, tidy with a live node count, tangent and Hobby curves, primitives, measure, boolean,
  stroke, anchors, metric lines, layers and an economy strip. Boolean cuts a straight side exactly where another shape
  crosses it, on sides read from a UFO too.
- **Space**: sidebearings, kerning, kerning groups and the `.fea` file.
- **Check**: fifteen checks of the project's own sources (layer two) in a report, with node economy judged
  against a measured distribution; on Linux desktop with Python, Google Fonts' own profile on the compiled font
  (layer one). A check with no measurement behind it says "our heuristic".
- **Compile and Ship** (Linux desktop and Android): build a TTF with fontmake, or with fontc inside the app on a phone
  and on a computer with no Python, and write a Google Fonts repository folder
  (OFL text, METADATA, description draft, sources, a ready-to-paste request). Ship stays blocked while Check has
  any fail. The page names the compiler. On the web the folder is a zip without the font. Compiling on Android is
  proven on an emulator; on a phone it is owner-verified only.
- **Learn**: Lineages, the Anatomy Lens and the Scrapbook, with real fonts and real data.
- **Workbook** (Early, lessons in progress), **scripts** Devanagari, kana and Naskh in Draw and Space
  (Preview; there is no conjunct or joining preview yet), and the **Brief** (partly built).
- **About and licences** on every target: the version, the licence in one sentence, the privacy statement and a
  link to the policy, a support link once there is a page for it (never on Google Play) and every third-party notice, including those Skiko
  needs for Skia, FreeType and libpng. A script and a CI check keep the notices equal to `THIRD_PARTY.md`.
- **Themes**: five built-in grounds and a theme editor with guardrails (meaning colours stay distinct).
- **Release engineering**: one version file; R8-minified release build with keep rules, a smoke test of the
  release APK, signing read from environment variables; an AAB for Play and an APK for direct download; a Linux
  app image with a bundled JRE and a script that wraps it into an AppImage; a static web build with a Preview
  banner and a locale guard; a one-page privacy policy; store and landing copy drafts.
- **iPhone, iPad and Ubuntu Touch** builds of the same app, unsigned and experimental: one iPhone and iPad app with the
  system's own pickers that builds the font itself (fontc), and a click with a bundled runtime. None has run on a device.
- **Linux packages**: AppImage, `.deb`, `.rpm`, tarballs for x86_64 and arm64, and a Flatpak bundle, built by CI.
- **Mac and Windows**: a `.dmg` for Apple silicon and an `.msi`, unsigned and experimental, both with fontc built in. CI
  installs and starts them; nobody has used them on a real computer.
- **Six home-screen widgets** on Android (progress, saves, recent projects, Workbook, Lineages, shortcuts). They never
  show a project's name.
- **Android 16**: edge to edge, the back gesture closes what is open before it leaves the app, and large screens.
- "Open project…" opens a project folder on the desktop and on Android, and the desktop keeps recent projects,
  settings and themes between runs.
- Local crash report on Android: kept on the device and shown on the next launch for you to copy. Nothing is sent.

### Changed

- The web build's blank page on browsers that report a locale such as `en-US@posix` is guarded against.
- The Android manifest drops `ACCESS_NETWORK_STATE`, which a library added; the app declares only the camera.

### Not in this release

GitHub push, shaping previews, hosted builds, interpolation and masters, derived weights and obliques, nib
tools, layer one on Android, iOS and the web. The web build is a Preview: it cannot compile a font
or run Google Fonts' own checks.

### Known

- Candlepunch makes **no network connections of its own** in this version. The Google Fonts comparison fetch is not
  built yet (`docs/OPEN_QUESTIONS.md`).
- The release APK and AAB are unsigned until the owner supplies signing secrets.
- A font from Candlepunch is not guaranteed to be accepted by Google Fonts; Check and Ship exist to find the
  problems a reviewer finds first.
