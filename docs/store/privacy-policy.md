# Privacy Policy: Typewright

> **Draft for owner review.** Working copy of the hosted page. It describes what the code on
> branch `claude/default-store-listings-u991hc` (based on `main` @ `971a577`, versionName
> `0.0.1`) does, read on 2026-11-29. It is not checked against a release build or a device.
> Re-check it against the release you publish, and against `play-console.md` (the Data safety
> answers must agree with this page).
>
> Intended hosted URL: **https://asystemofcells.com/typewright/privacy**. The page and the
> mailbox below do not exist until the owner creates them.
>
> When a later version adds any network feature, a camera or a photo picker, change this page
> **before** that version is uploaded (see "Changes" and the Listing gate in `play-console.md`).

**Last updated: 29 November 2026**

Typewright is a type-design app for Android (package `com.asoc.typewright`), made by
A System of Cells. This policy covers the Android app, version 0.0.1.

## The short version

A System of Cells receives nothing from the app. The app has no accounts, no advertising,
no analytics and no tracking, and it does not use the network: it does not declare the
`INTERNET` permission, and its code makes no network requests. We run no server that the app
talks to.

## What we collect

**Nothing.** The app sends no data to us or to anyone else, because it sends no data
anywhere.

## What the app can access on your device

- **Camera, photos, microphone, location, contacts:** none. The app does not request these
  permissions and has no code that uses them. The Scrapbook's "+ photo" button adds a
  placeholder pin and does not open a camera or a photo picker.
- **Files:** the app has no storage permission. This build contains the code for a folder
  picker built on Android's Storage Access Framework, which would let you choose one folder
  for your projects and would then keep read and write access to that folder only. No screen
  in this version opens it. When a version does, the app can touch only the folder you
  choose, and you can revoke that in Android's settings or by uninstalling.
- **Permissions:** the app declares none of its own. See "Permissions" below.

## What is stored, and where

In the app's private storage on your device, the app keeps a small list of recently opened
projects (a location and a time) under its own `config` folder. In this version no screen
creates or opens a project; the only route to the project commands is a command palette
opened with a hardware-keyboard shortcut, and no folder chooser is connected to it, so the
list is expected to stay empty. Notes you type in the Scrapbook are held in memory, and are
not written to a file unless a project is open.

The app turns off Android's cloud backup, so Android Auto Backup does not copy this data to
your Google account. It does not configure Android's phone-to-phone transfer, and on some
devices that transfer can still carry app data to a new phone.

**Deleting.** There is no account and we hold no data. Android's Clear storage for
Typewright, or uninstalling the app, removes everything the app stored. Files you save to a
folder you chose yourself are yours and are not removed by either.

## Crash reports

The app has no crash reporter and sends no crash report. If your device is set to share
usage and diagnostics, Android and Google Play may collect crash data about apps, including
this one. The app does not control that.

## Permissions

The app's own manifest declares no permissions. Libraries the app is built with can add
permissions to the final app when it is built; the owner must list any that appear in the
release build here before upload. Expected: `com.asoc.typewright.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`,
added by AndroidX Core. It is a signature-level permission, granted by Android only to apps
signed with the same key as Typewright, and it gives no access to your data.

## What may change

Typewright is being built to fetch a Google Fonts family so you can compare your font with
it, and to push your project to your own GitHub account. Neither exists in this version.
When a version adds either, it will only do so when you ask, the screen will say so each
time, and this page will be updated first to say what is sent and to whom. The same applies
to any camera or photo feature for scans of your lettering: when it ships, this page will
say what is requested and that images stay on your device unless you share them.

## Licence

The app is released under the Functional Source License (FSL-1.1-ALv2), a source-available
licence that is not an open source licence. Its engine code is Apache-2.0. Neither licence
affects what the app does with your data.

## Children

Typewright is not directed at children. A System of Cells collects no personal information
from anyone, including children.

## Changes

If this policy changes, the "Last updated" date above changes with it, and the revised
policy is published at this same URL.

## Contact

Typewright is made by **A System of Cells**. Questions about this policy or the app:
typewright@asystemofcells.com
