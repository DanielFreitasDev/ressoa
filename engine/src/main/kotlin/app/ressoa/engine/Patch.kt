package app.ressoa.engine

import kotlin.reflect.KProperty

/** Ondas dos osciladores. A ordem é a do motor. */
enum class OscWave {
    SINE, TRIANGLE, SQUARE, SAW, SAW_DOWN, PULSE, HALF_SINE, STAIRS, WHITE_NOISE, PINK_NOISE, BROWN_NOISE,

    /** Onda própria: um ciclo desenhado ou uma lista de harmônicos. */
    DRAWN,

    /** Seis quadradas em razões quebradas, como nos chimbais da 808. */
    METAL,
}

/** Onde um oscilador começa: onde o ciclo estiver, sempre no mesmo ponto ou em um ponto sorteado. */
enum class PhaseMode { FREE, FIXED, RANDOM }

/** Por onde um som passa. [FILTERS] são os dois, em série ou em paralelo. */
enum class SourceRoute { FILTERS, FILTER0, FILTER1, DIRECT }

enum class VoiceFilter { OFF, LOW_PASS, HIGH_PASS, BAND_PASS, NOTCH, LOW_PASS24, LADDER }

enum class DriveKind { OFF, TANH, FOLD, CLIP }

/** Distorção antes, entre ou depois dos filtros. */
enum class DriveAt { BEFORE, MIDDLE, AFTER }

/** Várias notas; uma só, atacando de novo; ou uma só, ligando as notas. */
enum class MonoMode { POLY, RETRIGGER, LEGATO }

/** Quem comanda. [WHEEL] é a modulação do canal, [FORCE] a força da nota e [PROGRESS] quanto dela já passou. */
enum class ModSource { ENV, LFO0, LFO1, WHEEL, FORCE, PROGRESS }

/**
 * O que é comandado, e em que unidade: [PITCH] em semitons; [CUT0], [CUT1], [RATE0] e [RATE1] em oitavas; [PAN] em lados;
 * [WIDTH] somada à largura; [VOWEL] em vogais; [DRIVE] em dB.
 *
 * [GAIN], [FM], [DEPTH0] e [DEPTH1] são portas, de -1 a 1: em 1 fecham quando a origem está em zero; em -1, quando está cheia.
 */
enum class ModDest { PITCH, CUT0, CUT1, GAIN, PAN, WIDTH, FM, VOWEL, RATE0, RATE1, DEPTH0, DEPTH1, DRIVE }

/** Números de cada parâmetro, iguais aos de `patch.h`. */
internal object PatchParam {
    const val OSC = 0
    const val OSC_STRIDE = 32
    const val FM = 128
    const val FM_KEY = 144
    const val MODAL_LEVEL = 148
    const val MODAL_ROUTE = 149
    const val MODAL_HZ = 150
    const val MODAL_VELOCITY = 151
    const val MODAL_KEY = 152
    const val MODAL_RATIO = 156
    const val MODAL_GAIN = 164
    const val MODAL_DECAY = 172
    const val STRING_LEVEL = 180
    const val STRING_ROUTE = 181
    const val STRING_DECAY = 182
    const val STRING_BRIGHT = 183
    const val STRING_PICK = 184
    const val STRING_NOISE = 185
    const val STRING_VELOCITY = 186
    const val FILTER_PARALLEL = 188
    const val FILTER = 192
    const val FILTER_STRIDE = 8
    const val VOWEL_MIX = 208
    const val VOWEL = 209
    const val VOWEL_SHIFT = 210
    const val VOWEL_SHARP = 211
    const val DRIVE_KIND = 212
    const val DRIVE_DB = 213
    const val DRIVE_AT = 214
    const val AMP_ATTACK = 216
    const val ENV_ATTACK = 224
    const val LFO = 232
    const val LFO_STRIDE = 8
    const val BURST_COUNT = 248
    const val BURST_GAP = 249
    const val BURST_DECAY = 250
    const val DROP_SEMIS = 252
    const val DROP_TIME = 253
    const val DROP2_SEMIS = 254
    const val DROP2_TIME = 255
    const val PROGRESS_SECONDS = 256
    const val PROGRESS_CURVE = 257
    const val ARP_COUNT = 258
    const val ARP_HZ = 259
    const val ARP1 = 260
    const val GAIN = 264
    const val PAN = 265
    const val VELOCITY = 266
    const val MONO = 267
    const val GLIDE = 268
    const val ONE_SHOT = 269
    const val ACCENT_AT = 270
    const val ACCENT_DB = 271
    const val ACCENT_DECAY = 272
    const val ACCENT_CUT = 273
    const val ACCENT_RES = 274
    const val SEND_REVERB = 276
    const val SEND_DELAY = 277
    const val SEND_CHORUS = 278
    const val MATRIX = 288
    const val DEST_STRIDE = 16
    const val PATCH_PARAM_COUNT = 384
}

