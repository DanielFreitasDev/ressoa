package app.ressoa.feature.frequency

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.ressoa.data.Drawing
import app.ressoa.data.FavoriteTone
import app.ressoa.data.FrequencyStand
import app.ressoa.data.RessoaData
import app.ressoa.data.Settings
import app.ressoa.engine.Motion
import app.ressoa.engine.SweepMode
import app.ressoa.engine.ToneParam
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.engine.factory.ToyNote
import app.ressoa.engine.toys.Toy
import app.ressoa.engine.toys.Toys
import app.ressoa.playback.OutputRoute
import app.ressoa.playback.RouteHint
import app.ressoa.playback.SoundHub
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** O que a faixa acima da roda mostra. */
enum class Panel { WAVE, MIX, MOTION, TOYS }

enum class MotionKind { SWEEP, PULSE, VIBRATO, SWING }

/** Ponta da varredura que a roda está mudando. */
enum class SweepEnd { FROM, TO }

/** Tudo o que a tela Frequência mostra e muda. O motor recebe cada mudança na hora. */
@Stable
class FrequencyState(private val hub: SoundHub, private val data: RessoaData, private val scope: CoroutineScope) {
    var tone by mutableStateOf(hub.engine.tone.value)
        private set

    /** Qual das até 4 ondas os controles mudam. */
    var selected by mutableIntStateOf(0)
        private set

    var panel by mutableStateOf(Panel.WAVE)

    /** A brincadeira que está no lugar das ondas, ou nulo. As ondas esperam como estavam. */
    var toy by mutableStateOf<Toy?>(null)
        private set
    private var toyHz by mutableDoubleStateOf(0.0)

    /** Movimento cujos ajustes estão ao lado do botão de tocar. */
    var tuned by mutableStateOf<MotionKind?>(null)
        private set

    var sweepEnd by mutableStateOf(SweepEnd.FROM)

    /** Palco virou prancheta para desenhar a onda. */
    var drawing by mutableStateOf(false)
        private set

    /** Ondas desenhadas e guardadas com nome. */
    val drawings: StateFlow<List<Drawing>> = data.drawings.observe().stateIn(scope, SharingStarted.Lazily, emptyList())

    /** O som que o widget e o botão das Configurações rápidas tocam. */
    val favorite: StateFlow<FavoriteTone?> = data.preferences.settings.map { it.favoriteTone }.stateIn(scope, SharingStarted.Lazily, null)

    val route: StateFlow<OutputRoute> get() = hub.route
    val muted: StateFlow<Boolean> get() = hub.muted

    /** A proteção da caixinha está ligada: só com ela o aviso pode dizer que o volume baixou. */
    val guarded: StateFlow<Boolean> = data.preferences.settings.map { it.speakerProtection }.stateIn(scope, SharingStarted.Lazily, true)
    val playing get() = hub.tonePlaying
    val voice: ToneVoice get() = tone.voices[selected.coerceIn(tone.voices.indices)]

    /** Ajustes de cada movimento, guardados enquanto ele está desligado. */
    private var remembered = Motion(
        sweep = Motion.Sweep(30.0, 200.0, 8f),
        pulse = Motion.Pulse(4f, 0.9f),
        vibrato = Motion.Vibrato(5.5f, 0.5f),
        swing = Motion.Swing(3f, 7f),
    )

    /** O som que a pessoa montava quando o widget ou o botão das Configurações rápidas pôs a favorita no lugar dele, ou nulo. */
    var waiting by mutableStateOf<ToneSettings?>(null)
        private set
    private var recalled: ToneSettings? = null

    /** O que vai ao disco. O som é o desta área, e não o do motor: a tela Caixinha toma o motor emprestado para medir. */
    private val look get() = (waiting ?: tone) to FrequencyStand(panel.name, toy?.id, if (toy == null) 0.0 else toyHz)
    private var kept = look
    private var restored = false

    init {
        @OptIn(FlowPreview::class)
        scope.launch { snapshotFlow { look }.drop(1).debounce(800).collect { flush() } }
    }

    /** Guarda já a tela, sem esperar a mão parar: depois que a pessoa sai, o Android pode encerrar o app sem aviso. */
    fun flush() {
        if (look == kept) return
        kept = look
        val (last, stand) = look
        scope.launch { data.preferences.update { it.copy(lastTone = last, frequencyStand = stand) } }
    }

