package app.ressoa.feature.create

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.ressoa.design.FitText
import app.ressoa.design.Piano
import app.ressoa.design.PianoMap
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSizes
import app.ressoa.design.PlayDisc
import app.ressoa.design.QuietAction
import app.ressoa.design.RepeatKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.TimbreShape
import app.ressoa.design.choiceRow
import app.ressoa.design.noteName
import app.ressoa.design.readFrom
import app.ressoa.design.rememberPianoState
import app.ressoa.design.upTo
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.WaveKind
import app.ressoa.playback.SoundHub
import app.ressoa.theory.Pitch
import app.ressoa.visual.android.rememberStageIsland
import app.ressoa.visual.android.stageIsland
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import app.ressoa.theory.Role as SongRole

/** Uma das quatro: a frequência pedida e a nota mais próxima dela. */
class Pick(val hz: Double) {
    constructor(midi: Int) : this(Pitch.midiToHz(midi))

    val near = Pitch.nearest(hz)
    val midi: Int get() = near.midi
}

/** A escolha das quatro notas que abrem a melodia, por tecla ou por frequência. */
@Stable
class NotePicker(private val hub: SoundHub, private val scope: CoroutineScope, start: List<Int>) {
    val picks = mutableStateListOf<Pick?>().apply { repeat(COUNT) { add(start.getOrNull(it)?.let(::Pick)) } }

    /** A casa que a próxima tecla preenche. */
    var slot by mutableIntStateOf(picks.indexOf(null).coerceAtLeast(0))
        private set

    /** Os algarismos no lugar do piano. */
    var typing by mutableStateOf(false)
        private set

    /** O que está sendo digitado na casa atual, ainda sem valer. */
    var typed by mutableStateOf("")
        private set

    /** A casa que soa agora, na escuta das quatro. */
    var sounding by mutableIntStateOf(-1)
        private set

    val notes: List<Int>? get() = picks.mapNotNull { it?.midi }.takeIf { it.size == COUNT }

    /** A nota que o dedo faz soar e a casa que ele preencheu. */
    private class Held(val note: Int, val slot: Int)
    private val held = HashMap<Long, Held>()
    private var tour: Job? = null

    init {
        hub.bank.assign(hub.engine, LiveNotes.FIRST_CHANNEL, SongRole.MELODY, TIMBRE)
    }

    fun select(index: Int) {
        commit()
        slot = index
        picks[index]?.let { ring(it.hz) }
    }

    fun type(on: Boolean) {
        commit()
        typing = on
    }

    fun press(finger: Long, midi: Int, force: Float) {
        stop()
        held[finger] = Held(sound(Pitch.midiToHz(midi), force), slot)
        picks[slot] = Pick(midi)
        advance()
    }

    /** O dedo escorregou: a nota escolhida é a de onde ele parar. */
    fun slide(finger: Long, midi: Int, force: Float) {
        val slot = held[finger]?.slot ?: return
        release(finger)
        held[finger] = Held(sound(Pitch.midiToHz(midi), force), slot)
        picks[slot] = Pick(midi)
    }

    fun release(finger: Long) {
        held.remove(finger)?.let { hub.engine.live.release(it.note) }
    }

    fun digit(c: Char) {
        val comma = '.'
        val next = when {
            c == comma -> if (comma in typed) return else typed.ifEmpty { "0" } + comma
            comma in typed && typed.substringAfter(comma).length >= 2 -> return
            typed == "0" -> c.toString()
            else -> typed + c
        }
        if (next.toDouble() <= MAX_HZ) typed = next
    }

    fun erase() {
        if (typed.isEmpty()) picks[slot] = null else typed = typed.dropLast(1)
    }

    /** O número digitado passa a valer, soa e a vez é da próxima casa. */
    fun next() {
        val hz = value ?: return advance()
        commit()
        ring(hz)
        advance()
    }

    /** Nulo sem nada digitado ou abaixo do que se ouve como nota. */
    val value: Double? get() = typed.toDoubleOrNull()?.takeIf { it in MIN_HZ..MAX_HZ }

    private fun commit() {
        value?.let { picks[slot] = Pick(it) }
        typed = ""
    }

    /** Vai para a próxima vazia; com todas cheias, para a seguinte. */
    private fun advance() {
        slot = (1..COUNT).map { (slot + it) % COUNT }.let { around -> around.firstOrNull { picks[it] == null } ?: around.first() }
    }

    /** Toca as quatro, uma depois da outra. */
    fun hear() {
        val was = sounding >= 0
        stop()
        if (was) return
        commit()
        tour = scope.launch {
            for (i in picks.indices) {
                val pick = picks[i] ?: continue
                sounding = i
                val note = sound(pick.hz, 0.8f)
                delay(STEP_MS)
                hub.engine.live.release(note)
            }
            sounding = -1
        }
    }

    private fun ring(hz: Double) {
        stop()
        tour = scope.launch {
            val note = sound(hz, 0.8f)
            delay(STEP_MS)
            hub.engine.live.release(note)
        }
    }

