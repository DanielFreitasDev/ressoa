package app.ressoa.feature.notes

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.RessoaData
import app.ressoa.data.Settings
import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.OutputParam
import app.ressoa.engine.SampleSource
import app.ressoa.engine.SoundBank
import app.ressoa.engine.SpeakerGuard
import app.ressoa.playback.SongDeck
import app.ressoa.playback.SoundHub
import app.ressoa.shots.MuteOutput
import app.ressoa.shots.muteHub
import app.ressoa.sound.ui.UserSounds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.assertTrue

/** A área Notas montada com o motor de verdade e a saída muda. Com [recordings], os instrumentos gravados também soam. */
internal class Bench(recordings: SampleSource? = null) {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    val scope = CoroutineScope(Dispatchers.Main + Job())
    val data = RessoaData(context, scope)
    val hub = if (recordings != null) SoundHub(context, scope, SoundBank(recordings), ::MuteOutput) else muteHub(context, scope)
    val deck = SongDeck(hub, scope, prepare = { hub.bank.prepare(it.song, it.transpose) }, sweetSpot = { 60.0 })
    val sounds = UserSounds(data.timbres, hub.bank)
    val state = NotesState(hub, deck, data, scope, sounds)

    init {
        waitFor("ler as escolhas") { state.restored }
        // No alto-falante do celular, o motor soma harmônicos aos graves: aqui se mede o que os dedos fazem, e não a ajuda.
        hub.engine.setOutput(OutputParam.BASS_HARMONICS, 0f)
        hub.engine.setGuard(SpeakerGuard(enabled = false))
    }

    fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.nanoTime() + 30_000_000_000
        while (true) {
            ShadowLooper.idleMainLooper()
            if (condition()) return
            assertTrue(System.nanoTime() < limit, "não aconteceu: $what")
            Thread.sleep(2)
        }
    }

    /** As sugestões da última nota. Os acordes esperam pelo relógio dos toques, e a conta, pelo de verdade. */
    fun advised() = waitFor("as sugestões") { pass(20); !state.coach.thinking && state.coach.chords.size == 4 }

    /** O que [block] lê do disco. Esperar parado travaria: a resposta volta por esta mesma thread. */
    fun <T> read(block: suspend () -> T): T {
        var out: Result<T>? = null
        scope.launch { out = runCatching { block() } }
        waitFor("a leitura") { out != null }
        return out!!.getOrThrow()
    }

    fun settings(): Settings = read { data.preferences.settings.first() }

    fun hear(seconds: Double) = Sound(hub.engine.render((seconds * Sound.RATE).toInt()))

    /** Deixa o relógio dos toques andar. */
    fun pass(millis: Long) = ShadowLooper.idleMainLooper(millis, TimeUnit.MILLISECONDS)

    /**
     * O tempo passa para a tela e para a saída, que pede som em blocos de [burst] milissegundos. A tela para por [stall] a cada
     * [every], como em um celular ocupado.
     */
    fun live(millis: Long, burst: Long = 20, stall: Long = 0, every: Long = 500): Sound {
        var owed = 0L
        val parts = (0 until millis / burst).map { i ->
            owed += burst
            if (i * burst % every >= stall) { pass(owed); owed = 0 }
            hub.engine.render((burst * Sound.RATE / 1000).toInt())
        }
        return Sound(parts.reduce { a, b -> a + b })
    }

    fun play(midi: Int, millis: Long, gap: Long = 50) {
        state.hand.press(1, midi, 0.8f)
        pass(millis - gap)
        state.hand.lift(1)
        pass(gap)
    }

    /** Para de gravar e espera a fita. */
    fun stop(): Draft {
        state.toggleRecording("Gravação")
        waitFor("a fita") { state.draft != null }
        return state.draft!!
    }

    /** Espera o que ainda soa acabar. */
    fun quiet() {
        hub.engine.render(Sound.RATE * 6)
    }

    @Composable
    fun Screen(onToCreate: (String) -> Unit = {}, onFactory: () -> Unit = {}) =
        NotesScreen(state, rememberNotesGlow(state), {}, onToCreate, onFactory, Modifier.fillMaxSize())
}

internal val samples = SampleSource { File("../../samples/src/main/assets/samples/$it").inputStream().buffered() }

internal fun lufs(raw: FloatArray): Float = LoudnessMeter().use { it.add(raw); it.read().integrated }

/** O que os testes medem em um som de dois canais intercalados, a 48 kHz. Tempos em segundos. */
internal class Sound(val raw: FloatArray) {
    val seconds = raw.size / 2.0 / RATE

    private fun middle(i: Int) = (raw[i * 2] + raw[i * 2 + 1]) / 2

    private fun span(from: Double, to: Double) = (from * RATE).toInt() to (minOf(to, seconds) * RATE).toInt()

    fun db(from: Double = 0.0, to: Double = seconds): Double {
        val (a, b) = span(from, to)
        var sum = 0.0
        for (i in a until b) sum += middle(i).toDouble().let { it * it }
        return 20 * log10(sqrt(sum / (b - a)) + 1e-9)
    }

    /** Amplitude em [hz], com janela, em dB. */
    fun tone(hz: Double, from: Double = 0.0, to: Double = seconds): Double {
        val (a, b) = span(from, to)
        val n = b - a
        var re = 0.0
        var im = 0.0
        for (i in 0 until n) {
            val w = 0.5 - 0.5 * cos(2 * PI * i / n)
            re += w * middle(a + i) * cos(2 * PI * hz * i / RATE)
            im += w * middle(a + i) * sin(2 * PI * hz * i / RATE)
        }
        return 20 * log10(sqrt(re * re + im * im) * 4 / n + 1e-9)
    }

    /** A altura mais forte perto de [near], como nota MIDI com fração. A busca vai um semitom e meio para cada lado. */
    fun pitch(near: Double, from: Double = 0.0, to: Double = seconds): Double {
        fun at(midi: Double) = tone(440 * Math.pow(2.0, (midi - 69) / 12), from, to)
        val coarse = (-30..30).map { near + it * 0.05 }.maxBy(::at)
        return (-10..10).map { coarse + it * 0.005 }.maxBy(::at)
    }

    /** O maior salto de volume entre dois pedaços vizinhos de 5 ms, em dB. Uma escadinha aparece aqui. */
    fun roughest(from: Double, to: Double): Double {
        val step = 0.005
        return generateSequence(from) { it + step }.takeWhile { it + 2 * step <= to }
            .maxOf { abs(db(it, it + step) - db(it + step, it + 2 * step)) }
    }

    companion object {
        const val RATE = 48_000
        fun midi(hz: Double) = 69 + 12 * log2(hz / 440)
    }
}
