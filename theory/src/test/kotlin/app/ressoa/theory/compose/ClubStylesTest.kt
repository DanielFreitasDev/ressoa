package app.ressoa.theory.compose

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Os 30 estilos de pista no compositor. */
class ClubStylesTest {
    /** O que o editor de músicas consegue abrir. */
    private val editorTracks = 8

    @Test
    fun `360 músicas de pista passam em todas as regras`() {
        val moods = listOf(Mood.HAPPY, Mood.SAD, Mood.RESTLESS, Mood.DREAMY)
        var seed = 40L
        val problems = mutableListOf<String>()
        for (style in ClubStyles.all) for (seconds in listOf(30, 105, 240)) for (mood in moods) {
            val song = Composer.compose(ComposeRequest(style, mood, seconds, seed++))
            Critic.failures(song, seconds).forEach { problems += "${song.id}: ${it.rule} (${it.detail})" }
            assertTrue(song.tracks.size <= editorTracks, "${song.id}: ${song.tracks.size} faixas")
            assertEquals(song.tracks.size, song.tracks.map { it.role }.distinct().size, "${song.id}: o editor quer um papel por faixa")
        }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun `o andamento é inteiro e quase não sai do costume do gênero`() {
        val wanted = listOf(
            122, 120, 125, 130, 138, 124, 126, 138, 145, 126, 128, 128, 124, 140, 150, 175, 174, 165, 132, 132, 140, 145, 150, 128, 120,
            100,
            130, 122, 112, 85,
        )
        ClubStyles.all.zip(wanted).forEach { (style, bpm) ->
            assertEquals(bpm.toDouble(), (style.bpm.start + style.bpm.endInclusive) / 2, style.id)
            val song = Composer.compose(ComposeRequest(style, Mood.FUNNY, 90, 5))
            assertEquals(0.0, song.tempos.single().bpm % 1, style.id)
        }
    }

    @Test
    fun `há um silêncio antes de cada drop`() {
        ClubStyles.all.forEach { style ->
            val song = Composer.compose(ComposeRequest(style, Mood.HEROIC, 120, 9))
            val drops = song.sections.zipWithNext()
                .filter { (a, b) -> a.kind == SectionKind.BUILD && b.kind == SectionKind.DROP }
                .map { it.second.tick }
            assertTrue(drops.size >= 2, "${style.id}: ${drops.size} drops")
            drops.forEach { drop ->
                val loud = song.tracks.filter { it.role != Role.MELODY && it.role != Role.EFFECTS }
                    .filter { t -> t.notes.any { it.start < drop && it.end > drop - Song.PPQ } }
                assertTrue(loud.isEmpty(), "${style.id}: ${loud.map { it.role }} soando antes do drop")
            }
        }
    }

    @Test
    fun `o 808 só escorrega com o som ainda cheio`() {
        val basses = (1L..6L).map { Composer.compose(ComposeRequest(ClubStyles.TRAP, Mood.SAD, 180, it)).track(Role.BASS)!!.notes }
        basses.forEachIndexed { seed, bass ->
            var struck = 0
            bass.forEachIndexed { i, n ->
                val slides = i > 0 && bass[i - 1].end >= n.start
                if (!slides) struck = n.start
                // Um tempo e meio depois do golpe o 808 já perdeu força: outra nota ligada sumiria.
                assertTrue(n.start - struck <= Song.PPQ * 3 / 2, "semente $seed: nota ligada longe do golpe no tique ${n.start}")
            }
        }
        assertTrue(basses.any { bass -> bass.zipWithNext().any { (a, b) -> a.end == b.start } }, "nenhum deslize em seis músicas")
    }

    @Test
    fun `o bumbo de cauda longa segue o baixo do acorde`() {
        val tuned = ClubStyles.all.filter { style -> style.layers.any { l -> l.timbres.any { Kit.byId(it)?.kickNote != null } } }
        assertTrue(tuned.containsAll(listOf(ClubStyles.HARDSTYLE, ClubStyles.HARDCORE)), "${tuned.map { it.id }}")
        tuned.forEach { style ->
            val song = Composer.compose(ComposeRequest(style, Mood.HEROIC, 120, 4))
            val drums = song.track(Role.DRUMS)!!
            val note = Kit.byId(drums.timbre)!!.kickNote!!
            val lane = drums.automation.first { it.target == AutomationTarget.PITCH_SEMITONES }.points
            drums.notes.filter { it.pitch in DrumWriter.KICKS }.forEach { kick ->
                val chord = song.chords.last { it.tick <= kick.start }.chord
                val heard = note + lane.last { it.tick <= kick.start }.value.toInt()
                assertEquals(chord.bass.mod(12), heard.mod(12), "${style.id}: bumbo fora do acorde no tique ${kick.start}")
                assertTrue(heard in 28..39, "${style.id}: bumbo na nota $heard")
            }
        }
    }

    @Test
    fun `na subida o bumbo sai e o rufo acelera`() {
        ClubStyles.all.forEach { style ->
            val song = Composer.compose(ComposeRequest(style, Mood.HAPPY, 150, 3))
            val drums = song.track(Role.DRUMS)!!.notes
            val i = song.sections.indexOfFirst { it.kind == SectionKind.BUILD }
            val (from, to) = song.sections[i].tick to song.sections[i + 1].tick
            val middle = (from + to) / 2
            assertTrue(drums.none { it.start in middle until to && it.pitch in DrumWriter.KICKS }, "${style.id}: bumbo até o fim da subida")
            val calm = drums.count { it.start in from until middle && it.pitch !in DrumWriter.KICKS }
            val fast = drums.count { it.start in middle until to }
            assertTrue(fast > calm, "${style.id}: o rufo não acelera ($calm, $fast)")
        }
    }
}
