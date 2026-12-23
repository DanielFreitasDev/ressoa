package app.ressoa.data

import app.ressoa.theory.Song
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

        /** Folga para mais de uma hora de música no andamento mais rápido. */
        const val MAX_TICKS = 10_000_000

        private const val FORMAT = "ressoa"
        private const val MAX_DEPTH = 64
        private const val MAX_ITEMS = 64
        private const val MAX_ID = 100
        private const val MAX_TEXT = 500

        /** O arquivo pode vir de qualquer lugar: nada dele é aceito antes de passar por todos os limites. */
        fun read(bytes: ByteArray): RessoaFile {
            if (bytes.size > MAX_BYTES) fail(RessoaFileError.TOO_LARGE)
            val text = bytes.decodeToString()
            // O leitor de JSON é recursivo: milhares de colchetes abertos estourariam a pilha.
            if (tooDeep(text)) fail(RessoaFileError.OUT_OF_LIMITS)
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

        private fun tooDeep(text: String): Boolean {
            var depth = 0
            var inString = false
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (inString) {
                    if (c == '\\') i++ else if (c == '"') inString = false
                } else {
                    when (c) {
                        '"' -> inString = true
                        '{', '[' -> if (++depth > MAX_DEPTH) return true
                        '}', ']' -> depth--
                    }
                }
                i++
            }
            return false
        }

        private fun RessoaFile.withinLimits(): Boolean =
            song.withinLimits() &&
                timbres.size <= MAX_ITEMS &&
                timbres.all { it.id.validId(UserTimbre.ID_PREFIX) && it.name.length <= MAX_TEXT && it.kind.length <= MAX_TEXT } &&
                drawings.size <= MAX_ITEMS &&
                drawings.all { it.id.validId(Drawing.ID_PREFIX) && it.name.length <= MAX_TEXT && Drawing.validPoints(it.points) }

        private fun String.validId(prefix: String) = startsWith(prefix) && length <= MAX_ID

        /** Além do tamanho, barra o que travaria o app: compasso de duração zero, andamento zero, música sem tom. */
        private fun Song.withinLimits(): Boolean {
            val ticks = 0..MAX_TICKS
            return id.isNotBlank() && id.length <= MAX_ID &&
                listOf(title, composer, year, style.orEmpty()).all { it.length <= MAX_TEXT } &&
                lengthTicks in ticks &&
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
                        track.automation.all { lane -> lane.points.all { it.tick in ticks } }
                } &&
                tempos.all { it.tick in ticks && it.bpm in 10.0..1000.0 } &&
                meters.all { it.tick in ticks && it.beats in 1..64 && it.unit in listOf(1, 2, 4, 8, 16, 32) } &&
                keys.isNotEmpty() && keys.all { it.tick in ticks && it.key.tonic in 0..11 } &&
                chords.all { it.tick in ticks && it.chord.root in 0..11 && it.chord.bass in 0..11 } &&
                sections.all { it.tick in ticks && it.label.length <= MAX_TEXT }
        }

        private fun fail(error: RessoaFileError): Nothing = throw RessoaFileException(error)
    }
}
