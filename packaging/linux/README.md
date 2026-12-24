# packaging/linux

Installs the Linux app-image that `./gradlew :app-desktop:createDistributable` produces. It is the
universal fallback route: a directory copy with a launcher link and a `.desktop` entry, no network
and no package manager.

An app-image is a directory (a launcher plus a bundled runtime), not an `.AppImage` file; that one is made by
`tools/release/build_appimage.sh` (`docs/release/LINUX_PACKAGING.md`).

```
packaging/linux/install.sh [--prefix DIR] [APP_IMAGE_DIR]
packaging/linux/install.sh --uninstall [--prefix DIR]
```

The default prefix is `~/.local`. CI (`desktop-linux.yml`) installs a real app-image into a scratch prefix, checks the
launcher link, the `.desktop` entry and the icon, and uninstalls it. It has not been run on a real desktop. The icon
comes from `icons/` beside the script, so keep the two together; CI's `candlepunch-linux-installer.tar.gz` does.
