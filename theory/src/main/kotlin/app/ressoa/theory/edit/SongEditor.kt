package app.ressoa.theory.edit

import app.ressoa.theory.Drum
import app.ressoa.theory.Key
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Timbres
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.mix.recast
import app.ressoa.theory.vary.ModeChange
import app.ressoa.theory.vary.Variation
import app.ressoa.theory.vary.vary

/** Notas escolhidas na faixa [track]. */
data class Selection(val track: Int, val notes: Set<Note>) {
    val isEmpty: Boolean get() = notes.isEmpty()

    companion object {
        val NONE = Selection(0, emptySet())
    }
}

/** Trecho copiado. Os tiques contam a partir da primeira nota. */
data class Clip(val notes: List<Note>, val drums: Boolean)

/** Uma fileira do sequenciador de passos: a força de cada passo, ou zero onde não há batida. */
data class StepRow(val drum: Drum, val steps: List<Int>)

/**
 * O editor de músicas. É imutável: cada operação devolve outro editor, e a tela só troca o que está mostrando.
 *
 * Desfazer guarda a música anterior, e não uma cópia dela: as faixas que a operação não tocou são o mesmo objeto nas duas.
 *
 * Arrasto: entre [beginDrag] e [endDrag] tudo vira um passo só de desfazer. Mover, esticar, força, volume, lado, andamento e
 * suingue recebem o total andado desde o começo do arrasto, e não o que andou desde o último quadro. Assim, ir até a borda e
 * voltar não entorta nada. Pintar e apagar passos ou notas se acumulam.
 *
 * Operação impossível (faixa que não existe, nona faixa) devolve o próprio editor, sem criar passo de desfazer.
 */
