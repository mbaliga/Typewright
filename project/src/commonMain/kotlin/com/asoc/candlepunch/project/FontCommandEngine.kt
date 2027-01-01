// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.project

import com.asoc.candlepunch.core.font.ufo.UfoKerning
import com.asoc.candlepunch.core.font.ufo.UfoProject
import com.asoc.candlepunch.core.font.ufo.namingGlyphs
import com.asoc.candlepunch.core.font.ufo.writeGlif
import com.asoc.candlepunch.core.font.weights.linedUp
import com.asoc.candlepunch.core.geometry.CurveFormat
import com.asoc.candlepunch.core.geometry.Glyph
import com.asoc.candlepunch.core.geometry.flattened
import com.asoc.candlepunch.core.geometry.outlineBounds
import com.asoc.candlepunch.core.geometry.placedContours
import com.asoc.candlepunch.core.geometry.toDrawingCurves
import com.asoc.candlepunch.core.geometry.toDrawingCurvesTogether
import kotlin.time.Instant

/** [FontCommandEngine.apply]'s outcome before law 1 has had a chance to refuse it. */
private sealed interface RawOutcome {
    data class Applied(
        val font: FontState,
        val changed: Set<GlyphRef>,
        val renamed: Map<GlyphRef, GlyphRef> = emptyMap(),
        /** Approved glyphs whose approval has already moved along with them: built ones that followed their parts, and redrawn ones. */
        val followed: Set<GlyphRef> = emptySet(),
    ) : RawOutcome

    data object NoChange : RawOutcome

    data class Refused(
        val refusal: Refusal,
    ) : RawOutcome
}

/**
 * Applies one [FontCommand] to a [FontState], pure and total: same inputs, same output, no I/O,
 * no exception. [apply] is what [ProjectSession.execute] and [ProjectSession.simulate] both run.
 *
 * **Law 1 by effect, not by command (docs/PROJECT_MODEL.md §7.1).** Every command is computed
 * first as if no glyph were locked; the result is then checked against every glyph that was
 * LOCKED before and has changed (`!==`, so an unrelated command is free): if it was removed, or
 * its shape (contours and anchors; never advance width, unicodes, guidelines or name) differs
 * from before by anything but one shared horizontal offset, the whole command is refused as
 * [Refusal.Locked] and the original [FontState] is returned untouched. A translation that does
 * pass shifts the lock's approved snapshot by the same amount, so future diffs stay minimal.
 * [RenameGlyph] is the one command that moves a glyph's lock to a new [GlyphRef]; the check
 * follows that move rather than reading the rename as a removal.
 */
internal object FontCommandEngine {
    fun apply(
        font: FontState,
        command: FontCommand,
        now: Instant,
    ): EditResult = applyWithState(font, command, now).first

    /** [apply]'s result as `(EditResult, newFontState)`; the new state equals the old one unless [EditResult.Applied]. */
    fun applyWithState(
        font: FontState,
        command: FontCommand,
        now: Instant,
    ): Pair<EditResult, FontState> {
        val outcome = applyRaw(font, command, now)
        return when (outcome) {
            is RawOutcome.NoChange -> EditResult.NoChange to font
            is RawOutcome.Refused -> EditResult.Refused(outcome.refusal) to font
            is RawOutcome.Applied -> enforceLocks(font, followParts(font, outcome), command.label)
        }
    }

    /**
     * [outcome] with every glyph that is built from other glyphs brought up to date ([Components]). An approved one follows its parts too,
     * and its approval with it: what was approved is how it is put together, and the parts are changed only by the person's own edit of
     * them, which their own locks guard.
     */
    private fun followParts(
        before: FontState,
        outcome: RawOutcome.Applied,
    ): RawOutcome.Applied {
        var font = outcome.font
        val changed = outcome.changed.toMutableSet()
        val approved = mutableSetOf<GlyphRef>()
        for (master in outcome.font.masters) {
            val old = before.master(master.id)?.ufo?.glyphs ?: continue
            if (old === master.ufo.glyphs) continue
            val renamed =
                outcome.renamed.entries
                    .filter { it.key.master == master.id }
                    .associate { it.key.glyph to it.value.glyph }
            val (glyphs, followed) = Components.follow(old, master.ufo.glyphs, renamed)
            if (followed.isEmpty()) continue
            val drawn = glyphs.associateBy { it.name }
            val locks = font.locks.toMutableMap()
            for (name in followed) {
                val ref = GlyphRef(master.id, name)
                val lock = locks[ref]?.takeIf { it.state == LockState.LOCKED && ref !in outcome.changed } ?: continue
                locks[ref] = lock.copy(approved = drawn.getValue(name))
                approved += ref
            }
            followed.mapTo(changed) { GlyphRef(master.id, it) }
            font =
                font.copy(
                    masters =
                        font.masters.map {
                            if (it.id ==
                                master.id
                            ) {
                                it.copy(ufo = it.ufo.copy(glyphs = glyphs))
                            } else {
                                it
                            }
                        },
                    locks = locks,
                )
        }
        return outcome.copy(font = font, changed = changed, followed = outcome.followed + approved)
    }

