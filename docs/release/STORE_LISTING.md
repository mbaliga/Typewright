# Google Play listing

> **Draft for Madhav's edit.** Nothing here is submitted. The store name, the descriptions and the screenshots are
> the owner's to approve. Claims are limited to what 1.0.0-rc1 builds (`CHANGELOG.md`); on-device behaviour has not
> been run by whoever wrote this draft.
>
> Every line about what the Android app does is a claim about a phone: keep it only after the owner has run it on
> the device (the P19 device checklist).
>
> **Open owner action (D2): the name "Candlepunch" is not cleared.** Play's app name and the application id
> (`com.asoc.candlepunch`) both carry it. Do not create the listing, and do not tag `v1.0.0-rc1`, until the
> trademark search through Shiva (Classes 9 and 42) has come back. If the name changes, the application id
> changes too, and a Play application id can never be changed once an app is published.

## Name and category

- **App name (30 characters max):** Candlepunch  _(pending D2)_
- **Category:** Art & Design (alternative: Education)
- **Tags:** typography, font design, creative tools
- **Contact:** website and email: _owner to fill in_. **Privacy policy:** the published `docs/release/PRIVACY.md`.

## The texts themselves

One copy, in the layout the store tools read; edit them there and nowhere else:

| Field | File | Limit |
|---|---|---|
| App name | `fastlane/metadata/android/en-US/title.txt` | 30 |
| Short description | `fastlane/metadata/android/en-US/short_description.txt` | 80 |
| Full description | `fastlane/metadata/android/en-US/full_description.txt` | 4000 |
| What's new, version code 1 | `fastlane/metadata/android/en-US/changelogs/1.txt` | 500 |
| Icon, 512 x 512 | `fastlane/metadata/android/en-US/images/icon.png` | |

`python3 tools/release/check_store_listing.py` (CI's core job) fails when a text is over its limit, when the
current version code has no release notes, or when the icon is the wrong size.

Alternatives for the short description: "Draw letters on paper, photograph them, build a font." · "A font studio that
teaches while you draw."

Not on Android in this version, and not to be listed: GitHub push, interpolation between masters, hosted builds.

## Keywords and search terms

font maker, make a font, font creator, typeface design, type design, lettering, calligraphy, hand lettering to font,
handwriting font, glyph, kerning, UFO, TTF, Google Fonts, Devanagari, kana, learn typography.

Play has no keyword field: these go naturally into the description. Do not stuff them.

## Screenshots to capture (owner, on a device)

Phone, portrait, 1080 x 1920 or larger, 2 to 8 images. Take them on the device from a release build; this repository
has renders from the test harness in `docs/screenshots/` that are not store screenshots and were not taken on a phone.

1. Home with the sample project open (the font Hyle Deco).
2. Capture's camera over a printed sheet, with the cells found.
3. Trace's scrubber on one letter.
4. Draw, with the economy strip showing point counts.
5. Space, with a kerning pair.
6. Check's report, showing a fail with its explanation.
7. Learn's Anatomy Lens.
8. About, showing licences and the privacy statement (the Play build has no support link).

Also: the **feature graphic**, 1024 x 500 (to be designed). The icon is done (table above).

## Not to say

Not "guaranteed Google Fonts quality", "AI", "professional-grade", "works on iPhone", "Windows", "Mac", "GitHub
push", or anything about speed or reliability on a device nobody has measured.
