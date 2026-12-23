package app.ressoa.feature.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ressoa.design.Fader
import app.ressoa.design.FitText
import app.ressoa.design.PlateSheet
import app.ressoa.design.QuietAction
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.SnugText
import app.ressoa.design.StripCell
import app.ressoa.design.noteName
import app.ressoa.design.plateScroll
import app.ressoa.design.rememberStripScroll
import app.ressoa.design.stripPlace
import app.ressoa.design.stripScroll
import app.ressoa.design.upTo
import app.ressoa.sound.ui.SoundPrintGlyph
import app.ressoa.sound.ui.rememberSoundPrint
import app.ressoa.theory.Kit
import app.ressoa.theory.Pitch
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.suggest.ChordMood
import app.ressoa.theory.suggest.ChordSuggestion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Quatro acordes para continuar e "Completar". */
@Composable
internal fun ChordStrip(state: NotesState) {
    val group = stringResource(R.string.notes_chords)
    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp).semantics { contentDescription = group }) {
        val chords = state.coach.chords
        repeat(ChordMood.entries.size) { i ->
            val place = Modifier.weight(1f).fillMaxHeight()
            chords.getOrNull(i)?.let { ChordCell(state, it, place) } ?: Spacer(place)
        }
        CompleteCell(state, Modifier.weight(1.6f))
    }
}

@Composable
internal fun CompleteCell(state: NotesState, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    val title = stringResource(R.string.notes_completed_title)
    val spoken = stringResource(R.string.notes_complete_spoken)
    val on = state.coach.ready && !state.recording && !state.completing
    StripCell(
        stringResource(if (state.completing) R.string.notes_completing else R.string.notes_complete), false,
        { if (on) state.complete(title) },
        modifier.alpha(if (on) 1f else 0.45f).semantics { contentDescription = spoken; if (!on) disabled() }, role = Role.Button,
    ) { Icon(RessoaIcons.Next, null, Modifier.size(24.dp), tint = m.grain) }
}

/** O acorde soa enquanto o dedo fica. */
@Composable
private fun ChordCell(state: NotesState, suggestion: ChordSuggestion, modifier: Modifier) {
    val m = Ressoa.material
    val name = suggestion.chord.label(state.coach.key, Ressoa.english)
    val mood = stringResource(
        when (suggestion.mood) {
            ChordMood.SAFE -> R.string.notes_mood_safe
            ChordMood.SMOOTH -> R.string.notes_mood_smooth
            ChordMood.PREPARING -> R.string.notes_mood_preparing
            ChordMood.SURPRISING -> R.string.notes_mood_surprising
        },
    )
    val now by rememberUpdatedState(suggestion)
    var down by remember { mutableStateOf(false) }
    val color = m.note(suggestion.chord.root + 60)
    Column(
        modifier
            .semantics {
                contentDescription = "$name, $mood"
                role = Role.Button
                onClick { state.pressChord(now); state.releaseChord(); true }
            }
            .pointerInput(state) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    down = true
                    state.pressChord(now)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        down = false
                        state.releaseChord()
                    }
                }
            },
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        ChordGlyph(suggestion.chord.pitchClasses, color, { down }, Modifier.size(28.dp))
        NoteLabel(name, m.grain)
    }
}

/** O sustenido e o bemol levantados deixam a linha mais alta. Presos pela base, todos os nomes ficam no mesmo nível. */
@Composable
private fun NoteLabel(name: String, color: Color, modifier: Modifier = Modifier) {
    // Um nome como "Fá♯m7(♭5)" só cabe ao lado dos outros com a letra estreita.
    val style = RessoaType.tinyCuts[if (name.length > 5) 1 else 0].upTo(18.dp)
    FitText(
        noteName(name), style, color,
        modifier.padding(horizontal = 1.dp).layout { measurable, constraints ->
            val text = measurable.measure(constraints)
            val base = (style.fontSize.toPx() * 0.93f).roundToInt()
            layout(text.width, style.lineHeight.roundToPx()) { text.place(0, base - text[FirstBaseline]) }
        },
    )
}

