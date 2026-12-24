// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project.storage

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class XdgConfigDirTest {
    @Test
    fun usesXdgConfigHomeWhenSet() {
        val resolved =
            resolveXdgConfigDir(getenv = { name ->
                if (name ==
                    "XDG_CONFIG_HOME"
                ) {
                    "/srv/config"
                } else {
                    null
                }
            }, home = "/home/owner")
        assertEquals(Path.of("/srv/config/candlepunch"), resolved)
    }

    @Test
    fun fallsBackToDotConfigWhenUnset() {
        val resolved = resolveXdgConfigDir(getenv = { null }, home = "/home/owner")
        assertEquals(Path.of("/home/owner/.config/candlepunch"), resolved)
    }

    @Test
    fun fallsBackToDotConfigWhenBlank() {
        val resolved = resolveXdgConfigDir(getenv = { name -> if (name == "XDG_CONFIG_HOME") "   " else null }, home = "/home/owner")
        assertEquals(Path.of("/home/owner/.config/candlepunch"), resolved)
    }

    @Test
    fun realEnvironmentResolvesUnderCandlepunch() {
        assertEquals("candlepunch", xdgConfigDir().fileName.toString())
    }

    @Test
    fun windowsAndMacKeepSettingsWhereTheirAppsDo() {
        val appData = { name: String -> if (name == "APPDATA") "/users/ana/AppData/Roaming" else null }
        assertEquals(Path.of("/users/ana/AppData/Roaming/Candlepunch"), resolveDesktopConfigDir("Windows 11", appData, "/users/ana"))
        assertEquals(Path.of("/users/ana/AppData/Roaming/Candlepunch"), resolveDesktopConfigDir("Windows 11", { null }, "/users/ana"))
        assertEquals(
            Path.of("/Users/ana/Library/Application Support/Candlepunch"),
            resolveDesktopConfigDir("Mac OS X", { null }, "/Users/ana"),
        )
        assertEquals(Path.of("/home/ana/.config/candlepunch"), resolveDesktopConfigDir("Linux", { null }, "/home/ana"))
    }
}
