package app.ressoa.design

import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** O leitor de tela está ligado, com o toque explorando a tela. */
@Composable
fun readerIsOn(): Boolean {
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
 * A resposta a um gesto feito pelo leitor de tela. Posta no estado da peça, ele a diz uma vez; um instante depois ela some, para não ser
 * lida de novo quando já estiver velha.
 */
@Composable
fun rememberAnswer(): MutableState<String> {
    val answer = remember { mutableStateOf("") }
    LaunchedEffect(answer.value) {
        delay(HEARD)
        answer.value = ""
    }
    return answer
}

private const val HEARD = 3_000L

/** O que está escrito já foi dito pela peça em volta. */
val UNREAD: Modifier = Modifier.clearAndSetSemantics {}

/**
 * O leitor de tela lê estas peças juntas. Sem isto ele segue o lugar de cada uma na tela: uma tecla mais alta que o texto da linha dela
 * conta como parte da linha de cima e é lida antes dele.
 */
fun Modifier.readTogether(): Modifier = semantics { isTraversalGroup = true }

/** Lidas juntas, e com [name] dito ao entrar. */
private fun SemanticsPropertyReceiver.together(name: String?) {
    isTraversalGroup = true
    if (name != null) contentDescription = name
}

/** Uma escolha entre peças lado a lado, ou uma embaixo da outra. Em mais de uma fileira, use [choiceGrid]. */
fun Modifier.choiceRow(name: String? = null): Modifier = selectableGroup().semantics { together(name) }

/**
 * Dá [name] a uma fileira de [count] peças que não são uma escolha só. Um nome posto sem dizer que é uma lista viraria uma parada a mais,
 * lida antes de toda a tela.
 */
fun Modifier.namedRow(name: String, count: Int): Modifier = semantics {
    together(name)
    collectionInfo = CollectionInfo(1, count)
}

/**
 * Uma escolha entre [count] peças que ocupam mais de uma fileira. O Compose numera cada peça dentro da fileira dela, e o leitor de
 * tela diria "1 de 12" uma vez em cada uma. Aqui a peça diz o próprio lugar, com [choiceAt].
 */
fun Modifier.choiceGrid(count: Int, name: String? = null): Modifier = semantics {
    together(name)
    collectionInfo = CollectionInfo(count, 1)
}

/** A peça [index] de uma [choiceGrid], contada de zero. */
fun Modifier.choiceAt(index: Int): Modifier = semantics { collectionItemInfo = CollectionItemInfo(index, 1, 0, 1) }

/**
 * O leitor de tela continua por esta peça quando ela aparece e está [ready]. Sem isto, quando a peça tocada some da tela, a leitura volta
 * para o alto, e quem usa o app de ouvido precisa achar o caminho de novo.
 */
fun Modifier.readFrom(ready: Boolean = true): Modifier = readFrom(ready) {}

private fun Modifier.readFrom(ready: Boolean, onRead: () -> Unit): Modifier = composed {
    if (!readerIsOn()) return@composed Modifier
    val focus = remember { FocusRequester() }
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        delay(KNOWN)
        focus.requestFocus()
        onRead()
    }
    Modifier.focusRequester(focus).focusable()
}

/**
 * Em quanto tempo o leitor já conhece uma peça nova. O Compose conta a ele o que há na tela de décimo em décimo de segundo, e ele ignora
 * sem avisar um foco pedido antes disso.
 */
internal const val KNOWN = 300L

/** O caminho de volta de um campo, de um teclado ou de uma escolha que ocupou o lugar das outras peças. */
@Stable
class ReadBack internal constructor() {
    internal var due by mutableStateOf(false)
}

/** Quando o que está [open] se fecha, a leitura volta, uma vez, para a peça marcada com `readFrom` deste caminho. */
@Composable
fun rememberReadBack(open: Boolean): ReadBack {
    val back = remember { ReadBack() }
    val reader = readerIsOn()
    val before = remember { booleanArrayOf(open) }
    LaunchedEffect(open) {
        val closed = before[0] && !open
        before[0] = open
        back.due = closed && reader
        // Sem a peça na tela, o pedido ficaria guardado, e puxaria a leitura bem depois, quando ela aparecesse.
        delay(1_000)
        back.due = false
    }
    return back
}