/** As doze notas em roda, como em um relógio, com o Dó no alto: cada acorde é um polígono de um jeito. */
@Composable
private fun ChordGlyph(notes: List<Int>, color: Color, filled: () -> Boolean, modifier: Modifier) {
    val m = Ressoa.material
    Spacer(
        modifier.drawBehind {
            val radius = size.minDimension / 2 * 0.86f
            fun at(note: Int): Offset {
                val a = 2 * PI * note / 12 - PI / 2
                return center + Offset((radius * cos(a)).toFloat(), (radius * sin(a)).toFloat())
            }
            repeat(12) { if (it !in notes) drawCircle(m.outline, 1.2.dp.toPx(), at(it)) }
            val path = Path()
            notes.sorted().forEachIndexed { i, note -> at(note).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
            path.close()
            drawPath(path, color.copy(alpha = if (filled()) 0.75f else 0.22f))
            drawPath(path, color, style = Stroke(1.8.dp.toPx(), join = StrokeJoin.Round))
            // A nota que dá nome ao acorde.
            drawCircle(color, 3.4.dp.toPx(), at(notes.first()))
        },
    )
}

/** A escala de agora, com as notas dela em roda. Tocar abre a escolha. Com [bare], só o desenho. */
@Composable
internal fun ScaleKey(state: NotesState, onOpen: () -> Unit, modifier: Modifier = Modifier, bare: Boolean = false) {
    val m = Ressoa.material
    val scale = state.scale
    val name = scaleTitle(scale)
    val spoken = stringResource(R.string.notes_scale_spoken, name)
    Row(
        modifier
            .fillMaxHeight()
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = spoken }
            .padding(horizontal = 8.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        ScaleGlyph(scale, m.note(scale.tonic + 60), Modifier.size(32.dp))
        if (bare) return@Row
        FitText(noteName(name), RessoaType.readout.upTo(26.dp), m.grain, Modifier.weight(1f, fill = false))
        Icon(RessoaIcons.Down, null, Modifier.size(18.dp), tint = m.resting)
    }
}

@Composable
internal fun scaleTitle(scale: Scale): String {
    val name = scaleName(scale.kind)
    if (scale.kind == ScaleKind.CHROMATIC) return name
    val english = Ressoa.english
    // Em inglês, "Japanese" e "Brazil" levam maiúscula também no meio da frase.
    val tonic = Pitch.className(scale.tonic, english, scale.prefersFlats)
    return stringResource(R.string.notes_scale_title, tonic, if (english) name else name.lowercase())
}

/** As notas da escala em roda, com a tônica no alto e maior. */
@Composable
private fun ScaleGlyph(scale: Scale, color: Color, modifier: Modifier) {
    val m = Ressoa.material
    Spacer(
        modifier.drawBehind {
            val radius = size.minDimension / 2 * 0.82f
            repeat(12) { step ->
                val a = 2 * PI * step / 12 - PI / 2
                val at = center + Offset((radius * cos(a)).toFloat(), (radius * sin(a)).toFloat())
                val inside = step in scale.kind.steps
                val dot = if (step == 0) 4.dp else if (inside) 2.6.dp else 1.1.dp
                drawCircle(if (step == 0) color else if (inside) m.grain else m.outline, dot.toPx(), at)
            }
        },
    )
}

@Composable
internal fun ThereminStrip(state: NotesState, accent: () -> Color, onScale: () -> Unit) {
    val percent = "${(state.snap * 100).roundToInt()}%"
    val text = when {
        state.snap < 0.01f -> stringResource(R.string.notes_snap_free)
        state.snap > 0.99f -> stringResource(R.string.notes_snap_glued)
        else -> percent
    }
    Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        ScaleKey(state, onScale, Modifier.weight(1f))
        Fader({ state.snap }, state::snapTo, stringResource(R.string.notes_snap), text, accent, Modifier.weight(1f), onDone = state::settle)
    }
}

/** O que acabou de sair da tela e a volta dele, no lugar da faixa da aba. */
@Composable
internal fun RemovedStrip(state: NotesState, removed: Draft) {
    val gone = stringResource(if (removed.recording != null) R.string.notes_recording_removed else R.string.notes_idea_removed)
    Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        FitText(
            gone, RessoaType.material.bodyMedium.upTo(24.dp), Ressoa.material.resting,
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        QuietAction(stringResource(R.string.notes_undo), RessoaIcons.Undo, state::undoRemove)
    }
}

