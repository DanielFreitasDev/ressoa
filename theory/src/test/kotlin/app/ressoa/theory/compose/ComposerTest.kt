package app.ressoa.theory.compose

import app.ressoa.theory.Key
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ComposerTest {
    private fun melody(song: Song): List<Note> = song.track(Role.MELODY)!!.notes
    private fun request(style: Style, i: Int, seconds: Int = 60) = ComposeRequest(
        style, Mood.entries[i % Mood.entries.size], seconds, 500L + i,
    )

    private fun assertApproved(song: Song, seconds: Int) {
        val failures = Critic.failures(song, seconds)
        assertTrue(failures.isEmpty(), "${song.id}: " + failures.joinToString { "${it.rule} (${it.detail})" })
    }

    @Test
    fun `216 músicas dos 18 estilos variados, em todos os climas e durações, passam em todas as regras`() {
        val lengths = listOf(30, 45, 60, 90, 120, 180, 300)
        var count = 0
        val problems = mutableListOf<String>()
        for (style in Styles.songs) repeat(12) { i ->
            val seconds = lengths[count % lengths.size]
            val request = ComposeRequest(style, Mood.entries[i % 8], seconds, 1000L + count++)
            val song = Composer.compose(request)
            Critic.failures(song, seconds).forEach { problems += "${song.id}: ${it.rule} (${it.detail})" }
        }
        assertEquals(216, count)
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun `a mesma entrada dá sempre a mesma música, e outra semente dá outra`() {
        Styles.all.forEachIndexed { i, style ->
            val song = Composer.compose(request(style, i))
            assertEquals(song, Composer.compose(request(style, i)))
            assertNotEquals(melody(song), melody(Composer.compose(request(style, i).copy(seed = 77))))
        }
    }

    @Test
    fun `a música gerada vai para o arquivo e volta idêntica`() {
        val song = Composer.compose(request(Styles.SAMBA, 0))
        assertEquals(song, Song.decode(song.encode()))
    }

    @Test
    fun `as quatro notas escolhidas abrem a melodia, na ordem`() {
        val choices = listOf(
            listOf(60, 64, 67, 69), listOf(69, 71, 72, 76), listOf(62, 65, 64, 60), listOf(67, 67, 69, 71), listOf(66, 68, 70, 73),
        )
        Styles.all.forEachIndexed { i, style ->
            val seeds = choices[i % choices.size]
            val song = Composer.compose(request(style, i).copy(seedNotes = seeds))
            val opening = melody(song).take(4).map { it.pitch }
            assertEquals(seeds.zipWithNext { a, b -> b - a }, opening.zipWithNext { a, b -> b - a }, "${style.id}: $seeds virou $opening")
            assertEquals(0, (opening.first() - seeds.first()) % 12)
            // Na pista a música pode abrir numa subida, sem melodia: vale o acorde que soa junto com a nota.
            val chord = if (style.club == null) song.chords.first() else song.chords.last { it.tick <= melody(song).first().start }
            assertTrue(seeds.first() in chord.chord, "${style.id}: o acorde não acolhe a primeira nota")
            assertApproved(song, 60)
        }
    }

    @Test
    fun `quatro notas distantes ou cromáticas mantêm nomes e ordem`() {
        val odd = listOf(
            listOf(30, 90, 41, 77), listOf(60, 61, 62, 63), listOf(60, 72, 84, 96), listOf(60, 60, 60, 60), listOf(71, 65, 71, 65),
        )
        odd.forEachIndexed { i, seeds ->
            val song = Composer.compose(request(Styles.all[(i * 5) % 18], i).copy(seedNotes = seeds))
            assertEquals(seeds.map { it % 12 }, melody(song).take(4).map { it.pitch % 12 })
            assertApproved(song, 60)
        }
    }

    @Test
    fun `o tom sai das quatro notas`() {
        val song = Composer.compose(ComposeRequest(Styles.CIRANDA, Mood.HAPPY, 60, 1, seedNotes = listOf(67, 71, 74, 78)))
        assertEquals(Key(7, false), song.key)
        assertEquals(Key(9, true), Composer.compose(ComposeRequest(Styles.EPIC, Mood.SAD, 60, 1, seedNotes = listOf(69, 72, 76, 69))).key)
    }

    @Test
    fun `respeita o tom pedido`() {
        listOf(Key(1, false), Key(6, true), Key(10, false)).forEach { key ->
            Styles.all.forEachIndexed { i, style ->
                val song = Composer.compose(request(style, i).copy(key = key))
                assertEquals(key.tonic, song.key.tonic, style.id)
                if (style.modes.any { it.kind.minorish == key.minor }) assertEquals(key, song.key, style.id)
                assertApproved(song, 60)
            }
        }
    }

    @Test
    fun `camada travada fica igual, nota por nota, e o resto muda combinando`() {
        val locks = listOf(
            setOf(Role.MELODY), setOf(Role.DRUMS, Role.BASS), setOf(Role.HARMONY, Role.ARPEGGIO, Role.PAD), setOf(Role.BASS),
            setOf(Role.DRUMS),
        )
        Styles.all.forEachIndexed { i, style ->
            repeat(2) { k ->
                val request = request(style, i + k)
                val song = Composer.compose(request)
                val keep = locks[(i + 2 * k) % locks.size].filter { song.track(it) != null }.toSet()
                val again = Composer.recompose(song, request, keep, 9000L + i)
                keep.forEach { assertEquals(song.track(it), again.track(it), "${style.id}: $it mudou") }
                assertNotEquals(song.tracks, again.tracks, "${style.id}: nada mudou com $keep travado")
                if (Role.MELODY !in keep) assertNotEquals(melody(song), melody(again), style.id)
                if (keep.isNotEmpty()) assertEquals(song.chords, again.chords)
                assertApproved(again, 60)
            }
        }
    }

    @Test
    fun `refazer mantém as quatro notas em qualquer combinação de travas que solte a melodia`() {
        val seeds = listOf(60, 64, 67, 69)
        Styles.all.forEachIndexed { i, style ->
            val request = request(style, i).copy(seedNotes = seeds)
            val song = Composer.compose(request)
            val others = song.tracks.map { it.role } - Role.MELODY
            listOf(setOf(others[i % others.size]), setOf(Role.BASS, Role.DRUMS), others.toSet(), emptySet()).forEachIndexed { k, keep ->
                val again = Composer.recompose(song, request, keep, 700L + k)
                val opening = melody(again).take(4).map { it.pitch }
                assertEquals(
                    seeds.zipWithNext { a, b -> b - a }, opening.zipWithNext { a, b -> b - a }, "${style.id} com $keep travado: $opening",
                )
                assertEquals(0, (opening.first() - seeds.first()) % 12)
                assertApproved(again, 60)
            }
        }
    }

    private fun Song.withMelody(change: (List<Note>) -> List<Note>) =
        copy(tracks = tracks.map { if (it.role == Role.MELODY) it.copy(notes = change(it.notes)) else it })

    @Test
    fun `sem melodia, parecidas e refazer escrevem uma para a base que sobrou`() {
        Styles.all.forEachIndexed { i, style ->
            val request = request(style, i)
            val full = Composer.compose(request)
            val firstA = full.sections.first { it.label.startsWith("A") }.tick
            val wounds = mapOf(
                "faixa vazia" to full.withMelody { emptyList() },
                "sem a faixa" to full.copy(tracks = full.tracks.filter { it.role != Role.MELODY }),
                "uma nota só" to full.withMelody { it.take(1) },
                "sem o primeiro compasso" to full.withMelody { notes -> notes.filter { it.start >= firstA + style.cellTicks } },
            )
            // Os quatro cortes em cada estilo dariam minutos de teste: cada um pega dois.
            wounds.entries.filterIndexed { k, _ -> k % 2 == i % 2 }.forEach { (wound, song) ->
                val siblings = Composer.similar(request, song, 2)
                assertEquals(2, siblings.map { melody(it) }.distinct().size, "${style.id}, $wound")
                siblings.forEach { assertApproved(it, 60) }
            }
            val base = full.tracks.filter { it.role != Role.MELODY }
            val again = Composer.recompose(wounds.getValue("faixa vazia"), request, full.tracks.map { it.role }.toSet(), 5)
            assertTrue(melody(again).size > 4, style.id)
            assertEquals(base, again.tracks.filter { it.role != Role.MELODY }, style.id)
            assertApproved(again, 60)
        }
    }

    @Test
    fun `o nome nasce no idioma pedido e as notas são as mesmas`() {
        Styles.all.forEachIndexed { i, style ->
            val request = request(style, i)
            val pt = Composer.compose(request)
            val en = Composer.compose(request.copy(english = true))
            assertEquals(pt.copy(title = en.title), en)
            assertTrue(pt.title.startsWith("${style.pt} "), pt.title)
            assertTrue(en.title.startsWith("${style.en} "), en.title)
            assertTrue(Regex(" (in|on|at|of|by|down) ").containsMatchIn(en.title), en.title)
            // Refazer uma camada mexe na música, e não no nome que ela já tem.
            assertEquals(pt.title, Composer.recompose(pt, request.copy(english = true), setOf(Role.MELODY), 3).title)
        }
    }

    @Test
    fun `pedido de 30 segundos fica entre 28 e 32`() {
        val off = mutableListOf<String>()
        for (style in Styles.songs) for (mood in Mood.entries) repeat(3) { k ->
            val song = Composer.compose(ComposeRequest(style, mood, 30, 60L + k))
            val seconds = TempoMap(song).seconds(song.lengthTicks)
            if (seconds !in 28.0..32.0) off += "${style.id} $mood: %.1f s".format(seconds)
        }
        assertTrue(off.isEmpty(), off.joinToString("\n"))
    }

    @Test
    fun `parecidas têm o mesmo estilo, notas diferentes e ficam mais perto que as outras`() {
        var near = 0.0
        var far = 0.0
        Styles.all.forEachIndexed { i, style ->
            val request = request(style, i)
            val liked = Composer.compose(request)
            val siblings = Composer.similar(request, liked, 3)
            assertEquals(3, siblings.map { melody(it) }.distinct().size)
            siblings.forEach {
                assertEquals(style.id, it.style)
                assertNotEquals(melody(liked), melody(it))
                assertApproved(it, 60)
            }
            near += siblings.map { Likenesses.distance(it, liked) }.average()
            far += (1..3).map { Likenesses.distance(Composer.compose(request.copy(seed = 40L + it)), liked) }.average()
        }
        assertTrue(near < 0.8 * far, "parecidas a %.2f, as outras a %.2f".format(near / Styles.all.size, far / Styles.all.size))
    }

    @Test
    fun `o clima muda modo, andamento, altura, densidade e articulação`() {
        class Portrait(val songs: List<Song>) {
            val minor = songs.count { it.key.minor }
            val bpm = songs.map { it.tempos.first().bpm }.average()
            val height = songs.map { s -> melody(s).map { it.pitch }.average() }.average()
            val rate = songs.map { melody(it).size / TempoMap(it).seconds(it.lengthTicks) }.average()
            val force = songs.map { s -> melody(s).map { it.velocity }.average() }.average()
            // Quanto do espaço até a nota seguinte é preenchido com som.
            val touch =
                songs.map { s -> melody(
                    s,
                ).zipWithNext { a, b -> a.length / (b.start - a.start).toDouble() }.sorted().let { it[it.size / 2] } }.average()
        }
        fun portrait(mood: Mood) = Portrait(Styles.songs.map { Composer.compose(ComposeRequest(it, mood, 90, 3)) })
        val happy = portrait(Mood.HAPPY)
        val sad = portrait(Mood.SAD)
        val restless = portrait(Mood.RESTLESS)
        val funny = portrait(Mood.FUNNY)
        val dreamy = portrait(Mood.DREAMY)
        assertTrue(sad.minor >= 12 && happy.minor <= 6, "menores: triste ${sad.minor}, alegre ${happy.minor}")
        assertTrue(restless.bpm > sad.bpm * 1.15, "andamento: agitado ${restless.bpm}, triste ${sad.bpm}")
        assertTrue(dreamy.height > sad.height + 3, "altura: sonhador ${dreamy.height}, triste ${sad.height}")
        assertTrue(restless.rate > sad.rate * 1.4, "notas por segundo: agitado ${restless.rate}, triste ${sad.rate}")
        assertTrue(happy.force > sad.force + 5, "força: alegre ${happy.force}, triste ${sad.force}")
        assertTrue(funny.touch < dreamy.touch - 0.2, "toque: engraçado ${funny.touch}, sonhador ${dreamy.touch}")
    }

    @Test
    fun `no treme-caixa o baixo fica entre 41 e 65 Hz, com notas longas`() {
        Mood.entries.forEachIndexed { i, mood ->
            val song = Composer.compose(ComposeRequest(Styles.BOOM, mood, 90, i.toLong()))
            val bass = song.track(Role.BASS)!!.notes
            assertTrue(bass.all { it.pitch in 28..36 }, song.id)
            assertTrue(bass.map { it.length }.average() >= 720, song.id)
        }
    }
}
