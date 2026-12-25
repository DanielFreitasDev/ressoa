package app.ressoa.visual.android

import android.content.Context
import android.os.PerformanceHintManager
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.viewinterop.AndroidView
import app.ressoa.visual.StageTheme

/** O palco. Fica atrás de tudo e ocupa a janela inteira; os controles são desenhados por cima da mesma placa. */
@Composable
fun Stage(controller: StageController, theme: StageTheme, reduced: Boolean, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    // Antes de a superfície nascer: ela já sai com a cor certa no primeiro quadro.
    SideEffect { controller.update { it.copy(theme = theme, reduced = reduced, density = density) } }
    // O leitor de tela não para aqui: quem fala do palco é a área livre dele.
    Box(modifier.clearAndSetSemantics {}) {
        AndroidView(
            factory = { context -> StageView(context, controller) },
            modifier = Modifier.fillMaxSize(),
            onRelease = { it.release() },
        )
        AndroidView(factory = { context -> ShaderLayer(context, controller) }, modifier = Modifier.fillMaxSize())
    }
}

private class StageView(context: Context, controller: StageController) : SurfaceView(context), SurfaceHolder.Callback2 {
    private val renderer = StageRenderer(controller, context.getSystemService(PerformanceHintManager::class.java))

    init {
        holder.addCallback(this)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.registerFrameCommitCallback { renderer.start() }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        // Pede a taxa máxima da tela; sem isso muitos aparelhos caem para 60 Hz quando ninguém toca neles.
        val fastest = display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: 120f
        holder.surface.setFrameRate(fastest, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT, Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS)
        renderer.attach(holder.surface)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        renderer.resize(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) = renderer.detach()

    override fun surfaceRedrawNeeded(holder: SurfaceHolder) = Unit

    override fun surfaceRedrawNeededAsync(holder: SurfaceHolder, drawingFinished: Runnable) {
        renderer.drawNow { drawingFinished.run() }
    }

    fun release() = renderer.release()
}
