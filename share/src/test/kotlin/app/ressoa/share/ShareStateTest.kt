package app.ressoa.share

import android.app.NotificationManager
import android.content.ComponentName
import android.content.ContentUris
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.system.ErrnoException
import android.system.OsConstants
import app.ressoa.data.RessoaData
import app.ressoa.data.RessoaFile
import app.ressoa.data.RessoaFileError
import app.ressoa.engine.AudioEngine
import app.ressoa.playback.Changes
import app.ressoa.playback.Heard
import app.ressoa.theory.Song
import app.ressoa.visual.StageTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Codificador que só entrega bytes e espera [gate] antes do primeiro: dá para olhar a fila com um arquivo no meio. O limite da espera é
 * longo porque, com o computador ocupado, as fotos de um teste passam de 20 segundos.
 */
internal class SlowCodecs(private val gate: CountDownLatch = CountDownLatch(0), private val error: Exception? = null) : Codecs {
    /** Zera quando o trabalho para na porta: daí em diante, ele não mexe mais no andamento. */
    val reached = CountDownLatch(1)

    override fun audio() = object : AudioCodec {
        override val priming = 0
        override val config = byteArrayOf(0x11, 0x90.toByte())
        override fun encode(sound: FloatArray, offset: Int, frames: Int, out: (ByteArray) -> Unit) {
            reached.countDown()
            gate.await(5, TimeUnit.MINUTES)
            error?.let { throw it }
            out(ByteArray(8))
        }

        override fun finish(out: (ByteArray) -> Unit) = Unit
        override fun close() = Unit
    }

    override fun video(engine: AudioEngine, song: Song, look: VideoLook) = object : VideoCodec {
        override val config = ByteArray(0)
        override fun draw(index: Int, heard: Long, out: (ByteArray, Boolean) -> Unit) = Unit
        override fun finish(out: (ByteArray, Boolean) -> Unit) = Unit
        override fun close() = Unit
    }

