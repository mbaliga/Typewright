// SPDX-License-Identifier: Apache-2.0

package com.asoc.typewright.project.storage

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
        assertEquals(Path.of("/srv/config/typewright"), resolved)
    }

    @Test
    fun fallsBackToDotConfigWhenUnset() {
        val resolved = resolveXdgConfigDir(getenv = { null }, home = "/home/owner")
        assertEquals(Path.of("/home/owner/.config/typewright"), resolved)
    }

    @Test
    fun fallsBackToDotConfigWhenBlank() {
        val resolved = resolveXdgConfigDir(getenv = { name -> if (name == "XDG_CONFIG_HOME") "   " else null }, home = "/home/owner")
        assertEquals(Path.of("/home/owner/.config/typewright"), resolved)
    }

    @Test
    fun realEnvironmentResolvesUnderTypewright() {
        assertEquals("typewright", xdgConfigDir().fileName.toString())
    }

    @Test
    fun windowsAndMacKeepSettingsWhereTheirAppsDo() {
        val appData = { name: String -> if (name == "APPDATA") "/users/ana/AppData/Roaming" else null }
        assertEquals(Path.of("/users/ana/AppData/Roaming/Typewright"), resolveDesktopConfigDir("Windows 11", appData, "/users/ana"))
        assertEquals(Path.of("/users/ana/AppData/Roaming/Typewright"), resolveDesktopConfigDir("Windows 11", { null }, "/users/ana"))
        assertEquals(
            Path.of("/Users/ana/Library/Application Support/Typewright"),
            resolveDesktopConfigDir("Mac OS X", { null }, "/Users/ana"),
        )
        assertEquals(Path.of("/home/ana/.config/typewright"), resolveDesktopConfigDir("Linux", { null }, "/home/ana"))
    }
}
