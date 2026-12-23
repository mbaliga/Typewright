# Checks on a phone before the Android release

Twelve things only a phone can answer; the build has none, so nothing here has been run. Use the signed release
APK or the internal-testing build, not a debug one. Mark each pass or fail; anything marked **stop** blocks the
release. It takes about half an hour, plus a printer for checks 5 and 6.

The longer, per-platform lists are in `docs/release/DEVICE_CHECKLIST_*.md`.

1. **First run (stop).** Install fresh and open it. Home shows a way to start; nothing sits under the status bar,
   the camera cut-out or the gesture bar, in light and in dark mode.
2. **Sample (stop).** Try the sample font, then visit every section from the deck: Capture, Trace, Draw, Space,
   Check, Ship, Learn, Workbook. No crash, no blank screen, no button that does nothing.
3. **Back.** From a glass sheet, from the camera and from a section, swipe back. One swipe closes one thing. On
   Home it leaves the app, with the system's preview of the home screen while you swipe.
4. **New project (stop).** Make one in a folder you choose. Draw a glyph with the pen, wait for "saved", swipe the
   app away from recents, open it again: the glyph is there.
5. **Camera (stop).** Print a Latin sheet, draw on it, open Capture's camera. Deny the permission once and read
   what it says; then allow it, photograph the sheet, and see the cells found.
6. **Trace (stop).** Accept three letters from that photo. They appear in Draw, locked.
7. **Open a font.** Open a TTF of yours through the file picker. Turn the phone while the picker is open.
8. **Check.** Run it on the sample. The report fills in, and layer one says why it can or cannot run on a phone.
9. **Ship (stop).** On the sample, choose Own licence and a folder, and build. The page names fontc and says how it
   went; the folder has the text files and a `.ttf`, and that font opens or installs in another app.
10. **Large screen and rotation.** Rotate in Draw with a glyph open; if you have a tablet or a foldable, use split
    screen. The project stays open and the deck stays reachable.
11. **Widgets.** Place Approved, Saved and Recent. They match the app, show no project name, and a tap opens the
    right place.
12. **About.** The version is the one you installed, the licences open, and the privacy statement is there. A Play
    build has no support row.
