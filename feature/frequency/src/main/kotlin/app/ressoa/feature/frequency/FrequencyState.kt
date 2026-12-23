package app.ressoa.feature.frequency

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ressoa.engine.Motion
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.playback.SoundHub
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToLong

/** Tudo o que a tela Frequência mostra e muda. O motor recebe cada mudança na hora. */
@Stable
class FrequencyState(private val hub: SoundHub) {
    var tone by mutableStateOf(hub.engine.tone.value)
        private set

    /** Qual das até 4 ondas os controles mudam. */
    var selected by mutableIntStateOf(0)
        private set

    val playing get() = hub.tonePlaying
    val voice: ToneVoice get() = tone.voices[selected.coerceIn(tone.voices.indices)]

    fun toggle() = hub.playTone(!hub.tonePlaying.value)
    fun play() = hub.playTone(true)

    fun setHz(hz: Double) = change { it.copy(hz = hz.exact()) }
    fun step(by: Double) = setHz(voice.hz + by)
    fun octave(up: Boolean) = setHz((voice.hz * if (up) 2.0 else 0.5))
    fun setWave(wave: WaveKind) = change { it.copy(wave = wave) }
    fun setGain(gain: Float) = change { it.copy(gain = gain) }
    fun setPan(pan: Float) = change { it.copy(pan = pan) }
    fun setWidth(width: Float) = change { it.copy(width = width) }
    fun setMotion(motion: Motion) = apply(tone.copy(motion = motion))

    fun select(index: Int) {
        selected = index.coerceIn(tone.voices.indices)
    }

    fun addVoice() {
        if (tone.voices.size >= ToneSettings.MAX_VOICES) return
        // A onda nova entra uma quinta acima: combina com a primeira e já mostra a diferença.
        apply(tone.copy(voices = tone.voices + ToneVoice(wave = voice.wave, hz = (voice.hz * 1.5).exact(), gain = 0.8f)))
        selected = tone.voices.lastIndex
    }

    fun removeVoice(index: Int) {
        if (tone.voices.size <= 1) return
        apply(tone.copy(voices = tone.voices.filterIndexed { i, _ -> i != index }))
        selected = selected.coerceIn(tone.voices.indices)
    }

    private fun change(edit: (ToneVoice) -> ToneVoice) =
        apply(tone.copy(voices = tone.voices.mapIndexed { i, v -> if (i == selected) edit(v) else v }))

    private fun apply(settings: ToneSettings) {
        if (settings == tone) return
        tone = settings
        hub.engine.setTone(settings)
    }

    private fun Double.exact() = ((coerceIn(ToneSettings.MIN_HZ, ToneSettings.MAX_HZ)) * 100).roundToLong() / 100.0
}

/** Frequência com duas casas, na escrita do idioma: 1.000,00 ou 1,000.00. */
fun formatHz(hz: Double, locale: Locale): String = String.format(locale, "%,.2f", hz)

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
