# Candlepunch on a Mac and on Windows

The desktop app is one program; `desktop-mac-windows.yml` makes a `.dmg` for Apple silicon Macs and a `.msi` for 64-bit
Windows, installs each on a clean GitHub machine and starts it. Both carry fontc, so a font is built with no Python
installed; a Python with fontmake is used first where there is one, as on Linux.

**Unsigned.** macOS says it cannot check the app: open System Settings, Privacy & Security, and choose Open Anyway.
Windows SmartScreen shows "Windows protected your PC": More info, then Run anyway. Signing needs an Apple Developer
account and a Windows code-signing certificate, which are the owner's to get.

| | Mac | Windows |
|---|---|---|
| File | `Candlepunch-mac-arm64-UNSIGNED.dmg` | `Candlepunch-windows-x64-UNSIGNED.msi`, for the current user, no administrator needed |
| Settings, recent projects | `~/Library/Application Support/Candlepunch` | `%APPDATA%\Candlepunch` |
| Needs | macOS 12 or later, Apple silicon | Windows 10 or later, 64-bit |

Not there: an Intel Mac build, updates from inside the app, and Google Fonts' own checks without a Python that has them.
Nobody has used either on a real computer yet. Worth a look first: opening a font, "Open project…", Ship's folder
chooser, dropping a picture on Capture, Quit straight after an edit, and a project folder with an accent in its name.
