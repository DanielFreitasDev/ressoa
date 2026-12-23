package app.ressoa.playback

import android.content.Context
import android.net.Uri
import app.ressoa.engine.PcmFeed
import app.ressoa.engine.SongField
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs

/** Um arquivo de áudio do celular na fila. */
data class PhoneCue(val uri: String, val title: String, val artist: String, val seconds: Double)

data class FileDeckState(
    val cue: PhoneCue? = null, val loading: Boolean = false, val seconds: Double = 0.0,
    /** O arquivo não abriu: sumiu do celular, ou não é um formato que o Android conheça. */
    val failed: Boolean = false,
)

/** Toca arquivos do celular pelo motor do app: os efeitos enxergam o som, e os controles ao vivo valem para ele. */
class FileDeck(context: Context, private val hub: SoundHub, private val scope: CoroutineScope, private val phone: PhoneAudio) : Deck {
    private val app = context.applicationContext
    private val queue = PlayQueue<PhoneCue>()

    private val _order = MutableStateFlow(PlayOrder.LIST)
    override val order: StateFlow<PlayOrder> = _order.asStateFlow()
    private var decoding: Job? = null
    private var decoder: FileDecoder? = null
    private var feed: PcmFeed? = null

    /** Para onde a agulha acabou de ser levada, até o som chegar lá. */
    private var landing: Double? = null
    private val heard = DoubleArray(SongField.COUNT)

    private val _state = MutableStateFlow(FileDeckState())
    val state: StateFlow<FileDeckState> = _state.asStateFlow()

    private val _playing = MutableStateFlow(false)
    override val playing: StateFlow<Boolean> = _playing.asStateFlow()

    private val _now = MutableStateFlow<NowPlaying?>(null)
    override val now: StateFlow<NowPlaying?> = _now.asStateFlow()

    init {
        scope.launch {
            while (true) {
                if (_playing.value) refresh()
                delay(if (!_playing.value || hub.eco) 250 else 33)
            }
        }
    }

    fun open(cues: List<PhoneCue>, index: Int, play: Boolean = true) {
        queue.open(cues, index)
        load(play)
    }

    override fun toggle() = if (_playing.value) hub.pause(this) else hub.play(this)

    override fun setOrder(order: PlayOrder) {
        queue.shuffle = order == PlayOrder.SHUFFLE
        _order.value = order
    }

    override fun next() {
        if (queue.step(1, around = true) != null) load(_playing.value)
    }

    override fun previous() {
        if (position() > 4 || queue.size < 2) seek(0.0) else if (queue.step(-1, around = true) != null) load(_playing.value)
    }

    override fun seek(seconds: Double) {
        landing = seconds
        _state.update { it.copy(seconds = seconds) }
        decoder?.seek(seconds)
    }

    override fun position(): Double = _state.value.seconds

    override fun onPlay() {
        _playing.value = true
        val ready = feed ?: return
        if (ready.ended) seek(0.0)
        ready.playing = true
    }

    override fun onPause() {
        _playing.value = false
        feed?.playing = false
    }

    private fun load(play: Boolean) {
        val cue = queue.current ?: return
        val before = decoding
        feed?.playing = false
        landing = null
        _state.value = FileDeckState(cue, loading = true)
        _now.value = NowPlaying(cue.title, cue.artist, cue.seconds, canSkip = queue.size > 1)
        if (play) hub.play(this)
        decoding = scope.launch {
            before?.cancel()
            before?.join()
            try {
                // O volume vem da medida do arquivo inteiro. Em um muito longo ela demora, e a música não espera por isso.
                val sketch = withTimeoutOrNull(1_500) { phone.sketch(cue.uri) }
                val next = FileDecoder(app, Uri.parse(cue.uri), sketch?.gain ?: FileSketch.UNKNOWN_GAIN)
                decoder = next
                next.run { ready ->
                    scope.launch { start(ready) }.join()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = true) }
                hub.pause(this@FileDeck)
            } finally {
                hub.engine.attach(null)
                feed?.close()
                feed = null
            }
        }
    }

    private fun start(ready: PcmFeed) {
        feed = ready
        hub.engine.attach(ready)
        ready.playing = _playing.value
        _state.update { it.copy(loading = false) }
    }

    private fun refresh() {
        val feed = feed ?: return
        if (feed.ended && landing == null) {
            when {
                _order.value == PlayOrder.SAME -> seek(0.0)
                queue.size > 1 && queue.step(1, around = false) != null -> load(play = true)
                else -> hub.pause(this)
            }
            return
        }
        if (!hub.engine.songState(hub.audibleFrame(System.nanoTime()), heard)) return
        val seconds = heard[SongField.FILE_FRAME] / feed.rate
        // Enquanto o som não chega ao ponto pedido, a agulha fica onde o dedo a deixou.
        val target = landing
        if (target != null && abs(seconds - target) > 1.5) return
        landing = null
        _state.update { it.copy(seconds = seconds) }
    }
}
