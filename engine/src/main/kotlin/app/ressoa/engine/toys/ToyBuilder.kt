package app.ressoa.engine.toys

import app.ressoa.engine.FilterKind
import app.ressoa.engine.LfoShape
import app.ressoa.engine.SweepMode
import app.ressoa.engine.ToneParam
import app.ressoa.engine.WaveKind
import kotlin.math.pow

@DslMarker
internal annotation class ToyDsl

internal fun toys(group: ToyGroup, build: ToyListBuilder.() -> Unit): List<Toy> = ToyListBuilder(group).apply(build).toys

@ToyDsl
internal class ToyListBuilder(private val group: ToyGroup) {
    val toys = mutableListOf<Toy>()

    /** [sparse] e [look] (segundos do retrato) estão explicados em [Toy]. */
    fun toy(
        id: String,
        pt: String,
        en: String,
        baseHz: Double,
        gain: Double,
        sparse: Boolean = false,
        look: Double = 2.0,
        build: ToyBuilder.() -> Unit,
    ) {
        val made = ToyBuilder().apply(build)
        check(made.layers.size <= ToneParam.LAYERS) { "$id tem ${made.layers.size} camadas" }
        toys += Toy(
            id = id,
            pt = pt,
            en = en,
            group = group,
            baseHz = baseHz,
            gain = gain.toFloat(),
            sparse = sparse,
            portraitSeconds = look.toFloat(),
            spokenPt = made.spokenPt,
            spokenEn = made.spokenEn,
            layers = made.layers.map { it.params(gain, id.hashCode() and 0xffff) },
            follow = made.layers.map { it.follow },
        )
    }
}

@ToyDsl
internal class ToyBuilder {
    var spokenPt = ""
        private set
    var spokenEn = ""
        private set
    val layers = mutableListOf<LayerBuilder>()

    fun spoken(pt: String, en: String) {
        spokenPt = pt
        spokenEn = en
    }

    fun layer(wave: WaveKind, hz: Double = 60.0, gain: Double = 1.0): LayerBuilder = LayerBuilder(wave, hz, gain).also { layers += it }

    /**
     * Voz de bicho ou de gente: a mesma fonte passa por um filtro para cada ressonância da garganta (formante).
     * Cada par é a altura da ressonância e o volume dela.
     */
    fun voice(wave: WaveKind, hz: Double, vararg formants: Pair<Double, Double>, q: Double = 6.0, shape: LayerBuilder.() -> LayerBuilder) {
        formants.forEach { (formant, gain) -> layer(wave, hz, gain).bandPass(formant, q).shape() }
    }

    /** Parciais de sino, taça ou madeira: cada par é a razão com [hz] e o volume. Os agudos somem antes dos graves. */
    fun partials(hz: Double, decay: Double, vararg parts: Pair<Double, Double>, shape: LayerBuilder.() -> LayerBuilder) {
        parts.forEach { (ratio, gain) ->
            layer(WaveKind.SINE, hz * ratio, gain).envelope(0.001, decay = decay / ratio.coerceAtLeast(0.5).pow(0.7)).shape()
        }
    }
}

/** Uma camada da cena. Tudo em Hz, segundos, semitons e oitavas; o que não for dito fica no padrão do motor. */
internal class LayerBuilder(wave: WaveKind, hz: Double, gain: Double) {
    private val values = sortedMapOf(
        ToneParam.WAVE to wave.ordinal.toFloat(),
        ToneParam.FREQ to hz.toFloat(),
        ToneParam.GAIN to gain.toFloat(),
    )

    /** Quanto a camada acompanha a roda de frequência. */
    var follow = 1f
        private set
    private var makeup = 1.0

    private fun put(vararg params: Pair<Int, Number>) = apply { params.forEach { (id, value) -> values[id] = value.toFloat() } }

    fun drive(amount: Double) = put(ToneParam.DRIVE to amount)
    fun pan(side: Double) = put(ToneParam.PAN to side)
    fun width(cycle: Double) = put(ToneParam.WIDTH to cycle)

    /** Volume depois do filtro: compensa o ruído, que perde quase tudo ao passar por uma faixa estreita. */
    fun makeup(gain: Double) = apply { makeup = gain }

    fun follow(amount: Double) = apply { follow = amount.toFloat() }

    fun vibrato(rate: Double, semitones: Double, shape: LfoShape = LfoShape.SINE) =
        put(ToneParam.VIB_RATE to rate, ToneParam.VIB_DEPTH to semitones, ToneParam.VIB_SHAPE to shape.ordinal)

    /** Segundo movimento de altura, por padrão um passeio sorteado e suave. */
    fun wander(rate: Double, semitones: Double, shape: LfoShape = LfoShape.DRIFT) =
        put(ToneParam.VIB2_RATE to rate, ToneParam.VIB2_DEPTH to semitones, ToneParam.VIB2_SHAPE to shape.ordinal)

    fun sweep(from: Double, to: Double, seconds: Double, mode: SweepMode) = put(
        ToneParam.SWEEP_FROM to from,
        ToneParam.SWEEP_TO to to,
        ToneParam.SWEEP_TIME to seconds,
        ToneParam.SWEEP_MODE to mode.ordinal + 1,
    )

    /** Cada batida começa [semitones] acima (ou abaixo, se negativo) e vai chegando à altura certa em [seconds]. */
    fun drop(semitones: Double, seconds: Double) = put(ToneParam.PITCH_ENV to semitones, ToneParam.PITCH_ENV_TIME to seconds)

