package app.ressoa.feature.editor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ressoa.data.RessoaData
import app.ressoa.data.SongOrigin
import app.ressoa.data.UserTimbre
import app.ressoa.engine.ChannelControl
import app.ressoa.engine.LiveNotes
import app.ressoa.playback.SongDeck
import app.ressoa.playback.SoundHub
import app.ressoa.sound.ui.TimbreTaste
import app.ressoa.sound.ui.UserSounds
import app.ressoa.theory.Drum
import app.ressoa.theory.Key
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.edit.Clip
import app.ressoa.theory.edit.SongEditor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID
import kotlin.math.abs

/** O que a pessoa precisa saber sobre a música que abriu. */
internal sealed interface Notice {
    /** Ela virou uma cópia. */
    data object Copied : Notice

    /** O mesmo, e as faixas parecidas se juntaram em [tracks]. */
    data class Joined(val tracks: Int) : Notice
}

/** A nota ou a peça em que o dedo mexe agora, para a tela dizer o nome dela. */
internal data class Touched(val pitch: Int, val velocity: Int)

/** Uma nota achada perto do dedo. Em [edge], ele pegou a ponta; em [inside], está mesmo em cima dela. */
internal class Hit(val note: Note, val edge: Boolean, val inside: Boolean)

/**
 * A música aberta no editor. [deck] é o mesmo da área Criar: ao voltar, ela continua tocando do mesmo ponto.
 *
 * Toda mudança vale na hora: o tocador recebe a música nova e ela se salva sozinha. No arrasto, isso acontece quando o dedo sai.
 */