    /** The law-1 check (this file's own KDoc): the checked [EditResult] paired with the [FontState] it actually produced (approved snapshots included). */
    private fun enforceLocks(
        before: FontState,
        outcome: RawOutcome.Applied,
        label: String,
    ): Pair<EditResult, FontState> {
        var font = outcome.font
        for ((oldRef, lock) in before.locks) {
            if (lock.state != LockState.LOCKED) continue
            val newRef = outcome.renamed[oldRef] ?: oldRef
            val beforeGlyph = before.glyph(oldRef) ?: continue
            val afterGlyph = font.glyph(newRef)
            if (beforeGlyph === afterGlyph) continue
            if (newRef in outcome.followed) continue
            if (afterGlyph == null) return EditResult.Refused(Refusal.Locked(oldRef)) to before
            val dx = GlyphShape.translationDx(beforeGlyph, afterGlyph) ?: return EditResult.Refused(Refusal.Locked(oldRef)) to before
            if (dx != 0) {
                val shiftedLock = font.locks.getValue(newRef)
                font = font.copy(locks = font.locks + (newRef to shiftedLock.copy(approved = GlyphShape.shiftX(shiftedLock.approved, dx))))
            }
        }
        return EditResult.Applied(label, outcome.changed) to font
    }

    private fun applyRaw(
        font: FontState,
        command: FontCommand,
        now: Instant,
    ): RawOutcome =
        when (command) {
            is MovePoints -> movePoints(font, command)
            is ReplaceOutline -> replaceOutline(font, command.glyph, command.contours)
            is SetComponents -> setComponents(font, command)
            is SetAnchors -> updateGlyph(font, command.glyph) { it.copy(anchors = command.anchors) }
            is SetGlyphGuidelines -> updateGlyph(font, command.glyph) { it.copy(guidelines = command.guidelines) }
            is SetAdvance -> updateGlyph(font, command.glyph) { it.copy(advanceWidth = command.width) }
            is SetSidebearings -> setSidebearings(font, command)
            is SetUnicodes -> setUnicodes(font, command)
            is AddGlyph -> addGlyph(font, command)
            is RemoveGlyph -> removeGlyph(font, command.glyph)
            is RenameGlyph -> renameGlyph(font, command)
            is SetKerning -> setKerning(font, command)
            is ReplaceKerning -> replaceKerning(font, command)
            is UseDrawingCurves -> useDrawingCurves(font)
            is SetGroup -> setGroup(font, command)
            is SetFeatures -> setFeatures(font, command)
            is UpdateFontInfo -> updateFontInfo(font, command)
            is Approve -> approve(font, command.glyph, command.origin, now)
            is Unlock -> unlock(font, command.glyph, command.reason, now)
            is RevertToApproved -> revertToApproved(font, command.glyph, now)
            is AcceptTrace -> acceptTrace(font, command, now)
            is AddMaster -> addMaster(font, command, now)
            is RemoveMaster -> removeMaster(font, command)
            is OpenOnWeight -> openOnWeight(font, command)
            is LineUpOutlines -> lineUpOutlines(font, command)
            is Batch -> batch(font, command, now)
        }

    // ---- point and outline edits --------------------------------------------------------------

    private fun movePoints(
        font: FontState,
        command: MovePoints,
    ): RawOutcome {
        if (command.dx == 0 && command.dy == 0) return RawOutcome.NoChange
        return updateGlyph(font, command.glyph) { glyph ->
            val contours = glyph.contours.toMutableList()
            for (ref in command.points) {
                if (ref.contour !in
                    contours.indices
                ) {
                    return RawOutcome.Refused(Refusal.Invalid("No contour ${ref.contour} in ${command.glyph.glyph}"))
                }
                val contour = contours[ref.contour]
                if (ref.point !in contour.points.indices) {
                    return RawOutcome.Refused(Refusal.Invalid("No point ${ref.point} in contour ${ref.contour} of ${command.glyph.glyph}"))
                }
                val points = contour.points.toMutableList()
                val point = points[ref.point]
                points[ref.point] = point.copy(point = point.point.copy(x = point.point.x + command.dx, y = point.point.y + command.dy))
                contours[ref.contour] = contour.copy(points = points)
            }
            glyph.flattened().copy(contours = contours)
        }
    }

