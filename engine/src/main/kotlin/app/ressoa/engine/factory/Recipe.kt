package app.ressoa.engine.factory

import app.ressoa.engine.factory.Knob.ATTACK
import app.ressoa.engine.factory.Knob.BREATH
import app.ressoa.engine.factory.Knob.CHORUS
import app.ressoa.engine.factory.Knob.CUT
import app.ressoa.engine.factory.Knob.DECAY
import app.ressoa.engine.factory.Knob.DIRT
import app.ressoa.engine.factory.Knob.ECHO
import app.ressoa.engine.factory.Knob.FOLLOW
import app.ressoa.engine.factory.Knob.METAL
import app.ressoa.engine.factory.Knob.RELEASE
import app.ressoa.engine.factory.Knob.RESONANCE
import app.ressoa.engine.factory.Knob.ROOM
import app.ressoa.engine.factory.Knob.SPREAD
import app.ressoa.engine.factory.Knob.SUSTAIN
import app.ressoa.engine.factory.Knob.SWAY_BRIGHT
import app.ressoa.engine.factory.Knob.SWAY_SPEED
import app.ressoa.engine.factory.Knob.SWAY_VOLUME
import app.ressoa.engine.factory.Knob.SWEEP
import app.ressoa.engine.factory.Knob.SWEEP_TIME
import app.ressoa.engine.factory.Knob.UNISON
import app.ressoa.engine.factory.Knob.VIBRATO
import app.ressoa.engine.factory.Knob.VIBRATO_SPEED
import app.ressoa.theory.TimbreFamily
import app.ressoa.theory.compose.Rng
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

internal fun Rng.between(low: Double, high: Double): Float = (low + (high - low) * nextDouble()).toFloat()

/** Sorteio em escala musical: dobrar é tão provável no começo quanto no fim da faixa. */
internal fun Rng.octaves(low: Double, high: Double): Float = (low * (high / low).pow(nextDouble())).toFloat()

private fun Rng.maybe(probability: Double, low: Double, high: Double): Float =
    between(low, high).let { if (chance(probability)) it else 0f }

/** Barras por uma regra sobre o número do harmônico, a partir de 1, com a mais forte em 1. */
private fun bars(count: Int = TimbreDesign.BARS, rule: (Int) -> Double): List<Float> {
    val raw = List(count) { rule(it + 1).coerceAtLeast(0.0) }
    val top = raw.max()
    return raw.map { (it / top).toFloat() }
}

/** Só os harmônicos ditos. */
private fun few(vararg partials: Pair<Int, Float>): List<Float> {
    val given = partials.toMap()
    return List(TimbreDesign.BARS) { given[it + 1] ?: 0f }
}

/** O espectro das ondas clássicas: todos os harmônicos ou só os ímpares, caindo com [fall] (1 é a serra, 2 é o triângulo). */
private fun slope(fall: Double, odd: Boolean = false) = bars { n -> if (odd && n % 2 == 0) 0.0 else n.toDouble().pow(-fall) }

/**
 * Um jeito musical de sortear um timbre: que barras, que começo e fim e que movimento fazem um sino soar como sino. As faixas vêm
 * do instrumento, e a medida depois confere o resultado.
 */
