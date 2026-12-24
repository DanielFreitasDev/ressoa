package app.ressoa.feature.editor

import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.upTo
import app.ressoa.theory.Drum
import app.ressoa.theory.Note
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role as TrackRole
import kotlin.math.roundToInt

private val KEYS = 46.dp
private val PIECES = 66.dp

/**
 * A placa em que a música se escreve: rolo de notas ou bateria em passos, com a régua em cima e as teclas do lado.
 *
 * São quatro camadas de desenho puro, uma sobre a outra, para a agulha andar sem redesenhar as notas. Tudo o que muda a cada quadro é
 * lido no desenho.
 */
@Composable
internal fun Board(state: EditorState, needle: State<Double>, glow: State<Color>, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    val english = Ressoa.english
    val view = state.view
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(0)
    val small = RessoaType.tiny.upTo(16.dp)
    val strong = RessoaType.material.labelMedium.upTo(17.dp)
    val paints = remember(m) { Paints(m) }
    val song = state.song ?: return
    val bars = state.bars
    val text = remember(song.sections, song.chords, bars, english, small, strong) {
        RulerText(song, bars, english, measurer, small, strong)
    }
    val playing by state.deck.playing.collectAsStateWithLifecycle()
    val drums = state.isDrums
    val rows = if (drums) state.rows() else emptyList()
    val keysWide = if (drums) PIECES else KEYS

    BoxWithConstraints(modifier) {
        val edge = with(density) { 9.dp.roundToPx() }
        // Em uma placa baixa, a linha dos acordes vira linha de nota.
        val chords = constraints.maxHeight >= text.line * 2 + edge + with(density) { (BoardView.LEAST_ROWS * BoardView.ROW).dp.roundToPx() }
        val rulerPx = text.line * (if (chords) 2 else 1) + edge
        val ruler = with(density) { rulerPx.toDp() }
        with(density) {
            val wide = constraints.maxWidth - keysWide.toPx()
            val tall = constraints.maxHeight - rulerPx.toFloat()
            val fresh = view.width == 0f
            SideEffect {
                if (fresh || wide != view.width || tall != view.height) {
                    view.resize(wide, tall, 1.dp.toPx(), (0 until minOf(4, bars.count)).maxOf(bars::ticks))
                }
                view.bound(bars.starts.last(), rows.size)
                state.frame()
            }
        }
        val inside = Modifier.padding(start = keysWide, top = ruler).fillMaxSize()

        // Os riscos da placa.
        Spacer(
            inside.graphicsLayer { clip = true }.drawBehind {
                if (view.scale == 0f) return@drawBehind
                if (drums) drawStepHoles(view, state.bars, rows.size, state.grid, m, paints)
                else state.song?.let { drawRollLines(view, state.bars, it, state.grid, paints) }
            },
        )
        // As notas.
        Spacer(
            inside.graphicsLayer { clip = true }.drawBehind {
                if (view.scale == 0f) return@drawBehind
                val tracks = state.song?.tracks ?: return@drawBehind
                if (drums) {
                    drawHits(view, state.bars, rows, state.marks(state.track), state.grid, m)
                } else {
                    for (i in tracks.indices) {
                        val heard = i != state.track && i !in state.silent && tracks[i].role != TrackRole.DRUMS
                        if (heard) drawGhosts(view, state.marks(i), paints)
                    }
                    drawBlocks(view, state.marks(state.track), state.chosen, paints)
                }
            },
        )
        // O que soa agora, a seleção e a agulha, que desce da régua.
        val tip = remember { Path() }
        Spacer(
            Modifier.padding(start = keysWide).fillMaxSize().graphicsLayer { clip = true }.drawBehind {
                if (view.scale == 0f) return@drawBehind
                val top = rulerPx.toFloat()
                drawContext.canvas.save()
                drawContext.canvas.clipRect(0f, top, size.width, size.height)
                drawContext.canvas.translate(0f, top)
                if (playing && state.track !in state.silent) {
                    if (drums) drawStruck(view, state.bars, rows, state.marks(state.track), state.grid, needle.value, m)
                    else drawSounding(view, state.marks(state.track), needle.value, paints)
                }
                view.area?.let { drawArea(view, it, m) }
                drawContext.canvas.restore()
            },
        )
        Spacer(
            Modifier.padding(start = keysWide).fillMaxWidth().height(ruler).graphicsLayer { clip = true }.drawBehind {
                if (view.scale > 0f) drawRuler(view, state.bars, text, m, paints, chords)
            },
        )
        Spacer(
            Modifier.padding(start = keysWide).fillMaxSize().graphicsLayer { clip = true }.drawBehind {
                if (view.scale > 0f) drawNeedle(view.x(0) + (needle.value * view.scale).toFloat(), rulerPx.toFloat(), glow.value, tip)
            },
        )
        // As teclas ou as peças.
        val left = Modifier.padding(top = ruler).width(keysWide).fillMaxSize().graphicsLayer { clip = true }
        if (drums) {
            val fit = with(density) { Constraints.fixedWidth((PIECES - 6.dp).roundToPx()) }
            val cut = RessoaType.narrow.copy(
                fontSize = small.fontSize, lineHeight = small.fontSize * 1.12f, textAlign = TextAlign.Center
            ).upTo(13.dp)
            val names = remember(rows, english, cut) {
                rows.map { measurer.measure(if (english) it.en else it.pt, cut, TextOverflow.Ellipsis, maxLines = 2, constraints = fit) }
            }
            Spacer(
                left.drawBehind {
                    drawPieces(view, rows, names, m) { drum ->
                        state.touched?.pitch == drum.midi || playing && struck(state, needle.value, drum)
                    }
                },
            )
        } else {
            val names = remember(english, small) { keyNames(english, measurer, small) }
            val lit = remember { BooleanArray(128) }
            Spacer(
                left.drawBehind {
                    if (view.scale == 0f) return@drawBehind
                    lit.fill(false)
                    if (playing && state.track !in state.silent) {
                        val marks = state.marks(state.track)
                        marks.between(needle.value, needle.value + 1) { lit[marks.pitch[it]] = true }
                    }
                    state.touched?.let { lit[it.pitch] = true }
                    drawKeys(view, paints, names) { lit[it] }
                },
            )
        }

        val now = barForReader(state)
        val described = boardDescription(state, now)
        val next = stringResource(R.string.reader_next_bar)
        val previous = stringResource(R.string.reader_previous_bar)
        val add = stringResource(R.string.reader_add)
        Spacer(
            Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = described
                    customActions = listOfNotNull(
                        CustomAccessibilityAction(next) { state.seekBar(1); true },
                        CustomAccessibilityAction(previous) { state.seekBar(-1); true },
                        CustomAccessibilityAction(add) { state.addAtNeedle(); true }.takeIf { !drums },
                    )
                }
                .boardInput(state, rulerPx.toFloat(), with(density) { keysWide.toPx() }, scope, haptic),
        )
        if (drums) MorePieces(state, cutName = small, chords, Modifier.size(PIECES, if (chords) max(ruler, 48.dp) else ruler))
        if (readerIsOn()) {
            if (drums) StepsForReader(state, now, inside) else NotesForReader(state, now, inside)
        }
    }
}

