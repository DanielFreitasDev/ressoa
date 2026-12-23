package app.ressoa.engine.factory

import app.ressoa.engine.DriveAt
import app.ressoa.engine.DriveKind
import app.ressoa.engine.LfoShape
import app.ressoa.engine.ModDest
import app.ressoa.engine.ModSource
import app.ressoa.engine.OscWave
import app.ressoa.engine.Patch
import app.ressoa.engine.SourceRoute
import app.ressoa.engine.VoiceFilter
import app.ressoa.engine.patch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

/**
 * A tradução de um desenho para o motor. O volume e o ciclo da tela saem de contas sobre os harmônicos, sem tocar nada: as mesmas
 * barras, a mesma distorção e a mesma resposta dos filtros do motor (`voice_parts.cpp`).
 */
internal class DesignSound(private val d: TimbreDesign) {
    /** Alturas em que o volume é igualado: as da família com que o desenho se parece, porque o ouvido quase não ouve o muito grave. */
    private val notes = Recipe.closest(d).notes.map { it.toDouble() }
    private val copies = d[Knob.UNISON].toInt()
    private val dirtDb = DIRT_DB * d[Knob.DIRT]
    private val metalIndex = METAL_INDEX * d[Knob.METAL]

    // Com metal, o som só se repete a cada dois ciclos da nota.
    private val periods = if (metalIndex > 0f) 2 else 1

    /** Um ciclo das barras, com pico 1, como na tabela do motor. */
    private val bars: DoubleArray
    private val scale: Double

    init {
        val all = sum(TimbreDesign.BARS)
        scale = 1 / all.maxOf { abs(it) }
        bars = DoubleArray(GRID) { all[it] * scale }
    }

    private fun sum(count: Int) = DoubleArray(GRID).also { out ->
        val heard = if (d.bars.all { it == 0f }) listOf(1f) else d.bars  // o motor toca um seno quando não há barra nenhuma
        heard.take(count).forEachIndexed { k, bar ->
            if (bar > 0f) for (i in out.indices) out[i] += bar * SINE[(i * (k + 1)) and (GRID - 1)]
        }
    }

    private val fewerBars = HashMap<Int, DoubleArray>()

    /** Só as [count] primeiras barras, sem mudar o volume delas. */
    private fun firstBars(count: Int): DoubleArray = if (count >= TimbreDesign.BARS) bars else fewerBars.getOrPut(count) {
        sum(count).also { for (i in it.indices) it[i] *= scale }
    }

    /** Degraus lentos dariam a cada nota um volume ao acaso: abaixo de um por segundo, eles encolhem. */
    private val settled = if (d.sway == SwayStyle.STEPS) min(d[Knob.SWAY_SPEED].toDouble(), 1.0) else 1.0
    private val swayVolume = settled * d[Knob.SWAY_VOLUME]

    // ---- filtro ----

    /**
     * O corte de verdade, em oitavas sobre 1 Hz no dó central. Um filtro parado em cima da nota a apagaria nas outras alturas, então
     * ele não passa das barras que soam e, perto delas, acompanha a nota por mais que o desenho peça o contrário.
     */
    private val cut: Double
    private val follow: Double
    private val sweep: Double
    private val swayBright: Double

