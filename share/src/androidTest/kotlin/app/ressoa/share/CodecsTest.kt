package app.ressoa.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.ressoa.data.RessoaFile
import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SongCompiler
import app.ressoa.engine.SoundBank
import app.ressoa.samples.Recordings
import app.ressoa.songs.SongCatalog
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.midi.MidiReader
import app.ressoa.visual.EffectId
import app.ressoa.visual.StageTheme
import app.ressoa.visual.StarMap
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Gera cada formato com os codificadores do próprio aparelho e abre o resultado com os decodificadores dele.
 *
 * Os arquivos ficam em `files/exportar` do pacote de teste, para quem quiser ouvir e ver: `adb shell run-as <pacote> ls files/exportar`.
 */
@RunWith(AndroidJUnit4::class)
class CodecsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val folder = File(context.filesDir, "exportar").apply { mkdirs() }
    private val exporter = Exporter(AndroidCodecs(context), SoundBank(Recordings.source(context.assets)), { null }, { RessoaFile(it) })
    private val stored = ArrayList<Uri>()

    /** Batidas secas separadas por silêncio: dá para achar a hora de cada uma no som e na imagem. */
    private val beats = Song(
        "batidas", "Batidas",
        listOf(Track(Role.MELODY, "square", listOf(480, 1501, 2657, 3777).map { Note(it, 120, 72, 120) }, sound = TrackSound(reverb = 0f))),
        4800,
        composer = "Teste",
    )

    @After
    fun clean() = stored.forEach { context.contentResolver.delete(it, null, null) }

    private fun write(song: Song, format: ShareFormat, name: String): File {
        val file = File(folder, "$name.${format.extension}")
        val start = System.nanoTime()
        runBlocking { exporter.write(song, format, VideoLook(EffectId.PLATE, StageTheme.DARK), file) {} }
        val millis = (System.nanoTime() - start) / 1_000_000
        Log.i("Ressoa", "$name.${format.extension}: ${file.length()} bytes, ${"%.1f".format(song.seconds)} s de música em $millis ms")
        return file
    }

    private class Decoded(val format: MediaFormat, val frames: List<Pair<Long, Float>>, val sound: ShortArray)

    /** Abre a primeira trilha de [kind]. Da imagem, guarda o instante e a diferença de cada quadro para o primeiro. */
    private fun decode(file: File, kind: String): Decoded {
        val extractor = MediaExtractor().apply { setDataSource(file.path) }
        val track = (0 until extractor.trackCount).first { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith(kind) }
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()
        val info = MediaCodec.BufferInfo()
        val frames = ArrayList<Pair<Long, Float>>()
        val sound = ByteArrayOutputStream()
        var first: ByteArray? = null
        var fed = false
        while (true) {
            if (!fed) {
                val index = codec.dequeueInputBuffer(10_000)
                if (index >= 0) {
                    val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
                    fed = size < 0
                    val flags = if (fed) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                    codec.queueInputBuffer(index, 0, maxOf(size, 0), maxOf(extractor.sampleTime, 0), flags)
                    extractor.advance()
                }
            }
            val index = codec.dequeueOutputBuffer(info, 10_000)
            if (index < 0) continue
            if (info.size > 0) {
                val data = codec.getOutputBuffer(index)!!.apply { position(info.offset).limit(info.offset + info.size) }
                if (kind == "audio") {
                    sound.write(ByteArray(info.size).also(data::get))
                } else {
                    // A luminância vem primeiro: uma amostra a cada 97 basta para ver a areia se mexer.
                    val luma = ByteArray(VIDEO_WIDTH * VIDEO_HEIGHT / 97) { data.get(info.offset + it * 97) }
                    val before = first ?: luma.also { first = it }
                    frames += info.presentationTimeUs to luma.indices.sumOf { abs(luma[it] - before[it]) }.toFloat() / luma.size
                }
            }
            codec.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
        codec.release()
        extractor.release()
        val shorts = ByteBuffer.wrap(sound.toByteArray()).order(ByteOrder.nativeOrder()).asShortBuffer()
        return Decoded(format, frames, ShortArray(shorts.remaining()).also(shorts::get))
    }

    private fun loudness(sound: ShortArray) = sqrt(sound.sumOf { (it / 32_768.0) * (it / 32_768.0) } / sound.size)

    private fun elise() = runBlocking { SongCatalog(context.assets).load("fur-elise") }

    @Test
    fun audio() {
        val file = write(elise(), ShareFormat.AUDIO, "elise")
        val wav = decode(write(elise(), ShareFormat.WAV, "elise"), "audio")
        val aac = decode(file, "audio")
        assertEquals(MediaFormat.MIMETYPE_AUDIO_AAC, aac.format.getString(MediaFormat.KEY_MIME))
        assertEquals(AudioEngine.SAMPLE_RATE, aac.format.getInteger(MediaFormat.KEY_SAMPLE_RATE))
        assertEquals(2, aac.format.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
        assertEquals(wav.sound.size / 96_000.0, aac.sound.size / 96_000.0, 0.05)
        assertTrue(loudness(aac.sound) > 0.005, "o arquivo saiu mudo")
        MediaMetadataRetriever().use {
            it.setDataSource(file.path)
            assertEquals(elise().title, it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE))
            assertEquals(elise().composer, it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST))
        }
    }

    @Test
    fun audioDelay() {
        // Se o codificador deste aparelho tiver outro atraso, o começo da música sai cortado ou com silêncio: aqui aparece.
        val sound = decode(write(beats, ShareFormat.AUDIO, "batidas"), "audio").sound
        val wav = decode(write(beats, ShareFormat.WAV, "batidas"), "audio").sound
        val shift = onset(sound) - onset(wav)
        Log.i("Ressoa", "o AAC está $shift amostras fora do lugar")
        assertTrue(abs(shift) < 480, "$shift amostras")
    }

    private fun onset(sound: ShortArray) = (0 until sound.size / 2).first { abs(sound[it * 2].toInt()) > 1_600 }

    @Test
    fun video() {
        val file = write(beats, ShareFormat.VIDEO, "batidas")
        val sound = decode(file, "audio")
        val picture = decode(file, "video")
        assertEquals(VIDEO_WIDTH, picture.format.getInteger(MediaFormat.KEY_WIDTH))
        assertEquals(VIDEO_HEIGHT, picture.format.getInteger(MediaFormat.KEY_HEIGHT))
        assertEquals(MediaFormat.MIMETYPE_VIDEO_AVC, picture.format.getString(MediaFormat.KEY_MIME))
        val times = picture.frames.map { it.first }
        assertTrue(times.zipWithNext().all { (a, b) -> b - a in 16_000..17_400 }, "os quadros não estão a 60 por segundo")
        assertEquals(sound.sound.size / 96_000.0, times.last() / 1e6, 0.12)
        // A areia parada treme um pouco: o primeiro salto acima disso é a primeira batida.
        val ear = onset(sound.sound) / 48_000.0
        val calm = picture.frames.filter { it.first / 1e6 < ear - 0.05 }.maxOf { it.second }
        val eye = picture.frames.first { it.second > calm + 0.05f && it.first / 1e6 > ear - 0.05 }.first / 1e6
        Log.i("Ressoa", "som em $ear s, imagem em $eye s")
        // O efeito leva até dois quadros para sair do lugar depois que a nota começa.
        assertTrue(eye - ear in -1 / 60.0..3 / 60.0, "som em $ear s, imagem em $eye s")
    }

    @Test
    fun picture() {
        val stars = StarMap(SongCompiler.compile(elise()).score)
        for (theme in StageTheme.entries) {
            val file = File(folder, "retrato-$theme.png")
            val start = System.nanoTime()
            AndroidCodecs(context).picture(elise(), theme, file)
            val first = file.readBytes()
            val image = BitmapFactory.decodeFile(file.path)
            Log.i(
                "Ressoa",
                "${file.name}: ${image.width} x ${image.height}, ${first.size} bytes em ${(System.nanoTime() - start) / 1_000_000} ms",
            )
            assertTrue(image.height > image.width, "o papel de parede é da tela em pé")
            // De cabeça para baixo, os pontos claros não cairiam em cima das estrelas.
            val upright = lit(image, theme, stars, 1f)
            val upsideDown = lit(image, theme, stars, -1f)
            assertTrue(upright > 2 * upsideDown, "$theme: $upright em pé e $upsideDown de cabeça para baixo")
            AndroidCodecs(context).picture(elise(), theme, file)
            assertTrue(first.contentEquals(file.readBytes()), "a mesma música deu outra imagem")
        }
    }

    /** Quanto a imagem se destaca da placa debaixo das estrelas, no tamanho de céu em que isso mais acontece. */
    private fun lit(image: Bitmap, theme: StageTheme, stars: StarMap, up: Float): Float = (20..120).maxOf { zoom ->
        val unit = image.width / 2f * zoom / 100f
        (0 until stars.size).map { i ->
            val x = (image.width / 2f + stars.x[i] * unit).toInt()
            val y = (image.height / 2f - up * stars.y[i] * unit).toInt()
            if (x !in 0 until image.width || y !in 0 until image.height) 0f else distance(image.getPixel(x, y), theme.plate)
        }.average().toFloat()
    }

    private fun distance(a: Int, b: Int): Float =
        abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b)).toFloat()

    @Test
    fun midiAndRessoa() {
        val song = elise()
        val midi = MidiReader.read(write(song, ShareFormat.MIDI, "elise").readBytes())
        assertEquals(song.noteCount, midi.noteCount)
        assertEquals(song, RessoaFile.read(write(song, ShareFormat.RESSOA, "elise").readBytes()).song)
    }

    @Test
    fun mediaStore() {
        val delivery = Delivery(context)
        val song = beats
        for (format in listOf(ShareFormat.WAV, ShareFormat.MIDI, ShareFormat.RESSOA)) {
            val file = write(song, format, "Batidas")
            val uri = delivery.keep(file, song, format) {}.uri.also(stored::add)
            val columns = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.RELATIVE_PATH)
            context.contentResolver.query(uri, columns, null, null).use { row ->
                assertTrue(assertNotNull(row).moveToFirst())
                assertTrue(row.getString(0).endsWith(".${format.extension}"), "ficou com o nome ${row.getString(0)}")
                assertTrue(row.getString(1).endsWith("/Ressoa/"), row.getString(1))
            }
            assertEquals(file.length(), context.contentResolver.openFileDescriptor(uri, "r")!!.use { it.statSize })
            // Guardar de novo só reaproveita o arquivo se o Android informar o tamanho dele.
            val kept = Kept(context).apply { remember("teste", uri, file.length()) }
            assertEquals(uri, kept.find("teste"))
            context.contentResolver.delete(uri, null, null)
            assertNull(kept.find("teste"))
        }
    }

    @Test
    fun ringtone() {
        val file = File(folder, "Toque.wav")
        exporter.writeRingtone(elise(), RingtoneKind.CALL, file) {}
        val uri = Delivery(context).ringtone(file, elise(), RingtoneKind.CALL) {}.uri.also(stored::add)
        val columns = arrayOf(MediaStore.Audio.Media.IS_RINGTONE, MediaStore.MediaColumns.RELATIVE_PATH)
        context.contentResolver.query(uri, columns, null, null).use { row ->
            assertTrue(assertNotNull(row).moveToFirst())
            assertEquals(1, row.getInt(0))
            assertEquals("Ringtones/Ressoa/", row.getString(1))
        }
        assertTrue(decode(file, "audio").sound.size / 96_000.0 in 8.0..30.0)
    }
}