    private fun stop() {
        tour?.cancel()
        sounding = -1
        hub.engine.live.releaseAll()
    }

    internal fun hush() {
        stop()
        held.clear()
    }

    private fun sound(hz: Double, force: Float): Int = hub.note(Pitch.hzToMidi(hz).toFloat(), force)

    companion object {
        const val COUNT = 4
        const val MIN_HZ = 16.0
        const val MAX_HZ = 12_500.0
        private const val TIMBRE = "mallet"
        private const val STEP_MS = 420L
    }
}

/** Ocupa o lugar dos controles: as quatro casas no lugar do título e, embaixo, o piano ou os algarismos. */
@Composable
internal fun PickerControls(picker: NotePicker, sizes: PlateSizes, panel: Modifier, onClose: () -> Unit, onCompose: () -> Unit) {
    val m = Ressoa.material
    val locale = LocalConfiguration.current.locales[0]
    val piano = rememberPianoState()
    val color by rememberUpdatedState(picker.picks.getOrNull(picker.sounding)?.let { m.frequency(it.hz) } ?: m.grain)
    val glow = animateColorAsState(color, tween(140), label = "cor da nota")
    val focus = remember { FocusRequester() }
    BackHandler(onBack = onClose)
    LaunchedEffect(picker.typing) { focus.requestFocus() }
    Column(
        Modifier.focusRequester(focus).focusable().onKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
            val c = event.utf16CodePoint.toChar()
            when {
                event.key == Key.Spacebar -> picker.hear()
                picker.typing && c in '0'..'9' -> picker.digit(c)
                picker.typing && (c == '.' || c == ',') -> picker.digit('.')
                picker.typing && event.key == Key.Backspace -> picker.erase()
                picker.typing && event.key == Key.Enter -> picker.next()
                event.key == Key.Escape -> onClose()
                else -> return@onKeyEvent false
            }
            true
        },
    ) {
        Slots(picker, locale)
        Column(panel.weight(1f, fill = false)) {
            SupportRow(
                hint(picker, locale), sizes, alert = picker.typed.isNotEmpty() && picker.value == null, live = true,
            ) { modifier, bare ->
                val label = stringResource(if (picker.typing) R.string.notes_piano else R.string.notes_type)
                QuietAction(
                    label, if (picker.typing) RessoaIcons.Notes else RessoaIcons.Frequency, { picker.type(!picker.typing) }, modifier, bare,
                )
            }
            // Em tela baixa, cede altura para as teclas de baixo continuarem inteiras.
            val body = Modifier.fillMaxWidth().weight(1f, fill = false).height(196.dp)
            if (picker.typing) {
                Digits(picker, locale, sizes.short, body.padding(start = 16.dp, end = 16.dp, top = 10.dp))
            } else {
                Column(body.padding(top = 10.dp)) {
                    val chosen = picker.picks.mapNotNullTo(HashSet()) { it?.midi }
                    PianoMap(
                        piano, { glow.value }, stringResource(R.string.four_notes_map), Modifier.padding(horizontal = 20.dp),
                        lit = { if (it in chosen) 1f else 0f },
                    )
                    val now = picker.picks.getOrNull(picker.sounding)?.midi
                    Piano(
                        piano, picker::press, { finger, _ -> picker.release(finger) }, Modifier.padding(top = 8.dp).weight(1f),
                        onSlide = { finger, _, to, force -> picker.slide(finger, to, force) }, lit = { if (it == now) 1f else 0f },
                        hints = chosen, names = true,
                    )
                }
            }
            SideKeys(
                sizes,
                left = { side ->
                    PlateKey(stringResource(R.string.compose), onCompose, side, icon = RessoaIcons.Create, enabled = picker.notes != null)
                },
                disc = { modifier, size ->
                    val on = picker.sounding >= 0
                    PlayDisc(
                        on, remember { TimbreShape.of(WaveKind.SINE) }, glow,
                        stringResource(if (on) R.string.pause else R.string.notes_hear),
                        picker::hear, modifier, size,
                    )
                },
                right = { side -> PlateKey(stringResource(R.string.create_close), onClose, side, icon = RessoaIcons.Close) },
                // Com uma tecla só de cada lado, o disco pode ceder altura para o piano e os algarismos.
                size = if (sizes.short) 56.dp else sizes.pads, key = maxOf(40.dp, (sizes.pads - 8.dp) / 2),
            )
        }
    }
}

/** O que falta fazer ou, com um número na casa, de que nota ele fica perto. */
@Composable
private fun hint(picker: NotePicker, locale: Locale): String {
    val pick = picker.value?.let(::Pick) ?: picker.picks[picker.slot].takeIf { picker.typing && picker.typed.isEmpty() }
    return when {
        picker.typed.isNotEmpty() && pick == null -> stringResource(R.string.notes_too_low)
        pick != null -> stringResource(R.string.notes_near, formatHz(pick.hz, locale), pick.near.label(Ressoa.english))
        picker.typing -> stringResource(R.string.notes_hint_type)
        picker.notes != null -> stringResource(R.string.notes_ready)
        else -> stringResource(R.string.notes_hint_keys)
    }
}

