package app.ressoa.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ressoa.data.RessoaFile
import app.ressoa.data.RessoaFileError
import app.ressoa.data.RessoaFileException
import app.ressoa.data.SongExchange
import app.ressoa.engine.SoundBank
import app.ressoa.theory.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID

/** O que fazer com o arquivo quando ele ficar pronto. */
sealed interface Goal {
    /** Abrir a lista de aplicativos. */
    data object Send : Goal

    /** Copiar para a pasta da pessoa. */
    data object Keep : Goal

    /** Virar toque; com [use], o Android já passa a usar. */
    data class Ringtone(val kind: RingtoneKind, val use: Boolean) : Goal
}

sealed interface Phase {
    /** Outro arquivo está na frente. */
    data object Waiting : Phase
    data object Working : Phase

    /** No envio, [uri] é o arquivo temporário; nos outros, o que ficou guardado. */
    data class Ready(val uri: Uri) : Phase
    data class Failed(val noRoom: Boolean) : Phase
}

/** Um arquivo pedido, do toque no botão até a entrega. */
@Stable
class ShareJob internal constructor(val song: Song, val format: ShareFormat, val goal: Goal) {
    var phase by mutableStateOf<Phase>(Phase.Waiting)
        internal set
    var progress by mutableFloatStateOf(0f)
        internal set

    /** A lista de aplicativos já se abriu com este arquivo. Ele fica à mão para mandar a mais alguém. */
    internal var offered by mutableStateOf(false)
    internal val folder: String = UUID.randomUUID().toString()
    internal var work: Job? = null

    val active: Boolean get() = phase == Phase.Waiting || phase == Phase.Working

    /** MIDI e `.ressoa` saem na hora; o resto pode levar minutos. */
    internal val long: Boolean get() = goal is Goal.Ringtone || format != ShareFormat.MIDI && format != ShareFormat.RESSOA
}

/** O que aconteceu com um arquivo `.ressoa` aberto de fora do app. */
sealed interface Arrival {
    data class Opened(val songId: String) : Arrival

    /** [error] nulo: o arquivo nem chegou a ser lido. */
    data class Refused(val error: RessoaFileError?) : Arrival
}

/** Para o serviço achar o estado: quem implementa é o `Application`. */
interface ShareOwner {
    val share: ShareState
}

/**
 * Os arquivos em preparo e os prontos. Vive enquanto o app vive, então girar a tela ou fechar a folha não perde nada. Um arquivo de
 * cada vez: dois codificadores disputando o processador terminariam os dois mais tarde.
 */