/** Dentro do bloco de cada oscilador. */
internal object OscParam {
    const val WAVE = 0
    const val LEVEL = 1
    const val SEMIS = 2
    const val CENTS = 3
    const val HZ = 4
    const val WIDTH = 5
    const val UNISON = 6
    const val DETUNE = 7
    const val SPREAD = 8
    const val PHASE_MODE = 9
    const val PHASE = 10
    const val ATTACK = 11
    const val DECAY = 12
    const val SUSTAIN = 13
    const val RELEASE = 14
    const val CURVE = 15
    const val VELOCITY = 16
    const val ROUTE = 17
    const val PAN = 18
}

internal object FilterParam {
    const val KIND = 0
    const val CUT = 1
    const val RES = 2
    const val KEY = 3
    const val DRIVE = 4
}

internal object LfoParam {
    const val SHAPE = 0
    const val HZ = 1
    const val BEATS = 2
    const val PHASE = 3
    const val DELAY = 4
    const val RISE = 5
}

/**
 * Um timbre de síntese pronto para o motor. Só guarda o que foi escrito: o resto fica no padrão do motor, e um valor fora
 * da faixa é trazido para dentro dela.
 */
class Patch internal constructor(
    internal val values: FloatArray,
    internal val cycles: Array<FloatArray?>,
    internal val harmonics: Array<FloatArray?>,
) {
    /** Parâmetros fora da faixa, para os testes acusarem um timbre que não soa como foi escrito. */
    fun outOfRange(): List<String> {
        val specs = NativeInstruments.patchSpecs()
        return values.indices.filter { !values[it].isNaN() && values[it] !in specs[it * 3]..specs[it * 3 + 1] }
            .map { "parâmetro $it: ${values[it]} fora de ${specs[it * 3]}..${specs[it * 3 + 1]}" }
    }
}

/**
 * Monta um timbre. Com [base], parte de outro e muda só o que for escrito.
 *
 * ```
 * val acid = patch {
 *     osc(0) { wave = OscWave.SAW }
 *     filter(0) { kind = VoiceFilter.LADDER; cut = 260f; res = 0.8f }
 *     env { decay = 0.22f; sustain = 0f }
 *     link(ModSource.ENV, ModDest.CUT0, 3.2f)
 * }
 * ```
 */
fun patch(base: Patch? = null, build: PatchBuilder.() -> Unit): Patch {
    val builder = PatchBuilder(
        base?.values?.copyOf() ?: FloatArray(PatchParam.PATCH_PARAM_COUNT) { Float.NaN },
        base?.cycles?.copyOf() ?: arrayOfNulls(PatchBuilder.OSCS),
        base?.harmonics?.copyOf() ?: arrayOfNulls(PatchBuilder.OSCS),
    )
    builder.build()
    return Patch(builder.values, builder.cycles, builder.harmonics)
}

@DslMarker
annotation class PatchDsl