    /** Volta, uma vez, à tela que ficou no disco. Ele responde um instante depois: quem já mexeu em algo fica com o que escolheu. */
    fun restore(last: Settings) {
        if (restored) return
        restored = true
        if (look != kept) return
        apply(last.lastTone)
        tuned = MotionKind.entries.firstOrNull { tone.motion.has(it) }
        val stand = last.frequencyStand
        panel = Panel.entries.firstOrNull { it.name == stand.panel } ?: panel
        stand.toy?.let { Toys[it] }?.let { put(it, stand.toyHz) }
        kept = look
    }

    /** Troca para um som guardado, como a favorita que o widget pediu. O que estava na tela espera em [waiting]. */
    fun recall(saved: ToneSettings) {
        // Pedir de novo a favorita que já está na tela não pode pôr ela no lugar do que espera.
        if (saved != tone && (waiting == null || tone != recalled)) waiting = tone
        recalled = saved
        selected = 0
        apply(saved)
    }

    /** Devolve à tela o som que esperava. */
    fun giveBack() {
        val mine = waiting ?: return
        waiting = null
        selected = 0
        apply(mine)
    }

    /** O mesmo, só se ninguém mexeu na favorita desde que ela entrou. */
    fun giveBackIfUntouched() {
        if (tone == recalled) giveBack()
    }

    private val editsSweep get() = toy == null && panel == Panel.MOTION && tuned == MotionKind.SWEEP && tone.motion.sweep != null

    /** A altura que dá cor ao que se ouve. */
    val mainHz: Double get() = if (toy != null) toyHz else voice.hz

    /** A brincadeira na altura em que ela está, pronta para virar nota. */
    val toyNote: ToyNote? get() = toy?.let { ToyNote(it.id, toyHz) }

    /** Frequência que o número e a roda mostram e mudam. */
    val shownHz: Double
        get() {
            val sweep = tone.motion.sweep
            return if (!editsSweep || sweep == null) mainHz else if (sweepEnd == SweepEnd.FROM) sweep.fromHz else sweep.toHz
        }

    /** Instante do último ajuste de altura, no relógio dos quadros. */
    var touchedAt = 0L
        private set

    /** O som está mudando de altura sozinho: o número acompanha o que se ouve. */
    val wanders: Boolean get() = toy == null && (tone.motion.sweep != null || tone.motion.swing != null)

    fun soundingHz(): Double = hub.engine.toneHz

    /** O que atrapalha ouvir este som por esta saída. Com varredura, vale a ponta mais aguda. */
    fun hint(route: OutputRoute): RouteHint? {
        toy?.let { return if (it.pure) route.hint(toyHz) else null }
        val sweep = tone.motion.sweep
        val hints = tone.voices.filter { it.gain > 0f }.map { voice ->
            val hint = route.hint(if (sweep != null) maxOf(sweep.fromHz, sweep.toHz) else voice.hz)
            // Onda com muitos harmônicos se ouve no celular mesmo com a nota grave demais para ele.
            hint.takeUnless { it == RouteHint.PHONE_TOO_LOW && voice.wave != WaveKind.SINE && voice.wave != WaveKind.TRIANGLE }
        }
        return if (hints.any { it == RouteHint.PHONE_TOO_LOW } && null in hints) null else hints.firstNotNullOfOrNull { it }
    }

    fun toggleFavorite(name: String) {
        val next = if (favorite.value?.tone == tone) null else FavoriteTone(name, tone)
        scope.launch { data.preferences.update { it.copy(favoriteTone = next) } }
    }

    fun toggle() = hub.playTone(!hub.tonePlaying.value)
    fun play() = hub.playTone(true)

    /** Toca [chosen] no lugar das ondas. O segundo toque na mesma para. */
    fun play(chosen: Toy) {
        if (chosen == toy) return toggle()
        put(chosen, chosen.baseHz)
        play()
    }

    private fun put(chosen: Toy, hz: Double) {
        toy = chosen
        toyHz = hz.coerceIn(chosen.minHz, chosen.maxHz)
        hub.tone.setToy(chosen, toyHz)
    }

    /** Volta às ondas da pessoa, do jeito que estavam. */
    fun leaveToy() {
        if (toy == null) return
        toy = null
        hub.tone.setToy(null)
    }

