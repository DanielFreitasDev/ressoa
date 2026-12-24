package app.ressoa.share

import android.app.Application
import androidx.compose.runtime.snapshots.Snapshot
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaFile
import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SampleSource
import app.ressoa.engine.SoundBank
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.visual.StageTheme
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue
import org.robolectric.shadows.ShadowLooper

internal val context: Application get() = ApplicationProvider.getApplicationContext()

/** Só os sons de síntese: abrir as gravações demoraria e não muda o que se testa. */
internal fun synthBank() = SoundBank(
    SampleSource { path ->
        if (path.endsWith("/map.json")) """{"zones":[],"pieces":[]}""".byteInputStream() else throw IOException("sem gravações: $path")
    },
)

internal fun exporter(codecs: Codecs = FfmpegCodecs()) = Exporter(codecs, synthBank(), { null }, { RessoaFile(it) })

/** Melodia e baixo em 4/4, a 120 por minuto: cada compasso dura 2 segundos. */
internal fun tune(bars: Int, title: String = "Baião da caixinha", sections: List<SectionMark> = emptyList()): Song {
    val scale = intArrayOf(60, 64, 67, 72, 71, 67, 64, 62)
    val melody = List(bars * 8) { Note(it * Song.PPQ / 2, Song.PPQ / 2 - 40, scale[it % 8] + it / 8 % 3, 96) }
    val bass = List(bars * 2) { Note(it * Song.PPQ * 2, Song.PPQ * 2 - 60, 36 + it % 2 * 7, 90) }
    return Song(
        "musica-$bars", title, listOf(Track(Role.MELODY, "mallet", melody), Track(Role.BASS, "bass-round", bass)), bars * 4 * Song.PPQ,
        tempos = listOf(TempoMark(0, 120.0)), meters = listOf(MeterMark(0, 4, 4)), sections = sections,
        composer = "Zé & Cia", year = "2026",
    )
}

/** Batidas secas separadas por silêncio: dá para ver a hora exata de cada uma no som e na imagem. */
internal fun beats(at: List<Int>, lengthTicks: Int) = Song(
    "batidas", "Batidas",
    listOf(Track(Role.MELODY, "square", at.map { Note(it, 120, 72, 120) }, sound = TrackSound(reverb = 0f))), lengthTicks,
)

internal fun section(bar: Int, kind: SectionKind) = SectionMark(bar * 4 * Song.PPQ, kind)

/** O `FileProvider` guarda as pastas enquanto o processo vive, e no Robolectric cada teste ganha pastas novas no mesmo processo. */
internal fun forgetFolders() {
    val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>
    cache.clear()
}

internal fun waitFor(what: String, condition: () -> Boolean) {
    val limit = System.nanoTime() + 30_000_000_000
    while (!condition()) {
        assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
        Thread.sleep(2)
        // No app quem avisa que um estado mudou é a tela do Compose, e aqui não há nenhuma.
        Snapshot.sendApplyNotifications()
        ShadowLooper.idleMainLooper()
    }
}

/** Roda um programa do computador com [input] na entrada e devolve o que ele escreveu. */
internal fun run(vararg command: String, input: ByteArray = ByteArray(0)): ByteArray {
    assumeTrue("falta o ${command[0]} neste computador", File("/usr/bin/${command[0]}").exists())
    val process = ProcessBuilder(*command).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    thread { process.outputStream.use { it.write(input) } }
    val out = process.inputStream.readBytes()
    assertTrue(process.waitFor() == 0, "falhou: ${command.joinToString(" ")}")
    return out
}

/** As linhas `nome=valor` do ffprobe. */
internal fun probe(file: File, stream: String, entries: String): Map<String, String> =
    run("ffprobe", "-v", "error", "-select_streams", stream, "-show_entries", entries, "-of", "default=nw=1", file.path).decodeToString()
        .lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }

/** O som do arquivo como quem o recebe ouve, em estéreo intercalado. */
internal fun decode(file: File): FloatArray {
    val bytes = run("ffmpeg", "-v", "error", "-i", file.path, "-map", "0:a:0", "-f", "f32le", "-c:a", "pcm_f32le", "-")
    val floats = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
    return FloatArray(floats.remaining()).also(floats::get)
}

