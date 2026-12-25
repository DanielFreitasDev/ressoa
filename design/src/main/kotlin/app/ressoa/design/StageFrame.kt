package app.ressoa.design

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import app.ressoa.visual.android.LocalStage
import app.ressoa.visual.android.StageEdge
import app.ressoa.visual.android.stageClear
import app.ressoa.visual.android.stageFocus

/**
 * Alturas das faixas de controles. Em um celular em pé, a placa fica com mais da metade da tela, mesmo com os três botões do Android
 * embaixo. Em tela baixa as peças encolhem juntas, e com letra grande só crescem as que têm texto.
 */
@Immutable
class PlateSizes(
    room: Dp, font: Float,
    /** Celular deitado: não há altura para tudo, e o que for menos importante sai. */
    val short: Boolean = false,
    /** Nem menores as peças cabem todas: o assunto da tela e o disco ficam no lugar, e o resto rola entre eles. */
    val low: Boolean = false,
    /** Tela dividida com outro app: sobra só uma tira, e nela não há palco. */
    val stageless: Boolean = low,
) {
    private val whole = if (short) 660.dp else 750.dp
    private val scale = (room / whole).coerceIn(0.80f, 1.25f)

    /** O assunto da tela, em letra grande. */
    val number = 64.dp * scale

    /** Linha de apoio, logo abaixo dele. */
    val note = 14.dp + 10.dp * font
    val tabs = maxOf(36.dp * scale, 24.dp * font)
    val strip = 36.dp * scale + 14.dp * font
    val wheel = 56.dp * (room / whole).coerceIn(0.60f, 1.25f)

    /** O disco e o que fica dos lados dele. Só no celular deitado encolhe: são duas fileiras de teclas, e o dedo é o mesmo. */
    val pads = 88.dp * if (short && !low) scale else maxOf(scale, 1f)
    val gap = 6.dp * scale

    /** A altura de tudo empilhado. */
    internal val stack = number + note + tabs + strip + wheel + pads + gap * 3

    /** Metade de uma tela dividida em pé: há palco, mas pouco. */
    val tight = !short && room < 520.dp
}

/** Celular deitado, ou uma tela larga como a de um tablet: cabem duas colunas. Metade de uma tela dividida não chega a tanto. */
fun isWide(width: Dp, height: Dp): Boolean = width >= 560.dp && width > height && height < 560.dp || width >= 840.dp

/** A coluna dos controles quando há duas, e também a da gaveta que os cobre. Com menos de 360 dp as teclas se espremem. */
fun sideWidth(width: Dp): Dp = (width * 0.48f).coerceIn(360.dp, 460.dp)

/** Baixo demais para o palco e os controles, um em cima do outro. Quem se arruma sem [StageFrame] usa a mesma conta. */
fun isLow(height: Dp, font: Float): Boolean = height < 220.dp + 100.dp * font

/**
 * A armação das áreas com palco: ele em cima e os controles embaixo, ao alcance do polegar; deitado, ele à esquerda e os controles
 * à direita. [controls] recebe as alturas e o ajuste do painel de que a areia desvia.
 *
 * Girar ou dividir a tela muda os dois de lugar sem recriar nenhum: o que se digitava, a gaveta aberta e a rolagem continuam.
 *
 * @param fitsLow os controles sabem se arrumar em [PlateSizes.low]. Sem isso, em uma tira muito baixa eles rolam por inteiro, e deitados
 * cada tela decide o que cede.
 * @param above o que ocupa a sobra em cima dos controles, com as duas colunas. É para a areia, quando o lugar dela é do instrumento.
 */
