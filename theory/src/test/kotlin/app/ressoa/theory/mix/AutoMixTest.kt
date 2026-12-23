package app.ressoa.theory.mix

import app.ressoa.theory.AutomationLane
import app.ressoa.theory.AutomationPoint
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Timbres
import app.ressoa.theory.ToolSongs
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.compose.ComposeRequest
import app.ressoa.theory.compose.Composer
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Styles
import app.ressoa.theory.skins.Skin
import app.ressoa.theory.vary.RhythmChange
import app.ressoa.theory.vary.Variation
import app.ressoa.theory.vary.vary
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AutoMixTest {
    private fun Song.voices() = tracks.map { Voice(it.role, it.timbre, LoudnessModel.moments(this, it)) }

    private fun note(pitch: Int, beats: Int, start: Int = 0, velocity: Int = 100) =
        Note(start * Song.PPQ, beats * Song.PPQ, pitch, velocity)

    private fun song(vararg tracks: Track) = Song("t", "t", tracks.toList(), lengthTicks = 8 * Song.PPQ)

    @Test
    fun `todo som do app tem medida`() {
        val measured = LEVELS.trim().lines().map { it.substringBefore(' ') }.toSet()
        assertEquals(emptySet(), (Timbres.all.map { it.id } + Kit.entries.map { it.id }).toSet() - measured)
    }

    @Test
    fun `quatro notas juntas somam 6 LU, e metade da força tira 11`() {
        fun lufs(notes: List<Note>) =
            song(Track(Role.PAD, "organ", notes)).let { LoudnessModel.integrated(LoudnessModel.moments(it, it.tracks[0])) }
        val one = lufs(listOf(note(60, 8)))
        assertEquals(6.0, lufs(List(4) { note(60, 8) }) - one, 0.1)
        assertEquals(-10.8, lufs(listOf(note(60, 8, velocity = 50))) - one, 0.2)
    }

    @Test
    fun `a curva de volume vale no lugar do ganho`() {
        val lane = AutomationLane(AutomationTarget.GAIN_DB, listOf(AutomationPoint(0, -20f), AutomationPoint(8 * Song.PPQ, 0f)))
        val song = song(Track(Role.PAD, "organ", listOf(note(60, 8)), sound = TrackSound(gainDb = 6f), automation = listOf(lane)))
        val moments = LoudnessModel.moments(song, song.tracks[0])
        assertEquals(10.0, moments[30] - moments[10], 0.5)
    }

    @Test
    fun `em todo estilo a melodia aparece e a música sai no volume certo`() {
        for (style in Styles.all) for (seed in 1L..2L) {
            val song = Composer.compose(ComposeRequest(style, Mood.HAPPY, 60, seed))
            val voices = song.voices()
            val lead = AutoMix.lead(voices)
            assertTrue(lead.median > if (style.club == null) 2.5 else -0.5, "${style.id} $seed: a melodia fica ${lead.median} LU à frente")
            voices.forEachIndexed { i, v ->
                assertTrue(v.role == Role.MELODY || song.tracks[i].sound.gainDb < 8f, "${style.id} $seed ${v.role}")
            }
        }
    }

    @Test
    fun `recompor não mexe no volume das camadas travadas`() {
        val request = ComposeRequest(Styles.all.first { it.club == null }, Mood.CALM, 60, 4)
        val first = Composer.compose(request)
        val locked = setOf(Role.MELODY, Role.BASS)
        val second = Composer.recompose(first, request, locked, seed = 9)
        for (role in locked) assertEquals(first.track(role), second.track(role))
    }

    @Test
    fun `mudar o ritmo não encobre o tema`() {
        for (song in ToolSongs.all) for (rhythm in RhythmChange.entries) {
            val varied = AutoMix.mix(song).vary(Variation(rhythm = rhythm, seed = 3))
            val lead = AutoMix.lead(varied.voices())
            assertTrue(lead.median > 1.5, "${song.title} $rhythm: ${lead.median}")
        }
    }

    /** Os pares de volume sem e com o compressor foram medidos no motor (`tools/estudio.sh`). */
    @Test
    fun `o compressor da mesa é previsto com folga de meio decibel`() {
        val measured = listOf(
            Triple(-19.8, 0.3f, -17.3), Triple(-18.2, 0.3f, -15.9), Triple(-23.5, 0.45f, -19.8), Triple(-15.4, 0.5f, -14.1),
            Triple(-18.4, 0.15f, -17.1),
            Triple(-18.3, 0.5f, -15.5), Triple(-25.7, 0.3f, -23.0),
        )
        for ((before, glue, after) in measured) assertEquals(after, LoudnessModel.glued(before, glue), 0.5, "$before com $glue")
    }

    @Test
    fun `trocar o instrumento mantém o volume da faixa`() {
        val song = song(Track(Role.HARMONY, "piano", (0..7).flatMap { b -> listOf(48, 52, 55).map { note(it, 1, b) } }))
        val before = song.voices().single().lufs
        for (timbre in listOf("xylophone", "pad-warm", "supersaw", "violin")) {
            val after = song.copy(tracks = listOf(song.recast(song.tracks[0], timbre))).voices().single().lufs
            assertEquals(before, after, 0.6, timbre)
        }
    }

    @Test
    fun `misturar de novo não muda nada`() {
        for (song in ToolSongs.all) {
            val once = AutoMix.mix(song)
            val twice = AutoMix.mix(once)
            once.tracks.zip(twice.tracks).forEach { (a, b) ->
                assertTrue(abs(a.sound.gainDb - b.sound.gainDb) < 1.1f, "${song.title} ${a.role}")
            }
        }
    }

    @Test
    fun `toda roupagem deixa o tema audível`() {
        for (song in ToolSongs.all) for (skin in Skin.entries - Skin.INSTRUMENTS) {
            val lead = AutoMix.lead(skin.dress(song).voices())
            assertTrue(lead.median > -1.5, "${song.title} $skin: ${lead.median}")
        }
    }
}
