package app.ressoa

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.ressoa.data.ThemeSetting
import app.ressoa.design.ThemeChoice
import app.ressoa.design.edgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val container = ressoaApp?.container
        if (container == null) {
            super.onCreate(null)
            return finish()
        }
        installSplashScreen().setKeepOnScreenCondition { container.settings.value == null }
        edgeToEdge { ThemeChoice.valueOf((container.settings.value?.theme ?: ThemeSetting.SYSTEM).name) }
        super.onCreate(savedInstanceState)
        setContent { RessoaRoot(container) }
        // Recriada, a tela traz o mesmo pedido, que já foi atendido.
        if (savedInstanceState == null) container.share.receive(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        ressoaApp?.container?.share?.receive(intent)
    }
}