    fun tremolo(rate: Double, depth: Double = 1.0, shape: LfoShape = LfoShape.SINE) =
        put(ToneParam.TREM_RATE to rate, ToneParam.TREM_DEPTH to depth, ToneParam.TREM_SHAPE to shape.ordinal)

    /** Segundo movimento de volume, por padrão um passeio sorteado e suave. */
    fun swell(rate: Double, depth: Double = 1.0, shape: LfoShape = LfoShape.DRIFT) =
        put(ToneParam.TREM2_RATE to rate, ToneParam.TREM2_DEPTH to depth, ToneParam.TREM2_SHAPE to shape.ordinal)

    fun ring(hz: Double, depth: Double = 1.0) = put(ToneParam.RING_HZ to hz, ToneParam.RING_DEPTH to depth)
    fun fm(ratio: Double, index: Double) = put(ToneParam.FM_RATIO to ratio, ToneParam.FM_INDEX to index)

    /**
     * Sequência de até 16 passos, [rate] por segundo. No desenho, cada letra é um passo: de 1 a 9 é a força e ponto é
     * silêncio. [notes] são os semitons de cada passo. [jitter], [chance], [detune] (semitons) e [soften] são os sorteios
     * de ritmo, presença, altura e força. Camadas com o mesmo [seed] sorteiam igual e batem juntas. [warp] é quantas vezes
     * mais rápido o último passo é que o primeiro, [glide] é a parte do passo gasta escorregando desde a altura do anterior
     * e [rest] é a pausa, em segundos, antes de recomeçar.
     */
    fun steps(
        rate: Double,
        pattern: String = "9",
        notes: List<Double> = emptyList(),
        jitter: Double = 0.0,
        chance: Double = 1.0,
        detune: Double = 0.0,
        soften: Double = 0.0,
        seed: Int = 0,
        delay: Double = 0.0,
        warp: Double = 1.0,
        glide: Double = 0.0,
        rest: Double = 0.0,
    ): LayerBuilder {
        require(pattern.length in 1..MAX_STEPS) { "a sequência vai de 1 a $MAX_STEPS passos: $pattern" }
        pattern.forEachIndexed { i, c -> values[ToneParam.STEP_VELOCITY + i] = if (c == '.') 0f else c.digitToInt() / 9f }
        notes.forEachIndexed { i, semitones -> values[ToneParam.STEP_PITCH + i] = semitones.toFloat() }
        return put(
            ToneParam.STEP_COUNT to pattern.length,
            ToneParam.STEP_RATE to rate,
            ToneParam.STEP_JITTER to jitter,
            ToneParam.STEP_CHANCE to chance,
            ToneParam.PITCH_RANDOM to detune,
            ToneParam.STEP_GAIN_RANDOM to soften,
            ToneParam.STEP_SEED to seed,
            ToneParam.STEP_DELAY to delay,
            ToneParam.STEP_WARP to warp,
            ToneParam.STEP_GLIDE to glide / rate,
            ToneParam.STEP_REST to rest,
        )
    }

    /** O ritmo vai até [rate] passos por segundo ao longo de [seconds] e fica lá. */
    fun speedUp(rate: Double, seconds: Double) = put(ToneParam.STEP_RATE_END to rate, ToneParam.STEP_RATE_TIME to seconds)

    /** Volume de cada passo. [decay] é o tempo até sumir de vez (60 dB abaixo). */
    fun envelope(attack: Double = 0.003, hold: Double = 0.0, decay: Double = 0.2) =
        put(ToneParam.ENV_ATTACK to attack, ToneParam.ENV_HOLD to hold, ToneParam.ENV_DECAY to decay)

    /** Vibrato, tremolo e filtro recomeçam a cada passo: serve para desenhar uma sílaba. */
    fun restartMotion() = put(ToneParam.LFO_RESTART to 1)

    fun lowPass(hz: Double, q: Double = 0.7) = filter(FilterKind.LOW_PASS, hz, q)
    fun highPass(hz: Double, q: Double = 0.7) = filter(FilterKind.HIGH_PASS, hz, q)
    fun bandPass(hz: Double, q: Double = 1.0) = filter(FilterKind.BAND_PASS, hz, q)

    private fun filter(kind: FilterKind, hz: Double, q: Double) =
        put(ToneParam.FILTER_TYPE to kind.ordinal, ToneParam.FILTER_HZ to hz, ToneParam.FILTER_Q to q)

    fun filterMove(rate: Double, octaves: Double, shape: LfoShape = LfoShape.SINE) =
        put(ToneParam.FILTER_LFO_RATE to rate, ToneParam.FILTER_LFO_DEPTH to octaves, ToneParam.FILTER_LFO_SHAPE to shape.ordinal)

    /** O filtro abre [octaves] no começo de cada passo e vai voltando em [seconds]. */
    fun filterPunch(octaves: Double, seconds: Double) = put(ToneParam.FILTER_ENV to octaves, ToneParam.FILTER_ENV_TIME to seconds)

    /** O volume calibrado entra depois de tudo, para não mexer no equilíbrio entre as camadas. */
    fun params(toyGain: Double, lfoSeed: Int): Map<Int, Float> =
        values + mapOf(ToneParam.MAKEUP to (makeup * toyGain).toFloat(), ToneParam.LFO_SEED to lfoSeed + 1f)

    private companion object {
        const val MAX_STEPS = 16
    }
}

/** Alturas de cada passo, em semitons. */
internal fun notes(vararg semitones: Number): List<Double> = semitones.map { it.toDouble() }
