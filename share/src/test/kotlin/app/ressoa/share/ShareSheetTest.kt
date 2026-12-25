package app.ressoa.share

import android.Manifest
import android.app.AppOpsManager
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.Lifecycle
import app.ressoa.data.RessoaData
import app.ressoa.data.RessoaFile
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import app.ressoa.playback.Changes
import app.ressoa.playback.Heard
import app.ressoa.playback.Layer
import app.ressoa.shots.Look
import app.ressoa.shots.Place
import app.ressoa.shots.Shots
import app.ressoa.shots.pass
import app.ressoa.songs.SongCatalog
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.skins.Skin
import app.ressoa.visual.StageTheme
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

    // No app, o palco e a tela seguem a mesma escolha de tema. A dos testes é clara.
    val state = ShareState(context, scope, data.exchange, synthBank(), { null }, { VideoLook(theme = StageTheme.LIGHT) }, codecs)
}

@RunWith(RobolectricTestRunner::class)
class ShareSheetShots {
    @get:Rule
    val shots = Shots(Place.WINDOW)

    private val gate = CountDownLatch(1)
    private val codecs = SlowCodecs(gate)
    private val scene = Scene(codecs)
    private val state = scene.state
    private val elise = runBlocking { SongCatalog(context.assets).load("fur-elise") }

    @After
    fun close() {
        gate.countDown()
        scene.scope.cancel()
    }

    /** As estrelas do Retrato se arrumam em outra thread: a foto espera por elas. */
    private fun shoot(name: String, looks: List<Look> = Look.main, song: Song = elise) = shots.take(
        name, looks, act = { waitFor("as estrelas") { mainClock.pass(50); state.starsOf(song) != null } },
    ) { ShareSheet(state, song, onDismiss = {}) }

    @Test
    fun `abertura`() = shoot("folha", Look.all)

    /** Sem melodia, os desenhos da folha saem da batida. */
    @Test
    fun `so a bateria gravada`() {
        val pieces = listOf(Drum.KICK, Drum.HAT_CLOSED, Drum.SNARE, Drum.HAT_CLOSED)
        val tape = Track(Role.DRUMS, Kit.TR808.id, List(32) { Note(it * Song.PPQ / 2, 60, pieces[it % 4].midi, 100) })
        shoot("folha-bateria", listOf(Look.DARK, Look.LIGHT), Song("batuque", "Batuque da noite", listOf(tape), Song.PPQ * 16))
    }

    @Test
    fun `video escolhido`() {
        state.format = ShareFormat.VIDEO
        shoot("folha-video")
    }

