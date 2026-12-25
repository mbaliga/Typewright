// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** The text native/fontc-jni answers with, read back; the Rust side's own test pins the same lines. */
class FontcReportTest {
    @Test
    fun warningsAndTheOutcomeAreReadInOrderWithTheirLineBreaks() {
        val report = FontcReport.parse("warn one\\ntwo\nwarn three\nerror glyph A\\nC:\\\\fonts\\r")
        assertEquals(listOf("one\ntwo", "three"), report.warnings)
        assertEquals(FontcReport.Outcome.Failed("glyph A\nC:\\fonts\r"), report.outcome)
        assertEquals(FontcReport(FontcReport.Outcome.Written, emptyList()), FontcReport.parse("ok 12"))
        assertEquals(FontcReport.Outcome.Panicked("boom"), FontcReport.parse("panic boom").outcome)
    }

    @Test
    fun anAnswerNobodyUnderstandsIsNeverTakenForAFont() {
        for (wire in listOf(null, "", "okay 12", "warn only this")) {
            assertIs<FontcReport.Outcome.Panicked>(FontcReport.parse(wire).outcome, "$wire")
        }
    }

    @Test
    fun theTemporaryFoldersNameNeverReachesThePerson() {
        val contents = "<plist version=\"1.0\"><dict><key>A</key><string>A_.glif</string></dict></plist>"
        val files = BuildCopy(BUILD_UFO_NAME, mapOf("source.ufo/glyphs/contents.plist" to contents.encodeToByteArray()))
        val path = "/data/user/0/app/cache/candlepunch-build-1/source/source.ufo"
        assertEquals("cannot read glyph \"A\": it ends early", inProjectWords("cannot read '$path/glyphs/A_.glif': it ends early", files))
        assertEquals("features.fea:3:4 no such glyph", inProjectWords("$path/features.fea:3:4\n  no such glyph", files))
        assertEquals("cannot open the UFO", inProjectWords("cannot open $path", files))

        val windows = "C:\\\\Users\\\\ANA~1\\\\Temp\\\\candlepunch-build-1\\\\source\\\\source.ufo"
        assertEquals("cannot read glyph \"A\": bad", inProjectWords("cannot read \"$windows\\\\glyphs\\\\A_.glif\": bad", files))
        assertEquals("cannot open the UFO", inProjectWords("cannot open ${windows.replace("\\\\", "\\")}", files))
    }

    @Test
    fun aMessageAboutOneOfSeveralWeightsSaysWhich() {
        val contents = "<plist version=\"1.0\"><dict><key>A</key><string>A_.glif</string></dict></plist>".encodeToByteArray()
        val copy =
            BuildCopy(
                BUILD_DESIGNSPACE_NAME,
                mapOf("weight-1.ufo/glyphs/contents.plist" to contents, "weight-2.ufo/glyphs/contents.plist" to contents),
                mapOf("weight-1.ufo" to "Regular", "weight-2.ufo" to "Bold"),
            )
        assertEquals("bad glyph \"A\" of Bold", inProjectWords("bad /tmp/candlepunch-build-1/source/weight-2.ufo/glyphs/A_.glif", copy))
        assertEquals("cannot open the UFO of Regular", inProjectWords("cannot open /tmp/x/source/weight-1.ufo", copy))
    }
}
