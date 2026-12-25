// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

import com.asoc.candlepunch.core.font.weights.Designspace
import com.asoc.candlepunch.core.font.weights.DesignspaceSource
import com.asoc.candlepunch.core.font.weights.isItalicStyleName
import com.asoc.candlepunch.core.font.weights.readDesignspace
import com.asoc.candlepunch.core.font.weights.writeDesignspace

/** What a build's temporary source folder holds: [files] by path in it, of which the compiler is pointed at [entry]. */
internal class BuildCopy(
    val entry: String,
    val files: Map<String, ByteArray>,
    /** The style name of each UFO folder where there are several, to say which weight a message is about. */
    val styleNames: Map<String, String> = emptyMap(),
)

/** One drawn weight as the project holds it: the files of its UFO by path inside it. */
internal class DrawnWeight(
    val styleName: String,
    val weight: Double,
    val files: Map<String, ByteArray>,
)

/** The drawings a font is built from: one UFO, or every weight a designspace names, lightest first. */
internal class FamilySources private constructor(
    /** The designspace, or null for a font of one weight. */
    val space: Designspace?,
    val weights: List<DrawnWeight>,
) {
    /** Which of [weights] the font shows when nothing is asked for. */
    val default: Int = if (space == null) 0 else weights.indexOfFirst { it.weight == space.defaultWeight }

    /** What the font file is called for a project whose source is at [path]: `Hyle Sans[wght].ttf` for one with a weight axis. */
    fun binaryName(path: String): String =
        if (space == null) projectBinaryName(path) else "${path.substringAfterLast('/').removeSuffix(".designspace")}[wght].ttf"

    /** The folder fontc reads, with [prepared] in place of each weight's files: plain folder names, whatever the project calls them. */
    fun buildCopy(prepared: List<Map<String, ByteArray>>): BuildCopy {
        if (space == null) return BuildCopy(BUILD_UFO_NAME, prepared.single().mapKeys { "$BUILD_UFO_NAME/${it.key}" })
        val folders = weights.indices.map { "weight-${it + 1}.ufo" }
        val files = LinkedHashMap<String, ByteArray>()
        for ((folder, ufo) in folders.zip(prepared)) for ((path, bytes) in ufo) files["$folder/$path"] = bytes
        val sources = folders.zip(weights) { folder, drawn -> DesignspaceSource(folder, drawn.styleName, drawn.weight) }
        val italic = weights.all { isItalicStyleName(it.styleName) }
        files[BUILD_DESIGNSPACE_NAME] = writeDesignspace(space.copy(sources = sources), italic).encodeToByteArray()
        return BuildCopy(BUILD_DESIGNSPACE_NAME, files, folders.zip(weights.map { it.styleName }).toMap())
    }

    companion object {
        fun one(files: Map<String, ByteArray>): FamilySources = FamilySources(null, listOf(DrawnWeight("", 0.0, files)))

        /** The weights that the designspace at [path] in [project] names. Throws [IllegalArgumentException], in words, when one is missing. */
        fun read(
            project: ProjectDirectory,
            path: String,
        ): FamilySources {
            val text =
                requireNotNull(
                    if (path in
                        project.listFiles()
                    ) {
                        project.readBytes(path)
                    } else {
                        null
                    },
                ) { "The project has no designspace at \"$path\", so there is nothing to build." }
            val space =
                requireNotNull(readDesignspace(text.decodeToString())) {
                    "The designspace at \"$path\" has no weight axis, or another axis beside it, and only weight can be built here."
                }
            val beside = path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
            val weights =
                space.sources.sortedBy { it.weight }.map { source ->
                    val files = readUfo(project, beside + source.filename)
                    require(files.isNotEmpty()) { "The designspace names ${source.filename}, which the project does not have." }
                    DrawnWeight(source.styleName, source.weight, files)
                }
            require(weights.size > 1) { "The designspace at \"$path\" names one drawing, and a weight axis needs two." }
            require(
                weights.any { it.weight == space.defaultWeight },
            ) { "None of the weights is drawn at the axis's default, ${space.defaultWeight}." }
            return FamilySources(space, weights)
        }
    }
}

/** What a designspace is called in a build's temporary folder. */
internal const val BUILD_DESIGNSPACE_NAME = "source.designspace"
