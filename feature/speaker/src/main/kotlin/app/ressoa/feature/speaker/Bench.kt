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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.text.AnnotatedString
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
import app.ressoa.design.ReadBack
import app.ressoa.design.RepeatKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.SnugText
import app.ressoa.design.StageFrame
import app.ressoa.design.TimbreShape
import app.ressoa.design.isWide
import app.ressoa.design.machined
import app.ressoa.design.noteName
import app.ressoa.design.plateScroll
import app.ressoa.design.readFrom
import app.ressoa.design.rememberReadBack
import app.ressoa.design.upTo
import app.ressoa.engine.WaveKind
import app.ressoa.playback.OutputRoute
import app.ressoa.theory.Pitch

/**
 * Ponto, Treme-caixa e Proteção falam do mesmo relevo: ele fica no lugar, e o que muda é o que está marcado nele e os controles. Só em
 * uma tira de tela dividida ele sai, e os controles ficam com tudo.
 */
@Composable
internal fun Bench(state: SpeakerState, route: OutputRoute, here: Speaker?, sounding: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = isWide(maxWidth, maxHeight)
        val bare = !wide && maxHeight < 160.dp + 100.dp * LocalDensity.current.fontScale
        // Com a letra grande, o que não couber nos controles rola: o relevo continua à vista.
        val room = if (wide) Modifier else if (bare) Modifier.fillMaxHeight() else Modifier.heightIn(max = maxHeight * 0.64f)
        // Quem abriu as teclas do número sai da tela enquanto elas estão nela: o caminho de volta fica aqui. Trocar de aba também fecha
        // as teclas, mas aí a leitura fica na aba.
        val typed = key(state.tab) { rememberReadBack(state.typingReach) }
        StageFrame(stage = { place -> if (!bare) Relief(state, route, here, sounding, typed, place) }, fitsLow = true) { sizes, _ ->
            Controls(state, route, here, sounding, sizes, bare, typed, room)
        }
    }
}

@Composable
private fun Controls(
    state: SpeakerState, route: OutputRoute, here: Speaker?, sounding: Boolean, sizes: PlateSizes, bare: Boolean, typed: ReadBack,
    modifier: Modifier,
) {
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
        val room = when {
            bare -> Modifier.fillMaxHeight()
            sizes.low -> Modifier
            else -> Modifier.padding(top = 8.dp, bottom = sizes.gap)
        }
        Column(Modifier.fillMaxWidth().then(room), horizontalAlignment = Alignment.CenterHorizontally) {
            // Sem o relevo, a linha que ficava em cima dele vai para junto do que se lê.
            val reach: @Composable () -> Unit = { if (bare) ReachLine(state, route, here, typed) }
            when (tab) {
                SpeakerTab.SHAKE -> ShakeControls(state, here, sounding, sizes, bare, reach)
                SpeakerTab.GUARD -> GuardControls(state, route, sizes, bare, typed, reach)
                null -> ReachPad(state, route, sizes)
                else -> SpotControls(state, here, sizes, bare, reach)
            }
        }
    }
}

// ---- o relevo ----

