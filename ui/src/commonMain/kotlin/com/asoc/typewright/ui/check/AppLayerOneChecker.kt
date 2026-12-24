// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.typewright.ui.check

import com.asoc.typewright.compile.platformFontChecks
import com.asoc.typewright.qa.BuiltInFontspectorChecker
import com.asoc.typewright.qa.FirstAvailableChecker
import com.asoc.typewright.qa.LayerOneChecker
import com.asoc.typewright.qa.platformLayerOneChecker

/**
 * What runs Google Fonts' own checks for Check and Ship here: the person's own Fontspector or Fontbakery where a computer has one, else
 * the checks this app carries. In a browser they are the page's own, which [platformLayerOneChecker] already answers.
 */
internal fun appLayerOneChecker(): LayerOneChecker {
    val installed = platformLayerOneChecker()
    val own = platformFontChecks() ?: return installed
    return FirstAvailableChecker(installed, BuiltInFontspectorChecker("in this app", own::ready, own::run))
}
