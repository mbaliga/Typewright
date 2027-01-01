// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.ui.weights

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.asoc.candlepunch.core.font.weights.styleNameOf
import com.asoc.candlepunch.core.font.weights.weight
import com.asoc.candlepunch.project.AddMaster
import com.asoc.candlepunch.project.ApprovalOrigin
import com.asoc.candlepunch.project.EditResult
import com.asoc.candlepunch.project.FontCommand
import com.asoc.candlepunch.project.FontWeights
import com.asoc.candlepunch.project.LineUpOutlines
import com.asoc.candlepunch.project.Master
import com.asoc.candlepunch.project.OpenOnWeight
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.project.RemoveMaster
import com.asoc.candlepunch.project.WeightMatch
import com.asoc.candlepunch.project.imports.ImportReview
import com.asoc.candlepunch.ui.deck.DeckRight
import com.asoc.candlepunch.ui.deck.DeckSection
import com.asoc.candlepunch.ui.deck.DeckToggle
import com.asoc.candlepunch.ui.imports.FontImportController
import com.asoc.candlepunch.ui.imports.LocalFontImport
import com.asoc.candlepunch.ui.imports.ReadFont
import com.asoc.candlepunch.ui.project.OpenProject
import com.asoc.candlepunch.ui.shell.PageMenu
import com.asoc.candlepunch.ui.shell.PageMenuItem
import com.asoc.candlepunch.ui.shell.SectionScaffold
import com.asoc.candlepunch.ui.shell.StartDrawingPage
import com.asoc.candlepunch.ui.shell.nothingDrawn
import com.asoc.candlepunch.ui.tokens.CanvasTexture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the Weights page does to the font, and what came of the last thing it did. */
internal class WeightsActions(
    private val session: ProjectSession,
    private val scope: CoroutineScope,
    private val files: FontImportController?,
) {
    /** The last thing done, in a sentence, or null. */
    var said: String? by mutableStateOf(null)
        private set

    /** Whether [undo] takes back what [said] speaks of. */
    var canUndo: Boolean by mutableStateOf(false)
        private set

    val canOpenFiles: Boolean get() = files != null
    val canOpenFolders: Boolean get() = files?.canPickUfoFolder == true
    val foldersAreZipped: Boolean get() = files?.ufoIsZipped == true

    fun open(master: Master) {
        session.openMaster(master.id)
        say(null)
    }

    /** Adds [weight] as a copy of the drawn weight nearest to it, and opens it to be drawn on. */
    fun add(weight: Int) {
        scope.launch {
            val font = session.state.value.font
            val from = FontWeights.nearest(font, weight) ?: return@launch
            val master = FontWeights.copyOf(font, from, weight, session.freeMasterPath(styleNameOf(weight)))
            if (perform(AddMaster(master), "${master.styleName} is a copy of ${from.styleName} for now. Draw it letter by letter.")) {
                session.openMaster(master.id)
            }
        }
    }

    /** Asks for a file and adds the weight in it. */
    fun addFromFile(ufoFolder: Boolean) {
        val opener = files ?: return
        scope.launch {
            when (val read = opener.read(ufoFolder, own = session.state.value.meta.manifest.brief.isTheirs)) {
                ReadFont.None -> {
                    Unit
                }

                is ReadFont.Failed -> {
                    say(read.message)
                }

                is ReadFont.Read -> {
                    when (val review = read.review) {
                        is ImportReview.Unreadable -> say(review.message)
                        is ImportReview.Refused -> say(review.audit.verdictWords)
                        is ImportReview.Ready -> addRead(review)
                    }
                }
            }
        }
    }

    private suspend fun addRead(review: ImportReview.Ready) {
        val font = session.state.value.font
        val ufo = review.candidate.ufo
        FontWeights.whyNotAWeight(font, ufo)?.let {
            say(it)
            return
        }
        // A weight that comes in is its letters: what else its UFO holds is not copied, and the person is told, as of all else left out.
        val (kept, notes) =
            review.candidate.report.notes
                .partition { "layers" in it || "images" in it }
        val master = FontWeights.fromFile(font, ufo, session.freeMasterPath(styleNameOf(ufo.fontInfo.weight())))
        if (perform(
                AddMaster(master, ApprovalOrigin.IMPORT),
                "${master.styleName} is in, from ${review.fileName}." +
                    (if (kept.isEmpty()) "" else " Its other layers, pictures and data stay in that file.") +
                    notes.joinToString("") { " $it" },
            )
        ) {
            session.openMaster(master.id)
        }
    }

    /** Makes [master] the weight the font opens on: what an app shows when it asks for none, and what the others are matched with. */
    fun openOn(master: Master) {
        perform(OpenOnWeight(master.id), "The font opens on ${master.styleName} now.")
    }

    fun remove(master: Master) {
        perform(RemoveMaster(master.id), "${master.styleName} is out of the font.")
    }

    /** Starts every letter that is only out of step where the other weight starts it. */
    fun lineUp(match: WeightMatch) {
        val letters = match.unmatched.filter { it.linesUp }.mapTo(HashSet()) { it.glyph }
        val said = if (letters.size == 1) "1 letter lined up. No point moved." else "${letters.size} letters lined up. No point moved."
        perform(LineUpOutlines(match.other.id, match.reference.id, letters), said)
    }

    fun undo() {
        session.undo()
        say(null)
    }

    private fun perform(
        command: FontCommand,
        done: String,
    ): Boolean =
        when (val result = session.execute(command)) {
            is EditResult.Refused -> {
                say(result.refusal.message)
                false
            }

            else -> {
                say(done)
                canUndo = result is EditResult.Applied
                true
            }
        }

    private fun say(text: String?) {
        said = text
        canUndo = false
    }
}

