package app.ressoa.feature.create

import app.ressoa.data.Recipe
import app.ressoa.data.SongOrigin
import app.ressoa.playback.Layer
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.compose.ClubStyles
import app.ressoa.theory.compose.Composer
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.NoMelody
import app.ressoa.theory.compose.Styles
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class CreateStateTest {
    private var app = App()
    private val state get() = app.state

    private fun restart() {
        app.die()
        app = App(seed = 8)
    }

    @After
    fun fecha() = app.close()

    private fun compose(style: String = "samba", mood: Mood = Mood.HAPPY, seconds: Int = 60): Song {
        val before = state.song?.id
        state.choose(Styles[style]!!, mood, seconds)
        state.compose()
        waitFor("a música nova") { state.song?.id != before }
        app.ready()
        return app.song
    }

    private fun Song.layer(layer: Layer) = tracks.filter { it.role in layer.roles }

    @Test
    fun `na primeira abertura ja ha uma musica pronta, parada e fora da lista`() {
        app.enter()
        assertFalse(app.deck.playing.value)
        assertTrue(app.song.tracks.size >= 3)
        assertTrue(app.library.isEmpty())
        assertNotNull(state.recipe)
        assertFalse(state.canUndo)
    }

    @Test
    fun `compor nao segura a tela e ja toca, nos dois grupos de estilos`() {
        app.enter()
        for (style in listOf(Styles.songs.first(), ClubStyles.all.first())) {
            val before = app.song
            state.choose(style, Mood.CALM, 60)
            state.compose()
            // A chamada volta na hora, com o trabalho em outra thread.
            assertEquals(Writing.SONG, state.writing)
            assertEquals(before, state.song)
            waitFor("compor ${style.id}") { state.song?.style == style.id }
            app.ready()
            assertTrue(app.deck.playing.value)
            app.pass(0.5)
            assertTrue(app.deck.position() > 0.2)
        }
    }

    @Test
    fun `o pedido guardado da a mesma musica`() {
        app.enter()
        val song = compose("samba", Mood.SAD)
        val recipe = app.await { songs.recipe(song.id) }!!
        assertEquals(song, Composer.compose(recipe.request()!!))
    }

    @Test
    fun `refazer mantem identico o que esta travado, os volumes e o ponto da musica`() {
        app.enter()
        val before = compose("samba")
        app.pass(4.0)
        state.setGain(Layer.CHORDS, -20f)
        state.gainDone(Layer.CHORDS)
        state.lock(Layer.MELODY, true)
        state.lock(Layer.BASS, true)
        val at = app.deck.position()
        state.recompose()
        waitFor("refazer") { state.song?.id != before.id }
        app.ready()
        for (kept in listOf(Layer.MELODY, Layer.BASS)) assertEquals(before.layer(kept), app.song.layer(kept))
        assertNotEquals(before.layer(Layer.CHORDS).map { it.notes }, app.song.layer(Layer.CHORDS).map { it.notes })
        assertEquals(-20f, app.song.gain(Layer.CHORDS), 0.01f)
        assertEquals(at, app.deck.position(), 0.5)
        assertTrue(app.deck.playing.value)

        state.undo()
        waitFor("voltar") { state.song?.id == before.id }
        assertEquals(before.layer(Layer.DRUMS), app.song.layer(Layer.DRUMS))
        assertEquals(-20f, app.song.gain(Layer.CHORDS), 0.01f)
        assertTrue(state.canRedo)
    }

    @Test
    fun `ao voltar, o cadeado so fica se a camada e a mesma`() {
        app.enter()
        val other = app.song
        val before = compose("samba")
        state.lock(Layer.MELODY, true)
        state.recompose()
        waitFor("refazer") { state.song?.id != before.id }
        app.ready()
        state.undo()
        waitFor("voltar à versão anterior") { state.song?.id == before.id }
        assertEquals(setOf(Layer.MELODY), state.locked, "é a mesma melodia")
        state.undo()
        waitFor("voltar à outra música") { state.song?.id == other.id }
        assertTrue(state.locked.isEmpty(), "o cadeado ficou fechado sobre outra melodia")
    }

    @Test
    fun `o volume mexido em qualquer passo da escrita entra na musica nova`() {
        app.enter()
        compose("samba")
        state.lock(Layer.MELODY, true)
        var steps = 0
        do {
            val before = app.song
            val stored = app.stored()
            state.recompose()
            val inside = app.walk(steps) { state.writing != null }
            val gain = -10f - steps
            state.setGain(Layer.MELODY, gain)
            state.gainDone(Layer.MELODY)
            waitFor("refazer") { state.song?.id != before.id }
            app.ready()
            assertEquals(gain, app.song.gain(Layer.MELODY), 0.01f, "mexido depois de $steps passos")
            assertEquals(before.layer(Layer.MELODY).map { it.notes }, app.song.layer(Layer.MELODY).map { it.notes })
            assertEquals(stored + app.song.id, app.stored(), "a versão abandonada ficou no disco")
            steps++
        } while (inside)
        assertTrue(steps > 2, "a escrita tem pelo menos a composição e a ida ao disco: $steps")
    }

    @Test
    fun `cada dedo muda so a nota que ele escolheu`() {
        app.enter()
        state.openPicker()
        val picker = state.picker!!
        picker.press(1, 60, 0.8f)
        picker.press(2, 67, 0.8f)
        picker.slide(1, 62, 0.8f)
        assertEquals(listOf(62, 67), picker.picks.mapNotNull { it?.midi })
        picker.slide(2, 69, 0.8f)
        assertEquals(listOf(62, 69), picker.picks.mapNotNull { it?.midi })
    }

    @Test
    fun `quatro notas pelas teclas abrem a melodia`() {
        app.enter()
        app.deck.toggle()
        state.openPicker()
        assertFalse(app.deck.playing.value, "a música cala para a pessoa ouvir as notas")
        val picker = state.picker!!
        listOf(60, 67, 64, 72).forEachIndexed { i, midi ->
            assertNull(picker.notes)
            picker.press(i.toLong(), midi, 0.8f)
            picker.release(i.toLong())
        }
        assertEquals(listOf(60, 67, 64, 72), picker.notes)
        val before = app.song.id
        state.composeFromPicked()
        assertNull(state.picker)
        waitFor("compor das notas") { state.song?.id != before }
        assertEquals(listOf(60, 67, 64, 72), state.recipe?.notes)
        assertNotNull(SeedMarks.find(app.song, listOf(60, 67, 64, 72)))
    }

    @Test
    fun `quatro frequencias digitadas viram as notas mais proximas`() {
        app.enter()
        state.openPicker()
        val picker = state.picker!!
        picker.type(true)
        for (text in listOf("60", "440", "261.63", "523.2")) {
            text.forEach(picker::digit)
            picker.next()
        }
        assertEquals(60.0, picker.picks[0]!!.hz)
        assertEquals(listOf(35, 69, 60, 72), picker.notes)
        // Abaixo do que se ouve como nota: não vale.
        picker.digit('5')
        assertNull(picker.value)
        picker.erase()
        picker.hear()
        assertEquals(0, picker.sounding)
        val notes = picker.notes!!
        state.composeFromPicked()
        waitFor("compor das frequências") { state.recipe?.notes == notes }
    }

    @Test
    fun `quaisquer quatro notas aparecem na melodia, em todos os estilos`() {
        val random = Random(3)
        var slowest = 0L to ""
        for (style in Styles.all) for (seed in 1L..4L) {
            val notes = List(4) { 57 + random.nextInt(20) }
            val request = Recipe(style.id, Mood.entries.random(random), if (seed % 2 == 0L) 90 else 300, seed, notes).request()!!
            val start = System.nanoTime()
            val song = try {
                Composer.compose(request)
            } catch (_: NoMelody) {
                continue
            }
            slowest = maxOf(slowest, (System.nanoTime() - start) / 1_000_000 to style.id, compareBy { it.first })
            assertNotNull(SeedMarks.find(song, notes), "${style.id} $seed: ${notes.map { Pitch.name(it) }}")
        }
        println("MEDIDA a composição mais lenta levou ${slowest.first} ms (${slowest.second})")
    }

    @Test
    fun `parecidas se ouvem sem tirar a musica do lugar, e a escolhida tem volta`() {
        app.enter()
        val base = compose("samba")
        app.pass(3.0)
        val at = app.deck.position()
        state.findSimilar()
        val found = state.similar!!
        waitFor("as quatro") { found.options.indices.all { found.options[it] != null || found.missing[it] } }
        val options = found.options.filterNotNull()
        assertTrue(options.size >= 3, "só ${options.size}")
        assertEquals(options.size, options.map { it.id }.toSet().size)
        assertTrue(options.none { it.tracks == base.tracks })

        state.hear(options[0])
        waitFor("ouvir a primeira") { app.state.preview.state.value.let { !it.loading && it.song != null } }
        assertTrue(state.preview.playing.value)
        assertFalse(app.deck.playing.value)
        assertTrue(state.owns(app.hub.current.value))
        app.pass(0.5)
        state.closeSimilar()
        assertTrue(app.deck.playing.value, "sem escolher, a música volta a tocar")
        assertTrue(abs(app.deck.position() - at) < 1.0)

        state.findSimilar()
        waitFor("de novo") { state.similar?.options?.any { it != null } == true }
        val chosen = state.similar!!.options.first { it != null }!!
        state.take(chosen)
        waitFor("a escolhida") { state.song?.id == chosen.id }
        app.ready()
        assertNull(state.similar)
        assertNotNull(state.recipe)
        state.undo()
        waitFor("voltar") { state.song?.id == base.id }
    }

    @Test
    fun `gostar guarda, e salvar, renomear, duplicar, apagar e desfazer valem no disco`() {
        app.enter()
        val song = app.song
        state.like(true)
        waitFor("gostei") { app.library.singleOrNull()?.liked == true }
        state.save("Praia")
        waitFor("nome novo") { app.library.single().title == "Praia" }
        assertEquals("Praia", app.song.title)
        assertEquals("Praia", app.deck.state.value.cue?.title)
        assertEquals(SongOrigin.COMPOSED, app.library.single().origin)

        state.duplicate(song.id, "Praia (cópia)")
        waitFor("a cópia") { app.library.size == 2 }
        val copy = app.library.first { it.id != song.id }
        state.rename(copy.id, "Serra")
        waitFor("renomear a cópia") { app.library.any { it.title == "Serra" } }

        state.delete(app.library.first { it.id == copy.id })
        waitFor("apagar") { app.library.size == 1 }
        assertEquals("Serra", state.removed?.info?.title)
        state.undoDelete()
        waitFor("desfazer") { app.library.size == 2 }
        assertNull(state.removed)

        state.play(copy.id)
        waitFor("tocar da lista") { state.song?.id == copy.id }
        app.ready()
        assertTrue(app.deck.playing.value)
        // Apagar a que está tocando: o som para e outra ocupa o lugar.
        state.delete(app.library.first { it.id == copy.id })
        waitFor("outra no lugar") { state.song?.id != copy.id }
        app.ready()
        assertFalse(app.deck.playing.value)
        state.leave()
        restart()
        app.enter()
        waitFor("a lista") { state.library.value != null }
        assertEquals(listOf("Praia"), app.library.map { it.title })
        assertNull(app.await { songs.load(copy.id) })
    }

    @Test
    fun `o app morre e tudo reaparece identico`() {
        app.enter()
        val first = compose("samba")
        val second = compose(ClubStyles.all.first().id, Mood.RESTLESS, 120)
        state.setGain(Layer.BASS, -11f)
        state.gainDone(Layer.BASS)
        state.setLayer(Layer.DRUMS, false)
        state.lock(Layer.MELODY, true)
        app.ready()
        val open = app.song
        val recipe = state.recipe
        waitFor("a mesa no disco") {
            app.await { preferences.settings.first() }.bench.let { it.locked.isNotEmpty() && it.silent.isNotEmpty() }
        }
        // O volume vai para o disco sozinho, meio segundo depois de o dedo sair.
        app.settle()
        restart()
        app.enter()
        assertEquals(second.id, app.song.id)
        assertEquals(open, app.song)
        waitFor("a receita") { state.recipe == recipe }
        assertEquals(ClubStyles.all.first(), state.style)
        assertEquals(Mood.RESTLESS to 120, state.mood to state.seconds)
        assertEquals(setOf(Layer.DRUMS), app.deck.state.value.silent)
        assertEquals(setOf(Layer.MELODY), state.locked)

        // A bateria calada e a melodia travada eram daquela música: a próxima nasce inteira e solta, e continua assim depois de reabrir.
        val third = compose("samba")
        assertTrue(state.locked.isEmpty(), "o cadeado ficou fechado sobre outra melodia")
        waitFor("a mesa no disco") { app.await { preferences.settings.first() }.bench.silent.isEmpty() }
        restart()
        app.enter()
        assertEquals(third.id, app.song.id)
        assertTrue(app.deck.state.value.silent.isEmpty())
        assertTrue(state.locked.isEmpty())
        state.undo()
        waitFor("a de antes") { state.song?.id == second.id }
        assertFalse(app.deck.playing.value)
        state.undo()
        waitFor("voltar depois de reabrir") { state.song?.id == first.id }
    }

    @Test
    fun `o que cai do caminho de volta sai do disco, menos o que foi salvo`() {
        app.enter()
        val opening = app.song.id
        val saved = compose()
        state.save("Fica")
        waitFor("salvar") { app.library.isNotEmpty() }
        repeat(CreateState.TRAIL + 1) { compose() }
        waitFor("a primeira sair") { app.await { songs.load(opening) } == null }
        assertNotNull(app.await { songs.load(saved.id) })
    }

    @Test
    fun `musica em que a pessoa mexeu fica, mesmo sem salvar`() {
        app.enter()
        val touched = compose()
        state.setGain(Layer.BASS, -13f)
        state.gainDone(Layer.BASS)
        waitFor("entrar em Minhas músicas") { app.library.any { it.id == touched.id } }
        repeat(CreateState.TRAIL + 1) { compose() }
        app.settle()
        val kept = assertNotNull(app.await { songs.load(touched.id) })
        assertEquals(-13f, kept.gain(Layer.BASS), 0.01f)
    }

    @Test
    fun `toques rapidos em voltar e avancar contam todos`() {
        app.enter()
        val path = listOf(app.song.id) + List(4) { compose().id }
        // Todos na mesma volta da linha principal, antes de qualquer música abrir.
        repeat(3) { state.undo() }
        waitFor("três para trás") { state.song?.id == path[1] }
        app.ready()
        repeat(2) { state.redo() }
        state.undo()
        repeat(2) { state.redo() }
        waitFor("no fim") { state.song?.id == path[4] }
        app.ready()
        assertFalse(state.canRedo)
        repeat(9) { state.undo() }
        waitFor("no começo") { state.song?.id == path[0] }
        app.ready()
        assertFalse(state.canUndo)
        repeat(4) { state.redo() }
        waitFor("a trilha inteira") { state.song?.id == path[4] }
    }

    @Test
    fun `voltar enquanto outra musica nasce nao estraga o caminho`() {
        app.enter()
        val path = listOf(app.song.id) + List(2) { compose().id }
        state.compose()
        state.undo()
        state.undo()
        waitFor("a composição acabar") { state.writing == null }
        app.ready()
        app.settle()
        app.ready()
        val seen = mutableListOf(app.song.id)
        while (state.canUndo) {
            state.undo()
            waitFor("voltar") { state.song?.id != seen.last() }
            app.ready()
            seen += app.song.id
        }
        assertEquals(seen.toSet().size, seen.size, "a mesma música duas vezes no caminho")
        assertEquals(path[0], seen.last())
    }

    @Test
    fun `refazer mantem as quatro notas da pessoa`() {
        app.enter()
        val before = state.song?.id
        val notes = listOf(60, 64, 67, 69)
        state.compose(notes)
        waitFor("compor das notas") { state.song?.id != before }
        app.ready()
        for (layer in listOf(Layer.BASS, Layer.DRUMS, Layer.CHORDS)) {
            val last = app.song.id
            Layer.entries.forEach { state.lock(it, it == layer) }
            state.recompose()
            waitFor("refazer com $layer travada") { state.song?.id != last }
            app.ready()
            assertEquals(notes, state.recipe?.notes)
            assertNotNull(SeedMarks.find(app.song, notes), "$layer travada")
            assertEquals(notes.map { it % 12 }, app.song.track(Role.MELODY)!!.notes.take(4).map { it.pitch % 12 })
        }
    }

    @Test
    fun `sem melodia, refazer escreve uma e as parecidas aparecem`() {
        app.enter()
        val base = compose()
        val mute = base.copy(tracks = base.tracks.map { if (it.role == Role.MELODY) it.copy(notes = emptyList()) else it })
        app.deck.replace(mute)
        app.ready()
        state.findSimilar()
        val found = state.similar!!
        waitFor("as quatro") { found.options.indices.all { found.options[it] != null || found.missing[it] } }
        assertTrue(found.missing.none { it }, "alguma parecida não saiu")
        state.closeSimilar()

        Layer.entries.forEach { state.lock(it, true) }
        state.recompose()
        waitFor("refazer") { state.song?.id != base.id }
        app.ready()
        assertFalse(state.failed)
        assertTrue(app.song.track(Role.MELODY)!!.notes.size > 4)
        assertEquals(base.layer(Layer.BASS), app.song.layer(Layer.BASS))
    }

    @Test
    fun `a musica nasce com nome no idioma do app, e o nome nao muda depois`() {
        app.enter()
        val portuguese = compose()
        assertTrue(portuguese.title.startsWith("Samba d"), portuguese.title)
        app.english = true
        val english = compose()
        assertTrue(Regex("Samba (in|on|at|of|by|down) .*").matches(english.title), english.title)
        state.undo()
        waitFor("voltar") { state.song?.id == portuguese.id }
        app.ready()
        state.lock(Layer.BASS, true)
        state.recompose()
        waitFor("refazer") { state.song?.id != portuguese.id }
        app.ready()
        assertEquals(portuguese.title, app.song.title)
    }

    @Test
    fun `o timbre da pessoa entra na camada, fica no disco e sobrevive a refazer o resto`() {
        app.enter()
        val base = compose()
        val mine = app.design("Sino da varanda")
        state.setTimbre(Layer.MELODY, mine)
        waitFor("a troca de timbre") { app.song.track(Role.MELODY)!!.timbre == mine }
        app.ready()
        val before = base.track(Role.MELODY)!!
        val after = app.song.track(Role.MELODY)!!
        assertEquals(mine, after.timbre)
        assertEquals(before.notes, after.notes)
        assertEquals(base.tracks - before, app.song.tracks - after)
        assertEquals(app.song, app.await { songs.flush(); songs.load(base.id) })

        state.lock(Layer.MELODY, true)
        state.recompose()
        waitFor("refazer") { state.song?.id != base.id }
        app.ready()
        assertFalse(state.failed)
        assertEquals(after, app.song.track(Role.MELODY))
        assertNotEquals(base.layer(Layer.CHORDS), app.song.layer(Layer.CHORDS))
    }
}