    @Test
    fun `retrato escolhido`() {
        state.format = ShareFormat.PICTURE
        shoot("folha-retrato", Look.main + Look.ENGLISH)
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
        waitFor("o codificador") { codecs.reached.count == 0L }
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

    /** Está na tela, inteira, sem ninguém rolar a gaveta. */
    private fun assertWhole(description: String) {
        val node = compose.onNodeWithContentDescription(description)
        node.assertIsDisplayed()
        val shown = node.fetchSemanticsNode()
        assertEquals(shown.size.height.toFloat(), shown.boundsInRoot.height, 1f, "$description aparece cortada")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w832dp-h384dp-land")
    fun `deitado, tudo o que se faz com a musica cabe sem rolar`() {
        allowSettings(false)
        val long = tune(40)
        val changes = Changes(speed = 0.8, semitones = 2, skin = Skin.CHIPTUNE, varied = true, silent = setOf(Layer.BASS))
        compose.setContent { RessoaTheme { ShareSheet(state, long, onDismiss = {}, Modifier.fillMaxSize()) } }
        for (said in listOf(Changes(), changes)) {
            state.show(Heard(long, said))
            state.format = ShareFormat.PICTURE
            compose.waitForIdle()
            listOf("Enviar", "Salvar", "Usar como papel de parede").forEach(::assertWhole)
            state.format = ShareFormat.VIDEO
            compose.waitForIdle()
            listOf("30 segundos", "Inteira", "Enviar", "Salvar", "Chamada", "Notificação", "Alarme").forEach(::assertWhole)
        }
    }

    @Test
    fun `depois de salvar, a tecla diz que ja foi`() {
        open()
        state.format = ShareFormat.MIDI
        tap("Salvar")
        waitFor("salvar") { compose.waitForIdle(); state.of(song)?.phase is Phase.Ready }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Salvo").assertExists()
        // Outro formato ainda não foi salvo.
        state.format = ShareFormat.RESSOA
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Salvar").assertExists()
    }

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
    fun `o retrato no tema escolhido abre a tela do papel de parede`() {
        val home = IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME); addCategory(Intent.CATEGORY_DEFAULT) }
        // As telas de verdade pedem também o tipo "image/*", que o Robolectric não descobre pelo endereço do arquivo.
        val crop = IntentFilter(WallpaperManager.ACTION_CROP_AND_SET_WALLPAPER).apply { addDataScheme("content") }
        val packages = shadowOf(context.packageManager)
        for ((name, filter) in listOf("Inicio" to home, "Corte" to crop)) {
            val screen = ComponentName("android.inicio", name)
            packages.addActivityIfNotPresent(screen)
            packages.addIntentFilterForActivity(screen, filter)
        }
        open()
        compose.onNodeWithText("Retrato").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Claro").assertIsSelected()
        compose.onNodeWithText("Escuro").performClick()
        tap("Usar como papel de parede")
        val job = state.of(song)!!
        assertEquals(StageTheme.DARK, job.theme)
        waitFor("a tela do papel de parede") { compose.waitForIdle(); job.offered }
        val screen = assertNotNull(next())
        assertEquals(WallpaperManager.ACTION_CROP_AND_SET_WALLPAPER, screen.action)
        assertEquals("image/png", context.contentResolver.getType(screen.data!!))
        assertTrue(screen.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun `sem escolha da pessoa, a marca do retrato segue o tema da tela`() {
        allowSettings(false)
        var choice by mutableStateOf(ThemeChoice.LIGHT)
        compose.setContent { RessoaTheme(choice) { ShareSheet(state, song, onDismiss = {}, Modifier.fillMaxSize()) } }
        compose.onNodeWithText("Retrato").performClick()
        compose.onNodeWithText("Claro").assertIsSelected()
        choice = ThemeChoice.DARK
        compose.onNodeWithText("Escuro").assertIsSelected()
    }

    @Test
    fun `sem a tela do papel de parede, a imagem vai para a lista de usos`() {
        open()
        state.format = ShareFormat.PICTURE
        tap("Usar como papel de parede")
        val job = state.of(song)!!
        waitFor("a lista de usos") { compose.waitForIdle(); job.offered }
        val list = assertNotNull(next())
        assertEquals(Intent.ACTION_CHOOSER, list.action)
        val use = list.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals(Intent.ACTION_ATTACH_DATA, use.action)
        assertEquals("image/png", use.type)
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
    fun `compartilhar outra musica larga o toque que esperava a permissao`() {
        open()
        tap("Alarme")
        assertEquals(RingtoneKind.ALARM, state.asking)
        state.show(Heard(tune(4), Changes()))
        assertNull(state.asking)
    }

    /** Aqui a folha não fecha quando pedem, como faz a de recusa com outro aviso à espera. */
    @Test
    fun `a gaveta puxada que nao fecha volta ao lugar`() {
        open()
        val sheet = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))
        val place = sheet.fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText(song.title).performTouchInput { swipe(center, center + Offset(0f, 600f), 120) }
        compose.waitForIdle()
        assertEquals(place, sheet.fetchSemanticsNode().boundsInRoot)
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
        assertEquals(
            "Com roupagem 8-bit e variação, sem melodia.",
            line(Changes(skin = Skin.CHIPTUNE, varied = true, silent = setOf(Layer.MELODY))),
        )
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

    /** Ela encolhia, e o alto das letras do título que está atrás aparecia por cima da borda. */
    @Test
    fun `a gaveta nao muda de tamanho enquanto o arquivo e feito`() {
        val gate = CountDownLatch(1)
        val scene = Scene(SlowCodecs(gate))
        val long = tune(40)
        compose.setContent { RessoaTheme { ShareSheet(scene.state, long, onDismiss = {}, Modifier.fillMaxSize()) } }
        val sheet = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))
        for (format in listOf(ShareFormat.AUDIO, ShareFormat.VIDEO, ShareFormat.PICTURE)) {
            scene.state.format = format
            compose.waitForIdle()
            val place = sheet.fetchSemanticsNode().boundsInRoot
            val job = scene.state.start(long, format, Goal.Keep)
            job.phase = Phase.Working
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Cancelar").assertIsDisplayed()
            assertEquals(place, sheet.fetchSemanticsNode().boundsInRoot, "$format, no preparo")
            tap("Cancelar")
            assertEquals(place, sheet.fetchSemanticsNode().boundsInRoot, "$format, depois")
        }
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
