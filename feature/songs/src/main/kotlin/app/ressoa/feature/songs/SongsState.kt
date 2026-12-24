package app.ressoa.feature.songs

import android.net.Uri
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ressoa.data.CatalogMark
import app.ressoa.data.PhoneFile
import app.ressoa.data.RessoaData
import app.ressoa.data.SongOrigin
import app.ressoa.data.SongStand
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.OutputParam
import app.ressoa.playback.Cue
import app.ressoa.playback.Deck
import app.ressoa.playback.FileDeck
import app.ressoa.playback.FileSketch
import app.ressoa.playback.Layer
import app.ressoa.playback.PhoneAudio
import app.ressoa.playback.PhoneCue
import app.ressoa.playback.PlayOrder
import app.ressoa.playback.SongDeck
import app.ressoa.playback.SoundHub
import app.ressoa.playback.SoundSource
import app.ressoa.songs.CatalogSong
import app.ressoa.songs.CatalogTone
import app.ressoa.songs.SongCatalog
import app.ressoa.songs.SongCategory
import app.ressoa.songs.ToneCatalog
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** As abas da lista. */
enum class Shelf(internal val categories: Set<SongCategory> = emptySet()) {
    FAVORITES,
    CLASSICAL(setOf(SongCategory.CLASSICAL)),
    CHRISTMAS(setOf(SongCategory.CHRISTMAS)),
    BRAZIL(setOf(SongCategory.CHILDREN, SongCategory.BRAZIL)),
    WORLD(setOf(SongCategory.WORLD_CHILDREN, SongCategory.WORLD)),
    ELECTRONIC(setOf(SongCategory.ELECTRONIC)),
    TONES,
    PHONE,
}

/** As abas do tocador. */
enum class PlayerPanel { LIVE, SKIN, VARY, LAYERS, TEMPO, ALONG, ABOUT }

