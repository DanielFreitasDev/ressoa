package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.PcmFeed
import app.ressoa.engine.SongPhase
import app.ressoa.engine.SoundBank
import app.ressoa.theory.Chord
import app.ressoa.theory.ChordMark
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** O que a sonda conta aos efeitos quando o som é uma música ou um arquivo. */
class ProbeTest {
    private val bar = Song.PPQ * 4
    private val step = 400

    /** 120 batidas por minuto: um compasso dura 2 s. Dois de subida e dois de drop, com bumbo só no drop. */
    private val song = Song(
        id = "sonda",
        title = "Sonda",
        lengthTicks = 4 * bar,
        tempos = listOf(TempoMark(0, 120.0)),
        sections = listOf(SectionMark(0, SectionKind.BUILD), SectionMark(2 * bar, SectionKind.DROP)),
        chords = listOf(ChordMark(0, Chord(7, ChordQuality.DOMINANT7)), ChordMark(2 * bar, Chord(0, ChordQuality.MAJOR))),
        tracks = listOf(
            Track(Role.PAD, "organ", listOf(Note(0, 4 * bar, 60, 70), Note(0, 4 * bar, 64, 70))),
            Track(Role.MELODY, "sine", List(8) { Note(it * bar / 2, bar / 2 - 40, 72 + it, 90) }),
            Track(Role.DRUMS, "kit-909", List(8) { Note(2 * bar + it * Song.PPQ, 60, 36, 110) }),
        ),
    )

    private class Rig(latency: Int) : AutoCloseable {
        val bank = SoundBank({ error("sem gravações") })
        val engine = AudioEngine(bank)
        val probe = SoundProbe(engine)
        private val late = latency

        fun next(samples: Int): SoundFrame {
            engine.render(samples)
            return probe.update(engine.frames - late, samples / 48_000f)
        }

        override fun close() = engine.close()
    }

    @Test
    fun `a musica conta secao, subida, acorde e o papel de cada nota`() = Rig(latency = 0).use { rig ->
        rig.engine.song.load(song)
        assertEquals(0f, rig.next(step).tension)
        rig.engine.song.play()
        val roles = HashSet<Role>()
        var top = 0f
        var changes = -1
        val sections = ArrayList<SectionKind>()
        repeat((7.5 * 48_000 / step).roundToInt()) {
            val f = rig.next(step)
            for (i in 0 until f.voiceCount) roles += f.voices[i].role
            top = maxOf(top, f.build)
            if (f.sectionCount != changes) f.section?.let { sections += it }
            changes = f.sectionCount
            if (f.section == SectionKind.BUILD && f.tick > bar) assertTrue(f.tension > 0.5f && f.chord?.quality == ChordQuality.DOMINANT7)
        }
        assertEquals(setOf(Role.PAD, Role.MELODY, Role.DRUMS), roles)
        assertEquals(listOf(SectionKind.BUILD, SectionKind.DROP), sections)
        assertTrue(top > 0.98f, "a subida só chegou a $top")
        assertTrue(rig.probe.frame.tension < 0.05f, "o acorde de repouso ainda está tenso")
        assertEquals(song.noteCount, rig.probe.frame.score?.size)
        assertEquals(79.0, rig.probe.frame.leadMidi, 0.1, "a cor vem da melodia, e não do acorde, que é mais forte")

        rig.engine.song.pause()
        repeat(200) { rig.next(step) }
        assertNull(rig.probe.frame.section)
        assertNull(rig.probe.frame.chord)
        assertTrue(rig.probe.frame.tension < 0.01f && rig.probe.frame.build == 0f)
        assertTrue(rig.probe.frame.score != null, "em pausa a partitura continua")
    }

    @Test
    fun `o bumbo aparece quando o ouvido escuta, e so ele e batida`() = Rig(latency = 7200).use { rig ->
        rig.engine.song.load(song)
        rig.engine.song.play()
        val start = rig.engine.frames
        val beats = ArrayList<Double>()
        var before = 0f
        repeat((8.3 * 48_000 / step).roundToInt()) {
            val f = rig.next(step)
            if (f.beat > before + 0.2f) beats += (rig.engine.frames - 7200 - start) / 48_000.0
            before = f.beat
        }
        assertEquals(8, beats.size, "batidas em $beats")
        beats.forEachIndexed { i, at -> assertEquals(4.0 + i * 0.5, at, 0.012, "bumbo $i") }
    }

