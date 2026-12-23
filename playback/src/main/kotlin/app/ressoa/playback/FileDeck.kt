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
    /** O motivo da falha: o arquivo abriu, mas não há som dentro dele. */
    val empty: Boolean = false,
    /** O arquivo que não abriu e foi pulado para este tocar. */
    val skipped: PhoneCue? = null,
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

    /** Para que lado a fila andou até o arquivo atual. Zero quando a pessoa o escolheu na lista. */
    private var heading = 0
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
        heading = 0
        load(play)
    }

    override fun toggle() = if (_playing.value) hub.pause(this) else hub.play(this)

    override fun setOrder(order: PlayOrder) {
        queue.shuffle = order == PlayOrder.SHUFFLE
        _order.value = order
    }

    override fun next() = walk(1)

    override fun previous() = if (position() > 4 || queue.size < 2) seek(0.0) else walk(-1)

    private fun walk(by: Int) {
        if (queue.step(by, around = true) == null) return
        heading = by
        load(_playing.value)
    }

    override fun seek(seconds: Double) {
        landing = seconds
        _state.update { it.copy(seconds = seconds) }
        decoder?.seek(seconds)
    }

    override fun position(): Double = _state.value.seconds

    override fun onPlay() {
        _playing.value = true
        // Depois de uma falha, tocar é tentar outra vez: o arquivo pode ter voltado, como o de um cartão recolocado.
        if (_state.value.failed) return load(play = false)
        val ready = feed ?: return
        if (ready.ended) seek(0.0)
        ready.playing = true
    }

    override fun onPause() {
        _playing.value = false
        feed?.playing = false
    }

    private fun load(play: Boolean, skipped: PhoneCue? = null) {
        val cue = queue.current ?: return
        decoding?.cancel()
        decoder = null
        feed?.playing = false
        landing = null
        _state.value = FileDeckState(cue, loading = true, skipped = skipped)
        _now.value = NowPlaying(cue.title, cue.artist, cue.seconds, canSkip = queue.size > 1)
        if (play) hub.play(this)
        decoding = scope.launch {
            // Um arquivo lento pode só largar o decodificador depois de outro já estar tocando: cada carga fecha a própria fila.
            var own: PcmFeed? = null
            try {
                // O volume vem da medida do arquivo inteiro. Em um muito longo ela demora, e a música não espera por isso.
                val sketch = withTimeoutOrNull(1_500) { phone.sketch(cue.uri) }
                val next = FileDecoder(app, Uri.parse(cue.uri), sketch?.gain ?: FileSketch.UNKNOWN_GAIN)
                decoder = next
                landing?.let(next::seek)
                next.run { ready ->
                    own = ready
                    scope.launch { if (decoder === next) start(ready) }.join()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(cue, empty = e is EmptyFileException, started = own != null)
            } finally {
                if (own != null && feed === own) {
                    hub.engine.attach(null)
                    feed = null
                }
                own?.close()
            }
        }
    }

    /**
     * No meio da fila, avisa e segue para o próximo; no fim dela, ou no arquivo que a pessoa acabou de escolher, para e mostra o motivo.
     * A fila só anda para um lado, então termina mesmo que nenhum abra.
     */
    private fun fail(cue: PhoneCue, empty: Boolean, started: Boolean) {
        if (started && heading == 0) heading = 1
        if (_playing.value && heading != 0 && queue.step(heading, around = false) != null) return load(play = true, skipped = cue)
        _state.update { it.copy(loading = false, failed = true, empty = empty) }
        hub.pause(this)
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
                queue.size > 1 && queue.step(1, around = false) != null -> {
                    heading = 1
                    load(play = true)
                }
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
