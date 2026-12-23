package app.ressoa.feature.speaker

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.data.Speaker
import app.ressoa.design.FitText
import app.ressoa.design.HzNumber
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSizes
import app.ressoa.design.PlateToggle
import app.ressoa.design.PlayDisc
import app.ressoa.design.QuietAction
import app.ressoa.design.RepeatKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.StageFrame
import app.ressoa.design.TimbreShape
import app.ressoa.design.isWide
import app.ressoa.design.machined
import app.ressoa.design.upTo
import app.ressoa.engine.WaveKind
import app.ressoa.playback.OutputRoute
import app.ressoa.theory.Pitch

/** Ponto, Treme-caixa e Proteção falam do mesmo relevo: ele fica no lugar, e o que muda é o que está marcado nele e os controles. */
@Composable
internal fun Bench(state: SpeakerState, route: OutputRoute, here: Speaker?, sounding: Boolean) {
    // Com a letra grande, o que não couber nos controles rola: o relevo nunca some.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = if (isWide(maxWidth, maxHeight)) Dp.Unspecified else maxHeight * 0.64f
        StageFrame(stage = { place -> Relief(state, route, here, sounding, place) }) { sizes, _ ->
            Controls(state, route, here, sounding, sizes, Modifier.heightIn(max = room))
        }
    }
}

@Composable
private fun Controls(state: SpeakerState, route: OutputRoute, here: Speaker?, sounding: Boolean, sizes: PlateSizes, modifier: Modifier) {
    AnimatedContent(
        if (state.typingReach) null else state.tab, modifier,
        transitionSpec = {
            val side = if ((targetState?.ordinal ?: 9) > (initialState?.ordinal ?: 9)) 1 else -1
            (slideInHorizontally(tween(200)) { side * it / 6 } + fadeIn(tween(180))) togetherWith
                (slideOutHorizontally(tween(160)) { -side * it / 6 } + fadeOut(tween(90)))
        },
        contentAlignment = Alignment.BottomCenter,
        label = "passo",
    ) { tab ->
        Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = sizes.gap), horizontalAlignment = Alignment.CenterHorizontally) {
            when (tab) {
                SpeakerTab.SHAKE -> ShakeControls(state, here, sounding, sizes)
                SpeakerTab.GUARD -> GuardControls(state, route, sizes)
                null -> ReachPad(state, route, sizes)
                else -> SpotControls(state, here, sizes)
            }
        }
    }
}

// ---- o relevo ----

@Composable
private fun Relief(state: SpeakerState, route: OutputRoute, here: Speaker?, sounding: Boolean, modifier: Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val settings by state.settings.collectAsStateWithLifecycle()
    val saved = remember(here?.curve) { here?.curve?.takeIf { it.size == Tremor.POINTS }?.let { c -> FloatArray(c.size) { c[it].level } } }
    val spot = here?.shakeHz?.toDouble()
    val tab = state.tab
    Column(modifier) {
        val guarded = tab == SpeakerTab.SHAKE && settings.speakerProtection && state.shakeHz(here) < route.guardHz
        ReachLine(state, route, here, guarded)
        val lost = tab == SpeakerTab.SPOT && !state.measuring && spot == null && state.curve == null
        Crossfade(lost, Modifier.weight(1f), tween(260), label = "instrução") { lost ->
            if (lost) {
                PhoneOnSpeaker(Modifier.fillMaxSize())
            } else {
                val guard = route.guardHz.takeIf { tab == SpeakerTab.GUARD && it > 0 && settings.speakerProtection }
                val shown = if (tab == SpeakerTab.SHAKE) state.shakeHz(here) else spot.takeUnless { state.measuring || state.refused }
                val marks = remember(shown, route.lowHz, guard) { ReliefMarks(shown, route.lowHz, guard) }
                val description =
                    if (spot == null) stringResource(R.string.relief_empty) else stringResource(R.string.relief_spot, plainHz(spot, locale))
                val hz = stringResource(R.string.hertz, oneDecimal(state.shakeHz(here), locale))
                val slider = if (tab != SpeakerTab.SHAKE) Modifier else Modifier.semantics {
                    stateDescription = hz
                    progressBarRangeInfo = ProgressBarRangeInfo(Tremor.place(state.shakeHz(here)), 0f..1f)
                    setProgress { state.setShakeHz(Tremor.hzAt(it)); true }
                }
                SandRelief(
                    state, state.curve ?: saved, marks, sounding,
                    Modifier.fillMaxSize().semantics { contentDescription = description }.then(slider),
                    onPick = if (tab == SpeakerTab.SHAKE) state::setShakeHz else null,
                )
            }
        }
    }
}

