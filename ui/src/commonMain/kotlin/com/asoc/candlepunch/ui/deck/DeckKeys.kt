// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.deck

/** What a key does to the navbar. */
sealed interface DeckKeyCommand {
    /** To the place [delta] along. */
    data class StepPlace(
        val delta: Int,
    ) : DeckKeyCommand

    data class GoToPlace(
        val place: DeckPlace,
    ) : DeckKeyCommand

    /** To the view [delta] along on the upper band. */
    data class StepView(
        val delta: Int,
    ) : DeckKeyCommand

    /** The left button: the font in words, and back. */
    data object Words : DeckKeyCommand

    /** Escape, and system back. */
    data object Leave : DeckKeyCommand
}

/** The navbar's keys, as pure functions so they can be tested off-device. */
object DeckKeys {
    /**
     * What [key] means for the navbar, or null. ← → step between places, 1 to 5 go to one, [ and ] step between the views of the open one and
     * W shows the font in words. All of them are ignored while a text field, a list or a radio group has focus ([focusOwnsKeys]), or while a
     * modifier is held, so the navbar never steals a key something else uses; Escape always leaves.
     */
    fun interpret(
        key: String,
        focusOwnsKeys: Boolean,
        modified: Boolean = false,
    ): DeckKeyCommand? {
        if (key == "Escape") return DeckKeyCommand.Leave
        if (focusOwnsKeys || modified) return null
        return when (key) {
            "ArrowLeft" -> {
                DeckKeyCommand.StepPlace(-1)
            }

            "ArrowRight" -> {
                DeckKeyCommand.StepPlace(1)
            }

            "[" -> {
                DeckKeyCommand.StepView(-1)
            }

            "]" -> {
                DeckKeyCommand.StepView(1)
            }

            "w", "W" -> {
                DeckKeyCommand.Words
            }

            else -> {
                key
                    .singleOrNull()
                    ?.digitToIntOrNull()
                    ?.let { DeckPlace.entries.getOrNull(it - 1) }
                    ?.let(DeckKeyCommand::GoToPlace)
            }
        }
    }

    /** The place [delta] along from the one [from] is in, or null past either end; from a room in no place, the first or the last. */
    fun step(
        from: DeckSection?,
        delta: Int,
    ): DeckPlace? {
        val at = DeckPlace.of(from) ?: return if (delta > 0) DeckPlace.entries.first() else DeckPlace.entries.last()
        return DeckPlace.entries.getOrNull(at.ordinal + delta)
    }
}