@Composable
private fun Slots(picker: NotePicker, locale: Locale) {
    val m = Ressoa.material
    val english = Ressoa.english
    val island = rememberStageIsland()
    val group = stringResource(R.string.notes_title)
    val density = LocalDensity.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).stageIsland(island).choiceRow(group),
        Arrangement.spacedBy(8.dp),
    ) {
        LaunchedEffect(density) { island.resize(with(density) { 4000.dp.toPx() }) }
        picker.picks.forEachIndexed { i, saved ->
            val on = i == picker.slot
            val typed = picker.typed.takeIf { on && it.isNotEmpty() }
            val pick = if (typed != null) picker.value?.let(::Pick) else saved
            val name = pick?.let { Pitch.name(it.midi, english) }
            val hz = typed?.replace('.', comma(locale)) ?: pick?.let { formatHz(it.hz, locale) }
            val spoken = when (pick) {
                null -> stringResource(R.string.notes_slot_empty, i + 1)
                else -> stringResource(R.string.notes_slot, i + 1, name!!, hz!!)
            }
            Column(
                Modifier
                    .weight(1f)
                    .then(if (i == 0) Modifier.readFrom() else Modifier)
                    .drawBehind {
                        val y = size.height - 1.5.dp.toPx()
                        drawLine(
                            if (on) m.grain else m.outline, Offset(0f, y), Offset(size.width, y), if (on) 3.dp.toPx() else 1.dp.toPx(),
                            StrokeCap.Round,
                        )
                    }
                    .selectable(
                        on, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton,
                    ) { picker.select(i) }
                    .clearAndSetSemantics { contentDescription = spoken }
                    .heightIn(min = 64.dp)
                    .padding(bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                // A cor chega quando a nota soa; antes disso, o nome espera na cor do grão.
                val ink = if (pick == null) m.resting else if (picker.sounding == i) m.frequency(pick.hz) else m.grain
                FitText(noteName(name ?: "${i + 1}"), RessoaType.material.headlineMedium.upTo(34.dp), ink, align = TextAlign.Center)
                FitText(
                    hz?.let { stringResource(R.string.notes_hz, it) } ?: " ", RessoaType.tiny.upTo(16.dp), m.resting,
                    align = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Algarismos como os de um telefone; à direita, apagar e passar para a próxima. Deitado, eles cabem em duas fileiras, como na linha de
 * cima de um teclado, e o resto fica embaixo.
 */
@Composable
private fun Digits(picker: NotePicker, locale: Locale, short: Boolean, modifier: Modifier) {
    val comma = comma(locale)
    val gap = Arrangement.spacedBy(if (short) 6.dp else 8.dp)
    val digit: @Composable (Char, Modifier) -> Unit = { c, place ->
        RepeatKey(
            c.toString(), c.toString(), { picker.digit(if (c == comma) '.' else c) }, place.fillMaxHeight(), RessoaType.material.titleLarge,
        )
    }
    val erase: @Composable (Modifier) -> Unit = {
        RepeatKey("", stringResource(R.string.notes_erase), picker::erase, it, icon = RessoaIcons.Backspace)
    }
    val next: @Composable (Modifier) -> Unit = {
        PlateKey(stringResource(R.string.notes_next), picker::next, it, icon = RessoaIcons.Check)
    }
    if (short) {
        Column(modifier, gap) {
            for (row in listOf("12345", "67890")) Row(Modifier.weight(1f), gap) { for (c in row) digit(c, Modifier.weight(1f)) }
            Row(Modifier.weight(1f), gap) {
                digit(comma, Modifier.weight(1f))
                erase(Modifier.weight(1f).fillMaxHeight())
                next(Modifier.weight(3f).fillMaxHeight())
            }
        }
        return
    }
    Row(modifier, gap) {
        Column(Modifier.weight(3f), gap) {
            for (row in listOf("123", "456", "789", "$comma" + "0")) {
                // O zero ocupa duas casas, como nas calculadoras.
                Row(Modifier.weight(1f), gap) { for (c in row) digit(c, if (c == '0') Modifier.weight(2.06f) else Modifier.weight(1f)) }
            }
        }
        Column(Modifier.weight(1.3f), gap) {
            erase(Modifier.weight(1f).fillMaxWidth())
            next(Modifier.weight(1f).fillMaxWidth())
        }
    }
}

private fun comma(locale: Locale): Char = DecimalFormatSymbols.getInstance(locale).decimalSeparator

/** Sem casas que não dizem nada: 440, 261,63. */
internal fun formatHz(hz: Double, locale: Locale): String =
    DecimalFormat(if (hz >= 1000) "0.#" else "0.##", DecimalFormatSymbols.getInstance(locale)).format(hz)
