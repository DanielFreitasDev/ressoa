package app.ressoa.feature.create

import android.util.Log
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ressoa.data.Bench
import app.ressoa.data.Recipe
import app.ressoa.data.RessoaData
import app.ressoa.data.SongInfo
import app.ressoa.data.SongOrigin
import app.ressoa.data.UserTimbre
import app.ressoa.design.Outline
import app.ressoa.playback.Layer
import app.ressoa.playback.SongDeck
import app.ressoa.playback.SoundHub
import app.ressoa.playback.SoundSource
import app.ressoa.sound.ui.TimbreTaste
import app.ressoa.sound.ui.UserSounds
import app.ressoa.theory.Song
import app.ressoa.theory.compose.Composer
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.NoMelody
import app.ressoa.theory.compose.Style
import app.ressoa.theory.compose.Styles
import app.ressoa.theory.mix.recast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random

enum class CreatePanel { COMPOSE, LAYERS, LIBRARY }

/** O que o app está escrevendo agora. */
enum class Writing { SONG, LAYERS, SIMILAR }

/** O que a área Criar mostra e lembra enquanto o app vive. [deck] toca a música em que a pessoa trabalha, aqui e no editor. */
@Stable
class CreateState(
    private val hub: SoundHub, val deck: SongDeck,
    /** Toca as parecidas, para a música aberta não sair do lugar enquanto a pessoa escolhe. */
    val preview: SongDeck,
    private val data: RessoaData, private val scope: CoroutineScope, private val sounds: UserSounds,
    private val random: Random = Random.Default,
    /** O idioma em que a próxima música ganha nome. O nome que ela já tem não muda com o do aparelho. */
    private val english: () -> Boolean = { Locale.getDefault().language == "en" },
) {
    var panel by mutableStateOf(CreatePanel.COMPOSE)

    /** O que vale para a próxima música. */
    var style by mutableStateOf(Styles[Bench().style]!!)
        private set
    var mood by mutableStateOf(Bench().mood)
        private set
    var seconds by mutableIntStateOf(Bench().seconds)
        private set

    /** A música aberta. Nula só na primeira abertura, enquanto o app a compõe. */
    var song by mutableStateOf<Song?>(null)
        private set

    /** O pedido que gerou [song]; nulo se ela veio de outro lugar, e aí não há como refazer camadas nem achar parecidas. */
    var recipe by mutableStateOf<Recipe?>(null)
        private set

    var writing by mutableStateOf<Writing?>(null)
        private set

    /** A última tentativa de escrever não deu certo. */
    var failed by mutableStateOf(false)
        private set

    /** Camadas que "Refazer" não toca. */
    var locked by mutableStateOf(emptySet<Layer>())
        private set

    /** O caminho de volta: ids das músicas por onde a pessoa passou. */
    private val trail = mutableStateListOf<String>()
    private var at by mutableIntStateOf(-1)
    val canUndo: Boolean get() = at > 0
    val canRedo: Boolean get() = at < trail.lastIndex

    /** Minhas músicas. Nula até a primeira leitura do disco. */
    val library: StateFlow<List<SongInfo>?> = data.songs.observeSongs().stateIn(scope, SharingStarted.Eagerly, null)

    /** Os timbres que a pessoa criou. Nulo até a primeira leitura do disco. */
    val mine: StateFlow<List<UserTimbre>?> = data.timbres.observe().stateIn(scope, SharingStarted.Eagerly, null)
    private val taste = TimbreTaste(hub, sounds, scope)

    /** A que acabou de ser apagada, no lugar da lista onde ela estava. */
    var removed by mutableStateOf<Removed?>(null)
        private set

    /** As parecidas à escolha; nula com a gaveta fechada. */
    var similar by mutableStateOf<Similar?>(null)
        private set
    private var searching: Job? = null

    /** A escolha das quatro notas; nula quando fechada. */
    var picker by mutableStateOf<NotePicker?>(null)
        private set

    private val bench = MutableStateFlow<Bench?>(null)
    private val recipes = HashMap<String, Recipe>()
    private val outlines = ConcurrentHashMap<String, Pair<Long, Outline>>()

    private val first = scope.async(start = CoroutineStart.LAZY) { restore() }

    init {
        scope.launch {
            // O app já nasce com uma música pronta, mas compor não disputa o processador com a abertura.
            delay(FIRST_SONG_DELAY_MS)
            first.await()
        }
        scope.launch { bench.filterNotNull().collect { now -> data.preferences.update { it.copy(bench = now) } } }
        scope.launch {
            // O editor também abre e muda músicas neste tocador: vale sempre a que está nele.
            deck.state.map { it.original }.filterNotNull().distinctUntilChanged { a, b -> a === b }.collect { now ->
                val other = now.id != song?.id
                song = now
                if (other) {
                    push(now.id)
                    // Abrir uma música religa as camadas: a mesa guarda isso também.
                    remember()
                    recipe = recipes[now.id]
                    recipe = recipe ?: data.songs.recipe(now.id)?.also { recipes[now.id] = it }
                }
            }
        }
    }

    fun owns(source: SoundSource?): Boolean = source === deck || source === preview

    /** A tela abriu. */
    fun enter() {
        scope.launch {
            val ready = first.await()
            if (deck.state.value.cue != null) return@launch
            // Lida antes de abrir: música aberta religa as camadas, e a mesa acompanha.
            val silent = bench.value?.silent.orEmpty()
            deck.open(ready, play = false)
            Layer.entries.filter { it.name in silent }.forEach { deck.setLayer(it, false) }
            remember()
        }
    }

    /** A tela fechou: escolhas pela metade não ficam esperando. */
    fun leave() {
        closeSimilar()
        closePicker()
        settleRemoved()
        taste.stop()
    }

    private suspend fun restore(): Song {
        val saved = data.preferences.settings.first().bench
        Styles[saved.style]?.let { style = it }
        mood = saved.mood
        seconds = saved.seconds
        // O que se perdeu no caminho, como uma música apagada, sai da trilha.
        val alive = saved.trail.map { id -> id to data.songs.load(id) }.filter { it.second != null }
        val open = alive.firstOrNull { it.first == saved.trail.getOrNull(saved.at) } ?: alive.lastOrNull()
        if (open == null) {
            val (song, recipe) = write(emptyList())
            keep(song, recipe)
            return song
        }
        trail += alive.map { it.first }
        at = trail.indexOf(open.first)
        locked = Layer.entries.filterTo(HashSet()) { it.name in saved.locked }
        bench.value = saved.copy(trail = trail.toList(), at = at)
        return open.second!!
    }

    fun choose(style: Style = this.style, mood: Mood = this.mood, seconds: Int = this.seconds) {
        this.style = style
        this.mood = mood
        this.seconds = seconds
        remember()
    }

    /** Escreve uma música nova e já toca. Com [notes], a melodia começa por elas. */
    fun compose(notes: List<Int> = emptyList()) = work(Writing.SONG) {
        val (song, recipe) = write(notes)
        keep(song, recipe)
        deck.open(song)
    }

    /** Refaz o que está destravado e segue do mesmo ponto. Com nada travado, sai uma música inteira nova. */
    fun recompose() = work(Writing.LAYERS) {
        val id = deck.state.value.original?.id
        val recipe = recipe ?: return@work
        while (true) {
            // Quem abriu outra música enquanto esta era escrita desistiu de refazê-la.
            val base = deck.state.value.original?.takeIf { it.id == id } ?: return@work
            val kept = locked
            val roles = kept.flatMapTo(HashSet()) { it.roles }
            // As camadas novas se acertam pelo volume das travadas.
            sounds.measure(base)
            val (song, seed) = withContext(Dispatchers.Default) {
                attempt { seed ->
                    val request = recipe.copy(seed = seed).request(english()) ?: return@withContext null
                    Composer.recompose(base, request, roles, seed).withGainsOf(base) to seed
                }
            } ?: return@work
            // Um volume, um timbre ou um cadeado mudou nesse meio-tempo: a escrita recomeça do que a pessoa quer agora.
            val wanted = { deck.state.value.original === base && locked == kept }
            if (!wanted() || !keep(song, recipe.copy(seed = seed), again = true, wanted)) continue
            if (base.tracks.any { it.role in roles }) deck.replace(song) else deck.open(song)
            return@work
        }
    }

    /** O motor de escrever roda sempre fora da thread da tela. */
    private suspend fun write(notes: List<Int>): Pair<Song, Recipe> {
        val wish = Recipe(style.id, mood, seconds, 0, notes)
        return withContext(Dispatchers.Default) {
            attempt { seed -> wish.copy(seed = seed).let { Composer.compose(it.request(english())!!) to it } }
        }
    }

    /** Uma semente em muitas não deixa escrever uma melodia: outra resolve. */
    private inline fun <T> attempt(block: (seed: Long) -> T): T {
        var last: NoMelody? = null
        repeat(SEED_TRIES) {
            try {
                return block(random.nextLong(1, Long.MAX_VALUE))
            } catch (e: NoMelody) {
                last = e
            }
        }
        throw last!!
    }

    private fun work(kind: Writing, block: suspend () -> Unit) {
        if (writing != null) return
        writing = kind
        failed = false
        scope.launch {
            try {
                first.await()
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "não deu para escrever", e)
                failed = true
            } finally {
                writing = null
            }
        }
    }

    /**
     * Guarda a música e o pedido no disco antes de ela virar a aberta: o app pode morrer a qualquer momento. Se durante a ida ao disco ela
     * deixou de ser [wanted], desfaz e devolve falso. Os cadeados só ficam se ela é a mesma música escrita de novo ([again]).
     */
    private suspend fun keep(song: Song, recipe: Recipe, again: Boolean = false, wanted: () -> Boolean = { true }): Boolean {
        data.songs.autosave(song, SongOrigin.COMPOSED, recipe)
        data.songs.flush()
        if (!wanted()) {
            data.songs.discardDraft(song.id)
            return false
        }
        recipes[song.id] = recipe
        if (!again) unlock()
        push(song.id)
        return true
    }

    private fun push(id: String) {
        if (trail.getOrNull(at) == id) return
        val before = trail.toSet()
        while (trail.lastIndex > at) trail.removeAt(trail.lastIndex)
        trail.remove(id)
        trail += id
        while (trail.size > TRAIL) trail.removeAt(0)
        at = trail.lastIndex
        remember()
        val lost = before - trail.toSet()
        if (lost.isNotEmpty()) scope.launch { lost.forEach { data.songs.discardDraft(it) } }
    }

    private fun remember() {
        bench.value = Bench(
            trail.toList(), at, style.id, mood, seconds, deck.state.value.silent.mapTo(HashSet()) { it.name },
            locked.mapTo(HashSet()) { it.name },
        )
    }

    fun undo() = travel(-1)

    fun redo() = travel(1)

    private val travels = Mutex()

    /** Uma viagem por vez, na ordem dos toques: a seguinte sai de onde a anterior chegou. */
    private fun travel(by: Int) {
        scope.launch {
            travels.withLock {
                while (at + by in trail.indices) {
                    val id = trail[at + by]
                    val song = data.songs.load(id)
                    // Durante a leitura, uma música nova pode ter mudado o caminho.
                    if (trail.getOrNull(at + by) != id) continue
                    if (song != null) {
                        // A versão anterior da mesma música tem a mesma camada travada. Em outra música, a camada é outra.
                        val left = deck.state.value.original
                        locked = locked.filterTo(HashSet()) { left?.notesOf(it) == song.notesOf(it) }
                        at += by
                        remember()
                        deck.open(song, deck.playing.value)
                        return@launch
                    }
                    trail.removeAt(at + by)
                    if (by < 0) at--
                }
            }
        }
    }

    // Camadas

    fun lock(layer: Layer, on: Boolean) {
        locked = if (on) locked + layer else locked - layer
        remember()
    }

    /** O que estava travado era da música que sai. Fechado sobre outra, o cadeado diria que esta melodia ainda é aquela. */
    private fun unlock() {
        locked = emptySet()
    }

    private fun Song.notesOf(layer: Layer) = tracks.filter { it.role in layer.roles }.map { it.notes }

    fun setLayer(layer: Layer, on: Boolean) {
        deck.setLayer(layer, on)
        remember()
    }

    /** Soa enquanto o cursor anda; [gainDone] avisa que o dedo saiu. */
    fun setGain(layer: Layer, db: Float) {
        val song = deck.state.value.original ?: return
        deck.remix(song.withGain(layer, db))
    }

    fun gainDone(layer: Layer) {
        val song = deck.state.value.original ?: return
        data.songs.autosave(song, mine = true)
        // Volume escrito como curva mora dentro da música: só trocando ela no motor é que muda.
        if (song.tracks.any { it.role in layer.roles && it.movesGain }) deck.replace(song)
    }

    /** Deixa ouvir [timbre] com as notas da camada que vêm a seguir, sem mudar a música. */
    fun tryTimbre(layer: Layer, timbre: String) {
        val track = deck.state.value.original?.voice(layer) ?: return
        taste.play(track, timbre, deck.place.value.tick.toInt(), deck.transport.value.transpose)
    }

    /** Troca o som da camada no volume em que ela já soava, e guarda a música. */
    fun setTimbre(layer: Layer, timbre: String) {
        val before = deck.state.value.original?.voice(layer)?.timbre ?: return
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            sounds.measure(before)
            sounds.measure(timbre)
            // Durante a medida, outra música pode ter aberto.
            val song = deck.state.value.original ?: return@launch
            val voice = song.voice(layer)?.takeIf { it.timbre == before && before != timbre } ?: return@launch
            val next = song.copy(tracks = song.tracks.map { if (it === voice) song.recast(it, timbre) else it })
            deck.replace(next)
            data.songs.autosave(next, mine = true)
        }
    }

    // Quatro notas

    fun openPicker() {
        // As notas precisam soar sozinhas.
        if (deck.playing.value) hub.pause(deck)
        picker = NotePicker(hub, scope, recipe?.notes.orEmpty())
        hub.warmUp()
    }

    fun closePicker() {
        val open = picker ?: return
        picker = null
        open.hush()
        hub.coolDown()
    }

    fun composeFromPicked() {
        val notes = picker?.notes ?: return
        closePicker()
        compose(notes)
    }

    // Parecidas

    fun findSimilar() {
        val base = deck.state.value.original ?: return
        val request = recipe?.request(english()) ?: return
        if (writing != null) return
        val found = Similar(base, wasPlaying = deck.playing.value)
        similar = found
        failed = false
        val seeds = List(Similar.COUNT) { random.nextLong(1, Long.MAX_VALUE) }
        searching = scope.launch {
            seeds.forEachIndexed { i, seed ->
                launch {
                    try {
                        found.options[i] = withContext(Dispatchers.Default) {
                            Composer.similar(request.copy(seed = seed), base, 1).single()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Uma a menos na gaveta. Se nenhuma sair, ela mesma diz.
                        Log.w(TAG, "parecida ${i + 1} não saiu", e)
                        found.missing[i] = true
                    }
                }
            }
        }
    }

    fun hear(option: Song) = if (preview.state.value.cue?.id == option.id) preview.toggle() else preview.open(option)

    /** A escolhida vira a música aberta. A de antes fica a um "voltar" de distância. */
    fun take(option: Song) {
        val recipe = recipe?.copy(seed = option.seed ?: 0, notes = emptyList())
        similar = null
        searching?.cancel()
        hush()
        scope.launch {
            if (recipe != null) keep(option, recipe) else unlock()
            deck.open(option)
        }
    }

    fun closeSimilar() {
        val open = similar ?: return
        similar = null
        searching?.cancel()
        if (hush() && open.wasPlaying) hub.play(deck)
    }

    /** Verdadeiro se era a prévia que tocava. */
    private fun hush(): Boolean = preview.playing.value.also { if (it) hub.pause(preview) }

    // Minhas músicas

    /** Guarda a música aberta com o nome escolhido. */
    fun save(title: String) {
        val now = deck.state.value.original ?: return
        val named = now.copy(title = title.trim().ifEmpty { now.title })
        deck.remix(named)
        scope.launch { data.songs.save(named, recipe = recipe) }
    }

    /** Gostar também guarda: uma música de que se gostou não pode sumir. */
    fun like(on: Boolean) {
        val now = deck.state.value.original ?: return
        scope.launch {
            if (on) data.songs.save(now, recipe = recipe)
            data.songs.setLiked(now.id, on)
        }
    }

    /** Dá nome à música [id] e a guarda, seja ou não a aberta: enquanto se escreve o nome, outra pode ter ficado pronta. */
    fun rename(id: String, title: String) {
        if (title.isBlank()) return
        if (deck.state.value.original?.id == id) return save(title)
        scope.launch { data.songs.load(id)?.let { data.songs.save(it.copy(title = title.trim())) } }
    }

    /** Toca uma da lista. Tocar na que já está aberta pausa e continua. */
    fun play(id: String) {
        if (id == deck.state.value.original?.id) return deck.toggle()
        scope.launch { data.songs.load(id)?.let { show(it, play = true) } }
    }

    private fun show(song: Song, play: Boolean) {
        unlock()
        push(song.id)
        deck.open(song, play)
    }

    fun duplicate(id: String, title: String) {
        scope.launch { data.songs.duplicate(id, title) }
    }

    suspend fun load(id: String): Song? = data.songs.load(id)

    /** A música aberta como se ouve: as camadas caladas ficam de fora. */
    fun heard(): Song? {
        val state = deck.state.value
        val song = state.original ?: return null
        return song.copy(tracks = song.tracks.filter { Layer.of(it.role) !in state.silent }.ifEmpty { song.tracks })
    }

    fun delete(info: SongInfo) {
        settleRemoved()
        removed = Removed(info, library.value.orEmpty().indexOfFirst { it.id == info.id }.coerceAtLeast(0))
        scope.launch {
            data.songs.delete(info.id)
            if (deck.state.value.original?.id == info.id) replaceDeleted(info.id)
        }
    }

    /** A que estava aberta foi apagada: volta a anterior ou outra da lista e, sem nenhuma, uma recém-escrita. */
    private suspend fun replaceDeleted(id: String) {
        hub.pause(deck)
        val back = trail.toList().asReversed() + library.value.orEmpty().map { it.id }
        val next = back.filter { it != id }.firstNotNullOfOrNull { data.songs.load(it) }
            ?: write(emptyList()).also { (song, recipe) -> keep(song, recipe) }.first
        show(next, play = false)
    }

    fun undoDelete() {
        val back = removed ?: return
        removed = null
        scope.launch { data.songs.restore(back.info.id) }
    }

    /** O "Desfazer" saiu da tela: a apagada vai embora de vez. */
    fun settleRemoved() {
        val gone = removed ?: return
        removed = null
        scope.launch { data.songs.purge(gone.info.id) }
    }

    /** O contorno que serve de capa na lista. */
    suspend fun outline(info: SongInfo): Outline? {
        outlines[info.id]?.let { (version, outline) -> if (version == info.updatedAt) return outline }
        val song = data.songs.load(info.id) ?: return null
        return withContext(Dispatchers.Default) { Outline.of(song) }.also { outlines[info.id] = info.updatedAt to it }
    }

    internal companion object {
        const val TAG = "Criar"
        const val FIRST_SONG_DELAY_MS = 2_500L

        /** Músicas que dá para voltar. */
        const val TRAIL = 12
        const val SEED_TRIES = 6

        /** De meio minuto a cinco, que é o que o compositor aceita, de dez em dez segundos. */
        val SECONDS = 30..300
        const val SECONDS_STEP = 10
    }
}

class Removed(val info: SongInfo, val index: Int)

/** Quatro irmãs de [base]. Cada uma aparece quando fica pronta. */
@Stable
class Similar(val base: Song, val wasPlaying: Boolean) {
    val options = mutableStateListOf<Song?>().apply { repeat(COUNT) { add(null) } }
    val missing = mutableStateListOf<Boolean>().apply { repeat(COUNT) { add(false) } }

    companion object {
        const val COUNT = 4
    }
}
