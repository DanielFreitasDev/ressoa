package app.ressoa.feature.factory

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ressoa.data.RessoaData
import app.ressoa.data.UserTimbre
import app.ressoa.engine.factory.FilterStyle
import app.ressoa.engine.factory.Inventor
import app.ressoa.engine.factory.Knob
import app.ressoa.engine.factory.SwayStyle
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.playback.SongDeck
import app.ressoa.playback.SoundHub
import app.ressoa.sound.ui.UserSounds
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** O que o miolo da tela mostra. */
enum class FactoryTab { HARMONICS, ENVELOPE, FILTER, MOVEMENT, EFFECTS }

/** O nome que o inventor deu, nas duas línguas, ou o que a pessoa escreveu. */
@Immutable
internal data class BenchName(val pt: String, val en: String = pt) {
    fun get(english: Boolean) = if (english) en else pt
}

/** O timbre em que se trabalha. */
@Immutable
internal data class Bench(
    val craft: Craft,
    /** Nulo enquanto ninguém deu um nome. */
    val name: BenchName? = null,
    /** A nota em que ele se mostra melhor. */
    val note: Int = MIDDLE_C,
    /** Com que id está guardado, se está. */
    val id: String? = null,
) {
    companion object {
        const val MIDDLE_C = 60
    }
}

/** Um dos quatro parentes que Variar mostra. */
@Immutable
internal class Relative(val bench: Bench, val wave: FloatArray)

/** Um timbre guardado, pronto para a lista. [craft] é nulo se ele veio de uma versão mais nova do app. */
@Immutable
internal class ShelfItem(val timbre: UserTimbre, val craft: Craft?, val wave: FloatArray)

/** Um timbre que acabou de sair da lista, e quantas músicas da pessoa tocam com ele. */
@Immutable
internal class Erased(val timbre: UserTimbre, val songs: Int)

