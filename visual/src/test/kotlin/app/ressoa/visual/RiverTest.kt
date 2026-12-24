package app.ressoa.visual

import app.ressoa.engine.SongCompiler
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RiverTest {
    private val frame = SoundFrame().apply { fromFile = true }
    private val heard = RiverEffect.Heard()

    private fun voices(vararg idAndMidi: Pair<Int, Int>) {
        frame.voiceCount = idAndMidi.size
        idAndMidi.forEachIndexed { i, (number, midi) ->
            frame.voices[i].apply {
                id = number
                hz = 440.0 * 2.0.pow((midi - 69) / 12.0)
                level = 0.8f
                role = Role.BASS
            }
        }
    }

    private fun born() = heard.notes.count { it.id != 0 }

    @Test
    fun `um grave que escorrega em um arquivo e uma nota so`() {
        // A nota de trás ainda soa um pouco enquanto a seguinte já nasceu, como no espectro.
        for (step in 0 until 10) {
            if (step == 0) voices(1 to 48) else voices(step + 1 to 48 - step, step to 49 - step)
            heard.listen(frame, 1.0 + step * 0.016)
        }
        assertEquals(1, born())
        assertEquals(39f, heard.notes.first { it.id != 0 }.midi, 0.01f)
    }

    @Test
    fun `notas vizinhas tocadas uma depois da outra continuam separadas`() {
        for (step in 0 until 4) {
            voices(step + 1 to 48 + step)
            heard.listen(frame, 1.0 + step * 0.12)
        }
        assertEquals(4, born())
    }

    @Test
    fun `uma onda que segue firme e uma nota so`() {
        frame.fromFile = false
        frame.voices[0].tone = true
        for (step in 0 until 60) {
            voices(1 to 48)
            heard.listen(frame, 1.0 + step * 0.016)
        }
        assertEquals(1, born())
    }

    @Test
    fun `uma onda que desliza para outra altura chega na altura e na cor certas`() {
        frame.fromFile = false
        voices(1 to 48)
        for (step in 0 until 60) {
            // Uma oitava acima a partir do quadro 30, chegando devagar.
            val midi = if (step < 30) 48.0 else 60.0 - 12.0 * 0.6.pow(step - 29)
            frame.voices[0].hz = 440.0 * 2.0.pow((midi - 69) / 12.0)
            heard.listen(frame, 1.0 + step * 0.016)
        }
        assertEquals(2, born())
        assertEquals(60f, heard.notes.first { it.sounding }.midi, 0.1f)
    }

    @Test
    fun `um baixo que repete a mesma nota e um fio de agua so`() {
        val beat = Song.PPQ
        // Três toques colados, um respiro de verdade e outra altura.
        val notes = listOf(0 to 40, 1 to 40, 2 to 40, 5 to 40, 6 to 43).map { (at, pitch) -> Note(at * beat, beat * 9 / 10, pitch, 100) }
        val song = Song(
            id = "teste-baixo", title = "Baixo", lengthTicks = 8 * beat, tempos = listOf(TempoMark(0, 120.0)), sections = emptyList(),
            chords = emptyList(), tracks = listOf(Track(Role.BASS, "bass-round", notes)),
        )
        val timeline = RiverEffect.Timeline(SongCompiler.compile(song).score)
        assertEquals(listOf(2, 3, 1, 0, 0), timeline.joined.toList())
        assertEquals(0.5, timeline.next[0], 0.01)
    }

    @Test
    fun `nenhuma nota sai do rio enquanto soa, em musica nenhuma`() {
        val lists = setOf("catalogo.json", "eletronica.json", "volumes.json")
        val files = File("../songs/src/main/assets/songs").listFiles { file -> file.name !in lists }!!
        val lost = files.mapNotNull { file ->
            val timeline = RiverEffect.Timeline(SongCompiler.compile(Song.decode(file.readText())).score)
            val farthest = farthestSounding(timeline)
            if (farthest > 1.02f) "${file.nameWithoutExtension} %.2f".format(farthest) else null
        }
        assertTrue(files.size > 150, "só ${files.size} músicas")
        assertTrue(lost.isEmpty(), "${lost.size} de ${files.size} músicas com nota fora das margens: $lost")
    }

    /** O fio 0,3 s depois de um tranco de 0,1 s, tudo a [fps] quadros por segundo. */
    private fun plucked(fps: Int): FloatArray {
        val rope = Rope()
        for (k in 60..68) rope.push[k] = 80f
        repeat(fps / 10) { rope.swing(1f / fps) }
        rope.push.fill(0f)
        repeat(fps * 3 / 10) { rope.swing(1f / fps) }
        return rope.shape
    }

    @Test
    fun `o fio balanca igual com quadros rapidos e atrasados`() {
        val smooth = plucked(120)
        assertTrue(smooth.max() > 0.005f, "o tranco nem mexeu o fio")
        for (fps in listOf(60, 30, 20)) {
            val apart = plucked(fps).zip(smooth) { a, b -> abs(a - b) }.max()
            assertTrue(apart < 0.002f, "a $fps quadros por segundo o fio se afasta $apart")
        }
    }

    /** A maior distância do meio do rio a que uma nota chega soando, com a música tocada do começo ao fim: 1 é a margem. */
    private fun farthestSounding(t: RiverEffect.Timeline): Float {
        val banks = RiverEffect.Banks(t)
        val score = t.score
        val step = 0.05
        var farthest = 0f
        var time = 0.0
        val length = t.end.max()
        while (time < length) {
            banks.follow(time, 0, step.toFloat())
            var i = score.firstFrom(t.tick(time) - score.longest)
            while (i < score.size && t.start[i] <= time) {
                val sounds = t.end[i] >= time && score.role(i) != Role.DRUMS
                if (sounds) farthest = max(farthest, abs(banks.place(score.pitch[i], score.role(i))))
                i++
            }
            time += step
        }
        return farthest
    }
}