    init {
        val strong = d.bars.max() * 0.3f
        val first = if (strong > 0) d.bars.indexOfFirst { it >= strong } + 1 else 1
        val last = if (strong > 0) d.bars.indexOfLast { it >= strong } + 1 else 1
        val note = log2(midiHz(60.0))
        val lowest = when (d.filter) {
            FilterStyle.HIGH -> CUT_LOW
            FilterStyle.BAND -> note + log2(first.toDouble())
            else -> note + log2(first * 0.8)
        }
        val highest = when (d.filter) {
            FilterStyle.HIGH -> note + log2((last * 0.6).coerceIn(1.0, 8.0))
            FilterStyle.BAND -> max(lowest, note + log2(min(last, 12).toDouble()))
            else -> CUT_HIGH
        }
        cut = log2(d[Knob.CUT].toDouble()).coerceIn(lowest, highest)
        sweep = (cut + d[Knob.SWEEP]).coerceIn(lowest, highest) - cut
        swayBright = min(settled * d[Knob.SWAY_BRIGHT], max(min(cut - lowest, highest - cut), 0.0))
        val roomBelow = if (d.filter == FilterStyle.HIGH) KEY_FREE else cut + min(sweep, 0.0) - swayBright - lowest
        val unbound = d.filter == FilterStyle.LOW || d.filter == FilterStyle.OFF
        val roomAbove = if (unbound) KEY_FREE else highest - cut - max(sweep, 0.0) - swayBright
        follow = max(d[Knob.FOLLOW].toDouble(), 1 - min(roomBelow, roomAbove) / KEY_FREE)
    }

    fun wave(points: Int): FloatArray {
        val re = DoubleArray(GRID) { dirty(bars[it]) }
        val im = DoubleArray(GRID)
        throughFilter(re, im, midiHz(60.0), cut)
        val peak = max(re.maxOf { abs(it) }, 1e-9)
        return FloatArray(points) { (read(re, it.toDouble() / points) / peak).toFloat() }
    }

    /** O volume e o pico que as contas preveem com ganho zero: a bancada os compara com o que o motor toca. */
    fun forecast(breath: Double = breathLevel()): Pair<Double, Double> = notes.map { loudness(it, breath) }.average() to peakDb(breath)

    fun patch(): Patch {
        val breath = breathLevel()
        val (loudness, peak) = forecast(breath)
        val gain = min(TARGET_LUFS - loudness, PEAK_DB - peak)
        // Um filtro fechado sobre muitas barras pede mais ganho do que o timbre aceita: a fonte dá o resto. Com sujeira não pode,
        // porque o nível dela muda a saturação; ali o som já é forte.
        val boost = if (dirtDb > 0f) 1.0 else 10.0.pow((gain - GAIN_LIMIT) / 20).coerceIn(1.0, LEVEL_LIMIT)
        return patch {
            osc(0) {
                harmonics(*d.bars.toFloatArray())
                level = boost.toFloat()
                route = SourceRoute.FILTER0
                if (copies > 1) {
                    unison = copies
                    detune = DETUNE_LEAST + (DETUNE_MOST - DETUNE_LEAST) * d[Knob.SPREAD].pow(2)
                    spread = d[Knob.SPREAD]
                } else {
                    fixedPhase()
                }
            }
            if (breath > 0) {
                osc(1) {
                    wave = OscWave.WHITE_NOISE
                    level = min(breath * boost, LEVEL_LIMIT).toFloat()
                    route = SourceRoute.FILTER1
                    spread = 0.5f
                    decay = CHIFF_SECONDS
                    sustain = CHIFF_SUSTAIN
                }
                filter(1) { kind = VoiceFilter.BAND_PASS; cut = BREATH_HZ; res = BREATH_RES; key = 1f }
                parallelFilters = true
            } else if (dirtDb > 0f && copies > 1) {
                // A distorção de cópias fora de fase empurra a onda para um lado; tirar o que está abaixo do ouvido a traz de volta.
                filter(1) { kind = VoiceFilter.HIGH_PASS; cut = SUBSONIC_HZ }
            }
            if (metalIndex > 0f) {
                osc(2) {
                    semis = 12f * log2(METAL_RATIO)
                    fixedPhase()
                    decay = metalSeconds
                    sustain = METAL_SUSTAIN
                }
                fm(from = 2, to = 0, index = metalIndex)
                fmKey = METAL_KEY
            }
            filter(0) {
                kind = when (d.filter) {
                    FilterStyle.OFF -> VoiceFilter.OFF
                    FilterStyle.LOW -> VoiceFilter.LOW_PASS24
                    FilterStyle.HIGH -> VoiceFilter.HIGH_PASS
                    FilterStyle.BAND -> VoiceFilter.BAND_PASS
                }
                cut = 2.0.pow(this@DesignSound.cut).toFloat()
                res = d[Knob.RESONANCE]
                key = follow.toFloat()
            }
            if (d.filter != FilterStyle.OFF) {
                env { attack = 0f; decay = d[Knob.SWEEP_TIME]; sustain = 0f; release = RELEASE_LIMIT }
                link(ModSource.ENV, ModDest.CUT0, sweep.toFloat())
                link(ModSource.LFO1, ModDest.CUT0, swayBright.toFloat())
                link(ModSource.FORCE, ModDest.CUT0, FORCE_OCTAVES)
            }
            if (dirtDb > 0f) drive { kind = DriveKind.TANH; db = dirtDb; at = DriveAt.BEFORE }
            amp {
                attack = d[Knob.ATTACK]
                decay = d[Knob.DECAY]
                sustain = if (d.sustains) d[Knob.SUSTAIN] else 0f
                release = d[Knob.RELEASE]
            }
            lfo(0) { hz = d[Knob.VIBRATO_SPEED]; delay = VIBRATO_DELAY; rise = VIBRATO_RISE }
            link(ModSource.LFO0, ModDest.PITCH, d[Knob.VIBRATO])
            lfo(1) {
                shape = when (d.sway) {
                    SwayStyle.SMOOTH -> LfoShape.SINE
                    SwayStyle.ON_OFF -> LfoShape.SQUARE
                    SwayStyle.STEPS -> LfoShape.STEPS
                }
                hz = d[Knob.SWAY_SPEED]
            }
            link(ModSource.LFO1, ModDest.GAIN, swayVolume.toFloat())
            this.gain = (gain - 20 * log10(boost)).coerceIn(-GAIN_LIMIT, GAIN_LIMIT).toFloat()
            reverb = d[Knob.ROOM] * SEND_LIMIT
            delay = d[Knob.ECHO] * SEND_LIMIT
            chorus = d[Knob.CHORUS] * SEND_LIMIT
        }
    }