    private fun replaceOutline(
        font: FontState,
        ref: GlyphRef,
        contours: List<com.asoc.candlepunch.core.geometry.Contour>,
    ): RawOutcome = updateGlyphOrInvalid(font, ref) { it.flattened().copy(contours = contours) }

    private fun setComponents(
        font: FontState,
        command: SetComponents,
    ): RawOutcome {
        val glyphs = font.master(command.glyph.master)?.ufo?.glyphs ?: return RawOutcome.Refused(Refusal.NoSuchGlyph(command.glyph))
        val byName = glyphs.associateBy { it.name }
        val waiting = command.components.mapTo(ArrayDeque()) { it.base }
        val seen = HashSet<String>()
        while (waiting.isNotEmpty()) {
            val name = waiting.removeFirst()
            if (name == command.glyph.glyph) return RawOutcome.Refused(Refusal.Invalid("${command.glyph.glyph} can't be built from itself"))
            val part = byName[name] ?: return RawOutcome.Refused(Refusal.NoSuchGlyph(GlyphRef(command.glyph.master, name)))
            if (seen.add(name)) part.components.mapTo(waiting) { it.base }
        }
        val contours = placedContours(command.components, byName::get).orEmpty()
        return updateGlyphOrInvalid(font, command.glyph) {
            it.copy(
                contours = contours,
                components = command.components,
                advanceWidth = command.advanceWidth ?: it.advanceWidth,
                anchors = command.anchors ?: it.anchors,
            )
        }
    }

    // ---- sidebearings ---------------------------------------------------------------------------

    private fun setSidebearings(
        font: FontState,
        command: SetSidebearings,
    ): RawOutcome {
        if (command.left == null && command.right == null) return RawOutcome.NoChange
        return updateGlyph(font, command.glyph) { glyph ->
            // The same measurement every readout shows (core-geometry's sidebearings), so the number
            // set here is the number a reader sees afterwards.
            val bounds = glyph.outlineBounds()
            val minX = bounds?.xMin ?: 0
            val maxX = bounds?.xMax ?: 0
            val dx = if (command.left != null) command.left - minX else 0
            val shifted = GlyphShape.shiftX(glyph, dx)
            val newMaxX = maxX + dx
            val width = if (command.right != null) newMaxX + command.right else glyph.advanceWidth + dx
            shifted.copy(advanceWidth = width)
        }
    }

    // ---- glyph list edits -------------------------------------------------------------------

    private fun addGlyph(
        font: FontState,
        command: AddGlyph,
    ): RawOutcome {
        val master = font.master(command.master) ?: return RawOutcome.Refused(Refusal.Invalid("No master \"${command.master}\""))
        if (master.ufo.glyphs.any { it.name == command.glyph.name }) return RawOutcome.Refused(Refusal.NameClash(command.glyph.name))
        var masters = font.masters
        val changed = LinkedHashSet<GlyphRef>()
        for (weight in font.masters) {
            if (weight.ufo.glyphs.any { it.name == command.glyph.name }) continue
            val glyph = if (weight.id == master.id) command.glyph else command.glyph.drawnIn(weight)
            val glyphs = weight.ufo.glyphs.toMutableList()
            glyphs.add(command.index?.coerceIn(0, glyphs.size) ?: glyphs.size, glyph)
            masters = masters.map { if (it.id == weight.id) it.copy(ufo = it.ufo.copy(glyphs = glyphs)) else it }
            changed += GlyphRef(weight.id, glyph.name)
        }
        return RawOutcome.Applied(font.copy(masters = masters), changed)
    }

    /** This glyph as [weight] would build it from its own letters; the same drawing where it is not built, or where a part of it is not there yet. */
    private fun Glyph.drawnIn(weight: Master): Glyph {
        if (components.isEmpty()) return this
        val byName = weight.ufo.glyphs.associateBy { it.name }
        return placedContours(components, byName::get)?.let { copy(contours = it) } ?: flattened()
    }

