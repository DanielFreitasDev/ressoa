package app.ressoa.playback

import app.ressoa.engine.SongCompiler
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.skins.Skin
import app.ressoa.theory.skins.SkinContext
import app.ressoa.theory.vary.Variation
import app.ressoa.theory.vary.vary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/** Uma música na fila. [open] lê do disco, e só é chamada na hora de tocar. */
class Cue(val id: String, val title: String, val artist: String, val open: suspend () -> Song)

/** As camadas que a pessoa liga, desliga e trava. Cada uma junta as faixas com o mesmo papel no ouvido. */
enum class Layer(val roles: Set<Role>) {
    MELODY(setOf(Role.MELODY)),
    CHORDS(setOf(Role.HARMONY, Role.PAD)),
    BASS(setOf(Role.BASS, Role.SUB)),
    DRUMS(setOf(Role.DRUMS)),
    EXTRAS(setOf(Role.COUNTER, Role.ARPEGGIO, Role.EFFECTS)),
    ;

    fun isIn(song: Song): Boolean = song.tracks.any { it.role in roles }

    companion object {
        fun of(role: Role): Layer = entries.first { role in it.roles }
    }
}

data class DeckState(
    val cue: Cue? = null,
    /** Lendo do disco ou abrindo os instrumentos. */
    val loading: Boolean = false,
    /** Como veio do disco. */
    val original: Song? = null,
    /** Como está tocando, já com a variação e a roupagem. */
    val song: Song? = null,
    val skin: Skin = Skin.INSTRUMENTS,
    val variation: Variation? = null,
    val silent: Set<Layer> = emptySet(),
    val failed: Boolean = false,
)

/**
 * O tocador de músicas em notas: fila, roupagem, variação e camadas. Quem mexe no transporte da música (velocidade, tom, trecho)
 * fala direto com `engine.song`.
 *
 * Trocar a roupagem ou a música editada continua do mesmo ponto. As funções são chamadas da thread principal.
 */