    // ---- espectro ----

    private val makeup = if (dirtDb <= 0f) 1.0 else {
        val push = 10.0.pow(dirtDb / 20.0)
        sqrt(0.5 / (0 until 256).sumOf { tanh(push * sin(PI * (it + 0.5) / 256)).pow(2) / 256 })
    }

    /** A saturação do motor, com a compensação de volume dele. */
    private fun dirty(x: Double): Double {
        if (dirtDb <= 0f) return x
        val v = (x * 10.0.pow(dirtDb / 20.0)).coerceIn(-3.0, 3.0)
        return v * (27 + v * v) / (27 + 9 * v * v) * makeup
    }

    /** O metal em um instante: o índice da FM e quantas barras sobram, porque as agudas não caberiam junto com as laterais dele. */
    private data class Metal(val index: Double, val bars: Int)

    /** As mesmas contas de `SynthVoice::tick` e `WaveTable::pick`. */
    private fun metalAt(seconds: Double, note: Double): Metal {
        if (metalIndex <= 0f) return PURE
        val left = METAL_SUSTAIN + (1 - METAL_SUSTAIN) * (1 - fall(seconds / metalSeconds))
        val hz = midiHz(note)
        var index = metalIndex * left * 2.0.pow(-METAL_KEY * (note - 60) / 12)
        val room = max((28_000 - hz) / (hz * METAL_RATIO), 1.0)
        if (room < 10 || index > 0.5 * room) {
            val factorial = room * ln(room) - room + 0.5 * ln(2 * PI * room) + 1 / (12 * room)
            index = min(index, 2 * exp((ln(0.006) + factorial) / room))
        }
        val wanted = TOP_HZ / (hz * (1 + index * METAL_RATIO))
        val level = ceil(2 * log2(2048 / wanted) - 0.12)  // níveis de meia oitava, com uma passagem curta entre eles
        return Metal(ceil(index * INDEX_STEPS) / INDEX_STEPS, (2048 / 2.0.pow(level / 2)).toInt().coerceIn(1, TimbreDesign.BARS))
    }

