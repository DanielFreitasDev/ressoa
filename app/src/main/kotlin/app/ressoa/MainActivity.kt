package app.ressoa

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val container = (application as RessoaApp).container
        installSplashScreen().setKeepOnScreenCondition { container.settings.value == null }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { RessoaRoot(container) }
        // Recriada, a tela traz o mesmo pedido, que já foi atendido.
        if (savedInstanceState == null) container.share.receive(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        (application as RessoaApp).container.share.receive(intent)
    }
}
