// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import kotlinx.coroutines.CompletableDeferred

/** A store on [inner] that can fail, or stand still, at a chosen write: the full card, the pulled cable, the slow provider. */
class FaultyStore(
    val inner: InMemoryProjectStore = InMemoryProjectStore("Fixture Project"),
    override val durability: Durability = Durability.PERSISTENT,
) : ProjectStore by inner {
    /** Asked before every write of a path; true fails that write. */
    var failsOn: (String) -> Boolean = { false }

    /** Whether a failing write has put the new bytes down before it throws, as a provider that loses its answer does. */
    var writesBeforeFailing = false

    /** While set, every write waits for it. */
    var gate: CompletableDeferred<Unit>? = null

    /** Every path written, in order. */
    val written = mutableListOf<String>()

    override suspend fun writeAtomic(
        path: String,
        bytes: ByteArray,
    ) {
        gate?.await()
        if (failsOn(path)) {
            if (writesBeforeFailing) inner.writeAtomic(path, bytes)
            throw IllegalStateException("no room left")
        }
        inner.writeAtomic(path, bytes)
        written += path
    }
}
