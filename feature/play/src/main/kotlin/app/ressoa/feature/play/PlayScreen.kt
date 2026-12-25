package app.ressoa.feature.play

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import app.ressoa.design.Ressoa
import app.ressoa.visual.StageTheme
import app.ressoa.visual.android.LocalStage
import kotlin.math.roundToInt

/** Brincar: tela cheia, sem palavras. Sai-se segurando os dois cantos de cima por dois segundos; com o mouse, um deles basta. */
@Composable
fun PlayScreen(state: PlayState, onExit: () -> Unit, modifier: Modifier = Modifier) {
    val exit by rememberUpdatedState(onExit)
    val theme = Ressoa.material.stage
    val reduced = Ressoa.reduced
    BackHandler(onBack = state::showWayOut)
    FullScreen()
    val stage = LocalStage.current
    DisposableEffect(stage) {
        // A placa do app fica toda coberta: parada, deixa a placa de vídeo livre para a criança.
        stage?.update { it.copy(paused = true) }
        onDispose { stage?.update { it.copy(paused = false) } }
    }
    // Fora da tela, o motor volta ao normal: o widget não pode herdar o volume e o corte de agudos da criança.
    LifecycleStartEffect(state) {
        state.open()
        onStopOrDispose { state.close() }
    }
    LaunchedEffect(state.leaving) { if (state.leaving) exit() }
    LaunchedEffect(state.awake) { while (state.awake) withFrameNanos(state::frame) }

    BoxWithConstraints(modifier.fillMaxSize().background(Ressoa.material.plate)) {
        val density = LocalDensity.current
        val cutout = WindowInsets.displayCutout
        val direction = LocalLayoutDirection.current
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val left = cutout.getLeft(density, direction).toFloat()
        val top = cutout.getTop(density).toFloat()
        val right = cutout.getRight(density, direction).toFloat()
        Fit(state, theme, reduced, floatArrayOf(width, height, density.density, left, top, right))
        Spacer(
            Modifier
                .fillMaxSize()
                .systemGestureExclusion()
                .pointerInput(state) {
                    awaitPointerEventScope {
                        while (true) for (change in awaitPointerEvent().changes) {
                            val at = change.position
                            when {
                                change.changedToDownIgnoreConsumed() ->
                                    state.down(change.id.value, at.x, at.y, mouse = change.type == PointerType.Mouse)
                                change.changedToUpIgnoreConsumed() -> state.up(change.id.value)
                                at != change.previousPosition -> state.move(change.id.value, at.x, at.y)
                            }
                            change.consume()
                        }
                    }
                }
                .drawBehind { scene(state) },
        )
        Reader(state, width, height)
    }
}

/** Leva o tamanho e o tema à cena só quando mudam. */
@Composable
private fun Fit(state: PlayState, theme: StageTheme, reduced: Boolean, size: FloatArray) {
    val key = remember(state, theme, reduced, size.toList()) { Any() }
    DisposableEffect(key) {
        state.resize(size[0], size[1], size[2], size[3], size[4], size[5], theme, reduced)
        onDispose {}
    }
}

private fun DrawScope.scene(state: PlayState) {
    state.tick
    val world = state.world
    val ink = world.ink
    world.backdrop(this)
    val mesh = state.mesh
    mesh.clear()
    mesh.filings = !ink.dark
    mesh.arc = state.arc
    world.fill(mesh)
    drawIntoCanvas { mesh.draw(it.nativeCanvas) }
    world.front(this)
    state.arc.draw(this, ink, state.place, ink.note(state.glowNote), state.glow)
    state.arc.drawCorners(this, ink, state.cornersShown, state.hold)
}

/** O que o leitor de tela encontra: a saída, as nove figuras e as peças da cena. Nada aqui recebe toque nem aparece. */
@Composable
private fun Reader(state: PlayState, width: Float, height: Float) {
    state.arrangement
    val arc = state.arc
    val corner = arc.cornerCenter(0)
    val leave = stringResource(R.string.play_exit)
    Node(corner.x, corner.y, arc.corner / 2, leave) {
        role = Role.Button
        onClick { state.leave(); true }
    }
    for (place in Place.entries) {
        val label = stringResource(place.label)
        val here = place == state.place
        Node(arc.x[place.ordinal], arc.y[place.ordinal], arc.corner * 0.4f, label) {
            role = Role.Tab
            selected = here
            // As figuras formam um arco. Pela altura, a primeira seria lida depois da quinta.
            traversalIndex = 1f + place.ordinal
            onClick { state.go(place); true }
        }
    }
    val spots = state.world.spots
    if (spots.isEmpty()) {
        val middle = (arc.bottom + height) / 2
        Node(width / 2, middle, minOf(width / 2, height - middle), stringResource(R.string.play_touch, stringResource(state.place.label))) {
            role = Role.Button
            traversalIndex = SCENE
            onClick { state.sample(); true }
        }
    }
    for (spot in spots) Node(spot.x, spot.y, spot.radius, stringResource(spot.label, spot.number)) {
        role = Role.Button
        traversalIndex = SCENE
        onClick { state.tap(spot); true }
    }
}

/** As peças da cena são lidas depois das figuras. */
private val SCENE = 1f + Place.entries.size

@Composable
private fun Node(x: Float, y: Float, radius: Float, label: String, actions: SemanticsPropertyReceiver.() -> Unit) {
    val side = with(LocalDensity.current) { (radius * 2).toDp() }
    Box(
        Modifier.offset { IntOffset((x - radius).roundToInt(), (y - radius).roundToInt()) }.size(side).semantics {
            contentDescription = label
            actions()
        },
    )
}

/** Sem barras do Android e com a tela sempre acesa, enquanto a área está aberta. */
@Composable
private fun FullScreen() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val stayedOn = view.keepScreenOn
        view.keepScreenOn = true
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            view.keepScreenOn = stayedOn
            bars?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