/** Até onde vai o grave dela e de onde veio esse número. Com [guarded], avisa que a frequência escolhida sai mais baixa. */
@Composable
private fun ReachLine(state: SpeakerState, route: OutputRoute, here: Speaker?, guarded: Boolean) {
    val m = Ressoa.material
    val locale = LocalConfiguration.current.locales[0]
    val low = route.lowHz
    val source = state.reachSource(here, state.announcedHz(route) != null)
    val text = when {
        guarded -> stringResource(R.string.shake_guarded)
        low == null || source == null -> stringResource(R.string.reach_unknown)
        source == ReachSource.ANNOUNCED -> stringResource(R.string.reach_announced, plainHz(low, locale))
        source == ReachSource.MEASURED -> stringResource(R.string.reach_measured, plainHz(low, locale))
        else -> stringResource(R.string.reach_typed, plainHz(low, locale))
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 44.dp).padding(start = 20.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = RessoaType.material.bodyMedium,
            color = if (guarded) m.warning else m.resting,
        )
        // Na proteção, sem saber o grave, a mesma ação já está em uma tecla grande.
        if (!state.typingReach && !state.measuring && !(low == null && state.tab == SpeakerTab.GUARD)) {
            val action = stringResource(if (low == null) R.string.reach_tell else R.string.reach_change)
            QuietAction(action, RessoaIcons.Draw, { state.typingReach = true })
        }
    }
}

// ---- achar o ponto ----