    private fun removeGlyph(
        font: FontState,
        ref: GlyphRef,
    ): RawOutcome {
        val master = font.master(ref.master) ?: return RawOutcome.Refused(Refusal.NoSuchGlyph(ref))
        if (master.ufo.glyphs.none { it.name == ref.glyph }) return RawOutcome.Refused(Refusal.NoSuchGlyph(ref))
        val refs =
            font.masters
                .filter { m -> m.ufo.glyphs.any { it.name == ref.glyph } }
                .map { GlyphRef(it.id, ref.glyph) }
                .toSet()
        val masters =
            font.masters.map { m ->
                val glyphs = m.ufo.glyphs.filterNot { it.name == ref.glyph }
                m.copy(
                    ufo =
                        m.ufo.copy(
                            glyphs = glyphs,
                            kerningInfo = withoutInKerning(m.ufo.kerningInfo, ref.glyph),
                            lib = m.ufo.lib.namingGlyphs { it.takeIf { name -> name != ref.glyph } },
                        ),
                )
            }
        return RawOutcome.Applied(font.copy(masters = masters, locks = font.locks - refs), refs)
    }

    /** [kerning] with nothing in it that names the glyph [gone]: neither a pair nor a member of a group. */
    private fun withoutInKerning(
        kerning: UfoKerning,
        gone: String,
    ): UfoKerning =
        kerning.copy(
            groups = kerning.groups.mapValues { (_, members) -> if (gone in members) members - gone else members },
            kerning =
                kerning.kerning
                    .filterKeys { it != gone }
                    .mapValues { (_, seconds) -> if (gone in seconds) seconds - gone else seconds }
                    .filterValues { it.isNotEmpty() },
        )

    private fun renameGlyph(
        font: FontState,
        command: RenameGlyph,
    ): RawOutcome {
        val ref = command.glyph
        val master = font.master(ref.master) ?: return RawOutcome.Refused(Refusal.NoSuchGlyph(ref))
        if (master.ufo.glyphs.none { it.name == ref.glyph }) return RawOutcome.Refused(Refusal.NoSuchGlyph(ref))
        if (command.newName == ref.glyph) return RawOutcome.NoChange
        if (font.masters.any { m -> m.ufo.glyphs.any { it.name == command.newName } }) {
            return RawOutcome.Refused(Refusal.NameClash(command.newName))
        }
        val renamed = LinkedHashMap<GlyphRef, GlyphRef>()
        var locks = font.locks
        val masters =
            font.masters.map { m ->
                val glyphs = m.ufo.glyphs.map { if (it.name == ref.glyph) it.copy(name = command.newName) else it }
                if (m.ufo.glyphs.any { it.name == ref.glyph }) {
                    val from = GlyphRef(m.id, ref.glyph)
                    val to = GlyphRef(m.id, command.newName)
                    renamed[from] = to
                    locks[from]?.let { lock ->
                        locks =
                            locks - from + (to to lock.copy(approved = lock.approved.copy(name = command.newName)))
                    }
                }
                m.copy(
                    ufo =
                        m.ufo.copy(
                            glyphs = glyphs,
                            kerningInfo = renameInKerning(m.ufo.kerningInfo, ref.glyph, command.newName),
                            lib = m.ufo.lib.namingGlyphs { if (it == ref.glyph) command.newName else it },
                        ),
                )
            }
        return RawOutcome.Applied(font.copy(masters = masters, locks = locks), renamed.keys + renamed.values, renamed)
    }

    private fun setUnicodes(
        font: FontState,
        command: SetUnicodes,
    ): RawOutcome {
        var outcome: RawOutcome.Applied? = null
        for (weight in font.masters) {
            val ref = GlyphRef(weight.id, command.glyph.glyph)
            if (ref != command.glyph && font.glyph(ref) == null) continue
            when (val one = updateGlyphOrInvalid(outcome?.font ?: font, ref) { it.copy(unicodes = command.unicodes) }) {
                is RawOutcome.Refused -> {
                    return one
                }

                is RawOutcome.NoChange -> {}

                is RawOutcome.Applied -> {
                    outcome = one.copy(changed = one.changed + outcome?.changed.orEmpty())
                }
            }
        }
        if (font.master(command.glyph.master) == null) return RawOutcome.Refused(Refusal.NoSuchGlyph(command.glyph))
        return outcome ?: RawOutcome.NoChange
    }

    private fun renameInKerning(
        kerning: UfoKerning,
        from: String,
        to: String,
    ): UfoKerning {
        fun rename(name: String) = if (name == from) to else name
        val groups = kerning.groups.entries.associate { (name, members) -> rename(name) to members.map(::rename) }
        val pairs =
            kerning.kerning.entries.associate { (first, seconds) ->
                rename(first) to seconds.entries.associate { (second, value) -> rename(second) to value }
            }
        return kerning.copy(groups = groups, kerning = pairs)
    }

    // ---- kerning, groups, features, font info -----------------------------------------------

