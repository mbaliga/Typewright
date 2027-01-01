// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.qa

/**
 * Reads what native/gf-check writes: Fontspector's Google Fonts profile, one line for each finding,
 * `status \t id \t code \t title \t message`, with a backslash, a tab and a line break escaped. A check with several findings
 * comes as several lines with one id, and becomes one [CheckOutcome] here, as it is one check on the page: its status is the
 * worst of them, and its message holds the findings of that status first.
 */
internal object GfCheckReport {
    /** [lines] as outcomes, in the order the checks ran, then one for each id in [brokeDown]: a check that failed to finish is not a pass. */
    fun parse(
        lines: String,
        brokeDown: List<String> = emptyList(),
    ): List<CheckOutcome> {
        val findings = LinkedHashMap<String, MutableList<Finding>>()
        for (line in lines.lineSequence()) {
            val finding = Finding.of(line) ?: continue
            findings.getOrPut(finding.id) { mutableListOf() } += finding
        }
        return findings.map { (id, found) -> outcome(id, found) } +
            brokeDown.filter { it.isNotBlank() }.map { id ->
                CheckOutcome(id, CheckStatus.SKIP, "This check broke down before it finished, so it says nothing about the font.", "ERROR")
            }
    }

    private fun outcome(
        id: String,
        found: List<Finding>,
    ): CheckOutcome {
        val worst = found.maxOf { it.rank }
        val status = STATUS_BY_RANK[worst]
        val word = found.first { it.rank == worst }.word
        val title = found.first().title.ifBlank { null }
        // The same sentence for many code points (one for each letter) is said once, with how often.
        val said =
            found
                .sortedByDescending { it.rank }
                .filter { it.rank > PASS_RANK || worst == PASS_RANK }
                .map { it.message.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        val shown = said.take(MESSAGES_SHOWN).joinToString("\n\n")
        val more = said.size - MESSAGES_SHOWN
        val message = if (more > 0) "$shown\n\nAnd $more more like these." else shown
        return CheckOutcome(id, status, message.ifEmpty { title ?: "(no message)" }, word.takeIf { it != status.name }, title)
    }

    private class Finding(
        val word: String,
        val id: String,
        val title: String,
        val message: String,
    ) {
        /** Fontspector's words, least to worst. A word it does not have today is treated as a warning, never as a pass. */
        val rank: Int =
            when (word) {
                "SKIP" -> 0
                "PASS" -> PASS_RANK
                "INFO" -> 2
                "FAIL", "ERROR", "FATAL" -> 4
                else -> 3
            }

        companion object {
            fun of(line: String): Finding? {
                val fields = line.split('\t')
                if (fields.size != FIELDS) return null
                return Finding(fields[0], unescape(fields[1]), unescape(fields[3]), unescape(fields[4]))
            }
        }
    }

    private fun unescape(text: String): String {
        if ('\\' !in text) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i++]
            if (c != '\\' || i == text.length) {
                out.append(c)
                continue
            }
            when (val code = text[i++]) {
                't' -> out.append('\t')
                'n' -> out.append('\n')
                'r' -> out.append('\r')
                else -> out.append(code)
            }
        }
        return out.toString()
    }

    private val STATUS_BY_RANK = listOf(CheckStatus.SKIP, CheckStatus.PASS, CheckStatus.INFO, CheckStatus.WARN, CheckStatus.FAIL)
    private const val PASS_RANK = 1
    private const val FIELDS = 5
    private const val MESSAGES_SHOWN = 12
}

/** Which Fontspector the app links (native/gf-check's `VERSION`), for the line that says what ran. */
const val BUILT_IN_FONTSPECTOR_VERSION: String = "1.10.4"

/** The tool of a checker that runs the app's own Fontspector, [where] in words. */
internal fun builtInFontspector(where: String): LayerOneRuntime = LayerOneRuntime("Fontspector", BUILT_IN_FONTSPECTOR_VERSION, where)
