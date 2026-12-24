package app.ressoa.feature.create

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.playback.SongDeck
import app.ressoa.shots.muteHub
import app.ressoa.shots.stopAll
import app.ressoa.sound.ui.UserSounds
import app.ressoa.theory.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random
import kotlin.test.assertTrue

/** Meio-dia de 5 de março de 2026: a lista mostra a data, e as capturas não podem mudar com o calendário. */
private val clock: () -> Long = AtomicLong(1_772_722_800_000)::incrementAndGet

/**
 * Um "processo" do app com a área Criar montada de verdade: motor, banco e compositor. [die] e outro [App] equivalem a encerrar e
 * abrir de novo.
 */
class App(seed: Int = 7) {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val data = RessoaData(context, scope, clock)
    val hub = muteHub(context, scope)

    /** O idioma do app. O da máquina que roda os testes não serve de resposta. */
    var english = false
    private val sounds = UserSounds(data.timbres, hub.bank)
    val state = CreateState(
        hub, SongDeck(hub, scope, { sounds.bring(it.song) }, { 60.0 }), SongDeck(hub, scope, {}, { 60.0 }), data, scope, sounds,
        Random(seed), english = { english },
    )
    val deck get() = state.deck
    val song: Song get() = state.song!!
    val library get() = state.library.value.orEmpty()

    fun enter() = apply {
        state.enter()
        ready("a música de abertura")
    }

    fun ready(what: String = "a música") = waitFor("$what ficar pronta") {
        state.writing == null && deck.state.value.let { !it.loading && it.song != null && it.original == state.song }
    }

    /** Lê do disco. Quem salva e quem lê dividem a linha principal: presa esperando, ela travaria os dois para sempre. */
    fun <T> await(block: suspend RessoaData.() -> T): T {
        val work = scope.async { data.block() }
        waitFor("o disco responder") { work.isCompleted }
        @OptIn(ExperimentalCoroutinesApi::class)
        return work.getCompleted()
    }

    /** Um timbre feito na Fábrica, como ela o guarda. */
    fun design(name: String, design: TimbreDesign = TimbreDesign()): String {
        val id = await { timbres.save(name, SavedTimbre.DESIGN, design.toJson()) }
        waitFor("o timbre chegar à tela") { state.mine.value.orEmpty().any { it.id == id } }
        return id
    }

    /** As músicas no disco, guardadas pela pessoa ou não. */
    fun stored(): Set<String> = await { songs.observeSongs().first() + songs.observeDrafts().first() }.mapTo(HashSet()) { it.id }

    /** Anda [steps] tarefas da linha principal, uma por vez, enquanto [going]. Falso se acabou antes. */
    fun walk(steps: Int, going: () -> Boolean): Boolean {
        val main = ShadowLooper.shadowMainLooper()
        repeat(steps) {
            val limit = System.nanoTime() + 30_000_000_000
            while (going() && main.isIdle) {
                assertTrue(System.nanoTime() < limit, "a linha principal não recebeu mais nada")
                Thread.sleep(1)
            }
            if (!going()) return false
            main.runOneTask()
        }
        return going()
    }

    /** O prazo do autossalvamento, com folga. O relógio dele é o de verdade. */
    fun settle() {
        val until = System.nanoTime() + 1_500_000_000
        waitFor("o autossalvamento") { System.nanoTime() > until }
    }

    /** Deixa [seconds] de música passarem. */
    fun pass(seconds: Double) = repeat((seconds * 10).toInt()) {
        hub.engine.render(4_800)
        ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
    }

    /** O sistema encerra o app: nada mais é gravado, e o que só estava na memória se perde. */
    fun die() {
        scope.stopAll()
        hub.engine.close()
    }

    /** Fim do teste: solta também o banco, que só fecha gravando o que falta e por isso não serve para simular a morte. */
    fun close() {
        die()
        val closing = CoroutineScope(Dispatchers.Default).async { data.close() }
        waitFor("o disco fechar") { closing.isCompleted }
    }
}

fun waitFor(what: String, condition: () -> Boolean) {
    val limit = System.nanoTime() + 30_000_000_000
    while (!condition()) {
        assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
        Thread.sleep(2)
        ShadowLooper.idleMainLooper()
    }
}
