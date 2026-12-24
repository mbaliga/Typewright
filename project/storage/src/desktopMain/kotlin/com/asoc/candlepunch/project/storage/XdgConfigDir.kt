// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project.storage

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/**
 * Where the desktop app keeps recent projects, settings and themes: `%APPDATA%\Candlepunch` on Windows,
 * `~/Library/Application Support/Candlepunch` on a Mac, and [xdgConfigDir] everywhere else.
 */
fun desktopConfigDir(): Path =
    takeOverFormerDir(
        resolveDesktopConfigDir(System.getProperty("os.name").orEmpty(), getenv = System::getenv, home = System.getProperty("user.home")),
    )

/**
 * [dir], after the folder the app kept beside it while it was called Typewright has been renamed to it: only where [dir] does not
 * exist yet. Where the renaming is refused the former folder goes on being used, so nothing is lost either way.
 */
internal fun takeOverFormerDir(dir: Path): Path {
    val inWords = dir.fileName.toString() == "Candlepunch"
    val former = dir.resolveSibling(if (inWords) "Typewright" else "typewright")
    if (Files.exists(dir) || !Files.isDirectory(former)) return dir
    return try {
        Files.move(former, dir)
    } catch (_: IOException) {
        former
    }
}

/** The pure rule behind [desktopConfigDir]; [osName] is Java's `os.name`. */
internal fun resolveDesktopConfigDir(
    osName: String,
    getenv: (String) -> String?,
    home: String,
): Path =
    when {
        osName.startsWith("Windows") -> {
            val roaming = getenv("APPDATA")?.takeIf { it.isNotBlank() }
            (if (roaming != null) Path.of(roaming) else Path.of(home, "AppData", "Roaming")).resolve("Candlepunch")
        }

        osName.startsWith("Mac") -> {
            Path.of(home, "Library", "Application Support", "Candlepunch")
        }

        else -> {
            resolveXdgConfigDir(getenv, home)
        }
    }

/**
 * `$XDG_CONFIG_HOME/candlepunch/`, or `~/.config/candlepunch/` when `XDG_CONFIG_HOME` is unset or
 * blank (docs/PROJECT_MODEL.md §5's app-config row). [xdgConfigDir] reads the real environment;
 * [resolveXdgConfigDir] takes the lookup as a parameter so the rule itself is testable without an
 * environment to mutate.
 */
fun xdgConfigDir(): Path = resolveXdgConfigDir(getenv = System::getenv, home = System.getProperty("user.home"))

/** The pure rule behind [xdgConfigDir]: [getenv] stands in for `System.getenv`, [home] for the user's home directory. */
internal fun resolveXdgConfigDir(
    getenv: (String) -> String?,
    home: String,
): Path {
    val xdgConfigHome = getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
    val base = if (xdgConfigHome != null) Path.of(xdgConfigHome) else Path.of(home).resolve(".config")
    return base.resolve("candlepunch")
}