internal enum class Recipe(
    val family: TimbreFamily,
    /** Notas em que o som é medido: grave, meio e agudo do lugar dele. */
    val notes: List<Float>,
    /** Faixa boa do centro do espectro na nota do meio, em Hz. */
    val center: ClosedFloatingPointRange<Float>,
    /** Energia mais alta entre 2 e 5 kHz e acima de 8 kHz, em dB em relação ao total, na nota do meio. */
    val presence: Float,
    val air: Float,
    val roughness: Float,
    val build: Rng.() -> TimbreDesign,
) {
    BELL(TimbreFamily.BELLS, listOf(60f, 72f, 84f), 900f..2_100f, -5f, -16f, 0.4f, {
        val partials = mapOf(2 to 0.5, 3 to 0.4, 4 to 0.35, 5 to 0.35, 6 to 0.3, 8 to 0.2, 9 to 0.15, 12 to 0.1)
        TimbreDesign.of(
            bars { n -> if (n == 1) 1.0 else if (n in partials && chance(0.6)) partials.getValue(n) * between(0.2, 1.9) else 0.0 },
            FilterStyle.LOW, SwayStyle.SMOOTH,
            ATTACK to octaves(0.002, 0.005), DECAY to octaves(1.0, 6.0), SUSTAIN to 0f, RELEASE to octaves(0.5, 3.0),
            CUT to octaves(4_000.0, 11_000.0), FOLLOW to 0.6f, SWEEP to maybe(0.5, 0.3, 1.0), SWEEP_TIME to octaves(0.2, 1.0),
            METAL to between(0.35, 1.0), SWAY_VOLUME to maybe(0.25, 0.2, 0.45), SWAY_SPEED to octaves(3.0, 6.5),
            ROOM to between(0.25, 0.5), ECHO to maybe(0.2, 0.1, 0.25),
        )
    }),
    MUSIC_BOX(TimbreFamily.BELLS, listOf(67f, 77f, 89f), 950f..1_900f, -6f, -19f, 0.2f, {
        val high = pick(listOf(4, 5, 6))
        TimbreDesign.of(
            few(1 to 1f, 2 to between(0.0, 0.25), high to between(0.2, 0.5), high * 2 to 0.1f),
            FilterStyle.LOW, SwayStyle.SMOOTH,
            ATTACK to octaves(0.002, 0.004), DECAY to octaves(0.7, 2.2), SUSTAIN to 0f, RELEASE to octaves(0.4, 1.4),
            CUT to octaves(4_500.0, 9_000.0), FOLLOW to 0.4f, SWEEP to between(0.0, 0.8), SWEEP_TIME to octaves(0.05, 0.2),
            METAL to maybe(0.6, 0.1, 0.35), ROOM to between(0.2, 0.45), ECHO to maybe(0.3, 0.1, 0.25), CHORUS to maybe(0.2, 0.1, 0.3),
        )
    }),
    MALLET(TimbreFamily.BELLS, listOf(48f, 60f, 74f), 260f..700f, -15f, -40f, 0.2f, {
        // A lâmina da marimba é escavada até o segundo parcial ficar em 4 vezes a nota, e o terceiro, perto de 10.
        TimbreDesign.of(
            few(1 to 1f, 3 to between(0.0, 0.25), 4 to between(0.15, 0.6), 10 to between(0.0, 0.3)),
            FilterStyle.LOW, SwayStyle.SMOOTH,
            ATTACK to octaves(0.002, 0.004), DECAY to octaves(0.3, 1.2), SUSTAIN to 0f, RELEASE to octaves(0.15, 0.6),
            CUT to octaves(700.0, 1_800.0), FOLLOW to between(0.4, 0.8), SWEEP to between(1.0, 2.5), SWEEP_TIME to octaves(0.03, 0.12),
            METAL to maybe(0.25, 0.05, 0.2), BREATH to maybe(0.3, 0.02, 0.08), DIRT to maybe(0.2, 0.05, 0.2), ROOM to between(0.1, 0.35),
        )
    }),
    STRING(TimbreFamily.PLUCKED, listOf(45f, 57f, 72f), 320f..900f, -10f, -40f, 0.3f, {
        // Corda puxada em um ponto: somem os harmônicos que têm um nó ali.
        val at = between(0.08, 0.45).toDouble()
        val fall = between(0.9, 1.5).toDouble()
        TimbreDesign.of(
            bars { n -> abs(sin(PI * n * at)) / n.toDouble().pow(fall) },
            FilterStyle.LOW, SwayStyle.SMOOTH,
            ATTACK to octaves(0.002, 0.006), DECAY to octaves(0.8, 3.0), SUSTAIN to 0f, RELEASE to octaves(0.15, 0.9),
            CUT to octaves(900.0, 2_600.0), FOLLOW to between(0.4, 0.8), SWEEP to between(1.0, 2.6), SWEEP_TIME to octaves(0.15, 0.7),
            UNISON to (if (chance(0.3)) 2f else 1f), SPREAD to between(0.2, 0.4), BREATH to maybe(0.3, 0.01, 0.05),
            ROOM to between(0.1, 0.35), CHORUS to maybe(0.3, 0.1, 0.35),
        )
    }),
    BLIP(TimbreFamily.PLUCKED, listOf(52f, 64f, 76f), 420f..1_100f, -9f, -40f, 0.4f, {
        TimbreDesign.of(
            slope(between(0.9, 1.5).toDouble(), odd = chance(0.35)),
            FilterStyle.LOW, SwayStyle.SMOOTH,
            ATTACK to octaves(0.002, 0.006), DECAY to octaves(0.18, 0.7), SUSTAIN to 0f, RELEASE to octaves(0.08, 0.4),
            CUT to octaves(500.0, 1_600.0), RESONANCE to between(0.1, 0.45), FOLLOW to between(0.4, 0.9),
            SWEEP to between(1.5, 3.2), SWEEP_TIME to octaves(0.08, 0.3),
            UNISON to pick(listOf(1f, 1f, 5f)), SPREAD to between(0.5, 0.8), DIRT to maybe(0.25, 0.1, 0.35),
            ROOM to between(0.1, 0.35), ECHO to between(0.15, 0.4),
        )
    }),
    KEYS(TimbreFamily.KEYS, listOf(48f, 60f, 74f), 330f..800f, -15f, -50f, 0.3f, {
        TimbreDesign.of(
            bars { n -> if (n == 1) 1.0 else if (n <= 7) between(0.1, 0.6) / n.toDouble().pow(0.9) else 0.0 },
            FilterStyle.LOW, SwayStyle.SMOOTH,
            ATTACK to octaves(0.003, 0.008), DECAY to octaves(1.5, 4.0), SUSTAIN to maybe(0.4, 0.1, 0.3), RELEASE to octaves(0.15, 0.5),
            CUT to octaves(1_500.0, 4_500.0), FOLLOW to 0.5f, SWEEP to between(0.3, 1.5), SWEEP_TIME to octaves(0.2, 0.8),
            METAL to between(0.1, 0.45), DIRT to maybe(0.35, 0.1, 0.35),
            SWAY_VOLUME to maybe(0.45, 0.15, 0.45), SWAY_SPEED to octaves(3.0, 6.0),
            ROOM to between(0.1, 0.3), CHORUS to maybe(0.6, 0.15, 0.45),
        )
    }),
    ORGAN(TimbreFamily.KEYS, listOf(48f, 60f, 74f), 480f..1_200f, -6f, -40f, 0.35f, {
        // Os tirantes do órgão de roda dentada: cada registro é um harmônico, puxado em oito níveis.
        val stops = listOf(1, 2, 3, 4, 6, 8, 10, 12, 16)
        TimbreDesign.of(
            bars { n -> if (n == 1) 1.0 else if (n in stops && chance(0.6)) between(0.15, 1.0) / n.toDouble().pow(0.35) else 0.0 },
            FilterStyle.LOW, SwayStyle.SMOOTH,
            ATTACK to octaves(0.004, 0.02), SUSTAIN to 1f, RELEASE to octaves(0.09, 0.3), CUT to octaves(2_500.0, 6_000.0), FOLLOW to 0.3f,
            VIBRATO to maybe(0.6, 0.06, 0.18), VIBRATO_SPEED to between(5.5, 7.0), SWAY_VOLUME to maybe(0.5, 0.1, 0.3),
            SWAY_SPEED to (if (chance(0.7)) between(5.5, 7.0) else between(0.7, 1.0)),
            DIRT to maybe(0.45, 0.1, 0.45), ROOM to between(0.15, 0.4), CHORUS to between(0.1, 0.4),
        )
    }),
    WIND(TimbreFamily.WIND, listOf(60f, 72f, 84f), 750f..1_400f, -8f, -25f, 0.75f, {
        val hollow = chance(0.35)  // tubo fechado, como o clarinete: quase só ímpares
        TimbreDesign.of(
            bars { n ->
                val missing = if (hollow && n % 2 == 0) 0.08 else 1.0
                if (n > 9) 0.0 else missing * between(0.5, 1.0) * n.toDouble().pow(if (hollow) -1.0 else -1.7)
            },
            FilterStyle.LOW, SwayStyle.SMOOTH,
            ATTACK to octaves(0.035, 0.12), DECAY to 0.4f, SUSTAIN to between(0.75, 1.0), RELEASE to octaves(0.1, 0.35),
            CUT to octaves(1_800.0, 4_000.0), FOLLOW to 0.6f, SWEEP to between(-0.6, 0.4), SWEEP_TIME to octaves(0.1, 0.3),
            VIBRATO to maybe(0.8, 0.08, 0.3), VIBRATO_SPEED to between(4.4, 6.0),
            SWAY_VOLUME to maybe(0.4, 0.08, 0.25), SWAY_SPEED to between(4.4, 6.0),
            BREATH to octaves(0.07, 0.3), ROOM to between(0.2, 0.45), ECHO to maybe(0.2, 0.1, 0.2),
        )
    }),
    BRASS(TimbreFamily.WIND, listOf(48f, 60f, 72f), 450f..1_000f, -11f, -50f, 0.5f, {
        TimbreDesign.of(
            slope(between(0.7, 1.1).toDouble()),
            FilterStyle.LOW, SwayStyle.SMOOTH,
            ATTACK to octaves(0.02, 0.07), DECAY to 0.6f, SUSTAIN to between(0.75, 0.95), RELEASE to octaves(0.1, 0.3),
            // Quanto mais ar, mais brilho: o metal começa fechado e abre.
            CUT to octaves(1_000.0, 2_600.0), FOLLOW to 0.6f, SWEEP to between(-2.2, -1.0), SWEEP_TIME to octaves(0.12, 0.35),
            RESONANCE to between(0.0, 0.2), UNISON to pick(listOf(1f, 3f, 3f, 5f)), SPREAD to between(0.2, 0.5),
            VIBRATO to maybe(0.5, 0.06, 0.2), VIBRATO_SPEED to between(4.5, 5.6), ROOM to between(0.2, 0.4), CHORUS to maybe(0.3, 0.1, 0.3),
        )
    }),
    BOWED(TimbreFamily.BOWED, listOf(48f, 60f, 74f), 480f..1_000f, -10f, -45f, 0.5f, {
        TimbreDesign.of(
            bars { n -> n.toDouble().pow(-between(0.85, 1.25).toDouble()) * between(0.6, 1.0) },
            FilterStyle.LOW, SwayStyle.SMOOTH,
            ATTACK to octaves(0.08, 0.35), DECAY to 1f, SUSTAIN to between(0.8, 1.0), RELEASE to octaves(0.25, 0.8),
            CUT to octaves(1_600.0, 4_500.0), FOLLOW to 0.4f, SWEEP to between(-0.8, 0.0), SWEEP_TIME to octaves(0.2, 0.6),
            VIBRATO to between(0.05, 0.2), VIBRATO_SPEED to between(4.8, 6.0),
            UNISON to pick(listOf(3f, 5f, 7f, 7f)), SPREAD to between(0.4, 0.75),
            BREATH to maybe(0.3, 0.01, 0.06), ROOM to between(0.3, 0.55), CHORUS to between(0.1, 0.4),
        )
    }),
    PAD(TimbreFamily.PADS, listOf(48f, 60f, 72f), 320f..1_000f, -8f, -35f, 0.8f, {
        val comb = between(0.2, 0.5).toDouble()  // um vale que se repete, para duas camadas não terem o mesmo corpo
        val fall = between(0.9, 1.7).toDouble()
        TimbreDesign.of(
            bars { n -> n.toDouble().pow(-fall) * (0.35 + 0.65 * abs(sin(PI * n * comb))) },
            pick(listOf(FilterStyle.LOW, FilterStyle.LOW, FilterStyle.LOW, FilterStyle.BAND)), SwayStyle.SMOOTH,
            ATTACK to octaves(0.25, 1.3), DECAY to 2f, SUSTAIN to between(0.75, 1.0), RELEASE to octaves(0.8, 2.8),
            CUT to octaves(550.0, 2_200.0), RESONANCE to between(0.0, 0.3), FOLLOW to between(0.3, 0.7),
            SWEEP to between(-1.2, 0.6), SWEEP_TIME to octaves(0.6, 2.5),
            SWAY_BRIGHT to between(0.2, 1.0), SWAY_SPEED to octaves(0.07, 0.45), SWAY_VOLUME to maybe(0.25, 0.1, 0.3),
            UNISON to pick(listOf(3f, 5f, 5f, 7f)), SPREAD to between(0.4, 0.8), BREATH to maybe(0.35, 0.03, 0.2),
            ROOM to between(0.35, 0.7), ECHO to maybe(0.2, 0.1, 0.25), CHORUS to between(0.2, 0.6),
        )
    }),
    LEAD(TimbreFamily.LEADS, listOf(57f, 69f, 81f), 650f..1_400f, -7f, -30f, 1f, {
        TimbreDesign.of(
            if (chance(0.4)) slope(between(0.8, 1.2).toDouble(), odd = true) else slope(between(0.8, 1.3).toDouble()),
            FilterStyle.LOW, SwayStyle.SMOOTH,
            ATTACK to octaves(0.004, 0.05), DECAY to octaves(0.2, 0.8), SUSTAIN to between(0.55, 0.95), RELEASE to octaves(0.12, 0.5),
            CUT to octaves(1_800.0, 5_000.0), RESONANCE to between(0.0, 0.4), FOLLOW to between(0.3, 0.6),
            SWEEP to between(0.4, 2.2), SWEEP_TIME to octaves(0.1, 0.8),
            VIBRATO to maybe(0.85, 0.12, 0.35), VIBRATO_SPEED to between(4.8, 6.2), UNISON to pick(listOf(1f, 1f, 2f, 3f, 5f, 7f)),
            SPREAD to between(0.2, 0.6), DIRT to maybe(0.4, 0.1, 0.5), ROOM to between(0.1, 0.35), ECHO to maybe(0.6, 0.15, 0.4),
        )
    }),
    BASS(TimbreFamily.BASS, listOf(31f, 40f, 52f), 85f..280f, -35f, -90f, 0.5f, {
        TimbreDesign.of(
            // A fundamental cede lugar às vizinhas: abaixo de 60 Hz ela sozinha some no ouvido e no alto-falante do celular.
            slope(between(0.8, 1.5).toDouble(), odd = chance(0.35)).let { listOf(between(0.45, 0.9)) + it.drop(1) },
            FilterStyle.LOW, SwayStyle.SMOOTH,
            ATTACK to octaves(0.003, 0.012), DECAY to octaves(0.25, 1.2), SUSTAIN to maybe(0.75, 0.3, 0.9), RELEASE to octaves(0.06, 0.25),
            // O filtro quase não segue a nota: a mais grave guarda harmônicos que o ouvido e o celular alcançam.
            CUT to octaves(350.0, 1_400.0), RESONANCE to between(0.0, 0.5), FOLLOW to between(0.0, 0.2),
            SWEEP to between(0.4, 2.4), SWEEP_TIME to octaves(0.08, 0.4),
            DIRT to maybe(0.6, 0.1, 0.65),  // sem uníssono: no grave, o batimento das cópias muda o volume a cada nota
            SWAY_BRIGHT to maybe(0.2, 0.3, 1.2), SWAY_SPEED to octaves(1.5, 7.0), ROOM to 0f,
        )
    }),
    ROBOT(TimbreFamily.LEADS, listOf(48f, 58f, 70f), 450f..1_400f, -4f, -30f, 1f, {
        val mouth = between(3.0, 8.0).toDouble()  // um morro de harmônicos, como a ressonância de uma boca de lata
        TimbreDesign.of(
            bars { n -> (if (n % 2 == 0) 0.4 else 1.0) / n.toDouble().pow(0.9) + 0.35 * 2.0.pow(-((n - mouth) / 1.5).pow(2)) },
            pick(listOf(FilterStyle.LOW, FilterStyle.LOW, FilterStyle.BAND)),
            pick(listOf(SwayStyle.STEPS, SwayStyle.STEPS, SwayStyle.ON_OFF)),
            ATTACK to octaves(0.003, 0.01), DECAY to 0.4f, SUSTAIN to between(0.7, 1.0), RELEASE to octaves(0.05, 0.2),
            CUT to octaves(900.0, 2_400.0), RESONANCE to between(0.25, 0.6), FOLLOW to 0.5f,
            SWAY_BRIGHT to between(0.5, 1.4), SWAY_SPEED to octaves(4.0, 11.0), SWAY_VOLUME to maybe(0.3, 0.2, 0.5),
            DIRT to between(0.1, 0.5), METAL to maybe(0.4, 0.1, 0.5), ROOM to between(0.0, 0.25), ECHO to maybe(0.4, 0.1, 0.3),
        )
    }),
    ;

    val middle: Float get() = notes[1]

    companion object {
        /** A receita mais próxima de um desenho qualquer, para dar família e nome ao que o usuário fez à mão. */
        fun closest(d: TimbreDesign): Recipe = when {
            d.sway != SwayStyle.SMOOTH && d[SWAY_BRIGHT] > 0.2f -> ROBOT
            d[CUT] < 1_500 && d.filter == FilterStyle.LOW && d[ROOM] < 0.05f && d[ATTACK] < 0.03f -> BASS
            !d.sustains -> when {
                d[METAL] >= 0.35f && d.bars.subList(1, 7).any { it < 0.01f } -> BELL
                d.bars.count { it > 0.01f } <= 5 -> if (d[SWEEP] >= 1f && d[CUT] < 2_000) MALLET else MUSIC_BOX
                d[METAL] > 0.05f -> KEYS
                d[DECAY] < 0.75f -> BLIP
                else -> STRING
            }
            d[ATTACK] >= 0.2f -> if (d[SWAY_BRIGHT] > 0.1f) PAD else BOWED
            d[BREATH] >= 0.07f -> WIND
            d[SWEEP] <= -0.9f -> BRASS
            d[ATTACK] >= 0.07f -> BOWED
            d[METAL] > 0.05f -> KEYS
            d[SUSTAIN] >= 0.99f && d.bars.drop(16).all { it < 0.01f } -> ORGAN
            else -> LEAD
        }
    }
}