/** Um trecho da lista de parâmetros. Ler um número que ninguém escreveu devolve NaN: quem sabe o padrão é o motor. */
@PatchDsl
abstract class PatchPart internal constructor(internal val values: FloatArray, internal val first: Int)

private class Number(private val at: Int) {
    operator fun getValue(part: PatchPart, property: KProperty<*>): Float = part.values[part.first + at]
    operator fun setValue(part: PatchPart, property: KProperty<*>, value: Float) {
        part.values[part.first + at] = value
    }
}

private class Choice<E : Enum<E>>(private val at: Int, private val all: List<E>, private val base: E) {
    operator fun getValue(part: PatchPart, property: KProperty<*>): E =
        part.values[part.first + at].let { if (it.isNaN()) base else all[it.toInt()] }

    operator fun setValue(part: PatchPart, property: KProperty<*>, value: E) {
        part.values[part.first + at] = value.ordinal.toFloat()
    }
}

class OscPart internal constructor(
    values: FloatArray, private val index: Int, private val cycles: Array<FloatArray?>, private val harmonics: Array<FloatArray?>,
) : PatchPart(values, PatchParam.OSC + index * PatchParam.OSC_STRIDE) {
    var wave: OscWave by Choice(OscParam.WAVE, OscWave.entries, OscWave.SINE)

    /** De 0 a 2. O oscilador 0 nasce em 1 e os outros em 0; um modulador de FM pode ficar em 0. */
    var level: Float by Number(OscParam.LEVEL)
    var semis: Float by Number(OscParam.SEMIS)
    var cents: Float by Number(OscParam.CENTS)

    /** Frequência fixa, sem seguir a nota. Em ruído, quantos sorteios por segundo. */
    var hz: Float by Number(OscParam.HZ)

    /** Largura do pulso, de 0,02 a 0,98. */
    var width: Float by Number(OscParam.WIDTH)

    /** De 1 a 9 cópias. */
    var unison: Int
        get() = values[first + OscParam.UNISON].let { if (it.isNaN()) 1 else it.toInt() }
        set(value) { values[first + OscParam.UNISON] = value.toFloat() }

    /** Cents entre o centro e a cópia mais afastada. */
    var detune: Float by Number(OscParam.DETUNE)

    /** Abertura das cópias no estéreo, de 0 a 1. Em ruído, quanto um lado difere do outro. */
    var spread: Float by Number(OscParam.SPREAD)
    var phaseMode: PhaseMode by Choice(OscParam.PHASE_MODE, PhaseMode.entries, PhaseMode.RANDOM)
    var phase: Float by Number(OscParam.PHASE)

    var attack: Float by Number(OscParam.ATTACK)
    var decay: Float by Number(OscParam.DECAY)
    var sustain: Float by Number(OscParam.SUSTAIN)

    /** Zero não cai ao soltar. */
    var release: Float by Number(OscParam.RELEASE)
    var curve: Float by Number(OscParam.CURVE)

    /** Quanto a força da nota muda o nível e a FM deste oscilador, de 0 a 1. */
    var velocity: Float by Number(OscParam.VELOCITY)
    var route: SourceRoute by Choice(OscParam.ROUTE, SourceRoute.entries, SourceRoute.FILTERS)
    var pan: Float by Number(OscParam.PAN)

    /** Começa sempre em [at] do ciclo, de 0 a 1. */
    fun fixedPhase(at: Float = 0f) {
        phaseMode = PhaseMode.FIXED
        phase = at
    }

    /** Onda própria pela força de cada harmônico, a começar pela fundamental. */
    fun harmonics(vararg amplitudes: Float) {
        wave = OscWave.DRAWN
        cycles[index] = null
        harmonics[index] = amplitudes
    }

    /** Onda própria por um ciclo desenhado, com qualquer número de pontos. */
    fun cycle(points: FloatArray) {
        wave = OscWave.DRAWN
        harmonics[index] = null
        cycles[index] = points.copyOf()
    }
}