    override fun picture(song: Song, theme: StageTheme, file: File) {
        gate.await(5, TimeUnit.MINUTES)
        error?.let { throw it }
        file.writeText("${song.title} em $theme")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR")
class ShareStateTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val data = RessoaData(context, scope)
    private val temporary = File(context.cacheDir, "share")

    private fun state(
        codecs: Codecs = SlowCodecs(), clock: () -> Long = System::currentTimeMillis, free: (File) -> Long = File::getUsableSpace,
        away: () -> Boolean = { false },
    ) = ShareState(context, scope, data.exchange, synthBank(), { null }, { VideoLook() }, codecs, clock = clock, free = free, away = away)

    private fun ShareState.finish(job: ShareJob): Phase {
        waitFor("o arquivo ${job.format}") { !job.active }
        return job.phase
    }

    private fun files() = temporary.walkTopDown().filter { it.isFile }.map { it.name }.toList()

    @After
    fun close() = scope.cancel()

    @Before
    fun open() = forgetFolders()

    @Test
    fun `um arquivo de cada vez, na ordem dos pedidos`() {
        val gate = CountDownLatch(1)
        val state = state(SlowCodecs(gate))
        val first = state.start(tune(2), ShareFormat.AUDIO, Goal.Send)
        val second = state.start(tune(3), ShareFormat.WAV, Goal.Send)
        waitFor("o primeiro começar") { first.phase == Phase.Working }
        assertEquals(Phase.Waiting, second.phase)
        gate.countDown()
        assertIs<Phase.Ready>(state.finish(first))
        assertIs<Phase.Ready>(state.finish(second))
        assertTrue(first.progress > 0.5f)
        assertEquals(setOf("Baião da caixinha.m4a", "Baião da caixinha.wav"), files().toSet())
    }

    /** Pela extensão, o Android diz que um M4A é MP3, e há aplicativo que confia nisso. */
    @Test
    fun `cada arquivo chega ao outro aplicativo com o tipo dele`() {
        temporary.mkdirs()
        val told = ShareFormat.entries.associateWith { format ->
            val file = File(temporary, "Baião da caixinha.${format.extension}").apply { writeText("") }
            context.contentResolver.getType(Delivery(context).address(file))
        }
        assertEquals(ShareFormat.entries.associateWith { it.mime }, told)
    }

    @Test
    fun `o retrato vai para as imagens no tema escolhido, e o mesmo pedido nao faz copia`() {
        val media = FakeMedia.install()
        val state = state()
        fun keep(): Uri = assertIs<Phase.Ready>(state.finish(state.start(tune(2), ShareFormat.PICTURE, Goal.Keep))).uri
        val dark = keep()
        val stored = media.rows.values.single()
        assertEquals("Pictures/Ressoa", stored.getAsString(MediaStore.MediaColumns.RELATIVE_PATH))
        assertEquals("image/png", stored.getAsString(MediaStore.MediaColumns.MIME_TYPE))
        assertEquals("Baião da caixinha em DARK", media.file(ContentUris.parseId(dark)).readText(), "sem escolha, vale o tema do app")
        state.portrait = StageTheme.LIGHT
        assertEquals("Baião da caixinha em LIGHT", media.file(ContentUris.parseId(keep())).readText())
        state.portrait = StageTheme.DARK
        assertEquals(dark, keep())
        assertEquals(2, media.rows.size)
    }

    @Test
    fun `pedir de novo o que ja esta em preparo nao faz dois`() {
        val gate = CountDownLatch(1)
        val state = state(SlowCodecs(gate))
        val job = state.start(tune(2), ShareFormat.AUDIO, Goal.Send)
        assertEquals(job, state.start(tune(2), ShareFormat.AUDIO, Goal.Keep))
        assertEquals(1, state.jobs.size)
        gate.countDown()
        state.finish(job)
    }

    @Test
    fun `cancelar para no meio, apaga o temporario e deixa a fila andar`() {
        val gate = CountDownLatch(1)
        val state = state(SlowCodecs(gate))
        val running = state.start(tune(30), ShareFormat.AUDIO, Goal.Send)
        val dropped = state.start(tune(3), ShareFormat.AUDIO, Goal.Send)
        val next = state.start(tune(2), ShareFormat.MIDI, Goal.Send)
        waitFor("o primeiro começar") { running.phase == Phase.Working }
        state.cancel(dropped)
        state.cancel(running)
        gate.countDown()
        assertIs<Phase.Ready>(state.finish(next))
        assertEquals(listOf(next), state.jobs)
        assertEquals(listOf("Baião da caixinha.mid"), files())
    }

    @Test
    fun `falha vira aviso e nao deixa resto`() {
        val state = state(SlowCodecs(error = IOException("quebrou")))
        assertEquals(Phase.Failed(noRoom = false), state.finish(state.start(tune(2), ShareFormat.AUDIO, Goal.Keep)))
        assertEquals(emptyList(), files())
    }

    @Test
    fun `disco cheio no meio diz que falta espaco, mesmo que apagar o temporario o devolva`() {
        // Só há pouco espaço enquanto o arquivo pela metade está lá.
        val crowded = state(SlowCodecs(error = IOException("quebrou")), free = { if (files().isEmpty()) 1L shl 40 else 1_000 })
        assertEquals(Phase.Failed(noRoom = true), crowded.finish(crowded.start(tune(2), ShareFormat.AUDIO, Goal.Send)))
        assertEquals(emptyList(), files())
        val full = IllegalStateException(IOException(ErrnoException("write", OsConstants.ENOSPC)))
        val told = state(SlowCodecs(error = full))
        assertEquals(Phase.Failed(noRoom = true), told.finish(told.start(tune(2), ShareFormat.AUDIO, Goal.Send)))
    }

    /** Cancela com a cópia no meio e, depois, com ela já publicada. */
    @Test
    fun `cancelar durante a copia final nao deixa arquivo nem troca o toque`() {
        val media = FakeMedia.install()
        Settings.System.putString(context.contentResolver, Settings.System.RINGTONE, "content://settings/antigo")
        val goals = listOf(ShareFormat.MIDI to Goal.Keep, ShareFormat.WAV to Goal.Ringtone(RingtoneKind.CALL, use = true))
        for ((format, goal) in goals) for (published in listOf(false, true)) {
            val reached = CountDownLatch(1)
            val gate = CountDownLatch(1)
            val wait = {
                reached.countDown()
                assertTrue(gate.await(20, TimeUnit.SECONDS))
            }
            media.onOpen = if (published) ({}) else wait
            media.onPublish = if (published) wait else ({})
            val state = state()
            val job = state.start(tune(2), format, goal)
            waitFor("a cópia") { reached.count == 0L }
            state.cancel(job)
            gate.countDown()
            waitFor("o fim de $goal") { job.work!!.isCompleted }
            assertEquals(emptyMap(), media.rows, "$goal, publicado: $published")
            assertEquals(emptyList(), state.jobs)
            assertEquals("content://settings/antigo", Settings.System.getString(context.contentResolver, Settings.System.RINGTONE))
        }
        assertEquals(emptyList(), files())
    }

    @Test
    fun `usar ou guardar de novo o mesmo reaproveita o arquivo que ja esta la`() {
        val media = FakeMedia.install()
        val state = state()
        fun run(song: Song, format: ShareFormat, goal: Goal): Uri {
            val phase = state.finish(state.start(song, format, goal))
            return assertIs<Phase.Ready>(phase).uri
        }
        val call = Goal.Ringtone(RingtoneKind.CALL, use = true)
        val first = run(tune(2), ShareFormat.WAV, call)
        run(tune(2), ShareFormat.WAV, Goal.Ringtone(RingtoneKind.ALARM, use = true))
        assertEquals(2, media.rows.size, "cada uso tem a sua pasta")
        assertEquals(first, run(tune(2).copy(id = "outra-copia"), ShareFormat.WAV, call))
        assertEquals(2, media.rows.size)
        assertEquals(first.toString(), Settings.System.getString(context.contentResolver, Settings.System.RINGTONE))

        val kept = run(tune(2), ShareFormat.MIDI, Goal.Keep)
        assertEquals(kept, run(tune(2), ShareFormat.MIDI, Goal.Keep))
        assertNotEquals(kept, run(tune(2, title = "Outro nome"), ShareFormat.MIDI, Goal.Keep))
        assertNotEquals(kept, run(tune(3), ShareFormat.MIDI, Goal.Keep))
        assertEquals(5, media.rows.size)

        // Quem apagou o arquivo pelo gerenciador e pede de novo recebe outro.
        media.delete(kept)
        assertNotEquals(kept, run(tune(2), ShareFormat.MIDI, Goal.Keep))
        assertEquals(5, media.rows.size)
    }

    @Test
    fun `terminado com o app fora da tela, um aviso abre a folha daquela musica`() {
        shadowOf(context.packageManager).run {
            val screen = ComponentName(context, "app.ressoa.Tela")
            addActivityIfNotPresent(screen)
            addIntentFilterForActivity(screen, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        var away = false
        val state = state(away = { away })
        state.show(Heard(tune(2), Changes(speed = 0.8)))
        state.finish(state.start(tune(2), ShareFormat.AUDIO, Goal.Send))
        assertEquals(0, manager.activeNotifications.size, "com o app aberto, a folha já mostra")
        away = true
        val job = state.start(tune(2), ShareFormat.AUDIO, Goal.Send)
        state.finish(job)
        waitFor("o aviso") { manager.activeNotifications.isNotEmpty() }
        val shown = manager.activeNotifications.single().notification
        assertEquals("Pronto: Baião da caixinha", shown.extras.getString("android.title"))
        assertEquals("Toque aqui para enviar.", shown.extras.getString("android.text"))

        state.show(Heard(tune(3), Changes()))
        state.hide()
        state.receive(shadowOf(shown.contentIntent).savedIntent)
        assertEquals(tune(2), state.open)
        assertEquals(Changes(speed = 0.8), state.changes)
        assertEquals(job, state.of(tune(2)))
        assertEquals(0, manager.activeNotifications.size)
    }

    @Test
    fun `o que foi enviado e apagado depois de uma hora`() {
        var now = System.currentTimeMillis()
        val state = state(clock = { now })
        val job = state.start(tune(2), ShareFormat.MIDI, Goal.Send)
        state.finish(job)
        now += 2 * 60 * 60 * 1000
        state.finish(state.start(tune(3), ShareFormat.RESSOA, Goal.Send))
        assertEquals(2, files().size, "ainda à mão na folha: não pode sumir")
        state.close(tune(2))
        state.finish(state.start(tune(4), ShareFormat.MIDI, Goal.Keep))
        assertEquals(listOf("Baião da caixinha.ressoa"), files())
    }

    @Test
    fun `quem recebe le so o arquivo mandado, com tipo e nome certos`() {
        val state = state()
        val ready = assertIs<Phase.Ready>(state.finish(state.start(tune(2), ShareFormat.MIDI, Goal.Send)))
        val chooser = state.delivery.sendIntent(ready.uri, ShareFormat.MIDI, "Baião da caixinha")
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("audio/midi", send.type)
        assertEquals(ready.uri, send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(ready.uri, send.clipData!!.getItemAt(0).uri)
        assertNotEquals(0, send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertEquals("content", ready.uri.scheme)
        assertEquals("Baião da caixinha.mid", ready.uri.lastPathSegment)
        assertTrue(context.contentResolver.openInputStream(ready.uri)!!.use { it.readBytes() }.decodeToString(0, 4) == "MThd")
    }

    /** O Robolectric não tem a biblioteca de mídia: guarda o que foi pedido a ela e para onde os bytes iriam. */
    private fun stored(action: () -> Unit): Pair<android.content.ContentValues, ByteArray> {
        val resolver = shadowOf(context.contentResolver)
        val bytes = ByteArrayOutputStream()
        for (collection in listOf("audio/media", "video/media", "downloads")) for (id in 1..3) {
            resolver.registerOutputStream(Uri.parse("content://media/external_primary/$collection/$id"), bytes)
        }
        action()
        return resolver.insertStatements.last().contentValues to bytes.toByteArray()
    }

    @Test
    fun `guardar poe cada tipo na pasta certa e apaga o temporario`() {
        val state = state()
        val (sound, bytes) = stored { assertIs<Phase.Ready>(state.finish(state.start(tune(2), ShareFormat.WAV, Goal.Keep))) }
        assertEquals("Music/Ressoa", sound.getAsString(MediaStore.MediaColumns.RELATIVE_PATH))
        assertEquals("Baião da caixinha.wav", sound.getAsString(MediaStore.MediaColumns.DISPLAY_NAME))
        assertEquals("Baião da caixinha", sound.getAsString(MediaStore.Audio.Media.TITLE))
        assertEquals("RIFF", bytes.decodeToString(0, 4))
        val last = shadowOf(context.contentResolver).updateStatements.last().contentValues
        assertEquals(0, last.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
        val (file, _) = stored { state.finish(state.start(tune(2), ShareFormat.RESSOA, Goal.Keep)) }
        assertEquals("Download/Ressoa", file.getAsString(MediaStore.MediaColumns.RELATIVE_PATH))
        assertEquals(emptyList(), files())
    }

    @Test
    fun `toque com permissao vai para a pasta do alarme e passa a valer`() {
        val state = state()
        val (values, bytes) = stored {
            assertIs<Phase.Ready>(state.finish(state.start(tune(2), ShareFormat.WAV, Goal.Ringtone(RingtoneKind.ALARM, use = true))))
        }
        assertEquals("Alarms/Ressoa", values.getAsString(MediaStore.MediaColumns.RELATIVE_PATH))
        assertEquals(true, values.getAsBoolean(MediaStore.Audio.Media.IS_ALARM))
        assertEquals(false, values.getAsBoolean(MediaStore.Audio.Media.IS_RINGTONE))
        assertEquals(4 * 48_000 * 4 + 44, bytes.size)
        assertTrue(Settings.System.getString(context.contentResolver, Settings.System.ALARM_ALERT).startsWith("content://media/"))
    }

    @Test
    fun `o servico segura o app enquanto ha arquivo longo e sai no fim`() {
        val gate = CountDownLatch(1)
        val state = state(SlowCodecs(gate))
        state.finish(state.start(tune(1), ShareFormat.MIDI, Goal.Send))
        assertNull(shadowOf(context).nextStartedService, "arquivo instantâneo não precisa de serviço")
        val job = state.start(tune(2), ShareFormat.AUDIO, Goal.Send)
        assertEquals(ExportService::class.java.name, shadowOf(context).nextStartedService.component!!.className)
        gate.countDown()
        state.finish(job)
    }

    // Abrir arquivo de fora.

    private var addresses = 0

    private fun arrive(state: ShareState, input: () -> InputStream): Arrival {
        val uri = Uri.parse("content://conversas/${addresses++}")
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri, input)
        state.receive(Intent(Intent.ACTION_VIEW, uri))
        waitFor("a resposta do arquivo") { state.arrival != null }
        return state.arrival!!.also { state.announced() }
    }

    @Test
    fun `arquivo de fora vira musica guardada`() {
        val state = state()
        val song = tune(4)
        val opened = assertIs<Arrival.Opened>(arrive(state) { ByteArrayInputStream(RessoaFile(song).toBytes()) })
        assertEquals(song, runBlocking { data.songs.load(opened.songId) })
        val again = assertIs<Arrival.Opened>(arrive(state) { ByteArrayInputStream(RessoaFile(song).toBytes()) })
        assertNotEquals(opened.songId, again.songId, "a que a pessoa já tinha não pode ser trocada")
    }

    @Test
    fun `dois arquivos abertos juntos sao anunciados os dois`() {
        val state = state()
        for ((name, bytes) in listOf("um" to RessoaFile(tune(4)).toBytes(), "dois" to "oi".toByteArray())) {
            val uri = Uri.parse("content://conversas/$name")
            shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { ByteArrayInputStream(bytes) }
            state.receive(Intent(Intent.ACTION_VIEW, uri))
        }
        val seen = List(2) {
            waitFor("a resposta ${it + 1}") { state.arrival != null }
            state.arrival!!.also { state.announced() }
        }
        assertEquals(1, seen.count { it is Arrival.Opened })
        assertEquals(1, seen.count { it is Arrival.Refused })
        assertNull(state.arrival)
    }

    @Test
    fun `ida e volta pela folha`() {
        val state = state()
        val ready = assertIs<Phase.Ready>(state.finish(state.start(tune(4), ShareFormat.RESSOA, Goal.Send)))
        val bytes = context.contentResolver.openInputStream(ready.uri)!!.use { it.readBytes() }
        val opened = assertIs<Arrival.Opened>(arrive(state) { ByteArrayInputStream(bytes) })
        assertEquals(tune(4), runBlocking { data.songs.load(opened.songId) }!!.copy(id = tune(4).id))
    }

    @Test
    fun `arquivo hostil e recusado sem derrubar nem encher o disco`() {
        val state = state()
        fun refused(input: () -> InputStream) = assertIs<Arrival.Refused>(arrive(state, input)).error
        assertEquals(RessoaFileError.NOT_RESSOA, refused { ByteArrayInputStream("oi".toByteArray()) })
        assertEquals(RessoaFileError.NOT_RESSOA, refused { ByteArrayInputStream(ByteArray(0)) })
        assertEquals(RessoaFileError.DAMAGED, refused { ByteArrayInputStream(RessoaFile(tune(4)).toBytes().copyOf(900)) })
        assertEquals(RessoaFileError.OUT_OF_LIMITS, refused { ByteArrayInputStream(("[".repeat(100_000)).toByteArray()) })
        var given = 0L
        val endless = object : InputStream() {
            override fun read(): Int = '7'.code.also { given++ }
            override fun read(b: ByteArray, off: Int, len: Int): Int = len.also { b.fill('7'.code.toByte(), off, off + len); given += len }
        }
        assertEquals(RessoaFileError.TOO_LARGE, refused { endless })
        assertTrue(given < 6 * 1024 * 1024, "leu $given bytes de um arquivo sem fim")
        assertNull(refused { throw SecurityException("sem permissão") })
        assertNull(refused { object : InputStream() { override fun read(): Int = throw IOException("caiu") } })
        assertEquals(emptyList(), files())
        assertEquals(0, runBlocking { data.songs.run { listOf(tune(4).id).count { load(it) != null } } })
    }

    @Test
    fun `so entra endereco de conteudo, e uma vez`() {
        val state = state()
        val inside = File(context.filesDir, "segredo").apply { writeText("x") }
        state.receive(Intent(Intent.ACTION_VIEW, Uri.fromFile(inside)))
        state.receive(Intent(Intent.ACTION_MAIN))
        state.receive(null)
        val old = Intent(Intent.ACTION_VIEW, Uri.parse("content://conversas/velho"))
        state.receive(old.addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(state.arrival)
    }
}
