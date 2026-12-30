// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Which of the desktop's two compilers a build gets: fontmake where Python has it, the app's own fontc where it does not. */
class DesktopCompileBackendTest {
    private class Stand(
        private val compiler: String,
        private val problem: String? = null,
    ) : CompileBackend {
        override val name = compiler
        override val location = CompileLocation.OnThisComputer(compiler)

        override suspend fun availability(): BackendAvailability =
            problem?.let { BackendAvailability.Unavailable(it) } ?: BackendAvailability.Available

        override suspend fun compile(
            request: CompileRequest,
            onLog: (CompileLogLine) -> Unit,
        ): CompileResult = CompileResult.Success(emptyList(), emptyList(), compiler)
    }

    private val request = CompileRequest(fixtureProject(), CompileSource.Ufo("Fixture-Regular.ufo"))

    private fun madeBy(backend: CompileBackend): String? =
        runBlocking {
            val made = assertIs<CompileResult.Success>(backend.compile(request)).compiler
            assertEquals(made, backend.compilerName(), "the name given beforehand is the compiler that runs")
            made
        }

    @Test
    fun fontmakeIsTheDefaultWhereverItIsInstalled() {
        assertEquals("fontmake", madeBy(DesktopCompileBackend(Stand("fontmake"), Stand("fontc"), choice = null)))
    }

    @Test
    fun aComputerWithoutPythonUsesFontc() {
        val backend = DesktopCompileBackend(Stand("fontmake", "no Python"), Stand("fontc"), choice = null)
        assertEquals("fontc", madeBy(backend))
        assertEquals(BackendAvailability.Available, runBlocking { backend.availability() })
    }

    @Test
    fun aFontOfSeveralWeightsGoesToFontcEvenWhereFontmakeIsInstalled() {
        val several =
            CompileRequest(
                fixtureProject(),
                CompileSource.Designspace("Fixture.designspace"),
                CompileOptions(formats = setOf(OutputFormat.VARIABLE_TTF)),
            )
        val backend = DesktopCompileBackend(Stand("fontmake"), Stand("fontc"), choice = null)
        runBlocking {
            assertEquals("fontc", assertIs<CompileResult.Success>(backend.compile(several)).compiler)
            assertEquals("fontc", backend.compilerName(OutputFormat.VARIABLE_TTF), "and the page says so beforehand")
        }
        assertEquals("fontmake", madeBy(backend), "one weight is still fontmake's")
    }

    @Test
    fun aStatedChoiceIsKept() {
        assertEquals("fontc", madeBy(DesktopCompileBackend(Stand("fontmake"), Stand("fontc"), choice = "fontc")))
        val fontmakeOnly = DesktopCompileBackend(Stand("fontmake", "no Python"), Stand("fontc"), choice = "fontmake")
        assertEquals(BackendAvailability.Unavailable("no Python"), runBlocking { fontmakeOnly.availability() })
    }

    @Test
    fun withNeitherTheAnswerSaysWhatToInstall() {
        val backend = DesktopCompileBackend(Stand("fontmake", "Install Python 3"), Stand("fontc", "not in this build"), choice = null)
        assertEquals(BackendAvailability.Unavailable("Install Python 3"), runBlocking { backend.availability() })
    }
}
