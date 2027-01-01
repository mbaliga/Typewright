// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.draw

/**
 * The Draw page's ⋯ menu (S20): Command… first, then the ways to move between glyphs, then the commands
 * a person reaches for most from the same registry as the radial and the palette, Layers, and the
 * destructive row last, marked ●. A command that cannot run is still listed, with its reason in place of
 * its keys, and running it says the reason instead of doing nothing. Only commands that exist are listed:
 * the board's Undo history and Guides panel are not built. Renaming and deleting are of the letter itself, in every weight, so they are
 * here and not among the commands on its outline. The Layers row is there only when [build] is
 * given somewhere to show the layers panel: the desktop frame's tool rail already has its own layers
 * section, and a row that did nothing there would be a lie.
 */
object DrawPageMenuItems {
    private val ORDER = listOf("close-path", "undo", "redo", "lock", "add-extremes", "tidy", "reverse", "correct-direction", "fit")

    fun build(
        room: DrawRoom,
        layersShown: Boolean,
        onCommand: () -> Unit,
        onGoTo: () -> Unit,
        onLayers: (() -> Unit)?,
        /** Whether construction lines are drawn, and what turns them on and off. */
        construction: Boolean = true,
        onConstruction: (() -> Unit)? = null,
        /** The other weight's name, where the font has one, whether it shows behind the letter, and what turns it on and off. */
        otherWeight: String? = null,
        otherWeightShown: Boolean = true,
        onOtherWeight: () -> Unit = {},
    ): List<PageMenuEntry> {
        val items = mutableListOf(PageMenuEntry("Find a command", "Ctrl or ⌘ K", run = onCommand))
        val layers = onLayers?.let { PageMenuEntry(if (layersShown) "Hide layers" else "Layers", run = it) }
        val lines = onConstruction?.let { PageMenuEntry(if (construction) "Hide measuring lines" else "Show measuring lines", run = it) }
        val controller = room.controller
        if (controller == null) {
            layers?.let { items += it }
            lines?.let { items += it }
            return items
        }
        if (room.directory.glyphs.size > 1) {
            items += PageMenuEntry("Go to a letter…", "Ctrl G", run = onGoTo)
            items += PageMenuEntry("Previous letter", "PgUp") { room.stepGlyph(-1) }
            items += PageMenuEntry("Next letter", "PgDn") { room.stepGlyph(1) }
        }
        val commands =
            DrawCommands
                .build(
                    DrawCommandContext(controller.editor, controller.selection, controller.metrics(), controller),
                ).associateBy {
                    it.id
                }
        for (id in ORDER) {
            val command = commands[id] ?: continue
            items += PageMenuEntry(command.label, command.keys, command.reason, runnerFor(controller, command))
        }
        layers?.let { items += it }
        lines?.let { items += it }
        otherWeight?.let { items += PageMenuEntry(if (otherWeightShown) "Hide $it behind" else "Show $it behind", run = onOtherWeight) }
        items += PageMenuEntry("Rename letter…") { controller.renaming = true }
        commands["clear"]?.let { command ->
            items += PageMenuEntry("● ${command.label}", reason = command.reason, run = runnerFor(controller, command))
        }
        items += PageMenuEntry("● Delete letter", reason = controller.whyNotDeleted(), run = controller::deleteLetter)
        return items
    }

    /** Takes back the last thing done, for the mark in the header. */
    fun undo(controller: DrawController) = run(controller, "undo")

    /** Draw's main action, for the navbar's right button: approve the glyph as it stands, or unlock an approved one. */
    fun approveOrUnlock(controller: DrawController) = run(controller, "lock")

    private fun run(
        controller: DrawController,
        id: String,
    ) {
        DrawCommands
            .build(DrawCommandContext(controller.editor, controller.selection, controller.metrics(), controller))
            .firstOrNull { it.id == id }
            ?.let { runnerFor(controller, it)() }
    }

    private fun runnerFor(
        controller: DrawController,
        command: DrawCommand,
    ): () -> Unit =
        {
            if (command.enabled) controller.run(command) else controller.say("${command.label}: ${command.reason}")
        }
}