    private fun setKerning(
        font: FontState,
        command: SetKerning,
    ): RawOutcome {
        val master = font.master(command.master) ?: return RawOutcome.Refused(Refusal.Invalid("No master \"${command.master}\""))
        val current =
            master.ufo.kerningInfo.kerning[command.first]
                ?.get(command.second)
        if (current == command.value) return RawOutcome.NoChange
        val seconds = (master.ufo.kerningInfo.kerning[command.first] ?: emptyMap()).toMutableMap()
        if (command.value == null) seconds.remove(command.second) else seconds[command.second] = command.value
        val pairs =
            master.ufo.kerningInfo.kerning
                .toMutableMap()
        if (seconds.isEmpty()) pairs.remove(command.first) else pairs[command.first] = seconds
        return replaceMaster(font, master, master.ufo.copy(kerningInfo = master.ufo.kerningInfo.copy(kerning = pairs)), emptySet())
    }

    private fun replaceKerning(
        font: FontState,
        command: ReplaceKerning,
    ): RawOutcome {
        val master = font.master(command.master) ?: return RawOutcome.Refused(Refusal.Invalid("No master \"${command.master}\""))
        val known = master.ufo.glyphs.mapTo(HashSet()) { it.name } + command.groups.keys
        return inEveryWeight(font) { weight ->
            val info = weight.ufo.kerningInfo
            if (weight.id == master.id) {
                weight.ufo.copy(kerningInfo = info.copy(groups = command.groups, kerning = command.kerning))
            } else {
                // A pair of a group that is no longer there would stand for nothing.
                val pairs =
                    info.kerning
                        .filterKeys { it in known }
                        .mapValues { (_, seconds) -> seconds.filterKeys { it in known } }
                        .filterValues { it.isNotEmpty() }
                weight.ufo.copy(kerningInfo = info.copy(groups = command.groups, kerning = pairs))
            }
        }
    }

    private fun useDrawingCurves(font: FontState): RawOutcome {
        // Each letter is turned in every weight at once, so that letters that matched point for point still do.
        val drawn = HashMap<GlyphRef, Glyph>()
        val names = font.masters.flatMapTo(LinkedHashSet()) { master -> master.ufo.glyphs.map { it.name } }
        for (name in names) {
            val weights =
                font.masters.mapNotNull { master ->
                    master.ufo.glyphs
                        .find { it.name == name }
                        ?.let { master.id to it }
                }
            // A built glyph is put together again from its parts once they are all redrawn (followParts).
            val trueType =
                weights.filter { (_, glyph) -> glyph.components.isEmpty() && glyph.contours.any { it.format == CurveFormat.QUADRATIC } }
            if (trueType.isEmpty()) continue
            val shapes = trueType.map { (_, glyph) -> glyph.contours }
            val redrawn =
                if (shapes.map { it.size }.distinct().size == 1) {
                    val byShape = shapes.first().indices.map { i -> shapes.map { it[i] }.toDrawingCurvesTogether() }
                    shapes.indices.map { w -> byShape.map { it[w] } }
                } else {
                    shapes.map { contours -> contours.map { it.toDrawingCurves() } }
                }
            trueType.zip(redrawn) { (master, glyph), contours -> drawn[GlyphRef(master, name)] = glyph.copy(contours = contours) }
        }
        if (drawn.isEmpty()) return RawOutcome.NoChange
        val masters =
            font.masters.map { master ->
                val glyphs = master.ufo.glyphs.map { drawn[GlyphRef(master.id, it.name)] ?: it }
                master.copy(ufo = master.ufo.copy(glyphs = glyphs, lib = master.ufo.lib.copy(lineContourFormat = CurveFormat.CUBIC)))
            }
        // An approved glyph is redrawn too and stays approved: its shape is the one that was approved, to within a unit, and the person
        // asks for the whole font at once. A font that was opened is approved in every glyph, so nothing could be drawn over otherwise.
        val approved = drawn.keys.filterTo(HashSet()) { font.locks[it]?.state == LockState.LOCKED }
        val locks = font.locks.mapValues { (ref, lock) -> if (ref in approved) lock.copy(approved = drawn.getValue(ref)) else lock }
        return RawOutcome.Applied(font.copy(masters = masters, locks = locks), drawn.keys.toSet(), followed = approved)
    }

    private fun setGroup(
        font: FontState,
        command: SetGroup,
    ): RawOutcome {
        val master = font.master(command.master) ?: return RawOutcome.Refused(Refusal.Invalid("No master \"${command.master}\""))
        if (master.ufo.kerningInfo.groups[command.name] == command.members) return RawOutcome.NoChange
        return inEveryWeight(font) { weight ->
            val info = weight.ufo.kerningInfo
            val groups = if (command.members == null) info.groups - command.name else info.groups + (command.name to command.members)
            weight.ufo.copy(kerningInfo = info.copy(groups = groups))
        }
    }