@Stable
class EditorState(
    private val hub: SoundHub, internal val deck: SongDeck, private val data: RessoaData, private val scope: CoroutineScope,
    private val sounds: UserSounds,
    /** Uma música do catálogo, que se abre para ouvir e vira cópia na primeira mudança. */
    private val catalog: suspend (String) -> Song? = { null },
) {
    /** Nulo até a música abrir. */
    internal var editor by mutableStateOf<SongEditor?>(null)
        private set
    internal var failed by mutableStateOf(false)
        private set

    /** A faixa à vista. */
    internal var track by mutableIntStateOf(0)
        private set
    internal var grid by mutableStateOf(Grid.SIXTEENTH)
    internal var clip by mutableStateOf<Clip?>(null)
        private set
    internal var notice by mutableStateOf<Notice?>(null)

    /** A cópia que nasceu da música pedida em [open], para a tela voltar a ela, e não à original, se o sistema a refizer. */
    internal var copyId by mutableStateOf<String?>(null)
        private set

    /** Faixas caladas só para ouvir: não muda a música, e acaba ao sair do editor. */
    internal var silent by mutableStateOf(emptySet<Int>())
        private set
    internal var touched by mutableStateOf<Touched?>(null)

    /** A música que o tocador e o disco já têm: durante um arrasto, a de antes dele. */
    internal var sent by mutableStateOf<Song?>(null)
        private set

    /** Mostra as fileiras de todas as peças, e não só das que a música usa. */
    internal var allDrums by mutableStateOf(false)
    internal val view = BoardView()

    /** Os timbres que a pessoa criou. Nulo até a primeira leitura do disco. */
    internal var mine by mutableStateOf<List<UserTimbre>?>(null)
        private set
    private val taste = TimbreTaste(hub, sounds, scope)

    init {
        scope.launch { data.timbres.observe().collect { mine = it } }
    }

    internal val song: Song? get() = editor?.song
    internal val current: Track? get() = song?.tracks?.getOrNull(track)
    internal val isDrums: Boolean get() = current?.role == Role.DRUMS

    /** As notas escolhidas na faixa à vista. */
    internal val chosen: Set<Note> get() = editor?.selection?.takeIf { it.track == track }?.notes.orEmpty()

    private var asked: String? = null

    /** A música não é da pessoa: mudar exige uma cópia. */
    private var borrowed = false
    private var copyTitle: (String) -> String = { it }

    /** A cópia que um arrasto em andamento pediu. Só vira música da pessoa quando ele termina com alguma mudança. */
    private var pending: PendingCopy? = null
    private var opening: Job? = null

    /** O tamanho da última nota escrita ou escolhida, que é o da próxima. */
    private var length = Grid.EIGHTH.ticks

    // Abrir e fechar.

    /** Abre a música [id]. [copyTitle] dá nome à cópia de uma música que não é da pessoa. */
    fun open(id: String, copyTitle: (String) -> String) {
        this.copyTitle = copyTitle
        if (id == asked) return
        asked = id
        copyId = null
        // A música de antes não pode ficar à mão enquanto esta não chega: a mudança iria para a errada.
        if (editor?.song?.id != id) editor = null
        opening?.cancel()
        opening = scope.launch {
            val mine = data.songs.load(id)
            val song = mine ?: try {
                catalog(id)
            } catch (_: IOException) {
                // Nem da pessoa nem do catálogo: ela foi apagada em outro lugar.
                null
            }
            borrowed = mine == null
            failed = song == null
            notice = null
            // Reabrir a mesma música, sem mudança feita por fora, devolve também o que dava para desfazer.
            if (song != null && song == editor?.song) {
                sent = song
                handToDeck(song)
                meetNeedle()
                return@launch
            }
            editor = song?.let(::SongEditor)
            if (song == null) return@launch
            sent = song
            val goesOn = handToDeck(song)
            view.reset()
            if (goesOn) meetNeedle()
            show(song.tracks.indexOfFirst { it.role == Role.MELODY }.coerceAtLeast(0))
        }
    }

    /** Falso quando o tocador estava com outra música: esta começa do começo. */
    private fun handToDeck(song: Song): Boolean {
        val now = deck.state.value
        when {
            now.original == song -> Unit
            now.cue?.id == song.id -> deck.replace(song)
            else -> {
                if (deck.playing.value) deck.toggle()
                deck.open(song, play = false)
                return false
            }
        }
        return true
    }

    /** A placa abre onde a agulha está. Se a música já acabou, as duas vão para o começo, que é de onde ela volta a tocar. */
    private fun meetNeedle() {
        if (!deck.playing.value && (deck.transport.value.ended || cursor() >= bars.length)) seek(0)
        view.revealFirst(cursor())
    }

    /** A tela saiu: o que estava calado volta a soar, e a última mudança vai para o disco. */
    fun close() {
        endDrag()
        asked = null
        hush()
        view.halt()
        touched = null
        silence(emptySet())
        scope.launch { data.songs.flush() }
    }

    internal fun warmUp() = hub.warmUp()
    internal fun coolDown() = hub.coolDown()

    // Mudanças.

    private fun change(how: (SongEditor) -> SongEditor) {
        own()
        put(how(editor ?: return))
    }

    private fun put(next: SongEditor) {
        val before = editor
        if (next === before) return
        editor = next
        val was = before?.song?.tracks.orEmpty()
        val now = next.song.tracks
        if (was.size != now.size) {
            // Faixa que entrou ou saiu no meio empurra as outras: cada calada continua sendo a mesma.
            silence(silent.mapNotNullTo(HashSet()) { old -> now.indexOfFirst { it === was.getOrNull(old) }.takeIf { it >= 0 } })
            track = track.coerceIn(0, now.lastIndex.coerceAtLeast(0))
            view.steps = isDrums
        }
        if (!next.isDragging) {
            keepCopy()
            send()
        }
    }

    private fun send() {
        val song = editor?.song ?: return
        if (song == sent) return
        sent = song
        deck.replace(song)
        data.songs.autosave(song, mine = true)
    }

    /** Música do catálogo, ou com mais faixas do que o editor mexe, só muda em uma cópia. */
    private fun own() {
        // Num arrasto, a cópia espera o fim dele.
        if (pending != null) return
        makeCopy()
        keepCopy()
    }

    /** Troca a música do editor por uma cópia, só na memória. [keepCopy] a guarda, e [dropCopy] volta atrás. */
    private fun makeCopy() {
        val now = editor ?: return
        val many = now.song.tracks.size > SongEditor.MAX_TRACKS
        if (!borrowed && !many) return
        val fitted = fitTracks(now.song)
        val copy = fitted.song.copy(id = UUID.randomUUID().toString(), title = copyTitle(now.song.title))
        val chosen = now.selection
        pending = PendingCopy(copy, now, track, silent, borrowed, if (many) Notice.Joined(copy.tracks.size) else Notice.Copied)
        track = fitted.place.getOrElse(track) { 0 }
        editor = SongEditor(copy).let { if (chosen.isEmpty) it else it.select(fitted.place[chosen.track], chosen.notes) }
        silent = silent.mapTo(HashSet()) { fitted.place[it] }
        borrowed = false
        sent = copy
    }

    private fun keepCopy() {
        val made = pending ?: return
        pending = null
        val copy = made.song
        notice = made.notice
        copyId = copy.id
        asked = copy.id
        deck.setSilentTracks(silent)
        deck.replace(copy)
        // Entra na fila já, antes da mudança que a fez nascer: depois, passaria por cima dela.
        scope.launch(start = CoroutineStart.UNDISPATCHED) { data.songs.save(copy, SongOrigin.EDITED, made.of.song.id) }
    }

    /** O arrasto não mudou nada: a música volta a ser a que se abriu. */
    private fun dropCopy() {
        val made = pending ?: return
        pending = null
        editor = made.of
        track = made.track
        silent = made.silent
        borrowed = made.borrowed
        sent = made.of.song
    }

    internal fun undo() = editor?.let { put(it.undo()) } ?: Unit
    internal fun redo() = editor?.let { put(it.redo()) } ?: Unit

    internal fun startDrag() {
        // Um controle que ainda esperava parar termina aqui: contando depois, ele encerraria este arrasto no meio.
        if (settling?.isActive == true) endDrag()
        makeCopy()
        editor?.let { put(it.beginDrag()) }
    }

    private var settling: Job? = null

    /** Um controle deslizante que se mexe: um passo só de desfazer. Pelo teclado ninguém avisa o fim, então parar também conta. */
    private fun slide(how: (SongEditor) -> SongEditor) {
        change { how(it.beginDrag()) }
        settling?.cancel()
        settling = scope.launch {
            delay(SETTLE_MILLIS)
            endDrag()
        }
    }

    internal fun endDrag() {
        settling?.cancel()
        val next = editor?.endDrag() ?: return
        if (next.song == pending?.song) dropCopy() else put(next)
    }

    internal fun cancelDrag() {
        if (pending != null) dropCopy() else editor?.let { put(it.cancelDrag()) }
    }

    // Notas.

    internal fun select(notes: Collection<Note>) {
        editor = editor?.select(track, notes)
        notes.singleOrNull()?.let { length = it.length }
    }

    internal fun selectAll() {
        editor = editor?.selectAll(track)
    }

    internal fun selectArea(area: Area) {
        editor = editor?.selectArea(track, area.fromTick until maxOf(area.toTick, area.fromTick + 1), area.low..area.high)
    }

    internal fun clearSelection() {
        if (editor?.selection?.isEmpty == false) editor = editor?.clearSelection()
    }

    /** Nota nova em [start], com o tamanho da última. */
    internal fun addNote(start: Int, pitch: Int) {
        change { it.add(track, Note(start, maxOf(length, grid.ticks), pitch, VELOCITY)) }
        preview(pitch, VELOCITY)
    }

    /** Nota riscada com o dedo: a cada movimento ela é refeita inteira. Sem [until], fica com o tamanho da última. */
    internal fun drawNote(start: Int, until: Int?, pitch: Int) {
        val long = until?.let { (it - start).coerceAtLeast(grid.ticks) } ?: maxOf(length, grid.ticks)
        val note = Note(start, long, pitch, VELOCITY)
        if (chosen.singleOrNull() == note) return
        val higher = chosen.singleOrNull()?.pitch != pitch
        editor?.let { put(it.cancelDrag().beginDrag().add(track, note)) }
        if (until != null) length = long
        if (higher) preview(pitch, VELOCITY)
    }

    internal fun move(ticks: Int, semitones: Int) = change { it.move(ticks, semitones) }

    /** Leva a ponta da nota até [ticks] de distância de onde estava. */
    internal fun stretch(ticks: Int) {
        change { it.stretch(ticks, grid.ticks) }
        chosen.singleOrNull()?.let { length = it.length }
    }

    /** Nota nova na agulha, para quem escreve sem ver a placa: no primeiro lugar vago, com a altura da nota mais próxima. */
    internal fun addAtNeedle() {
        val notes = current?.notes ?: return
        val from = bars.floor(cursor(), grid)
        val pitch = chosen.singleOrNull()?.pitch ?: notes.minByOrNull { abs(it.start - from) }?.pitch
            ?: (MIDDLE_C + (song?.key?.tonic ?: 0))
        val taken = notes.filter { it.pitch == pitch }
        val start = generateSequence(from) { it + grid.ticks }.first { at -> taken.none { at >= it.start && at < it.end } }
        addNote(start, pitch)
    }

    internal fun erase(note: Note) = change { it.remove(track, listOf(note)) }
    internal fun eraseSelection() = change { it.deleteSelection() }
    internal fun setVelocity(velocity: Int) = slide { it.setVelocity(velocity) }

    internal fun copy() {
        editor?.copy()?.let { clip = it }
    }

    internal fun cut() {
        copy()
        eraseSelection()
    }

    /** Cola a partir de onde a agulha está. */
    internal fun paste() {
        val clip = clip ?: return
        val at = bars.floor(cursor(), grid)
        change { it.paste(clip, track, at) }
        view.reveal(at)
    }

    /** O recorte serve nesta faixa: nota não entra em bateria, nem batida fora dela. */
    internal val canPaste: Boolean get() = clip?.drums == isDrums

    // Bateria.

    internal fun rows(): List<Drum> {
        val song = song ?: return emptyList()
        return drumRows(song, track, allDrums)
    }

    /** Liga o passo com a força dada, ou desliga com zero. As batidas que já estão nele só mudam de força: a hora é a de quem tocou. */
    internal fun setStep(drum: Drum, bar: Int, column: Int, velocity: Int) = change {
        val from = bars.starts[bar] + column * grid.ticks
        val old = steps.of(drum, from)
        val new = when {
            velocity <= 0 -> emptyList()
            old.isEmpty() -> listOf(Note(from, grid.ticks / 2, drum.midi, velocity))
            else -> old.map { hit -> hit.copy(velocity = velocity) }
        }
        it.replace(track, old, new)
    }

    /** A força do passo, ou zero se ele está vazio. */
    internal fun step(drum: Drum, bar: Int, column: Int): Int =
        steps.of(drum, bars.starts[bar] + column * grid.ticks).maxOfOrNull { it.velocity } ?: 0

    // Música.

    /** O compasso da agulha. */
    internal val barAtCursor: Int get() = bars.index(cursor()).coerceAtMost(bars.count - 1)

    internal fun duplicateBar() {
        val bar = barAtCursor
        change { it.duplicateBar(bar) }
    }

    internal fun setKey(key: Key) = change { it.setKey(key) }
    internal fun setTempo(bpm: Double) = slide { it.setTempo(bpm) }
    internal fun setSwing(amount: Float) = slide { it.setSwing(amount) }

    // Faixas.

    /** Mostra a faixa [index]. Se as notas dela estão fora da vista, a placa sobe ou desce até elas. */
    internal fun show(index: Int) {
        val song = song ?: return
        track = index.coerceIn(0, song.tracks.lastIndex.coerceAtLeast(0))
        clearSelection()
        touched = null
        view.steps = isDrums
        val timbre = current?.timbre ?: return
        scope.launch(Dispatchers.IO) {
            sounds.bring(timbre)
            hub.bank.prepare(timbre)
        }
        view.held = false
        unframed = !isDrums
        frame()
    }

    /** A faixa mudou, e a placa ainda não foi à altura das notas dela. */
    private var unframed = false

    /** Mostra inteiras as notas do trecho à vista. Se a placa ainda não tem tamanho, fica para quando tiver. */
    internal fun frame() {
        if (!unframed || view.height == 0f) return
        unframed = false
        val marks = marks(track)
        if (marks.size == 0) return
        // Se a faixa cala no trecho, valem as notas de quando ela volta ou, depois da última, as primeiras.
        val quiet = marks.span(view.left, view.right) == null
        val from = if (quiet) marks.start[marks.start.indexOfFirst { it >= view.left }.coerceAtLeast(0)].toDouble() else view.left
        val to = from + view.right - view.left
        val all = marks.span(from, to) ?: return
        if (view.sees(all)) return
        view.frame(all) { rows ->
            // Não cabem todas: as que soam a partir da agulha vêm primeiro.
            val cursor = cursor().toDouble().takeIf { it in from..to }
            cursor?.let { marks.reach(it, to, rows) } ?: marks.reach(from, to, rows) ?: all
        }
    }

    private val chase = Chase()

    /** Enquanto toca, sobe ou desce a placa se uma nota que vem sairia da vista. */
    internal fun follow(needle: Double, bpm: Double, seconds: Float) {
        if (isDrums || view.held) return
        chase.next(marks(track), needle, needle + bpm / 60 * Song.PPQ * AHEAD_SECONDS, view.right, view.rows, view.whole)?.let(view::aim)
        view.glideUp(seconds)
    }

    internal fun addTrack(role: Role) {
        change { it.addTrack(role, role.firstTimbre) }
        show(song?.tracks?.lastIndex ?: 0)
    }

    /** A última não sai: música sem faixa nenhuma não toca. */
    internal val canRemoveTrack: Boolean get() = (song?.tracks?.size ?: 0) > 1

    internal fun removeTrack(index: Int) {
        if (canRemoveTrack) changeTrack(index) { editor, at -> editor.removeTrack(at) }
    }

    internal fun renameTrack(index: Int, name: String) = changeTrack(index) { editor, at -> editor.rename(at, name.trim()) }

    internal fun setTimbre(index: Int, timbre: String) {
        val before = song?.tracks?.getOrNull(index)?.timbre ?: return
        // Com som medido, que é o caso de todos os do app, a troca acontece já; a medida de um da pessoa espera fora desta thread.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            sounds.measure(before)
            sounds.measure(timbre)
            if (song?.tracks?.getOrNull(index)?.timbre == before) changeTrack(index) { editor, at -> editor.setTimbre(at, timbre) }
        }
        // O tocador abre só as gravações das notas que a faixa já tem; as que a pessoa ainda vai escrever pedem todas.
        scope.launch(Dispatchers.IO) {
            sounds.bring(timbre)
            hub.bank.prepare(timbre)
        }
    }

    /** Deixa ouvir [timbre] com as notas da faixa [index] perto da agulha, sem mudar a música. */
    internal fun tryTimbre(index: Int, timbre: String) {
        val track = song?.tracks?.getOrNull(index) ?: return
        hush()
        taste.play(track, timbre, cursor(), deck.transport.value.transpose)
    }

    /** O volume e o lado soam durante o arrasto sem recomeçar as notas; a música só muda quando o dedo sai. */
    internal fun setGain(index: Int, gainDb: Float) {
        dragTrack(index) { editor, at -> editor.setGain(at, gainDb) }
        deck.tryTrack(index, ChannelControl.GAIN_DB, gainDb)
    }

    internal fun setPan(index: Int, pan: Float) {
        dragTrack(index) { editor, at -> editor.setPan(at, pan) }
        deck.tryTrack(index, ChannelControl.PAN, pan)
    }

    private fun dragTrack(index: Int, how: (SongEditor, Int) -> SongEditor) {
        val place = placeOf(index)
        slide { how(it, place()) }
    }

    private fun changeTrack(index: Int, how: (SongEditor, Int) -> SongEditor) {
        val place = placeOf(index)
        change { how(it, place()) }
    }

    /** Se a mudança fizer nascer uma cópia com faixas unidas, [index] passa a ser a faixa em que a dele entrou. */
    private fun placeOf(index: Int): () -> Int {
        val song = song ?: return { index }
        return { if (this.song === song) index else fitTracks(song).place[index] }
    }

    internal fun toggleSilent(index: Int) = silence(if (index in silent) silent - index else silent + index)

    /** Só esta faixa se ouve. Pedir de novo devolve as outras. */
    internal fun toggleAlone(index: Int) = silence(if (isAlone(index)) emptySet() else others(index))

    internal fun isAlone(index: Int): Boolean = silent.isNotEmpty() && silent == others(index)

    private fun others(index: Int): Set<Int> = song?.tracks.orEmpty().indices.toSet() - index

    private fun silence(tracks: Set<Int>) {
        if (tracks == silent) return
        silent = tracks
        deck.setSilentTracks(tracks)
    }

    // Som.

    private var sounding: Int? = null
    private var hushing: Job? = null

    /** Toca [pitch] com o timbre da faixa à vista, por um instante. */
    internal fun preview(pitch: Int, velocity: Int) {
        val sound = current ?: return
        hush()
        hub.bank.assign(hub.engine, LiveNotes.FIRST_CHANNEL, sound.role, sound.timbre)
        val shift = if (sound.role == Role.DRUMS) 0 else deck.transport.value.transpose
        sounding = hub.note((pitch + shift).toFloat(), velocity / 127f)
        hushing = scope.launch {
            delay(PREVIEW_MILLIS)
            hush()
        }
    }

    private fun hush() {
        hushing?.cancel()
        taste.stop()
        sounding?.let(hub.engine.live::release)
        sounding = null
    }

    /** Onde a agulha está, no tempo em que as notas estão escritas. */
    internal fun cursor(): Int = straight.written(deck.place.value.tick).toInt()

    internal fun seek(tick: Int) {
        deck.seekTick(straight.heard(tick.coerceIn(0, bars.length)).toDouble())
        view.following = true
    }

    /** Anda [by] compassos. */
    internal fun seekBar(by: Int) {
        val at = (barAtCursor + by).coerceIn(0, bars.count - 1)
        seek(bars.starts[at])
        view.reveal(bars.starts[at])
    }

    // Contas guardadas, que o desenho lê a cada quadro. Só são refeitas quando a parte da música de que dependem muda.

    private val noteLists = arrayOfNulls<List<Note>>(MOST_TRACKS)
    private val noteMarks = arrayOfNulls<Marks>(MOST_TRACKS)

    internal fun marks(track: Int): Marks {
        val notes = song?.tracks?.getOrNull(track)?.notes ?: return Marks.NONE
        if (noteLists[track] !== notes) {
            noteMarks[track] = Marks(notes)
            noteLists[track] = notes
        }
        return noteMarks[track] ?: Marks.NONE
    }

    private var lastBars = Bars(NO_SONG)
    internal val bars: Bars
        get() {
            val song = song ?: return lastBars
            if (!lastBars.fits(song)) lastBars = Bars(song)
            return lastBars
        }

    private var lastSteps = Steps(Marks.NONE, lastBars, Grid.SIXTEENTH)

    /** As batidas da faixa à vista, na grade escolhida. */
    internal val steps: Steps
        get() {
            val marks = marks(track)
            val bars = bars
            if (lastSteps.marks !== marks || lastSteps.bars !== bars || lastSteps.grid != grid) lastSteps = Steps(marks, bars, grid)
            return lastSteps
        }

    private var lastStraight = Straight(NO_SONG, lastBars)
    private var straightOf: Triple<Bars, Float, Int>? = null
    internal val straight: Straight
        get() {
            val song = song ?: return lastStraight
            val now = Triple(bars, song.swing, song.swingGrid)
            if (straightOf != now) {
                lastStraight = Straight(song, now.first)
                straightOf = now
            }
            return lastStraight
        }

    internal companion object {
        const val VELOCITY = 96
        private const val MIDDLE_C = 60
        const val PREVIEW_MILLIS = 320L
        const val SETTLE_MILLIS = 700L

        /** A placa sai antes da nota, para já estar lá quando ela soa. */
        private const val AHEAD_SECONDS = 1.2

        /** O mesmo limite do motor. */
        const val MOST_TRACKS = 16
        private val NO_SONG = Song("", "", emptyList(), lengthTicks = Song.PPQ * 4)
    }
}

/** Uma cópia ainda na memória, com o que é preciso para desistir dela: [of] é a música de onde saiu. */
private class PendingCopy(
    val song: Song, val of: SongEditor, val track: Int, val silent: Set<Int>, val borrowed: Boolean, val notice: Notice,
)

/** As peças que ganham uma fileira: as de sempre, as que a faixa usa ou, a pedido, todas. */
internal fun drumRows(song: Song, track: Int, all: Boolean): List<Drum> {
    if (all) return Drum.entries
    val used = song.tracks.getOrNull(track)?.notes.orEmpty().mapTo(HashSet()) { it.pitch }
    return Drum.entries.filter { it.midi in used || it in SongEditor.DEFAULT_DRUMS }
}

/** O som com que uma faixa nova nasce. */
internal val Role.firstTimbre: String
    get() = when (this) {
        Role.MELODY -> "piano"
        Role.COUNTER -> "flute"
        Role.HARMONY -> "guitar"
        Role.PAD -> "pad-warm"
        Role.ARPEGGIO -> "pluck"
        Role.BASS -> "bass-round"
        Role.SUB -> "sub"
        Role.DRUMS -> Kit.ACOUSTIC.id
        Role.EFFECTS -> "fx-sweep"
    }
