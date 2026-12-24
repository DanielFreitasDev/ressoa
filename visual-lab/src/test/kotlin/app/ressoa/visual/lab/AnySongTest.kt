package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.SongCompiler
import app.ressoa.engine.SoundBank
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.theory.compose.ComposeRequest
import app.ressoa.theory.compose.Composer
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Styles
import app.ressoa.visual.EffectId
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageSettings
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import org.junit.After
import org.junit.AfterClass
import org.junit.BeforeClass
import java.io.File
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Qualquer música passa por qualquer efeito. Cada um reserva lugar para o que mostra, como estrelas, cordas e sólidos: uma única música
 * do catálogo tinha um fio de estrela a mais, e fechava o app.
 */
class AnySongTest {
    private val settings = StageSettings().apply { density = WIDTH / 411f }
    private val failures = ArrayList<String>()

    /** Cada efeito travado no palco e, sem trava, as cenas que a própria música pede. */
    private val stages = LinkedHashMap<EffectId?, LabStage>()
    private var nanos = 0L

    /** O começo, o meio e o fim de [song]. Trocar de música não recomeça nenhum palco. */
    private fun watch(name: String, song: Song) {
        val plain = song.copy(tracks = song.tracks.map { it.copy(timbre = if (it.role == Role.DRUMS) "kit-909" else "sine") })
        val seconds = TempoMap(plain).seconds(plain.lengthTicks)
        SongSource(plain, synthesized()).use { source ->
            for (part in listOf(0.0, 0.5, 0.98)) {
                source.act("seek", "${seconds * part}")
                watch(name, source, FRAMES)
            }
        }
    }

    /** Todos os palcos desenham o mesmo som, em [frames] quadros. */
    private fun watch(name: String, source: SoundSource, frames: Int) {
        repeat(frames) {
            val frame = source.next(AudioEngine.SAMPLE_RATE / 60)
            nanos += 1_000_000_000L / 60
            for (id in EffectId.entries + null) try {
                val stage = stages.getOrPut(id) { LabStage(gl, id ?: EffectId.PLATE, WIDTH, HEIGHT) }
                if (id == null) stage.direct(frame, nanos)
                stage.draw(frame, settings, nanos, target.framebuffer)
            } catch (e: RuntimeException) {
                failures += "$name em ${id ?: "automático"}: $e"
                stages.remove(id)
            }
        }
        assertEquals(Gl.NO_ERROR, gl.getError(), name)
    }

    @After
    fun finish() {
        stages.values.forEach { it.destroy() }
        assertTrue(failures.isEmpty(), failures.distinct().joinToString("\n"))
    }

    @Test
    fun `todas as musicas do app`() {
        val lists = setOf("catalogo.json", "eletronica.json", "volumes.json", "toques.json")
        val files = listOf("songs", "tones").flatMap { folder ->
            File(System.getProperty("ressoa.root"), "songs/src/main/assets/$folder").listFiles { file -> file.name !in lists }!!.sorted()
        }
        assertTrue(files.size > 200, "só ${files.size} músicas")
        for (file in files) watch(file.nameWithoutExtension, Song.decode(file.readText()))
    }

    @Test
    fun `uma musica composta em cada estilo`() {
        for ((i, style) in Styles.all.withIndex()) {
            watch(style.id, Composer.compose(ComposeRequest(style, Mood.entries[i % Mood.entries.size], seconds = 60, seed = 70L + i)))
        }
    }

    /** Um arquivo MIDI pode trazer qualquer coisa. */
    @Test
    fun `musicas que ninguem escreveria`() {
        for (seed in 1..ODD) {
            val random = Random(seed)
            val length = Song.PPQ * random.nextInt(4, 4_000)
            val tracks = List(random.nextInt(1, SongCompiler.MAX_TRACKS + 1)) {
                val notes = List(random.nextInt(1, 3_000)) {
                    val start = random.nextInt(length - 1)
                    Note(start, random.nextInt(1, minOf(length - start, 8 * Song.PPQ) + 1), random.nextInt(128), random.nextInt(1, 128))
                }
                Track(Role.entries.random(random), "sine", notes.sortedBy { it.start })
            }
            val song = Song(
                id = "sorteio-$seed", title = "", lengthTicks = length, tracks = tracks,
                tempos = List(random.nextInt(1, 40)) { TempoMark(it * length / 40, random.nextDouble(20.0, 400.0)) },
                sections = List(random.nextInt(0, 60)) { SectionMark(it * length / 60, SectionKind.entries.random(random)) },
            )
            watch(song.id, song)
        }
    }

    @Test
    fun `mais notas ao vivo do que dedos`() {
        Crowd().use { source ->
            watch("multidão", source, 600)
            assertTrue(source.most == SoundFrame.MAX_VOICES, "só ${source.most} notas de uma vez")
        }
    }

    @Test
    fun `um arquivo do celular com qualquer som`() {
        val random = Random(2)
        val sounds = mapOf<String, (Int) -> Float>(
            "silêncio" to { 0f },
            "chiado no volume máximo" to { random.nextFloat() * 2 - 1 },
            "um lado só, em 30 Hz" to { i -> if (i % 2 == 0) sin(i / 2 * 2 * PI * 30 / AudioEngine.SAMPLE_RATE).toFloat() else 0f },
            "dez estalos por segundo" to { i -> if (i / 2 % (AudioEngine.SAMPLE_RATE / 10) == 0) 1f else 0f },
            "cem ondas de uma vez" to { i -> (1..100).sumOf { sin(i / 2 * 2 * PI * 61.7 * it / AudioEngine.SAMPLE_RATE) }.toFloat() / 100 },
        )
        for ((name, sound) in sounds) {
            FileSource(FloatArray(AudioEngine.SAMPLE_RATE * 2 * 4, sound)).use { watch(name, it, 180) }
        }
    }

    /** Notas que entram, escorregam e saem a cada quadro, em qualquer altura, em todos os canais ao vivo. */
    private class Crowd(bank: SoundBank = synthesized()) : EngineSource(bank) {
        private val random = Random(8)
        private val held = ArrayDeque<Int>()
        private val channels = LiveNotes.FIRST_CHANNEL until LiveNotes.FIRST_CHANNEL + LiveNotes.CHANNELS
        var most = 0
            private set

        init {
            for (channel in channels) bank.assign(engine, channel, Role.MELODY, "sine")
        }

        override fun next(samples: Int): SoundFrame {
            repeat(random.nextInt(8)) { held += engine.live.start(random.nextFloat() * 127, random.nextFloat(), channels.random(random)) }
            repeat(random.nextInt(8)) { held.removeFirstOrNull()?.let(engine.live::release) }
            held.randomOrNull(random)?.let { engine.live.slide(it, random.nextFloat() * 127) }
            return play(samples).also { most = maxOf(most, it.voiceCount) }
        }

        override fun act(what: String, value: String?) = false
    }

    companion object {
        /** Os efeitos leem as notas, e não o timbre: com ondas simples, o motor não precisa das gravações. */
        private fun synthesized() = SoundBank({ error("$it: aqui ninguém usa gravações") })

        private const val WIDTH = 216
        private const val HEIGHT = 468
        private const val FRAMES = 12
        private const val ODD = 40
        private lateinit var context: LabContext
        private lateinit var gl: Gl
        private lateinit var target: RenderTexture

        @BeforeClass
        @JvmStatic
        fun open() {
            context = LabContext()
            context.needsCard()
            gl = LabGl()
            target = RenderTexture(gl, WIDTH, HEIGHT, Gl.RGBA8)
        }

        @AfterClass
        @JvmStatic
        fun close() = context.close()
    }
}
