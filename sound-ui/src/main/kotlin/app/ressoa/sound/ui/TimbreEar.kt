package app.ressoa.sound.ui

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.Instrument
import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.factory.color
import app.ressoa.theory.mix.TimbreLevel
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * A mesma medida que `tools/estudio.sh timbres` faz dos timbres do app, para um que só existe neste celular. Toca uns dezesseis
 * segundos de som fora do tempo real: chame fora da thread da interface.
 */
internal fun Instrument.level(): TimbreLevel {
    val middle = PITCHES[1].toFloat()
    val short = play(middle, FORCE, SHORT, SHORT + AFTER)
    val total = short.energy(SHORT + AFTER)
    val held = short.energy(SHORT)
    // A solta conta em segundos do volume que havia logo antes dela. Uma nota seca já se calou ali, e dividir por quase nada diria que
    // ela ressoa por segundos.
    val before = held - short.energy(SHORT - SLICE)
    val release = if (before > held * QUIET) (total - held) / (before / SLICE) else 0.0
    val soft = play(middle, FORCE / 2, SHORT, SHORT + AFTER).energy(SHORT + AFTER)
    return TimbreLevel(
        PITCHES,
        Array(PITCHES.size) { k ->
            val sound = play(PITCHES[k].toFloat(), FORCE, TimbreLevel.TIMES.last().toFloat())
            DoubleArray(TimbreLevel.TIMES.size) { sound.energy(TimbreLevel.TIMES[it].toFloat()) }
        },
        touch = 10 * log10(total.coerceAtLeast(1e-12) / soft.coerceAtLeast(1e-12)),
        release = release.coerceIn(0.0, 3.0),
        color = Array(PITCHES.size) { color(PITCHES[it]) },
    )
}

/**
 * A energia do som até [seconds], com o peso do ouvido. O medidor diz a média dos últimos 0,4 s: somando uma janela depois da outra, com
 * silêncio na frente para a última acabar no ponto certo, sai a soma inteira.
 */
private fun FloatArray.energy(seconds: Float): Double = LoudnessMeter().use { meter ->
    val frames = (seconds * AudioEngine.SAMPLE_RATE).roundToInt().coerceAtMost(size / 2)
    val quiet = (WINDOW - frames % WINDOW) % WINDOW
    if (quiet > 0) meter.add(FloatArray(quiet * 2))
    var at = 0
    var sum = 0.0
    while (at < frames) {
        val next = if (at == 0) WINDOW - quiet else WINDOW
        meter.add(this, at, next)
        at += next
        val lufs = meter.read().momentary
        if (lufs > SILENCE) sum += 10.0.pow((lufs + 0.691) / 10) * WINDOW / AudioEngine.SAMPLE_RATE
    }
    sum
}

/** Do grave de um baixo ao agudo de uma melodia. */
private val PITCHES = intArrayOf(42, 62, 82)
private const val FORCE = 0.8f
private const val SHORT = 0.4f
private const val SLICE = 0.05f
private const val AFTER = 3f

/** Parte da energia da nota (-60 dB) abaixo da qual ela já acabou. */
private const val QUIET = 1e-6

/** O que o medidor devolve quando não há som. */
private const val SILENCE = -70f

/** Os 400 ms da norma, em quadros. */
private const val WINDOW = AudioEngine.SAMPLE_RATE * 2 / 5
