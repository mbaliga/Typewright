// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

/**
 * The app was called Typewright until 24 December 2026, and what it saved under that name must still open. These names are read and
 * never written: a project's record becomes `candlepunch.json` the first time the project is saved.
 */
object FormerName {
    /** The former name as it stood in file names, keys and formats. */
    const val SLUG: String = "typewright"

    /** The project record's former file name. */
    const val PROJECT_RECORD: String = "$SLUG.json"

    /** What a file whose `format` is now [format] said before: `candlepunch-theme` was `typewright-theme`. */
    fun ofFormat(format: String): String = format.replaceFirst("candlepunch-", "$SLUG-")
}
