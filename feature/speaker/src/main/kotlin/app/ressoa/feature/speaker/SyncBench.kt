package app.ressoa.feature.speaker

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.ressoa.data.Speaker
import app.ressoa.design.Fader
import app.ressoa.design.FitText
import app.ressoa.design.PlateSizes
import app.ressoa.design.QuietAction
import app.ressoa.design.RepeatKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.StageFrame
import kotlin.math.abs
import kotlin.math.roundToInt

/** Casar o que se vê com o que se ouve: uma palma por segundo, e a bola que tem que bater junto com ela. */
@Composable
internal fun SyncBench(state: SpeakerState, here: Speaker?) = StageFrame(
    stage = { place ->
        val taps = state.blindTaps
        if (taps == null) {
            val description = stringResource(R.string.sync_stage)
            ClapPlate(state::sinceClap, state.clapping, place.semantics { contentDescription = description })
        } else {
            BlindPlate(taps, state::tapBlind, place)
        }
    },
) { sizes, _ -> SyncControls(state, here, sizes) }

@Composable
private fun SyncControls(state: SpeakerState, here: Speaker?, sizes: PlateSizes) {
    val m = Ressoa.material
    val offset = state.offsetMillis(here)
    val blind = state.blindTaps != null
    val signed = (if (offset < 0) "\u2212" else if (offset > 0) "+" else "") + abs(offset)
    val ink = remember(m) { object : State<Color> { override val value = m.grain } }
    Column(Modifier.fillMaxWidth().padding(bottom = sizes.gap), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            FitText(
                "$signed ms", RessoaType.material.displayMedium, m.grain,
                Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (blind) {
                QuietAction(stringResource(R.string.sync_blind_stop), RessoaIcons.Close, state::stopBlind)
            } else {
                QuietAction(stringResource(R.string.sync_blind), RessoaIcons.Volume, state::startBlind)
            }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Text(
                when {
                    state.blindFailed -> stringResource(R.string.sync_blind_failed)
                    state.clapping && state.reportedMillis > 0 -> stringResource(R.string.sync_reported, state.reportedMillis)
                    else -> stringResource(R.string.sync_how)
                },
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 46.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = RessoaType.material.bodyLarge, color = if (state.blindFailed) m.warning else m.resting,
            )
            val reach = SpeakerState.MAX_OFFSET
            Fader(
                { (state.offsetMillis(here) + reach) / (2f * reach) },
                { state.setOffset(((it * 2 * reach - reach) / STEP).roundToInt() * STEP) },
                stringResource(R.string.sync_fader),
                stringResource(if (offset < 0) R.string.sync_sooner else if (offset > 0) R.string.sync_later else R.string.sync_same),
                { m.grain }, Modifier.fillMaxWidth().padding(20.dp, 10.dp), center = true, height = 66.dp, large = true,
                onDone = state::keepOffset,
            )
        }
        DiscRow(sizes) {
            val key = Modifier.weight(1f).fillMaxHeight().padding(vertical = 14.dp)
            RepeatKey("\u2212$STEP ms", stringResource(R.string.sync_less, STEP), { state.stepOffset(-STEP) }, key)
            val action = stringResource(if (state.clapping) R.string.sync_stop else R.string.sync_play)
            Disc(state.clapping, ink, action, state::toggleClaps, sizes)
            RepeatKey("+$STEP ms", stringResource(R.string.sync_more, STEP), { state.stepOffset(STEP) }, key)
        }
    }
}

private const val STEP = 5

/** O teste cego: sem nada para ver, a pessoa bate na placa junto com a palma. Cada toque assenta um grão grande na fileira. */
@Composable
private fun BlindPlate(taps: Int, onTap: (Long) -> Unit, modifier: Modifier) {
    val m = Ressoa.material
    val haptic = LocalHapticFeedback.current
    val description = stringResource(R.string.sync_blind_how)
    val left = SpeakerState.BLIND_TAPS - taps
    val count = pluralStringResource(R.plurals.sync_blind_left, left, left)
    Column(
        modifier
            .semantics {
                contentDescription = description
                stateDescription = count
                role = Role.Button
                onClick { onTap(System.nanoTime()); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    // O instante do dedo na tela, e não o de quando o app soube dele.
                    onTap(down.uptimeMillis * 1_000_000)
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(description, style = RessoaType.material.headlineSmall.balanced(), color = m.grain, textAlign = TextAlign.Center)
        Row(Modifier.padding(vertical = 26.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(SpeakerState.BLIND_TAPS) { i ->
                Spacer(
                    Modifier.size(16.dp).drawBehind {
                        if (i < taps) drawCircle(m.grain)
                        else drawCircle(m.resting, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.6.dp.toPx()))
                    },
                )
            }
        }
        Text(count, style = RessoaType.readout, color = m.resting)
    }
}