/** No canto da régua, em cima das peças: mostra as que a música não usa. Na régua de uma linha só cabe o desenho. */
@Composable
private fun MorePieces(state: EditorState, cutName: TextStyle, named: Boolean, modifier: Modifier) {
    val m = Ressoa.material
    val all = state.allDrums
    val spoken = stringResource(if (all) R.string.drums_less else R.string.drums_all)
    Column(
        modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { state.allDrums = !all }
            .clearAndSetSemantics { contentDescription = spoken },
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Icon(if (all) RessoaIcons.Remove else RessoaIcons.Add, null, Modifier.size(18.dp), tint = m.grain)
        if (named) Text(stringResource(R.string.drums), style = cutName, color = m.grain, maxLines = 1)
    }
}

private fun struck(state: EditorState, tick: Double, drum: Drum): Boolean {
    val marks = state.marks(state.track)
    var on = false
    marks.between(tick - STRIKE, tick + 1) {
        if (marks.pitch[it] == drum.midi && marks.start[it] <= tick && tick < marks.start[it] + STRIKE) on = true
    }
    return on
}

/** O compasso que o leitor de tela lê: o da agulha, que os comandos dele também levam para a frente e para trás. */
@Composable
internal fun barForReader(state: EditorState): Int {
    val place = state.deck.place.collectAsStateWithLifecycle()
    // A posição muda a cada quadro; o compasso, não: só ele refaz a descrição.
    val bar by remember(state) {
        derivedStateOf { state.bars.run { index(state.straight.written(place.value.tick).toInt()).coerceAtMost(count - 1) } }
    }
    return bar
}

