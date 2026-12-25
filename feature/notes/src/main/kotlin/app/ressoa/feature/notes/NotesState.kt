package app.ressoa.feature.notes

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ressoa.data.NoteStand
import app.ressoa.data.RessoaData
import app.ressoa.data.SongOrigin
import app.ressoa.data.Tape
import app.ressoa.data.UserTimbre
import app.ressoa.engine.ChannelControl
import app.ressoa.engine.LiveNotes
import app.ressoa.playback.SongDeck
import app.ressoa.playback.SoundHub
import app.ressoa.sound.ui.UserSounds
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.Song
import app.ressoa.theory.Timbres
import app.ressoa.theory.record.Groove
import app.ressoa.theory.suggest.ChordSuggestion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

enum class NotesTab { KEYS, GRID, THEREMIN, DRUMS }

/** O que a fita mostra depois de gravar ou de completar. [recording] e [groove] são nulos no que o app completou. */
internal data class Draft(val song: Song, val recording: Recording? = null, val groove: Groove? = null, val strength: Float = 0f) {
    /** O que o disco precisa guardar além da música para o tempo continuar ajustável. */
    fun tape(): Tape? = groove?.let { recording?.tape(song.id, it, strength) }
}

/** O que a área Notas mostra e lembra enquanto o app vive. */
@Stable
class NotesState(
    private val hub: SoundHub,
    /** O tocador da gravação e do que foi completado. */
    internal val deck: SongDeck,
    private val data: RessoaData,
    private val scope: CoroutineScope,
    private val sounds: UserSounds,
) {
    var tab by mutableStateOf(NotesTab.KEYS)
        private set

    /** O timbre do Teclado e da Grade. */
    var timbre by mutableStateOf("piano")
        private set

    /** O do Teremim. */
    var thereminTimbre by mutableStateOf("theremin")
        private set

    var kit by mutableStateOf(Kit.ACOUSTIC)
        private set

    var scale by mutableStateOf(Scale(0, ScaleKind.MAJOR))
        private set

    /** Quanto o teremim encaixa nas notas da escala: de 0, livre, a 1, colado. */
    var snap by mutableFloatStateOf(0.4f)
        private set

    var bpm by mutableIntStateOf(110)
        private set

    /** Batidas da rajada em cada tempo. */
    var roll by mutableIntStateOf(4)
        private set

    /** Os sons gravados ainda estão sendo lidos. */
    var loading by mutableStateOf(false)
        private set

    /** A última nota que alguém tocou, enquanto ela ainda conta para a cor da tela. */
    internal var heard by mutableStateOf<Int?>(null)
        private set

    /** Notas que soam sem um dedo na tecla: as de um acorde sugerido. */
    internal var lit by mutableStateOf<Set<Int>>(emptySet())
        private set

    /** Quando a gravação começou, no relógio de [seconds], ou nulo. */
    internal var recordedFrom by mutableStateOf<Double?>(null)
        private set
    val recording: Boolean get() = recordedFrom != null

    internal var draft by mutableStateOf<Draft?>(null)
        private set

    /** A fita que acabou de sair da tela e ainda pode voltar. */
    internal var removed by mutableStateOf<Draft?>(null)
        private set

    /** O app está escrevendo a continuação. */
    var completing by mutableStateOf(false)
        private set

    /** Os timbres que a pessoa criou. */
    internal var mine by mutableStateOf<List<UserTimbre>>(emptyList())
        private set

    private val now = { SystemClock.uptimeMillis() / 1000.0 }
    internal val coach = Coach(scope, now)
    internal val hand = Hand(hub, Hand.CHANNEL, ::onNote, ::onNoteEnd)
    internal val beats = Beats(hub, scope, ::onHit) { recorder?.off(Role.DRUMS, it.midi, now()) }
    internal val theremin = Theremin(
        hub, scope, { voice(it, thereminTimbre) },
        { midi, force, at -> recorder?.on(PartKey(Role.MELODY, thereminTimbre), midi, force, at); hear(midi) },
        { midi, at -> recorder?.off(Role.MELODY, midi, at) },
    )

    /** O mesmo relógio dos toques. */
    internal fun seconds(): Double = now()

    /** As escolhas da última vez já foram lidas do disco. */
    internal var restored = false
        private set
    private var touched = false
    private var recorder: Recorder? = null
    private var shown = false
    private var fading: Job? = null
    private var opening: Job? = null
    private var trying: Job? = null
    private var shaping: Job? = null
    private var forgetting: Job? = null
    private var arriving: String? = null

    /** O nome que a gravação em curso vai receber. */
    private var naming = ""

    /** A fita que esta gravação tirou da tela: volta se ninguém tocar nada. */
    private var replaced: Draft? = null

    /** Ids das fitas que estão no disco e ainda não entraram em Minhas músicas. */
    private val stored = HashSet<String>()

    /** O que cada timbre pede ao teremim. Medir leva um instante, e a pessoa vai e volta entre os mesmos. */
    private val evenness = HashMap<String, Evenness>()
    private var chordNotes: List<Int> = emptyList()
    private var chordDown = 0.0
    private var chordEnd: Job? = null

    /** O que cada canal toca agora. Vazio ao entrar na tela, porque outra área pode ter usado os mesmos canais. */
    private val voiced = HashMap<Int, String>()

    init {
        scope.launch {
            val saved = data.preferences.settings.first()
            restored = true
            scope.launch { bringBack(saved.noteStand.tape) }
            // Quem já mexeu em algo antes de o disco responder fica com o que escolheu.
            if (touched) return@launch
            val stand = saved.noteStand
            tab = NotesTab.entries.firstOrNull { it.name == stand.tab } ?: tab
            timbre = saved.lastTimbre
            scale = saved.lastScale
            thereminTimbre = stand.theremin
            snap = stand.snap
            kit = Kit.byId(stand.kit) ?: kit
            bpm = stand.bpm
            roll = stand.roll
            if (shown) voiceAll()
            coach.scale = scale.takeIf { tab == NotesTab.GRID }
        }
        scope.launch {
            data.timbres.observe().collect { list ->
                val changed = list.filter { it !in mine }
                changed.forEach { sounds.bring(it) }
                mine = list
                changed.forEach { t -> voiced.entries.removeAll { it.value == t.id }; evenness.remove(t.id) }
                if (shown) voiceAll()
            }
        }
    }

    // ---- a tela ----

    internal fun enter() {
        shown = true
        voiced.clear()
        hub.warmUp()
        repeat(LiveNotes.CHANNELS) { hub.engine.live.setChannel(ChannelControl.REVERB, ROOM, LiveNotes.FIRST_CHANNEL + it) }
        voiceAll()
        lay()
        coach.think()
        arriving?.let(::tryOut)
        arriving = null
    }

    internal fun leave() {
        if (!shown) return
        shown = false
        rest()
        if (deck.playing.value) hub.pause(deck)
        theremin.reset()
        repeat(LiveNotes.CHANNELS) { hub.engine.live.setChannel(ChannelControl.REVERB, 0f, LiveNotes.FIRST_CHANNEL + it) }
        hub.coolDown()
    }

    /** A tela deixou de ser vista: nada fica soando, a gravação vira fita, e o que "Completar" ainda ia tocar não começa sozinho. */
    internal fun rest() {
        if (recording) endRecording() else hush()
        if (!completing) return
        shaping?.cancel()
        // Cancelado antes de começar, o trabalho não chega ao fim que desligaria isto.
        completing = false
    }

    /** Solta tudo o que está preso, quando a superfície de tocar sai de vista. */
    internal fun hush() {
        hand.liftAll()
        beats.liftAll()
        theremin.liftAll(now())
        trying?.cancel()
        endChord()
        hub.engine.live.releaseAll(CHORD_CHANNEL)
    }

    fun show(tab: NotesTab) {
        if (tab == this.tab) return
        touched = true
        hush()
        // Os canais que o teremim pegou emprestados voltam limpos para o teclado, a bateria e os acordes.
        if (this.tab == NotesTab.THEREMIN) theremin.reset(BORROWED)
        this.tab = tab
        coach.scale = scale.takeIf { tab == NotesTab.GRID }
        voiceAll()
        saveStand { it.copy(tab = tab.name) }
    }

    // ---- escolhas ----

    /** O timbre da aba aberta. */
    val current: String
        get() = when (tab) {
            NotesTab.THEREMIN -> thereminTimbre
            NotesTab.DRUMS -> kit.id
            else -> timbre
        }

    /**
     * Vale para a aba aberta. Um timbre pedido na Bateria, que só toca conjuntos, abre o Teclado, e um conjunto pedido fora dela abre a
     * Bateria.
     */
    fun choose(id: String) {
        touched = true
        // Antes da troca: a nota presa acaba com o som em que nasceu.
        hush()
        val set = Kit.byId(id)
        if (set != null) show(NotesTab.DRUMS) else if (tab == NotesTab.DRUMS) show(NotesTab.KEYS)
        when {
            set != null -> {
                kit = set
                saveStand { it.copy(kit = id) }
            }
            tab == NotesTab.THEREMIN -> {
                thereminTimbre = id
                saveStand { it.copy(theremin = id) }
            }
            else -> {
                timbre = id
                scope.launch { data.preferences.update { it.copy(lastTimbre = id) } }
            }
        }
        voiceAll()
    }

    /** Um timbre que chegou de outra área: fica escolhido e, com a tela aberta, se apresenta em três notas. */
    fun welcome(id: String) {
        choose(id)
        if (shown) tryOut(id) else arriving = id
    }

    /** Uma amostra de [id], sem trocar o timbre da tela. */
    internal fun tryOut(id: String) {
        trying?.cancel()
        hub.engine.live.releaseAll(CHORD_CHANNEL)
        trying = scope.launch {
            if (tab == NotesTab.THEREMIN) theremin.reset(listOf(CHORD_CHANNEL))
            withContext(Dispatchers.IO) { hub.bank.prepare(id) { isActive } }
            voice(CHORD_CHANNEL, id)
            val drums = Kit.byId(id) != null
            val notes = if (drums) TASTE_DRUMS else sampleNotes(id)
            var last = LiveNotes.NONE
            try {
                notes.forEachIndexed { i, midi ->
                    if (i > 0) delay(if (drums) 170 else 190)
                    hub.engine.live.release(last)
                    last = hub.note(midi.toFloat(), 0.8f, CHORD_CHANNEL)
                    hear(midi)
                }
                delay(if (Timbres[id]?.sustains == false) 900 else 650)
            } finally {
                hub.engine.live.release(last)
            }
        }
    }

    /** Três notas de um acorde maior, na região em que o timbre soa melhor. */
    private fun sampleNotes(id: String): List<Int> {
        val info = Timbres[id]
        val middle = if (info == null) 60 else {
            ((info.low + info.high) / 2).coerceIn(info.low, info.high - 7).let { minOf(it, maxOf(60, info.low)) }
        }
        val base = middle - middle.mod(12) + if (middle.mod(12) > 6 && (info == null || middle + 12 <= info.high)) 12 else 0
        val start = if (info != null && base < info.low) base + 12 else base
        return listOf(start, start + 4, start + 7)
    }

    fun tune(scale: Scale) {
        if (scale == this.scale) return
        touched = true
        hand.liftAll()
        this.scale = scale
        coach.scale = scale.takeIf { tab == NotesTab.GRID }
        scope.launch { data.preferences.update { it.copy(lastScale = scale) } }
    }

    fun snapTo(value: Float) {
        snap = value.coerceIn(0f, 1f)
    }

    fun pace(value: Int) {
        bpm = value.coerceIn(SLOWEST, FASTEST)
    }

    fun rollBy(value: Int) {
        roll = value
        settle()
    }

    /** O dedo soltou o controle: agora vale gravar. */
    internal fun settle() = saveStand { it.copy(snap = snap, bpm = bpm, roll = roll) }

    private fun saveStand(change: (NoteStand) -> NoteStand) {
        scope.launch { data.preferences.update { it.copy(noteStand = change(it.noteStand)) } }
    }

    private fun voiceAll() {
        if (!shown) return
        hand.reach = glideReach(Timbres[timbre])
        voice(Hand.CHANNEL, timbre)
        voice(CHORD_CHANNEL, chordTimbre(timbre))
        voice(Beats.CHANNEL, kit.id)
        theremin.evenness = evenness[thereminTimbre]
        opening?.cancel()
        opening = scope.launch {
            loading = true
            withContext(Dispatchers.IO) { hub.bank.prepare(current) { isActive } }
            voice(Hand.CHANNEL, timbre)
            loading = false
            // Os outros vêm depois, sem fazer ninguém esperar.
            withContext(Dispatchers.IO) {
                listOf(timbre, chordTimbre(timbre), kit.id, thereminTimbre).forEach { hub.bank.prepare(it) { isActive } }
            }
            val sung = thereminTimbre
            if (tab != NotesTab.THEREMIN || sung in evenness) return@launch
            theremin.evenness = Evenness.measure(hub.bank, sung, Span.middle(Timbres[sung])).also { evenness[sung] = it }
        }
    }

    /** Uma brincadeira que virou nota ainda vai ser gravada, e a tela não espera por isso: até lá o canal fica com o som de antes. */
    private fun voice(channel: Int, id: String) {
        if (!hub.bank.ready(id)) return
        if (voiced.put(channel, id) != id) hub.bank.assign(hub.engine, channel, if (Kit.byId(id) != null) Role.DRUMS else Role.MELODY, id)
    }

    // ---- tocar ----

    private fun onNote(midi: Int, force: Float) {
        recorder?.on(PartKey(Role.MELODY, timbre), midi, force, now())
        coach.on(midi, force)
        hear(midi)
    }

    private fun onNoteEnd(midi: Int) {
        recorder?.off(Role.MELODY, midi, now())
        coach.off(midi)
    }

    private fun onHit(drum: Drum, force: Float, at: Double) {
        recorder?.on(PartKey(Role.DRUMS, kit.id), drum.midi, force, at)
        hear(drum.midi)
        struck[drum.ordinal] = force
        hits++
    }

    private val struck = FloatArray(Drum.entries.size)

    /** Anda a cada batida, também nas da rajada. */
    internal var hits by mutableIntStateOf(0)
        private set

    /** A força da batida que a tela ainda não mostrou, ou zero. */
    internal fun takeHit(drum: Drum): Float = struck[drum.ordinal].also { struck[drum.ordinal] = 0f }

    internal fun hit(finger: Long, drum: Drum, force: Float) =
        beats.press(finger, drum, force, { roll }) { 60_000.0 / bpm / roll }

    /** A tela guarda a cor da última nota até um instante depois do silêncio. */
    private fun hear(midi: Int) {
        heard = midi
        if (fading?.isActive == true) return
        fading = scope.launch {
            var last: Int? = null
            while (hand.busy || beats.busy || theremin.busy || lit.isNotEmpty() || heard != last) {
                last = heard
                delay(GLOW_MILLIS)
            }
            heard = null
        }
    }

    /** Toca um acorde sugerido. Ele soa enquanto o dedo fica, e pelo menos um instante. */
    internal fun pressChord(suggestion: ChordSuggestion) {
        endChord()
        val sound = chordTimbre(timbre)
        voice(CHORD_CHANNEL, sound)
        trying?.cancel()
        chordDown = now()
        chordNotes = suggestion.voicing
        chordIds = suggestion.voicing.map { hub.note(it.toFloat(), 0.62f, CHORD_CHANNEL) }
        lit = suggestion.voicing.toSet()
        suggestion.voicing.forEach {
            recorder?.on(PartKey(Role.HARMONY, sound), it, 0.62f, now())
            coach.on(it, 0.62f, suggestion.chord)
        }
        hear(suggestion.voicing.first())
    }

    private var chordIds: List<Int> = emptyList()

    internal fun releaseChord() {
        chordEnd?.cancel()
        chordEnd = scope.launch {
            delay(((chordDown + CHORD_SECONDS - now()) * 1000).toLong().coerceAtLeast(0))
            endChord()
        }
    }

    private fun endChord() {
        chordEnd?.cancel()
        chordIds.forEach(hub.engine.live::release)
        chordNotes.forEach {
            recorder?.off(Role.HARMONY, it, now())
            coach.off(it)
        }
        chordIds = emptyList()
        chordNotes = emptyList()
        lit = emptySet()
    }

    // ---- gravar e completar ----

    /** Começa a gravar ou para. [title] é o nome que a gravação recebe. */
    fun toggleRecording(title: String) {
        if (recording) return endRecording()
        if (deck.playing.value) hub.pause(deck)
        shaping?.cancel()
        replaced = draft
        draft?.let(::remove)
        naming = title
        val from = now()
        recorder = Recorder(from)
        recordedFrom = from
    }

    private fun endRecording() {
        val running = recorder ?: return
        hush()
        recorder = null
        recordedFrom = null
        val recorded = running.stop(now())
        if (recorded == null) {
            replaced?.let(::restore)
            return
        }
        forget()
        shaping = scope.launch {
            val made = withContext(Dispatchers.Default) {
                val groove = recorded.groove()
                Draft(recorded.song(UUID.randomUUID().toString(), naming, groove, 0f), recorded, groove, 0f)
            }
            draft = made
            store()
            deck.open(made.song, play = false)
        }
    }

    /** A fita vai para o disco a cada mudança: se o Android encerrar o app, ela está lá na volta. A que não pode mais voltar sai dele. */
    private fun store() {
        draft?.song?.let {
            data.songs.autosave(it, SongOrigin.RECORDED)
            stored += it.id
        }
        val kept = draft ?: replaced
        saveStand { it.copy(tape = kept?.song?.id) }
        scope.launch { data.tape.save(kept?.tape()) }
        val lost = stored - listOfNotNull(draft, replaced, removed).mapTo(HashSet()) { it.song.id }
        if (lost.isEmpty()) return
        stored -= lost
        scope.launch { lost.forEach { data.songs.discardDraft(it) } }
    }

    /** A fita [id], de quando o Android encerrou o app. */
    private suspend fun bringBack(id: String?) {
        val song = id?.let { data.songs.load(it) }
        val tape = data.tape.load()?.takeIf { it.song == id }
        if (song != null && draft == null && !recording) {
            draft = if (tape == null) Draft(song) else Draft(song, Recording(tape), tape.groove, tape.strength)
            stored += song.id
            if (shown) lay()
        }
        // As que ficaram no meio do caminho quando o app foi encerrado.
        val lost = data.songs.observeDrafts().first().filter { it.origin == SongOrigin.RECORDED && it.id !in stored }
        lost.forEach { data.songs.discardDraft(it.id) }
    }

    /** Põe a fita no tocador, se outra ainda está nele. A que veio do disco só abre com a área na tela: abrir carrega gravações. */
    private fun lay() {
        val song = draft?.song ?: return
        if (deck.state.value.cue?.id != song.id) deck.open(song, play = false)
    }

    /** O quanto as notas vão para a grade, de 0 a 1. */
    internal fun tighten(strength: Float) = reshape { it.copy(strength = strength.coerceIn(0f, 1f)) }

    internal fun doubleTime() = reshape { it.copy(groove = it.groove?.doubled()) }

    internal fun halfTime() = reshape { it.copy(groove = it.groove?.halved()) }

    /** Muda o andamento para [bpm]. Com [tapped], ele veio do dedo batendo no ritmo, e o número certo é procurado em volta. */
    internal fun setTempo(bpm: Double, tapped: Boolean = false) = reshape { draft ->
        val groove = draft.groove ?: return@reshape draft
        draft.copy(groove = draft.recording?.groove(bpm.coerceIn(TEMPOS), tapped, groove))
    }

    /** Um número inteiro para cima ou para baixo. */
    internal fun nudgeTempo(step: Int) = draft?.groove?.let { setTempo((it.bpm.roundToInt() + step).toDouble()) } ?: Unit

    internal fun count(beats: Int) = reshape { it.copy(groove = it.groove?.counted(beats)) }

    /** O primeiro tempo do compasso anda [steps] casas da grade. */
    internal fun shift(steps: Int) = reshape { it.copy(groove = it.groove?.shifted(steps)) }

    /** O ajuste aparece na hora, e a música refeita chega um instante depois. */
    private fun reshape(change: (Draft) -> Draft) {
        val next = change(draft ?: return)
        val recorded = next.recording ?: return
        val groove = next.groove ?: return
        draft = next
        shaping?.cancel()
        shaping = scope.launch {
            // O dedo no controle pede dezenas de versões por segundo.
            delay(40)
            val song = withContext(Dispatchers.Default) { recorded.song(next.song.id, next.song.title, groove, next.strength) }
            draft = next.copy(song = song)
            store()
            deck.replace(song)
        }
    }

    /** Escreve mais quatro compassos do que foi tocado, e toca a partir deles. */
    fun complete(title: String) {
        if (completing || recording) return
        completing = true
        hush()
        forget()
        shaping?.cancel()
        shaping = scope.launch {
            try {
                val (song, from) = coach.complete(UUID.randomUUID().toString(), title, timbre) ?: return@launch
                draft = Draft(song)
                store()
                deck.open(song, play = false)
                if (deck.state.first { it.cue?.id == song.id && !it.loading }.failed) return@launch
                deck.seekTick(from.toDouble())
                hub.play(deck)
            } finally {
                completing = false
            }
        }
    }

    internal fun discard() {
        shaping?.cancel()
        if (deck.playing.value) hub.pause(deck)
        draft?.let(::remove)
    }

    /** Traz de volta a fita que saiu. Desiste do que se começou a gravar no lugar dela. */
    internal fun undoRemove() {
        hush()
        recorder = null
        recordedFrom = null
        restore(removed ?: return)
    }

    private fun remove(old: Draft) {
        draft = null
        removed = old
        store()
        forgetting?.cancel()
        forgetting = scope.launch {
            delay(UNDO_MILLIS)
            removed = null
            store()
        }
    }

    private fun restore(old: Draft) {
        forget()
        draft = old
        store()
        deck.open(old.song, play = false)
    }

    private fun forget() {
        forgetting?.cancel()
        removed = null
        replaced = null
    }

    /** Guarda e entrega o id para a área Criar abrir. */
    internal fun send(onSaved: (String) -> Unit) {
        val song = draft?.song ?: return
        if (deck.playing.value) hub.pause(deck)
        scope.launch {
            sounds.measure(song)
            data.songs.save(withContext(Dispatchers.Default) { song.finished() }, SongOrigin.RECORDED)
            draft = null
            store()
            onSaved(song.id)
        }
    }

    internal companion object {
        const val CHORD_CHANNEL = LiveNotes.FIRST_CHANNEL + 2
        private val BORROWED = listOf(Hand.CHANNEL, Beats.CHANNEL, CHORD_CHANNEL)
        const val SLOWEST = 50
        const val FASTEST = 200

        /** Os andamentos que se pode dar a uma gravação. */
        val TEMPOS = 30.0..300.0
        val ROLLS = listOf(2, 3, 4, 6, 8)

        /** Um pouco de sala: sem ela, o som seco cola no ouvido. */
        const val ROOM = 0.14f
        const val GLOW_MILLIS = 900L
        const val CHORD_SECONDS = 0.7
        const val UNDO_MILLIS = 8_000L
        private val TASTE_DRUMS = listOf(Drum.KICK, Drum.HAT_CLOSED, Drum.SNARE, Drum.HAT_OPEN).map { it.midi }
    }
}
