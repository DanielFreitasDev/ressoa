package app.ressoa.feature.notes

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.animation.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Fader
import app.ressoa.design.FitText
import app.ressoa.design.Piano
import app.ressoa.design.PianoMap
import app.ressoa.design.PianoState
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSizes
import app.ressoa.design.PlateTabs
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.ShapeDisc
import app.ressoa.design.StageArea
import app.ressoa.design.StageFrame
import app.ressoa.design.TimbreShape
import app.ressoa.design.isWide
import app.ressoa.design.rememberPianoState
import app.ressoa.design.upTo
import app.ressoa.sound.ui.TimbreGlyph
import app.ressoa.sound.ui.TimbreSheet
import app.ressoa.sound.ui.clock
import app.ressoa.sound.ui.rememberDeckGlow
import app.ressoa.sound.ui.timbreName
import app.ressoa.sound.ui.timbreWave
import app.ressoa.theory.Timbres
import app.ressoa.visual.android.LocalStage
import app.ressoa.visual.android.StageEdge
import app.ressoa.visual.android.rememberStageIsland
import app.ressoa.visual.android.stageClear
import app.ressoa.visual.android.stageIsland
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Teclado, Grade, Teremim e Bateria. [onToCreate] recebe o id da gravação que vai para a área Criar. */
@Composable
fun NotesScreen(
    state: NotesState, glow: State<Color>, onFullScreen: () -> Unit, onToCreate: (String) -> Unit, onFactory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(state) {
        state.enter()
        onDispose { state.leave() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { state.rest() }
    var timbres by rememberSaveable { mutableStateOf(false) }
    var scales by rememberSaveable { mutableStateOf(false) }
    var tempo by rememberSaveable { mutableStateOf(false) }
    // A gaveta do andamento é daquela fita: gravar outra não pode trazê-la de volta sozinha.
    val taped = state.draft != null
    LaunchedEffect(taped) { if (!taped) tempo = false }
    val accent = { glow.value }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = isWide(maxWidth, maxHeight)
        // Celular deitado: não há altura para tudo empilhado.
        val low = wide && maxHeight < 560.dp
        if (wide && state.tab == NotesTab.KEYS && state.draft == null) {
            val sizes = PlateSizes(if (low) maxHeight * 1.9f else maxHeight, LocalDensity.current.fontScale, short = low)
            LongKeyboard(state, glow, sizes, if (low) 152.dp else 240.dp, onFullScreen) { timbres = true }
        } else {
            // Deitado, as peças da bateria ocupam o lado do palco. Com a areia por trás delas, os nomes sumiriam: ela fica com a sobra.
            val drums = wide && state.tab == NotesTab.DRUMS
            StageFrame(
                stage = { place ->
                    when {
                        // Ao lado dos controles, a última fileira não encosta na borda de baixo da tela.
                        state.tab == NotesTab.GRID -> GridPad(state, place.padding(6.dp, 0.dp, 6.dp, if (wide) 10.dp else 0.dp))
                        state.tab == NotesTab.THEREMIN -> ThereminPad(state, place)
                        drums -> {
                            val clear = place.stageClear(LocalStage.current, StageEdge.START, StageEdge.TOP, StageEdge.BOTTOM)
                            DrumPads(state, clear.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                        else -> StageArea(onFullScreen, place)
                    }
                },
                above = if (drums) { place -> StageArea(onFullScreen, place) } else null,
            ) { sizes, panel ->
                Headline(state, glow, sizes, Modifier.fillMaxWidth()) { timbres = true }
                Column(panel, horizontalAlignment = Alignment.CenterHorizontally) {
                    Tabs(state, accent, sizes)
                    Instrument(state, glow, sizes, wide, low, { scales = true }, { tempo = true }, onToCreate)
                }
            }
        }
        TimbreSheet(
            timbres, state.current, state.mine, accent, state::tryOut, state::choose, { timbres = false },
            onFactory = { timbres = false; onFactory() }, kits = state.tab == NotesTab.DRUMS,
        )
        ScaleSheet(state, scales, accent) { scales = false }
        TempoSheet(state, tempo, accent, low = maxHeight < 560.dp, slim = maxWidth < 340.dp) { tempo = false }
    }
}

@Composable
private fun Tabs(state: NotesState, accent: () -> Color, sizes: PlateSizes, modifier: Modifier = Modifier) {
    val labels = listOf(
        stringResource(R.string.notes_keys), stringResource(R.string.notes_grid),
        stringResource(R.string.notes_theremin), stringResource(R.string.notes_drums),
    )
    // Com letra grande, a margem é o que falta para as quatro abas caberem.
    val margin = if (LocalDensity.current.fontScale > 1.3f) 8.dp else 20.dp
    PlateTabs(labels, state.tab.ordinal, { state.show(NotesTab.entries[it]) }, accent, modifier, sizes.tabs, margin)
}

/** A faixa da aba e o que se toca ou se ajusta embaixo dela; depois de gravar, a fita no lugar dos dois. */
@Composable
private fun Instrument(
    state: NotesState, glow: State<Color>, sizes: PlateSizes, wide: Boolean, low: Boolean, onScale: () -> Unit, onTempo: () -> Unit,
    onToCreate: (String) -> Unit,
) {
    val accent = { glow.value }
    val surface = if (low) 132.dp else sizes.pads * 2 + sizes.wheel
    state.draft?.let { draft ->
        DraftPanel(state, draft, glow, sizes.pads * 0.86f, onTempo, onToCreate, Modifier.height(sizes.strip + surface))
        return
    }
    // Em uma tira de tela dividida, o andamento não cabe embaixo das peças: a faixa fica com ele, e o kit se troca pelo nome, lá em cima.
    val rolls = state.tab == NotesTab.DRUMS && sizes.low
    // O nome do deslizante fica no alto da faixa dele: sem folga, encosta no risco das abas.
    val breath = if (state.tab == NotesTab.THEREMIN || rolls) sizes.gap else 0.dp
    Box(Modifier.padding(top = breath).fillMaxWidth().height(sizes.strip)) {
        val removed = state.removed
        when {
            removed != null -> RemovedStrip(state, removed)
            state.tab == NotesTab.THEREMIN -> ThereminStrip(state, accent, onScale)
            rolls -> RollControls(state, accent, Modifier.fillMaxSize())
            state.tab == NotesTab.DRUMS -> KitStrip(state, accent)
            state.tab == NotesTab.GRID && sizes.low -> Row {
                ScaleKey(state, onScale, Modifier.width(52.dp), bare = true)
                ChordStrip(state)
            }
            else -> ChordStrip(state)
        }
    }
    when (state.tab) {
        NotesTab.KEYS -> KeyBoard(state, accent, Modifier.height(surface))
        NotesTab.DRUMS -> {
            if (!wide) DrumPads(state, Modifier.fillMaxWidth().height(surface).padding(horizontal = 8.dp))
            if (!rolls) RollControls(state, accent, Modifier.fillMaxWidth().padding(vertical = sizes.gap))
        }
        // Em uma tira de tela dividida, a linha da escala vale uma fileira da grade: o desenho dela vai para a faixa dos acordes.
        NotesTab.GRID -> if (!sizes.low) ScaleKey(state, onScale, Modifier.height(48.dp).padding(horizontal = 12.dp))
        NotesTab.THEREMIN -> Unit
    }
}

/** Deitado, o teclado vai de ponta a ponta da tela, e os controles se juntam em duas linhas por cima dele. */
@Composable
private fun LongKeyboard(
    state: NotesState, glow: State<Color>, sizes: PlateSizes, keys: Dp, onFullScreen: () -> Unit, onTimbres: () -> Unit,
) {
    val accent = { glow.value }
    val piano = rememberPianoState(3)
    RevealTimbre(state, piano)
    Column(Modifier.fillMaxSize()) {
        StageArea(onFullScreen, Modifier.weight(1f).fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Headline(state, glow, sizes, Modifier.weight(1f), onTimbres)
            Tabs(state, accent, sizes, Modifier.weight(1.2f).stageClear(LocalStage.current, StageEdge.BOTTOM, StageEdge.END))
        }
        Column(Modifier.stageClear(LocalStage.current, StageEdge.BOTTOM, StageEdge.START, StageEdge.END)) {
            Row(Modifier.height(sizes.strip), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { state.removed?.let { RemovedStrip(state, it) } ?: ChordStrip(state) }
                Map(state, piano, accent, Modifier.weight(1f))
            }
            Keys(state, piano, Modifier.height(keys))
        }
    }
}

/** A forma e o nome do timbre, pousados na areia, e o disco que grava. */
@Composable
private fun Headline(state: NotesState, glow: State<Color>, sizes: PlateSizes, modifier: Modifier, onTimbres: () -> Unit) {
    val m = Ressoa.material
    val name = timbreName(state.current, state.mine, Ressoa.english)
    val island = rememberStageIsland()
    val spoken = stringResource(R.string.notes_timbre_spoken, name)
    Row(modifier.padding(start = 20.dp, end = 16.dp).height(sizes.number + 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).stageIsland(island)) {
            Row(
                Modifier
                    .onSizeChanged { island.resize(it.width.toFloat()) }
                    .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onTimbres)
                    .clearAndSetSemantics { contentDescription = spoken; role = Role.Button; onClick { onTimbres(); true } }
                    .height(sizes.number),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                TimbreGlyph(state.current, { glow.value }, Modifier.size(32.dp), filled = true)
                FitText(name, RessoaType.material.headlineMedium.upTo(40.dp), m.grain, Modifier.weight(1f, fill = false), smallest = 15.dp)
                Icon(RessoaIcons.Down, null, Modifier.size(20.dp), tint = m.resting)
            }
        }
        state.recordedFrom?.let { RecordClock(state, it) }
        val context = LocalContext.current
        val title = stringResource(R.string.notes_recording_title)
        val red = m.warning
        ShapeDisc(
            state.recording, TimbreShape.of(timbreWave(state.current)), glow,
            stringResource(if (state.recording) R.string.notes_record_stop else R.string.notes_record),
            // A hora é a do toque: lida na composição, seria a de quando a tela apareceu.
            { state.toggleRecording(title.format(context.moment())) }, size = sizes.number,
        ) { lit, reach, ink ->
            // O ponto de gravar vira o quadrado de parar.
            val half = reach * (0.62f - 0.08f * lit)
            drawRoundRect(
                if (lit < 0.5f) red else ink, center - Offset(half, half), Size(half * 2, half * 2), CornerRadius(half * (1 - 0.8f * lit)),
            )
        }
    }
}

/** O dia e a hora de agora, como "24/12, 06:47", no relógio de 12 ou de 24 horas que a pessoa usa. */
private fun Context.moment(): String {
    val fields = if (DateFormat.is24HourFormat(this)) "ddMMHHmm" else "ddMMhhmm"
    val pattern = DateFormat.getBestDateTimePattern(resources.configuration.locales[0], fields)
    return DateFormat.format(pattern, System.currentTimeMillis()).toString()
}

/** Só este texto recompõe a cada segundo. A conta sai do começo da gravação: girar a tela no meio não a zera. */
@Composable
private fun RecordClock(state: NotesState, from: Double) {
    var seconds by remember(from) { mutableIntStateOf((state.seconds() - from).toInt()) }
    LaunchedEffect(from) {
        while (true) {
            val passed = state.seconds() - from
            seconds = passed.toInt()
            delay(((1 - passed % 1) * 1000).toLong() + 1)
        }
    }
    Text(clock(seconds), Modifier.padding(end = 10.dp), Ressoa.material.grain, style = RessoaType.readout, maxLines = 1)
}

@Composable
private fun KeyBoard(state: NotesState, accent: () -> Color, modifier: Modifier) {
    val piano = rememberPianoState(4)
    RevealTimbre(state, piano)
    Column(modifier) {
        Map(state, piano, accent)
        Keys(state, piano, Modifier.weight(1f))
    }
}

/** Um baixo ou uma flauta soam mal na região do piano: o teclado vai para onde o timbre mora. */
@Composable
private fun RevealTimbre(state: NotesState, piano: PianoState) = LaunchedEffect(state.timbre) {
    val info = Timbres[state.timbre] ?: return@LaunchedEffect
    val middle = (info.low + info.high) / 2
    if (middle !in 54..78) piano.reveal(middle.coerceIn(36, 90))
}

@Composable
private fun Map(state: NotesState, piano: PianoState, accent: () -> Color, modifier: Modifier = Modifier) = PianoMap(
    piano, accent, stringResource(R.string.notes_map), modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    lit = { if (it in state.lit) 1f else 0f },
)

/** Só isto recompõe quando as sugestões mudam. */
@Composable
private fun Keys(state: NotesState, piano: PianoState, modifier: Modifier) = Piano(
    piano, state.hand::press, { finger, _ -> state.hand.lift(finger) }, modifier,
    { finger, _, to, force -> state.hand.slide(finger, to, force) },
    lit = { if (it in state.lit) 0.6f else 0f }, hints = state.coach.hints,
)

/** O andamento e quantas batidas a rajada dá em cada tempo. */
@Composable
private fun RollControls(state: NotesState, accent: () -> Color, modifier: Modifier) {
    val span = (NotesState.FASTEST - NotesState.SLOWEST).toFloat()
    val next = NotesState.ROLLS[(NotesState.ROLLS.indexOf(state.roll) + 1) % NotesState.ROLLS.size]
    Row(modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Fader(
            { (state.bpm - NotesState.SLOWEST) / span }, { state.pace((NotesState.SLOWEST + it * span + 0.5f).toInt()) },
            stringResource(R.string.notes_tempo), state.bpm.toString(), accent, Modifier.weight(1f), onDone = state::settle,
        )
        PlateKey(
            stringResource(R.string.notes_roll, state.roll), { state.rollBy(next) }, Modifier.weight(1f),
            description = stringResource(R.string.notes_roll_spoken, state.roll),
        )
    }
}

/**
 * A cor da última nota tocada. Em silêncio, a do grão. Ela anda fora da composição: tocar depressa não refaz a tela, nem a casca do app,
 * que usa a mesma cor.
 */
@Composable
fun rememberNotesGlow(state: NotesState): State<Color> {
    val m = Ressoa.material
    val hand = remember(m) { Animatable(m.grain) }
    LaunchedEffect(m, state) { snapshotFlow { state.heard }.collectLatest { hand.animateTo(it?.let(m::note) ?: m.grain, tween(140)) } }
    val playing = state.deck.playing.collectAsStateWithLifecycle()
    val deck = rememberDeckGlow(state.deck)
    return remember(hand, deck) { derivedStateOf { if (playing.value && state.heard == null) deck.value else hand.value } }
}