@Composable
private fun Relief(state: SpeakerState, route: OutputRoute, here: Speaker?, sounding: Boolean, typed: ReadBack, modifier: Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val settings by state.settings.collectAsStateWithLifecycle()
    val saved = remember(here?.curve) { here?.curve?.takeIf { it.size == Tremor.POINTS }?.let { c -> FloatArray(c.size) { c[it].level } } }
    val spot = here?.shakeHz?.toDouble()
    val tab = state.tab
    Column(modifier) {
        ReachLine(state, route, here, typed)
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

/** Até onde vai o grave dela e de onde veio esse número. No treme-caixa, avisa se a frequência escolhida sai mais baixa. */
@Composable
private fun ReachLine(state: SpeakerState, route: OutputRoute, here: Speaker?, typed: ReadBack) {
    val m = Ressoa.material
    val settings by state.settings.collectAsStateWithLifecycle()
    val guarded = state.tab == SpeakerTab.SHAKE && settings.speakerProtection && state.shakeHz(here) < route.guardHz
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
    Roomy(
        120.dp, Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 44.dp).padding(start = 20.dp, end = 12.dp),
    ) { roomy ->
        Text(
            text, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = RessoaType.material.bodyMedium,
            color = if (guarded) m.warning else m.resting,
        )
        // Na proteção, sem saber o grave, a mesma ação já está em uma tecla grande.
        if (!state.typingReach && !state.measuring && !(low == null && state.tab == SpeakerTab.GUARD)) {
            val action = stringResource(if (low == null) R.string.reach_tell else R.string.reach_change)
            QuietAction(action, RessoaIcons.Draw, { state.typingReach = true }, Modifier.readFrom(typed), bare = !roomy)
        }
    }
}

// ---- achar o ponto ----

@Composable
private fun ColumnScope.SpotControls(
    state: SpeakerState, here: Speaker?, sizes: PlateSizes, bare: Boolean, reach: @Composable () -> Unit,
) {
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
    // A tecla fica fora do que rola: ela tem de estar inteira, por mais baixa que a janela seja.
    val key = measuring && !sizes.low
    Column(
        Modifier.weight(1f, fill = bare).heightIn(min = sizes.number + sizes.note + if (key) 6.dp else 84.dp).plateScroll(),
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
        } else if (spot != null) {
            HzNumber(
                { oneDecimal(spot, locale) }, { spot }, ink, m.resting,
                Modifier.padding(horizontal = 20.dp).semantics { contentDescription = oneDecimal(spot, locale) + " Hz" }, sizes.number,
            )
            Line(noteName(Pitch.nearest(spot).label(english)), sizes)
            Verdict(state, state.outcome)
            reach()
        } else {
            Statement(
                stringResource(R.string.spot_title), verdict(state, state.outcome) ?: stringResource(R.string.spot_how),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, sizes.low,
            )
            reach()
        }
    }
    if (key) HereKey(ink, state::markHere, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).height(66.dp))
    val muted by state.muted.collectAsStateWithLifecycle()
    if (muted) FitText(stringResource(R.string.muted), RessoaType.material.labelLarge, m.warning, Modifier.padding(horizontal = 20.dp))
    DiscRow(sizes) {
        val action = stringResource(if (measuring) R.string.spot_stop else if (spot != null) R.string.spot_again else R.string.spot_start)
        // Em uma tira, "É aqui!" fica ao lado do disco, sempre à mão, e o disco já começa no canto para não sair de baixo do dedo.
        if (!sizes.low) Box(Modifier.weight(1f))
        Disc(measuring, ink, action, state::toggleMeasuring, sizes)
        when {
            !sizes.low -> Box(Modifier.weight(1f))
            measuring -> HereKey(ink, state::markHere, Modifier.weight(1f).height(54.dp))
            else -> FitText(action, RessoaType.readout.upTo(24.dp), m.resting, Modifier.weight(1f).clearAndSetSemantics { })
        }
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
private fun ColumnScope.ShakeControls(
    state: SpeakerState, here: Speaker?, sounding: Boolean, sizes: PlateSizes, bare: Boolean, reach: @Composable () -> Unit,
) {
    val m = Ressoa.material
    val english = Ressoa.english
    val locale = LocalConfiguration.current.locales[0]
    val settings by state.settings.collectAsStateWithLifecycle()
    val hz = state.shakeHz(here)
    val ink = animateColorAsState(if (sounding) m.frequency(hz) else m.grain, tween(140), label = "cor da nota")
    val spoken = oneDecimal(hz, locale) + " Hz, " + Pitch.nearest(hz).label(english)
    val moved = here?.shakeHz != null && state.isOffTheSpot(here)
    Reading(sizes, bare, {
        HzNumber(
            { oneDecimal(hz, locale) }, { hz }, ink, m.resting,
            Modifier.padding(horizontal = 20.dp).semantics { contentDescription = spoken }, sizes.number,
        )
        val actions = @Composable { roomy: Boolean ->
            val action = Modifier.height(sizes.note)
            if (moved) QuietAction(stringResource(R.string.shake_back), RessoaIcons.Undo, state::backToSpot, action, !roomy)
            if (moved || here?.shakeHz == null) {
                QuietAction(stringResource(R.string.shake_keep), RessoaIcons.Save, state::keepSpot, action, !roomy)
            }
        }
        if (moved) Line(noteName(Pitch.nearest(hz).label(english)), sizes, actions)
        else Line(stringResource(if (here?.shakeHz == null) R.string.shake_no_spot else R.string.shake_on_spot), sizes, end = actions)
        reach()
    }) {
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
        val now = { oneDecimal(state.shakeHz(here), locale) + " Hz" }
        StepKeys(listOf(-1.0, -0.1), state, sizes.low, now)
        Disc(sounding, ink, stringResource(if (sounding) R.string.shake_stop else R.string.shake_play), state::toggleShake, sizes)
        StepKeys(listOf(0.1, 1.0), state, sizes.low, now)
    }
}

@Composable
private fun RowScope.StepKeys(steps: List<Double>, state: SpeakerState, low: Boolean, now: () -> String) {
    val locale = LocalConfiguration.current.locales[0]
    val height = Modifier.fillMaxHeight().padding(vertical = if (low) 4.dp else 14.dp)
    Row(Modifier.weight(1f).then(height), horizontalArrangement = Arrangement.spacedBy(if (low) 4.dp else 8.dp)) {
        steps.forEach { step ->
            val size = plainHz(kotlin.math.abs(step), locale)
            RepeatKey(
                (if (step < 0) "\u2212" else "+") + size, stringResource(if (step < 0) R.string.shake_less else R.string.shake_more, size),
                { state.stepShake(step) }, Modifier.weight(1f).fillMaxHeight(), result = now,
            )
        }
    }
}

// ---- proteção ----

@Composable
private fun ColumnScope.GuardControls(
    state: SpeakerState, route: OutputRoute, sizes: PlateSizes, bare: Boolean, typed: ReadBack, reach: @Composable () -> Unit,
) {
    val m = Ressoa.material
    val locale = LocalConfiguration.current.locales[0]
    val settings by state.settings.collectAsStateWithLifecycle()
    val on = settings.speakerProtection
    val from = route.guardHz
    val asked = rememberReadBack(state.askingToUnprotect)
    val ink = animateColorAsState(if (on) m.grain else m.resting, tween(140), label = "número")
    val reading: @Composable ColumnScope.() -> Unit = {
        when {
            // Em uma tira só cabe a pergunta, que espera a resposta.
            sizes.low && state.askingToUnprotect -> Unit
            route.lowHz != null -> {
                HzNumber(
                    { plainHz(from, locale) }, { from }, ink, m.resting,
                    Modifier.padding(horizontal = 20.dp).semantics { contentDescription = plainHz(from, locale) + " Hz" }, sizes.number,
                )
                Line(stringResource(if (on) R.string.guard_from else R.string.guard_off), sizes, if (on) m.resting else m.warning)
            }
            else -> {
                Statement(
                    stringResource(R.string.guard_unknown),
                    if (on) stringResource(R.string.guard_unknown_text, plainHz(from, locale)) else stringResource(R.string.guard_off),
                    Modifier.padding(vertical = if (sizes.low) 2.dp else 10.dp), sizes.low,
                )
                PlateKey(
                    stringResource(R.string.guard_tell), { state.typingReach = true },
                    Modifier.padding(bottom = 10.dp).widthIn(min = 220.dp).heightIn(min = 52.dp).align(Alignment.CenterHorizontally)
                        .readFrom(typed),
                )
            }
        }
        if (!state.askingToUnprotect) reach()
    }
    Reading(sizes, bare, reading, least = 132.dp) {
        if (state.askingToUnprotect) {
            Text(
                stringResource(R.string.guard_ask),
                Modifier.padding(horizontal = 20.dp, vertical = 10.dp).readFrom(), style = RessoaType.material.bodyLarge, color = m.warning,
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val each = Modifier.weight(1f).heightIn(min = 52.dp)
                PlateKey(stringResource(R.string.guard_keep), { state.answerUnprotect(false) }, each)
                PlateKey(stringResource(R.string.guard_turn_off), { state.answerUnprotect(true) }, each)
            }
        } else {
            PlateToggle(
                stringResource(R.string.guard_toggle), on, state::setProtection, Modifier.readFrom(asked),
                detail = stringResource(R.string.guard_why), last = true,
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

/** O número e o que vem embaixo dele. Só [more] rola; em uma tira rola tudo, porque o número sozinho já ocuparia o lugar inteiro. */
@Composable
private fun ColumnScope.Reading(
    sizes: PlateSizes, bare: Boolean, reading: @Composable ColumnScope.() -> Unit, least: Dp = 0.dp,
    more: @Composable ColumnScope.() -> Unit,
) {
    val roll = rememberScrollState()
    if (!sizes.low) reading()
    Column(Modifier.weight(1f, fill = bare).heightIn(min = if (sizes.low) 0.dp else least).plateScroll(roll)) {
        if (sizes.low) reading()
        more()
    }
}

/** Uma linha com texto e ações. Com menos de [least] de largura, medida na letra normal, as ações ficam só com o desenho. */
@Composable
private fun Roomy(least: Dp, modifier: Modifier, content: @Composable RowScope.(roomy: Boolean) -> Unit) =
    BoxWithConstraints(modifier, Alignment.CenterStart) {
        val roomy = maxWidth >= least * LocalDensity.current.fontScale
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { content(roomy) }
    }

/** Linha de apoio, logo abaixo do número. */
@Composable
internal fun Line(text: String, sizes: PlateSizes, color: Color = Ressoa.material.resting, end: @Composable (roomy: Boolean) -> Unit = {}) =
    Line(sizes, end) { SnugText(text, RessoaType.readoutCuts, color, it) }

/** A mesma linha com o nome de uma nota, que cabe sempre em uma linha só. */
@Composable
internal fun Line(note: AnnotatedString, sizes: PlateSizes, end: @Composable (roomy: Boolean) -> Unit = {}) =
    Line(sizes, end) { FitText(note, RessoaType.readoutCuts.first(), Ressoa.material.resting, it) }

@Composable
private fun Line(sizes: PlateSizes, end: @Composable (roomy: Boolean) -> Unit, text: @Composable (Modifier) -> Unit) =
    Roomy(174.dp, Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp).heightIn(min = sizes.note + 6.dp)) { roomy ->
        text(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
        end(roomy)
    }

@Composable
internal fun DiscRow(sizes: PlateSizes, content: @Composable RowScope.() -> Unit) = Row(
    if (sizes.low) Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp, vertical = 2.dp)
    else Modifier.fillMaxWidth().height(sizes.pads + sizes.gap * 2).padding(horizontal = 16.dp, vertical = sizes.gap),
    verticalAlignment = Alignment.CenterVertically, content = content,
)

@Composable
internal fun Disc(on: Boolean, color: State<Color>, description: String, onToggle: () -> Unit, sizes: PlateSizes) = PlayDisc(
    on, remember { TimbreShape.of(WaveKind.SINE) }, color, description, onToggle,
    Modifier.padding(horizontal = if (sizes.low) 8.dp else 12.dp), if (sizes.low) 56.dp else sizes.pads,
)
