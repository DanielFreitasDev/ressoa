package app.ressoa.theory.record

import app.ressoa.theory.Key
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.ToolSongs
import java.util.Random
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecordTest {
    /** Toca as notas como uma pessoa: cada uma adianta ou atrasa um pouco, e o andamento escorrega ao longo da gravação. */
    private fun perform(notes: List<Note>, bpm: Double, jitter: Double, seed: Long, drift: Double = 0.0, lead: Double = 1.3): Take {
        val random = Random(seed)
        val recorder = LiveRecorder()
        fun seconds(tick: Int) = lead + tick / 480.0 * 60 / bpm * (1 + drift * tick / 15360.0)
        data class Event(val at: Double, val on: Boolean, val note: Note)
        notes.flatMap { n ->
            val start = seconds(n.start) + (random.nextGaussian() * jitter).coerceIn(-2.5 * jitter, 2.5 * jitter)
            listOf(Event(start, true, n), Event(maxOf(start + 0.05, seconds(n.end) - 0.03), false, n))
        }.sortedWith(compareBy({ it.at }, { it.on })).forEach { e ->
            if (e.on) recorder.liveOn(e.note.pitch, e.note.velocity, e.at) else recorder.liveOff(e.note.pitch, e.at)
        }
        return recorder.stop(1000.0)
    }

    private fun theme(index: Int) = ToolSongs.all[index].tracks[0].notes

    @Test
    fun `acha o andamento de quem toca com balanço de gente`() {
        var right = 0
        var total = 0
        for (bpm in listOf(72.0, 84.0, 96.0, 112.0, 126.0, 140.0)) for (song in 0..2) for (seed in 0L..4L) {
            val found = perform(theme(song), bpm, 0.018, seed).groove().bpm
            total++
            if (abs(found - bpm) / bpm < 0.02) right++
        }
        assertTrue(right >= total * 0.9, "$right de $total")
    }

    @Test
    fun `quantizado por inteiro, devolve a partitura que a pessoa tinha na cabeça`() {
        for (song in 0..2) for (seed in 0L..4L) {
            val take = perform(theme(song), 108.0, 0.015, seed)
            val notes = take.toNotes(take.groove(), strength = 1f)
            assertEquals(theme(song).map { it.start to it.pitch }, notes.map { it.start to it.pitch }, "música $song, semente $seed")
        }
    }

    @Test
    fun `quem acelera aos poucos ainda cai na grade certa`() {
        val take = perform(theme(1), 100.0, 0.01, 3, drift = -0.06)
        assertEquals(theme(1).map { it.start }, take.toNotes(take.groove(), strength = 1f).map { it.start })
    }

    @Test
    fun `dobro e metade do andamento mudam a escrita, e não o que se ouve`() {
        val take = perform(theme(1), 104.0, 0.012, 4)
        val groove = take.groove()
        fun heard(g: Groove) = take.toNotes(g, strength = 1f).let { notes -> notes.map { (it.start - notes[0].start) / g.bpm } }
        for (other in listOf(groove.doubled(), groove.halved())) {
            heard(groove).zip(heard(other)).forEach { (a, b) -> assertEquals(a, b, 1e-9) }
        }
    }

    @Test
    fun `reconhece tercinas`() {
        val swing = (0 until 16).flatMap { listOf(Note(it * 480, 300, 60 + it % 5, 100), Note(it * 480 + 320, 140, 64, 70)) }
        val groove = perform(swing, 120.0, 0.008, 1).groove()
        assertEquals(160, groove.grid)
        assertEquals(120.0, groove.bpm, 2.0)
    }

    @Test
    fun `sem quantizar, o tempo entre as notas é o que foi tocado`() {
        val take = perform(theme(1), 97.0, 0.02, 5)
        val groove = take.groove()
        val notes = take.toNotes(groove)
        take.notes.zipWithNext().zip(notes.zipWithNext()).forEach { (seconds, ticks) ->
            val played = seconds.second.start - seconds.first.start
            assertEquals(played, (ticks.second.start - ticks.first.start) * 60 / groove.bpm / 480, 0.003)
        }
    }

    @Test
    fun `quantizar pela metade fica no meio do caminho`() {
        val take = Take(listOf(PlayedNote(60, 90, 0.0, 0.4), PlayedNote(62, 90, 0.55, 0.9)))
        val groove = Groove.click(120.0, grid = 480)
        assertEquals(listOf(0, 528), take.toNotes(groove).map { it.start })
        assertEquals(listOf(0, 504), take.toNotes(groove, strength = 0.5f).map { it.start })
        assertEquals(listOf(0, 480), take.toNotes(groove, strength = 1f).map { it.start })
    }

    @Test
    fun `com metrônomo, o silêncio antes da primeira nota é guardado e a anacruse entra antes da barra`() {
        val late = Take(listOf(PlayedNote(60, 90, 1.01, 1.4)))
        assertEquals(960, late.toNotes(Groove.click(120.0), strength = 1f).single().start)
        val early = Take(listOf(PlayedNote(60, 90, 1.5, 1.9), PlayedNote(62, 90, 2.0, 2.4)))
        assertEquals(listOf(1440, 1920), early.toNotes(Groove.click(120.0, downbeat = 2.0), strength = 1f).map { it.start })
        val hasty = Take(listOf(PlayedNote(60, 90, 1.97, 2.4), PlayedNote(62, 90, 2.5, 2.9)))
        assertEquals(0, hasty.toNotes(Groove.click(120.0, downbeat = 2.0)).first().start)
    }

    @Test
    fun `a gravação vira música com tom, cifra e compassos fechados`() {
        val song = perform(theme(1), 112.0, 0.012, 2).toSong("Minha ideia", "piano", strength = 1f)
        assertEquals(Key(0, false), song.key)
        assertEquals(8 * 1920, song.lengthTicks)
        assertTrue(song.chords.isNotEmpty() && song.tracks.single().notes.all { it.end <= song.lengthTicks })
        assertEquals(song, Song.decode(song.encode()))
        val waltz = perform(theme(0), 150.0, 0.01, 2).toSong("Valsa", "piano", meter = MeterMark(0, 3, 4), strength = 1f)
        assertEquals(16 * 1440, waltz.lengthTicks)
    }

    /** Um ritmo, em semínimas, tocado com a mão tremendo até [hand] segundos. */
    private fun tap(beats: List<Double>, bpm: Int, seed: Int, hand: Double = 0.012): Take {
        val random = kotlin.random.Random(seed * 31 + bpm)
        var at = 1.0
        return Take(beats.mapIndexed { i, d ->
            val start = at + (random.nextDouble() * 2 - 1) * hand
            at += d * 60 / bpm
            PlayedNote(60 + i % 5, 100, start, start + d * 54 / bpm)
        })
    }

    private val inFour = mapOf(
        "samba" to listOf(.25, .5, .25, .5, .5, .25, .5, .25, 1.0),
        "baião" to listOf(.75, .25, .5, .5, .5, .5, .5, .5),
        "bossa" to listOf(1.5, .5, 1.0, .5, 1.5, .5, 1.0, 1.5),
        "rock" to List(8) { .5 },
        "marcha" to listOf(1.0, .5, .5, 1.0, .5, .5, 1.0, .5),
    )

    @Test
    fun `quem começa no tempo não vira anacruse, e ritmo de quatro não vira valsa`() {
        inFour.forEach { (name, beats) ->
            val takes = (72..144 step 4).flatMap { bpm -> (1..8).map { tap(beats, bpm, it) } }
            val pickups = takes.count { abs(it.groove().downbeat - it.notes[0].start) > 0.06 }
            assertTrue(pickups <= takes.size / 50, "$name: anacruse em $pickups de ${takes.size}")
            assertEquals(0, takes.count { it.groove().beats == 3 }, name)
        }
    }

    @Test
    fun `reconhece a valsa`() {
        val waltzes = listOf(
            theme(0).map { it.length / 480.0 }, listOf(2.0, 1.0, 2.0, 1.0, 1.0, 1.0, 1.0, 3.0), listOf(1.5, .5, 1.0, 1.5, .5, 1.0, 3.0),
            listOf(1.0, 1.0, 1.0, 2.0, 1.0, 1.0, 1.0, 1.0, 2.0, 1.0),
        )
        val takes = waltzes.flatMap { beats -> (84..180 step 8).flatMap { bpm -> (1..4).map { tap(beats, bpm, it) } } }
        val right = takes.count { it.groove().beats == 3 }
        assertTrue(right >= takes.size * 0.9, "$right de ${takes.size}")
    }

    @Test
    fun `mudar o começo do compasso, o andamento e a conta não muda o que se ouve`() {
        val take = perform(theme(1), 104.0, 0.012, 4)
        val groove = take.groove()
        fun starts(g: Groove, strength: Float) = take.toNotes(g, strength = strength).map { it.start }
        val whole = starts(groove, 1f)
        val later = starts(groove.shifted(1), 1f)
        assertEquals(whole.map { it - groove.grid }, later.map { it - groove.meter.barTicks })
        assertEquals(whole.map { it + groove.grid }, starts(groove.shifted(-1), 1f))
        assertEquals(whole, starts(groove.shifted(3).shifted(-3), 1f))
        assertEquals(whole, starts((1..groove.meter.barTicks / groove.grid).fold(groove) { g, _ -> g.shifted(1) }, 1f))
        for (other in listOf(groove.shifted(5), groove.counted(3), groove.halved().shifted(-1), take.groove(111.0), take.groove(140.0))) {
            val played = take.notes.map { it.start - take.notes[0].start }
            val heard = take.toNotes(other).let { notes -> notes.map { (it.start - notes[0].start) * 60 / other.bpm / 480 } }
            played.zip(heard).forEach { (a, b) -> assertEquals(a, b, 0.003) }
        }
        assertEquals(111.0, take.groove(111.0).bpm)
    }

    @Test
    fun `bater no ritmo conserta o samba em que a máquina errou o andamento`() {
        for (bpm in 72..144 step 4) for (seed in 1..8) {
            val take = tap(inFour.getValue("samba"), bpm, seed)
            val groove = take.groove(bpm * 1.025, tapped = true)
            assertEquals(1.0, groove.bpm / bpm, 0.025, "$bpm, semente $seed")
            val wanted = inFour.getValue("samba").runningFold(0.0) { at, d -> at + d }.dropLast(1).map { (it * 480).toInt() }
            assertEquals(wanted, take.toNotes(groove, strength = 1f).map { it.start }, "$bpm, semente $seed")
        }
    }

    @Test
    fun `eventos estranhos não perdem nem prendem nota`() {
        val r = LiveRecorder()
        r.liveOff(60, 0.1)
        r.liveOn(60, 100, 0.2)
        r.liveOn(60, 90, 0.5)
        r.liveOff(60, 0.5)
        r.liveOn(64, 300, 0.6)
        r.liveOn(200, 80, 0.7)
        val take = r.stop(1.0)
        assertEquals(listOf(0.2 to 0.5, 0.5 to 0.52, 0.6 to 1.0), take.notes.map { it.start to it.end })
        assertEquals(127, take.notes.last().velocity)
        assertTrue(r.stop(2.0).notes.isEmpty())
    }

    @Test
    fun `gravação vazia, de uma nota só ou com tudo junto não derruba`() {
        val one = PlayedNote(60, 90, 3.0, 3.5)
        for (take in listOf(Take(emptyList()), Take(listOf(one)), Take(listOf(one, one.copy(pitch = 64), one.copy(pitch = 67))))) {
            val song = take.toSong("t", "piano", strength = 1f)
            assertEquals(take.notes.size, song.noteCount)
            assertEquals(1920, song.lengthTicks)
        }
        assertEquals(0, Take(listOf(one)).toSong("t", "piano").tracks[0].notes[0].start)
        assertEquals(Role.DRUMS, Take(listOf(one.copy(pitch = 36))).toSong("t", "kit-808", role = Role.DRUMS).tracks[0].role)
    }
}