/** O timbre que está na bancada e os que a pessoa guardou. */
@Stable
class FactoryState(
    private val hub: SoundHub, private val data: RessoaData, private val scope: CoroutineScope, private val sounds: UserSounds,
    private val seed: Long = System.nanoTime(),
) {
    internal var bench by mutableStateOf(Bench(Craft.Drawn(TimbreDesign())))
        private set

    /** Nulo quando o que está na bancada veio da área Frequência. */
    internal val design: TimbreDesign? get() = (bench.craft as? Craft.Drawn)?.design

    /** Uma brincadeira não tem barras, nem de onde tirar parentes. */
    internal val canVary: Boolean get() = !making && bench.craft !is Craft.Toy

    var tab by mutableStateOf(FactoryTab.HARMONICS)
        private set

    /** Variar está aberto, no lugar da aba. */
    var varying by mutableStateOf(false)
        private set

    /** Vazia enquanto o inventor trabalha. */
    internal var relatives by mutableStateOf<List<Relative>>(emptyList())
        private set

    /** O parente que está na bancada. */
    internal var chosen by mutableStateOf<Int?>(null)
        private set

    /** O inventor está medindo sons. */
    var making by mutableStateOf(false)
        private set

    /** Um ciclo do timbre da bancada. Chega um instante depois de cada mudança. */
    internal var wave by mutableStateOf(FloatArray(BenchSound.WAVE_POINTS))
        private set

    /** A mesma onda, só trocada quando o dedo solta: refazer a forma do disco a cada quadro custaria caro. */
    internal var restingWave by mutableStateOf(wave)
        private set

    /** O som que o motor já tem: o da bancada, assim que ele fica pronto. */
    internal var voiced by mutableStateOf<Craft?>(null)
        private set

    /** Os timbres guardados, do mais novo para o mais antigo. */
    internal var shelf by mutableStateOf<List<ShelfItem>>(emptyList())
        private set

    /** O último que foi apagado, enquanto ainda dá para desfazer. */
    internal var erased by mutableStateOf<Erased?>(null)
        private set

    /** A última nota do piano ou da prévia que ainda soa. */
    internal var hand by mutableStateOf<Int?>(null)
        private set

    private val past = ArrayDeque<Bench>()
    private var steps by mutableIntStateOf(0)
    val canUndo: Boolean get() = steps > 0

    /** O timbre da bancada na lista, mesmo que os controles já tenham mudado. */
    private val kept: ShelfItem? get() = bench.id?.let { id -> shelf.firstOrNull { it.timbre.id == id } }

    /** O que está na bancada é exatamente o que está guardado. */
    val saved: Boolean by derivedStateOf { kept?.timbre.let { it != null && it.kind == bench.craft.kind && it.json == bench.craft.json } }

    /** O tocador da frase. O prepare fica vazio porque o som da bancada não vem do banco. */
    internal val deck = SongDeck(hub, scope, prepare = {}, sweetSpot = { 60.0 })
    private val sound = BenchSound(hub, scope, deck, ::onSound)
    private val inventor by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { Inventor(seed) }

    /** O dedo está em um controle: tudo até ele soltar é um passo só do desfazer. */
    internal var holding by mutableStateOf(false)
        private set

    /** Quem espera o som novo ficar pronto para ouvir uma nota dele. */
    private var hear = false
    private val fingers = LinkedHashMap<Long, Pressed>()
    private var preview: Job? = null
    private var title = ""
    private val receiving = Mutex()

    private class Pressed(val midi: Int, val id: Int)

    init {
        scope.launch {
            val ready = HashMap<String, ShelfItem>()
            data.timbres.observe().collect { list ->
                shelf = withContext(Dispatchers.Default) {
                    list.mapNotNull { timbre ->
                        val known = ready[timbre.id]?.takeIf { it.timbre.kind == timbre.kind && it.timbre.json == timbre.json }
                        // Um nome novo não refaz o som.
                        (known?.let { ShelfItem(timbre, it.craft, it.wave) } ?: shelve(timbre))?.also { ready[timbre.id] = it }
                    }
                }
            }
        }
    }

    /**
     * Abre um timbre guardado e o ensina ao banco, para ele tocar no app inteiro. Roda na abertura do app: um timbre estragado fica de
     * fora, sem levar os outros junto.
     */
    private suspend fun shelve(timbre: UserTimbre): ShelfItem? {
        sounds.bring(timbre)
        return try {
            val craft = Craft.read(timbre.kind, timbre.json)
            ShelfItem(timbre, craft, craft?.wave(SHELF_POINTS) ?: FloatArray(SHELF_POINTS))
        } catch (e: RuntimeException) {
            Log.w("FactoryState", "timbre ${timbre.id} não abriu", e)
            null
        }
    }

    // ---- a tela ----

    /** A tela abriu. [title] é o que a tela bloqueada mostra enquanto a frase toca. */
    internal fun enter(title: String) {
        this.title = title
        hub.warmUp()
        sound.show(bench.craft)
    }

    internal fun leave() {
        settle()
        closeRelatives()
        erased = null
        preview?.cancel()
        fingers.values.forEach { hub.engine.live.release(it.id) }
        fingers.clear()
        hand = null
        if (deck.playing.value) hub.pause(deck)
        hub.coolDown()
    }

    fun show(tab: FactoryTab) {
        settle()
        closeRelatives()
        this.tab = tab
    }

    internal fun closeRelatives() {
        varying = false
        relatives = emptyList()
        chosen = null
    }

    // ---- os controles ----

    internal fun set(vararg values: Pair<Knob, Float>) = change { values.fold(it) { design, (knob, value) -> design.with(knob, value) } }
    internal fun setBars(bars: List<Float>) = change { it.withBars(bars) }
    internal fun setBar(index: Int, value: Float) = change { it.withBar(index, value) }

    /** O dedo no desenho do filtro: com ele desligado, liga o mais comum. */
    internal fun setCut(cut: Float, resonance: Float) = change {
        (if (it.filter == FilterStyle.OFF) it.with(FilterStyle.LOW) else it).with(Knob.CUT, cut).with(Knob.RESONANCE, resonance)
    }

    internal fun set(filter: FilterStyle) {
        change { it.with(filter) }
        settle()
    }

    internal fun set(sway: SwayStyle) {
        change { it.with(sway) }
        settle()
    }

    private fun change(edit: (TimbreDesign) -> TimbreDesign) {
        val now = design ?: return
        val next = edit(now)
        if (next == now) return
        if (!holding) remember()
        holding = true
        put(bench.copy(craft = Craft.Drawn(next)))
    }

    /** O dedo soltou o controle. */
    internal fun settle() {
        holding = false
        restingWave = wave
    }

    /** Passa um som que veio da Frequência para as barras, para os controles valerem. */
    internal fun reshape() {
        val tone = (bench.craft as? Craft.Tone)?.tone ?: return
        remember()
        put(bench.copy(craft = Craft.Drawn(tone.toDesign()), id = null))
    }

    fun undo() {
        settle()
        val before = past.removeLastOrNull() ?: return
        steps = past.size
        // Com um parente na bancada, o passo de antes é o timbre de onde ele saiu, e os quatro continuam à vista.
        if (chosen == null) closeRelatives()
        chosen = null
        put(before)
        hearNew()
    }

    private fun remember() {
        past.addLast(bench)
        if (past.size > MOST_STEPS) past.removeFirst()
        steps = past.size
    }

    private fun put(next: Bench) {
        val moved = next.note != bench.note
        bench = next
        sound.show(next.craft)
        // A mesma frase, em outra região, do mesmo ponto.
        if (moved && deck.state.value.cue != null) deck.replace(phrase())
        val speed = Phrase.speedFor(design?.get(Knob.ATTACK) ?: 0f)
        if (abs(speed - deck.transport.value.speed) > 0.005) deck.setSpeed(speed)
    }

    private fun onSound(craft: Craft, wave: FloatArray) {
        voiced = craft
        this.wave = wave
        if (!holding) restingWave = wave
        if (hear && craft == bench.craft) {
            hear = false
            if (!deck.playing.value) playPreview()
        }
    }

    // ---- inventar e variar ----

    fun invent() = make {
        val made = withContext(Dispatchers.Default) { inventor.invent() }
        settle()
        closeRelatives()
        remember()
        put(Bench(Craft.Drawn(made.design), BenchName(made.pt, made.en), made.note))
        hearNew()
    }

    /**
     * Mostra quatro parentes do que está na bancada. Um som que veio da Frequência só tem parentes depois de virar barras, e isso pode
     * mudá-lo: a tela avisa, e [varyAnyway] segue.
     */
    fun vary() {
        if (!canVary) return
        settle()
        showRelatives(emptyList())
        val origin = design ?: return
        make {
            val found = withContext(Dispatchers.Default) {
                inventor.relatives(origin).map {
                    Relative(Bench(Craft.Drawn(it.design), BenchName(it.pt, it.en), it.note), it.design.wave(BenchSound.WAVE_POINTS))
                }
            }
            // Quem já foi para uma aba desistiu deles.
            if (varying) relatives = found
        }
    }

    internal fun varyAnyway() {
        reshape()
        vary()
    }

    internal fun showRelatives(found: List<Relative>) {
        relatives = found
        chosen = null
        varying = true
    }

    private fun make(work: suspend () -> Unit) {
        if (making) return
        making = true
        scope.launch {
            try {
                work()
            } finally {
                making = false
            }
        }
    }

    /** Põe um parente na bancada e deixa ouvir. Tocar de novo no mesmo só toca outra vez: comparar pede ouvir muitas vezes. */
    internal fun choose(index: Int) {
        val relative = relatives.getOrNull(index) ?: return
        if (chosen == index) {
            if (!deck.playing.value) playPreview()
            return
        }
        if (chosen == null) remember()
        chosen = index
        put(relative.bench)
        hearNew()
    }

    // ---- ouvir ----

    fun toggle() {
        when {
            deck.playing.value -> hub.pause(deck)
            deck.state.value.cue == null -> deck.open(phrase())
            else -> {
                preview?.cancel()
                hub.play(deck)
            }
        }
    }

    private fun phrase() = Phrase.of(bench.note, title)

    internal fun press(finger: Long, midi: Int, force: Float) {
        fingers.remove(finger)?.let { hub.engine.live.release(it.id) }
        fingers[finger] = Pressed(midi, hub.note(midi.toFloat(), force, BenchSound.HAND_CHANNEL))
        hand = midi
    }

    internal fun release(finger: Long) {
        fingers.remove(finger)?.let { hub.engine.live.release(it.id) }
        hand = fingers.values.lastOrNull()?.midi
    }

    /** Deixa ouvir o que acabou de chegar à bancada. Um som igual ao que já estava nela não é montado de novo, e toca na hora. */
    private fun hearNew() {
        hear = voiced != bench.craft
        if (!hear && !deck.playing.value) playPreview()
    }

    /** Uma nota do som novo, para quem está com a frase parada. */
    private fun playPreview() {
        preview?.cancel()
        val hold = design?.let { (it[Knob.ATTACK] * 1.2f + 0.6f).coerceAtMost(2.5f) } ?: 0.8f
        preview = scope.launch {
            press(PREVIEW, bench.note, 0.8f)
            try {
                delay((hold * 1000).toLong())
            } finally {
                release(PREVIEW)
            }
        }
    }

    // ---- guardar ----

    /** Põe na bancada o timbre guardado [id]. O que estava nela volta com desfazer. */
    fun open(id: String, listen: Boolean = false) {
        if (bench.id == id) {
            if (listen && !deck.playing.value) playPreview()
            return
        }
        scope.launch {
            val timbre = data.timbres.get(id) ?: return@launch
            val craft = Craft.read(timbre.kind, timbre.json) ?: return@launch
            settle()
            closeRelatives()
            remember()
            put(Bench(craft, BenchName(timbre.name), craft.note, timbre.id))
            if (listen) hearNew() else hear = false
        }
    }

    /**
     * Guarda com [name]. Um timbre já guardado que só mudou de nome é renomeado; com o mesmo nome, fica com o som novo; com som e nome
     * novos, nasce outro. O nome de um terceiro nunca o apaga: o novo ganha um número.
     */
    fun save(name: String) {
        val wanted = name.trim().ifEmpty { return }
        val craft = bench.craft
        val current = kept?.timbre
        val same = current?.takeIf { saved || it.name.equals(wanted, ignoreCase = true) }
        scope.launch {
            val unique = free(wanted, except = same?.id)
            val id = data.timbres.save(unique, craft.kind, craft.json, same?.id)
            if (bench.craft == craft) bench = bench.copy(name = BenchName(unique), id = id)
        }
    }

    /** Guardar com [name] troca o som de um timbre que já existe. */
    fun replaces(name: String): Boolean = !saved && kept?.timbre?.name.equals(name.trim(), ignoreCase = true)

    /** Muda só o nome de um timbre guardado; o som da bancada não entra nele. */
    fun rename(timbre: UserTimbre, name: String) {
        val wanted = name.trim().ifEmpty { return }
        scope.launch {
            val unique = free(wanted, except = timbre.id)
            // A lista pode estar um passo atrás do disco: só o nome muda, com o som que está lá agora.
            val now = data.timbres.get(timbre.id) ?: return@launch
            data.timbres.save(unique, now.kind, now.json, now.id)
            if (bench.id == timbre.id) bench = bench.copy(name = BenchName(unique))
        }
    }

    fun duplicate(timbre: UserTimbre) {
        scope.launch { data.timbres.save(free(timbre.name), timbre.kind, timbre.json) }
    }

    fun erase(timbre: UserTimbre) {
        scope.launch {
            erased = Erased(timbre, data.songs.using(timbre.id))
            data.timbres.delete(timbre.id)
        }
    }

    /** Traz de volta o último apagado, com o mesmo id: as músicas que o usam continuam com ele. */
    fun restore() {
        val timbre = erased?.timbre ?: return
        erased = null
        scope.launch { data.timbres.save(timbre.name, timbre.kind, timbre.json, timbre.id) }
    }

    internal fun forgetErased() {
        erased = null
    }

    /** "Sino", "Sino 2", "Sino 3"... */
    private suspend fun free(name: String, except: String? = null): String {
        val taken = data.timbres.observe().first().filter { it.id != except }.map { it.name.lowercase() }.toSet()
        if (name.lowercase() !in taken) return name
        val stem = name.replace(NUMBER, "")
        return generateSequence(2) { it + 1 }.map { "$stem $it" }.first { it.lowercase() !in taken }
    }

    /** Virar nota: guarda um som da área Frequência e diz o id dele, já pronto para tocar. O que está na bancada fica como estava. */
    internal fun receive(craft: Craft, name: String, onReady: (String) -> Unit) {
        scope.launch {
            // Um de cada vez, e o mesmo som duas vezes é o mesmo timbre: dois toques seguidos não enchem a lista.
            val id = receiving.withLock {
                val same = data.timbres.observe().first().firstOrNull { it.kind == craft.kind && it.json == craft.json }
                same?.id ?: data.timbres.save(free(name), craft.kind, craft.json)
            }
            sounds.bring(id)
            withContext(Dispatchers.Default) { hub.bank.prepare(id) }
            // O som contínuo dá lugar às notas dele.
            hub.playTone(false)
            onReady(id)
        }
    }

    private companion object {
        const val MOST_STEPS = 60
        const val SHELF_POINTS = 96
        const val PREVIEW = Long.MIN_VALUE
        val NUMBER = Regex(" \\d+$")
    }
}
