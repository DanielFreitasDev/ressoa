package app.ressoa.feature.notes

import app.ressoa.engine.SampleSource
import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.ToyNote
import app.ressoa.engine.factory.ToyTimbre
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Um timbre que demora a ficar pronto não segura a tela, que é a mesma thread destes testes. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-port-night-hdpi")
class OpeningTest {
    private val gate = CountDownLatch(1)
    private val opened = Collections.synchronizedList(ArrayList<String>())

    @Volatile
    private var waited = false

    /** Nenhuma gravação abre antes de [gate], ou de a espera passar do que o Android aceita de um app. */
    private val slow = SampleSource { path ->
        if (path.endsWith(".flac")) {
            opened += path
            if (!waited && !gate.await(10, TimeUnit.SECONDS)) waited = true
        }
        samples.open(path)
    }

    @Test
    fun `quem troca de timbre em seguida nao espera as gravacoes dos que passaram`() {
        val bench = Bench(slow)
        val state = bench.state
        state.choose("piano")
        state.enter()
        bench.waitFor("a primeira gravação do piano") { opened.isNotEmpty() }
        for (id in listOf("cello", "harp", "violin", "flute")) {
            state.tryOut(id)
            state.choose(id)
            bench.pass(200)
        }
        gate.countDown()
        bench.waitFor("a flauta") { !state.loading }
        assertFalse(waited, "a tela esperou pelo piano")
        // A amostra da flauta ainda abre gravações: a lista só se lê com ela parada.
        val read = synchronized(opened) { opened.map { it.substringBefore('/') } }
        assertEquals(listOf("piano", "flute"), read.distinct().take(2))
        assertEquals(1, read.count { it == "piano" }, "o piano parou no arquivo em que estava")
        state.hand.press(1, 72, 0.8f)
        assertTrue(bench.hear(0.4).db() > -50, "a flauta não soou")
    }

    @Test
    fun `uma brincadeira que virou nota e gravada fora da tela`() {
        val bench = Bench()
        val state = bench.state
        val id = bench.read { bench.data.timbres.save("Raio", SavedTimbre.TOY, ToyTimbre.toJson(ToyNote("laser", 700.0))) }
        bench.waitFor("o timbre no banco") { state.mine.any { it.id == id } }
        state.enter()
        state.choose(id)
        assertFalse(bench.hub.bank.ready(id), "a tela esperou a gravação")
        bench.waitFor("a gravação") { bench.hub.bank.ready(id) && !state.loading }
        state.hand.press(1, 60, 0.8f)
        assertTrue(bench.hear(0.4).db() > -40, "a tecla não toca a brincadeira")
    }
}