    private fun setFeatures(
        font: FontState,
        command: SetFeatures,
    ): RawOutcome {
        val master = font.master(command.master) ?: return RawOutcome.Refused(Refusal.Invalid("No master \"${command.master}\""))
        if (master.ufo.kerningInfo.features == command.text) return RawOutcome.NoChange
        return inEveryWeight(font) { it.ufo.copy(kerningInfo = it.ufo.kerningInfo.copy(features = command.text)) }
    }

    /** [font] with every weight's file replaced by what [change] makes of it. */
    private fun inEveryWeight(
        font: FontState,
        change: (Master) -> UfoProject,
    ): RawOutcome {
        val masters =
            font.masters.map { weight ->
                val ufo = change(weight)
                if (ufo == weight.ufo) weight else weight.copy(ufo = ufo)
            }
        return if (masters.zip(font.masters).all { (a, b) -> a === b }) {
            RawOutcome.NoChange
        } else {
            RawOutcome.Applied(font.copy(masters = masters), emptySet())
        }
    }

    private fun updateFontInfo(
        font: FontState,
        command: UpdateFontInfo,
    ): RawOutcome {
        val master = font.master(command.master) ?: return RawOutcome.Refused(Refusal.Invalid("No master \"${command.master}\""))
        if (master.ufo.fontInfo == command.info) return RawOutcome.NoChange
        val before = master.ufo.fontInfo
        val style = command.info.styleName?.takeIf { it.isNotBlank() && it != before.styleName }
        val changed = master.copy(styleName = style ?: master.styleName, ufo = master.ufo.copy(fontInfo = command.info))
        if (changed.weight != master.weight) {
            font.masters.firstOrNull { it.id != master.id && it.weight == changed.weight }?.let {
                return RawOutcome.Refused(Refusal.Invalid("${it.styleName} is already the weight ${it.weight}."))
            }
        }
        val masters =
            font.masters
                .map { weight ->
                    when {
                        weight.id == master.id -> {
                            changed
                        }

                        else -> {
                            val info = FamilyInfo.carried(weight.ufo.fontInfo, before, command.info)
                            if (info == weight.ufo.fontInfo) weight else weight.copy(ufo = weight.ufo.copy(fontInfo = info))
                        }
                    }
                }.sortedBy { it.weight }
        return RawOutcome.Applied(font.copy(masters = masters), emptySet())
    }

    // ---- weights ------------------------------------------------------------------------------

    private fun addMaster(
        font: FontState,
        command: AddMaster,
        now: Instant,
    ): RawOutcome {
        val added = command.master.copy(isDefault = font.masters.isEmpty())
        if (font.masters.any { it.id == added.id || it.path.equals(added.path, ignoreCase = true) }) {
            return RawOutcome.Refused(Refusal.Invalid("The font has a weight kept as ${added.styleName} already."))
        }
        font.masters.firstOrNull { it.weight == added.weight }?.let {
            return RawOutcome.Refused(Refusal.Invalid("${it.styleName} is already the weight ${added.weight}."))
        }
        val locks =
            command.approvedAs?.let { origin ->
                added.ufo.glyphs.associate { GlyphRef(added.id, it.name) to GlyphLock(LockState.LOCKED, origin, now, it, emptyList()) }
            }
        val masters = (font.masters + added).sortedBy { it.weight }
        val changed = added.ufo.glyphs.mapTo(LinkedHashSet()) { GlyphRef(added.id, it.name) }
        return RawOutcome.Applied(FontState(masters, font.locks + locks.orEmpty()), changed)
    }

    private fun removeMaster(
        font: FontState,
        command: RemoveMaster,
    ): RawOutcome {
        val master = font.master(command.master) ?: return RawOutcome.Refused(Refusal.Invalid("No master \"${command.master}\""))
        if (master.isDefault) {
            val why = "The font opens on ${master.styleName}, so it stays. Open the font on another weight first."
            return RawOutcome.Refused(Refusal.Invalid(why))
        }
        val refs = master.ufo.glyphs.mapTo(HashSet()) { GlyphRef(master.id, it.name) }
        val left = FontState(font.masters - master, font.locks.filterKeys { it.master != master.id })
        return RawOutcome.Applied(left, refs, followed = refs)
    }

