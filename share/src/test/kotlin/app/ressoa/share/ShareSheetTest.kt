package app.ressoa.share

import android.Manifest
import android.app.AppOpsManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import app.ressoa.data.RessoaData
import app.ressoa.data.RessoaFile
import app.ressoa.design.RessoaTheme
import app.ressoa.playback.Changes
import app.ressoa.playback.Heard
import app.ressoa.playback.Layer
import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import app.ressoa.songs.SongCatalog
import app.ressoa.theory.skins.Skin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val QUESTION = "Quer um aviso quando ficar pronto?"

/** "Alterar ajustes do sistema", que no Robolectric já nasce liberada. */
private fun allowSettings(on: Boolean) = shadowOf(context.getSystemService(AppOpsManager::class.java)).setMode(
    AppOpsManager.OPSTR_WRITE_SETTINGS, Process.myUid(), context.packageName,
    if (on) AppOpsManager.MODE_ALLOWED else AppOpsManager.MODE_IGNORED,
)

private class Scene(codecs: Codecs = SlowCodecs()) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val data = RessoaData(context, scope)
    val state = ShareState(context, scope, data.exchange, synthBank(), { null }, { VideoLook() }, codecs)
}

@RunWith(RobolectricTestRunner::class)
class ShareSheetShots {
    @get:Rule
    val shots = Shots()

    private val gate = CountDownLatch(1)
    private val scene = Scene(SlowCodecs(gate))
    private val state = scene.state
    private val elise = runBlocking { SongCatalog(context.assets).load("fur-elise") }

    @After
    fun close() {
        gate.countDown()
        scene.scope.cancel()
    }

    private fun shoot(name: String, looks: List<Look> = Look.main) = shots.take(name, looks) { ShareSheet(state, elise, onDismiss = {}) }

    @Test
    fun `abertura`() = shoot("folha", Look.all)

    @Test
    fun `video escolhido`() {
        state.format = ShareFormat.VIDEO
        shoot("folha-video")
    }

    @Test
    fun `com o que mudou no tocador`() {
        state.format = ShareFormat.VIDEO
        state.show(Heard(elise, Changes(speed = 0.8, semitones = 2, skin = Skin.CHIPTUNE, varied = true, silent = setOf(Layer.BASS))))
        shoot("folha-mudancas", Look.main + Look.ENGLISH)
    }

    @Test
    fun `video em preparo`() {
        val job = state.start(elise, ShareFormat.VIDEO, Goal.Send)
        waitFor("começar") { job.phase == Phase.Working }
        job.progress = 0.42f
        shoot("folha-preparo", Look.main + Look.ENGLISH)
    }

    @Test
    fun `na fila`() {
        state.start(tune(2), ShareFormat.AUDIO, Goal.Send)
        state.start(elise, ShareFormat.AUDIO, Goal.Send)
        shoot("folha-fila")
    }

    @Test
    fun `pede a permissao do toque`() {
        allowSettings(false)
        state.asking = RingtoneKind.CALL
        shoot("folha-permissao")
    }

    /** O codificador parado segura o pedido: sem isso, o fim de verdade passaria por cima do que a foto mostra. */
    private fun ended(phase: Phase) {
        val job = state.start(elise, ShareFormat.AUDIO, Goal.Keep)
        waitFor("começar") { job.phase == Phase.Working }
        job.phase = phase
    }

    @Test
    fun `guardado`() {
        ended(Phase.Ready(Uri.EMPTY))
        shoot("folha-guardado")
    }

    @Test
    fun `sem espaco`() {
        ended(Phase.Failed(noRoom = true))
        shoot("folha-sem-espaco")
    }

