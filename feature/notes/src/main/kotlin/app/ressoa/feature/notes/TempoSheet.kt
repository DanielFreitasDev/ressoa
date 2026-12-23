package app.ressoa.feature.notes

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSheet
import app.ressoa.design.QuietAction
import app.ressoa.design.RepeatKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.plateScroll
import app.ressoa.design.upTo
import app.ressoa.sound.ui.rememberDeckProgress
import kotlin.math.roundToInt

/** O andamento de quem bate o tempo com o dedo. Uma pausa comprida começa outra contagem. */
internal class TapTempo {
    private val taps = ArrayDeque<Double>()

    /** O andamento até aqui, ou nulo enquanto as batidas são poucas para dizer. */
    fun tap(seconds: Double): Double? {
        if (taps.isNotEmpty() && seconds - taps.last() > PAUSE_SECONDS) taps.clear()
        taps.addLast(seconds)
        if (taps.size > MOST) taps.removeFirst()
        return if (taps.size < FEWEST) null else 60 * (taps.size - 1) / (taps.last() - taps.first()).coerceAtLeast(0.01)
    }

    private companion object {
        const val PAUSE_SECONDS = 2.2
        const val FEWEST = 3
        const val MOST = 9
    }
}

/**
 * O que o app adivinhou do ritmo e a pessoa pode corrigir. A fita fica à vista: cada acerto muda os riscos dela na hora. Com [low], sobra
 * pouca altura; com [slim], pouca largura.
 */
@Composable
internal fun TempoSheet(state: NotesState, visible: Boolean, accent: () -> Color, low: Boolean, slim: Boolean, onDismiss: () -> Unit) {
    val draft = state.draft
    // A gaveta ainda desce depois que a fita sai: ela mostra a última.
    var last by remember { mutableStateOf<Draft?>(null) }
    if (draft?.groove != null && draft !== last) last = draft
    val playing by state.deck.playing.collectAsStateWithLifecycle()
    PlateSheet(
        visible && draft?.groove != null, stringResource(R.string.notes_tempo), onDismiss,
        actions = {
            QuietAction(
                stringResource(if (playing) R.string.notes_pause else R.string.notes_play),
                if (playing) RessoaIcons.Pause else RessoaIcons.Play, state.deck::toggle, bare = true,
            )
        },
    ) {
        val shown = last ?: return@PlateSheet
        val groove = shown.groove ?: return@PlateSheet
        val gap = if (low) 8.dp else 10.dp
        NoteTape(
            shown.song, rememberDeckProgress(state.deck), { state.deck.seek(it * shown.song.seconds) },
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(if (low) 56.dp else 84.dp),
        )
        Column(Modifier.plateScroll().padding(horizontal = 16.dp, vertical = gap), Arrangement.spacedBy(gap)) {
            val bpm = groove.bpm.roundToInt()
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                val key = Modifier.width(56.dp).height(52.dp)
                RepeatKey("−", stringResource(R.string.notes_slower), { state.nudgeTempo(-1) }, key, icon = RessoaIcons.Remove)
                val spoken = stringResource(R.string.notes_bpm, bpm)
                Text(
                    bpm.toString(),
                    Modifier.width(68.dp).semantics { contentDescription = spoken; liveRegion = LiveRegionMode.Polite },
                    Ressoa.material.grain,
                    style = RessoaType.material.headlineMedium.upTo(34.dp), textAlign = TextAlign.Center, maxLines = 1,
                )
                RepeatKey("+", stringResource(R.string.notes_faster), { state.nudgeTempo(1) }, key, icon = RessoaIcons.Add)
                TapKey(state, slim, Modifier.weight(1f).height(52.dp))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                for (beats in 3..4) PlateKey(
                    "$beats/4", { state.count(beats) }, Modifier.weight(1f).height(48.dp),
                    description = stringResource(R.string.notes_meter_spoken, beats), selected = groove.beats == beats, accent = accent,
                )
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                PlateKey(
                    stringResource(R.string.notes_earlier), { state.shift(-1) }, Modifier.weight(1f).height(48.dp),
                    description = stringResource(R.string.notes_earlier_spoken), icon = RessoaIcons.Back,
                )
                PlateKey(
                    stringResource(R.string.notes_later), { state.shift(1) }, Modifier.weight(1f).height(48.dp),
                    description = stringResource(R.string.notes_later_spoken), icon = RessoaIcons.Forward,
                )
            }
        }
    }
}

/** Vale o instante em que o dedo encosta, e não o em que ele sai. */
@Composable
private fun TapKey(state: NotesState, slim: Boolean, modifier: Modifier) {
    val tempo = remember { TapTempo() }
    var touched by remember { mutableStateOf(false) }
    fun tap() {
        tempo.tap(state.seconds())?.let { state.setTempo(it, tapped = true) }
    }
    PlateKey(
        stringResource(if (slim) R.string.notes_tap_short else R.string.notes_tap), { if (!touched) tap() },
        modifier.pointerInput(state) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                touched = true
                tap()
                do {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                } while (event.changes.any { it.pressed })
                touched = false
            }
        },
        description = stringResource(R.string.notes_tap_spoken),
    )
}
