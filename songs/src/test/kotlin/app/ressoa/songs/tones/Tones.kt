package app.ressoa.songs.tones

import app.ressoa.songs.CatalogTone
import app.ressoa.theory.Song
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/** Os 40 toques do app e quem escreve os arquivos deles. */
object Tones {
    /** Onde os arquivos moram, a partir do módulo. */
    val folder = File("src/main/assets/tones")
    const val LIST = "toques.json"

    val all: List<Tone> = CallTones.all + AlarmTones.all + AlertTones.all

    /**
     * Grava os toques de [only], ou todos, já no volume combinado. Em [sheets] ficam o som e as medidas, para tools/toques/folhas.py
     * desenhar.
     */
    fun record(folder: File, sheets: File, only: Set<String> = emptySet(), studio: ToneStudio = ToneStudio()) {
        folder.mkdirs()
        sheets.mkdirs()
        File(folder, LIST).writeText(list())
        // Cada toque vai para o disco assim que sai: uma gravação interrompida não se perde.
        val table = File(sheets, "medidas.tsv").apply { writeText(COLUMNS.joinToString("\t") + "\n") }
        for (tone in all.filter { only.isEmpty() || it.id in only }) {
            val song = studio.level(tone)
            File(folder, "${tone.id}.json").writeText(song.encode() + "\n")
            val take = studio.take(song, tone.kind)
            save(take.sound, File(sheets, "${tone.id}.f32"))
            val line = row(tone, song, take).joinToString("\t")
            table.appendText(line + "\n")
            println(line)
        }
    }

    /** Um toque por linha, para a comparação de versões mostrar qual mudou. */
    fun list(): String = all.joinToString(",\n", "[\n", "\n]\n") {
        Json.encodeToString(CatalogTone.serializer(), it.entry())
    }

    private val COLUMNS = listOf(
        "id", "tipo", "s", "LUFS", "dBTP", "limitador", "celular",
        "salto", "degrau", "cresce", "fim", "nitidez", "diz",
    )

    private fun row(tone: Tone, song: Song, take: Take): List<String> {
        val sound = take.sound
        val seconds = song.seconds
        val loops = tone.kind.loops
        val phone = Ruler.phone(sound)
        val clear = Ruler.clarity(song, phone, if (loops) ToneStudio.ATTACK else 0).sorted()
        fun one(value: Double) = "%.1f".format(Locale.ROOT, value)
        return listOf(
            tone.id, tone.kind.name, "%.2f".format(Locale.ROOT, seconds),
            one(take.lufs.toDouble()), one(take.peakDb.toDouble()), one(take.limiterDb),
            one(Ruler.lufs(phone) - Ruler.lufs(sound)),
            if (loops) one(Ruler.jump(sound)) else "-", if (loops) one(Ruler.step(sound)) else "-",
            if (loops) one(Ruler.lufs(sound, seconds * 0.75) - Ruler.lufs(sound, 0.0, seconds * 0.25)) else "-",
            if (loops) "-" else one(Ruler.peak(sound, sound.size / 2 - Ruler.RATE / 100)),
            "%.2f/%.2f".format(Locale.ROOT, clear[clear.size / 10], clear[clear.size / 2]), tone.says,
        )
    }

    private fun save(sound: FloatArray, file: File) {
        val bytes = ByteBuffer.allocate(sound.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        bytes.asFloatBuffer().put(sound)
        file.writeBytes(bytes.array())
    }
}
