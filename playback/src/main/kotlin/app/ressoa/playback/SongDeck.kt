package app.ressoa.playback

import app.ressoa.engine.ChannelControl
import app.ressoa.engine.CompiledSong
import app.ressoa.engine.SongCompiler
import app.ressoa.engine.SongPlayer
import app.ressoa.engine.SongPosition
import app.ressoa.engine.SongState
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.skins.Skin
import app.ressoa.theory.skins.SkinContext
import app.ressoa.theory.vary.Variation
import app.ressoa.theory.vary.vary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/**
 * Uma música na fila. [open] lê do disco, e só é chamada na hora de tocar. [level] diz quantos dB somar em cada roupagem para todas
 * soarem com a mesma força; nulo deixa o volume que a música traz.
 */
class Cue(
    val id: String,
    val title: String,
    val artist: String,
    val level: suspend (Skin) -> Float? = { null },
    val open: suspend () -> Song,
)

/** Uma música e quantos semitons acima ela vai soar: é o que decide quais gravações abrir. */
class Tuned(val song: Song, val transpose: Int)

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
    /** As notas de [song] como o motor as toca, já com suingue. */
    val compiled: CompiledSong? = null,
    val skin: Skin = Skin.INSTRUMENTS,
    val variation: Variation? = null,
    val silent: Set<Layer> = emptySet(),
    /** Faixas caladas uma a uma, pela posição em [original]. Só valem sem roupagem, porque ela troca as faixas. */
    val silentTracks: Set<Int> = emptySet(),
    val failed: Boolean = false,
    /** A música que não abriu e foi pulada para esta tocar. */
    val skipped: Cue? = null,
)

/**
 * O tocador de músicas em notas: fila, roupagem, variação, camadas e transporte.
 *
 * Cada área que toca músicas tem o seu, e o motor toca uma de cada vez: a música só entra nele quando mandam tocar. A que saiu guarda
 * o ponto, a velocidade, o tom e o trecho, e volta de onde estava.
 *
 * Trocar a roupagem ou a música editada continua do mesmo ponto. As funções são chamadas da thread principal.
 */