    @Test
    fun `calar uma faixa e mudar o tom chegam ao desenho`() = Rig(latency = 0).use { rig ->
        rig.engine.song.load(song)
        rig.engine.song.play()
        rig.engine.song.setTrackOn(2, false)
        rig.engine.song.setTranspose(-3)
        val f = rig.next(step)
        assertEquals(0b100, f.mutedTracks)
        assertEquals(-3, f.transpose)
    }

    @Test
    fun `a nota que ja soava some do desenho quando a faixa dela e calada`() = Rig(latency = 0).use { rig ->
        rig.engine.song.load(song)
        rig.engine.song.play()
        repeat(12) { rig.next(step) }
        val f = rig.next(step)
        val melody = song.tracks.indexOfFirst { it.role == Role.MELODY }
        fun sounding() = (0 until f.voiceCount).map { f.voices[it].role }
        assertTrue(Role.MELODY in sounding(), "soam ${sounding()}")
        val others = sounding().count { it != Role.MELODY }
        rig.engine.song.setTrackOn(melody, false)
        rig.next(step)
        assertTrue(Role.MELODY !in sounding() && sounding().size == others, "soam ${sounding()}")
        rig.engine.song.setTrackOn(melody, true)
        rig.next(step)
        assertTrue(Role.MELODY in sounding(), "soam ${sounding()}")
    }

    @Test
    fun `a partitura acha a primeira nota a partir de um instante`() = Rig(latency = 0).use { rig ->
        rig.engine.song.load(song)
        val score = rig.next(step).score!!
        for (tick in listOf(0.0, 1.0, bar * 0.5, bar * 2.0, bar * 2.0 + 1, bar * 3.9, bar * 9.0)) {
            assertEquals(score.start.count { it < tick }, score.firstFrom(tick), "a partir de $tick")
        }
        assertEquals((0 until 8).map { 72 + it }, score.melody.map { score.pitch[it] })
        assertEquals(4 * bar, score.longest)
        assertTrue(score.hasKicks)
    }

    /** Um arquivo como o motor o recebe: baixo, acorde e melodia com harmônicos, mais um bumbo a cada meio segundo. */
    private fun recording(seconds: Int): FloatArray {
        val out = FloatArray(seconds * 48_000 * 2)
        val notes = listOf(43 to 0.22, 60 to 0.09, 64 to 0.09, 67 to 0.09)
        for (i in 0 until seconds * 48_000) {
            val t = i / 48_000.0
            var v = 0.0
            for ((pitch, gain) in notes) v += voice(pitch, t) * gain
            val melody = MELODY[(t * 2).toInt() % MELODY.size]
            v += voice(melody, t) * 0.16 * exp(-(t * 2 % 1) * 1.2)
            val kick = t % 0.5
            v += sin(2 * PI * (48 * kick + 9 * (1 - exp(-kick / 0.03)))) * exp(-kick / 0.09) * 0.5
            out[i * 2] = v.toFloat()
            out[i * 2 + 1] = v.toFloat()
        }
        // Um arquivo nunca passa de 1: acima disso, o limitador é que mudaria a batida.
        val gain = 0.9f / out.maxOf { abs(it) }
        for (i in out.indices) out[i] *= gain
        return out
    }

    private fun voice(pitch: Int, t: Double): Double {
        val a = 2 * PI * 440 * 2.0.pow((pitch - 69) / 12.0) * t
        return sin(a) + 0.4 * sin(2 * a) + 0.2 * sin(3 * a)
    }

