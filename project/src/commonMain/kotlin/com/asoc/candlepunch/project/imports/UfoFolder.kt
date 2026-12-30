// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project.imports

/**
 * A UFO folder as a platform read it, ready for [reviewUfoFolder]: its text files by path relative
 * to the folder ([files]), the paths of the entries that are not read ([otherEntries]: `images/`,
 * `data/`), and what lies beside it: the folder it sits in ([parentPath], where adoption would write
 * `candlepunch.json`; null for one unpacked from a zip, which lies in none), the other `.ufo` folders there, and the texts of any licence files such as
 * `OFL.txt`.
 */
data class UfoFolder(
    val name: String,
    val parentPath: String?,
    val files: Map<String, String>,
    val otherEntries: List<String>,
    val otherUfos: List<String>,
    val licenceFiles: List<String>,
    /** Every file of a UFO that lies in no folder, as it was in the zip: a project made from it takes them all along. Null for one on a disk. */
    val whole: Map<String, ByteArray>? = null,
    /** Whether [parentPath] is a Candlepunch project already. */
    val besideProject: Boolean = false,
    /** Reads every file of a UFO on a disk as it is, when a copy of it is asked for. */
    val readWhole: (() -> Map<String, ByteArray>)? = null,
) {
    /** [reviewUfoFolder] over what was read; [own] as there. */
    fun review(own: Boolean = false): ImportReview =
        reviewUfoFolder(
            name,
            files,
            otherEntries,
            parentPath?.let { UfoSiblings(it, otherUfos, besideProject) },
            licenceFiles,
            whole = whole,
            own = own,
            readWhole = readWhole,
        )
}

/** The outcome of reading a UFO folder off a disk. */
sealed interface UfoFolderRead {
    data class Read(
        val folder: UfoFolder,
    ) : UfoFolderRead

    /** The folder could not be read as a UFO; [message] says why in plain words. */
    data class Failed(
        val message: String,
    ) : UfoFolderRead
}