class SongDeck(
    private val hub: SoundHub,
    private val scope: CoroutineScope,
    /** Abre os instrumentos da música. A primeira nota espera por eles. */
    private val prepare: suspend (Song) -> Unit,
    private val sweetSpot: () -> Double,
    /** A capa que a tela bloqueada mostra. */
    private val cover: (Song) -> ByteArray? = { null },
) : Deck {
    private val player = hub.engine.song
    private val queue = PlayQueue<Cue>()

    private val _order = MutableStateFlow(PlayOrder.LIST)
    override val order: StateFlow<PlayOrder> = _order.asStateFlow()

    private val _state = MutableStateFlow(DeckState())
    val state: StateFlow<DeckState> = _state.asStateFlow()

    private val _playing = MutableStateFlow(false)
    override val playing: StateFlow<Boolean> = _playing.asStateFlow()

    private val _now = MutableStateFlow<NowPlaying?>(null)
    override val now: StateFlow<NowPlaying?> = _now.asStateFlow()

    /** Chamada quando uma música da fila começa a tocar, para as contas de "mais tocadas". */
    var onStarted: (Cue) -> Unit = {}

    private var loading: Job? = null
    private var art: ByteArray? = null

    init {
        scope.launch {
            while (true) {
                val busy = _playing.value || player.state.value.phase.sounds
                if (busy) refresh()
                // Com a tela apagada basta saber quando a música acaba.
                delay(if (!busy || hub.eco) 250 else 33)
            }
        }
    }

    /** Põe [cues] na fila e abre a de número [index]. */
    fun open(cues: List<Cue>, index: Int, play: Boolean = true) {
        queue.open(cues, index)
        load(play)
    }

    /** Toca uma música que já está na memória, como a que acabou de ser composta. */
    fun open(song: Song, play: Boolean = true) = open(listOf(Cue(song.id, song.title, song.composer) { song }), 0, play)

    /** A mesma música, mudada: a camada refeita, a nota movida no editor. Continua do ponto em que estava. */
    fun replace(song: Song) {
        _state.update { it.copy(original = song) }
        dressAgain()
    }

    override fun toggle() = if (_playing.value) hub.pause(this) else hub.play(this)

    fun setSkin(skin: Skin) {
        if (skin == _state.value.skin) return
        _state.update { it.copy(skin = skin) }
        dressAgain()
    }

    /** Recria a música com outro ritmo, modo ou enfeites. Nulo volta à original. */
    fun setVariation(variation: Variation?) {
        _state.update { it.copy(variation = variation) }
        dressAgain()
    }

    fun setLayer(layer: Layer, on: Boolean) {
        _state.update { it.copy(silent = if (on) it.silent - layer else it.silent + layer) }
        applyLayers()
    }

    override fun setOrder(order: PlayOrder) {
        queue.shuffle = order == PlayOrder.SHUFFLE
        _order.value = order
    }

    override fun next() {
        if (queue.step(1, around = true) != null) load(_playing.value)
    }

    /** Depois de alguns segundos, volta ao começo da mesma, como em qualquer tocador. */
    override fun previous() {
        if (position() > RESTART_AFTER_SECONDS || queue.size < 2) player.seek(0.0) else if (queue.step(-1, around = true) != null) load(_playing.value)
    }

    override fun seek(seconds: Double) = player.seekSeconds(seconds)

    override fun position(): Double = player.position.value.seconds

    override fun onPlay() {
        _playing.value = true
        // Ainda abrindo: começa sozinha quando ficar pronta.
        if (loading?.isActive != true) player.play()
    }

    override fun onPause() {
        _playing.value = false
        player.pause()
    }

    private fun load(play: Boolean) {
        val cue = queue.current ?: return
        loading?.cancel()
        // A anterior se cala já: ouvir a música velha depois de tocar em outra parece defeito.
        player.stop()
        _state.update { DeckState(cue, loading = true, skin = it.skin) }
        if (play) hub.play(this)
        loading = scope.launch {
            try {
                val original = withContext(Dispatchers.IO) { cue.open() }
                _state.update { it.copy(original = original) }
                art = withContext(Dispatchers.Default) { cover(original) }
                put(keepPlace = false)
                if (_playing.value) onStarted(cue)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = true) }
                hub.pause(this@SongDeck)
            }
        }
    }

    private fun dressAgain() {
        if (_state.value.original == null) return
        loading?.cancel()
        loading = scope.launch { put(keepPlace = true) }
    }

    /** Veste, compila e entrega ao motor. Só a entrega roda aqui na thread principal. */
    private suspend fun put(keepPlace: Boolean) {
        val now = _state.value
        val original = now.original ?: return
        _state.update { it.copy(loading = true) }
        val (song, compiled) = withContext(Dispatchers.Default) {
            val varied = now.variation?.let(original::vary) ?: original
            val dressed = now.skin.dress(varied, SkinContext(sweetSpot()))
            dressed to SongCompiler.compile(dressed)
        }
        prepare(song)
        val tick = if (keepPlace) player.position.value.tick else 0.0
        val loop = player.state.value.loop.takeIf { keepPlace && song.lengthTicks == now.song?.lengthTicks }
        player.load(song, compiled)
        _state.update { it.copy(song = song, loading = false, failed = false) }
        _now.value = NowPlaying(now.cue?.title ?: song.title, now.cue?.artist ?: song.composer, song.seconds, canSkip = queue.size > 1, art)
        applyLayers()
        if (tick > 0) player.seek(tick)
        if (loop != null) player.setLoop(loop.first, loop.last + 1)
        if (_playing.value) player.play()
    }

    private fun applyLayers() {
        val state = _state.value
        state.song?.tracks?.forEachIndexed { i, track -> player.setTrackOn(i, Layer.of(track.role) !in state.silent) }
    }

    private fun refresh() {
        player.refresh(hub.audibleFrame(System.nanoTime()))
        if (!player.state.value.ended || !_playing.value || loading?.isActive == true) return
        when {
            _order.value == PlayOrder.SAME -> player.play()
            queue.size > 1 && queue.step(1, around = false) != null -> load(play = true)
            else -> hub.pause(this)
        }
    }

    private companion object {
        const val RESTART_AFTER_SECONDS = 4.0
    }
}