@Stable
class ShareState(
    private val context: Context,
    private val scope: CoroutineScope,
    private val exchange: SongExchange,
    bank: SoundBank,
    cover: (Song) -> ByteArray?,
    private val look: () -> VideoLook,
    codecs: Codecs = AndroidCodecs(context),
    internal val delivery: Delivery = Delivery(context),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val exporter = Exporter(codecs, bank, cover, ::pack)
    private val turn = Mutex()
    private val folder = File(context.cacheDir, "share")
    private val list = mutableStateListOf<ShareJob>()
    val jobs: List<ShareJob> get() = list

    /** A música da folha aberta. Fica aqui para a folha sobreviver ao girar da tela. */
    var open by mutableStateOf<Song?>(null)

    /** O formato escolhido por último, para a folha abrir nele. */
    var format by mutableStateOf(ShareFormat.AUDIO)

    /** O toque que espera a pessoa liberar a permissão do Android. */
    var asking by mutableStateOf<RingtoneKind?>(null)

    var arrival by mutableStateOf<Arrival?>(null)

    init {
        scope.launch(Dispatchers.IO) { sweep() }
    }

    /** O pedido mais novo desta música. */
    fun of(song: Song): ShareJob? = list.lastOrNull { it.song.id == song.id }

    fun start(song: Song, format: ShareFormat, goal: Goal): ShareJob {
        asking = null
        of(song)?.let { if (it.active) return it else list.remove(it) }
        val job = ShareJob(song, format, goal)
        list += job
        job.work = scope.launch {
            try {
                turn.withLock {
                    job.phase = Phase.Working
                    job.phase = Phase.Ready(withContext(Dispatchers.Default) { make(job) })
                }
            } catch (e: CancellationException) {
                list.remove(job)
                throw e
            } catch (e: Exception) {
                Log.w("Ressoa", "o arquivo não ficou pronto", e)
                job.phase = Phase.Failed(noRoom = folder.usableSpace < LITTLE_ROOM || e is NoRoom)
            }
        }
        if (job.long) ExportService.start(context)
        return job
    }

    /** Faz de [song] o toque do celular, com a folha aberta para mostrar o andamento. Sem a permissão do Android, a folha a pede. */
    fun ringtone(song: Song, kind: RingtoneKind) {
        open = song
        if (delivery.canSetRingtone) start(song, ShareFormat.WAV, Goal.Ringtone(kind, use = true)) else asking = kind
    }

    fun cancel(job: ShareJob) {
        job.work?.cancel()
        // Quem ainda nem começou não tem quem o tire da lista.
        list.remove(job)
    }

    /** A folha de [song] se fechou: o aviso já foi lido. O que ainda está em preparo continua, e a folha o encontra ao abrir de novo. */
    fun close(song: Song) {
        asking = null
        of(song)?.takeIf { !it.active }?.let(list::remove)
    }

    private suspend fun make(job: ShareJob): Uri {
        sweep()
        val room = File(folder, job.folder).apply { mkdirs() }
        var done = false
        try {
            val ringtone = job.goal as? Goal.Ringtone
            val file = File(room, fileName(job.song.title, if (ringtone != null) ShareFormat.WAV.extension else job.format.extension))
            val needed = job.format.size(job.song.seconds) ?: 0L
            if (ringtone == null && room.usableSpace < needed * (if (job.goal == Goal.Keep) 2 else 1) + LITTLE_ROOM) throw NoRoom()
            val running = currentCoroutineContext()
            val progress = { at: Float ->
                running.ensureActive()
                job.progress = at
            }
            if (ringtone != null) {
                exporter.writeRingtone(job.song, ringtone.kind, file, progress)
            } else {
                exporter.write(job.song, job.format, look(), file, progress)
            }
            running.ensureActive()
            return when (job.goal) {
                Goal.Send -> delivery.address(file).also { done = true }
                Goal.Keep -> delivery.keep(file, job.song, job.format)
                is Goal.Ringtone -> delivery.ringtone(file, job.song, job.goal.kind, job.goal.use)
            }
        } finally {
            // Só o que vai para outro aplicativo precisa continuar aqui.
            if (!done) room.deleteRecursively()
        }
    }

    /** O aplicativo que recebeu pode demorar a ler, e não avisa quando termina: uma hora sobra. */
    private fun sweep() {
        val busy = list.mapTo(HashSet()) { it.folder }
        val old = folder.listFiles().orEmpty().filter { it.name !in busy && clock() - it.lastModified() > KEPT_MILLIS }
        old.forEach { it.deleteRecursively() }
    }

    /** Uma música do catálogo não está na biblioteca, e só usa sons que todo Ressoa tem. */
    private suspend fun pack(song: Song): RessoaFile =
        exchange.export(song.id)?.copy(song = song) ?: RessoaFile(song.copy(id = UUID.randomUUID().toString()))

    /** Trata um arquivo aberto de fora do app. O resultado sai em [arrival]. */
    fun receive(intent: Intent?) {
        val uri = intent?.data ?: return
        val old = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        // Só endereço de conteúdo: um "file:" poderia apontar para dentro do próprio Ressoa.
        if (intent.action != Intent.ACTION_VIEW || uri.scheme != "content" || old) return
        scope.launch {
            arrival = try {
                Arrival.Opened(import(uri))
            } catch (e: CancellationException) {
                throw e
            } catch (e: RessoaFileException) {
                Arrival.Refused(e.error)
            } catch (_: Exception) {
                // O outro aplicativo pode falhar de qualquer jeito, e isso não é motivo para o Ressoa fechar.
                Arrival.Refused(null)
            }
        }
    }

    /** Guarda em Minhas músicas o arquivo `.ressoa` de [uri] e devolve o id da música. */
    suspend fun import(uri: Uri): String {
        val file = withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException(uri.toString())
            input.use(RessoaFile::read)
        }
        return exchange.import(file)
    }

    private class NoRoom : IOException("sem espaço para o arquivo")

    private companion object {
        const val KEPT_MILLIS = 60 * 60 * 1000L

        /** Folga que o Android precisa para continuar funcionando. */
        const val LITTLE_ROOM = 20L * 1024 * 1024
    }
}
