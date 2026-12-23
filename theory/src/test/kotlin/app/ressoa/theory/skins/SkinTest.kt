package app.ressoa.theory.skins

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.Timbres
import app.ressoa.theory.ToolSongs
import app.ressoa.theory.suggest.bars
import app.ressoa.theory.suggest.topLine
import kotlin.math.abs
import kotlin.math.log2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SkinTest {
    /** As músicas de teste e uma versão longa de cada, para as roupagens que têm forma própria. */
    private val songs = ToolSongs.all + ToolSongs.all.map { longer(it) }

    private fun longer(song: Song): Song {
        if (song.meters.size > 1) return song
        val times = 6
        fun <T> repeat(list: List<T>, shift: (T, Int) -> T) = (0 until times).flatMap { i -> list.map { shift(it, i * song.lengthTicks) } }
        return song.copy(
            title = song.title + " longa", lengthTicks = song.lengthTicks * times,
            tracks = song.tracks.map { t -> t.copy(notes = repeat(t.notes) { n, d -> n.copy(start = n.start + d) }) },
            chords = repeat(song.chords) { c, d -> c.copy(tick = c.tick + d) },
        )
    }

    private fun each(check: (Song, Skin, Song) -> Unit) {
        for (song in songs) for (skin in Skin.entries) check(song, skin, skin.dress(song))
    }

    private fun List<Note>.steps() = zipWithNext { a, b -> b.pitch - a.pitch }

    private fun Song.pitched() = tracks.filter { it.role != Role.DRUMS }

    @Test
    fun `instrumentos é o arranjo original`() = songs.forEach { assertEquals(it, Skin.INSTRUMENTS.dress(it)) }

    @Test
    fun `toda nota cabe na música e na faixa boa do timbre`() = each { song, skin, out ->
        assertEquals(song.lengthTicks, out.lengthTicks)
        assertEquals(song.meters, out.meters)
        out.tracks.forEach { t ->
            assertTrue(t.notes.isNotEmpty(), "$skin ${t.role} vazia")
            val range = if (t.role == Role.DRUMS) 0..127 else Timbres[t.timbre]!!.let { it.low..it.high }
            t.notes.forEach { n ->
                assertTrue(n.start >= 0 && n.length > 0 && n.velocity in 1..127, "${song.title} $skin ${t.role} $n")
                assertTrue(n.end <= out.lengthTicks || t.role == Role.DRUMS, "${song.title} $skin ${t.role} passa do fim: $n")
                if (skin != Skin.INSTRUMENTS) assertTrue(n.pitch in range, "${song.title} $skin ${t.timbre} $n fora de $range")
            }
        }
    }

    @Test
    fun `o tema continua o mesmo, no mesmo tempo, só mudando de oitava`() = each { song, skin, out ->
        val before = topLine(song.track(Role.MELODY)!!.notes)
        val after = topLine(out.track(Role.MELODY)!!.notes)
        assertEquals(before.map { it.start to it.pitch.mod(12) }, after.map { it.start to it.pitch.mod(12) }, "${song.title} $skin")
        assertEquals(before.steps(), after.steps(), "${song.title} $skin")
    }

    @Test
    fun `volumes e automações ficam em limites que o motor aceita`() = each { song, skin, out ->
        out.tracks.forEach { t ->
            assertTrue(t.sound.gainDb in -30f..8f && t.sound.pan in -1f..1f)
            assertTrue(listOf(t.sound.reverb, t.sound.delay, t.sound.chorus, t.sound.sidechain, t.sound.drive).all { it in 0f..1f })
            t.automation.forEach { a ->
                assertTrue(a.points.zipWithNext().all { (x, y) -> x.tick < y.tick }, "${song.title} $skin ${t.role} ${a.target}")
                assertTrue(a.points.all { it.tick in 0..out.lengthTicks })
                if (a.target == AutomationTarget.LOW_PASS_HZ) assertTrue(a.points.all { it.value in 100f..16000f })
            }
        }
        if (skin != Skin.INSTRUMENTS) assertTrue(out.tracks.any { it.automation.isNotEmpty() }, "${song.title} $skin sem movimento")
    }

    @Test
    fun `ondas puras usa só ondas, e melodia e acordes não dividem a mesma`() = songs.forEach { song ->
        val out = Skin.PURE_WAVES.dress(song)
        val allowed = setOf("sine", "triangle", "square", "saw", "pulse", "sub", Kit.WAVES.id)
        assertTrue(out.tracks.all { it.timbre in allowed })
        out.track(Role.HARMONY)?.let { assertTrue(it.timbre != out.track(Role.MELODY)!!.timbre) }
        assertEquals(song.tracks.size, out.tracks.size)
    }

    @Test
    fun `8-bit nunca passa de quatro vozes ao mesmo tempo, contando a bateria`() = songs.forEach { song ->
        val out = Skin.CHIPTUNE.dress(song)
        assertTrue(out.tracks.all { it.timbre.startsWith("chip-") || it.timbre == Kit.CHIP.id })
        val changes = out.tracks.flatMap { it.notes }.flatMap { listOf(it.start to 1, it.end to -1) }
            .sortedWith(compareBy({ it.first }, { it.second }))
        var now = 0
        changes.forEach { (tick, d) ->
            now += d
            assertTrue(now <= 4, "${song.title}: $now vozes no tique $tick")
        }
    }

    @Test
    fun `8-bit troca acorde por arpejo rápido com as mesmas notas`() {
        val song = ToolSongs.march()
        val arpeggio = Skin.CHIPTUNE.dress(song).track(Role.ARPEGGIO)!!
        val first = arpeggio.notes.filter { it.start < 1920 }
        assertEquals(setOf(0, 4, 7), first.map { it.pitch.mod(12) }.toSet())
        assertTrue(first.size >= 24, "${first.size} notas no compasso")
        assertTrue(first.zipWithNext().all { (a, b) -> a.end <= b.start && a.pitch != b.pitch })
    }

    @Test
    fun `caixinha de música fica entre 60 e 100, sem bateria, e desacelera no fim`() = songs.forEach { song ->
        val out = Skin.MUSIC_BOX.dress(song)
        assertTrue(out.tracks.none { it.role == Role.DRUMS })
        assertTrue(out.tracks.flatMap { it.notes }.all { it.pitch in 60..100 })
        if (out.bars().size > 4) assertTrue(TempoMap(out).bpm(out.lengthTicks - 1) < TempoMap(song).bpm(song.lengthTicks - 1) * 0.75)
        // A mesma lâmina não pode ser tocada duas vezes no mesmo instante.
        val strikes = out.tracks.filter { it.timbre == "music-box" }.flatMap { it.notes }.map { it.start to it.pitch }
        assertEquals(strikes.size, strikes.toSet().size)
    }

    @Test
    fun `melodia mais larga que a caixinha não é invertida dentro da frase`() {
        val wide = ToolSongs.line(40 to 1.0, 45 to 1.0, 52 to 1.0, 57 to 1.0, 0 to 2.0, 96 to 1.0, 100 to 1.0, 103 to 1.0, 98 to 1.0)
        val out = fitLine(wide, 60..100)
        assertTrue(out.all { it.pitch in 60..100 })
        assertEquals(listOf(5, 7, 5), out.take(4).steps())
        assertEquals(listOf(4, 3, -5), out.drop(4).steps())
    }

    @Test
    fun `eletrônica tem bumbo, chimbal, palma, baixo no contratempo e sidechain`() = songs.forEach { song ->
        val out = Skin.ELECTRONIC.dress(song)
        val drums = out.track(Role.DRUMS)!!.notes
        listOf(Drum.KICK, Drum.CLAP).forEach { d -> assertTrue(drums.any { it.pitch == d.midi }, "${song.title} sem $d") }
        val kicks = drums.filter { it.pitch == Drum.KICK.midi }.map { it.start }.toSet()
        val bass = out.track(Role.BASS)!!
        assertTrue(bass.notes.none { it.start in kicks }, song.title)
        assertTrue(bass.sound.sidechain >= 0.4f && out.track(Role.SUB)!!.sound.sidechain >= 0.4f && bass.sound.mono)
        assertTrue(out.track(Role.SUB)!!.notes.all { Pitch.midiToHz(it.pitch) in 41.0..78.0 })
        assertTrue(out.tracks.count { t -> t.automation.any { it.target == AutomationTarget.LOW_PASS_HZ } } >= 4)
    }

    @Test
    fun `em três por quatro o bumbo segue a barra e a palma cai no terceiro tempo`() {
        val out = Skin.ELECTRONIC.dress(longer(ToolSongs.waltz()))
        val drums = out.track(Role.DRUMS)!!.notes
        assertTrue(drums.filter { it.pitch == Drum.KICK.midi }.all { it.start % 480 == 0 })
        assertEquals(setOf(960), drums.filter { it.pitch == Drum.CLAP.midi }.map { it.start % 1440 }.toSet())
    }

    @Test
    fun `o bumbo fica num andamento de dança mesmo quando a música é lenta ou acelera`() {
        val long = longer(ToolSongs.minorTune())
        val out = Skin.ELECTRONIC.dress(long.copy(tempos = listOf(long.tempos[0], long.tempos[1].copy(tick = long.lengthTicks / 2))))
        val map = TempoMap(out)
        val kicks = out.track(Role.DRUMS)!!.notes.filter { it.pitch == Drum.KICK.midi }.map { it.start }.sorted()
        val gaps = kicks.zipWithNext { a, b -> map.seconds(b) - map.seconds(a) }.sorted()
        assertTrue(60 / gaps[gaps.size / 2] in 80.0..200.0)
        assertTrue(kicks.zipWithNext { a, b -> b - a }.toSet().containsAll(listOf(240, 480)))
    }

    @Test
    fun `música longa tem pausa, subida e drop nessa ordem, e o bumbo some antes do drop`() {
        val out = Skin.ELECTRONIC.dress(longer(ToolSongs.march()))
        val kinds = out.sections.map { it.kind }
        assertTrue(kinds.windowed(3).any { it == listOf(SectionKind.BREAK, SectionKind.BUILD, SectionKind.DROP) }, "$kinds")
        val build = out.sections.first { it.kind == SectionKind.BUILD }.tick
        val drop = out.sections.first { it.kind == SectionKind.DROP }.tick
        val drums = out.track(Role.DRUMS)!!.notes
        assertTrue(drums.none { it.pitch == Drum.KICK.midi && it.start in build until drop })
        assertTrue(drums.any { it.pitch == Drum.KICK.midi && it.start == drop })
    }

    @Test
    fun `em música de qualquer tamanho, toda subida desemboca num drop`() {
        val song = ToolSongs.march()
        for (bars in 1..130) {
            val short = song.copy(lengthTicks = bars * 1920, tracks = song.tracks.map { t -> t.copy(notes = t.notes.take(1)) })
            val out = Skin.ELECTRONIC.dress(short)
            val kinds = out.sections.map { it.kind }
            assertEquals(0, out.sections.first().tick)
            assertTrue(SectionKind.DROP in kinds, "$bars compassos: $kinds")
            kinds.forEachIndexed { i, k -> if (k == SectionKind.BUILD) assertEquals(SectionKind.DROP, kinds[i + 1], "$bars compassos") }
        }
    }

    @Test
    fun `treme-caixa põe cada nota do baixo na oitava mais próxima do ponto, sem buraco`() {
        for (song in songs) for (hz in listOf(30.0, 45.0, 60.0, 73.0, 98.0, 130.0, 200.0)) {
            val out = Skin.SPEAKER_SHAKER.dress(song, SkinContext(sweetSpotHz = hz))
            val sub = out.track(Role.SUB)!!.notes
            val bass = out.track(Role.BASS)!!.notes
            assertEquals(sub, bass)
            sub.forEach { assertTrue(abs(log2(Pitch.midiToHz(it.pitch) / hz)) <= 0.5001, "$hz Hz: ${it.pitch}") }
            sub.zipWithNext { a, b -> assertEquals(a.end, b.start) }
            assertEquals(song.lengthTicks, sub.last().end)
            out.pitched().filter { it.name.startsWith("Bumbo") }.flatMap { it.notes }.forEach { n ->
                assertEquals(song.keys.last { it.tick <= n.start }.key.tonic, n.pitch.mod(12))
            }
        }
    }

    @Test
    fun `treme-caixa guarda as mesmas fundamentais do baixo original nos primeiros tempos`() {
        val song = ToolSongs.waltz()
        val sub = Skin.SPEAKER_SHAKER.dress(song).track(Role.SUB)!!.notes
        assertEquals(song.track(Role.BASS)!!.notes.map { it.start to it.pitch.mod(12) }, sub.map { it.start to it.pitch.mod(12) })
    }

    @Test
    fun `nenhuma roupagem passa das 16 faixas que o motor toca`() {
        val song = songs.first { s -> s.tracks.any { it.role == Role.BASS } && s.tracks.any { it.role == Role.HARMONY } }
        val chords = song.track(Role.HARMONY)!!
        val roles = listOf(Role.EFFECTS, Role.PAD, Role.ARPEGGIO, Role.COUNTER)
        val full = song.copy(
            tracks = song.tracks + List(16 - song.tracks.size) { chords.copy(role = roles[it % roles.size], name = "$it") },
        )
        Skin.entries.forEach { skin ->
            val out = skin.dress(full)
            assertTrue(out.tracks.size <= 16, "$skin: ${out.tracks.size} faixas")
            assertTrue(out.track(Role.MELODY) != null, "$skin perdeu a melodia")
        }
    }

    @Test
    fun `música vazia não derruba nenhuma roupagem`() {
        val empty = Song("v", "v", emptyList(), 0)
        val drumsOnly = Song("b", "b", listOf(app.ressoa.theory.Track(Role.DRUMS, "kit-808", listOf(Note(0, 60, 36, 100)))), 1920)
        Skin.entries.forEach {
            assertEquals(empty, it.dress(empty))
            it.dress(drumsOnly)
        }
    }

    @Test
    fun `mesma música, mesma roupagem`() = each { song, skin, out -> assertEquals(out, skin.dress(song)) }
}
