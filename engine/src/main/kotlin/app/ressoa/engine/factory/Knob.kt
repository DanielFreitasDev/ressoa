package app.ressoa.engine.factory

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Os grupos em que a tela junta os controles. */
enum class KnobGroup(val pt: String, val en: String) {
    ENVELOPE("Começo e fim", "Start and end"),
    FILTER("Brilho", "Brightness"),
    MOVEMENT("Movimento", "Movement"),
    TEXTURE("Textura", "Texture"),
    SPACE("Espaço", "Space"),
}

/** Como o controle anda entre os extremos: [FINE] dá mais curso aos valores pequenos, e [LOG] serve a tempos e frequências. */
enum class KnobScale { LINEAR, FINE, LOG, WHOLE }

enum class KnobUnit { AMOUNT, SECONDS, HERTZ, SEMITONES, OCTAVES, COPIES }

/**
 * Cada controle numérico de um [TimbreDesign]: o nome na tela, a faixa e o valor padrão. Este é o único lugar que os declara.
 *
 * [key] é o nome no arquivo salvo: não mude o de um controle que já existe.
 */
enum class Knob(
    val key: String, val group: KnobGroup, val pt: String, val en: String,
    val low: Float, val high: Float, val base: Float,
    val scale: KnobScale = KnobScale.LINEAR, val unit: KnobUnit = KnobUnit.AMOUNT,
) {
    ATTACK("attack", KnobGroup.ENVELOPE, "Entrada", "Fade in", 0.002f, 4f, 0.01f, KnobScale.LOG, KnobUnit.SECONDS),
    DECAY("decay", KnobGroup.ENVELOPE, "Queda", "Decay", 0.05f, 10f, 0.8f, KnobScale.LOG, KnobUnit.SECONDS),

    /** Volume que fica enquanto a tecla está presa. Em zero, a nota morre sozinha. */
    SUSTAIN("sustain", KnobGroup.ENVELOPE, "Volume preso", "Held volume", 0f, 1f, 0.7f),
    RELEASE("release", KnobGroup.ENVELOPE, "Ao soltar", "Let go", 0.02f, 6f, 0.25f, KnobScale.LOG, KnobUnit.SECONDS),

    /** Onde o filtro corta quando a nota é o dó central. O motor o segura antes do ponto em que a nota sumiria. */
    CUT("cut", KnobGroup.FILTER, "Corte", "Cutoff", 60f, 16_000f, 4_000f, KnobScale.LOG, KnobUnit.HERTZ),
    RESONANCE("resonance", KnobGroup.FILTER, "Assobio do corte", "Whistle", 0f, 0.8f, 0.1f),

    /** Em 1, o corte anda junto com a nota, e o agudo soa tão aberto quanto o grave. */
    FOLLOW("follow", KnobGroup.FILTER, "Acompanha a nota", "Follows the note", 0f, 1f, 0.5f),

    /** Oitavas acima (ou abaixo) do corte em que a nota começa. */
    SWEEP("sweep", KnobGroup.FILTER, "Abre no ataque", "Opens on attack", -4f, 5f, 0f, KnobScale.LINEAR, KnobUnit.OCTAVES),
    SWEEP_TIME("sweepTime", KnobGroup.FILTER, "Tempo até voltar", "Time to settle", 0.02f, 6f, 0.3f, KnobScale.LOG, KnobUnit.SECONDS),

    VIBRATO("vibrato", KnobGroup.MOVEMENT, "Vibrato", "Vibrato", 0f, 2f, 0f, KnobScale.FINE, KnobUnit.SEMITONES),
    VIBRATO_SPEED(
        "vibratoSpeed", KnobGroup.MOVEMENT, "Velocidade do vibrato", "Vibrato speed", 0.2f, 12f, 5.2f, KnobScale.LOG, KnobUnit.HERTZ,
    ),

    /** O balanço é um movimento só: a mesma velocidade serve ao volume e ao brilho. */
    SWAY_VOLUME("swayVolume", KnobGroup.MOVEMENT, "Volume que balança", "Volume sway", 0f, 1f, 0f),
    SWAY_BRIGHT("swayBright", KnobGroup.MOVEMENT, "Brilho que balança", "Brightness sway", 0f, 3f, 0f, KnobScale.FINE, KnobUnit.OCTAVES),
    SWAY_SPEED("swaySpeed", KnobGroup.MOVEMENT, "Velocidade do balanço", "Sway speed", 0.05f, 16f, 1f, KnobScale.LOG, KnobUnit.HERTZ),

    UNISON("unison", KnobGroup.TEXTURE, "Uníssono", "Unison", 1f, 7f, 1f, KnobScale.WHOLE, KnobUnit.COPIES),

    /** Quanto as cópias do uníssono se afastam, na afinação e entre os dois lados. */
    SPREAD("spread", KnobGroup.TEXTURE, "Abertura", "Spread", 0f, 1f, 0.4f),
    DIRT("dirt", KnobGroup.TEXTURE, "Sujeira", "Dirt", 0f, 1f, 0f),

    /** Parciais fora da série da nota, como nos sinos. */
    METAL("metal", KnobGroup.TEXTURE, "Metal", "Metal", 0f, 1f, 0f),
    BREATH("breath", KnobGroup.TEXTURE, "Sopro", "Breath", 0f, 1f, 0f),

    ROOM("room", KnobGroup.SPACE, "Sala", "Room", 0f, 1f, 0.15f),
    ECHO("echo", KnobGroup.SPACE, "Eco", "Echo", 0f, 1f, 0f),
    CHORUS("chorus", KnobGroup.SPACE, "Coro", "Chorus", 0f, 1f, 0f),
    ;

    /** O valor mais próximo dentro da faixa; o que não é número vira o padrão. */
    fun fit(value: Float): Float = when {
        value.isNaN() -> base
        scale == KnobScale.WHOLE -> value.coerceIn(low, high).roundToInt().toFloat()
        else -> value.coerceIn(low, high)
    }

    /** Lugar de [value] no curso do controle, de 0 a 1. */
    fun position(value: Float): Float {
        val x = fit(value)
        return when (scale) {
            KnobScale.LOG -> ln(x / low) / ln(high / low)
            KnobScale.FINE -> sqrt((x - low) / (high - low))
            else -> (x - low) / (high - low)
        }
    }

    /** O valor em [position], de 0 a 1. */
    fun at(position: Float): Float {
        val p = if (position.isNaN()) position(base) else position.coerceIn(0f, 1f)
        return fit(
            when (scale) {
                KnobScale.LOG -> low * exp(p * ln(high / low))
                KnobScale.FINE -> low + (high - low) * p * p
                else -> low + (high - low) * p
            },
        )
    }

    companion object {
        private val byKey = entries.associateBy { it.key }

        fun byKey(key: String): Knob? = byKey[key]
    }
}

/** O que o filtro deixa passar. */
enum class FilterStyle(val key: String, val pt: String, val en: String) {
    OFF("off", "Tudo", "Everything"),
    LOW("low", "Só o grave", "Lows only"),
    HIGH("high", "Só o agudo", "Highs only"),
    BAND("band", "Só o meio", "Middle only"),
}

/** O jeito do balanço. */
enum class SwayStyle(val key: String, val pt: String, val en: String) {
    SMOOTH("smooth", "Suave", "Smooth"),
    ON_OFF("onOff", "Liga e desliga", "On and off"),
    STEPS("steps", "Degraus ao acaso", "Random steps"),
}
