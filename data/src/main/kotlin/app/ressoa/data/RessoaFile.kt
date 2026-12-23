package app.ressoa.data

import app.ressoa.engine.ToneSettings
import app.ressoa.engine.WaveKind
import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.ToneTimbre
import app.ressoa.engine.factory.ToyTimbre
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import java.io.InputStream

/** Por que um arquivo não pôde ser aberto ou gerado. A tela escolhe a frase. */
enum class RessoaFileError {
    TOO_LARGE,
    NOT_RESSOA,
    DAMAGED,
    /** Feito por uma versão mais nova do app. */
    NEWER_VERSION,
    OUT_OF_LIMITS,
}

class RessoaFileException(val error: RessoaFileError, cause: Throwable? = null) : Exception(error.name, cause)

@Serializable
data class FileTimbre(val id: String, val name: String, val kind: String, val data: JsonElement)

@Serializable
data class FileDrawing(val id: String, val name: String, val points: List<Float>)

/** O arquivo `.ressoa`: uma música com os timbres e desenhos que ela usa. */
@Serializable
data class RessoaFile(
    val song: Song,
    val timbres: List<FileTimbre> = emptyList(),
    val drawings: List<FileDrawing> = emptyList(),
) {
    fun toBytes(): ByteArray {
        val body = Song.json.encodeToJsonElement(this) as JsonObject
        val header = mapOf("format" to JsonPrimitive(FORMAT), "version" to JsonPrimitive(VERSION))
        val bytes = JsonObject(header + body).toString().encodeToByteArray()
        if (bytes.size > MAX_BYTES) fail(RessoaFileError.TOO_LARGE)
        return bytes
    }

    companion object {
        const val EXTENSION = "ressoa"
        const val VERSION = 1
        const val MAX_BYTES = 5 * 1024 * 1024
        const val MAX_TRACKS = 16
        const val MAX_NOTES = 100_000

        const val MAX_TICKS = 10_000_000
        const val MAX_SECONDS = 30 * 60

        /** A régua do editor escreve um número por compasso: centenas de milhares deles a prenderiam por muitos segundos. */
        const val MAX_BARS = 4_000

        /** Valores no arquivo inteiro. A maior música permitida usa pouco mais de 400 mil, quatro por nota. */
        const val MAX_VALUES = 600_000

        private const val FORMAT = "ressoa"
        private const val MAX_DEPTH = 64
        private const val MAX_MARKS = 4_000
        private const val MAX_SECTIONS = 500
        private const val MAX_POINTS = 100_000
        private const val MAX_ITEMS = 64
        private const val MAX_ID = 100
        private const val MAX_TEXT = 500

        /** O arquivo pode vir de qualquer lugar: nada dele é aceito antes de passar por todos os limites. */
        fun read(bytes: ByteArray): RessoaFile {
            if (bytes.size > MAX_BYTES) fail(RessoaFileError.TOO_LARGE)
            val text = bytes.decodeToString()
            // O leitor de JSON é recursivo e guarda cada valor em um objeto: colchetes demais estourariam a pilha, e valores demais, a
            // memória. Por isso a conta vem antes dele.
            if (tooMuch(text)) fail(RessoaFileError.OUT_OF_LIMITS)
            val file = try {
                val root = Song.json.parseToJsonElement(text) as? JsonObject ?: fail(RessoaFileError.NOT_RESSOA)
                checkHeader(root)
                Song.json.decodeFromJsonElement<RessoaFile>(root)
            } catch (e: IllegalArgumentException) {
                // Inclui SerializationException. Um começo de objeto indica arquivo nosso cortado ou alterado.
                val error = if (text.trimStart().startsWith("{")) RessoaFileError.DAMAGED else RessoaFileError.NOT_RESSOA
                throw RessoaFileException(error, e)
            }
            if (!file.withinLimits()) fail(RessoaFileError.OUT_OF_LIMITS)
            return file
        }

        /** Não fecha o [input]: quem abriu, fecha. */
        fun read(input: InputStream): RessoaFile = read(input.readNBytes(MAX_BYTES + 1))

        private fun checkHeader(root: JsonObject) {
            if ((root["format"] as? JsonPrimitive)?.content != FORMAT) fail(RessoaFileError.NOT_RESSOA)
            val version = (root["version"] as? JsonPrimitive)?.intOrNull ?: fail(RessoaFileError.DAMAGED)
            // Antes de decodificar: uma versão nova pode ter campos que este leitor nem entende.
            val songVersion = ((root["song"] as? JsonObject)?.get("version") as? JsonPrimitive)?.intOrNull
            if (version > VERSION || (songVersion ?: 0) > Song.FORMAT_VERSION) fail(RessoaFileError.NEWER_VERSION)
        }

        private fun tooMuch(text: String): Boolean {
            var depth = 0
            var values = 0
            var inString = false
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (inString) {
                    if (c == '\\') i++ else if (c == '"') inString = false
                } else {
                    when (c) {
                        '"' -> inString = true
                        '{', '[' -> if (++depth > MAX_DEPTH || ++values > MAX_VALUES) return true
                        '}', ']' -> depth--
                        ',' -> if (++values > MAX_VALUES) return true
                    }
                }
                i++
            }
            return false
        }

        private fun RessoaFile.withinLimits(): Boolean =
            song.withinLimits() &&
                timbres.size <= MAX_ITEMS &&
                timbres.all {
                    it.id.validId(UserTimbre.ID_PREFIX) && it.name.length <= MAX_TEXT && it.kind.length <= MAX_TEXT && it.sounds()
                } &&
                drawings.size <= MAX_ITEMS &&
                drawings.all { it.id.validId(Drawing.ID_PREFIX) && it.name.length <= MAX_TEXT && Drawing.validPoints(it.points) }

        private fun String.validId(prefix: String) = startsWith(prefix) && length <= MAX_ID

        /** O timbre dá um som de verdade, sem nenhum valor que a tela que o abre não saiba mostrar. */
        private fun FileTimbre.sounds(): Boolean = try {
            val json = data.toString()
            when (kind) {
                SavedTimbre.TOY -> ToyTimbre.fromJson(json) != null
                SavedTimbre.TONE -> ToneTimbre.fromJson(json)?.takeIf { it.whole() }?.let(ToneTimbre::patch) != null
                else -> SavedTimbre.patch(kind, json) != null
            }
        } catch (_: RuntimeException) {
            false
        }

        private fun ToneSettings.whole(): Boolean =
            voices.size in 1..ToneSettings.MAX_VOICES &&
                voices.all { voice ->
                    voice.hz in ToneSettings.MIN_HZ..ToneSettings.MAX_HZ &&
                        voice.gain in 0f..1f && voice.pan in -1f..1f && voice.width in 0f..1f &&
                        (voice.drawing?.let(Drawing::validPoints) ?: (voice.wave != WaveKind.DRAWN))
                } &&
                motion.run {
                    listOfNotNull(
                        sweep?.fromHz, sweep?.toHz, sweep?.seconds, pulse?.rate, pulse?.depth,
                        vibrato?.rate, vibrato?.semitones, swing?.seconds, swing?.semitones,
                    ).all { it.toDouble().isFinite() }
                }

        /** Além do tamanho, barra o que travaria o app: compasso de duração zero, andamento zero, música sem tom. */
        private fun Song.withinLimits(): Boolean {
            val ticks = 0..MAX_TICKS
            return id.isNotBlank() && id.length <= MAX_ID &&
                listOf(title, composer, year, style.orEmpty()).all { it.length <= MAX_TEXT } &&
                playable() && lengthTicks in ticks &&
                swing in 0f..1f && swingGrid in 1..Song.PPQ * 4 &&
                tracks.size <= MAX_TRACKS &&
                tracks.sumOf { it.notes.size.toLong() } <= MAX_NOTES &&
                tracks.all { track ->
                    track.name.length <= MAX_TEXT && track.timbre.length <= MAX_ID &&
                        track.notes.all {
                            it.start in ticks && it.length in 1..MAX_TICKS && it.start.toLong() + it.length <= MAX_TICKS &&
                                it.pitch in 0..127 && it.velocity in 1..127
                        } &&
                        track.automation.size <= MAX_ITEMS &&
                        track.automation.sumOf { it.points.size } <= MAX_POINTS &&
                        track.automation.all { lane -> lane.points.all { it.tick in ticks } }
                } &&
                listOf(tempos, meters, keys, chords).all { it.size <= MAX_MARKS } && sections.size <= MAX_SECTIONS &&
                tempos.all { it.tick in ticks && it.bpm in 10.0..1000.0 } &&
                meters.all { it.tick in ticks } &&
                keys.all { it.tick in ticks && it.key.tonic in 0..11 } &&
                chords.all { it.tick in ticks && it.chord.root in 0..11 && it.chord.bass in 0..11 } &&
                sections.all { it.tick in ticks && it.label.length <= MAX_TEXT } &&
                shortEnough()
        }

        /** Conta até a última nota: na primeira mudança, o editor estica a música até ela. */
        private fun Song.shortEnough(): Boolean {
            val end = maxOf(lengthTicks, tracks.maxOf { track -> track.notes.maxOfOrNull { it.end } ?: 0 })
            val marks = meters.sortedBy { it.tick }
            val bars = marks.withIndex().sumOf { (i, meter) ->
                val until = minOf(marks.getOrNull(i + 1)?.tick ?: end, end)
                ((until - meter.tick).coerceAtLeast(0) + meter.barTicks - 1) / meter.barTicks
            }
            return bars <= MAX_BARS && TempoMap(this).seconds(end) <= MAX_SECONDS
        }

        private fun fail(error: RessoaFileError): Nothing = throw RessoaFileException(error)
    }
}

private val UNITS = listOf(1, 2, 4, 8, 16, 32)

/** O mínimo que o tocador e as telas esperam de uma música, venha ela de um arquivo ou do banco. */
internal fun Song.playable(): Boolean =
    tracks.isNotEmpty() && lengthTicks > 0 && keys.isNotEmpty() && tempos.isNotEmpty() && tempos.all { it.bpm > 0 } &&
        meters.any { it.tick == 0 } && meters.all { it.beats in 1..64 && it.unit in UNITS }