@Composable
internal fun KitStrip(state: NotesState, accent: () -> Color) {
    val english = Ressoa.english
    val m = Ressoa.material
    val group = stringResource(R.string.notes_kits)
    val strip = rememberStripScroll(state.kit)
    Row(
        Modifier.fillMaxSize().stripScroll(strip).selectableGroup().semantics { contentDescription = group }
            .padding(horizontal = 12.dp),
    ) {
        Kit.entries.forEach { kit ->
            val on = kit == state.kit
            StripCell(if (english) kit.en else kit.pt, on, { state.choose(kit.id) }, Modifier.stripPlace(strip, kit), 80.dp) {
                SoundPrintGlyph(rememberSoundPrint(kit.id), { if (on) accent() else m.resting }, Modifier.size(56.dp, 26.dp), on)
            }
        }
    }
}

/** A tônica em cima, as escalas embaixo. Tudo muda na hora, com a gaveta aberta, para comparar tocando. */
@Composable
internal fun ScaleSheet(state: NotesState, visible: Boolean, accent: () -> Color, onDismiss: () -> Unit) {
    val m = Ressoa.material
    val english = Ressoa.english
    PlateSheet(visible, stringResource(R.string.notes_scale), onDismiss, share = 0.62f) {
        val tonics = stringResource(R.string.notes_tonic)
        Column(Modifier.plateScroll().padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
            Column(Modifier.selectableGroup().semantics { contentDescription = tonics }) {
                for (row in 0..1) Row(Modifier.fillMaxWidth()) {
                    for (tonic in row * 6 until row * 6 + 6) {
                        val on = tonic == state.scale.tonic
                        Column(
                            Modifier.weight(1f).height(52.dp).selectable(on, role = Role.RadioButton) {
                                state.tune(state.scale.copy(tonic = tonic))
                            },
                            Arrangement.Center, Alignment.CenterHorizontally,
                        ) {
                            val dot = if (on) 6.dp else 4.dp
                            Spacer(Modifier.size(24.dp, 14.dp).drawBehind { drawCircle(m.note(tonic + 60), dot.toPx()) })
                            val name = Pitch.className(tonic, english, Scale(tonic, state.scale.kind).prefersFlats)
                            NoteLabel(name, if (on) m.grain else m.resting, Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
            Column(Modifier.padding(top = 8.dp).selectableGroup()) {
                for (pair in ScaleKind.entries.chunked(2)) Row(Modifier.fillMaxWidth()) {
                    for (kind in pair) ScaleRow(state, kind, accent, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ScaleRow(state: NotesState, kind: ScaleKind, accent: () -> Color, modifier: Modifier) {
    val m = Ressoa.material
    val on = kind == state.scale.kind
    Row(
        modifier
            .height(52.dp)
            .selectable(on, role = Role.RadioButton) { state.tune(state.scale.copy(kind = kind)) }
            .padding(horizontal = 8.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        ScaleGlyph(Scale(state.scale.tonic, kind), if (on) accent() else m.resting, Modifier.size(30.dp))
        SnugText(scaleName(kind), RessoaType.tabCuts.map { it.upTo(18.dp) }, if (on) m.grain else m.resting, Modifier.weight(1f))
        if (on) Icon(RessoaIcons.Check, null, Modifier.size(18.dp), tint = m.grain)
    }
}

@Composable
internal fun scaleName(kind: ScaleKind): String = stringResource(
    when (kind) {
        ScaleKind.MAJOR -> R.string.scale_major
        ScaleKind.NATURAL_MINOR -> R.string.scale_minor
        ScaleKind.HARMONIC_MINOR -> R.string.scale_harmonic_minor
        ScaleKind.MELODIC_MINOR -> R.string.scale_melodic_minor
        ScaleKind.DORIAN -> R.string.scale_dorian
        ScaleKind.PHRYGIAN -> R.string.scale_phrygian
        ScaleKind.LYDIAN -> R.string.scale_lydian
        ScaleKind.MIXOLYDIAN -> R.string.scale_mixolydian
        ScaleKind.MAJOR_PENTATONIC -> R.string.scale_major_pentatonic
        ScaleKind.MINOR_PENTATONIC -> R.string.scale_minor_pentatonic
        ScaleKind.BLUES -> R.string.scale_blues
        ScaleKind.NORTHEASTERN -> R.string.scale_northeastern
        ScaleKind.PHRYGIAN_DOMINANT -> R.string.scale_phrygian_dominant
        ScaleKind.HIRAJOSHI -> R.string.scale_hirajoshi
        ScaleKind.WHOLE_TONE -> R.string.scale_whole_tone
        ScaleKind.CHROMATIC -> R.string.scale_chromatic
    },
)
