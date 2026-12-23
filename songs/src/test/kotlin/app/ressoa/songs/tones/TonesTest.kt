package app.ressoa.songs.tones

import app.ressoa.songs.SongCatalog
import app.ressoa.songs.ToneKind
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Timbres
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Os 40 toques, lidos dos arquivos que vão para o app e tocados com o motor dele. */
class TonesTest {
    private class Saved(val tone: Tone, val song: Song)

    private val saved = Tones.all.map { Saved(it, Song.decode(File(Tones.folder, "${it.id}.json").readText())) }

    private val catalog = SongCatalog { File("src/main/assets", it).inputStream() }

    private fun check(faults: List<String>) = assertTrue(faults.isEmpty(), faults.joinToString("\n"))

    @Test
    fun `são 12 chamadas, 8 alarmes e 20 avisos, com nomes só deles`() = runTest {
        assertEquals(mapOf(ToneKind.CALL to 12, ToneKind.ALARM to 8, ToneKind.ALERT to 20), Tones.all.groupingBy { it.kind }.eachCount())
        val songs = catalog.songs()
        val named = listOf(
            Tones.all.map { it.id },
            Tones.all.map { it.pt } + songs.map { it.title.pt },
            Tones.all.map { it.en } + songs.map { it.title.en },
        )
        for (names in named) {
            assertEquals(emptyList(), names.groupBy { it.lowercase() }.filter { it.value.size > 1 }.keys.toList())
        }
    }

    @Test
    fun `os arquivos são os que o gerador escreve`() {
        assertEquals(Tones.list(), File(Tones.folder, Tones.LIST).readText(), "catálogo velho: rode RecordTones")
        // O volume é medido na gravação; tirando ele, a partitura tem de ser a mesma.
        for (it in saved) {
            val raised = it.song.tracks.first().sound.gainDb - it.tone.song.tracks.first().sound.gainDb
            val again = it.tone.song.louder(raised)
            assertEquals(again.copy(tracks = again.tracks.map { t -> t.copy(sound = t.sound.copy(gainDb = 0f), automation = emptyList()) }),
                it.song.copy(tracks = it.song.tracks.map { t -> t.copy(sound = t.sound.copy(gainDb = 0f), automation = emptyList()) }),
                "${it.tone.id} mudou: rode RecordTones")
            it.song.tracks.zip(again.tracks).forEach { (a, b) -> assertEquals(b.sound.gainDb, a.sound.gainDb, 0.15f, it.tone.id) }
        }
        assertEquals(saved.map { "${it.tone.id}.json" }.toSet() + Tones.LIST, Tones.folder.list()!!.toSet())
    }

    @Test
    fun `duram o combinado e usam timbres que existem, dentro da faixa de cada um`() {
        for (it in saved) {
            val limits = if (it.tone.kind.loops) 8.0..24.0 else 0.3..2.0
            assertTrue(it.song.seconds in limits, "${it.tone.id}: ${it.song.seconds} s")
            for (track in it.song.tracks) {
                val where = "${it.tone.id}, ${track.timbre}"
                if (track.role == Role.DRUMS) {
                    assertNotNull(Kit.byId(track.timbre), where)
                    assertTrue(track.notes.all { n -> Drum.byMidi(n.pitch) != null }, where)
                } else {
                    val timbre = assertNotNull(Timbres[track.timbre], where)
                    assertEquals(emptyList(), track.notes.map { n -> n.pitch }.filter { p -> p !in timbre.low..timbre.high }, where)
                }
                assertTrue(track.notes.all { n -> n.velocity in 1..127 && n.length > 0 && n.end <= it.song.lengthTicks }, where)
            }
        }
    }

    @Test
    fun `a melodia mora entre 500 Hz e 4 kHz, onde o celular fala`() {
        val outside = saved.flatMap { s ->
            s.song.track(Role.MELODY)!!.notes.map { Ruler.hz(it.pitch.toDouble()) }.filter { it !in 500.0..4_000.0 }
                .map { "${s.tone.id}: %.0f Hz".format(it) }
        }
        check(outside)
    }