    /** As cópias do uníssono em um instante sorteado: as fases vêm da razão áurea, que as espalha sem repetir. */
    private fun shot(metal: Metal, set: Int): DoubleArray {
        val warp = metal.index / (2 * PI)
        val bars = firstBars(metal.bars)
        return DoubleArray(GRID * periods) { i ->
            val at = i.toDouble() / GRID
            val phase = at + warp * sin(2 * PI * METAL_RATIO * at)
            var sum = 0.0
            for (c in 0 until copies) sum += read(bars, phase + (if (copies > 1) (set * copies + c + 1) * GOLDEN else 0.0))
            dirty(sum / sqrt(copies.toDouble()))
        }
    }

    private val sets = if (copies > 1) UNISON_SETS else 1

    /** Potência de cada linha do espectro, em passos de uma nota (ou meia, com metal). */
    private fun lines(metal: Metal): DoubleArray {
        val size = GRID * periods
        val power = DoubleArray(size / 4)
        // Sem distorção, as cópias somam potência e nada mais: um ciclo só já diz tudo.
        val alone = dirtDb <= 0f
        val bars = firstBars(metal.bars)
        repeat(if (alone) 1 else sets) { set ->
            val re = if (alone) DoubleArray(size) { i ->
                val at = i.toDouble() / GRID
                read(bars, at + metal.index / (2 * PI) * sin(2 * PI * METAL_RATIO * at))
            } else shot(metal, set)
            val im = DoubleArray(size)
            Fourier.of(size).transform(re, im)
            for (n in 1 until power.size) power[n] += 2 * (re[n] * re[n] + im[n] * im[n]) / size / size / (if (alone) 1 else sets)
        }
        return power
    }

    private val linesByMetal = HashMap<Metal, DoubleArray>()

    private fun linesAt(seconds: Double, note: Double): DoubleArray = metalAt(seconds, note).let { linesByMetal.getOrPut(it) { lines(it) } }

    /** O metal some antes da nota, como no sino de verdade. */
    private val metalSeconds get() = d[Knob.DECAY] * 0.5f

    /** Passa um ou dois ciclos pelo filtro parado em 2^[cut] Hz, com fase e tudo. */
    private fun throughFilter(re: DoubleArray, im: DoubleArray, hz: Double, cut: Double) {
        if (d.filter == FilterStyle.OFF) return
        val size = re.size
        val fourier = Fourier.of(size)
        fourier.transform(re, im)
        val g = warp(2.0.pow(cut.coerceIn(CUT_LOW, CUT_HIGH)))
        re[0] = 0.0
        im[0] = 0.0
        for (n in 1..size / 2) {
            val f = hz * n * GRID / size
            if (f >= TOP_HZ) {
                re[n] = 0.0
                im[n] = 0.0
            } else {
                val (a, b) = response(warp(f) / g)
                re[n] = (re[n] * a - im[n] * b).also { im[n] = re[n] * b + im[n] * a }
            }
            re[size - n] = re[n]
            im[size - n] = -im[n]
        }
        // A volta é a ida com o sinal da parte imaginária trocado.
        for (i in im.indices) im[i] = -im[i]
        fourier.transform(re, im)
        for (i in re.indices) re[i] /= size.toDouble()
    }

    private val damp = SQRT2 * 50.0.pow(-d[Knob.RESONANCE].toDouble())