/** Curvas de -1 a 1: 0 é reta, positivo anda depressa no começo. */
class EnvPart internal constructor(values: FloatArray, first: Int) : PatchPart(values, first) {
    var attack: Float by Number(0)
    var hold: Float by Number(1)
    var decay: Float by Number(2)
    var sustain: Float by Number(3)
    var release: Float by Number(4)
    var attackCurve: Float by Number(5)
    var curve: Float by Number(6)
}

class FilterPart internal constructor(values: FloatArray, index: Int) :
    PatchPart(values, PatchParam.FILTER + index * PatchParam.FILTER_STRIDE) {
    var kind: VoiceFilter by Choice(FilterParam.KIND, VoiceFilter.entries, VoiceFilter.OFF)

    /** Hz. */
    var cut: Float by Number(FilterParam.CUT)

    /** De 0 a 1. Na escada, acima de 0,8 o filtro canta sozinho. */
    var res: Float by Number(FilterParam.RES)

    /** Quanto o corte acompanha a altura; 1 anda junto com a nota. */
    var key: Float by Number(FilterParam.KEY)

    /** dB que entram na saturação da escada. */
    var drive: Float by Number(FilterParam.DRIVE)
}

class LfoPart internal constructor(values: FloatArray, index: Int) :
    PatchPart(values, PatchParam.LFO + index * PatchParam.LFO_STRIDE) {
    var shape: LfoShape by Choice(LfoParam.SHAPE, LfoShape.entries, LfoShape.SINE)
    var hz: Float by Number(LfoParam.HZ)

    /** Batidas por volta, preso ao andamento da música. Zero usa [hz]. */
    var beats: Float by Number(LfoParam.BEATS)
    var phase: Float by Number(LfoParam.PHASE)

    /** Segundos até começar e até chegar à profundidade cheia. */
    var delay: Float by Number(LfoParam.DELAY)
    var rise: Float by Number(LfoParam.RISE)
}

/** Lâminas, sinos e tambores: até 8 parciais que decaem cada um no seu tempo. */
class ModalPart internal constructor(values: FloatArray) : PatchPart(values, 0) {
    var level: Float by Number(PatchParam.MODAL_LEVEL)
    var route: SourceRoute by Choice(PatchParam.MODAL_ROUTE, SourceRoute.entries, SourceRoute.FILTERS)

    /** Frequência fixa, sem seguir a nota. */
    var hz: Float by Number(PatchParam.MODAL_HZ)

    /** Quanto a força da nota acende os parciais agudos, de 0 a 2. */
    var velocity: Float by Number(PatchParam.MODAL_VELOCITY)

    /** Quanto as notas agudas morrem mais cedo, de 0 a 2. */
    var key: Float by Number(PatchParam.MODAL_KEY)

    private var count = 0

    /** Mais um parcial: múltiplo da nota, volume de 0 a 1 e segundos até cair 60 dB. */
    fun partial(ratio: Float, gain: Float, decay: Float) {
        require(count < PARTIALS) { "só cabem $PARTIALS parciais" }
        if (count == 0) for (i in 0 until PARTIALS) values[PatchParam.MODAL_GAIN + i] = 0f
        values[PatchParam.MODAL_RATIO + count] = ratio
        values[PatchParam.MODAL_GAIN + count] = gain
        values[PatchParam.MODAL_DECAY + count] = decay
        count++
    }

    private companion object {
        const val PARTIALS = 8
    }
}

/** Corda dedilhada. */
class StringPart internal constructor(values: FloatArray) : PatchPart(values, 0) {
    var level: Float by Number(PatchParam.STRING_LEVEL)
    var route: SourceRoute by Choice(PatchParam.STRING_ROUTE, SourceRoute.entries, SourceRoute.FILTERS)

    /** Segundos até a nota cair 60 dB. */
    var decay: Float by Number(PatchParam.STRING_DECAY)
    var bright: Float by Number(PatchParam.STRING_BRIGHT)

