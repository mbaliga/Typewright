// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project.storage

import java.nio.file.Path

/**
 * Where the desktop app keeps recent projects, settings and themes: `%APPDATA%\Candlepunch` on Windows,
 * `~/Library/Application Support/Candlepunch` on a Mac, and [xdgConfigDir] everywhere else.
 */
fun desktopConfigDir(): Path =
    resolveDesktopConfigDir(System.getProperty("os.name").orEmpty(), getenv = System::getenv, home = System.getProperty("user.home"))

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