@Composable
fun StageFrame(
    modifier: Modifier = Modifier, stage: @Composable (Modifier) -> Unit, fitsLow: Boolean = false,
    above: (@Composable (Modifier) -> Unit)? = null,
    controls: @Composable (PlateSizes, panel: Modifier) -> Unit,
) {
    val sand = LocalStage.current
    val stageNow by rememberUpdatedState(stage)
    val controlsNow by rememberUpdatedState(controls)
    val movedStage = remember { movableContentOf { place: Modifier -> stageNow(place) } }
    val movedControls = remember { movableContentOf { sizes: PlateSizes, panel: Modifier -> controlsNow(sizes, panel) } }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val width = maxWidth
        val height = maxHeight
        val font = LocalDensity.current.fontScale
        if (isWide(width, height)) {
            // No tablet sobra altura: a areia continua por cima dos controles, como em pé.
            val tall = height >= 560.dp
            val room = maxOf(height * 1.9f, 520.dp)
            // Com letra grande, a pilha passa da altura do celular deitado. Quem cedia eram as teclas, até virarem riscos.
            val low = !tall && fitsLow && PlateSizes(room, font, short = true).stack > height + GIVE
            val shared = tall || above != null
            Row(Modifier.fillMaxSize()) {
                movedStage(Modifier.weight(1f).fillMaxHeight())
                Controls(
                    Modifier.width(sideWidth(width)).fillMaxHeight()
                        .then(if (shared) Modifier else Modifier.stageClear(sand, StageEdge.END, StageEdge.TOP, StageEdge.BOTTOM)),
                ) {
                    above?.invoke(Modifier.weight(1f).fillMaxWidth())
                    movedControls(
                        PlateSizes(room, font, short = !tall, low = low, stageless = false),
                        if (shared) Modifier.stageClear(sand, StageEdge.END, StageEdge.BOTTOM, margin = 12.dp) else Modifier,
                    )
                }
            }
        } else {
            val low = isLow(height, font)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                movedStage(Modifier.weight(1f).fillMaxWidth())
                // Começa pelo fim, onde fica o disco.
                val roll = rememberScrollState(Int.MAX_VALUE)
                val rolls = low && !fitsLow && height < ROLLED
                val rolling = if (rolls) Modifier.heightIn(max = height).plateScroll(roll).heightIn(max = ROLLED) else Modifier
                Controls(Modifier.widthIn(max = 640.dp).then(rolling)) {
                    movedControls(
                        PlateSizes(height, font, short = low, low = low),
                        Modifier.stageClear(sand, StageEdge.BOTTOM, StageEdge.START, StageEdge.END, margin = 12.dp),
                    )
                }
            }
        }
    }
}

/** A altura em que os controles de uma área ainda se arrumam sozinhos. */
private val ROLLED = 260.dp

/** Quanto as teclas podem ceder deitadas e ainda ficar do tamanho do dedo. */
private val GIVE = 8.dp

@Composable
private fun Controls(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier, verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) { content() }

/** A parte livre do palco: toque duplo abre a tela cheia, e o dedo empurra a areia. */
@Composable
fun StageArea(onFullScreen: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.stage_area)
    Box(
        modifier
            .stageFocus(LocalStage.current)
            .semantics { contentDescription = description; role = Role.Button; onClick { onFullScreen(); true } }
            .stageTouch()
            .pointerInput(onFullScreen) { detectTapGestures(onDoubleTap = { onFullScreen() }) },
    )
}

/** Leva a posição do dedo até o palco, sem consumir o gesto. */
@Composable
fun Modifier.stageTouch(): Modifier {
    val stage = LocalStage.current ?: return this
    val origin = remember { FloatArray(2) }
    return onGloballyPositioned { val b = it.boundsInWindow(); origin[0] = b.left; origin[1] = b.top }
        .pointerInput(stage) {
            awaitEachGesture {
                val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                stage.touch(first.position.x + origin[0], first.position.y + origin[1], first.pressure.coerceIn(0.3f, 1f))
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val point = event.changes.firstOrNull { it.id == first.id } ?: break
                        if (!point.pressed) break
                        stage.touch(point.position.x + origin[0], point.position.y + origin[1], point.pressure.coerceIn(0.3f, 1f))
                    }
                } finally {
                    // A peça pode sair da tela com o dedo ainda em cima.
                    stage.touch(0f, 0f, 0f)
                }
            }
        }
}
