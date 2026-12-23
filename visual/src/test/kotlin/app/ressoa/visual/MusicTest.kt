package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SoundBank
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Placa e Osciloscópio com todas as faixas soando juntas. */
class MusicTest {
    private val beat = Song.PPQ
    private val bar = 4 * beat

    private val riff = intArrayOf(0, 3, 7, 10, 12, 7, 3)

    private fun chords(root: Int, turn: Int, step: Int) = List(10) { Note(it * bar, bar - 20, root + it % turn * step, 80) }

    /** Techno de laboratório a 140: melodia em semicolcheias, arpejo, acordes, baixo e bateria sem parar; subida e drop no fim. */
    private val song = Song(
        id = "cheia",
        title = "Cheia",
        lengthTicks = 10 * bar,
        tempos = listOf(TempoMark(0, 140.0)),
        sections = listOf(SectionMark(0, SectionKind.A), SectionMark(4 * bar, SectionKind.BUILD), SectionMark(6 * bar, SectionKind.DROP)),
        tracks = listOf(
            Track(Role.MELODY, "supersaw", List(160) { Note(it * beat / 4, beat / 4 - 10, 69 + riff[it % 7], 100) }),
            Track(Role.ARPEGGIO, "pluck", List(160) { Note(it * beat / 4, 90, 57 + it * 5 % 12, 90) }),
            Track(Role.PAD, "organ", chords(57, 3, 2) + chords(64, 2, 1)),
            Track(Role.BASS, "saw", List(80) { Note(it * beat / 2 + beat / 4, beat / 4, 33 + it / 8 % 3 * 2, 110) }),
            Track(Role.DRUMS, Kit.TR909.id, List(40) { Note(it * beat, 60, 36, 120) } + List(80) { Note(it * beat / 2, 60, 42, 100) }),
        ),
    )

    private fun play(each: (SoundFrame, Double) -> Unit) = AudioEngine(SoundBank({ error("sem gravações") })).use { engine ->
        assertTrue(engine.song.load(song))
        engine.song.play()
        val probe = SoundProbe(engine)
        for (i in 0 until (song.lengthTicks / beat * 60.0 / 140 * 120).toInt()) {
            engine.render(STEP)
            // O instante é o do som já ouvido neste quadro, e não o de onde ele começou.
            each(probe.update(engine.frames, STEP / 48_000f), (i + 1) / 120.0)
        }
    }

    @Test
    fun `com a musica cheia cada figura da placa dura pelo menos meio segundo`() {
        val modes = PlateModes()
        val changes = ArrayList<Double>()
        val picked = HashSet<Double>()
        var before = 0.0
        val drop = 6 * 4 * 60.0 / 140
        play { frame, at ->
            modes.update(frame)
            if (modes.figureHz != before) changes += at
            before = modes.figureHz
            picked += before
            assertEquals(MusicLead.isMusic(frame), modes.lead.active)
        }
        val shortest = changes.zipWithNext { a, b -> b - a }.min()
        assertTrue(shortest >= 0.5, "uma figura durou só $shortest s: $changes")
        assertTrue(picked.size > 6, "a figura quase não muda: $picked")
        assertTrue(changes.any { it - drop in 0.0..0.12 }, "no drop, aos $drop s, a figura não mudou: $changes")
    }

    @Test
    fun `o traco da musica ocupa a altura livre e fica parado`() {
        val trace = WaveTrace()
        val music = MusicTrace(512)
        val before = FloatArray(513)
        var tall = 0
        var still = 0
        var count = 0
        play { frame, at ->
            trace.push(frame)
            music.update(frame, trace, frame.delta)
            if (at > 1) {
                var low = 0f
                var high = 0f
                var moved = 0f
                for (i in before.indices) {
                    low = min(low, music.heights[i])
                    high = max(high, music.heights[i])
                    moved += abs(music.heights[i] - before[i]) / before.size
                }
                count++
                // O desenho usa 80% da área livre; metade dela é 1,25 na régua de -1 a 1, que mede 2.
                if (high - low > 1.25f) tall++
                if (moved < 0.12f) still++
            }
            music.heights.copyInto(before)
        }
        println("traço alto em ${100 * tall / count}% dos quadros e parado em ${100 * still / count}%")
        assertTrue(tall > count * 0.75, "o traço só passou de metade da altura em $tall de $count quadros")
        assertTrue(still > count * 0.9, "o traço saltou em ${count - still} de $count quadros")
    }

    @Test
    fun `as ondas da frequencia continuam com o desenho de todas elas`() = AudioEngine().use { engine ->
        engine.setTone(ToneSettings(listOf(ToneVoice(hz = 220.0), ToneVoice(hz = 330.0))))
        engine.playTone(true)
        val probe = SoundProbe(engine)
        val modes = PlateModes()
        val alone = PlateModes()
        repeat(240) {
            engine.render(STEP)
            val frame = probe.update(engine.frames, STEP / 48_000f)
            modes.update(frame)
            frame.voiceCount = 1
            alone.update(frame)
        }
        assertTrue(!modes.lead.active && modes.figureHz == 0.0)
        assertTrue(!modes.selected.contentEquals(alone.selected), "a segunda onda sumiu da figura")
    }

    private companion object {
        const val STEP = 400
    }
}
