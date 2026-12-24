// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.qa

/**
 * iOS actual: always unavailable, because an iOS app cannot start the command line tool this module would look for. The app carries
 * Fontspector in its own library instead and hands it to [BuiltInFontspectorChecker], which its Check and Ship pages use.
 */
private class UnavailableOnIosLayerOneChecker : LayerOneChecker {
    override val name: String = "Fontspector (iOS)"

    override suspend fun availability(): LayerOneAvailability = LayerOneAvailability.Unavailable(REASON)

    override suspend fun check(input: LayerOneInput): LayerOneReport = unavailableReport(REASON)

    private companion object {
        const val REASON = "Unavailable: an iOS app cannot start Fontspector as a program of its own."
    }
}

actual fun platformLayerOneChecker(): LayerOneChecker = UnavailableOnIosLayerOneChecker()
