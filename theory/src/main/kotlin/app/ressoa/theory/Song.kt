package app.ressoa.theory

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.IntArraySerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

/**
 * Uma música em notas. É o mesmo modelo para o catálogo, para o que o compositor escreve e para o arquivo `.ressoa`.
 *
 * O tempo conta em tiques: [PPQ] por semínima. Quem transforma tique em segundo é [TempoMap], e só ele.
 */
@Serializable
data class Song(
    val id: String,
    val title: String,
    val tracks: List<Track>,
    val lengthTicks: Int,
    val tempos: List<TempoMark> = listOf(TempoMark(0, 120.0)),
    val meters: List<MeterMark> = listOf(MeterMark(0, 4, 4)),
    val keys: List<KeyMark> = listOf(KeyMark(0, Key(0, false))),
    val sections: List<SectionMark> = emptyList(),
    val chords: List<ChordMark> = emptyList(),
    val composer: String = "",
    val year: String = "",
    /** Estilo do compositor automático ou da faixa eletrônica, quando houver. */
    val style: String? = null,
    val seed: Long? = null,
    /** 0 = reto; 1 = tercina cheia. Atrasa a segunda metade de cada par do grão [swingGrid] (em tiques). */
    val swing: Float = 0f,
    val swingGrid: Int = PPQ / 4,
    val master: MasterSound = MasterSound(),
    val version: Int = FORMAT_VERSION,
) {
    val key: Key get() = keys.first().key
    val noteCount: Int get() = tracks.sumOf { it.notes.size }

    /** Quanto dura na velocidade normal. */
    val seconds: Double get() = TempoMap(this).seconds(lengthTicks)

    fun track(role: Role): Track? = tracks.firstOrNull { it.role == role }

    companion object {
        const val PPQ = 480
        const val FORMAT_VERSION = 1

        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
            explicitNulls = false
        }

        fun decode(text: String): Song = json.decodeFromString(serializer(), text)
    }

    fun encode(): String = json.encodeToString(serializer(), this)
}

@Serializable
data class TempoMark(val tick: Int, val bpm: Double)

@Serializable
data class MeterMark(val tick: Int, val beats: Int, val unit: Int) {
    val barTicks: Int get() = Song.PPQ * 4 * beats / unit
}

@Serializable
data class KeyMark(val tick: Int, val key: Key)

@Serializable
data class ChordMark(val tick: Int, val chord: Chord)

@Serializable
data class SectionMark(val tick: Int, val kind: SectionKind, val label: String = "")

/** Papel do trecho na música. O visual troca de efeito nas mudanças e o motor sabe onde fica o próximo drop. */
@Serializable
enum class SectionKind { INTRO, A, B, C, BRIDGE, BUILD, DROP, BREAK, OUTRO }

/** O que a faixa faz na música. As roupagens escolhem o timbre por aqui, e o visual escolhe o material. */
@Serializable
enum class Role { MELODY, COUNTER, HARMONY, PAD, ARPEGGIO, BASS, SUB, DRUMS, EFFECTS }

@Serializable
data class Track(
    val role: Role,
    /** Identificador do timbre ou, na bateria, do conjunto de peças. */
    val timbre: String,
    @Serializable(with = NotesSerializer::class) val notes: List<Note>,
    val name: String = "",
    val sound: TrackSound = TrackSound(),
    val automation: List<AutomationLane> = emptyList(),
)

/** Mesa de som da faixa. Ganho em decibéis; envios de 0 a 1. */
@Serializable
data class TrackSound(
    val gainDb: Float = 0f,
    val pan: Float = 0f,
    val reverb: Float = 0.15f,
    val delay: Float = 0f,
    val chorus: Float = 0f,
    val lowCutHz: Float = 0f,
    val highCutHz: Float = 0f,
    val drive: Float = 0f,
    /** Quanto a faixa se abaixa a cada bumbo, de 0 a 1. */
    val sidechain: Float = 0f,
    /** Junta os dois lados abaixo de 120 Hz; no sub, na faixa inteira. */
    val mono: Boolean = false,
    /** Notas em sequência deslizam de uma para a outra sem novo ataque. */
    val legato: Boolean = false,
)

@Serializable
data class MasterSound(
    val reverbSize: Float = 0.5f,
    val reverbDamp: Float = 0.5f,
    /** Tempo do eco em batidas: 0,75 é a colcheia pontuada. */
    val delayBeats: Float = 0.75f,
    val delayFeedback: Float = 0.35f,
    val glue: Float = 0.3f,
    /** Volume da música inteira, medido para todas soarem com a mesma força. */
    val gainDb: Float = 0f,
)

@Serializable
enum class AutomationTarget {
    @SerialName("vol") GAIN_DB,
    @SerialName("lp") LOW_PASS_HZ,
    @SerialName("hp") HIGH_PASS_HZ,
    @SerialName("res") RESONANCE,
    @SerialName("rev") REVERB,
    @SerialName("dly") DELAY,
    @SerialName("drv") DRIVE,
    @SerialName("pan") PAN,
    @SerialName("bend") PITCH_SEMITONES,
    @SerialName("mod") MODULATION,
}

/** Curva que move um controle ao longo da música. Entre dois pontos o valor anda em linha reta (Hz, em oitavas). */
@Serializable
data class AutomationLane(val target: AutomationTarget, val points: List<AutomationPoint>)

@Serializable
data class AutomationPoint(@SerialName("t") val tick: Int, @SerialName("v") val value: Float)

/** Altura em número MIDI (60 é o Dó4), força de 1 a 127. */
data class Note(val start: Int, val length: Int, val pitch: Int, val velocity: Int) {
    val end: Int get() = start + length
}

/** Guarda as notas como uma lista corrida de inteiros: uma música de 3 minutos cabe em poucos quilobytes. */
object NotesSerializer : KSerializer<List<Note>> {
    private val ints = IntArraySerializer()
    override val descriptor: SerialDescriptor = ints.descriptor

    override fun serialize(encoder: Encoder, value: List<Note>) {
        val out = IntArray(value.size * 4)
        value.forEachIndexed { i, n ->
            out[i * 4] = n.start
            out[i * 4 + 1] = n.length
            out[i * 4 + 2] = n.pitch
            out[i * 4 + 3] = n.velocity
        }
        encoder.encodeSerializableValue(ints, out)
    }

    override fun deserialize(decoder: Decoder): List<Note> {
        val data = decoder.decodeSerializableValue(ints)
        require(data.size % 4 == 0) { "lista de notas incompleta: ${data.size} números" }
        return List(data.size / 4) { Note(data[it * 4], data[it * 4 + 1], data[it * 4 + 2], data[it * 4 + 3]) }
    }
}
