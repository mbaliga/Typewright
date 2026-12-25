// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.compile

/**
 * On a phone nothing parses the feature language yet: fontTools is a Python library and the phone has no Python, so no text is checked
 * here.
 */
actual fun platformFeaChecker(): FeaChecker =
    UnavailableFeaChecker("This phone has no feature-file parser in this version, so nothing here is checked until the font is built.")