/** O que a área Músicas mostra e lembra enquanto o app vive. */
@Stable
class SongsState(
    private val hub: SoundHub, val deck: SongDeck, val files: FileDeck, private val catalog: SongCatalog, private val data: RessoaData,
    private val audio: PhoneAudio, private val scope: CoroutineScope,
    /** Os toques têm um tocador só deles: ouvir um não veste a roupagem da música aberta nem a tira do lugar. */
    val toneDeck: SongDeck, private val toneCatalog: ToneCatalog,
    /** Onde a caixinha em uso mais treme, em Hz. */
    shakeHz: StateFlow<Double>,
) {
    /** Vazia até o catálogo ser lido, um instante depois de o app abrir. */
    var songs by mutableStateOf<List<CatalogSong>>(emptyList())
        private set

    internal var tones by mutableStateOf<List<CatalogTone>>(emptyList())
        private set

    private val marks: StateFlow<Map<String, CatalogMark>> = data.catalog.observe().stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Ids das favoritas. */
    val favorites: StateFlow<Set<String>> =
        marks.map { all -> all.values.filter { it.favorite }.map { it.songId }.toSet() }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    var shelf by mutableStateOf(Shelf.CLASSICAL)

    /** Onde cada aba parou de rolar. Fica aqui para sobreviver ao abrir e fechar do tocador. */
    internal val scroll = (Shelf.entries - Shelf.TONES).associateWith { LazyGridState() }
    internal val toneScroll = LazyStaggeredGridState()

    /** O tocador tomou o lugar da lista. */
    var open by mutableStateOf(false)

    /** O último que tocou, músicas em notas ou arquivos do celular: é ele que o tocador mostra. */
    var front: Deck by mutableStateOf(deck)
        private set

    /** Os arquivos escolhidos no celular. */
    val phone: StateFlow<List<PhoneFile>> = data.phoneFiles.observe().stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Quantos arquivos da última escolha o Android não soube abrir. */
    var refused by mutableIntStateOf(0)
        private set

    /** O grave do arquivo cresce em volta do ponto da caixinha. */
    var shaking by mutableStateOf(false)
        private set
    var panel by mutableStateOf(PlayerPanel.SKIN)

    /** Quando o som vai sumir sozinho, no relógio de `SystemClock.elapsedRealtime`. */
    val sleepAt: StateFlow<Long?> get() = hub.sleepAt

    private val live = mutableStateMapOf<OutputParam, Float>()

    /** De quem é a posição do filtro. Ele é um gesto daquela música, e a seguinte começa aberta. */
    private var filtered: String? = null

    /** A aba de onde a fila saiu. */
    private var queued = Shelf.CLASSICAL
    private var recalling: Job? = null

    init {
        scope.launch { songs = catalog.songs() }
        scope.launch { tones = toneCatalog.tones() }
        // A aba volta já na abertura do app, para não trocar à vista da pessoa. A música espera por [recall].
        scope.launch { shelfNamed(data.preferences.settings.first().songStand.shelf)?.let { if (shelf == Shelf.CLASSICAL) shelf = it } }
        scope.launch {
            combine(hub.current, deck.state, files.state) { source, song, file ->
                source to if (source === files) file.cue?.uri else song.cue?.id
            }.distinctUntilChanged().collect { (source, id) -> onStage(source, id) }
        }
        scope.launch {
            shakeHz.collect {
                hub.engine.setOutput(OutputParam.SHAKE_HZ, it.toFloat())
                deck.respot()
            }
        }
        // Com a tela apagada o Android encerra o app sem aviso: cada troca de música e cada pausa ficam guardadas.
        scope.launch {
            combine(deck.playing, files.playing, deck.state.map { it.cue?.id }, files.state.map { it.cue?.uri }) { a, b, song, file ->
                listOf(a, b, song, file)
            }.distinctUntilChanged().drop(1).collect { flush() }
        }
        // Tirar um arquivo da lista o tira também da fila que está tocando.
        scope.launch { phone.collect { list -> files.renew(list.map { it.cue() }) } }
        deck.onStarted = { cue -> if (find(cue.id) != null) scope.launch { data.catalog.recordPlay(cue.id) } }
    }

    /** Guarda o que está aberto e em que ponto, para [recall]. */
    fun flush() {
        val now = stand() ?: return
        scope.launch { data.preferences.update { it.copy(songStand = now) } }
    }

    private fun stand(): SongStand? {
        val notes = deck.state.value
        val transport = deck.transport.value
        val base = SongStand(order = front.order.value.name, skin = notes.skin, speed = transport.speed, transpose = transport.transpose)
        val file = files.state.value.cue
        // O que já acabou volta do começo.
        if (front === files && file != null) {
            return base.copy(shelf = Shelf.PHONE.name, song = file.uri, place = files.position().takeIf { it < file.seconds - 1 } ?: 0.0)
        }
        val id = notes.cue?.id ?: return null
        val end = notes.song?.lengthTicks ?: Int.MAX_VALUE
        return base.copy(shelf = queued.name, song = id, place = deck.place.value.tick.takeIf { it < end } ?: 0.0)
    }

    /**
     * Devolve ao tocador a música da última vez, parada onde estava. Roda uma vez só, quando a área aparece ou quando o botão da caixinha
     * pede: a abertura do app não espera por ela.
     */
    fun recall(english: Boolean): Job = recalling ?: scope.launch { bring(english) }.also { recalling = it }

    private suspend fun bring(english: Boolean) {
        val last = data.preferences.settings.first().songStand
        val id = last.song ?: return
        val from = shelfNamed(last.shelf) ?: return
        val order = PlayOrder.entries.firstOrNull { it.name == last.order } ?: PlayOrder.LIST
        val list = data.phoneFiles.observe().first().map { it.cue() }
        val favorites = data.catalog.observe().first().values.filter { it.favorite }.map { it.songId }.toSet()
        songs = catalog.songs()
        // Enquanto o disco respondia, a pessoa pode ter escolhido outra.
        if (deck.state.value.cue != null || files.state.value.cue != null) return
        deck.setSkin(last.skin)
        deck.setSpeed(last.speed)
        deck.setTranspose(last.transpose)
        if (from == Shelf.PHONE) {
            val index = list.indexOfFirst { it.uri == id }
            if (index < 0) return
            front = files
            files.setOrder(order)
            files.open(list, index, play = false, seconds = last.place)
        } else {
            // Uma favorita desmarcada saiu da aba dela, mas continua na da categoria.
            queued = (listOf(from) + Shelf.entries).firstOrNull { shelf -> on(shelf, favorites).any { it.id == id } } ?: return
            val shelf = on(queued, favorites)
            deck.setOrder(order)
            deck.open(shelf.map { it.cue(english) }, shelf.indexOfFirst { it.id == id }, play = false, tick = last.place)
        }
        hub.offer(front)
    }

    /** Continua a música da última vez, a pedido do botão da caixinha com o app já encerrado. Conta em [done] se algo ficou tocando. */
    fun resume(english: Boolean, done: (playing: Boolean) -> Unit) {
        scope.launch {
            recall(english).join()
            if (deck.state.value.cue != null || files.state.value.cue != null) hub.play(front)
            done(front.playing.value)
        }
    }

    private fun shelfNamed(name: String): Shelf? = Shelf.entries.firstOrNull { it.name == name }

    /** [source] é um dos dois tocadores desta área. */
    fun owns(source: SoundSource?): Boolean = source === deck || source === files

    /**
     * Os controles ao vivo mexem na saída inteira. Fora das faixas que têm a mesa, como em uma frequência ou em uma valsa que vem
     * depois na fila, eles saem de cena: um grave cortado sem o botão à vista pareceria defeito.
     */
    private fun onStage(source: SoundSource?, id: String?) {
        if (source === deck) front = deck
        if (source === files) front = files
        if (owns(source) && id != filtered) {
            filtered = id
            live[OutputParam.DJ_FILTER] = 0f
        }
        val table = source === files || source === deck && hasLive(id)
        LIVE.forEach { hub.engine.setOutput(it, if (table) live(it) else 0f) }
        hub.engine.setOutput(OutputParam.SHAKE_DB, if (source === files && shaking) SHAKE_DB else 0f)
    }

    /** A música [id] tem a mesa ao vivo. */
    internal fun hasLive(id: String?): Boolean = find(id)?.category == SongCategory.ELECTRONIC

    fun find(id: String?): CatalogSong? = songs.firstOrNull { it.id == id }

    fun on(shelf: Shelf, favorites: Set<String>): List<CatalogSong> =
        if (shelf == Shelf.FAVORITES) songs.filter { it.id in favorites } else songs.filter { it.category in shelf.categories }

    /** A aba [shelf] tem o que mostrar. A dos arquivos do celular aparece vazia, porque é nela que eles se escolhem. */
    internal fun shows(shelf: Shelf, favorites: Set<String>): Boolean = when (shelf) {
        Shelf.PHONE -> true
        Shelf.TONES -> tones.isNotEmpty()
        else -> on(shelf, favorites).isNotEmpty()
    }

    /** Toca [tone] uma vez. Tocar no que já soa o para. */
    internal fun hear(tone: CatalogTone, english: Boolean) {
        val now = toneDeck.state.value
        if (now.cue?.id == tone.id && !now.failed) return toneDeck.toggle()
        toneDeck.open(listOf(Cue(tone.id, tone.title.get(english), "Ressoa") { load(tone, english) }), 0)
    }

    internal suspend fun load(tone: CatalogTone, english: Boolean): Song = toneCatalog.load(tone.id).copy(title = tone.title.get(english))

    /** Toca [list] a partir de [index] e abre o tocador. Tocar na que já está aberta só volta para o tocador. */
    fun play(list: List<CatalogSong>, index: Int, english: Boolean) {
        val now = deck.state.value
        if (now.cue?.id != list[index].id || now.failed) {
            queued = shelf
            deck.open(list.map { it.cue(english) }, index)
        } else if (!deck.playing.value) {
            deck.toggle()
        }
        open = true
    }

    /** Toca o arquivo [index] da lista e abre o tocador. */
    fun play(file: PhoneFile) {
        val list = phone.value
        val now = files.state.value
        if (now.cue?.uri != file.uri || now.failed) {
            files.open(list.map { it.cue() }, list.indexOf(file))
        } else if (!files.playing.value) {
            files.toggle()
        }
        open = true
    }

    /** Guarda na lista os arquivos que vieram do seletor do Android. Já mede o volume de cada um, para o primeiro toque não esperar. */
    fun add(uris: List<Uri>) {
        refused = 0
        scope.launch {
            for (uri in uris) {
                val cue = audio.admit(uri)
                if (cue == null) refused++ else data.phoneFiles.add(cue.uri, cue.title, cue.artist, (cue.seconds * 1000).toLong())
            }
            for (uri in uris) audio.sketch(uri.toString())
        }
    }

    /** Tira da lista. O arquivo continua no celular. */
    fun remove(file: PhoneFile) {
        scope.launch {
            data.phoneFiles.remove(file.uri)
            audio.drop(file.uri)
        }
    }

    private fun PhoneFile.cue() = PhoneCue(uri, title, artist, durationMs / 1000.0)

    private fun CatalogSong.cue(english: Boolean) =
        Cue(id, title.get(english), composer.get(english), { catalog.level(id, it) }) { catalog.load(id) }

    suspend fun sketch(uri: String): FileSketch? = audio.sketch(uri)

    fun shake(on: Boolean) {
        shaking = on
        hub.engine.setOutput(OutputParam.SHAKE_DB, if (on) SHAKE_DB else 0f)
    }

    fun toggleFavorite(id: String) {
        val on = id !in favorites.value
        scope.launch { data.catalog.setFavorite(id, on) }
    }

    fun sleepIn(minutes: Int?) = hub.sleepIn(minutes)

    /** Grave e agudo em dB; o filtro vai de -1 a 1. */
    internal fun live(param: OutputParam): Float = live[param] ?: 0f

    /** Quantos controles ao vivo estão fora do meio. */
    internal val liveChanges: Int get() = LIVE.count { live(it) != 0f }

    internal fun setLive(param: OutputParam, value: Float) {
        live[param] = value
        hub.engine.setOutput(param, value)
    }

    /** A música aberta como se ouve, com a roupagem e a variação e sem as camadas caladas. */
    internal fun heard(title: String): Song? {
        val now = deck.state.value
        val song = now.song ?: return null
        return song.copy(title = title, tracks = song.tracks.filter { Layer.of(it.role) !in now.silent }.ifEmpty { song.tracks })
    }

    /** Guarda em Minhas músicas a música como está tocando, com a variação e a roupagem. */
    fun keep(title: String, done: () -> Unit) {
        val state = deck.state.value
        val song = state.song ?: return
        scope.launch {
            data.songs.save(song.copy(id = UUID.randomUUID().toString(), title = title), SongOrigin.VARIATION, state.cue?.id)
            done()
        }
    }

    /** Uma tecla do Tocar junto, com o instrumento da melodia. */
    fun press(pitch: Int, velocity: Float): Int {
        deck.state.value.song?.let { hub.bank.assign(hub.engine, LiveNotes.FIRST_CHANNEL, Role.MELODY, melodyTimbre(it)) }
        return hub.note(pitch.toFloat(), velocity)
    }

    fun release(note: Int) = hub.engine.live.release(note)

    /**
     * Roda enquanto o piano do Tocar junto está à vista: a saída responde na hora, e as teclas que a melodia não usa também têm as
     * gravações delas.
     */
    suspend fun keepKeysReady(song: Song) {
        val timbre = melodyTimbre(song)
        hub.warmUp()
        try {
            withContext(Dispatchers.IO) { hub.bank.prepare(timbre) { isActive } }
            awaitCancellation()
        } finally {
            hub.coolDown()
        }
    }

    private fun melodyTimbre(song: Song) = (song.track(Role.MELODY) ?: song.tracks.first { it.role != Role.DRUMS }).timbre

    private companion object {
        /** Com o arquivo em -14 LUFS, é o quanto cabe antes de o limitador começar a baixar a música a cada bumbo. */
        const val SHAKE_DB = 8f
        val LIVE = listOf(OutputParam.BASS_DB, OutputParam.TREBLE_DB, OutputParam.DJ_FILTER)
    }
}