    fun setHz(hz: Double) {
        val exact = hz.exact()
        val sweep = tone.motion.sweep
        touchedAt = System.nanoTime()
        toy?.let {
            toyHz = exact.coerceIn(it.minHz, it.maxHz)
            return hub.tone.tuneToy(toyHz)
        }
        when {
            sweep == null -> change { it.copy(hz = exact) }
            editsSweep -> retune(
                tone.motion.copy(sweep = if (sweepEnd == SweepEnd.FROM) sweep.copy(fromHz = exact) else sweep.copy(toHz = exact)),
            )
            // Quem segura a roda no meio de uma varredura quer parar ali.
            else -> apply(tone.copy(motion = tone.motion.copy(sweep = null), voices = voicesWith { it.copy(hz = exact) }))
        }
    }

    fun step(by: Double) = setHz(shownHz + by)
    fun octave(up: Boolean) = setHz(shownHz * if (up) 2.0 else 0.5)
    fun setWave(wave: WaveKind) = change { it.copy(wave = wave) }
    fun setGain(gain: Float) = change { it.copy(gain = gain) }
    fun setPan(pan: Float) = change { it.copy(pan = pan) }
    fun setWidth(width: Float) = change { it.copy(width = width) }

    fun select(index: Int) {
        selected = index.coerceIn(tone.voices.indices)
    }

    fun addVoice() {
        if (tone.voices.size >= ToneSettings.MAX_VOICES) return
        val first = tone.voices.first().hz
        // Uma altura que já soa só somaria volume: vale a primeira do acorde que ainda falta.
        val hz = CHORD.map { (first * it).exact() }.first { new -> tone.voices.none { abs(it.hz - new) < new * 0.01 } }
        apply(tone.copy(voices = tone.voices + ToneVoice(wave = voice.wave, hz = hz, gain = 0.8f, drawing = voice.drawing)))
        selected = tone.voices.lastIndex
    }

    fun removeVoice(index: Int = selected) {
        if (tone.voices.size <= 1) return
        apply(tone.copy(voices = tone.voices.filterIndexed { i, _ -> i != index }))
        selected = selected.coerceIn(tone.voices.indices)
    }

    /** Primeiro toque liga e mostra os ajustes; o segundo desliga. Tocar em outro já ligado só mostra os ajustes dele. */
    fun tapMotion(kind: MotionKind) {
        val on = toy == null && tone.motion.has(kind)
        if (on && tuned == kind) {
            retune(tone.motion.without(kind))
            tuned = MotionKind.entries.firstOrNull { tone.motion.has(it) }
        } else {
            if (!on) retune(tone.motion.with(kind, remembered))
            tuned = kind
        }
    }

    fun retune(motion: Motion) {
        remembered = Motion(
            motion.sweep ?: remembered.sweep, motion.pulse ?: remembered.pulse,
            motion.vibrato ?: remembered.vibrato, motion.swing ?: remembered.swing,
        )
        apply(tone.copy(motion = motion))
    }

    fun nextSweepMode() {
        val sweep = tone.motion.sweep ?: return
        retune(tone.motion.copy(sweep = sweep.copy(mode = SweepMode.entries[(sweep.mode.ordinal + 1) % SweepMode.entries.size])))
    }

    fun startDrawing() {
        if (voice.drawing == null) {
            change {
                it.copy(drawing = it.wave.takeIf { w -> !w.isNoise && w != WaveKind.DRAWN }.orSine().cycle(DRAWN_POINTS, it.width).toList())
            }
        }
        setWave(WaveKind.DRAWN)
        drawing = true
        play()
    }

    fun draw(points: List<Float>) = change { it.copy(wave = WaveKind.DRAWN, drawing = points) }

    fun stopDrawing() {
        drawing = false
    }

    /** O último desenho sem nome, que espera aqui enquanto a pessoa prova uma onda guardada. */
    private var loose by mutableStateOf<List<Float>?>(null)

    /** O desenho que não está entre os guardados, em [saved]: o que soa ou o que espera. */
    fun unnamed(saved: List<Drawing>): List<Float>? =
        listOfNotNull(voice.drawing, loose).firstOrNull { points -> saved.none { it.points == points } }