    private fun openOnWeight(
        font: FontState,
        command: OpenOnWeight,
    ): RawOutcome {
        val master = font.master(command.master) ?: return RawOutcome.Refused(Refusal.Invalid("No master \"${command.master}\""))
        if (font.defaultMaster?.id == master.id) return RawOutcome.NoChange
        return RawOutcome.Applied(font.copy(masters = font.masters.map { it.copy(isDefault = it.id == master.id) }), emptySet())
    }

    private fun lineUpOutlines(
        font: FontState,
        command: LineUpOutlines,
    ): RawOutcome {
        val master = font.master(command.master) ?: return RawOutcome.Refused(Refusal.Invalid("No master \"${command.master}\""))
        val reference =
            font.master(command.reference) ?: return RawOutcome.Refused(Refusal.Invalid("No master \"${command.reference}\""))
        val wanted = reference.ufo.glyphs.associateBy { it.name }
        val changed = LinkedHashSet<GlyphRef>()
        val locks = font.locks.toMutableMap()
        val glyphs =
            master.ufo.glyphs.map { glyph ->
                val model = wanted[glyph.name]?.takeIf { command.glyphs == null || glyph.name in command.glyphs } ?: return@map glyph
                val linedUp = linedUp(model, glyph)
                if (linedUp === glyph) return@map glyph
                val ref = GlyphRef(master.id, glyph.name)
                changed += ref
                // What was approved is the shape, and it is the same shape.
                locks[ref]?.let { locks[ref] = it.copy(approved = linedUp(model, it.approved)) }
                linedUp
            }
        val outcome = replaceMaster(font, master, master.ufo.copy(glyphs = glyphs), changed)
        return if (outcome is RawOutcome.Applied) outcome.copy(font = outcome.font.copy(locks = locks), followed = changed) else outcome
    }

    // ---- locks --------------------------------------------------------------------------------

    private fun approve(
        font: FontState,
        ref: GlyphRef,
        origin: ApprovalOrigin,
        now: Instant,
    ): RawOutcome {
        val glyph = font.glyph(ref) ?: return RawOutcome.Refused(Refusal.NoSuchGlyph(ref))
        val existing = font.locks[ref]
        val episodes = freezeOpenEpisode(existing, glyph, now)
        val lock = GlyphLock(LockState.LOCKED, origin, now, glyph, episodes)
        return RawOutcome.Applied(font.copy(locks = font.locks + (ref to lock)), emptySet())
    }

    private fun unlock(
        font: FontState,
        ref: GlyphRef,
        reason: String?,
        now: Instant,
    ): RawOutcome {
        val lock = font.locks[ref] ?: return RawOutcome.Refused(Refusal.NoSuchGlyph(ref))
        if (lock.state != LockState.LOCKED) return RawOutcome.NoChange
        val episode = UnlockEpisode(now, UnlockCause.USER, reason, relockedAt = null, frozenDiff = null)
        val updated = lock.copy(state = LockState.UNLOCKED, episodes = lock.episodes + episode)
        return RawOutcome.Applied(font.copy(locks = font.locks + (ref to updated)), emptySet())
    }

    private fun revertToApproved(
        font: FontState,
        ref: GlyphRef,
        now: Instant,
    ): RawOutcome {
        val lock = font.locks[ref] ?: return RawOutcome.Refused(Refusal.NoSuchGlyph(ref))
        val current = font.glyph(ref) ?: return RawOutcome.Refused(Refusal.NoSuchGlyph(ref))
        val restored =
            current.copy(contours = lock.approved.contours, anchors = lock.approved.anchors, components = lock.approved.components)
        val episodes = freezeOpenEpisode(lock, restored, now)
        val newLock = lock.copy(state = LockState.LOCKED, episodes = episodes)
        val outcome = updateGlyph(font, ref) { restored } as? RawOutcome.Applied ?: return RawOutcome.NoChange
        return outcome.copy(font = outcome.font.copy(locks = outcome.font.locks + (ref to newLock)))
    }

    private fun acceptTrace(
        font: FontState,
        command: AcceptTrace,
        now: Instant,
    ): RawOutcome {
        val glyph = font.glyph(command.glyph) ?: return RawOutcome.Refused(Refusal.NoSuchGlyph(command.glyph))
        val replaced = glyph.flattened().copy(contours = command.contours, advanceWidth = command.advanceWidth ?: glyph.advanceWidth)
        val replacedOutcome = updateGlyphOrInvalid(font, command.glyph) { replaced }
        if (replacedOutcome !is RawOutcome.Applied) return replacedOutcome
        val existing = replacedOutcome.font.locks[command.glyph]
        val episodes = freezeOpenEpisode(existing, replaced, now)
        val lock = GlyphLock(LockState.LOCKED, ApprovalOrigin.TRACE, now, replaced, episodes)
        return replacedOutcome.copy(font = replacedOutcome.font.copy(locks = replacedOutcome.font.locks + (command.glyph to lock)))
    }