    @Test
    fun `um arquivo sem partitura mostra as notas e a batida que se ouvem`() = Rig(latency = 0).use { rig ->
        val sound = recording(6)
        val feed = PcmFeed(48_000, 7f)
        feed.write(sound)
        rig.engine.attach(feed)
        feed.playing = true
        val seen = HashMap<Int, Int>()
        val melody = HashSet<Int>()
        val drums = HashSet<Int>()
        val frames = 4 * 48_000 / step
        repeat(48_000 / step) { rig.next(step) }
        // O bumbo de antes ainda se apaga na tela: só valem os que nascem daqui em diante.
        val old = rig.probe.frame.run { voices.take(voiceCount).filter { it.role == Role.DRUMS }.map { it.id } }
        val beats = rig.probe.frame.beatCount
        repeat(frames) {
            val f = rig.next(step)
            assertTrue(f.fromFile && f.score == null)
            for (i in 0 until f.voiceCount) {
                val v = f.voices[i]
                val midi = (69 + 12 * kotlin.math.log2(v.hz / 440)).roundToInt()
                if (v.role == Role.DRUMS) {
                    if (v.noise == 0f && v.id !in old) drums += v.id
                } else {
                    seen[midi] = (seen[midi] ?: 0) + 1
                    if (v.role == Role.MELODY) melody += midi
                }
            }
        }
        for (note in listOf(43, 60, 64, 67)) {
            assertTrue((seen[note] ?: 0) > frames * 0.8, "a nota $note soou em ${seen[note]} de $frames quadros")
        }
        assertTrue(melody.containsAll(MELODY.toSet()), "a melodia tem ${MELODY.toSet()}, e apareceram $melody")
        assertEquals(8, rig.probe.frame.beatCount - beats, "bumbos em 4 s")
        assertEquals(8, drums.size, "cada bumbo desenha uma voz nova")

        feed.playing = false
        repeat(120) { rig.next(step) }
        assertEquals(0, rig.probe.frame.voiceCount, "em pausa não sobra nota")
        feed.close()
    }

    @Test
    fun `entre a musica e o arquivo, em cena esta quem soou por ultimo`() = Rig(latency = 0).use { rig ->
        val feed = PcmFeed(48_000, 3f)
        feed.write(recording(2))
        fun later(): SoundFrame {
            repeat(40) { rig.next(step) }
            return rig.probe.frame
        }
        rig.engine.song.load(song)
        rig.engine.song.play()
        assertTrue(later().run { score != null && !fromFile })
        rig.engine.song.pause()
        rig.engine.attach(feed)
        assertTrue(later().run { score != null && phase == SongPhase.PAUSED && !fromFile }, "a música em pausa segue em cena")

        feed.playing = true
        assertTrue(later().run { score == null && fromFile && phase == SongPhase.STOPPED && tick == 0.0 }, "o arquivo soa")
        assertTrue(rig.probe.frame.voiceCount > 0, "e as notas dele aparecem")
        feed.playing = false
        assertTrue(later().fromFile, "o arquivo em pausa segue em cena")

        rig.engine.song.play()
        assertTrue(later().run { score != null && phase == SongPhase.PLAYING && !fromFile }, "a música volta a soar")
        rig.engine.song.pause()
        assertTrue(later().run { score != null && !fromFile }, "e segue em cena em pausa")
        feed.close()
    }

    @Test
    fun `fora das areas de musica, a que esta em pausa cede o palco a nota que a pessoa toca`() = Rig(latency = 0).use { rig ->
        val engine = rig.engine
        fun later(): SoundFrame {
            repeat(40) { rig.next(step) }
            return rig.probe.frame
        }
        rig.bank.assign(engine, LiveNotes.FIRST_CHANNEL, Role.MELODY, "organ")
        engine.song.load(song)
        engine.song.play()
        val over = engine.live.start(60f)
        assertTrue(later().run { score != null && voiceCount > 1 }, "tocar por cima não tira a música que soa")
        engine.live.release(over)
        later()
        engine.song.pause()
        assertTrue(later().run { score != null && phase == SongPhase.PAUSED }, "calada, a pausa segue em cena")

        val note = engine.live.start(64f)
        assertTrue(later().run { score == null && !fromFile && voiceCount == 1 }, "a nota toma o palco")
        engine.live.release(note)
        repeat(3) { later() }
        assertTrue(later().run { score == null && voiceCount == 0 }, "e a pausa não volta quando ela acaba")

        rig.probe.still = StillSound.SONG
        assertTrue(later().run { score != null && phase == SongPhase.PAUSED }, "volta na área de música")
        engine.live.start(67f)
        assertTrue(later().run { score != null }, "e ali a nota não a tira")
    }

