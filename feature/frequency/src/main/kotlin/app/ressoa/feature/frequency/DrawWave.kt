package app.ressoa.feature.frequency

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.data.Drawing
import app.ressoa.design.Material
import app.ressoa.design.PlateField
import app.ressoa.design.PlateKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.readFrom
import app.ressoa.design.rememberReadBack
import app.ressoa.design.upTo
import app.ressoa.engine.WaveKind
import app.ressoa.visual.android.LocalStage
import app.ressoa.visual.android.stageFocus
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * No lugar do palco, uma prancheta: o dedo ou a caneta risca um ciclo da onda, que soa na mesma hora. Riscar um pedaço muda só aquele
 * pedaço. A área livre continua a mesma, para a areia estar onde ficou quando o palco voltar.
 */
@Composable
internal fun WaveBoard(state: FrequencyState, accent: State<Color>, modifier: Modifier) {
    val m = Ressoa.material
    val board = stringResource(R.string.draw_board)
    // A prancheta mostra a onda que soa: um desenho guardado ou outra onda da mistura, escolhidos embaixo, trocam o que está nela.
    val drawing = state.voice.drawing
    val points = remember(drawing) { state.sketch() }
    var touched by remember { mutableStateOf(false) }
    BackHandler(onBack = state::stopDrawing)
    Column(modifier.stageFocus(LocalStage.current)) {
        BoardKeys(state, points, onSmooth = { state.draw(smooth(state.sketch()).toList()) })
        val path = remember { Path() }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clearAndSetSemantics { contentDescription = board }
                .pointerInput(Unit) {
                    val margin = MARGIN.toPx()
                    fun x(p: Offset) = (p.x - margin) / (size.width - margin * 2)
                    fun y(p: Offset) = ((size.height / 2 - p.y) / (size.height / 2 - margin)).coerceIn(-1f, 1f)
                    awaitEachGesture {
                        val first = awaitFirstDown()
                        first.consume()
                        touched = true
                        var last = first.position
                        state.draw(scratch(state.sketch(), x(last), y(last), x(last), y(last)).toList())
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                            var next = state.sketch()
                            // Os pontos que o sistema juntou entre dois quadros também contam: a caneta manda 240 por segundo.
                            for (at in change.historical.map { it.position } + change.position) {
                                next = scratch(next, x(last), y(last), x(at), y(at))
                                last = at
                            }
                            change.consume()
                            state.draw(next.toList())
                            if (!change.pressed) break
                        }
                    }
                }
                .drawBehind { drawBoard(m, points, accent.value, path) },
            contentAlignment = Alignment.BottomCenter,
        ) {
            // Uma linha reta não tem som: no lugar dela o motor toca uma senoide.
            val flat = points.all { it == points[0] }
            // Cabe na margem de baixo, onde a onda nunca passa.
            if (flat || !touched) {
                val hint = stringResource(if (flat) R.string.draw_flat else R.string.draw_hint)
                Text(hint, style = RessoaType.material.bodySmall.upTo(15.dp), color = m.resting)
            }
        }
    }
}

/** Os pontos da onda desenhada. Quem ainda não desenhou parte de uma senoide. */
private fun FrequencyState.sketch(): FloatArray = voice.drawing?.toFloatArray() ?: WaveKind.SINE.cycle(FrequencyState.DRAWN_POINTS)

