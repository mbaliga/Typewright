// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * What the platform's backend answers in a browser, where it is a stub: nothing was compiled, it says so and why, it
 * produces no font and it reports itself unavailable. On a computer and on a phone the backend is a real compiler,
 * which suspends on real work and so cannot be driven from common code; its answers are tested in `desktopTest`
 * (`SystemPythonFontmakeBackendTest`) and, on both, in `FontcBackendTest`. The stub's exact message is pinned in
 * `HostedEndpointStubTest`.
 */
class CompileBackendStubTest {
    private val emptyProject =
        object : ProjectDirectory {
            override val displayName = "Empty"

            override fun listFiles() = emptyList<String>()

            override fun readBytes(path: String) = error("no files in $path")
        }

    @Test
    fun stubSaysNotImplementedAndProducesNothing() {
        val backend = platformCompileBackend()
        assertTrue(backend.name.isNotBlank())
        assertTrue(backend.location.description.isNotBlank())
        // A computer and a phone compile for real; that is not a stub, and each has its own tests.
        if (backend.location !is CompileLocation.HostedEndpoint) return

        val request = CompileRequest(emptyProject, CompileSource.Ufo("Font-Regular.ufo"))
        val result = runSuspend { backend.compile(request) }

        assertIs<CompileResult.NotImplemented>(result)
        assertTrue(result.log.isNotEmpty())
        assertIs<BackendAvailability.Unavailable>(runSuspend { backend.availability() })
    }
}