    @Test
    fun `soam no mesmo volume, sem estourar, sem emenda e inteiros no alto-falante do celular`() {
        val studio = ToneStudio()
        val faults = mutableListOf<String>()
        for (it in saved) {
            val kind = it.tone.kind
            val take = studio.take(it.song, kind)
            val sound = take.sound
            val phone = Ruler.phone(sound)
            fun expect(ok: Boolean, what: String) { if (!ok) faults += "${it.tone.id}: $what" }

            expect(abs(take.lufs - ToneStudio.target(kind)) <= 1f, "${take.lufs} LUFS")
            expect(take.peakDb <= -1f, "pico de ${take.peakDb} dBTP")
            val lost = Ruler.lufs(sound) - Ruler.lufs(phone)
            expect(lost <= 3, "o celular perde %.1f LU".format(lost))
            val clear = Ruler.clarity(it.song, phone, if (kind.loops) ToneStudio.ATTACK else 0).sorted()
            expect(clear[clear.size / 10] >= CLEAR, "a melodia some no meio dos outros sons: $clear")
            if (kind.loops) {
                val jump = Ruler.jump(sound)
                expect(jump < -60, "a emenda salta %.1f dBFS".format(jump))
            } else {
                val whole = studio.whole(it.song)
                val end = Ruler.peak(whole, sound.size / 2 - Ruler.RATE / 100, whole.size / 2)
                expect(end < -60, "a cauda ainda está em %.1f dBFS no fim".format(end))
                expect(Ruler.peak(sound, 0, Ruler.RATE / 20) > -40, "demora a começar")
            }
            if (kind == ToneKind.ALARM) {
                val quarter = it.song.seconds / 4
                val growth = Ruler.lufs(sound, quarter * 3) - Ruler.lufs(sound, 0.0, quarter)
                expect(growth >= 8, "cresce só %.1f LU".format(growth))
            }
        }
        check(faults)
    }

    @Test
    fun `nenhuma melodia lembra outra`() {
        val (long, short) = saved.partition { it.tone.kind.loops }
        val shapes = long.associate { it.tone.id to Shape.of(it.song) }
        val faults = mutableListOf<String>()
        shapes.entries.forEachIndexed { i, (id, shape) ->
            shapes.entries.drop(i + 1).forEach { (other, theirs) ->
                val shared = shape.shares(theirs)
                if (shared >= RUN) faults += "$id e $other têm $shared saltos iguais"
            }
        }
        // Um aviso são poucas notas: ali a ideia é o desenho inteiro, e nenhum pode repetir os saltos de outro, em ritmo nenhum. Os de
        // uma nota só se distinguem pela curva da altura.
        short.groupBy { Shape.of(it.song).steps }.filter { it.key.isNotEmpty() && it.value.size > 1 }
            .forEach { (steps, tones) -> faults += "${tones.map { it.tone.id }} têm os mesmos saltos: $steps" }
        check(faults)
        assertEquals(40, Tones.all.map { it.entry().outline }.distinct().size)
    }

    @Test
    fun `nenhuma melodia lembra as do catálogo nem as marcas sonoras conhecidas`() = runTest {
        val songs = catalog.songs().associate { it.id to Shape.of(catalog.load(it.id)) }
        assertTrue(songs.size >= 36)
        val faults = mutableListOf<String>()
        for (it in saved) {
            val shape = Shape.of(it.song)
            for ((name, theirs) in songs) {
                val shared = shape.shares(theirs)
                if (shared >= RUN) faults += "${it.tone.id} tem $shared saltos iguais aos de $name"
            }
            for ((name, steps) in BRANDS) {
                if (shape.steps.windowed(steps.size).any { part -> part == steps }) faults += "${it.tone.id} lembra $name"
            }
        }
        check(faults)
    }

    @Test
    fun `a régua da emenda acusa um corte e absolve uma volta inteira`() {
        fun tone(cycles: Double) = FloatArray(48_000 * 2) { (0.3 * sin(2 * PI * cycles * (it / 2) / 48_000)).toFloat() }
        assertTrue(Ruler.jump(tone(700.0)) < -90)
        assertTrue(Ruler.jump(tone(700.25)) > -15)
    }

    private companion object {
        /** Parte da energia que a nota da melodia guarda no alto-falante do celular, em nove de cada dez notas. */
        const val CLEAR = 0.3

        /** Oito notas seguidas com os mesmos saltos e o mesmo ritmo já são a mesma melodia. */
        const val RUN = 7

        /** Saltos, em semitons, de sinais que todo mundo reconhece. */
        val BRANDS = mapOf(
            "a valsa da Nokia" to listOf(-2, -8, 2, 5, -2, -9),
            "o sinal da Intel" to listOf(5, -5, 7),
            "o sinal da NBC" to listOf(9, -4),
            "o sinal da T-Mobile" to listOf(0, 0, 4, -4),
            "Contatos Imediatos" to listOf(2, -4, -12, 7),
            "os sinos de Westminster" to listOf(-2, -2, -5),
            "o segredo de Zelda" to listOf(-1, -3, -6, -1),
            "a vida extra de Mario" to listOf(3, 9, -4, 2, 5),
        )
    }
}
