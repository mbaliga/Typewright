# images/

Nothing is here yet. No file in this directory is a placeholder: Play rejects a listing
that shows a screen the app does not have, so every graphic must come from the real app
or be real artwork.

Needed (sizes from `Personal-Tracker/store/ASSET_SPECS.md`):

- `icon.png`: 512x512, 32-bit PNG, no alpha, no baked-in rounded corners. `TRADEMARKS.md`
  names the icon as an isometric Doric-capital T, but no icon file exists in this repo, and
  the Android manifest declares no `android:icon` (there is no `res/` directory in
  `app-android`), so the app would install with the system's default icon. The adaptive
  launcher icon has to be built into the app before upload as well.
- `featureGraphic.png`: 1024x500, no alpha. Keep text out of the outer 10%.
- `phoneScreenshots/`: 2 to 8 images, 9:16, for example 1080x1920, no alpha. Owner-captured
  on a real phone, only of screens that exist today:
  1. Learn, Lineages tab (the era strip and scrubber)
  2. Learn, Overlay tab (layers with their colour and line-pattern swatches)
  3. Learn, Lens tab (a term selected, with its definition)
  4. Workbook, one task, with its SCAFFOLD mark visible
  5. The sheet, Draw room (it shows demonstration content; do not caption it as the user's font)

  Do not shoot a camera screen, an import screen, a compile or Ship screen, or anything
  from the V1 mockups: none of them exists in the app.
- Tablet screenshots only if the listing claims tablet support. It does not.