/**
 * Quanto a emenda de um som que se repete salta, em dBFS: o erro de prever o quadro seguinte pelos três últimos, descontado o maior
 * erro dos 5 ms vizinhos, que é o próprio som. É a mesma régua dos testes de `:songs`.
 */
internal fun jump(sound: FloatArray): Double = (0..1).maxOf { side ->
    fun at(i: Int) = sound[i.mod(sound.size / 2) * 2 + side].toDouble()
    fun miss(i: Int) = abs(at(i) - 3 * at(i - 1) + 3 * at(i - 2) - at(i - 3))
    val seam = (0..2).maxOf(::miss)
    val around = ((-240 until 0) + (3 until 240)).maxOf(::miss)
    20 * log10(maxOf(seam - around, 1e-7))
}

/**
 * Codificadores de verdade, só que os do ffmpeg: o arquivo que sai pode ser aberto e medido no computador. A imagem é um quadro liso,
 * tão claro quanto o som que ele deveria mostrar.
 */
internal class FfmpegCodecs : Codecs {
    override fun audio() = object : AudioCodec {
        private val sound = ByteArrayOutputStream()
        override val priming = 1024
        override lateinit var config: ByteArray

        override fun encode(sound: FloatArray, offset: Int, frames: Int, out: (ByteArray) -> Unit) {
            for (i in offset * 2 until (offset + frames) * 2) {
                val v = (sound[i] * 32_768f).roundToInt().coerceIn(-32_768, 32_767)
                this.sound.write(v)
                this.sound.write(v shr 8)
            }
        }

        override fun finish(out: (ByteArray) -> Unit) {
            val adts = run(
                "ffmpeg", "-v", "error", "-f", "s16le", "-ar", "48000", "-ac", "2", "-i", "-",
                "-c:a", "aac", "-b:a", "256k", "-f", "adts", "-",
                input = sound.toByteArray(),
            )
            var at = 0
            while (at < adts.size) {
                fun byte(i: Int) = adts[at + i].toInt() and 0xFF
                val length = (byte(3) and 3 shl 11) or (byte(4) shl 3) or (byte(5) shr 5)
                val header = if (byte(1) and 1 == 1) 7 else 9
                out(adts.copyOfRange(at + header, at + length))
                at += length
            }
            // AAC LC, 48 kHz, dois canais.
            config = byteArrayOf(0x11, 0x90.toByte())
        }

        override fun close() = Unit
    }

    override fun video(engine: AudioEngine, song: Song, look: VideoLook) = object : VideoCodec {
        private val shades = ByteArrayOutputStream()
        private val left = FloatArray(Mp4Writer.FRAME_SAMPLES)
        private val right = FloatArray(Mp4Writer.FRAME_SAMPLES)
        override lateinit var config: ByteArray

        override fun draw(index: Int, heard: Long, out: (ByteArray, Boolean) -> Unit) {
            engine.history(heard, left, right, left.size)
            val shade = 16 + (left.maxOf { abs(it) } * 400).toInt().coerceAtMost(200)
            shades.write(ByteArray(16 * 16) { shade.toByte() })
        }

        override fun finish(out: (ByteArray, Boolean) -> Unit) {
            val stream = run(
                "ffmpeg", "-v", "error", "-f", "rawvideo", "-pix_fmt", "gray", "-s", "16x16", "-r", "60", "-i", "-",
                "-vf", "scale=$VIDEO_WIDTH:$VIDEO_HEIGHT",
                "-pix_fmt", "yuv420p", "-c:v", "libx264", "-preset", "ultrafast", "-profile:v", "high", "-bf", "0", "-g", "60",
                "-x264-params", "slices=1:sliced-threads=0",
                "-f", "h264", "-", input = shades.toByteArray(),
            )
            val start = byteArrayOf(0, 0, 0, 1)
            val units = Mp4Writer.nalUnits(stream)
            config = units.filter { it[0].toInt() and 0x1F in 7..8 }.take(2).fold(ByteArray(0)) { all, unit -> all + start + unit }
            for (unit in units) when (unit[0].toInt() and 0x1F) {
                5 -> out(start + unit, true)
                1 -> out(start + unit, false)
            }
        }

        override fun close() = Unit
    }

    override fun picture(song: Song, theme: StageTheme, file: File) = file.writeText("${song.title} em $theme")
}