    /** Resposta do filtro do motor (parte real e imaginária) a [x] vezes o corte, já com a escala da transformada bilinear. */
    private fun response(x: Double): Pair<Double, Double> = when (d.filter) {
        FilterStyle.OFF -> 1.0 to 0.0
        FilterStyle.LOW -> {
            val (a, b) = low(x, 1 / 0.5412)
            val (c, e) = low(x, damp / (1.3066 * SQRT2))
            (a * c - b * e) to (a * e + b * c)
        }
        FilterStyle.HIGH -> low(x, damp).let { (a, b) -> -x * x * a to -x * x * b }
        FilterStyle.BAND -> low(x, damp).let { (a, b) -> -damp * x * b to damp * x * a }
    }

    private fun low(x: Double, k: Double): Pair<Double, Double> {
        val re = 1 - x * x
        val im = k * x
        val size = re * re + im * im
        return re / size to -im / size
    }

    /** O mesmo que [response], só a potência e sem criar objetos: é o miolo da conta de volume. */
    private fun passes(x: Double): Double {
        val xx = x * x
        fun lowPower(k: Double) = 1 / ((1 - xx) * (1 - xx) + k * k * xx)
        return when (d.filter) {
            FilterStyle.OFF -> 1.0
            FilterStyle.LOW -> lowPower(1 / 0.5412) * lowPower(damp / (1.3066 * SQRT2))
            FilterStyle.HIGH -> xx * xx * lowPower(damp)
            FilterStyle.BAND -> damp * damp * xx * lowPower(damp)
        }
    }

    // ---- volume ----

    /** O balanço, de -1 a 1. Os degraus são sorteados pelo motor: aqui vale o meio deles. */
    private fun swayAt(seconds: Double): Double {
        val turn = sin(2 * PI * d[Knob.SWAY_SPEED] * seconds)
        return when (d.sway) {
            SwayStyle.SMOOTH -> turn
            SwayStyle.ON_OFF -> if (turn >= 0) 1.0 else -1.0
            SwayStyle.STEPS -> 0.0
        }
    }

    private fun cutAt(seconds: Double, key: Double): Double {
        val opened = sweep * (1 - fall(seconds / d[Knob.SWEEP_TIME]))
        return (cut + follow * key + opened + swayBright * swayAt(seconds)).coerceIn(CUT_LOW, CUT_HIGH)
    }

    private fun envelopeAt(seconds: Double): Double {
        val attack = d[Knob.ATTACK].toDouble()
        val sustain = if (d.sustains) d[Knob.SUSTAIN].toDouble() else 0.0
        if (seconds >= attack) return 1 - (1 - sustain) * fall((seconds - attack) / d[Knob.DECAY])
        val x = seconds / attack
        return x * x * (3 - 2 * x)
    }

    /** Potência que o envelope e o volume que balança deixam passar. */
    private fun powerAt(seconds: Double): Double {
        val depth = swayVolume
        val swayed = (1 - depth / 2 * (1 - swayAt(seconds))).pow(2) + if (d.sway == SwayStyle.STEPS) depth * depth / 12 else 0.0
        return envelopeAt(seconds).pow(2) * swayed
    }

    /** LUFS que o motor daria à nota com ganho zero e força 0,8: a média do que se ouve ou, no que morre sozinho, o trecho mais forte. */
    private fun loudness(note: Double, breath: Double): Double {
        val key = (note - 60) / 12
        val hz = midiHz(note)
        val hiss = breath * breath * noisePower(note)
        val hops = ceil(holdSeconds(d) / HOP).toInt()
        val energy = DoubleArray(hops) { hop ->
            var sum = 0.0
            for (part in 0 until PARTS) {
                val t = (hop + (part + 0.5) / PARTS) * HOP
                sum += (tonePower(linesAt(t, note), hz, cutAt(t, key)) + hiss) * powerAt(t) / PARTS
            }
            2 * UNIT * UNIT * sum  // os dois lados
        }
        val blocks = DoubleArray(max(1, hops - 3)) { i -> (0..3).sumOf { energy.getOrElse(i + it) { 0.0 } } / 4 }
        val loudest = blocks.max()
        val heard = if (!steady(d)) loudest else blocks.average().let { mean -> blocks.filter { it > mean * 0.1 }.average() }
        return -0.691 + 10 * log10(max(heard, 1e-12))
    }

