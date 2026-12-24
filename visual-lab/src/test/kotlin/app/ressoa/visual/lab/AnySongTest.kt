package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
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
import app.ressoa.visual.StageSettings
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import org.junit.AfterClass
import org.junit.BeforeClass
import java.io.File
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

    /** O começo, o meio e o fim de [song], com todos os palcos olhando o mesmo som. Trocar de música não recomeça nenhum deles. */
    private fun watch(name: String, song: Song) {
        // Os desenhos leem as notas, e não o timbre: com a onda mais simples, o motor não precisa das gravações.
        val plain = song.copy(tracks = song.tracks.map { it.copy(timbre = if (it.role == Role.DRUMS) "kit-909" else "sine") })
        val seconds = TempoMap(plain).seconds(plain.lengthTicks)
        SongSource(plain, SoundBank({ error("$it: aqui ninguém usa gravações") })).use { source ->
            for (part in listOf(0.0, 0.5, 0.98)) {
                source.act("seek", "${seconds * part}")
                repeat(FRAMES) {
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
            }
        }
        assertEquals(Gl.NO_ERROR, gl.getError(), name)
    }

    private fun finish(songs: Int) {
        stages.values.forEach { it.destroy() }
        println("$songs músicas por ${EffectId.entries.size} efeitos")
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
        finish(files.size)
    }

    @Test
    fun `uma musica composta em cada estilo`() {
        for ((i, style) in Styles.all.withIndex()) {
            watch(style.id, Composer.compose(ComposeRequest(style, Mood.entries[i % Mood.entries.size], seconds = 60, seed = 70L + i)))
        }
        finish(Styles.all.size)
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
        finish(ODD)
    }

    companion object {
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
