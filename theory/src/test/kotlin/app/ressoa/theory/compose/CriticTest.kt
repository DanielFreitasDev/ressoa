package app.ressoa.theory.compose

import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Estraga uma música boa de propósito, uma regra por vez: a regra precisa perceber. */
class CriticTest {
    private val good = Composer.compose(ComposeRequest(Styles.CIRANDA, Mood.HAPPY, 90, 21))

    private fun Song.edit(role: Role, change: (List<Note>) -> List<Note>): Song =
        copy(tracks = tracks.map { if (it.role == role) it.copy(notes = change(it.notes)) else it })

    private fun assertCaught(rule: Rule, broken: Song, seconds: Int? = null) {
        assertFalse(Critic.review(broken, seconds).first { it.rule == rule }.passed, "$rule não percebeu o estrago")
    }

    private val a = good.sections.first { it.label == "A" }

    @Test
    fun `a música de partida passa em tudo`() {
        assertEquals(emptyList(), Critic.failures(good, 90))
        assertEquals(Rule.entries.filterNot { it.club }, Critic.review(good, 90).map { it.rule })
    }

    @Test
    fun `percebe melodia sorteada, sem motivo`() {
        val rng = Rng(4)
        var at = 0
        val random = buildList {
            while (at < good.lengthTicks) {
                val length = 120 * (1 + rng.nextInt(7))
                add(Note(at, minOf(length, good.lengthTicks - at), 60 + rng.nextInt(20), 60 + rng.nextInt(40)))
                at += length
            }
        }
        val broken = good.edit(Role.MELODY) { random }
        listOf(Rule.MOTIF, Rule.PHRASES, Rule.STRONG_BEATS, Rule.CLIMAX).forEach { assertCaught(it, broken) }
    }

    @Test
    fun `percebe frase sem cadência e final fora da tônica`() {
        val away = Roman.chord("IV", good.key.tonic)
        assertCaught(
            Rule.PHRASES, good.copy(chords = good.chords.map { if (it.tick < good.lengthTicks / 2) it.copy(chord = away) else it }),
        )
        assertCaught(Rule.ENDING, good.edit(Role.MELODY) { it.dropLast(1) + it.last().copy(pitch = it.last().pitch + 2) })
        assertCaught(Rule.ENDING, good.edit(Role.MELODY) { it.dropLast(1) + it.last().copy(length = 240) })
    }

    @Test
    fun `percebe B igual a A`() {
        val again = good.sections.first { it.label == "A'" }
        assertCaught(Rule.CONTRAST, good.copy(sections = good.sections.map {
            when (it) { again -> it.copy(label = "B"); else -> if (it.label.startsWith("B")) it.copy(label = "C") else it }
        }))
    }

    @Test
    fun `percebe nota errada no tempo forte e salto sem compensação`() {
        val strong = good.track(Role.MELODY)!!.notes.first { it.start >= a.tick && it.start % 1920 == 0 }
        assertCaught(
            Rule.STRONG_BEATS, good.edit(Role.MELODY) { notes -> notes.map { if (it == strong) it.copy(pitch = it.pitch + 6) else it } },
        )
        assertCaught(Rule.LEAPS, good.edit(Role.MELODY) { notes ->
            val i = notes.indexOf(strong)
            notes.mapIndexed { k, n -> when (k) { i + 1 -> n.copy(pitch = strong.pitch + 9); i + 2 -> n.copy(
                pitch = strong.pitch + 12,
            ); else -> n } }
        })
    }

    @Test
    fun `percebe ápice repetido ou cedo demais`() {
        val top = good.track(Role.MELODY)!!.notes.maxOf { it.pitch }
        val first = good.track(Role.MELODY)!!.notes.first { it.start >= a.tick }
        assertCaught(Rule.CLIMAX, good.edit(Role.MELODY) { notes -> notes.map { if (it == first) it.copy(pitch = top + 1) else it } })
    }

    @Test
    fun `percebe baixo desencontrado do bumbo e grave embolado`() {
        assertCaught(Rule.BASS_AND_KICK, good.edit(Role.BASS) { notes -> notes.map { it.copy(start = it.start + 120, length = 60) } })
        assertCaught(Rule.LOW_CLARITY, good.edit(Role.HARMONY) { notes -> notes.map { it.copy(pitch = it.pitch - 24) } })
    }

    @Test
    fun `percebe arranjo parado, acorde aos pulos e nota fora da faixa`() {
        assertCaught(Rule.LAYERS, good.copy(tracks = good.tracks.filter { it.role == Role.MELODY || it.role == Role.HARMONY }))
        val jumpy = good.chords.filterIndexed { i, _ -> i % 2 == 0 }.map { it.tick }
        val ends = good.chords.map { it.tick } + good.lengthTicks
        assertCaught(Rule.VOICE_LEADING, good.edit(Role.HARMONY) { notes ->
            notes.map { n -> if (ends.last { it <= n.start } in jumpy) n.copy(pitch = n.pitch + 12) else n }
        })
        assertCaught(Rule.RANGE, good.edit(Role.MELODY) { notes -> notes.map { it.copy(pitch = it.pitch + 24) } })
    }

    @Test
    fun `percebe a voz ligada que não serve ao acorde seguinte`() {
        val chordal = good.track(Role.HARMONY)!!.notes
        // Um acorde dura mais um compasso e entra no seguinte, que tem outras notas.
        val (before, after) = good.chords.zipWithNext().first { (x, y) -> chordal.any { it.start == x.tick && it.pitch !in y.chord } }
        val stray = chordal.first { it.start == before.tick && it.pitch !in after.chord }
        assertCaught(Rule.HELD_CHORDS, good.edit(Role.HARMONY) { notes ->
            notes.map { if (it == stray) it.copy(length = after.tick - it.start + Song.PPQ) else it }
        })
    }

    @Test
    fun `percebe força parada, compasso quebrado e duração errada`() {
        assertCaught(Rule.DYNAMICS, good.edit(Role.MELODY) { notes -> notes.map { it.copy(velocity = 80) } })
        assertCaught(Rule.STRUCTURE, good.copy(lengthTicks = good.lengthTicks + 1))
        assertCaught(Rule.LENGTH, good, seconds = 200)
        assertTrue(Critic.review(good).none { it.rule == Rule.LENGTH })
    }
}
