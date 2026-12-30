// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.settings

/**
 * Where a build is distributed from. It decides whether About shows a support link, and whether it
 * says how the browser keeps projects. Google Play's build carries no
 * payment link (docs/LICENSING.md section 3); nothing is sold inside any build and no build
 * contains payment code, so this is a question of one line of text and one link.
 */
enum class DistributionChannel(
    /** The value the build flag takes (`-Pcandlepunch.channel=` on Android) and BuildConfig carries. */
    val id: String,
    val label: String,
    val showsSupportLink: Boolean,
) {
    /** Hidden until the app says which build it is: the safe state for the support link. */
    UNSPECIFIED("unspecified", "Unspecified build", showsSupportLink = false),
    PLAY("play", "Google Play", showsSupportLink = false),
    GITHUB_RELEASE("github", "GitHub release", showsSupportLink = true),
    DESKTOP("desktop", "Desktop", showsSupportLink = true),
    APP_STORE("appstore", "iPhone and iPad", showsSupportLink = false),
    WEB("web", "In a browser", showsSupportLink = true),
    ;

    companion object {
        /** The channel whose [id] is [id], or [UNSPECIFIED] for anything else, so a typo in a build flag hides the link. */
        fun fromId(id: String?): DistributionChannel = entries.firstOrNull { it.id == id } ?: UNSPECIFIED
    }
}

/**
 * The channel of the running build. Each app shell sets it once at start-up, before the first
 * composition; the default, [DistributionChannel.UNSPECIFIED], shows no support link.
 */
object BuildChannel {
    var current: DistributionChannel = DistributionChannel.UNSPECIFIED
}

/**
 * The support page, as soon as the owner has one (docs/LICENSING.md section 3: a merchant of
 * record's page, linked from About and never built into the app). Blank until then, and About
 * then shows no support row: a page that is not open is not something to offer.
 */
const val SUPPORT_URL: String = ""

/** The privacy policy as it stands in the repository (docs/release/PRIVACY.md); the app also carries its summary. */
const val PRIVACY_POLICY_URL: String = "https://github.com/mbaliga/Typewright/blob/main/docs/release/PRIVACY.md"

/** The source repository, where the licences, the notices in full and the changelog live. */
const val SOURCE_URL: String = "https://github.com/mbaliga/Typewright"

/** Where work done in a browser is kept, for About: what stays on the device, and the one thing a browser does that an app does not. */
const val WEB_NOTICE: String =
    "Everything happens in this browser: drawing, building the font and Google's checks. Your projects are kept in it, on this device, " +
        "and nothing is uploaded. A browser can clear what a site keeps, and Safari does so after a week without a visit, " +
        "so download a copy of anything that matters. To delete a project, press the cross beside it in Projects."

/** One line of About's support section: what it says and where it goes. */
data class SupportRow(
    val text: String,
    val url: String,
)

/** The support row for [channel], or null where the build shows none: a store's build, one that has not said which it is, and any while there is no page. */
fun supportRow(
    channel: DistributionChannel,
    supportUrl: String = SUPPORT_URL,
): SupportRow? =
    when {
        !channel.showsSupportLink -> null
        supportUrl.isBlank() -> null
        else -> SupportRow("Support Candlepunch", supportUrl)
    }
