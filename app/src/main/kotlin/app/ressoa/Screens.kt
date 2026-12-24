package app.ressoa

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
        CompositionLocalProvider(LocalLifecycleOwner provides rememberLifecycleOwner(most)) { entry.Content() }
    }
}