    /** Onde a corda é tocada: 0,02 perto da ponte, 0,5 no meio. */
    var pick: Float by Number(PatchParam.STRING_PICK)

    /** Quanto do toque é ruído, de 0 a 1. */
    var noise: Float by Number(PatchParam.STRING_NOISE)

    /** Quanto a força da nota abre o brilho, de 0 a 1. */
    var velocity: Float by Number(PatchParam.STRING_VELOCITY)
}

/** Boca que passa de uma vogal a outra. */
class VowelPart internal constructor(values: FloatArray) : PatchPart(values, 0) {
    /** De 0 (som direto) a 1. */
    var mix: Float by Number(PatchParam.VOWEL_MIX)

    /** U = 0, O = 1, A = 2, E = 3, I = 4, com passagem entre elas. */
    var at: Float by Number(PatchParam.VOWEL)

    /** Tamanho da boca em semitons: positivo é menor, como o de uma criança. */
    var shift: Float by Number(PatchParam.VOWEL_SHIFT)

    /** Quanto as ressonâncias são estreitas, de 0,25 a 4. */
    var sharp: Float by Number(PatchParam.VOWEL_SHARP)
}

/** Mais [db] sujam mais, sem mudar o volume. */
class DrivePart internal constructor(values: FloatArray) : PatchPart(values, 0) {
    var kind: DriveKind by Choice(PatchParam.DRIVE_KIND, DriveKind.entries, DriveKind.OFF)
    var db: Float by Number(PatchParam.DRIVE_DB)
    var at: DriveAt by Choice(PatchParam.DRIVE_AT, DriveAt.entries, DriveAt.AFTER)
}

/** Notas a partir de uma força soam mais fortes, mais abertas e mais curtas, como na 303. */
class AccentPart internal constructor(values: FloatArray) : PatchPart(values, 0) {
    /** Força a partir da qual a nota é acentuada, de 0 a 1. Acima de 1, nunca. */
    var from: Float by Number(PatchParam.ACCENT_AT)
    var db: Float by Number(PatchParam.ACCENT_DB)

    /** Por quanto multiplica os tempos de queda, de 0,05 a 1. */
    var decay: Float by Number(PatchParam.ACCENT_DECAY)

    /** Oitavas a mais no corte dos filtros. */
    var cut: Float by Number(PatchParam.ACCENT_CUT)
    var res: Float by Number(PatchParam.ACCENT_RES)
}

