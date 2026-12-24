package app.ressoa.theory

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BasicsTest {
    @Test
    fun `60 Hz aparece como Si1, menos 49 cents`() {
        assertEquals("Si1, \u221249 cents", Pitch.nearest(60.0).label())
        assertEquals("B1, \u221249 cents", Pitch.nearest(60.0).label(english = true))
        assertEquals("Lá4", Pitch.nearest(440.0).label())
        assertEquals("Fá\u22121, \u221218 cents", Pitch.nearest(10.8).label())
    }

    @Test
    fun `escala devolve graus para cima e para baixo da tônica`() {
        val g = Scale(7, ScaleKind.MAJOR)
        assertEquals(listOf(55, 57, 59, 60, 62, 64, 66, 67), (0..7).map { g.pitch(it, 60) })
        assertEquals(54, g.pitch(-1, 60))
        assertEquals(-1, g.degree(54, 60))
        assertEquals(null, g.degree(61, 60))
    }

    @Test
    fun `detecta o tom pelas notas`() {
        val cMajor = listOf(60, 62, 64, 65, 67, 69, 71, 72, 67, 64, 60).mapIndexed { i, p -> Note(i * 480, 480, p, 90) }
        assertEquals(Key(0, false), Key.detect(cMajor))
        val aMinor = listOf(57, 60, 64, 69, 68, 69, 71, 72, 69, 64, 57).mapIndexed { i, p -> Note(i * 480, 480, p, 90) }
        assertEquals(Key(9, true), Key.detect(aMinor))
    }

    @Test
    fun `música vai para texto e volta idêntica`() {
        val song = Song(
            id = "teste", title = "Teste", lengthTicks = 3840,
            tracks = listOf(
                Track(Role.MELODY, "piano", listOf(Note(0, 480, 60, 100), Note(480, 240, 64, 80))),
                Track(
                    Role.BASS, "sub", listOf(Note(0, 1920, 36, 110)), sound = TrackSound(sidechain = 0.6f, mono = true),
                    automation = listOf(
                        AutomationLane(AutomationTarget.LOW_PASS_HZ, listOf(AutomationPoint(0, 200f), AutomationPoint(1920, 4000f))),
                    ),
                ),
            ),
            tempos = listOf(TempoMark(0, 90.0), TempoMark(1920, 140.0)),
            chords = listOf(ChordMark(0, Chord(0, ChordQuality.MAJOR7))),
            sections = listOf(SectionMark(0, SectionKind.A)),
        )
        assertEquals(song, Song.decode(song.encode()))
    }

    @Test
    fun `segundos seguem as mudanças de andamento`() {
        val song = Song("t", "t", emptyList(), 3840, tempos = listOf(TempoMark(0, 60.0), TempoMark(960, 120.0)))
        val map = TempoMap(song)
        assertEquals(2.0, map.seconds(960), 1e-9)
        assertEquals(2.5, map.seconds(1440), 1e-9)
        assertEquals(1440.0, map.tick(2.5), 1e-6)
    }

    @Test
    fun `compassos mudam com a fórmula`() {
        val song = Song("t", "t", emptyList(), 480 * 11, meters = listOf(MeterMark(0, 4, 4), MeterMark(1920, 3, 4)))
        val map = TempoMap(song)
        assertEquals(listOf(0, 1920, 3360, 4800), map.barStarts(song.lengthTicks))
        assertEquals(2, map.bar(3360).bar)
        assertEquals(480, map.bar(3840).tickInBar)
    }

    @Test
    fun `acorde com baixo trocado mostra a barra`() {
        assertEquals("Dó7M", Chord(0, ChordQuality.MAJOR7).label())
        assertEquals("Sol/Si", Chord(7, ChordQuality.MAJOR, bass = 11).label())
        assertTrue(ChordQuality.DIMINISHED7.tension > ChordQuality.DOMINANT7.tension)
    }

    @Test
    fun `o acorde se escreve na língua e no tom de quem lê`() {
        val major7 = Chord(10, ChordQuality.MAJOR7)
        assertEquals("Si♭7M", major7.label(Key(5, false)))
        assertEquals("B♭maj7", major7.label(Key(5, false), english = true))
        assertEquals("Lá♭7M", Chord(8, ChordQuality.MAJOR7).label(Key(0, false)), "emprestado de Dó menor")
        assertEquals("Fá♯7", Chord(6, ChordQuality.DOMINANT7).label(Key(11, true)))
        assertEquals("Fá♯°", Chord(6, ChordQuality.DIMINISHED).label(Key(7, true)), "a sensível de Sol menor")
        assertTrue(ChordQuality.entries.none { 'M' in it.english })
    }

    @Test
    fun `a escala se escreve com uma letra para cada nota`() {
        fun names(tonic: Int, kind: ScaleKind) = Scale(tonic, kind).let { s ->
            s.pitchClasses.map { Pitch.className(it, flats = s.prefersFlats) }
        }
        assertEquals(listOf("Dó", "Ré", "Mi", "Fá", "Sol", "Lá", "Si♭"), names(0, ScaleKind.MIXOLYDIAN))
        assertEquals(listOf("Ré", "Mi", "Fá♯", "Sol", "Lá", "Si", "Dó♯"), names(2, ScaleKind.MAJOR))
        assertEquals(listOf("Dó", "Mi♭", "Fá", "Sol", "Si♭"), names(0, ScaleKind.MINOR_PENTATONIC))
        assertTrue(!Scale(0, ScaleKind.CHROMATIC).prefersFlats)
    }
}

class TimbresTest {
    @Test
    fun `há pelo menos 30 timbres sintetizados e 30 reais, sem identificador repetido`() {
        assertTrue(Timbres.synthesized.size >= 30)
        assertTrue(Timbres.sampled.size >= 30)
        assertEquals(Timbres.all.size, Timbres.all.map { it.id }.toSet().size)
        assertEquals(Drum.entries.size, Drum.entries.map { it.midi }.toSet().size)
    }
}
