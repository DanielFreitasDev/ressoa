package app.ressoa.feature.speaker

import android.app.Application
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.CurvePoint
import app.ressoa.data.Speaker
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import kotlin.math.pow
import kotlin.math.sqrt
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** O que se lê e o que se aperta inteiros com o app em metade da tela ou menos. */
@RunWith(RobolectricTestRunner::class)
class SplitShots {
    @get:Rule
    val shots = Shots()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private var rig: SpeakerRig? = null

    private fun open(vararg saved: Speaker): SpeakerRig {
        connectSpeaker(app, "JBL Flip 7")
        val rig = SpeakerRig(app).also { this.rig = it }
        runBlocking { saved.forEach { rig.data.speakers.save(it) } }
        rig.waitFor("as guardadas aparecerem") { rig.state.saved.value.size == saved.size }
        return rig
    }

    @After
    fun fecha() {
        rig?.close()
    }

    private val curve = List(Tremor.POINTS) { i ->
        val hz = Tremor.hz(i)
        CurvePoint(hz.toFloat(), (1 / sqrt(1 + 6.8 * (hz / 73.4 - 73.4 / hz).pow(2))).toFloat())
    }
    private val flip = Speaker("bt:JBL Flip 7", "JBL Flip 7", shakeHz = 73.4f, curve = curve)

    private fun shoot(name: String, act: ComposeTestRule.() -> Unit = {}) =
        shots.split(name, act) { SpeakerScreen(rig!!.state, onBack = {}, Modifier.fillMaxSize()) }

    @Test
    fun `caixinha com a tela dividida`() {
        open()
        shoot("ponto")
    }

    @Test
    fun `medindo com a tela dividida`() {
        val rig = open()
        shoot("medindo") {
            rig.pass(0.5)
            rig.state.toggleMeasuring()
            rig.pass(6.0)
        }
    }

    @Test
    fun `ponto achado com a tela dividida`() {
        open(flip)
        shoot("achado")
    }

    @Test
    fun `treme-caixa com a tela dividida`() {
        val rig = open(flip)
        rig.state.open(SpeakerTab.SHAKE)
        shoot("treme-caixa") {
            rig.state.setShakeHz(58.3)
            if (!rig.state.sounding.value) rig.state.toggleShake()
            rig.pass(3.0)
        }
    }

    @Test
    fun `protecao com a tela dividida`() {
        val rig = open(flip)
        rig.state.open(SpeakerTab.GUARD)
        shoot("protecao")
        // Sair da tela desiste do número: cada janela o abre de novo.
        shoot("grave-digitado") {
            rig.state.typingReach = true
            rig.pass(0.5)
        }
    }

    @Test
    fun `sincronia com a tela dividida`() {
        val rig = open(flip.copy(syncOffsetMs = 30))
        rig.state.open(SpeakerTab.SYNC)
        shoot("sincronia") {
            if (!rig.state.clapping) rig.state.toggleClaps()
            rig.pass(2.5)
        }
        shoot("sincronia-cega") {
            rig.state.startBlind()
            rig.pass(1.0)
            repeat(4) { rig.pass(1.0); rig.state.tapBlind(rig.nanos) }
        }
    }
}

/** Os quatro tamanhos de janela, cada um também no outro tema e com a letra a 200%. */
private fun Shots.split(name: String, change: ComposeTestRule.() -> Unit = {}, content: @Composable () -> Unit) {
    val act = changing(change)
    take("dividida-$name", Look.split, act = act, content = content)
    for (look in Look.split) take("dividida-$name-outro-tema", listOf(look), act = act) {
        RessoaTheme(if (look.dark) ThemeChoice.LIGHT else ThemeChoice.DARK) {
            Box(Modifier.fillMaxSize().background(Ressoa.material.plate)) { content() }
        }
    }
    take("dividida-$name-letra-200", Look.split, act = act) {
        // A letra de 200% do Android não cresce por igual: por isso a escala vem de uma configuração, e não de um número.
        val big = Configuration(LocalConfiguration.current).apply { fontScale = 2f }
        val context = LocalContext.current.createConfigurationContext(big)
        CompositionLocalProvider(LocalConfiguration provides big, LocalDensity provides Density(context), content = content)
    }
}

/** Na primeira foto de um teste, ninguém avisa a tela do que [change] mudou, e ela sairia como estava antes. */
private fun changing(change: ComposeTestRule.() -> Unit): ComposeTestRule.() -> Unit = {
    change()
    Snapshot.sendApplyNotifications()
}