@Composable
private fun ColumnScope.SpotControls(state: SpeakerState, here: Speaker?, sizes: PlateSizes) {
    val m = Ressoa.material
    val english = Ressoa.english
    val locale = LocalConfiguration.current.locales[0]
    val spot = here?.shakeHz?.toDouble()?.takeUnless { state.refused }
    val measuring = state.measuring
    // A cor anda com a varredura a cada quadro, e só quem desenha a lê.
    val ink = remember(m) {
        object : State<Color> {
            override val value get() = if (state.measuring) m.frequency(state.sweep.hz(state.elapsed)) else m.grain
        }
    }
    Column(
        Modifier.weight(1f, fill = false).heightIn(min = sizes.number + sizes.note + 84.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
    ) {
        if (measuring) {
            HzNumber(
                { oneDecimal(state.sweep.hz(state.elapsed), locale) }, { state.sweep.hz(state.elapsed) }, ink, m.resting,
                Modifier.padding(horizontal = 20.dp).clearAndSetSemantics { }, sizes.number,
            )
            val second = state.elapsed > state.sweep.seconds
            Line(
                stringResource(if (state.bumped) R.string.spot_bumped_now else if (second) R.string.spot_second else R.string.spot_first),
                sizes, if (state.bumped) m.warning else m.resting,
            )
            HereKey(ink, state::markHere, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).heightIn(min = 66.dp))
        } else if (spot != null) {
            HzNumber(
                { oneDecimal(spot, locale) }, { spot }, ink, m.resting,
                Modifier.padding(horizontal = 20.dp).semantics { contentDescription = oneDecimal(spot, locale) + " Hz" }, sizes.number,
            )
            Line(Pitch.nearest(spot).label(english), sizes)
            Verdict(state, state.outcome)
        } else {
            Statement(
                stringResource(R.string.spot_title), verdict(state, state.outcome) ?: stringResource(R.string.spot_how),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
    val muted by state.muted.collectAsStateWithLifecycle()
    if (muted) FitText(stringResource(R.string.muted), RessoaType.material.labelLarge, m.warning, Modifier.padding(horizontal = 20.dp))
    DiscRow(sizes) {
        val action = if (measuring) R.string.spot_stop else if (spot != null) R.string.spot_again else R.string.spot_start
        Box(Modifier.weight(1f))
        Disc(measuring, ink, stringResource(action), state::toggleMeasuring, sizes)
        Box(Modifier.weight(1f))
    }
}

/** A frase que fecha a medida. Sem medida nesta visita, diz como fazer outra. */
@Composable
private fun Verdict(state: SpeakerState, outcome: Outcome?) = Text(
    verdict(state, outcome) ?: stringResource(R.string.spot_saved),
    Modifier.padding(horizontal = 20.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
    style = RessoaType.material.bodyLarge, color = Ressoa.material.resting,
)

@Composable
private fun verdict(state: SpeakerState, outcome: Outcome?): String? = when (outcome) {
    null -> null
    Outcome.FOUND -> stringResource(if (state.pastTheSensor) R.string.spot_found_far else R.string.spot_found)
    Outcome.FOUND_BUMPED -> stringResource(R.string.spot_found_bumped)
    Outcome.BY_HAND -> stringResource(R.string.spot_by_hand)
    Outcome.WEAK -> stringResource(R.string.spot_weak)
    Outcome.MOVED -> stringResource(R.string.spot_moved)
    Outcome.DISAGREE -> stringResource(R.string.spot_disagree)
    Outcome.UNCLEAR -> stringResource(R.string.spot_unclear)
    Outcome.NO_SENSOR -> stringResource(R.string.spot_no_sensor)
    Outcome.INTERRUPTED -> stringResource(R.string.spot_interrupted)
}

/** A tecla mais larga do app: a pessoa está olhando para a caixinha, e não para a tela. */
@Composable
private fun HereKey(color: State<Color>, onClick: () -> Unit, modifier: Modifier) {
    val m = Ressoa.material
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val press by animateFloatAsState(if (down) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 1400f), label = "tecla")
    Box(
        modifier
            .graphicsLayer { translationY = press * 2.dp.toPx() }
            .machined(m, pressed = { press }, tint = { color.value })
            .clickable(touch, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        FitText(stringResource(R.string.spot_here), RessoaType.material.headlineMedium.upTo(40.dp), m.onNote, Modifier.padding(12.dp, 8.dp))
    }
}

// ---- treme-caixa ----

@Composable
private fun ColumnScope.ShakeControls(state: SpeakerState, here: Speaker?, sounding: Boolean, sizes: PlateSizes) {
    val m = Ressoa.material
    val english = Ressoa.english
    val locale = LocalConfiguration.current.locales[0]
    val settings by state.settings.collectAsStateWithLifecycle()
    val hz = state.shakeHz(here)
    val ink = animateColorAsState(if (sounding) m.frequency(hz) else m.grain, tween(140), label = "cor da nota")
    val spoken = oneDecimal(hz, locale) + " Hz, " + Pitch.nearest(hz).label(english)
    HzNumber(
        { oneDecimal(hz, locale) }, { hz }, ink, m.resting, Modifier.padding(horizontal = 20.dp).semantics { contentDescription = spoken },
        sizes.number,
    )
    val moved = here?.shakeHz != null && state.isOffTheSpot(here)
    Line(
        when {
            here?.shakeHz == null -> stringResource(R.string.shake_no_spot)
            moved -> Pitch.nearest(hz).label(english)
            else -> stringResource(R.string.shake_on_spot)
        },
        sizes,
    ) {
        val action = Modifier.height(sizes.note)
        if (moved) QuietAction(stringResource(R.string.shake_back), RessoaIcons.Undo, state::backToSpot, action)
        if (moved || here?.shakeHz == null) QuietAction(stringResource(R.string.shake_keep), RessoaIcons.Save, state::keepSpot, action)
    }
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        PlateToggle(
            stringResource(R.string.shake_songs), settings.songsUseSpot, state::setSongsUseSpot,
            detail = stringResource(R.string.shake_songs_detail),
        )
        PlateToggle(
            stringResource(R.string.shake_harmonics), settings.bassHarmonics, state::setHarmonics,
            detail = stringResource(R.string.shake_harmonics_detail), last = true,
        )
    }
    DiscRow(sizes) {
        StepKeys(listOf(-1.0, -0.1), state)
        Disc(sounding, ink, stringResource(if (sounding) R.string.shake_stop else R.string.shake_play), state::toggleShake, sizes)
        StepKeys(listOf(0.1, 1.0), state)
    }
}

@Composable
private fun RowScope.StepKeys(steps: List<Double>, state: SpeakerState) {
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.weight(1f).fillMaxHeight().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        steps.forEach { step ->
            val size = plainHz(kotlin.math.abs(step), locale)
            RepeatKey(
                (if (step < 0) "\u2212" else "+") + size, stringResource(if (step < 0) R.string.shake_less else R.string.shake_more, size),
                { state.stepShake(step) }, Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

// ---- proteção ----

@Composable
private fun ColumnScope.GuardControls(state: SpeakerState, route: OutputRoute, sizes: PlateSizes) {
    val m = Ressoa.material
    val locale = LocalConfiguration.current.locales[0]
    val settings by state.settings.collectAsStateWithLifecycle()
    val on = settings.speakerProtection
    val from = route.guardHz
    val ink = animateColorAsState(if (on) m.grain else m.resting, tween(140), label = "número")
    if (from > 0) {
        HzNumber(
            { plainHz(from, locale) }, { from }, ink, m.resting,
            Modifier.padding(horizontal = 20.dp).semantics { contentDescription = plainHz(from, locale) + " Hz" }, sizes.number,
        )
        Line(stringResource(if (on) R.string.guard_from else R.string.guard_off), sizes, if (on) m.resting else m.warning)
    } else {
        Statement(stringResource(R.string.guard_unknown), stringResource(R.string.guard_unknown_text), Modifier.padding(vertical = 10.dp))
        PlateKey(
            stringResource(R.string.guard_tell), { state.typingReach = true },
            Modifier.padding(bottom = 10.dp).widthIn(min = 220.dp).heightIn(min = 52.dp),
        )
    }
    Column(Modifier.weight(1f, fill = false).heightIn(min = 132.dp).verticalScroll(rememberScrollState())) {
        if (state.askingToUnprotect) {
            Text(
                stringResource(R.string.guard_ask),
                Modifier.padding(horizontal = 20.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = RessoaType.material.bodyLarge, color = m.warning,
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val each = Modifier.weight(1f).heightIn(min = 52.dp)
                PlateKey(stringResource(R.string.guard_keep), { state.answerUnprotect(false) }, each)
                PlateKey(stringResource(R.string.guard_turn_off), { state.answerUnprotect(true) }, each)
            }
        } else {
            PlateToggle(
                stringResource(R.string.guard_toggle), on, state::setProtection, detail = stringResource(R.string.guard_why), last = true,
            )
        }
    }
}

/** O limite digitado, com as teclas onde estavam os controles. */
@Composable
private fun ColumnScope.ReachPad(state: SpeakerState, route: OutputRoute, sizes: PlateSizes) {
    val locale = LocalConfiguration.current.locales[0]
    HzPad(
        route.lowHz, sizes, stringResource(R.string.reach_hint), onCancel = { state.typingReach = false }, onDone = { state.setReach(it) },
        extra = state.announcedHz(route)?.let { stringResource(R.string.reach_reset, plainHz(it, locale)) to { state.setReach(null) } },
    )
}

// ---- peças ----

/** Linha de apoio, logo abaixo do número. */
@Composable
internal fun Line(text: String, sizes: PlateSizes, color: Color = Ressoa.material.resting, end: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp).heightIn(min = sizes.note + 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FitText(text, RessoaType.readout, color, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
        end()
    }
}

@Composable
internal fun DiscRow(sizes: PlateSizes, content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().height(sizes.pads + sizes.gap * 2).padding(horizontal = 16.dp, vertical = sizes.gap),
    verticalAlignment = Alignment.CenterVertically, content = content,
)

@Composable
internal fun Disc(on: Boolean, color: State<Color>, description: String, onToggle: () -> Unit, sizes: PlateSizes) =
    PlayDisc(on, remember { TimbreShape.of(WaveKind.SINE) }, color, description, onToggle, Modifier.padding(horizontal = 12.dp), sizes.pads)