class SongEditor private constructor(
    private val now: State,
    private val past: List<State>,
    private val future: List<State>,
    private val drag: Drag?,
) {
    constructor(song: Song) : this(State(song, Selection.NONE), emptyList(), emptyList(), null)

    private data class State(val song: Song, val selection: Selection)

    /** [before] é o editor de antes do gesto; [origin], o ponto de onde contam os deslocamentos. */
    private class Drag(val before: SongEditor, val origin: State)

    val song: Song get() = now.song
    val selection: Selection get() = now.selection
    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()
    val canAddTrack: Boolean get() = song.tracks.size < MAX_TRACKS
    val isDragging: Boolean get() = drag != null

    fun undo(): SongEditor {
        val settled = endDrag()
        val previous = settled.past.lastOrNull() ?: return settled
        return SongEditor(previous, settled.past.dropLast(1), settled.future + settled.now, null)
    }

    fun redo(): SongEditor {
        val settled = endDrag()
        val next = settled.future.lastOrNull() ?: return settled
        return SongEditor(next, settled.past + settled.now, settled.future.dropLast(1), null)
    }

    fun beginDrag(): SongEditor = if (drag != null) this else SongEditor(now, past, future, Drag(this, now))

    fun endDrag(): SongEditor {
        val d = drag ?: return this
        // Arrasto que voltou ao ponto de partida não aconteceu: nem ocupa um passo, nem apaga o que dava para refazer.
        return if (now.song == d.before.song) d.before.showing(now.selection) else SongEditor(now, past, future, null)
    }

    /** Desiste do arrasto e volta ao que era antes dele. */
    fun cancelDrag(): SongEditor = drag?.before ?: this

    private fun showing(selection: Selection) = SongEditor(now.copy(selection = selection), past, future, drag)

    /** Mudança que se soma ao que já está na tela. */
    private fun edit(change: (State) -> State): SongEditor = commit(change(now), accumulates = true)

    /** Mudança medida a partir do começo do arrasto. */
    private fun slide(change: (State) -> State): SongEditor = commit(change(drag?.origin ?: now), accumulates = false)

    private fun commit(next: State, accumulates: Boolean): SongEditor {
        val fitted = next.copy(song = next.song.grownToFit())
        if (fitted.song == now.song) return if (fitted.selection == now.selection) this else showing(fitted.selection)
        // No arrasto o passo é sempre um só: o estado de antes dele.
        val steps = (drag?.before ?: this).let { (it.past + it.now).takeLast(MAX_STEPS) }
        return SongEditor(fitted, steps, emptyList(), drag?.let { if (accumulates) Drag(it.before, fitted) else it })
    }

    // Seleção: não muda a música, então não entra no desfazer.

    fun select(track: Int, notes: Collection<Note>): SongEditor {
        val existing = song.tracks.getOrNull(track)?.notes?.toSet().orEmpty()
        return showing(Selection(track, notes.filter { it in existing }.toSet()))
    }

    /** Todas as notas que tocam o retângulo desenhado com o dedo. */
    fun selectArea(track: Int, ticks: IntRange, pitches: IntRange): SongEditor {
        val notes = song.tracks.getOrNull(track)?.notes.orEmpty()
        return select(track, notes.filter { it.pitch in pitches && it.start <= ticks.last && it.end > ticks.first })
    }

    fun selectAll(track: Int): SongEditor = select(track, song.tracks.getOrNull(track)?.notes.orEmpty())
    fun clearSelection(): SongEditor = showing(Selection.NONE)

    // Notas.

    fun add(track: Int, note: Note): SongEditor = edit { s ->
        if (track !in s.song.tracks.indices) return@edit s
        val safe = note.safe()
        val next = s.song.withNotes(track) { it.filterNot { n -> n.start == safe.start && n.pitch == safe.pitch } + safe }
        State(next, Selection(track, setOf(safe)))
    }

    fun remove(track: Int, notes: Collection<Note>): SongEditor = edit { s ->
        val gone = notes.toSet()
        State(s.song.withNotes(track) { it.filterNot(gone::contains) }, s.selection.copy(notes = s.selection.notes - gone))
    }

    fun deleteSelection(): SongEditor = remove(selection.track, selection.notes)

    /** Move a seleção inteira. Ao encostar na borda, o grupo para junto e mantém o desenho. */
    fun move(ticks: Int, semitones: Int): SongEditor = slide { s ->
        val notes = s.selection.notes
        if (notes.isEmpty()) return@slide s
        val dt = ticks.coerceAtLeast(-notes.minOf { it.start })
        val dp = semitones.coerceIn(-notes.minOf { it.pitch }, 127 - notes.maxOf { it.pitch })
        s.changing { it.copy(start = it.start + dt, pitch = it.pitch + dp) }
    }

    /** Estica ou encolhe o fim das notas. Nenhuma fica menor que [shortest]. */
    fun stretch(ticks: Int, shortest: Int = Song.PPQ / 8): SongEditor = slide { s ->
        // Nota que já era mais curta que o mínimo não cresce sozinha só porque o dedo encostou nela.
        s.changing { it.copy(length = (it.length + ticks).coerceAtLeast(minOf(shortest, it.length))) }
    }

    fun setVelocity(velocity: Int): SongEditor = slide { s -> s.changing { it.copy(velocity = velocity.coerceIn(1, 127)) } }
    fun changeVelocity(amount: Int): SongEditor = slide { s -> s.changing { it.copy(velocity = (it.velocity + amount).coerceIn(1, 127)) } }

    /** Acerta o começo das notas escolhidas ou, sem seleção, da faixa inteira. As durações não mudam. */
    fun quantize(track: Int, grid: Int, strength: Float = 1f): SongEditor = slide { s ->
        if (grid <= 0) return@slide s
        val only = s.selection.takeIf { it.track == track && !it.isEmpty }?.notes
        val chosen = only ?: s.song.tracks.getOrNull(track)?.notes?.toSet() ?: return@slide s
        val moved = State(s.song, Selection(track, chosen)).changing { it.copy(start = quantized(it.start, grid, strength)) }
        if (only == null) moved.copy(selection = s.selection) else moved
    }

    fun copy(): Clip? {
        if (selection.isEmpty) return null
        val first = selection.notes.minOf { it.start }
        val drums = song.tracks.getOrNull(selection.track)?.role == Role.DRUMS
        return Clip(selection.notes.sortedWith(noteOrder).map { it.copy(start = it.start - first) }, drums)
    }

    /** Cola em [at] e deixa o que foi colado selecionado. Peça de bateria só faz sentido em bateria, e nota, fora dela. */
    fun paste(clip: Clip, track: Int, at: Int): SongEditor = edit { s ->
        val target = s.song.tracks.getOrNull(track)
        if (target == null || (target.role == Role.DRUMS) != clip.drums || clip.notes.isEmpty()) return@edit s
        val pasted = clip.notes.map { it.copy(start = it.start + at.coerceAtLeast(0)) }
        val places = pasted.map { it.start to it.pitch }.toSet()
        State(s.song.withNotes(track) { it.filterNot { n -> n.start to n.pitch in places } + pasted }, Selection(track, pasted.toSet()))
    }

    // Música inteira.

    /** Repete o compasso [bar], contado de zero, logo depois dele. */
    fun duplicateBar(bar: Int): SongEditor = edit { s ->
        val range = s.song.barRange(bar) ?: return@edit s
        State(s.song.withRangeRepeated(range.first, range.last + 1), Selection.NONE)
    }

    fun transpose(semitones: Int): SongEditor = slide { s ->
        State(s.song.transposed(semitones.coerceIn(-24, 24)), Selection.NONE)
    }

    /** Leva a música para o tom [key], pelo caminho mais curto. Se o modo for outro, os graus e os acordes trocam junto. */
    fun setKey(key: Key): SongEditor = edit { s ->
        val current = s.song.key
        val up = (key.tonic - current.tonic).mod(12)
        val moved = s.song.transposed(if (up > 6) up - 12 else up)
        val moded = if (key.minor == current.minor) moved else {
            // Trocar o modo calcula a cifra; se a música não tinha uma, continua sem.
            moved.vary(Variation(mode = ModeChange.OPPOSITE)).let { if (moved.chords.isEmpty()) it.copy(chords = emptyList()) else it }
        }
        State(moded, Selection.NONE)
    }

    /** Muda o andamento inicial; as mudanças no meio da música acompanham na mesma proporção. */
    fun setTempo(bpm: Double): SongEditor = slide { s ->
        val safe = bpm.coerceIn(20.0, 400.0)
        val first = s.song.tempos.firstOrNull()?.bpm ?: 120.0
        val marks = s.song.tempos.map { it.copy(bpm = if (it.bpm == first) safe else it.bpm * safe / first) }
        s.copy(song = s.song.copy(tempos = marks.ifEmpty { listOf(TempoMark(0, safe)) }))
    }

    fun setSwing(amount: Float, grid: Int = song.swingGrid): SongEditor = slide { s ->
        s.copy(song = s.song.copy(swing = amount.coerceIn(0f, 1f), swingGrid = grid.coerceIn(30, Song.PPQ)))
    }

    // Faixas.

    fun addTrack(role: Role, timbre: String, name: String = ""): SongEditor = edit { s ->
        if (s.song.tracks.size >= MAX_TRACKS || !fits(role, timbre)) return@edit s
        s.copy(song = s.song.copy(tracks = s.song.tracks + Track(role, timbre, emptyList(), name)))
    }

    fun removeTrack(track: Int): SongEditor = edit { s ->
        if (track !in s.song.tracks.indices) return@edit s
        State(s.song.copy(tracks = s.song.tracks.filterIndexed { i, _ -> i != track }), Selection.NONE)
    }

    fun setTimbre(track: Int, timbre: String): SongEditor = edit { s ->
        s.copy(song = s.song.withTrack(track) { if (fits(it.role, timbre)) s.song.recast(it, timbre) else it })
    }

    fun rename(track: Int, name: String): SongEditor = edit { s -> s.copy(song = s.song.withTrack(track) { it.copy(name = name) }) }

    fun setGain(track: Int, gainDb: Float): SongEditor = sound(track) { it.copy(gainDb = gainDb.coerceIn(-60f, 12f)) }
    fun setPan(track: Int, pan: Float): SongEditor = sound(track) { it.copy(pan = pan.coerceIn(-1f, 1f)) }
    fun setSound(track: Int, sound: TrackSound): SongEditor = sound(track) { sound }

    private fun sound(track: Int, change: (TrackSound) -> TrackSound) =
        slide { s -> s.copy(song = s.song.withTrack(track) { it.copy(sound = change(it.sound)) }) }

    /** De um timbre da pessoa só se sabe o id: se ele foi apagado, a faixa soa com o som neutro do motor. */
    private fun fits(role: Role, timbre: String) =
        if (role == Role.DRUMS) Kit.byId(timbre) != null else Timbres[timbre] != null || timbre.startsWith(Timbres.MINE)

    // Sequenciador de passos.

    /** Grade do compasso [bar] com passos de [step] tiques: as peças já usadas na faixa e as pedidas em [always]. */
    fun stepGrid(track: Int, bar: Int, step: Int = Song.PPQ / 4, always: List<Drum> = DEFAULT_DRUMS): List<StepRow> {
        val range = song.barRange(bar) ?: return emptyList()
        val notes = song.tracks.getOrNull(track)?.takeIf { it.role == Role.DRUMS }?.notes ?: return emptyList()
        if (step <= 0) return emptyList()
        val columns = (range.last - range.first + step) / step
        val used = notes.mapNotNull { Drum.byMidi(it.pitch) }.toSet()
        val hits = notes.filter { it.start in range }.groupBy { it.pitch }
        return Drum.entries.filter { it in used || it in always }.map { drum ->
            val here = hits[drum.midi].orEmpty()
            StepRow(drum, List(columns) { c -> here.filter { (it.start - range.first) / step == c }.maxOfOrNull { it.velocity } ?: 0 })
        }
    }

    /** Liga o passo com a força dada, ou desliga com zero. Serve para o toque e para pintar vários num arrasto. */
    fun setStep(track: Int, drum: Drum, bar: Int, column: Int, velocity: Int = 100, step: Int = Song.PPQ / 4): SongEditor = edit { s ->
        val range = s.song.barRange(bar)
        val isDrums = s.song.tracks.getOrNull(track)?.role == Role.DRUMS
        if (range == null || !isDrums || step <= 0 || column < 0 || range.first + column * step > range.last) return@edit s
        val start = range.first + column * step
        val cell = start until minOf(start + step, range.last + 1)
        val hit = Note(start, (step / 2).coerceAtLeast(1), drum.midi, velocity.coerceAtMost(127)).takeIf { velocity > 0 }
        s.copy(song = s.song.withNotes(track) { it.filterNot { n -> n.pitch == drum.midi && n.start in cell } + listOfNotNull(hit) })
    }

    fun toggleStep(track: Int, drum: Drum, bar: Int, column: Int, velocity: Int = 100, step: Int = Song.PPQ / 4): SongEditor {
        val on = stepGrid(track, bar, step).firstOrNull { it.drum == drum }?.steps?.getOrNull(column) ?: 0
        return setStep(track, drum, bar, column, if (on > 0) 0 else velocity, step)
    }

    private fun Note.safe() =
        Note(start.coerceAtLeast(0), length.coerceAtLeast(1), pitch.coerceIn(0, 127), velocity.coerceIn(1, 127))

    private fun Song.withNotes(track: Int, change: (List<Note>) -> List<Note>): Song =
        withTrack(track) { it.copy(notes = change(it.notes).sortedWith(noteOrder)) }

    /** Troca cada nota escolhida pela mudada, e a seleção passa a ser as mudadas. */
    private fun State.changing(change: (Note) -> Note): State {
        val target = selection
        val changed = target.notes.associateWith(change)
        val next = song.withNotes(target.track) { notes -> notes.map { changed[it] ?: it } }
        return State(next, Selection(target.track, changed.values.toSet()))
    }

    companion object {
        const val MAX_TRACKS = 8
        const val MAX_STEPS = 200
        val DEFAULT_DRUMS = listOf(Drum.KICK, Drum.SNARE, Drum.CLAP, Drum.HAT_CLOSED, Drum.HAT_OPEN)
    }
}