    @Test
    fun `arquivo recusado`() {
        val uri = Uri.parse("content://conversas/cortado")
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { RessoaFile(tune(4)).toBytes().copyOf(900).inputStream() }
        state.receive(Intent(Intent.ACTION_VIEW, uri))
        waitFor("a recusa") { state.arrival != null }
        shots.take("recusado") { ArrivalSheet(state, onSong = {}) }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp")
class ShareSheetTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val scene = Scene()
    private val state = scene.state
    private val song = tune(2)

    @Before
    fun prepare() = forgetFolders()

    @After
    fun close() = scene.scope.cancel()

    private fun open() {
        allowSettings(false)
        compose.setContent { RessoaTheme { ShareSheet(state, song, onDismiss = {}, Modifier.fillMaxSize()) } }
        compose.waitForIdle()
    }

    private fun tap(description: String) {
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun next(): Intent? = shadowOf(compose.activity).nextStartedActivity

    @Test
    fun `escolher MIDI e enviar abre a lista de aplicativos uma vez so`() {
        open()
        compose.onNodeWithText("MIDI").performClick()
        tap("Enviar")
        val job = state.of(song)!!
        assertEquals(ShareFormat.MIDI, job.format)
        waitFor("a lista de aplicativos") { compose.waitForIdle(); job.offered }
        assertEquals(Intent.ACTION_CHOOSER, next()?.action)
        assertNull(next())
        // Mandar a mais alguém não refaz o arquivo.
        tap("Enviar")
        assertEquals(job, state.of(song))
        assertEquals(Intent.ACTION_CHOOSER, next()?.action)
    }

    @Test
    fun `com o app fora da tela, a lista espera a volta`() {
        open()
        state.format = ShareFormat.MIDI
        tap("Enviar")
        val job = state.of(song)!!
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        waitFor("o arquivo") { job.phase is Phase.Ready }
        val before = job.offered
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitFor("a lista de aplicativos") { compose.waitForIdle(); job.offered }
        assertTrue(!before || next() != null)
    }

    @Test
    fun `sem a permissao, o toque explica e abre a tela do Android`() {
        open()
        tap("Alarme")
        assertNull(state.of(song))
        compose.onNodeWithText("Para trocar o toque, libere o Ressoa nos ajustes do Android.").assertIsDisplayed()
        tap("Abrir ajustes")
        val screen = assertNotNull(next())
        assertEquals(Settings.ACTION_MANAGE_WRITE_SETTINGS, screen.action)
        assertEquals("package:${context.packageName}", screen.dataString)
    }

    @Test
    fun `na volta com a permissao, o toque segue sozinho`() {
        open()
        tap("Alarme")
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        allowSettings(true)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertEquals(Goal.Ringtone(RingtoneKind.ALARM, use = true), state.of(song)?.goal)
        assertNull(state.asking)
    }

    @Test
    fun `so por na lista nao pede permissao`() {
        open()
        tap("Chamada")
        tap("Só pôr na lista")
        assertEquals(Goal.Ringtone(RingtoneKind.CALL, use = false), state.of(song)?.goal)
    }

    @Test
    fun `a linha diz o que vai diferente da original`() {
        fun line(changes: Changes) = changes.line(context.resources)
        assertNull(line(Changes()))
        assertEquals("Com 80% da velocidade e 2 semitons acima.", line(Changes(speed = 0.8, semitones = 2)))
        assertEquals("Com 1 semitom abaixo.", line(Changes(semitones = -1)))
        assertEquals("Sem baixo e bateria.", line(Changes(silent = setOf(Layer.DRUMS, Layer.BASS))))
        assertEquals("Com roupagem 8-bit e variação, sem melodia.", line(Changes(skin = Skin.CHIPTUNE, varied = true, silent = setOf(Layer.MELODY))))
    }

    @Test
    fun `o video vem em trinta segundos, e a pessoa pode pedir a musica inteira`() {
        val long = tune(40)
        state.format = ShareFormat.VIDEO
        compose.setContent { RessoaTheme { ShareSheet(state, long, onDismiss = {}, Modifier.fillMaxSize()) } }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("30 segundos").assertIsSelected()
        assertTrue(state.start(long, ShareFormat.VIDEO, Goal.Send).also { state.cancel(it) }.clip)
        tap("Inteira")
        assertFalse(state.start(long, ShareFormat.VIDEO, Goal.Send).also { state.cancel(it) }.clip)
        state.clip = true
        assertFalse(state.start(song, ShareFormat.VIDEO, Goal.Send).also { state.cancel(it) }.clip, "curta demais para escolher")
    }

    @Test
    fun `no primeiro arquivo demorado, oferece o aviso do Android uma vez so`() {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val gate = CountDownLatch(1)
        val scene = Scene(SlowCodecs(gate))
        val busy = scene.state.start(tune(3), ShareFormat.AUDIO, Goal.Send)
        compose.setContent { RessoaTheme { ShareSheet(scene.state, song, onDismiss = {}, Modifier.fillMaxSize()) } }
        scene.state.start(song, ShareFormat.AUDIO, Goal.Send)
        compose.waitForIdle()
        compose.onNodeWithText(QUESTION).assertDoesNotExist()
        scene.state.cancel(scene.state.of(song)!!)
        scene.state.start(song, ShareFormat.WAV, Goal.Send)
        compose.waitForIdle()
        compose.onNodeWithText(QUESTION).assertExists()
        tap("Avisar")
        val asked = shadowOf(compose.activity).lastRequestedPermission
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), asked.requestedPermissions.toList())
        val denied = intArrayOf(PackageManager.PERMISSION_DENIED)
        compose.runOnUiThread { compose.activity.onRequestPermissionsResult(asked.requestCode, asked.requestedPermissions, denied) }
        compose.waitForIdle()
        compose.onNodeWithText(QUESTION).assertDoesNotExist()
        assertFalse(Alerts(context).unasked, "a resposta vale para sempre")
        compose.onNodeWithContentDescription("Cancelar").assertExists()
        scene.state.cancel(busy)
        gate.countDown()
        scene.scope.cancel()
    }

    @Test
    fun `cancelar volta para a escolha`() {
        val gate = CountDownLatch(1)
        val scene = Scene(SlowCodecs(gate))
        compose.setContent { RessoaTheme { ShareSheet(scene.state, song, onDismiss = {}, Modifier.fillMaxSize()) } }
        scene.state.start(song, ShareFormat.AUDIO, Goal.Send)
        waitFor("o preparo") { compose.waitForIdle(); scene.state.of(song)?.phase == Phase.Working }
        compose.waitForIdle()
        tap("Cancelar")
        assertNull(scene.state.of(song))
        compose.onNodeWithContentDescription("Enviar").assertExists()
        gate.countDown()
        scene.scope.cancel()
    }
}