/**
 * The Font place's Weights view: every weight the font is drawn in, the same word in each; what lies between them, on a slider; and the letters
 * that do not match yet, each a press away from being drawn. The right button adds a weight, as a copy to draw on or from a file.
 */
@Composable
internal fun WeightsScreen(
    texture: CanvasTexture,
    project: OpenProject,
    open: Master,
    views: List<DeckToggle>,
    onView: (Int) -> Unit,
    onOpenGlyph: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val files = LocalFontImport.current
    val actions = remember(project.session, files) { WeightsActions(project.session, scope, files) }
    val font = project.state.font
    var adding by remember { mutableStateOf(false) }
    Box(modifier.fillMaxSize()) {
        SectionScaffold(
            texture = texture,
            section = DeckSection.HOME,
            title = "${project.manifest.name} · weights",
            subtitle = if (font.masters.size == 1) "one weight so far" else "${font.masters.size} weights, and everything between them",
            views = views,
            onView = onView,
            right = if (nothingDrawn(font)) DeckRight.NONE else DeckRight.PLUS,
            rightLabel = "Add a weight",
            onRight = { adding = true },
        ) {
            if (nothingDrawn(font)) {
                StartDrawingPage(
                    texture,
                    "First one weight, then another",
                    "Draw your letters once. Then draw them again bolder or lighter, and the font has every weight between the two.",
                )
                return@SectionScaffold
            }
            WeightsView(texture, font, open, actions, onAdd = { adding = true }, onOpenGlyph = onOpenGlyph)
        }
        if (adding) PageMenu(texture = texture, items = addItems(actions, project), onDismiss = { adding = false })
    }
}

/** The ways to add a weight: the likeliest one first, then one that is drawn already, then the rest. */
private fun addItems(
    actions: WeightsActions,
    project: OpenProject,
): List<PageMenuItem> {
    val font = project.state.font
    val copies =
        weightsToOffer(font).mapNotNull { weight ->
            val from = FontWeights.nearest(font, weight) ?: return@mapNotNull null
            PageMenuItem(styleNameOf(weight), "$weight · start from ${from.styleName}") { actions.add(weight) }
        }
    val folder =
        if (actions.canOpenFolders) {
            val kind = if (actions.foldersAreZipped) "a UFO in a .zip" else "a UFO folder"
            PageMenuItem("Open a drawing", kind) { actions.addFromFile(ufoFolder = true) }
        } else {
            null
        }
    val file =
        if (actions.canOpenFiles) {
            PageMenuItem("Open a font file", "a .ttf of the same font") {
                actions.addFromFile(ufoFolder = false)
            }
        } else {
            null
        }
    return copies.take(1) + listOfNotNull(file, folder) + copies.drop(1)
}
