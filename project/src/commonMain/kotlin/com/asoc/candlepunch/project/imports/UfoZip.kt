// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project.imports

import com.asoc.candlepunch.project.ProjectZip

/**
 * Reads a UFO out of [bytes], a `.zip` of its folder (or a `.ufoz`, which is one), for the platforms whose pickers hand an app files and not
 * folders. The first `.ufo` folder in it is read, or the archive itself where the UFO's files lie at its top; licence files beside it are
 * read too. [name] is the archive's own file name. Never throws: what is not a zip, or holds no UFO, is [UfoFolderRead.Failed].
 */
suspend fun readUfoZip(
    name: String,
    bytes: ByteArray,
    inflate: suspend (ByteArray) -> ByteArray,
): UfoFolderRead {
    val files =
        try {
            ProjectZip.read(bytes, inflate)
        } catch (e: IllegalArgumentException) {
            return UfoFolderRead.Failed("“$name” isn't a .zip that can be read. Choose a .zip of the font's .ufo folder.")
        }
    val metas = files.keys.filter { it.substringAfterLast('/') == "metainfo.plist" }.sortedBy { it.count { c -> c == '/' } }
    val meta = metas.firstOrNull() ?: return UfoFolderRead.Failed("There is no UFO in “$name”: nothing in it is a .ufo folder.")
    val root = meta.substringBeforeLast("metainfo.plist")
    val folder = root.trimEnd('/').substringAfterLast('/').ifEmpty { name.substringBeforeLast('.') + ".ufo" }
    val beside = root.trimEnd('/').substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
    val texts = LinkedHashMap<String, String>()
    val others = ArrayList<String>()
    for ((path, data) in files) {
        if (!path.startsWith(root)) continue
        val relative = path.removePrefix(root)
        val text =
            relative.substringAfterLast('.', "").lowercase() in UFO_TEXTS && !relative.startsWith("images/") &&
                !relative.startsWith("data/")
        if (text) texts[relative] = data.decodeToString() else others += relative
    }
    val licences =
        files.entries
            .filter { (path, data) ->
                path.startsWith(beside) && path.removePrefix(beside).lowercase() in LICENCE_NAMES && data.size <= MOST_LICENCE_BYTES
            }.map { it.value.decodeToString() }
    return UfoFolderRead.Read(
        UfoFolder(
            name = folder,
            parentPath = null,
            files = texts,
            otherEntries = others,
            otherUfos = metas.drop(1).map { it.removeSuffix("/metainfo.plist").substringAfterLast('/') },
            licenceFiles = licences,
            whole = files.filterKeys { it.startsWith(root) && it.length > root.length }.mapKeys { it.key.removePrefix(root) },
        ),
    )
}

private val UFO_TEXTS = setOf("plist", "glif", "fea", "txt", "md", "json")
private val LICENCE_NAMES = setOf("ofl.txt", "ofl", "license", "license.txt", "licence", "licence.txt", "license.md", "copying")
private const val MOST_LICENCE_BYTES = 200_000
