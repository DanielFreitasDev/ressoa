package app.ressoa.engine.factory

import app.ressoa.engine.Patch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Um timbre da Fábrica: 32 barras de harmônicos, dois jeitos de escolher ([filter] e [sway]) e um valor para cada [Knob].
 *
 * É imutável e está sempre dentro das faixas: quem escreve um valor de fora recebe o mais próximo. Para mexer:
 *
 * ```
 * val softer = design.with(Knob.ATTACK, 0.4f).withBar(4, 0f)
 * bank.put(id, softer.patch())          // toca
 * canvas.draw(softer.wave(256))         // desenha
 * timbres.save(name, SavedTimbre.DESIGN, softer.toJson())
 * ```
 *
 * [patch] leva alguns milissegundos: chame fora da thread da interface enquanto o dedo arrasta. [wave] cabe em um quadro.
 */
@Serializable(with = TimbreDesignSerializer::class)
class TimbreDesign private constructor(
    /** Força de cada harmônico, de 0 a 1. São sempre [BARS]; a primeira é a própria nota. */
    val bars: List<Float>,
    val filter: FilterStyle,
    val sway: SwayStyle,
    private val values: List<Float>,
) {
    private val sound by lazy(LazyThreadSafetyMode.PUBLICATION) { DesignSound(this) }

    /** O que o app abre na primeira vez. */
    constructor() : this(fitBars(FIRST_BARS), FilterStyle.LOW, SwayStyle.SMOOTH, Knob.entries.map { it.base })

    operator fun get(knob: Knob): Float = values[knob.ordinal]

    fun with(knob: Knob, value: Float) =
        TimbreDesign(bars, filter, sway, values.toMutableList().also { it[knob.ordinal] = knob.fit(value) })

    fun with(filter: FilterStyle) = TimbreDesign(bars, filter, sway, values)

    fun with(sway: SwayStyle) = TimbreDesign(bars, filter, sway, values)

    /** Barras que faltam ficam em zero, e as que sobram são ignoradas. */
    fun withBars(bars: List<Float>) = TimbreDesign(fitBars(bars), filter, sway, values)

    fun withBar(index: Int, value: Float) = withBars(bars.mapIndexed { i, old -> if (i == index) value else old })

    /** A nota continua soando enquanto a tecla está presa. */
    val sustains: Boolean get() = this[Knob.SUSTAIN] > SILENT_SUSTAIN

    /** O timbre pronto para o motor, no volume de todos os outros: perto de -18 LUFS com força 0,8. */
    fun patch(): Patch = sound.patch()

    /**
     * Um ciclo da nota sustentada no dó central, de -1 a 1, com [points] pontos: barras, sujeira e filtro. Vem da conta que
     * gera o som. O que não cabe em um ciclo (sopro, uníssono, metal e movimento) fica de fora.
     */
    fun wave(points: Int = 256): FloatArray = sound.wave(points)

    fun toJson(): String = Json.encodeToString(TimbreDesignSerializer, this)

    override fun equals(other: Any?): Boolean =
        other is TimbreDesign && bars == other.bars && filter == other.filter && sway == other.sway && values == other.values

    override fun hashCode(): Int = 31 * (31 * (31 * bars.hashCode() + filter.hashCode()) + sway.hashCode()) + values.hashCode()

    override fun toString(): String = toJson()

    companion object {
        const val BARS = 32

        /** Abaixo disto (-26 dB) o que sobra com a tecla presa já não conta como nota. */
        private const val SILENT_SUSTAIN = 0.05f
        private val FIRST_BARS = listOf(1f, 0.5f, 0.35f, 0.22f, 0.16f, 0.1f, 0.07f, 0.05f)

        /** Barras e controles de uma vez; o que não for dito fica no padrão. */
        fun of(
            bars: List<Float>, filter: FilterStyle = FilterStyle.LOW, sway: SwayStyle = SwayStyle.SMOOTH, vararg knobs: Pair<Knob, Float>,
        ): TimbreDesign {
            val given = knobs.toMap()
            return TimbreDesign(fitBars(bars), filter, sway, Knob.entries.map { it.fit(given[it] ?: it.base) })
        }

        /**
         * Lê o que [toJson] escreveu, em qualquer versão do app. Campo desconhecido é ignorado, e valor estranho vira o padrão
         * ou o mais próximo da faixa. Só devolve nulo quando [text] não é um objeto JSON.
         */
        fun fromJson(text: String): TimbreDesign? = try {
            (Json.parseToJsonElement(text) as? JsonObject)?.let(::read)
        } catch (_: SerializationException) {
            null
        }

        internal fun read(json: JsonObject): TimbreDesign {
            val bars = (json["bars"] as? JsonArray)?.map { number(it) ?: 0f } ?: FIRST_BARS
            val filter = FilterStyle.entries.firstOrNull { it.key == text(json["filter"]) } ?: FilterStyle.LOW
            val sway = SwayStyle.entries.firstOrNull { it.key == text(json["sway"]) } ?: SwayStyle.SMOOTH
            return TimbreDesign(fitBars(bars), filter, sway, Knob.entries.map { it.fit(number(json[it.key]) ?: it.base) })
        }

        private fun text(json: JsonElement?) = (json as? JsonPrimitive)?.content
        private fun number(json: JsonElement?) = text(json)?.toFloatOrNull()

        private fun fitBars(bars: List<Float>): List<Float> =
            List(BARS) { i -> bars.getOrNull(i)?.takeUnless { it.isNaN() }?.coerceIn(0f, 1f) ?: 0f }
    }
}

/** Escreve todos os controles, mesmo os que estão no padrão: mudar um padrão no futuro não pode mudar o som de um timbre salvo. */
internal object TimbreDesignSerializer : KSerializer<TimbreDesign> {
    private const val VERSION = 1

    override val descriptor: SerialDescriptor = JsonObject.serializer().descriptor

    override fun serialize(encoder: Encoder, value: TimbreDesign) = encoder.encodeSerializableValue(
        JsonObject.serializer(),
        buildJsonObject {
            put("v", JsonPrimitive(VERSION))
            put("bars", JsonArray(value.bars.map(::JsonPrimitive)))
            put("filter", JsonPrimitive(value.filter.key))
            put("sway", JsonPrimitive(value.sway.key))
            Knob.entries.forEach { put(it.key, JsonPrimitive(value[it])) }
        },
    )

    override fun deserialize(decoder: Decoder): TimbreDesign {
        val json = decoder.decodeSerializableValue(JsonElement.serializer())
        return (json as? JsonObject)?.let(TimbreDesign::read) ?: TimbreDesign()
    }
}
