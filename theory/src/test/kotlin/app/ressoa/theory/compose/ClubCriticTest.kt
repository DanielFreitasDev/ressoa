package app.ressoa.theory.compose

import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Estraga uma faixa de pista boa, uma regra por vez. */
class ClubCriticTest {
    private val good = Composer.compose(ComposeRequest(ClubStyles.TRANCE, Mood.HEROIC, 180, 12))

    private fun Song.track(role: Role, change: (Track) -> Track): Song =
        copy(tracks = tracks.map { if (it.role == role) change(it) else it })

    private fun assertCaught(rule: Rule, broken: Song) =
        assertFalse(Critic.review(broken).first { it.rule == rule }.passed, "$rule não percebeu o estrago")

    private fun span(kind: SectionKind, pick: (List<Int>) -> Int): IntRange {
        val i = pick(good.sections.indices.filter { good.sections[it].kind == kind })
        return good.sections[i].tick until (good.sections.getOrNull(i + 1)?.tick ?: good.lengthTicks)
    }

    private val firstDrop = span(SectionKind.DROP) { it.first() }
    /** Do fim da última subida até o final: o drop pode ter mais de um trecho. */
    private val lastDrop = span(SectionKind.BUILD) { it.last() }.last + 1 until span(SectionKind.OUTRO) { it.last() }.first
    private val pause = span(SectionKind.BREAK) { it.first() }

    @Test
    fun `a faixa de partida passa em tudo, com as regras de pista`() {
        assertEquals(emptyList(), Critic.failures(good, 180))
        assertEquals(Rule.entries.toList(), Critic.review(good, 180).map { it.rule })
    }

    @Test
    fun `percebe grave fora da faixa e sub aberto`() {
        val low = if (good.track(Role.SUB) != null) Role.SUB else Role.BASS
        assertCaught(Rule.CLUB_BASS, good.track(low) { t -> t.copy(notes = t.notes.map { it.copy(pitch = it.pitch + 12) }) })
        assertCaught(Rule.CLUB_BASS, good.track(low) { t -> t.copy(notes = t.notes.map { it.copy(pitch = it.pitch - 12) }) })
        assertCaught(Rule.SUB_MONO, good.track(low) { it.copy(sound = it.sound.copy(mono = false)) })
        assertCaught(Rule.SUB_MONO, good.track(low) { it.copy(sound = it.sound.copy(pan = 0.4f)) })
    }

    @Test
    fun `percebe baixo que não abre espaço para o bumbo reto`() {
        assertCaught(Rule.SIDECHAIN, good.track(Role.BASS) { it.copy(sound = it.sound.copy(sidechain = 0f)) })
    }

    @Test
    fun `percebe forma incompleta`() {
        fun renamed(from: SectionKind, to: SectionKind) =
            good.copy(sections = good.sections.map { if (it.kind == from) it.copy(kind = to) else it })
        assertCaught(Rule.CLUB_FORM, renamed(SectionKind.BUILD, SectionKind.A))
        assertCaught(Rule.CLUB_FORM, renamed(SectionKind.BREAK, SectionKind.A))
        assertCaught(Rule.CLUB_FORM, renamed(SectionKind.DROP, SectionKind.B))
        assertCaught(Rule.CLUB_FORM, renamed(SectionKind.INTRO, SectionKind.A))
        assertCaught(Rule.CLUB_FORM, renamed(SectionKind.OUTRO, SectionKind.A))
    }

    @Test
    fun `percebe drop vazio e segundo drop igual ao primeiro`() {
        fun without(span: IntRange, vararg roles: Role) =
            good.copy(tracks = good.tracks.map { t -> if (t.role in roles) t.copy(notes = t.notes.filter { it.start !in span }) else t })
        assertCaught(Rule.DROP_OVER_BREAK, without(firstDrop, Role.DRUMS, Role.BASS, Role.SUB, Role.HARMONY, Role.ARPEGGIO))
        // A pausa com a banda inteira também engana: aí é ela que está cheia demais.
        val loud = good.tracks.map { t ->
            if (t.role == Role.EFFECTS) t
            else t.copy(notes = t.notes.filter { it.start !in pause } + pause.step(240).map { Note(it, 480, t.notes[0].pitch, 120) })
        }
        assertCaught(Rule.DROP_OVER_BREAK, good.copy(tracks = loud))
        val news = good.tracks.map { it.role }.filter { r -> good.track(r)!!.notes.none { it.start in firstDrop } }
        assertCaught(Rule.SECOND_DROP, without(lastDrop, *(news + Role.ARPEGGIO).toTypedArray()))
    }

    @Test
    fun `percebe pausa com bateria e fim que raspa`() {
        val kick = Note(pause.first, 120, 36, 100)
        assertCaught(Rule.BARE_BREAK, good.track(Role.DRUMS) { t -> t.copy(notes = (t.notes + kick).sortedBy { it.start }) })
        val end = good.track(Role.MELODY)!!.notes.last()
        val under = end.copy(pitch = end.pitch - 13)
        assertCaught(Rule.CLEAN_ENDING, good.track(Role.BASS) { it.copy(notes = it.notes + under) })
    }

    @Test
    fun `percebe trecho parado`() {
        val beats = (0 until good.lengthTicks step Song.PPQ).toList()
        val frozen = good.tracks.map { t -> t.copy(notes = beats.map { Note(it, 240, t.notes[0].pitch, 90) }, automation = emptyList()) }
        assertCaught(Rule.MOTION, good.copy(tracks = frozen))
        // Mesmas notas com a mesa parada, e a mesa andando com as mesmas camadas do começo ao fim: cada metade da regra vale sozinha.
        assertCaught(Rule.MOTION, good.copy(tracks = good.tracks.map { it.copy(automation = emptyList()) }))
        assertCaught(Rule.MOTION, good.copy(tracks = frozen.zip(good.tracks) { still, t -> still.copy(automation = t.automation) }))
    }

    @Test
    fun `percebe segundo drop sem novidade na segunda volta`() {
        val turn = 8 * good.meters.first().barTicks
        val late = good.track(Role.COUNTER)!!.notes.filter { it.start in lastDrop }
        assertTrue(late.first().start >= lastDrop.first + turn, "a dobra do tema devia esperar a segunda volta")
        val early = late.map { it.copy(start = it.start - turn) }.filter { it.start in lastDrop && it.end <= late.first().start }
        assertCaught(Rule.MOTION, good.track(Role.COUNTER) { t -> t.copy(notes = (early + t.notes).sortedBy { it.start }) })
    }
}
