// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.weights

import com.asoc.candlepunch.core.font.ufo.escapeXmlAttribute
import com.asoc.candlepunch.core.font.ufo.formatReal
import nl.adaptivity.xmlutil.EventType
import nl.adaptivity.xmlutil.xmlStreaming

/** One drawn weight of a family: its UFO's folder name beside the designspace file, its style name and its place on the weight axis. */
data class DesignspaceSource(
    val filename: String,
    val styleName: String,
    val weight: Double,
)

/**
 * A `.designspace` file with one axis, weight: which UFOs are drawn, at which weights, and which one the font shows when nothing is asked for
 * ([defaultWeight]). It is the file fontc, fontmake and every font editor read to blend between drawings.
 */
data class Designspace(
    val familyName: String,
    val sources: List<DesignspaceSource>,
    val defaultWeight: Double,
)

/**
 * [space] as a `.designspace` document. Between the lightest and the heaviest drawing it lists every weight Google Fonts names, as the
 * instances the font offers in a style menu.
 */
fun writeDesignspace(
    space: Designspace,
    italic: Boolean = false,
): String {
    val sources = space.sources.sortedBy { it.weight }
    val lightest = sources.first().weight
    val heaviest = sources.last().weight
    require(
        sources.any { it.weight == space.defaultWeight },
    ) { "the default weight ${space.defaultWeight} is not one of the drawn weights" }
    val family = escapeXmlAttribute(space.familyName)

    fun StringBuilder.location(weight: Double) {
        append("      <location>\n")
        append("        <dimension name=\"Weight\" xvalue=\"").append(number(weight)).append("\"/>\n")
        append("      </location>\n")
    }
    return buildString {
        append("<?xml version='1.0' encoding='UTF-8'?>\n")
        append("<designspace format=\"4.1\">\n")
        append("  <axes>\n")
        append("    <axis tag=\"wght\" name=\"Weight\" minimum=\"")
            .append(number(lightest))
            .append("\" maximum=\"")
            .append(number(heaviest))
            .append("\" default=\"")
            .append(number(space.defaultWeight))
            .append("\"/>\n")
        append("  </axes>\n")
        append("  <sources>\n")
        for (source in sources) {
            append("    <source filename=\"")
                .append(escapeXmlAttribute(source.filename))
                .append("\" name=\"")
                .append(escapeXmlAttribute(source.filename.removeSuffix(".ufo")))
                .append("\" familyname=\"")
                .append(family)
                .append("\" stylename=\"")
                .append(escapeXmlAttribute(source.styleName))
                .append("\">\n")
            if (source.weight == space.defaultWeight) {
                append("      <lib copy=\"1\"/>\n")
                append("      <groups copy=\"1\"/>\n")
                append("      <features copy=\"1\"/>\n")
                append("      <info copy=\"1\"/>\n")
            }
            location(source.weight)
            append("    </source>\n")
        }
        append("  </sources>\n")
        append("  <instances>\n")
        for ((weight, _) in NAMED_WEIGHTS) {
            if (weight < lightest || weight > heaviest) continue
            append("    <instance familyname=\"")
                .append(family)
                .append("\" stylename=\"")
                .append(styleNameOf(weight, italic))
                .append("\" postscriptfontname=\"")
                .append(postScriptName(space.familyName, styleNameOf(weight, italic)))
                .append("\">\n")
            location(weight.toDouble())
            append("    </instance>\n")
        }
        append("  </instances>\n")
        append("</designspace>\n")
    }
}

/** `HyleSans-BoldItalic`: the name a printer or a PDF knows a style by, in the few characters such a name may have. */
private fun postScriptName(
    family: String,
    style: String,
): String = listOf(family, style).joinToString("-") { part -> part.filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' } }

/**
 * The UFOs a `.designspace` document blends along its weight axis, or null when it has another axis with more than one value drawn (width,
 * say), or no weight axis: Candlepunch keeps one axis, weight. Sources that are a layer inside another UFO are left out. Throws
 * [IllegalArgumentException] for a document that is not a designspace.
 */
fun readDesignspace(xml: String): Designspace? {
    val reader = xmlStreaming.newGenericReader(xml, expandEntities = true)
    var axisName: String? = null
    var axisDefault = 0.0
    var otherAxes = false
    var family = ""
    val sources = ArrayList<DesignspaceSource>()
    val map = ArrayList<Pair<Double, Double>>()
    val path = ArrayList<String>()
    var open: Triple<String, String, Boolean>? = null
    var place: Double? = null

    fun attribute(name: String): String? = reader.getAttributeValue(null, name)

    fun number(name: String): Double? = attribute(name)?.trim()?.toDoubleOrNull()
    while (reader.hasNext()) {
        when (reader.next()) {
            EventType.START_ELEMENT -> {
                val element = reader.localName
                require(path.isNotEmpty() || element == "designspace") { "expected a <designspace>, found <$element>" }
                when {
                    element == "axis" -> {
                        val moves = attribute("values")?.trim()?.contains(' ') ?: (number("minimum") != number("maximum"))
                        if (attribute("tag") == "wght") {
                            axisName = attribute("name")
                            axisDefault = number("default") ?: 0.0
                        } else if (moves) {
                            otherAxes = true
                        }
                    }

                    element == "map" && path.lastOrNull() == "axis" && axisName != null -> {
                        val input = number("input")
                        val output = number("output")
                        if (input != null && output != null) map += input to output
                    }

                    element == "source" -> {
                        open = Triple(attribute("filename").orEmpty(), attribute("stylename").orEmpty(), attribute("layer") != null)
                        if (family.isEmpty()) family = attribute("familyname").orEmpty()
                        place = null
                    }

                    element == "dimension" && open != null && attribute("name") == axisName -> {
                        place = number("xvalue")
                    }
                }
                path += element
            }

            EventType.END_ELEMENT -> {
                if (path.removeAt(path.lastIndex) == "source") {
                    open?.let { (file, style, layer) ->
                        if (!layer && file.isNotEmpty()) sources += DesignspaceSource(file, style, place ?: Double.NaN)
                    }
                    open = null
                }
            }

            else -> {}
        }
    }
    if (axisName == null || otherAxes || sources.isEmpty()) return null
    val placed = sources.map { it.copy(weight = userWeight(if (it.weight.isNaN()) axisDefault else it.weight, map)) }
    return Designspace(family, placed, axisDefault)
}

/** The weight a person asks for that a drawing at [drawn] stands for, through the axis's own map from one to the other. */
private fun userWeight(
    drawn: Double,
    map: List<Pair<Double, Double>>,
): Double {
    if (map.isEmpty()) return drawn
    val sorted = map.sortedBy { it.second }
    val after = sorted.indexOfFirst { it.second >= drawn }
    if (after < 0) return sorted.last().first
    if (after == 0) return sorted.first().first
    val (x0, y0) = sorted[after - 1]
    val (x1, y1) = sorted[after]
    return if (y1 == y0) x1 else x0 + (x1 - x0) * (drawn - y0) / (y1 - y0)
}

/** [value] as designspace files write it: `400`, not `400.0`. */
private fun number(value: Double): String = formatReal(value).removeSuffix(".0")
