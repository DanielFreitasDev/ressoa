package app.ressoa.feature.speaker

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.ressoa.data.CurvePoint
import app.ressoa.data.Speaker
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import app.ressoa.shots.connectSpeaker
import app.ressoa.shots.pass
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.pow
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
class SpeakerShots {
    @get:Rule
    val shots = Shots()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private var rig: SpeakerRig? = null

    private fun open(name: String? = "JBL Flip 7", vararg saved: Speaker): SpeakerRig {
        connectSpeaker(app, name)
        val rig = SpeakerRig(app).also { this.rig = it }
        runBlocking { saved.forEach { rig.data.speakers.save(it) } }
        rig.waitFor("as guardadas aparecerem") { rig.state.saved.value.size == saved.size }
        return rig
    }

    @After
    fun fecha() {
        rig?.close()
    }

    /** A curva de velocidade de duas ressonâncias, com o pico em 1. */
    private fun curve(hz: Double, q: Double, second: Double = hz * 2.1, part: Double = 0.35): List<CurvePoint> {
        fun swing(f: Double, at: Double, q: Double) = 1 / sqrt(1 + q * q * (f / at - at / f).pow(2))
        val all = List(Tremor.POINTS) { swing(Tremor.hz(it), hz, q) + part * swing(Tremor.hz(it), second, 5.0) }
        return all.mapIndexed { i, v -> CurvePoint(Tremor.hz(i).toFloat(), (v / all.max()).toFloat()) }
    }

    private val flip = Speaker("bt:JBL Flip 7", "JBL Flip 7", shakeHz = 73.4f, curve = curve(73.4, 2.6))
    private val kitchen = Speaker("bt:JBL Go 4", "A da cozinha", shakeHz = 98f, curve = curve(98.0, 4.0, 160.0, 0.5), syncOffsetMs = 30)
    private val party = Speaker("bt:JBL Boombox 3", "JBL Boombox 3", shakeHz = 46.5f, curve = curve(46.5, 1.8))
    private val unknown = Speaker("bt:Caixa da Ana", "Caixa da Ana", bassLimitHz = 82f, syncOffsetMs = -45)

    private fun shoot(name: String, looks: List<Look> = Look.main, act: ComposeTestRule.() -> Unit = {}) =
        shots.take(name, looks, act = act) { SpeakerScreen(rig!!.state, onBack = {}, Modifier.fillMaxSize()) }

    @Test
    fun `sem caixinha`() {
        open(null, flip, kitchen)
        shoot("sem-caixinha", Look.all)
    }

    @Test
    fun `caixinha nova, sem medida`() {
        open()
        shoot("ponto-inicio", Look.all)
    }

    @Test
    fun `medindo`() {
        val rig = open()
        shoot("ponto-medindo") {
            // A foto anterior deixou um resto de som: ele acaba antes de esta começar.
            rig.pass(0.5)
            val quiet = rig.heard.size
            rig.state.toggleMeasuring()
            rig.pass(0.5)
            val from = ((quiet until rig.heard.size).first { rig.heard[it] != 0f } + LateOutput.LATE) * 1_000_000_000L / 48_000
            // O celular escorrega um pouco no caminho, para o aviso aparecer.
            val box = ShakyBox(listOf(Resonance(74.0, 2.6), Resonance(150.0, 5.0, 0.7)), push = 3.0, slips = listOf(3.0))
            rig.pass(8.1, from to box.feel(IdealSweep(rig.state.sweep).sound(69.0), IdealSweep.RATE))
            // A curva ao vivo é calculada em outra thread.
            Thread.sleep(400)
            rig.pass(0.3)
        }
    }

    @Test
    fun `ponto achado`() {
        open(saved = arrayOf(flip))
        shoot("ponto-achado")
    }

    @Test
    fun `medida recusada`() {
        val rig = open()
        shoot("ponto-recusado") {
            rig.state.toggleMeasuring()
            rig.pass(SweepPlan().total + 2)
            rig.waitFor("a medida acabar") { !rig.state.measuring }
        }
    }

    @Test
    fun `treme-caixa parado e tocando`() {
        val rig = open(saved = arrayOf(flip))
        rig.state.open(SpeakerTab.SHAKE)
        shoot("treme-caixa", Look.main + Look.ENGLISH)
        shoot("treme-caixa-tocando") {
            rig.state.setShakeHz(58.3)
            rig.state.toggleShake()
            rig.pass(3.0)
        }
    }

    @Test
    fun `protecao`() {
        val rig = open(saved = arrayOf(flip))
        rig.state.open(SpeakerTab.GUARD)
        shoot("protecao")
        shoot("protecao-confirmar") { rig.state.setProtection(false) }
    }

    @Test
    fun `protecao sem saber o grave, e o grave digitado`() {
        val rig = open("Caixa da Ana")
        rig.state.open(SpeakerTab.GUARD)
        shoot("protecao-sem-grave")
        shoot("grave-digitado") {
            rig.state.typingReach = true
            repeat(6) {
                rig.pass(0.1)
                mainClock.pass(100)
            }
            onNodeWithContentDescription("6").performClick()
            onNodeWithContentDescription("5").performClick()
        }
    }

    @Test
    fun `sincronia`() {
        val rig = open(saved = arrayOf(kitchen.copy(deviceKey = "bt:JBL Flip 7")))
        rig.state.open(SpeakerTab.SYNC)
        shoot("sincronia-parada")
        shoot("sincronia-tocando") {
            rig.state.toggleClaps()
            rig.pass(2.78)
        }
        shots.take("sincronia-efeitos-reduzidos", listOf(Look.DARK), act = {
            rig.state.toggleClaps()
            rig.pass(2.95)
        }) { RessoaTheme(ThemeChoice.DARK, reduced = true) { SpeakerScreen(rig.state, onBack = {}, Modifier.fillMaxSize()) } }
        shoot("sincronia-cega") {
            rig.state.startBlind()
            rig.pass(1.0)
            repeat(4) { rig.pass(1.0); rig.state.tapBlind(rig.nanos) }
        }
    }

    @Test
    fun `guardadas`() {
        val rig = open(saved = arrayOf(flip, kitchen, party, unknown))
        rig.state.open(SpeakerTab.SAVED)
        shoot("guardadas") { onNode(hasText("JBL Flip 7", substring = true) and hasClickAction()).performClick() }
        shoot("guardadas-esquecida", listOf(Look.DARK, Look.BIG_TEXT)) { rig.state.forget(party) }
    }

    @Test
    fun `nenhuma guardada`() {
        open().state.open(SpeakerTab.SAVED)
        shoot("guardadas-nenhuma", listOf(Look.LIGHT))
    }
}
