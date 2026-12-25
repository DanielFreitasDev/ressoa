package app.ressoa.feature.speaker

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import app.ressoa.design.isLow
import app.ressoa.design.isWide
import app.ressoa.design.plateScroll
import app.ressoa.design.upTo
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Casar o que se vê com o que se ouve: uma palma por segundo, e a bola que tem que bater junto com ela. Em uma tira de tela dividida, a
 * bola fica ao lado dos controles, e não em cima: sem ela não há o que casar.
 */
@Composable
internal fun SyncBench(state: SpeakerState, here: Speaker?) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val font = LocalDensity.current.fontScale
    val low = !isWide(maxWidth, maxHeight) && isLow(maxHeight, font)
    // Com a letra grande, a coluna do teste cego também se aperta em uma janela larga e baixa.
    val tight = maxHeight < 160.dp + 100.dp * font
    StageFrame(stage = { place -> if (!low) SyncPlate(state, tight, place) }, fitsLow = true) { sizes, _ ->
        SyncControls(state, here, sizes)
    }
}

@Composable
private fun SyncPlate(state: SpeakerState, tight: Boolean, modifier: Modifier) {
    val taps = state.blindTaps
    if (taps == null) {
        val description = stringResource(R.string.sync_stage)
        ClapPlate(state::sinceClap, state.clapping, modifier.semantics { contentDescription = description })
    } else {
        BlindPlate(taps, state::tapBlind, tight, modifier)
    }
}

@Composable
private fun SyncControls(state: SpeakerState, here: Speaker?, sizes: PlateSizes) {
    val m = Ressoa.material
    val roll = rememberScrollState()
    val offset = state.offsetMillis(here)
    val blind = state.blindTaps != null
    val signed = (if (offset < 0) "\u2212" else if (offset > 0) "+" else "") + abs(offset)
    val ink = remember(m) { object : State<Color> { override val value = m.grain } }
    if (sizes.low) {
        Column(Modifier.fillMaxSize()) {
            // Com a letra grande, o texto precisa da largura, e a bola se vê bem em uma faixa estreita.
            val ball = if (LocalDensity.current.fontScale > 1.5f) 0.45f else 0.8f
            Row(Modifier.fillMaxWidth().weight(1f)) {
                // Deitado, a bola já tem a coluna dela.
                if (sizes.stageless) SyncPlate(state, true, Modifier.weight(ball).fillMaxHeight()) else Spacer(Modifier.width(20.dp))
                if (!blind) Column(Modifier.weight(1f).fillMaxHeight().plateScroll(roll)) {
                    FitText(
                        "$signed ms", RessoaType.material.headlineMedium.upTo(40.dp), m.grain,
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    QuietAction(stringResource(R.string.sync_blind), RessoaIcons.Volume, state::startBlind)
                    OffsetFader(state, offset, Modifier.fillMaxWidth().padding(end = 16.dp))
                    SyncText(state, Modifier.fillMaxWidth().padding(end = 16.dp, bottom = 8.dp))
                }
            }
            DiscRow(sizes) {
                val key = Modifier.weight(1f).height(48.dp)
                if (blind) Spacer(Modifier.weight(1f)) else StepKey(state, -STEP, key)
                ClapDisc(state, ink, sizes)
                if (blind) {
                    QuietAction(stringResource(R.string.sync_blind_stop), RessoaIcons.Close, state::stopBlind, Modifier.weight(1f))
                } else {
                    StepKey(state, STEP, key)
                }
            }
        }
        return
    }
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
        Column(Modifier.weight(1f, fill = false).plateScroll(roll)) {
            SyncText(state, Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 46.dp))
            OffsetFader(state, offset, Modifier.fillMaxWidth().padding(20.dp, 10.dp))
        }
        DiscRow(sizes) {
            val key = Modifier.weight(1f).fillMaxHeight().padding(vertical = 14.dp)
            StepKey(state, -STEP, key)
            ClapDisc(state, ink, sizes)
            StepKey(state, STEP, key)
        }
    }
}

@Composable
private fun SyncText(state: SpeakerState, modifier: Modifier) {
    val m = Ressoa.material
    Text(
        when {
            state.blindFailed -> stringResource(R.string.sync_blind_failed)
            state.clapping && state.reportedMillis > 0 -> stringResource(R.string.sync_reported, state.reportedMillis)
            else -> stringResource(R.string.sync_how)
        },
        modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = RessoaType.material.bodyLarge, color = if (state.blindFailed) m.warning else m.resting,
    )
}

@Composable
private fun OffsetFader(state: SpeakerState, offset: Int, modifier: Modifier) {
    val m = Ressoa.material
    val reach = SpeakerState.MAX_OFFSET
    val now by rememberUpdatedState(offset)
    Fader(
        { (now + reach) / (2f * reach) }, { state.setOffset(((it * 2 * reach - reach) / STEP).roundToInt() * STEP) },
        stringResource(R.string.sync_fader),
        stringResource(if (offset < 0) R.string.sync_sooner else if (offset > 0) R.string.sync_later else R.string.sync_same),
        { m.grain }, modifier, center = true, height = 66.dp, large = true, onDone = state::keepOffset,
    )
}

@Composable
private fun StepKey(state: SpeakerState, step: Int, modifier: Modifier) = RepeatKey(
    (if (step < 0) "\u2212" else "+") + "${abs(step)} ms",
    stringResource(if (step < 0) R.string.sync_less else R.string.sync_more, abs(step)), { state.stepOffset(step) }, modifier,
)

@Composable
private fun ClapDisc(state: SpeakerState, ink: State<Color>, sizes: PlateSizes) =
    Disc(state.clapping, ink, stringResource(if (state.clapping) R.string.sync_stop else R.string.sync_play), state::toggleClaps, sizes)

private const val STEP = 5

/** O teste cego: sem nada para ver, a pessoa bate na placa junto com a palma. Cada toque assenta um grão grande na fileira. */
@Composable
private fun BlindPlate(taps: Int, onTap: (Long) -> Unit, tight: Boolean, modifier: Modifier) {
    val m = Ressoa.material
    val haptic = LocalHapticFeedback.current
    val description = stringResource(R.string.sync_blind_how)
    val left = SpeakerState.BLIND_TAPS - taps
    val count = pluralStringResource(R.plurals.sync_blind_left, left, left)
    Column(
        modifier
            .clearAndSetSemantics {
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
        val style = if (tight) RessoaType.material.titleMedium.upTo(22.dp) else RessoaType.material.headlineSmall
        Text(description, style = style.balanced(), color = m.grain, textAlign = TextAlign.Center)
        BoxWithConstraints(Modifier.padding(vertical = if (tight) 8.dp else 26.dp)) {
            // Os dez cabem em uma linha: quem toca conta quantos faltam.
            val dot = minOf(maxWidth / (SpeakerState.BLIND_TAPS * 1.75f), if (tight) 12.dp else 16.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(dot * if (tight) 0.667f else 0.75f)) {
                repeat(SpeakerState.BLIND_TAPS) { i ->
                    Spacer(
                        Modifier.size(dot).drawBehind {
                            if (i < taps) drawCircle(m.grain)
                            else drawCircle(m.resting, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.6.dp.toPx()))
                        },
                    )
                }
            }
        }
        Text(count, style = if (tight) RessoaType.readout.upTo(20.dp) else RessoaType.readout, color = m.resting)
    }
}