/** A leitura volta para esta peça pelo caminho [back]. */
fun Modifier.readFrom(back: ReadBack): Modifier = readFrom(back.due) { back.due = false }

/**
 * Uma caixa invisível por casa de uma grade desenhada de uma vez, para o leitor de tela dizer e tocar cada uma. Ele lê uma fileira de cada
 * vez, de cima para baixo: soltas, duas fileiras que se tocam por um pixel contam como uma só, lida em zigue-zague.
 */
@Composable
fun ReadGrid(columns: Int, rows: Int, cell: SemanticsPropertyReceiver.(column: Int, row: Int) -> Unit) {
    Column(Modifier.fillMaxSize().readTogether()) {
        repeat(rows) { row ->
            Row(Modifier.weight(1f).readTogether()) {
                repeat(columns) { column -> Box(Modifier.weight(1f).fillMaxHeight().semantics { cell(column, row) }) }
            }
        }
    }
}

/**
 * Uma fita que anda com o som, para o leitor de tela. Ele diz [name] e o lugar, escrito por [say], ao chegar nela. Depois só fala quando um
 * gesto dele pula ou quando o som para: dito a cada segundo, o lugar cobriria a música.
 *
 * [jump] anda um pedaço da fita, para a frente ou para trás, e devolve onde o som ficou. Os lugares vão de 0 a 1.
 */
fun Modifier.movingPlace(
    name: String, position: () -> Float, say: (place: Float) -> String, jump: (from: Float, by: Float) -> Float,
): Modifier = composed {
    val view = LocalView.current
    val reader = readerIsOn()
    val now by rememberUpdatedState(position)
    val words by rememberUpdatedState(say)
    val move by rememberUpdatedState(jump)
    fun here() = now().coerceIn(0f, 1f)
    var told by remember { mutableStateOf(Snapshot.withoutReadObservation { words(here()) }) }
    LaunchedEffect(name, reader) {
        snapshotFlow { words(here()) }.collectLatest { place ->
            var at = here()
            var still = 0L
            while (reader && still < STOPPED && view.readerIsAt(name)) {
                delay(LOOK)
                still = if (here() == at) still + LOOK else 0
                at = here()
            }
            told = place
        }
    }
    // O passo do leitor é contado do lugar que a peça tinha quando ele a leu, e o som já andou: dele só vale a distância.
    val read = remember { floatArrayOf(0f) }
    semantics {
        contentDescription = name
        // Sem um estado escrito, o leitor diria o número cru da faixa: "0,0509".
        stateDescription = told
        read[0] = Snapshot.withoutReadObservation { here() }
        progressBarRangeInfo = ProgressBarRangeInfo(read[0], 0f..1f)
        setProgress { target ->
            val from = here()
            val by = target - read[0]
            told = words(move(from, if (abs(abs(by) - STEP) < 1e-4f) by else target - from))
            true
        }
    }
}

/** De quanto em quanto tempo a fita olha se o leitor ainda está nela, e por quanto tempo o som fica no lugar até contar como parado. */
private const val LOOK = 200L
private const val STOPPED = 600L

/** Quanto o Compose anda na faixa a cada gesto do leitor. */
private const val STEP = 1f / 20

/** O leitor de tela está parado na peça chamada [name]. */
private fun View.readerIsAt(name: String): Boolean =
    accessibilityNodeProvider?.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)?.contentDescription?.toString() == name

/** Se [value] já mudou desde que a tela apareceu. É o que separa quem fechou uma gaveta aqui de quem acabou de chegar. */
@Composable
fun hasChanged(value: Any?): Boolean {
    val first = remember { value }
    val changed = remember { booleanArrayOf(false) }
    if (value != first) changed[0] = true
    return changed[0]
}