    /** Episodes for a (re)lock: an already-open episode is frozen with the diff from its snapshot to [current], and dropped if that diff is empty. */
    private fun freezeOpenEpisode(
        existing: GlyphLock?,
        current: Glyph,
        now: Instant,
    ): List<UnlockEpisode> {
        if (existing == null) return emptyList()
        val open = existing.episodes.lastOrNull() ?: return existing.episodes
        if (open.relockedAt != null) return existing.episodes
        val oldText = writeGlif(existing.approved.flattened())
        val newText = writeGlif(current.flattened())
        if (oldText == newText) return existing.episodes.dropLast(1)
        val diff = UnifiedDiff.diff(oldText, newText, "approved", "current", null, null)
        val frozen = open.copy(relockedAt = now, frozenDiff = diff)
        return existing.episodes.dropLast(1) + frozen
    }

    // ---- batch ----------------------------------------------------------------------------------

    private fun batch(
        font: FontState,
        command: Batch,
        now: Instant,
    ): RawOutcome {
        var current = font
        val changed = mutableSetOf<GlyphRef>()
        val renamed = mutableMapOf<GlyphRef, GlyphRef>()
        val followed = mutableSetOf<GlyphRef>()
        for (sub in command.commands) {
            when (val outcome = applyRaw(current, sub, now)) {
                is RawOutcome.NoChange -> {}

                is RawOutcome.Refused -> {
                    return outcome
                }

                is RawOutcome.Applied -> {
                    current = outcome.font
                    changed += outcome.changed
                    // A letter that moved with its approval and is then changed by a later step answers to its lock again.
                    followed -= outcome.changed
                    followed += outcome.followed
                    for ((from, to) in outcome.renamed) {
                        val originalFrom = renamed.entries.find { it.value == from }?.key ?: from
                        renamed[originalFrom] = to
                    }
                }
            }
        }
        if (current == font) return RawOutcome.NoChange
        return RawOutcome.Applied(current, changed, renamed, followed)
    }

    // ---- shared helpers -------------------------------------------------------------------------

    private inline fun updateGlyph(
        font: FontState,
        ref: GlyphRef,
        transform: (Glyph) -> Glyph,
    ): RawOutcome {
        val master = font.master(ref.master) ?: return RawOutcome.Refused(Refusal.NoSuchGlyph(ref))
        val glyph = master.ufo.glyphs.find { it.name == ref.glyph } ?: return RawOutcome.Refused(Refusal.NoSuchGlyph(ref))
        val updated = transform(glyph)
        if (updated == glyph) return RawOutcome.NoChange
        val glyphs = master.ufo.glyphs.map { if (it.name == ref.glyph) updated else it }
        return replaceMaster(font, master, master.ufo.copy(glyphs = glyphs), setOf(ref))
    }

    /** Like [updateGlyph], but a mixed-curve-format result (writeGlif's own check) is reported as [Refusal.MixedCurveFormats]. */
    private fun updateGlyphOrInvalid(
        font: FontState,
        ref: GlyphRef,
        transform: (Glyph) -> Glyph,
    ): RawOutcome {
        val master = font.master(ref.master) ?: return RawOutcome.Refused(Refusal.NoSuchGlyph(ref))
        val glyph = master.ufo.glyphs.find { it.name == ref.glyph } ?: return RawOutcome.Refused(Refusal.NoSuchGlyph(ref))
        val updated = transform(glyph)
        if (updated == glyph) return RawOutcome.NoChange
        val validation = runCatching { writeGlif(updated, master.ufo.lib.lineContourFormat) }
        if (validation.isFailure) return RawOutcome.Refused(Refusal.MixedCurveFormats(ref))
        val glyphs = master.ufo.glyphs.map { if (it.name == ref.glyph) updated else it }
        return replaceMaster(font, master, master.ufo.copy(glyphs = glyphs), setOf(ref))
    }

    private fun replaceMaster(
        font: FontState,
        master: Master,
        newUfo: UfoProject,
        changed: Set<GlyphRef>,
    ): RawOutcome {
        if (newUfo == master.ufo) return RawOutcome.NoChange
        val masters = font.masters.map { if (it.id == master.id) it.copy(ufo = newUfo) else it }
        return RawOutcome.Applied(font.copy(masters = masters), changed)
    }
}
