package app.ressoa.theory.suggest

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Key
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.ToolSongs
import app.ressoa.theory.ToolSongs.line
import app.ressoa.theory.Track
import app.ressoa.theory.record.PlayedNote
import app.ressoa.theory.record.Take
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SuggestTest {
    private val rising = line(60 to 1.0, 62 to .5, 64 to .5, 67 to 2.0, 65 to 1.0, 69 to 1.0, 67 to 2.0)
    private val minor = line(69 to 1.0, 72 to .5, 71 to .5, 69 to 1.0, 76 to 1.0, 74 to .5, 72 to .5, 71 to 1.0, 68 to 1.0, 69 to 1.0)
    private val phrases = listOf(
        rising, minor, ToolSongs.waltz().tracks[0].notes.take(9), line(62 to 1.0), line(60 to .5, 64 to .5, 67 to .5, 72 to .5),
    )

    @Test
    fun `próximas notas ficam no tom, têm peso entre 0 e 1 e a primeira vale 1`() {
        phrases.forEach { played ->
            val suggester = Suggester()
            val key = suggester.keyOf(played)
            val next = suggester.nextNotes(played)
            assertEquals(1f, next.first().weight)
            assertTrue(next.size >= 4)
            next.forEach {
                assertTrue(it.weight in 0f..1f && it.pitch.mod(12) in key.pitchClasses, "$it em ${key.label()}")
            }
            assertEquals(next.sortedByDescending { it.weight }.map { it.weight }, next.map { it.weight })
        }
    }

    @Test
    fun `frase curta acha o tom em que todas as notas cabem`() {
        assertEquals(Key(0, false), Suggester().keyOf(line(60 to 1.0, 62 to .5, 64 to .5, 67 to 2.0)))
        assertEquals(Key(9, true), Suggester().keyOf(minor))
        assertEquals(Key(7, true), Suggester().keyOf(line(67 to .5, 70 to .5, 74 to 1.0, 72 to .5, 70 to .5, 69 to 1.0, 66 to 2.0)))
        // Sol, Mi, Fá, Lá: o Fá natural exclui Sol maior, que o perfil estatístico escolheria.
        val key = Suggester().keyOf(line(67 to 1.0, 64 to .5, 65 to .5, 67 to 2.0, 69 to 1.0, 65 to .5, 67 to .5, 69 to 2.0))
        assertTrue(listOf(64, 65, 67, 69).all { it.mod(12) in key.pitchClasses }, key.label())
    }

    @Test
    fun `a sensível puxa para a tônica`() {
        val next = Suggester(key = Key(0, false)).nextNotes(line(67 to 1.0, 69 to 1.0, 71 to 1.0))
        assertEquals(72, next.first().pitch)
        assertTrue(next.first().rest)
    }

    @Test
    fun `depois de um salto grande a preferida volta em sentido contrário`() {
        val next = Suggester(key = Key(0, false)).nextNotes(line(60 to 1.0, 62 to 1.0, 60 to 1.0, 69 to 1.0)).first()
        assertTrue(next.pitch in 65..68, "$next")
    }

    @Test
    fun `respeita a escala escolhida na Grade e a faixa do teclado`() {
        val scale = Scale(9, ScaleKind.MINOR_PENTATONIC)
        val next = Suggester(scale = scale).nextNotes(line(69 to 1.0, 72 to 1.0, 74 to 1.0), range = 60..76)
        assertTrue(next.isNotEmpty() && next.all { it.pitch in scale && it.pitch in 60..76 })
    }

    @Test
    fun `sem nada tocado, sugere começar pelas notas de repouso`() {
        assertTrue(Suggester().nextNotes(emptyList()).all { it.rest })
        assertEquals(4, Suggester().chords(emptyList()).size)
    }

    @Test
    fun `quatro acordes diferentes entre si, cada um com seu papel`() {
        phrases.forEach { played ->
            for (seed in 0L..9L) {
                val suggester = Suggester(seed = seed)
                val key = suggester.keyOf(played)
                val four = suggester.chords(played)
                assertEquals(ChordMood.entries, four.map { it.mood })
                assertEquals(4, four.map { it.chord.root }.toSet().size, "$four")
                assertTrue(four[0].chord.isDiatonic(key) && four[1].chord.isDiatonic(key))
                assertTrue(four[2].chord.quality.tension >= 0.6f)
                assertTrue(four[3].chord.pitchClasses.any { it !in key.pitchClasses }, "surpresa sem nota de fora: ${four[3]}")
            }
        }
    }

    @Test
    fun `depois da dominante o seguro é voltar para casa, e o suave guarda notas em comum`() {
        val four = Suggester(key = Key(0, false)).chords(rising, current = Chord(7, ChordQuality.DOMINANT7))
        assertEquals(Chord(0, ChordQuality.MAJOR), four[0].chord)
        val smooth = Suggester(key = Key(0, false)).chords(rising, current = Chord(0, ChordQuality.MAJOR))[1].chord
        assertTrue(smooth.pitchClasses.count { it in listOf(0, 4, 7) } >= 2, "$smooth")
    }

    @Test
    fun `o voicing toca o acorde inteiro, com o baixo embaixo e sem embolar no grave`() {
        phrases.flatMap { Suggester().chords(it) }.forEach { s ->
            assertEquals(s.chord.pitchClasses.toSet(), s.voicing.map { it.mod(12) }.toSet())
            assertEquals(s.chord.bass, s.voicing.first().mod(12))
            assertEquals(s.voicing.sorted(), s.voicing)
            assertTrue(s.voicing.first() in 40..52 && s.voicing.drop(1).all { it in 55..80 } && s.voicing.size in 4..5, "$s")
        }
    }

    @Test
    fun `completa quatro compassos cheios, dentro do tom, com cadência na tônica`() {
        phrases.forEach { played ->
            for (seed in 0L..9L) {
                val suggester = Suggester(seed = seed)
                val c = suggester.complete(played)
                assertTrue(c.start >= played.last().start && c.start % 1920 == 0)
                assertEquals(c.start + 4 * 1920, c.end)
                assertEquals(c.end, c.notes.last().end)
                c.notes.zipWithNext { a, b -> assertTrue(a.end <= b.start) }
                assertTrue(c.notes.all { it.pitch.mod(12) in c.key.pitchClasses })
                assertEquals(c.key.tonic, c.notes.last().pitch.mod(12))
                assertTrue(kotlin.math.abs(c.notes.last().pitch - c.notes[c.notes.size - 2].pitch) <= 2)
                assertEquals((c.key.tonic + 7).mod(12), c.chords[2].chord.root)
                assertEquals(c.key.tonic, c.chords[3].chord.root)
                c.notes.zipWithNext { a, b -> assertTrue(kotlin.math.abs(a.pitch - b.pitch) <= 12, "salto ${a.pitch} para ${b.pitch}") }
            }
        }
    }

    @Test
    fun `a continuação reaproveita o ritmo do motivo e cai em nota do acorde no primeiro tempo`() {
        val c = Suggester().complete(rising)
        val answer = c.notes.filter { it.start < c.start + 1920 }.map { it.start - c.start to it.length }
        assertEquals(rising.filter { it.start < 1920 }.map { it.start to it.length }, answer)
        c.chords.forEach { mark -> assertTrue(c.notes.first { it.start == mark.tick }.pitch in mark.chord) }
    }

    @Test
    fun `completar em três por quatro fecha compassos de três`() {
        val c = Suggester().complete(ToolSongs.waltz().tracks[0].notes.take(9), MeterMark(0, 3, 4))
        assertEquals(4 * 1440, c.end - c.start)
        assertEquals(0, c.start % 1440)
    }

    @Test
    fun `mesma entrada e mesma semente dão a mesma resposta, e outra semente varia`() {
        assertEquals(Suggester(seed = 5).complete(rising), Suggester(seed = 5).complete(rising))
        assertEquals(Suggester(seed = 5).chords(rising), Suggester(seed = 5).chords(rising))
        assertTrue((0L..9L).map { Suggester(seed = it).complete(rising) }.toSet().size > 1)
    }

    @Test
    fun `cifra deduzida acerta a que foi escrita`() {
        listOf(ToolSongs.waltz(), ToolSongs.march()).forEach { song ->
            val found = Harmony.infer(song)
            val bars = TempoMap(song).barStarts(song.lengthTicks)
            val right = bars.count { t -> found.last { it.tick <= t }.chord.root == song.chords.last { it.tick <= t }.chord.root }
            assertTrue(right >= bars.size - 1, "${song.title}: $right de ${bars.size}")
        }
    }

    @Test
    fun `cifra de tema menor sem marcação usa a dominante com sensível`() {
        val chords = Harmony.infer(ToolSongs.minorTune())
        val dominant = chords.last { it.tick <= 3 * 1920 }.chord
        assertEquals(4, dominant.root)
        assertTrue(8 in dominant.pitchClasses)
        assertNotEquals(0, chords.size)
    }

    @Test
    fun `anacruse da melodia e baixo alternado não viram baixo do acorde`() {
        // Só a melodia no primeiro tempo; depois Dó grave, acorde, Sol mais grave ainda, acorde.
        val left = listOf(Note(480, 480, 48, 80), Note(960, 480, 43, 80), Note(1440, 480, 52, 60), Note(1440, 480, 60, 60))
        val song = Song(
            "b", "b", lengthTicks = 1920,
            tracks = listOf(Track(Role.MELODY, "piano", line(76 to 1.0, 79 to 3.0)), Track(Role.HARMONY, "piano", left)),
        )
        assertEquals(listOf(Chord(0, ChordQuality.MAJOR)), Harmony.infer(song).map { it.chord })
    }

    @Test
    fun `linha de cima de um acorde quebrado ignora o acompanhamento preso embaixo`() {
        val notes = listOf(Note(0, 960, 76, 90), Note(0, 960, 60, 60), Note(480, 480, 55, 60), Note(960, 480, 77, 90))
        assertEquals(listOf(76, 77), topLine(notes).map { it.pitch })
        assertTrue(Harmony.infer(ToolSongs.march().copy(tracks = ToolSongs.march().tracks.filter { it.role == Role.DRUMS })).isEmpty())
    }

    private val degrees = listOf(
        listOf(0, 2, 4, 3, 2, 1, 2, 0) to listOf(1.0, 1.0, .5, .5, 1.0, 1.0, 1.0, 2.0),
        listOf(0, 1, 2, 3, 4, 3, 2, 1) to listOf(.5, .5, .5, .5, .5, .5, .5, .5),
        listOf(4, 3, 1, 0, 1, 2) to listOf(1.5, .5, 2.0, 1.0, 1.0, 2.0),
    )

    private fun inScale(scale: Scale) = degrees.map { (steps, beats) ->
        line(*steps.map { scale.pitch(it, 62) }.zip(beats).toTypedArray())
    }

    @Test
    fun `com a escala escolhida, os quatro acordes e os da continuação só têm notas dela`() {
        for (kind in ScaleKind.entries) for (tonic in 0..11) for (seed in 0L..2L) {
            val scale = Scale(tonic, kind)
            inScale(scale).forEach { played ->
                val suggester = Suggester(scale = scale, seed = seed)
                val four = suggester.chords(played)
                assertEquals(4, four.map { it.chord }.toSet().size, "$scale: $four")
                // Com seis notas a um tom uma da outra, os acordes que existem se repetem com outro baixo.
                val augmented = four.count { it.chord.quality == ChordQuality.AUGMENTED }
                assertTrue(augmented <= 1 || kind == ScaleKind.WHOLE_TONE, "$scale: $four")
                val all = four.map { it.chord } + suggester.complete(played).chords.map { it.chord }
                all.forEach { chord -> assertTrue(chord.pitchClasses.all { it in scale.pitchClasses }, "$scale: ${chord.label()}") }
                four.forEach { s -> assertEquals(s.chord.pitchClasses.toSet(), s.voicing.map { it.mod(12) }.toSet()) }
            }
        }
    }

    /** Fração do tempo em que a melodia, fora do acorde, fica a meio tom de uma nota dele. */
    private fun rubbing(c: Completion): Double {
        val rubbing = c.notes.filter { n ->
            val chord = c.chords.last { it.tick <= n.start }.chord
            n.pitch !in chord && chord.pitchClasses.any { (n.pitch - it).mod(12) in listOf(1, 11) }
        }
        return rubbing.sumOf { it.length } / c.notes.sumOf { it.length }.toDouble()
    }

    @Test
    fun `em nenhuma escala a continuação arranha o acorde mais de um décimo do tempo`() {
        for (kind in ScaleKind.entries) {
            val worst = (0..11).flatMap { tonic -> inScale(Scale(tonic, kind)).map { Scale(tonic, kind) to it } }
                .flatMap { (scale, played) -> (0L..3L).map { rubbing(Suggester(scale = scale, seed = it).complete(played)) } }.max()
            assertTrue(worst <= 0.1, "$kind: %.0f%%".format(100 * worst))
        }
        phrases.forEach { played -> (0L..9L).forEach { assertTrue(rubbing(Suggester(seed = it).complete(played)) <= 0.1) } }
    }

    @Test
    fun `sem escala escolhida, os acordes seguem as notas tocadas`() {
        // Dó maior com Si bemol e Fá sustenido, o modo do baião: Fá maior e Sol com sétima brigariam com a melodia.
        val played = line(60 to 1.0, 64 to .5, 67 to .5, 70 to 1.0, 69 to .5, 66 to .5, 67 to .5, 64 to .5, 60 to 2.0)
        val northeastern = Scale(0, ScaleKind.NORTHEASTERN).pitchClasses
        val suggester = Suggester(key = Key(0, false))
        (suggester.chords(played).map { it.chord } + suggester.complete(played).chords.map { it.chord })
            .forEach { chord -> assertTrue(chord.pitchClasses.all { it in northeastern }, chord.label()) }
    }

    @Test
    fun `mão torta não tira a nota do primeiro tempo da continuação`() {
        val rhythms = listOf(
            List(8) { 1.0 }, listOf(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 2.0), listOf(1.0, .5, .5, 1.0, 1.0, 1.0, .5, .5, 1.0, 1.0),
        )
        val pitches = listOf(60, 62, 64, 67, 69, 67, 64, 62, 60, 64)
        for (rhythm in rhythms) for (hand in listOf(0.0, 0.01, 0.02)) for (bpm in 70..150 step 4) for (seed in 1..10) {
            val random = kotlin.random.Random(seed * 997 + bpm)
            var at = 1.0
            val take = Take(rhythm.mapIndexed { i, d ->
                val start = at + (random.nextDouble() * 2 - 1) * hand
                at += d * 60 / bpm
                PlayedNote(pitches[i], 100, start, start + d * 54 / bpm)
            })
            val groove = take.groove()
            val c = Suggester().complete(take.toNotes(groove, strength = 1f), groove.meter)
            val where = "$rhythm, mão $hand, $bpm, semente $seed"
            assertTrue(c.notes.all { it.length >= 60 }, where)
            c.chords.forEach { bar -> assertTrue(c.notes.any { it.start == bar.tick }, where) }
        }
    }
}