    /** Põe um desenho pronto na onda. O que estava lá sem nome não se perde. */
    fun setDrawing(points: List<Float>) {
        loose = unnamed(drawings.value)
        draw(points)
    }

    /** Guarda a onda da prancheta. O mesmo nome troca a que já existe; outro nome cria mais uma. */
    fun saveDrawing(name: String) {
        val points = voice.drawing ?: return
        val same = drawings.value.firstOrNull { it.name.equals(name, ignoreCase = true) }
        scope.launch { data.drawings.save(name, points, same?.id) }
    }

    fun deleteDrawing(saved: Drawing) {
        scope.launch { data.drawings.delete(saved.id) }
    }

    private fun WaveKind?.orSine() = this ?: WaveKind.SINE

    private fun voicesWith(edit: (ToneVoice) -> ToneVoice) = tone.voices.mapIndexed { i, v -> if (i == selected) edit(v) else v }

    private fun change(edit: (ToneVoice) -> ToneVoice) = apply(tone.copy(voices = voicesWith(edit)))

    private fun apply(settings: ToneSettings) {
        leaveToy()
        if (settings == tone) return
        tone = settings
        hub.engine.setTone(settings)
    }

    private fun Double.exact() = ((coerceIn(ToneSettings.MIN_HZ, ToneSettings.MAX_HZ)) * 100).roundToLong() / 100.0

    companion object {
        const val DRAWN_POINTS = 256

        /**
         * Quinta, oitava e terça da primeira onda: as quatro juntas formam um acorde maior. As de baixo são para quem já está perto do
         * limite do agudo.
         */
        private val CHORD = listOf(1.5, 2.0, 2.5, 1.25, 0.75, 0.5, 0.625)
    }
}

/** Só curvas suaves: em caixa que não alcança o grave dela, não sobra nada para ouvir. */
private val Toy.pure: Boolean
    get() = layers.all { (it[ToneParam.WAVE] ?: 0f).toInt() in SMOOTH && (it[ToneParam.DRIVE] ?: 0f) == 0f }

private val SMOOTH = setOf(WaveKind.SINE.ordinal, WaveKind.TRIANGLE.ordinal)

internal fun Motion.has(kind: MotionKind): Boolean = when (kind) {
    MotionKind.SWEEP -> sweep != null
    MotionKind.PULSE -> pulse != null
    MotionKind.VIBRATO -> vibrato != null
    MotionKind.SWING -> swing != null
}

private fun Motion.without(kind: MotionKind): Motion = when (kind) {
    MotionKind.SWEEP -> copy(sweep = null)
    MotionKind.PULSE -> copy(pulse = null)
    MotionKind.VIBRATO -> copy(vibrato = null)
    MotionKind.SWING -> copy(swing = null)
}

private fun Motion.with(kind: MotionKind, from: Motion): Motion = when (kind) {
    MotionKind.SWEEP -> copy(sweep = from.sweep)
    MotionKind.PULSE -> copy(pulse = from.pulse)
    MotionKind.VIBRATO -> copy(vibrato = from.vibrato)
    MotionKind.SWING -> copy(swing = from.swing)
}

/** Frequência com duas casas, na escrita do idioma: 1.000,00 ou 1,000.00. */
fun formatHz(hz: Double, locale: Locale): String = String.format(locale, "%,.2f", hz)

/** Frequência curta para etiquetas: 60, 62,5 ou 1.200. */
fun shortHz(hz: Double, locale: Locale): String = when {
    hz >= 1000 || hz % 1.0 == 0.0 -> String.format(locale, "%,.0f", hz)
    hz >= 100 -> String.format(locale, "%.1f", hz)
    else -> String.format(locale, "%.2f", hz).trimEnd('0')
}

/** Valor redondo para quem gira a roda: décimos no grave, unidades no meio, dezenas no agudo. */
fun roundForWheel(hz: Double): Double {
    val step = when {
        hz < 10 -> 0.05
        hz < 100 -> 0.1
        hz < 1_000 -> 1.0
        hz < 10_000 -> 10.0
        else -> 50.0
    }
    return (hz / step).roundToLong() * step
}

/** Posição na escala logarítmica, em oitavas a partir de 1 Hz. */
internal fun octavesToHz(octaves: Double): Double = 2.0.pow(octaves)
