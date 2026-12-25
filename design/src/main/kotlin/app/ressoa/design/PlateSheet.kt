package app.ressoa.design

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import app.ressoa.visual.android.LocalStage
import app.ressoa.visual.android.stageSheet
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/**
 * Quanto do alto da tela a gaveta deixa à vista no celular deitado: o cabeçalho dela. Nas quatro áreas ele é o alto do app e fica de fora:
 * ali a gaveta toma a altura toda, senão cortaria ao meio o nome que está embaixo dele.
 */
val LocalSheetHeader = compositionLocalOf { 56.dp }

/**
 * Gaveta que sobe da borda de baixo para uma escolha longa. Não escurece a tela, e o desenho do palco se muda para cima dela: dá para ver
 * e ouvir o efeito de cada escolha antes de fechar.
 *
 * Fecha com o botão, puxando para baixo ou com o gesto de voltar, que ela acompanha. Em tela larga fica do lado dos controles e toma o
 * lugar deles: no meio, deixaria botões aparecendo pela metade.
 */
@Composable
fun PlateSheet(
    visible: Boolean,
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    share: Float = 0.52f,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    // 0 é aberta; 1, toda fora da tela.
    val away = remember { Animatable(1f) }
    var shown by remember { mutableStateOf(false) }
    var height by remember { mutableIntStateOf(0) }
    var pull by remember { mutableFloatStateOf(0f) }
    // Mandar fechar pode não fechar: quem tem outro aviso à espera segue com a gaveta aberta, e ela volta ao lugar.
    var asked by remember { mutableIntStateOf(0) }
    val dismiss = {
        onDismiss()
        asked += 1
    }
    LaunchedEffect(visible, asked) {
        if (visible) shown = true
        // O puxão vira parte do caminho: a gaveta segue de onde o dedo a deixou.
        if (height > 0) away.snapTo((away.value + pull / height).coerceAtMost(1f))
        pull = 0f
        away.animateTo(if (visible) 0f else 1f, spring(dampingRatio = 0.86f, stiffness = 480f))
        if (!visible) shown = false
    }
    if (!shown) return

    PredictiveBackHandler(visible) { progress ->
        try {
            progress.collect { away.snapTo(it.progress * 0.25f) }
            dismiss()
        } catch (cancelled: CancellationException) {
            scope.launch { away.animateTo(0f, spring()) }
            throw cancelled
        }
    }
    val m = Ressoa.material
    val header = LocalSheetHeader.current
    val arrived by remember { derivedStateOf { away.value < 0.02f } }
    // Cortada na borda da área dela: no caminho, as palavras da gaveta passariam por trás das da barra de baixo.
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val side = isWide(maxWidth, maxHeight)
        val room = when {
            !side -> Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).fillMaxWidth()
                // Em uma tira de tela dividida, a parte de sempre não mostraria nem duas linhas.
                .heightIn(max = maxOf(maxHeight * share, minOf(maxHeight, 300.dp)))
            // No celular deitado a altura é pouca: só o cabeçalho da tela continua à vista.
            maxHeight < 560.dp -> Modifier.align(Alignment.BottomEnd).width(sideWidth(maxWidth)).height(maxHeight - header)
            else -> Modifier.align(Alignment.BottomEnd).width(sideWidth(maxWidth)).heightIn(max = maxHeight * 0.8f)
        }
        // Quando ela vai até o alto da área, o que está por cima é do app, e não some.
        val whole = side && maxHeight < 560.dp && header == 0.dp
        Column(
            room
                .stageSheet(LocalStage.current, FADE) { away.value * height + pull }
                .onSizeChanged { height = it.height }
                .graphicsLayer { translationY = away.value * height + pull }
                .drawBehind {
                    veil(m.plate, side, above = !whole)
                    drawRect(m.plate)
                    engravedLine(m, 0.5.dp.toPx())
                }
                // Toques na gaveta não podem chegar ao que está atrás dela.
                .pointerInput(Unit) {}
                .semantics { paneTitle = title; isTraversalGroup = true },
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .draggable(
                        rememberDraggableState { pull = (pull + it).coerceAtLeast(0f) },
                        Orientation.Vertical,
                        onDragStopped = { speed ->
                            if (pull > height * 0.3f || speed > 1200f) dismiss()
                            else scope.launch { Animatable(pull).animateTo(0f, spring()) { pull = value } }
                        },
                    )
                    .padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title, Modifier.weight(1f).readFrom(arrived).semantics { heading() }, style = RessoaType.readout, color = m.grain,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                actions()
                IconButton(dismiss) { Icon(RessoaIcons.Down, stringResource(R.string.sheet_close), Modifier.size(24.dp), tint = m.grain) }
            }
            Box(Modifier.weight(1f, fill = false)) { Column(content = content) }
        }
    }
}

private val FADE = 28.dp

/**
 * O que está atrás da gaveta some antes da borda dela, [above] e, se ela fica do [side], ali também. Junto da borda some de todo: senão
 * o alto das letras de um título ainda apareceria.
 */
private fun DrawScope.veil(plate: Color, side: Boolean, above: Boolean) {
    val reach = FADE.toPx()
    val fade = arrayOf(0.35f to plate, 1f to plate.copy(alpha = 0f))
    if (above) drawRect(Brush.verticalGradient(*fade, startY = 0f, endY = -reach), Offset(0f, -reach), Size(size.width, reach))
    if (!side) return
    drawRect(Brush.horizontalGradient(*fade, startX = 0f, endX = -reach), Offset(-reach, 0f), Size(reach, size.height))
    if (above) drawRect(Brush.radialGradient(*fade, center = Offset.Zero, radius = reach), Offset(-reach, -reach), Size(reach, reach))
}

/**
 * As linhas de uma gaveta, uma embaixo da outra. Se não couberem todas, a parte à vista termina no fim de uma linha, e não no meio
 * dela, e some aos poucos para dizer que há mais. Só uma linha maior que a gaveta inteira ainda aparece cortada.
 */
@Composable
fun SheetColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Onde cada linha acaba. As linhas são medidas dentro da rolagem, depois da altura dela: a conta vale para a medida seguinte.
    var ends by remember { mutableStateOf(emptyList<Int>()) }
    Layout(
        content,
        modifier
            .layout { inside, room ->
                val whole = ends.lastOrNull { it <= room.maxHeight }?.takeIf { it < ends.last() } ?: room.maxHeight
                val placed = inside.measure(room.copy(minHeight = minOf(room.minHeight, whole), maxHeight = whole))
                layout(placed.width, room.constrainHeight(placed.height)) { placed.place(0, 0) }
            }
            .plateScroll(),
    ) { rows, room ->
        val placed = rows.map { it.measure(room.copy(minHeight = 0)) }
        ends = placed.runningFold(0) { at, row -> at + row.height }.drop(1)
        layout(room.maxWidth, maxOf(ends.lastOrNull() ?: 0, room.minHeight)) {
            placed.forEachIndexed { i, row -> row.place(0, ends[i] - row.height) }
        }
    }
}
