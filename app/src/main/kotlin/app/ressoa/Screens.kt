package app.ressoa

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState.InProgress
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

/**
 * A tela de cima de [backStack] e a passagem de uma para outra. No gesto de voltar, a de baixo aparece enquanto o dedo anda.
 *
 * A pilha é da Navigation 3, mas não o `NavDisplay` dela, que faria isto: ele esquecia a tela que saía antes de ela sair, e fechava o app
 * quando um toque caía no quadro em que a troca anterior terminava (D111).
 */
@Composable
internal fun Screens(backStack: List<NavKey>, onBack: () -> Unit, modifier: Modifier = Modifier, screen: (NavKey) -> NavEntry<NavKey>) {
    val entries = rememberDecoratedNavEntries(backStack, listOf(rememberSaveableStateHolderNavEntryDecorator()), screen)
    val top = entries.last()
    val below = entries.getOrNull(entries.lastIndex - 1)
    val scene = remember { SeekableTransitionState(top) }
    val transition = rememberTransition(scene, label = "telas")
    // O `PredictiveBackHandler` volta dentro de uma corrotina: com o celular preso, o segundo gesto da fila cancelava o primeiro.
    val gesture = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(gesture, isBackEnabled = below != null, onBackCompleted = onBack)
    // Quanto o dedo já puxou, de 0 a 1; nulo sem gesto.
    val pulled = (gesture.transitionState as? InProgress)?.latestEvent?.progress
    LaunchedEffect(top, pulled) {
        if (pulled != null && below != null) scene.seekTo(pulled, below) else scene.animateTo(top)
    }
    transition.AnimatedContent(
        modifier,
        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) using null },
        contentKey = { it.contentKey },
    ) { entry ->
        // Quem deu lugar a outra tela para já no começo da troca, e não no fim: uma nota presa não pode soar até lá, e o "voltar" dela não
        // pode passar na frente do da tela de cima.
        val most = when (entry.contentKey) {
            top.contentKey -> if (transition.currentState == transition.targetState) Lifecycle.State.RESUMED else Lifecycle.State.STARTED
            below?.contentKey -> if (pulled != null) Lifecycle.State.STARTED else Lifecycle.State.CREATED
            else -> Lifecycle.State.CREATED
        }
        // Nem ouve mais o dedo: o segundo de dois toques seguidos na seta de voltar tiraria da pilha a tela de baixo.
        Box(if (entry.contentKey == top.contentKey) Modifier else Deaf, propagateMinConstraints = true) {
            CompositionLocalProvider(LocalLifecycleOwner provides rememberLifecycleOwner(most)) { entry.Content() }
        }
    }
}

/** Engole os toques antes de eles chegarem ao conteúdo. A tela que sai passa das bordas do lugar dela, e lá também. */
private object Deaf : ModifierNodeElement<Deaf.Node>() {
    override fun create() = Node()
    override fun update(node: Node) = Unit
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 1

    class Node : Modifier.Node(), PointerInputModifierNode {
        override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
            if (pass == PointerEventPass.Initial) pointerEvent.changes.forEach { it.consume() }
        }

        override fun onCancelPointerInput() = Unit
        override fun interceptOutOfBoundsChildEvents() = true
    }
}