    @Test
    fun `a musica ou o arquivo de outra tela sai de cena quando para`() = Rig(latency = 0).use { rig ->
        val feed = PcmFeed(48_000, 3f)
        feed.write(recording(2))
        fun later(): SoundFrame {
            repeat(40) { rig.next(step) }
            return rig.probe.frame
        }
        rig.probe.still = StillSound.NONE
        rig.engine.song.load(song)
        assertTrue(later().run { score == null && !fromFile }, "só abrir não a põe em cena")
        rig.engine.song.play()
        assertTrue(later().run { score != null && phase == SongPhase.PLAYING }, "enquanto soa, é ela que se vê")
        rig.engine.song.pause()
        assertTrue(later().run { score == null && phase == SongPhase.STOPPED }, "parada, ela sai")
        rig.probe.still = StillSound.SONG
        assertTrue(later().run { score != null && phase == SongPhase.PAUSED }, "e volta na tela dela")

        rig.engine.attach(feed)
        feed.playing = true
        assertTrue(later().fromFile, "o arquivo soa")
        feed.playing = false
        assertTrue(later().run { score != null && !fromFile }, "parado, ele não cobre a música que a tela mostra")
        rig.probe.still = StillSound.FILE
        assertTrue(later().run { score == null && fromFile }, "e volta na tela dele, com a música em pausa por trás")
        rig.probe.still = StillSound.NONE
        assertTrue(later().run { score == null && !fromFile }, "nas outras, nenhum dos dois")
        feed.close()
    }

    @Test
    fun `tocar por cima de um arquivo que soa nao tira o arquivo de cena em nenhum quadro`() = Rig(latency = 0).use { rig ->
        val feed = PcmFeed(48_000, 3f)
        feed.write(recording(2))
        rig.bank.assign(rig.engine, LiveNotes.FIRST_CHANNEL, Role.MELODY, "organ")
        rig.engine.attach(feed)
        feed.playing = true
        repeat(40) { rig.next(step) }
        rig.engine.live.start(64f)
        // Meio quadro de cada vez: assim dois seguidos veem o arquivo no mesmo lugar, como acontece em uma tela de 120 Hz.
        repeat(80) { assertTrue(rig.next(step / 2).fromFile, "quadro $it") }
        rig.engine.song.load(song)
        repeat(40) { assertTrue(rig.next(step / 2).fromFile, "uma música que só foi aberta também espera") }
        rig.engine.live.releaseAll()
        rig.probe.still = StillSound.SONG
        feed.playing = false
        repeat(40) { rig.next(step) }
        assertTrue(rig.probe.frame.run { score != null && !fromFile }, "e entra em cena quando o arquivo para")
        feed.close()
    }

    /** A música, o teclado e as ondas contam as notas cada um desde o começo. */
    @Test
    fun `tocada junto com a musica, uma nota nao tem o numero de nenhuma dela`() = Rig(latency = 0).use { rig ->
        rig.bank.assign(rig.engine, LiveNotes.FIRST_CHANNEL, Role.MELODY, "organ")
        rig.engine.song.load(song)
        rig.engine.song.play()
        repeat(12) { rig.next(step) }
        val fromSong = HashSet<Int>()
        val mine = HashSet<Int>()
        // Uma por meio segundo, bem mais aguda do que a música inteira. No motor, os números das duas se cruzam.
        repeat(14) {
            val note = rig.engine.live.start(100f)
            repeat(48_000 / step / 2) {
                val f = rig.next(step)
                for (i in 0 until f.voiceCount) f.voices[i].run { if (hz > 2_000) mine += id else fromSong += id }
            }
            rig.engine.live.release(note)
        }
        assertEquals(14, mine.size)
        assertTrue(fromSong.size >= 16, "$fromSong")
        assertEquals(emptySet(), mine intersect fromSong)
    }

    private companion object {
        val MELODY = listOf(76, 79, 84, 81)
    }
}
