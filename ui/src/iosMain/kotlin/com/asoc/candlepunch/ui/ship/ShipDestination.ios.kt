// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.ship

import kotlinx.coroutines.CancellationException

/** An iPhone's or iPad's destination: a folder of the app's own that the Files app shows, once the app has connected it. */
actual fun platformShipDestination(): ShipDestination = IosShipDestination

/**
 * What the app connects to let Ship write: [folderFor] answers a target for the folder of a given name. Where nothing has set it,
 * Ship says so in words and writes nothing. Owner-verified only: nothing here has run on a device (CLAUDE.md law 4).
 */
object IosShipSupport {
    /** Where Ship writes the folder named [folderName] to, or why it cannot. Set by the app before the first screen. */
    var folderFor: (suspend (folderName: String) -> ShipChoice)? = null
}

private object IosShipDestination : ShipDestination {
    override val exit: ShipExit get() = if (IosShipSupport.folderFor == null) ShipExit.NOWHERE else ShipExit.DOCUMENT_TREE

    override suspend fun choose(
        folderName: String,
        previous: String?,
    ): ShipChoice {
        val folderFor =
            IosShipSupport.folderFor ?: return ShipChoice.Failed("This build has nowhere to write the folder.")
        return try {
            folderFor(folderName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ShipChoice.Failed("The folder could not be made: ${e.message ?: "unknown error"}.")
        }
    }
}