    private fun tonePower(lines: DoubleArray, hz: Double, cut: Double): Double {
        val g = warp(2.0.pow(cut))
        val step = hz / periods
        val last = min(lines.size - 1, floor(TOP_HZ / step).toInt())
        var sum = 0.0
        for (n in 1..last) {
            if (lines[n] < FAINT) continue
            val f = n * step
            sum += lines[n] * hearing(f) * passes(warp(f) / g)
        }
        return sum
    }

    /** Potência ouvida do sopro no nível 1, já pelo filtro que o afina com a nota. */
    private fun noisePower(note: Double): Double {
        val g = warp(min(BREATH_HZ * 2.0.pow((note - 60) / 12), 20_000.0))
        val k = SQRT2 * 50.0.pow(-BREATH_RES.toDouble())
        val density = 1.0 / 3 / 24_000  // um sorteio uniforme de -1 a 1 tem potência 1/3, espalhada por toda a faixa
        var sum = 0.0
        val points = 48
        for (i in 0 until points) {
            val f = 40 * 550.0.pow((i + 0.5) / points)
            val x = warp(f) / g
            sum += hearing(f) * k * k * x * x / ((1 - x * x).pow(2) + k * k * x * x) * f * ln(550.0) / points
        }
        return sum * density
    }

    /** Nível do ruído para o sopro ficar sempre à mesma distância do som, quaisquer que sejam as barras e o filtro. */
    private fun breathLevel(): Double {
        val amount = d[Knob.BREATH]
        if (amount <= 0f) return 0.0
        val below = BREATH_FLOOR_DB * (1 - sqrt(amount))
        val tone = tonePower(linesAt(1.0, 60.0), midiHz(60.0), cutAt(d[Knob.SWEEP_TIME].toDouble(), 0.0))
        return min(sqrt(tone / noisePower(60.0) * 10.0.pow(below / 10)), 2.0)
    }

    /** Pico provável com ganho zero, em dBFS: no fim do ataque e com o filtro já parado. */
    private fun peakDb(breath: Double): Double {
        val key = (notes[1] - 60) / 12
        val hiss = 3 * breath * sqrt(noisePower(notes[1]))
        var peak = 0.0
        for (seconds in doubleArrayOf(d[Knob.ATTACK].toDouble(), d[Knob.ATTACK] + d[Knob.SWEEP_TIME].toDouble())) {
            for (set in 0 until sets) {
                val re = shot(metalAt(seconds, notes[1]), set)
                throughFilter(re, DoubleArray(re.size), midiHz(notes[1]), cutAt(seconds, key))
                peak = max(peak, (re.maxOf { abs(it) } + hiss) * envelopeAt(seconds))
            }
        }
        // As cópias podem coincidir mais do que nos instantes sorteados.
        return 20 * log10(max(peak * UNIT * (if (copies > 1) 1.2 else 1.0), 1e-6))
    }

