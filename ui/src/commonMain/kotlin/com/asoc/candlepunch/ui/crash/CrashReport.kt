// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.crash

/**
 * The text of a crash report: what stopped, where, and on which build. It names the app version, the platform and the thread, the kind of
 * each error and the places in the app's own code it came through, and nothing from the person's project (no glyph, no path, no font name).
 * An error's own words can name a letter or a file ("glyph 'n' mixes curve formats"), so they are left out, and the report says so. It is
 * kept on the device and shown on the next launch for the person to copy or share; nothing is sent anywhere (law 3).
 */
fun buildCrashReport(
    error: Throwable,
    threadName: String,
    appVersion: String,
    platform: String,
    whenText: String,
): String =
    buildString {
        appendLine("Candlepunch stopped unexpectedly.")
        appendLine("Version: $appVersion")
        appendLine("Platform: $platform")
        appendLine("Thread: $threadName")
        appendLine("When: $whenText")
        appendLine()
        appendLine("Left out: the error's own words, because they can name a letter or a file.")
        append(placesOnly(error))
    }

/** The stack trace of [error] and its causes without a word of their messages: the kind of each error, then its `at` lines. */
private fun placesOnly(error: Throwable): String {
    val kinds = generateSequence(error) { it.cause }.take(MOST_CAUSES).flatMap { listOf(it) + it.suppressedExceptions }
    val names = kinds.map { it::class.simpleName ?: "Throwable" }.toSet()
    return error
        .stackTraceToString()
        .lines()
        .mapIndexedNotNull { i, line ->
            val start = ERROR_LINE.find(line)
            when {
                PLACE_LINE.containsMatchIn(line) -> {
                    line
                }

                start == null || (i > 0 && start.groupValues[1].isBlank()) -> {
                    null
                }

                else -> {
                    start.groupValues[1] +
                        (start.groupValues[2].takeIf { it.substringAfterLast('.').substringAfterLast('$') in names } ?: "an error")
                }
            }
        }.joinToString("\n")
}

private const val MOST_CAUSES = 20

/** `\tat com.asoc.candlepunch.…(File.kt:12)` and `\t... 14 more`: where, and nothing that was said. */
private val PLACE_LINE = Regex("""^\s+(at [\w.$<>/@-]+ ?\(|\.\.\. \d+ more$)""")

/** The start of an error in a trace: `java.lang.IllegalStateException`, `Caused by: …`, `Suppressed: …`. */
private val ERROR_LINE = Regex("""^(\s*(?:Caused by: |Suppressed: )?)([A-Za-z_][\w.$]*)""")