/** Teclas da prancheta. Ao salvar, o nome é escrito no lugar delas: nada cobre o desenho. */
@Composable
private fun BoardKeys(state: FrequencyState, points: FloatArray, onSmooth: () -> Unit) {
    val saved by state.drawings.collectAsStateWithLifecycle()
    val same = remember(saved, points) { points.toList().let { now -> saved.firstOrNull { it.points == now } } }
    var naming by rememberSaveable { mutableStateOf(false) }
    val named = rememberReadBack(naming)
    var deleted by remember { mutableStateOf<Drawing?>(null) }
    // Um número livre: salvar com o nome de outra onda a trocaria. A que acabou de ser apagada volta com o nome que tinha.
    val free = (1..saved.size + 1).map { stringResource(R.string.draw_name, it) }.first { name -> saved.none { it.isNamed(name) } }
    val suggested = deleted?.takeIf { it.points == points.toList() }?.name ?: free
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Ao lado dos controles, em uma janela estreita, as três palavras não cabem.
        val word = if (maxWidth < 270.dp) "" else stringResource(R.string.draw_save)
        val icon = if (word.isEmpty()) RessoaIcons.Save else null
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (naming) {
                var name by rememberSaveable { mutableStateOf(suggested) }
                val save = {
                    state.saveDrawing(name.trim().ifEmpty { suggested })
                    naming = false
                }
                BackHandler { naming = false }
                PlateField(name, stringResource(R.string.draw_name_label), { name = it }, save, Modifier.weight(1f))
                // Um desenho só se troca por outro com a palavra à vista, mesmo em uma janela estreita.
                val replaces = saved.any { it.isNamed(name.trim()) }
                val does = stringResource(if (replaces) R.string.draw_replace else R.string.draw_save)
                PlateKey(if (icon == null || replaces) does else "", save, description = does, icon = icon.takeUnless { replaces })
                PlateKey("", { naming = false }, description = stringResource(R.string.draw_cancel), icon = RessoaIcons.Close)
            } else {
                PlateKey(stringResource(R.string.draw_smooth), onSmooth)
                if (same == null) {
                    PlateKey(word, { naming = true }, description = stringResource(R.string.draw_save), icon = icon)
                } else {
                    val delete = {
                        deleted = same
                        state.deleteDrawing(same)
                    }
                    PlateKey("", delete, description = stringResource(R.string.draw_delete, same.name), icon = RessoaIcons.Delete)
                }
                Spacer(Modifier.weight(1f))
                PlateKey(stringResource(R.string.draw_done), state::stopDrawing, Modifier.readFrom(named))
            }
        }
    }
}

private fun Drawing.isNamed(text: String) = name.equals(text, ignoreCase = true)

private fun DrawScope.drawBoard(m: Material, points: FloatArray, color: Color, path: Path) {
    val margin = MARGIN.toPx()
    val w = size.width - margin * 2
    val middle = size.height / 2
    val reach = middle - margin
    val fine = 1.dp.toPx()
    // Riscos de régua: o meio, as pontas do ciclo e os quartos.
    drawLine(m.outline, Offset(margin, middle), Offset(margin + w, middle), fine)
    for (i in 0..4) {
        val at = margin + w * i / 4
        val tall = if (i == 0 || i == 4) reach else 6.dp.toPx()
        drawLine(m.outline, Offset(at, middle - tall), Offset(at, middle + tall), fine)
    }
    path.reset()
    points.forEachIndexed { i, v ->
        val px = margin + w * i / (points.size - 1)
        if (i == 0) path.moveTo(px, middle - v * reach) else path.lineTo(px, middle - v * reach)
    }
    val line = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    translate(0f, 2.dp.toPx()) { drawPath(path, m.groove, style = line) }
    drawPath(path, color, style = line)
}

private val MARGIN = 24.dp

/** Risca de um ponto a outro. Ida e volta do dedo valem igual. */
internal fun scratch(points: FloatArray, x0: Float, y0: Float, x1: Float, y1: Float): FloatArray {
    val next = points.copyOf()
    val top = points.lastIndex
    val a = (x0 * top).roundToInt().coerceIn(0, top)
    val b = (x1 * top).roundToInt().coerceIn(0, top)
    if (a == b) {
        next[b] = y1
        return next
    }
    val step = if (b > a) 1 else -1
    var i = a
    while (true) {
        next[i] = y0 + (y1 - y0) * abs(i - a) / abs(b - a)
        if (i == b) break
        i += step
    }
    return next
}

/** Média com os vizinhos, dando a volta no fim do ciclo: tira o tremor da mão e deixa o som mais redondo. */
internal fun smooth(points: FloatArray): FloatArray {
    val n = points.size
    val reach = n / 32
    return FloatArray(n) { i ->
        var sum = 0f
        for (k in -reach..reach) sum += points[(i + k + n) % n]
        sum / (reach * 2 + 1)
    }
}