    companion object {
        const val TARGET_LUFS = -18.0

        /** Pico com força 0,8. A força 1,0 soma 3,5 dB e abre um pouco o filtro: ainda fica abaixo de -1 dBFS. */
        private const val PEAK_DB = -5.5

        /** `kUnitLevel` do motor: um seno nesta amplitude mede -18 LUFS. */
        private const val UNIT = 0.1364
        private const val GAIN_LIMIT = 24.0  // o maior ganho de um timbre, em dB, e o maior nível de um oscilador
        private const val LEVEL_LIMIT = 2.0
        private const val DIRT_DB = 30f

        private const val METAL_INDEX = 1.6f
        private const val METAL_RATIO = 3.5f  // a do sino tubular na síntese FM: parciais em 2,5 e 4,5 vezes a nota
        private const val METAL_SUSTAIN = 0.25f
        private const val METAL_KEY = 0.5f

        private const val DETUNE_LEAST = 8f  // cents
        private const val DETUNE_MOST = 32f

        private const val SUBSONIC_HZ = 24f

        private const val BREATH_HZ = 700f
        private const val BREATH_RES = 0.3f  // em volta da nota: mais largo, o ar vira chiado
        private const val BREATH_FLOOR_DB = -34.0
        private const val CHIFF_SECONDS = 0.12f
        private const val CHIFF_SUSTAIN = 0.7f

        private const val VIBRATO_DELAY = 0.18f
        private const val VIBRATO_RISE = 0.4f
        private const val FORCE_OCTAVES = 1f
        private const val SEND_LIMIT = 0.6f
        private const val RELEASE_LIMIT = 6f

        private val PURE = Metal(0.0, TimbreDesign.BARS)
        private const val GRID = 1024
        private const val HOP = 0.1  // o passo da norma de volume
        private const val PARTS = 3
        private const val UNISON_SETS = 4
        private const val INDEX_STEPS = 6
        private const val FAINT = 1e-7
        private const val GOLDEN = 0.6180339887498949
        private const val SQRT2 = 1.41421356
        private const val TOP_HZ = 22_000.0
        private const val CUT_LOW = 4.0  // 16 Hz a 20 kHz, em oitavas, como em RampedFilter::set
        private const val CUT_HIGH = 14.2877

        /** Oitavas de folga entre o corte e as barras a partir das quais o filtro pode ficar parado. */
        private const val KEY_FREE = 3.0
        private val SINE = DoubleArray(GRID) { sin(2 * PI * it / GRID) }

        /**
         * O volume que conta é o da nota presa, e não o do ataque. Com menos de um quarto (-12 dB) do ataque, quem se ouve é ele.
         */
        fun steady(d: TimbreDesign): Boolean = d[Knob.SUSTAIN] >= 0.25f

        /** Quanto tempo segurar uma nota para ouvir o timbre inteiro. */
        fun holdSeconds(d: TimbreDesign): Float = (d[Knob.ATTACK] * 1.2f + 0.9f).coerceIn(1f, 4f)

        fun midiHz(note: Double): Double = 440 * 2.0.pow((note - 69) / 12)

        /** Queda dos envelopes do motor, de 0 a 1, com a curva padrão de 0,7. */
        private fun fall(x: Double): Double = if (x >= 1) 1.0 else if (x <= 0) 0.0 else (1 - exp(-4.9 * x)) / (1 - exp(-4.9))

        private fun warp(hz: Double): Double = tan(PI * min(hz, 23_900.0) / 48_000)

        private fun read(cycle: DoubleArray, phase: Double): Double {
            val x = (phase - floor(phase)) * cycle.size
            val i = x.toInt()
            val a = cycle[i % cycle.size]
            return a + (cycle[(i + 1) % cycle.size] - a) * (x - i)
        }

        /** Quanto a norma BS.1770 ouve da potência em [hz]: os dois filtros dela, com os coeficientes para 48 kHz. */
        private fun hearing(hz: Double): Double {
            val at = (log2(max(hz, 10.0) / 10) * 24).toInt().coerceAtMost(HEARING.size - 1)
            return HEARING[at]
        }

        private val HEARING = DoubleArray(24 * 12) { i ->
            val w = 2 * PI * 10 * 2.0.pow((i + 0.5) / 24) / 48_000
            fun power(b0: Double, b1: Double, b2: Double, a1: Double, a2: Double): Double {
                fun size(x: Double, y: Double, z: Double) =
                    hypot(x + y * cos(w) + z * cos(2 * w), y * sin(w) + z * sin(2 * w)).pow(2)
                return size(b0, b1, b2) / size(1.0, a1, a2)
            }
            power(1.53512485958697, -2.69169618940638, 1.19839281085285, -1.69065929318241, 0.73248077421585) *
                power(1.0, -2.0, 1.0, -1.99004745483398, 0.99007225036621)
        }
    }
}