/** Osciladores, filtros e LFOs são contados a partir de zero. Tempos em segundos. */
class PatchBuilder internal constructor(
    values: FloatArray, internal val cycles: Array<FloatArray?>, internal val harmonics: Array<FloatArray?>,
) : PatchPart(values, 0) {
    /** dB. Um seno em zero, com força 0,8, soa em -18 LUFS. */
    var gain: Float by Number(PatchParam.GAIN)
    var pan: Float by Number(PatchParam.PAN)

    /** Quanto a força da nota muda o volume, de 0 a 1. */
    var velocity: Float by Number(PatchParam.VELOCITY)
    var mono: MonoMode by Choice(PatchParam.MONO, MonoMode.entries, MonoMode.POLY)

    /** Segundos de uma nota até a outra, quando elas se ligam. */
    var glide: Float by Number(PatchParam.GLIDE)

    /** Toca até o fim mesmo se a tecla for solta. */
    var oneShot: Boolean
        get() = values[PatchParam.ONE_SHOT] >= 0.5f
        set(value) { values[PatchParam.ONE_SHOT] = if (value) 1f else 0f }

    /** Os filtros trabalham lado a lado, em vez de um depois do outro. */
    var parallelFilters: Boolean
        get() = values[PatchParam.FILTER_PARALLEL] >= 0.5f
        set(value) { values[PatchParam.FILTER_PARALLEL] = if (value) 1f else 0f }

    /** Oitavas de índice de FM perdidas a cada oitava acima do dó central. */
    var fmKey: Float by Number(PatchParam.FM_KEY)

    /** Envio próprio aos efeitos, de 0 a 1, somado ao do canal. */
    var reverb: Float by Number(PatchParam.SEND_REVERB)
    var delay: Float by Number(PatchParam.SEND_DELAY)
    var chorus: Float by Number(PatchParam.SEND_CHORUS)

    fun osc(index: Int, build: OscPart.() -> Unit) = OscPart(values, checked(index, OSCS), cycles, harmonics).build()
    fun filter(index: Int, build: FilterPart.() -> Unit) = FilterPart(values, checked(index, 2)).build()
    fun lfo(index: Int, build: LfoPart.() -> Unit) = LfoPart(values, checked(index, 2)).build()
    fun modal(build: ModalPart.() -> Unit) = ModalPart(values).build()
    fun string(build: StringPart.() -> Unit) = StringPart(values).build()
    fun vowel(build: VowelPart.() -> Unit) = VowelPart(values).build()
    fun drive(build: DrivePart.() -> Unit) = DrivePart(values).build()
    fun accent(build: AccentPart.() -> Unit) = AccentPart(values).build()

    /** Envelope do volume. */
    fun amp(build: EnvPart.() -> Unit) = EnvPart(values, PatchParam.AMP_ATTACK).build()

    /** Envelope livre, para usar em [link]. */
    fun env(build: EnvPart.() -> Unit) = EnvPart(values, PatchParam.ENV_ATTACK).build()

    /** O oscilador [from] modula a fase do [to] em até [index] radianos. Os dois podem ser o mesmo. */
    fun fm(from: Int, to: Int, index: Float) {
        values[PatchParam.FM + checked(from, OSCS) * OSCS + checked(to, OSCS)] = index
    }

    fun link(from: ModSource, to: ModDest, amount: Float) {
        values[PatchParam.MATRIX + from.ordinal * PatchParam.DEST_STRIDE + to.ordinal] = amount
    }

    /** [count] ataques seguidos, como em uma palma; só o último tem a cauda inteira. */
    fun burst(count: Int, gap: Float, decay: Float) {
        values[PatchParam.BURST_COUNT] = count.toFloat()
        values[PatchParam.BURST_GAP] = gap
        values[PatchParam.BURST_DECAY] = decay
    }

    /** A nota começa [semis] acima e cai; [time] é quanto leva para restar um terço (1/e) do caminho. */
    fun drop(semis: Float, time: Float) {
        values[PatchParam.DROP_SEMIS] = semis
        values[PatchParam.DROP_TIME] = time
    }

    /** Uma segunda queda, somada à primeira: o estalo do bumbo. */
    fun drop2(semis: Float, time: Float) {
        values[PatchParam.DROP2_SEMIS] = semis
        values[PatchParam.DROP2_TIME] = time
    }

    /** Quanto dura o [ModSource.PROGRESS] quando a nota é tocada ao vivo e ninguém sabe quando vai acabar. */
    fun progress(seconds: Float, curve: Float = 0f) {
        values[PatchParam.PROGRESS_SECONDS] = seconds
        values[PatchParam.PROGRESS_CURVE] = curve
    }

    /** Alterna a nota com mais uma a três, [hz] vezes por segundo, como os acordes de um console de 8 bits. */
    fun arp(hz: Float, vararg semis: Float) {
        require(semis.size in 1..3) { "o arpejo soma de 1 a 3 notas" }
        values[PatchParam.ARP_COUNT] = semis.size + 1f
        values[PatchParam.ARP_HZ] = hz
        semis.forEachIndexed { i, s -> values[PatchParam.ARP1 + i] = s }
    }

    private fun checked(index: Int, count: Int): Int {
        require(index in 0 until count) { "o número $index não existe: vai de 0 a ${count - 1}" }
        return index
    }

    internal companion object {
        const val OSCS = 4
    }
}