@Composable
private fun boardDescription(state: EditorState, bar: Int): String {
    val english = Ressoa.english
    val song = state.song ?: return ""
    val track = song.tracks.getOrNull(state.track) ?: return stringResource(R.string.reader_empty)
    val bars = state.bars
    val here = track.notes.filter { it.start in bars.starts[bar] until bars.end(bar) }
    val title = stringResource(R.string.reader_board, trackName(track), bar + 1, bars.count)
    if (here.isEmpty()) return title + " " + stringResource(R.string.reader_empty)
    val names = here.take(MOST_SPOKEN).joinToString { if (state.isDrums) drumName(it.pitch, english) else Pitch.name(it.pitch, english) }
    return title + " " + pluralStringResource(R.plurals.reader_notes, here.size, here.size, names)
}

/** Um compasso denso não vira uma lista sem fim: o resto se ouve nota por nota. */
private const val MOST_SPOKEN = 16

internal fun drumName(pitch: Int, english: Boolean): String =
    Drum.byMidi(pitch)?.let { if (english) it.en else it.pt } ?: Pitch.name(pitch, english)

/** O leitor de tela está ligado, com o toque explorando a tela. */
@Composable
private fun readerIsOn(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    var on by remember { mutableStateOf(manager.isTouchExplorationEnabled) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { on = it }
        manager.addTouchExplorationStateChangeListener(listener)
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
    return on
}

/**
 * Uma grade invisível sobre a placa para quem usa a tela de ouvido: casas do tamanho do dedo, na ordem de leitura. O que não couber na
 * altura rola, então nada fica fora do alcance por estar fora da vista. [columns] recebe quantas colunas e linhas cabem.
 */
@Composable
private fun SpotGrid(
    modifier: Modifier, columns: (most: Int, lines: Int) -> Int, rows: (columns: Int) -> Int,
    content: @Composable (columns: Int, spot: (Int) -> Modifier) -> Unit,
) = BoxWithConstraints(modifier) {
    val lines = (maxHeight / SPOT).toInt().coerceAtLeast(1)
    val across = columns((maxWidth / SPOT).toInt().coerceAtLeast(1), lines)
    val down = rows(across)
    val wide = maxWidth / across
    val tall = max(maxHeight / down, SPOT)
    Box((if (down <= lines) Modifier else Modifier.verticalScroll(rememberScrollState())).size(maxWidth, tall * down)) {
        content(across) { at -> Modifier.offset(wide * (at % across), tall * (at / across)).size(wide, tall) }
    }
}

/** O menor alvo que se acha com o dedo sem ver a tela. */
private val SPOT = 48.dp

/**
 * Os passos do compasso da agulha, peça por peça, também das peças fora da vista. Cada um diz se há batida e a põe ou tira. Só existe
 * com o leitor de tela ligado.
 */
@Composable
private fun StepsForReader(state: EditorState, bar: Int, modifier: Modifier) {
    val english = Ressoa.english
    val on = stringResource(R.string.reader_step_on)
    val off = stringResource(R.string.reader_step_off)
    val grid = state.grid
    val drums = state.rows()
    val steps = (state.bars.ticks(bar) + grid.ticks - 1) / grid.ticks
    // Cada peça começa em uma linha nova. Se der, as linhas quebram no tempo, e não no meio dele.
    val columns = { most: Int, _: Int -> (most downTo most / 2 + 1).firstOrNull { steps % it == 0 } ?: minOf(most, steps) }
    val lines = { across: Int -> (steps + across - 1) / across }
    SpotGrid(modifier, columns, { drums.size * lines(it) }) { across, spot ->
        drums.forEachIndexed { row, drum ->
            for (step in 0 until steps) {
                val force = state.step(drum, bar, step)
                val says = stringResource(R.string.reader_step, if (english) drum.en else drum.pt, step + 1)
                Box(
                    spot(row * lines(across) * across + step).semantics {
                        role = Role.Button
                        contentDescription = says
                        stateDescription = if (force > 0) on else off
                        onClick {
                            state.setStep(drum, bar, step, if (force > 0) 0 else EditorState.VELOCITY)
                            state.view.reveal(state.bars.starts[bar] + step * grid.ticks)
                            state.view.revealStepRow(row)
                            true
                        }
                    },
                )
            }
        }
    }
}

/** O nome que cada nota mantém enquanto muda de altura ou de lugar, para o foco do leitor de tela seguir junto com ela. */
private class NoteNames {
    private val names = HashMap<Note, Int>()
    private var last = 0

    fun of(note: Note): Int = names.getOrPut(note) { last++ }

    fun follow(before: Note, after: Note) {
        names[after] = names.remove(before) ?: last++
    }
}

/**
 * As notas do compasso da agulha para quem usa a tela de ouvido, em ordem de tempo, também as que estão fora da vista ou debaixo de
 * outra. O menu de ações faz o que os dedos fazem.
 */
@Composable
private fun NotesForReader(state: EditorState, bar: Int, modifier: Modifier) {
    val english = Ressoa.english
    val bars = state.bars
    val start = bars.starts[bar]
    val beat = bars.beat(bar)
    val names = remember(state, state.track) { NoteNames() }
    val notes = state.current?.notes.orEmpty().filter { it.start in start until bars.end(bar) }
        .sortedWith(compareBy({ it.start }, { it.pitch }))
    if (notes.isEmpty()) return

    // A mudança escolhe a nota. Se ela sai do compasso, a agulha vai junto.
    fun change(note: Note, how: () -> Unit) {
        state.select(listOf(note))
        how()
        val now = state.chosen.singleOrNull() ?: return
        names.follow(note, now)
        if (bars.index(now.start) != bar) state.seek(now.start)
        state.view.reveal(now.start)
    }

    val step = state.grid.ticks
    val actions = listOf<Pair<String, (Note) -> Unit>>(
        stringResource(R.string.reader_up) to { note -> change(note) { state.move(0, 1) } },
        stringResource(R.string.reader_down) to { note -> change(note) { state.move(0, -1) } },
        stringResource(R.string.reader_later) to { note -> change(note) { state.move(step, 0) } },
        stringResource(R.string.reader_earlier) to { note -> change(note) { state.move(-step, 0) } },
        stringResource(R.string.reader_longer) to { note -> change(note) { state.stretch(step) } },
        stringResource(R.string.reader_shorter) to { note -> change(note) { state.stretch(-step) } },
        stringResource(R.string.reader_add_after) to { note ->
            state.addNote(state.bars.snap(note.end, state.grid), note.pitch)
            state.chosen.singleOrNull()?.let { if (state.bars.index(it.start) != bar) state.seek(it.start) }
        },
        stringResource(R.string.erase) to state::erase,
    )
    val hear = stringResource(R.string.reader_hear)
    // O menor número de colunas que faz tudo caber na altura. Só um compasso muito cheio precisa rolar.
    val columns = { most: Int, lines: Int -> ((notes.size + lines - 1) / lines).coerceIn(1, most) }
    SpotGrid(modifier, columns, { (notes.size + it - 1) / it }) { _, spot ->
        notes.forEachIndexed { i, note ->
            key(names.of(note)) {
                val at = (note.start - start).toFloat() / beat + 1
                val says = stringResource(
                    R.string.reader_note, Pitch.name(note.pitch, english), short(at), short(note.length.toFloat() / beat),
                )
                val chosen = note in state.chosen
                Box(
                    spot(i).semantics {
                        role = Role.Button
                        contentDescription = says
                        selected = chosen
                        // Quem muda a nota pelo menu precisa ouvir no que ela deu.
                        if (chosen) liveRegion = LiveRegionMode.Polite
                        onClick(hear) {
                            state.select(listOf(note))
                            state.view.reveal(note.start)
                            state.preview(note.pitch, note.velocity)
                            true
                        }
                        customActions = actions.map { (name, act) -> CustomAccessibilityAction(name) { act(note); true } }
                    },
                )
            }
        }
    }
}

/** Número com até duas casas, sem zeros à toa. */
@Composable
private fun short(value: Float): String {
    val hundredths = (value * 100).roundToInt()
    val point = if (Ressoa.english) "." else ","
    val rest = "%02d".format(hundredths % 100).trimEnd('0')
    return "${hundredths / 100}" + if (rest.isEmpty()) "" else point + rest
}
