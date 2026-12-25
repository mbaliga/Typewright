// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project.storage

import com.asoc.candlepunch.project.AppConfigStore
import com.asoc.candlepunch.project.FormerName
import kotlinx.browser.localStorage

/**
 * The web's [AppConfigStore]: `recent-projects.json` lives at `localStorage["candlepunch.recent-
 * projects"]` (docs/PROJECT_MODEL.md §5.4), plain UTF-8 text (not base64 -- it already is JSON, so
 * it stays readable in devtools). [configKey] drops a trailing `.json`, matching that exact key
 * for the one config file the app writes today; any other [name] gets the same `candlepunch.`
 * prefix. `kotlinx-browser` gives a typed `Storage` for `localStorage` itself, so this needs no
 * hand-bound interop.
 */
class LocalStorageAppConfigStore : AppConfigStore {
    /** What was kept while the app was called Typewright is read where nothing has been written since. */
    override suspend fun read(name: String): ByteArray? =
        (localStorage.getItem(configKey(name)) ?: localStorage.getItem(configKey(name, FormerName.SLUG)))?.encodeToByteArray()

    override suspend fun writeAtomic(
        name: String,
        bytes: ByteArray,
    ) {
        // A plain localStorage.setItem is already atomic from a reader's point of view: no
        // reader ever observes a partial value.
        localStorage.setItem(configKey(name), bytes.decodeToString())
    }

    private fun configKey(
        name: String,
        app: String = "candlepunch",
    ): String = "$app.${name.removeSuffix(".json")}"
}
