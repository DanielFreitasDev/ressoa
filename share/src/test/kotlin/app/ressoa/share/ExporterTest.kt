package app.ressoa.share

import app.ressoa.data.RessoaFile
import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.SongRenderer
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.midi.MidiReader
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Os arquivos abertos por programas de fora e comparados com o que o motor toca. */
@RunWith(RobolectricTestRunner::class)
class ExporterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun write(song: Song, format: ShareFormat, exporter: Exporter = exporter(), clip: Boolean = false): File {
        val file = File(folder.root, "saida.${format.extension}")
        val steps = ArrayList<Float>()
        runBlocking { exporter.write(song, format, VideoLook(), file, clip) { steps += it } }
        assertEquals(steps.sorted(), steps, "o progresso andou para trás")
        assertTrue(steps.all { it in 0f..1f })
        return file
    }

    @Test
    fun `o WAV tem as mesmas amostras do motor`() {
        val song = tune(4)
        val wav = write(song, ShareFormat.WAV)
        val engine = folder.newFile("motor.wav").also { SongRenderer(synthBank()).writeWav(song, it) }
        assertContentEquals(engine.readBytes(), wav.readBytes())
        val facts = probe(wav, "a:0", "stream=codec_name,sample_rate,channels,bits_per_raw_sample,duration_ts")
        assertEquals("pcm_s24le", facts["codec_name"])
        assertEquals("48000", facts["sample_rate"])
        assertEquals("2", facts["channels"])
        assertEquals("24", facts["bits_per_raw_sample"])
        assertEquals((wav.length() - 44) / 6, facts.getValue("duration_ts").toLong())
    }

    @Test
    fun `o M4A tem o volume, o pico, o tamanho e o alinhamento da musica`() {
        val song = tune(6)
        val file = write(song, ShareFormat.AUDIO)
        val wanted = ArrayList<Float>()
        SongRenderer(synthBank()).render(song) { sound, offset, frames ->
            for (i in offset * 2 until (offset + frames) * 2) wanted += sound[i]
        }
        val got = decode(file)
        val written = probe(file, "a:0", "stream=duration_ts").getValue("duration_ts").toInt()
        assertEquals(wanted.size / 2, written, "a duração escrita não é a da música")
        // O ffmpeg não corta dentro do último pacote: o que ele entrega a mais é menos que um, e é silêncio.
        val extra = (got.size - wanted.size) / 2
        assertTrue(extra in 0 until Mp4Writer.AAC_FRAME, "sobraram $extra amostras")
        assertTrue((wanted.size until got.size).all { abs(got[it]) < 1e-3f })

        fun measure(sound: FloatArray) = LoudnessMeter().use { it.add(sound); it.read() }
        val before = measure(wanted.toFloatArray())
        val after = measure(got)
        assertEquals(before.integrated, after.integrated, 0.2f)
        assertEquals(before.truePeakDb, after.truePeakDb, 1f)

        fun match(shift: Int) = (20_000 until 60_000).sumOf { (wanted[it * 2] * got[(it + shift) * 2]).toDouble() }
        assertEquals(0, (-1200..1200).maxBy(::match), "o som saiu do lugar")
    }

    @Test
    fun `o M4A leva nome, autor, ano e capa`() {
        val cover = run(
            "ffmpeg", "-v", "error", "-f", "lavfi", "-i", "color=red:s=40x40", "-frames:v", "1", "-f", "image2pipe", "-c:v", "png", "-",
        )
        val exporter = Exporter(FfmpegCodecs(), synthBank(), { cover }, { RessoaFile(it) })
        val file = write(tune(2, title = "Água, coração e \"você\""), ShareFormat.AUDIO, exporter)
        val tags = probe(file, "a:0", "format_tags:stream=codec_name,profile,sample_rate,channels")
        assertEquals("Água, coração e \"você\"", tags["TAG:title"])
        assertEquals("Zé & Cia", tags["TAG:artist"])
        assertEquals("2026", tags["TAG:date"])
        assertEquals("aac", tags["codec_name"])
        assertEquals("LC", tags["profile"])
        assertEquals("48000", tags["sample_rate"])
        val picture = probe(file, "v:0", "stream=codec_name,width,height:stream_disposition=attached_pic")
        assertEquals("png", picture["codec_name"])
        assertEquals("40", picture["width"])
        assertEquals("1", picture["DISPOSITION:attached_pic"])
    }

    @Test
    fun `no video, som e imagem andam juntos em ate um quadro`() {
        // Tiques fora da grade dos quadros, para um arredondamento errado aparecer.
        val song = beats(listOf(480, 1501, 2657, 3777), 4800)
        val file = write(song, ShareFormat.VIDEO)
        val facts = probe(file, "v:0", "stream=codec_name,width,height,r_frame_rate,avg_frame_rate,nb_frames,has_b_frames,start_time")
        assertEquals("h264", facts["codec_name"])
        assertEquals("1080", facts["width"])
        assertEquals("1920", facts["height"])
        assertEquals("60/1", facts["r_frame_rate"])
        assertEquals("60/1", facts["avg_frame_rate"])
        assertEquals("0.000000", facts["start_time"])

        val sound = decode(file)
        val shades = run(
            "ffmpeg", "-v", "error", "-i", file.path, "-map", "0:v:0", "-vf", "scale=1:1", "-f", "rawvideo", "-pix_fmt", "gray", "-",
        ).map { it.toInt() and 0xFF }
        assertEquals(facts.getValue("nb_frames").toInt(), shades.size)
        val heard = onsets(sound.size / 2, 9_600) { abs(sound[it * 2]) > 0.05f }.map { it / 48_000.0 }
        val quiet = shades.first()
        val seen = onsets(shades.size, 12) { shades[it] > quiet + 12 }.map { it / 60.0 }
        assertEquals(4, heard.size)
        assertEquals(4, seen.size)
        heard.zip(seen).forEach { (ear, eye) -> assertTrue(abs(ear - eye) <= 1 / 60.0, "som em $ear s, imagem em $eye s") }
        assertTrue(abs(shades.size / 60.0 - sound.size / 96_000.0) < 0.1, "uma trilha acabou bem antes da outra")
    }

    @Test
    fun `o video de trinta segundos leva o trecho conhecido, com entrada e saida suaves`() {
        val song = tune(60, sections = listOf(section(0, SectionKind.INTRO), section(8, SectionKind.A), section(40, SectionKind.OUTRO)))
        val excerpt = Excerpt.best(song)
        val file = write(song, ShareFormat.VIDEO, clip = true)
        val sound = decode(file)
        assertEquals(excerpt.seconds(song), sound.size / 96_000.0, 0.05)
        val frames = probe(file, "v:0", "stream=nb_frames").getValue("nb_frames").toInt()
        assertEquals(excerpt.seconds(song), frames / 60.0, 0.05)
        fun loud(from: Double, to: Double) =
            sqrt(((from * 96_000).toInt() until (to * 96_000).toInt()).sumOf { sound[it].toDouble().pow(2) } / ((to - from) * 96_000))
        val end = sound.size / 96_000.0
        val middle = loud(2.0, end - 2)
        assertTrue(loud(0.0, 0.01) < middle * 0.1, "o som entra de repente")
        assertTrue(loud(0.15, 0.4) > middle * 0.5, "a primeira nota se perdeu")
        assertTrue(loud(end - 0.2, end - 0.05) < middle * 0.1, "o som é cortado no fim")
        // Uma música curta não tem trecho a escolher.
        fun length(clip: Boolean) = decode(write(tune(3), ShareFormat.VIDEO, clip = clip)).size
        assertEquals(length(clip = false), length(clip = true))
    }

    @Test
    fun `o indice vem antes do som e da imagem, para o video tocar enquanto chega`() {
        for (format in listOf(ShareFormat.AUDIO, ShareFormat.VIDEO)) {
            val bytes = ByteBuffer.wrap(write(tune(2), format).readBytes())
            val boxes = buildList {
                while (bytes.remaining() >= 8) {
                    val size = bytes.getInt(bytes.position())
                    add(String(ByteArray(4) { bytes.get(bytes.position() + 4 + it) }))
                    bytes.position(bytes.position() + size)
                }
            }
            assertEquals(listOf("ftyp", "moov", "mdat"), boxes, "$format")
        }
    }

    /** Os começos de cada trecho com som, separados por pelo menos [gap] casas de silêncio. */
    private fun onsets(size: Int, gap: Int, loud: (Int) -> Boolean): List<Int> {
        val out = ArrayList<Int>()
        var last = -gap
        for (i in 0 until size) if (loud(i)) {
            if (i - last >= gap) out += i
            last = i
        }
        return out
    }

    @Test
    fun `o MIDI volta com as mesmas notas`() {
        val song = tune(8)
        val back = MidiReader.read(write(song, ShareFormat.MIDI).readBytes())
        fun notes(s: Song) =
            s.tracks.flatMap { t -> t.notes.map { listOf(it.start, it.length, it.pitch, it.velocity) } }.sortedBy { it.toString() }
        assertEquals(notes(song), notes(back))
        assertEquals(song.title, back.title)
        assertEquals(song.seconds, back.seconds, 0.01)
    }

    @Test
    fun `o arquivo do Ressoa volta igual`() {
        val song = tune(8)
        assertEquals(song, RessoaFile.read(write(song, ShareFormat.RESSOA).readBytes()).song)
    }
}
