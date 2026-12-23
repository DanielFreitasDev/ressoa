package app.ressoa.feature.frequency

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ressoa.engine.Motion
import app.ressoa.engine.SweepMode
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.playback.SoundHub
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToLong

/** O que a faixa acima da roda mostra. */
enum class Panel { WAVE, MIX, MOTION, TOYS }

enum class MotionKind { SWEEP, PULSE, VIBRATO, SWING }

/** Ponta da varredura que a roda está mudando. */
enum class SweepEnd { FROM, TO }

/** Tudo o que a tela Frequência mostra e muda. O motor recebe cada mudança na hora. */
@Stable
class FrequencyState(private val hub: SoundHub) {
    var tone by mutableStateOf(hub.engine.tone.value)
        private set

    /** Qual das até 4 ondas os controles mudam. */
    var selected by mutableIntStateOf(0)
        private set

    var panel by mutableStateOf(Panel.WAVE)

    /** Movimento cujos ajustes estão ao lado do botão de tocar. */
    var tuned by mutableStateOf<MotionKind?>(null)
        private set

    var sweepEnd by mutableStateOf(SweepEnd.FROM)

    /** Palco virou prancheta para desenhar a onda. */
    var drawing by mutableStateOf(false)
        private set

    val playing get() = hub.tonePlaying
    val voice: ToneVoice get() = tone.voices[selected.coerceIn(tone.voices.indices)]

    /** Ajustes de cada movimento, guardados enquanto ele está desligado. */
    private var remembered = Motion(
        sweep = Motion.Sweep(30.0, 200.0, 8f),
        pulse = Motion.Pulse(4f, 0.9f),
        vibrato = Motion.Vibrato(5.5f, 0.5f),
        swing = Motion.Swing(3f, 7f),
    )

    private val editsSweep get() = panel == Panel.MOTION && tuned == MotionKind.SWEEP && tone.motion.sweep != null

    /** Frequência que o número e a roda mostram e mudam. */
    val shownHz: Double
        get() {
            val sweep = tone.motion.sweep
            return if (!editsSweep || sweep == null) voice.hz else if (sweepEnd == SweepEnd.FROM) sweep.fromHz else sweep.toHz
        }

    /** Instante do último ajuste de altura, no relógio dos quadros. */
    var touchedAt = 0L
        private set

    /** O som está mudando de altura sozinho: o número acompanha o que se ouve. */
    val wanders: Boolean get() = tone.motion.sweep != null || tone.motion.swing != null

    fun soundingHz(): Double = hub.engine.toneHz

    fun toggle() = hub.playTone(!hub.tonePlaying.value)
    fun play() = hub.playTone(true)

    fun setHz(hz: Double) {
        val exact = hz.exact()
        val sweep = tone.motion.sweep
        touchedAt = System.nanoTime()
        when {
            sweep == null -> change { it.copy(hz = exact) }
            editsSweep -> retune(tone.motion.copy(sweep = if (sweepEnd == SweepEnd.FROM) sweep.copy(fromHz = exact) else sweep.copy(toHz = exact)))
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
        // A onda nova entra uma quinta acima: combina com a primeira e já mostra a diferença.
        apply(tone.copy(voices = tone.voices + ToneVoice(wave = voice.wave, hz = (voice.hz * 1.5).exact(), gain = 0.8f, drawing = voice.drawing)))
        selected = tone.voices.lastIndex
    }

    fun removeVoice(index: Int = selected) {
        if (tone.voices.size <= 1) return
        apply(tone.copy(voices = tone.voices.filterIndexed { i, _ -> i != index }))
        selected = selected.coerceIn(tone.voices.indices)
    }

    /** Primeiro toque liga e mostra os ajustes; o segundo desliga. Tocar em outro já ligado só mostra os ajustes dele. */
    fun tapMotion(kind: MotionKind) {
        val on = tone.motion.has(kind)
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
            motion.sweep ?: remembered.sweep, motion.pulse ?: remembered.pulse, motion.vibrato ?: remembered.vibrato, motion.swing ?: remembered.swing,
        )
        apply(tone.copy(motion = motion))
    }

    fun nextSweepMode() {
        val sweep = tone.motion.sweep ?: return
        retune(tone.motion.copy(sweep = sweep.copy(mode = SweepMode.entries[(sweep.mode.ordinal + 1) % SweepMode.entries.size])))
    }

    fun startDrawing() {
        if (voice.drawing == null) change { it.copy(drawing = it.wave.takeIf { w -> !w.isNoise && w != WaveKind.DRAWN }.orSine().cycle(DRAWN_POINTS, it.width).toList()) }
        setWave(WaveKind.DRAWN)
        drawing = true
        play()
    }

    fun draw(points: List<Float>) = change { it.copy(wave = WaveKind.DRAWN, drawing = points) }

    fun stopDrawing() {
        drawing = false
    }

    private fun WaveKind?.orSine() = this ?: WaveKind.SINE

    private fun voicesWith(edit: (ToneVoice) -> ToneVoice) = tone.voices.mapIndexed { i, v -> if (i == selected) edit(v) else v }

    private fun change(edit: (ToneVoice) -> ToneVoice) = apply(tone.copy(voices = voicesWith(edit)))

    private fun apply(settings: ToneSettings) {
        if (settings == tone) return
        tone = settings
        hub.engine.setTone(settings)
    }

    private fun Double.exact() = ((coerceIn(ToneSettings.MIN_HZ, ToneSettings.MAX_HZ)) * 100).roundToLong() / 100.0

    companion object {
        const val DRAWN_POINTS = 256
    }
}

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
