// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.core.font.weights

import com.asoc.candlepunch.core.font.ufo.PlistValue
import com.asoc.candlepunch.core.font.ufo.UfoFontInfo

/** The weights a Google Fonts family may have, by the names it gives them, lightest first. */
val NAMED_WEIGHTS: Map<Int, String> =
    linkedMapOf(
        100 to "Thin",
        200 to "ExtraLight",
        300 to "Light",
        400 to "Regular",
        500 to "Medium",
        600 to "SemiBold",
        700 to "Bold",
        800 to "ExtraBold",
        900 to "Black",
    )

/**
 * The weight a style name stands for, by the names the OpenType specification and Google Fonts use, or null for a name that
 * is not one of them (the project then has to state a weight class). `Bold Italic` is 700: the italic part is not a weight.
 */
fun weightOfStyleName(style: String): Int? {
    val words = style.replace("Italic", "", ignoreCase = true).replace("Oblique", "", ignoreCase = true).trim()
    val key = words.lowercase().replace(" ", "")
    if (key.isEmpty() || key == "normal" || key == "roman") return 400
    return STYLE_WEIGHTS[key]
}

/** Whether a style name says the style is an italic. */
fun isItalicStyleName(style: String): Boolean = style.contains("italic", ignoreCase = true) || style.contains("oblique", ignoreCase = true)

/** The style name of the weight [weight], upright or [italic]: `Bold`, `Bold Italic`, and plain `Italic` for the regular one. */
fun styleNameOf(
    weight: Int,
    italic: Boolean = false,
): String {
    val name = NAMED_WEIGHTS[weight] ?: weight.toString()
    return when {
        !italic -> name
        weight == 400 -> "Italic"
        else -> "$name Italic"
    }
}

/** The weight class this font info states (`openTypeOS2WeightClass`), or null. */
val UfoFontInfo.weightClass: Int?
    get() = (other.lastOrNull { it.first == WEIGHT_CLASS_KEY }?.second as? PlistValue.PInteger)?.value?.toInt()

/** This font info stating the weight class [weight]. */
fun UfoFontInfo.withWeightClass(weight: Int): UfoFontInfo =
    copy(
        other =
            (
                other.filterNot {
                    it.first == WEIGHT_CLASS_KEY
                } + (WEIGHT_CLASS_KEY to PlistValue.PInteger(weight.toLong()))
            ).sortedBy { it.first },
    )

/** The weight of a font: the class it states, else what [styleName] or its own style name stands for, else regular. */
fun UfoFontInfo.weight(styleName: String? = null): Int =
    weightClass ?: (this.styleName ?: styleName)?.let(::weightOfStyleName) ?: styleName?.let(::weightOfStyleName) ?: 400

internal const val WEIGHT_CLASS_KEY = "openTypeOS2WeightClass"

private val STYLE_WEIGHTS: Map<String, Int> =
    NAMED_WEIGHTS.entries.associate { (weight, name) -> name.lowercase() to weight } +
        mapOf("hairline" to 100, "ultralight" to 200, "demibold" to 600, "ultrabold" to 800, "heavy" to 900)