class SongDeck(
    private val hub: SoundHub,
    private val scope: CoroutineScope,
    /** Abre os instrumentos da música. A primeira nota espera por eles. */
    private val prepare: suspend (Tuned) -> Unit,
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

    private val _transport = MutableStateFlow(SongState())

    /** Velocidade, tom, trecho que se repete, seção e fase desta música, esteja ela no motor ou não. */
    val transport: StateFlow<SongState> = _transport.asStateFlow()

    override val speed: StateFlow<Double> = _transport.map { it.speed }.stateIn(scope, SharingStarted.Eagerly, 1.0)

    private val _place = MutableStateFlow(SongPosition())

    /** Onde esta música está. */
    val place: StateFlow<SongPosition> = _place.asStateFlow()

    private val _now = MutableStateFlow<NowPlaying?>(null)
    override val now: StateFlow<NowPlaying?> = _now.asStateFlow()

    /** Chamada quando uma música da fila começa a tocar, para as contas de "mais tocadas". */
    var onStarted: (Cue) -> Unit = {}

    private var loading: Job? = null
    private var tuning: Job? = null
    private var art: ByteArray? = null

    /** Para que lado a fila andou até a música atual. Zero quando a pessoa a escolheu. */
    private var heading = 0

    /** A música acabou de ser escolhida e ainda não ficou pronta. Trocar a roupa dela nesse meio-tempo recomeça a abertura do zero. */
    private var fresh = false

    /** A última que este tocador entregou ao motor. */
    private var given: Song? = null

    /** O motor está com a música deste tocador, e não com a de outro. */
    private val holds: Boolean get() = given.let { it != null && it === player.state.value.song }

    init {
        scope.launch {
            _playing.collectLatest { on ->
                // Depois da pausa ainda há o fim das notas para acompanhar.
                while (on || holds && player.state.value.phase.sounds) {
                    // Com a tela apagada basta saber quando a música acaba.
                    delay(if (hub.eco) 250 else 33)
                    if (holds) refresh()
                }
            }
        }
    }

    /** Põe [cues] na fila e abre a de número [index] no ponto [tick]. */
    fun open(cues: List<Cue>, index: Int, play: Boolean = true, tick: Double = 0.0) {
        queue.open(cues, index)
        heading = 0
        load(play, tick = tick)
    }

    /** Toca uma música que já está na memória, como a que acabou de ser composta. */
    fun open(song: Song, play: Boolean = true) = open(listOf(Cue(song.id, song.title, song.composer) { song }), 0, play)

    /**
     * A mesma música, mudada: a camada refeita, a nota movida no editor. Continua do ponto em que estava. Se o id for outro, é uma
     * cópia, e ela toma o lugar da primeira também na fila.
     */
    fun replace(song: Song) {
        renew(song)
        dressAgain()
    }

    /** As mesmas notas com outros volumes: soa na hora, sem trocar a música no motor. Só para músicas sem roupagem nem variação. */
    fun remix(song: Song) {
        val now = _state.value
        if (now.song == null || now.skin != Skin.INSTRUMENTS || now.variation != null) return replace(song)
        renew(song)
        // No meio de uma carga o motor ainda está com a música velha: os volumes novos entram junto com a nova, em [put].
        if (loading?.isActive == true) return
        _state.update { it.copy(song = song) }
        if (holds) applyGains(song)
    }

    /** O nome e a fila acompanham a versão nova. */
    private fun renew(song: Song) {
        val cue = Cue(song.id, song.title, song.composer) { song }
        queue.swap(cue)
        _state.update { it.copy(cue = cue, original = song) }
        _now.update { now -> now?.let { NowPlaying(song.title, song.composer, it.seconds, it.canSkip, it.cover) } }
    }

    override fun toggle() = if (_playing.value) hub.pause(this) else hub.play(this)

    fun setSkin(skin: Skin) {
        if (skin == _state.value.skin) return
        _state.update { it.copy(skin = skin) }
        dressAgain()
    }

    /** O ponto da caixinha mudou: vestida de Treme-caixa, a música leva o baixo para a oitava nova. */
    fun respot() {
        if (_state.value.skin == Skin.SPEAKER_SHAKER) dressAgain()
    }

    /** Recria a música com outro ritmo, modo ou enfeites. Nulo volta à original. */
    fun setVariation(variation: Variation?) {
        _state.update { it.copy(variation = variation) }
        dressAgain()
    }

    fun setLayer(layer: Layer, on: Boolean) {
        _state.update { it.copy(silent = if (on) it.silent - layer else it.silent + layer) }
        if (holds) applyLayers()
    }

    /** Cala as faixas [tracks] e nenhuma outra, para ouvir melhor as que ficam. */
    fun setSilentTracks(tracks: Set<Int>) {
        _state.update { it.copy(silentTracks = tracks) }
        if (holds) applyLayers()
    }

    /** Ouve um ajuste de faixa enquanto o dedo o arrasta, sem recomeçar as notas. Vale até o próximo [replace], que traz o definitivo. */
    fun tryTrack(track: Int, control: ChannelControl, value: Float) {
        if (holds && _state.value.skin == Skin.INSTRUMENTS) player.setTrack(track, control, value)
    }

    /** De 0,5 a 2, sem mudar o tom. */
    fun setSpeed(speed: Double) = change({ setSpeed(speed) }) { it.copy(speed = speed.coerceIn(0.5, 2.0)) }

    /** De -12 a 12 semitons. As gravações do tom novo abrem com a música andando: até lá, a mais próxima toca no lugar. */
    fun setTranspose(semitones: Int) {
        change({ setTranspose(semitones) }) { it.copy(transpose = semitones.coerceIn(-12, 12)) }
        tuning?.cancel()
        tuning = scope.launch {
            // Quem procura o tom passa por vários: só o que fica abre gravações.
            delay(TUNING_MILLIS)
            loading?.join()
            _state.value.song?.let { prepare(Tuned(it, _transport.value.transpose)) }
        }
    }

    /** Repete de [fromTick] até antes de [toTick]. */
    fun setLoop(fromTick: Int, toTick: Int) = change({ setLoop(fromTick, toTick) }) { it.copy(loop = fromTick until toTick) }

    fun clearLoop() = change({ clearLoop() }) { it.copy(loop = null) }

    /** Repete o compasso atual e os seguintes, [bars] no total; com 0, a música segue. Só com a música no motor. */
    fun repeat(bars: Int) {
        if (!holds) return
        player.repeat(bars)
        look()
    }

    /** Com a música andando, espera o compasso acabar. Parada, ela começa no próximo drop: a tecla faz o que diz. */
    fun jumpToDrop() {
        if (_playing.value) {
            if (holds) player.jumpToDrop()
            return
        }
        val drops = _state.value.song?.sections.orEmpty().filter { it.kind == SectionKind.DROP }.map { it.tick }
        val drop = drops.firstOrNull { it >= _place.value.tick } ?: drops.firstOrNull() ?: return
        repeat(0)
        if (_transport.value.loop?.contains(drop) == false) clearLoop()
        seekTick(drop.toDouble())
        hub.play(this)
    }

    private fun change(command: SongPlayer.() -> Unit, next: (SongState) -> SongState) {
        if (holds) {
            player.command()
            look()
        } else {
            _transport.update(next)
        }
    }

    override fun setOrder(order: PlayOrder) {
        queue.shuffle = order == PlayOrder.SHUFFLE
        _order.value = order
    }

    override fun next() = walk(1)

    /** Depois de alguns segundos, volta ao começo da mesma, como em qualquer tocador. */
    override fun previous() = if (position() > RESTART_AFTER_SECONDS || queue.size < 2) seekTick(0.0) else walk(-1)

    private fun walk(by: Int) {
        if (queue.step(by, around = true) == null) return
        heading = by
        load(_playing.value)
    }

    override fun seek(seconds: Double) {
        _state.value.song?.let { seekTick(TempoMap(it).tick(seconds.coerceAtLeast(0.0))) }
    }

    /** Vai para [tick], contado como em [DeckState.compiled]. */
    fun seekTick(tick: Double) {
        if (holds) {
            player.seek(tick)
            look()
        } else {
            _state.value.song?.let { _place.value = at(it, tick) }
        }
    }

    override fun position(): Double = _place.value.seconds

    override fun onPlay() {
        _playing.value = true
        // Ainda abrindo: começa sozinha quando ficar pronta.
        if (loading?.isActive == true) return
        // Depois de uma falha, tocar é tentar outra vez.
        if (_state.value.failed) return load(play = false)
        if (holds) player.play() else give()
    }

    override fun onPause() {
        _playing.value = false
        if (!holds) return
        player.pause()
        look()
    }

    private fun load(play: Boolean, skipped: Cue? = null, tick: Double = 0.0) {
        val cue = queue.current ?: return
        loading?.cancel()
        // A anterior se cala já: ouvir a música velha depois de tocar em outra parece defeito.
        if (holds) player.stop()
        given = null
        fresh = true
        _place.value = SongPosition(tick)
        _state.update { DeckState(cue, loading = true, skin = it.skin, skipped = skipped) }
        if (play) hub.play(this)
        loading = attempt(cue) {
            val original = withContext(Dispatchers.IO) { cue.open() }
            _state.update { it.copy(original = original) }
            put()
        }
    }

    /** Faz [work] com a música [cue]. Se não der, avisa na tela em vez de derrubar o app. */
    private fun attempt(cue: Cue, work: suspend () -> Unit): Job = scope.launch {
        try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(cue)
        }
    }

    /**
     * No meio da fila, avisa e segue para a próxima; no fim dela, ou na música que a pessoa acabou de escolher, para. A fila só anda para
     * um lado, então termina mesmo que nenhuma abra.
     */
    private fun fail(cue: Cue) {
        if (_playing.value && heading != 0 && queue.step(heading, around = false) != null) return load(play = true, skipped = cue)
        _state.update { it.copy(loading = false, failed = true) }
        hub.pause(this)
    }

    private fun dressAgain() {
        if (_state.value.original == null) return
        val cue = queue.current ?: return
        loading?.cancel()
        loading = attempt(cue) { put() }
    }

    /** Veste, compila e, se é a vez desta música, entrega ao motor. Só a entrega roda aqui na thread principal. */
    private suspend fun put() {
        val now = _state.value
        val original = now.original ?: return
        _state.update { it.copy(loading = true) }
        if (fresh) art = withContext(Dispatchers.Default) { cover(original) }
        val (dressed, compiled) = withContext(Dispatchers.Default) {
            val varied = now.variation?.let(original::vary) ?: original
            val song = now.skin.dress(varied, SkinContext(sweetSpot()))
            val measured = if (now.variation?.rewritesBacking == true) null else now.cue?.level?.invoke(now.skin)
            val level = measured ?: song.master.gainDb
            val leveled = song.copy(master = song.master.copy(gainDb = level))
            leveled to SongCompiler.compile(leveled)
        }
        prepare(Tuned(dressed, _transport.value.transpose))
        // O volume mexido durante a carga trocou a original por outra com as mesmas notas.
        val song = _state.value.original?.takeIf { it !== original }?.copy(master = dressed.master) ?: dressed
        val held = holds
        if (held) look()
        val tick = _place.value.tick
        val sameBars = song.lengthTicks == now.song?.lengthTicks
        _state.update { it.copy(song = song, compiled = compiled, loading = false, failed = false) }
        _transport.update { SongState(speed = it.speed, transpose = it.transpose, loop = it.loop.takeIf { sameBars }) }
        _place.value = at(song, tick)
        _now.value = NowPlaying(now.cue?.title ?: song.title, now.cue?.artist ?: song.composer, song.seconds, canSkip = queue.size > 1, art)
        if (held || _playing.value) give()
        if (fresh && _playing.value) now.cue?.let(onStarted)
        fresh = false
    }

    /** Põe a música no motor do jeito que ela estava. */
    private fun give() {
        val state = _state.value
        val song = state.song ?: return
        val was = _transport.value
        val tick = _place.value.tick
        player.load(song, state.compiled, owner = this)
        given = song
        applyGains(song)
        player.setSpeed(was.speed)
        player.setTranspose(was.transpose)
        applyLayers()
        if (tick > 0) player.seek(tick)
        was.loop?.let { player.setLoop(it.first, it.last + 1) }
        if (_playing.value) player.play()
        look()
    }

    /** Copia para cá o que o motor diz desta música. */
    private fun look() {
        _transport.value = player.state.value
        _place.value = player.position.value
    }

    private fun at(song: Song, tick: Double): SongPosition {
        val map = TempoMap(song)
        val inside = tick.coerceIn(0.0, song.lengthTicks.toDouble())
        return SongPosition(inside, map.seconds(inside), map.bpm(inside.toInt()) * _transport.value.speed)
    }

    /** O que foi compilado guarda os volumes de antes de [remix]. */
    private fun applyGains(song: Song) =
        song.tracks.forEachIndexed { i, track -> player.setTrack(i, ChannelControl.GAIN_DB, track.sound.gainDb) }

    private fun applyLayers() {
        val state = _state.value
        val alone = if (state.skin == Skin.INSTRUMENTS) state.silentTracks else emptySet()
        state.song?.tracks?.forEachIndexed { i, track -> player.setTrackOn(i, i !in alone && Layer.of(track.role) !in state.silent) }
    }

    private fun refresh() {
        player.refresh(hub.audibleFrame(System.nanoTime()))
        look()
        if (!player.state.value.ended || !_playing.value || loading?.isActive == true) return
        when {
            // Pelo hub, como a troca de música: é nesta virada que a saída muda para a que gasta menos.
            _order.value == PlayOrder.SAME -> hub.play(this)
            queue.size > 1 && queue.step(1, around = false) != null -> {
                heading = 1
                load(play = true)
            }
            else -> hub.pause(this)
        }
    }

    private companion object {
        const val RESTART_AFTER_SECONDS = 4.0
        const val TUNING_MILLIS = 250L
    }
}
