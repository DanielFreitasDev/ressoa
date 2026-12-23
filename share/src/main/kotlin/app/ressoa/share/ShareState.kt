package app.ressoa.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.system.ErrnoException
import android.system.OsConstants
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
import app.ressoa.engine.SongCompiler
import app.ressoa.engine.SoundBank
import app.ressoa.playback.Changes
import app.ressoa.playback.Heard
import app.ressoa.theory.Song
import app.ressoa.visual.StageTheme
import app.ressoa.visual.StarMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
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

    /** Abrir a tela do Android que troca o papel de parede. */
    data object Wallpaper : Goal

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
class ShareJob internal constructor(
    val song: Song,
    val format: ShareFormat,
    val goal: Goal,
    /** Só no vídeo: o trecho mais conhecido, e não a música inteira. */
    val clip: Boolean,
    /** Só no retrato: areia clara na placa escura ou o contrário. */
    val theme: StageTheme?,
    internal val changes: Changes,
) {
    var phase by mutableStateOf<Phase>(Phase.Waiting)
        internal set
    var progress by mutableFloatStateOf(0f)
        internal set

    /** A lista de aplicativos já se abriu com este arquivo. Ele fica à mão para mandar a mais alguém. */
    internal var offered by mutableStateOf(false)
    internal val folder: String = UUID.randomUUID().toString()
    internal var work: Job? = null

    /** Como desfazer cada coisa já entregue ao Android, da primeira à última. */
    internal val undo = mutableListOf<() -> Unit>()

    val active: Boolean get() = phase == Phase.Waiting || phase == Phase.Working

    /** Demora tanto que a pessoa sai para fazer outra coisa. */
    internal val slow: Boolean get() = goal !is Goal.Ringtone && (format == ShareFormat.VIDEO || format == ShareFormat.WAV)

    /** O resto sai na hora. */
    internal val long: Boolean get() = goal is Goal.Ringtone || format in LONG

    /** O arquivo pronto sai da pasta do app para outro aplicativo. */
    internal val leaves: Boolean get() = goal == Goal.Send || goal == Goal.Wallpaper

    private companion object {
        val LONG = setOf(ShareFormat.AUDIO, ShareFormat.VIDEO, ShareFormat.WAV)
    }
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
    internal val alerts: Alerts = Alerts(context),
    private val clock: () -> Long = System::currentTimeMillis,
    private val free: (File) -> Long = File::getUsableSpace,
    private val away: () -> Boolean = ::outOfSight,
) {
    private val exporter = Exporter(codecs, bank, cover, ::pack)
    private val kept = Kept(context)
    private val turn = Mutex()
    private val folder = File(context.cacheDir, "share")
    private val list = mutableStateListOf<ShareJob>()
    val jobs: List<ShareJob> get() = list

    /** A música da folha aberta. Fica aqui para a folha sobreviver ao girar da tela. */
    var open by mutableStateOf<Song?>(null)
        private set

    /** O que a música da folha tem de diferente da original. */
    internal var changes by mutableStateOf(Changes())
        private set

    /** O formato escolhido por último, para a folha abrir nele. */
    var format by mutableStateOf(ShareFormat.AUDIO)

    /** O vídeo leva só o trecho mais conhecido, que é o que cabe em uma conversa. */
    var clip by mutableStateOf(true)

    /** O tema escolhido para o retrato. Nulo: o do app. */
    var portrait by mutableStateOf<StageTheme?>(null)

    private var sky by mutableStateOf<Pair<Song, StarMap>?>(null)

    /** O toque que espera a pessoa liberar a permissão do Android. */
    var asking by mutableStateOf<RingtoneKind?>(null)

    private val arrivals = mutableStateListOf<Arrival>()

    /** O arquivo aberto de fora que falta anunciar. Dois abertos juntos saem um depois do outro. */
    val arrival: Arrival? get() = arrivals.firstOrNull()

    init {
        scope.launch(Dispatchers.IO) { sweep() }
    }

    /** Abre a folha com uma música como ela se ouve. */
    fun show(heard: Heard) {
        // O toque que esperava a permissão era de outra música.
        asking = null
        changes = heard.changes
        open = heard.song
    }

    fun hide() {
        open = null
    }

    /** O arquivo de [arrival] já foi anunciado. */
    fun announced() {
        arrivals.removeFirstOrNull()
    }

    /** O céu de [song], para o retrato. Nulo enquanto [arrange] não termina. */
    internal fun starsOf(song: Song): StarMap? = sky?.takeIf { it.first === song }?.second

    /** Leva alguns milésimos, fora da tela. */
    internal suspend fun arrange(song: Song) {
        if (starsOf(song) == null) sky = song to withContext(Dispatchers.Default) { StarMap(SongCompiler.compile(song).score) }
    }

    /** O pedido mais novo desta música. */
    fun of(song: Song): ShareJob? = list.lastOrNull { it.song.id == song.id }

    fun start(song: Song, format: ShareFormat, goal: Goal): ShareJob {
        asking = null
        of(song)?.let { if (it.active) return it else drop(it) }
        val job = ShareJob(song, format, goal, clips(song, format), theme(format), if (song == open) changes else Changes())
        list += job
        job.work = scope.launch {
            try {
                turn.withLock {
                    job.phase = Phase.Working
                    job.phase = Phase.Ready(finished(job))
                }
            } catch (e: CancellationException) {
                list.remove(job)
                throw e
            } catch (e: Exception) {
                Log.w("Ressoa", "o arquivo não ficou pronto", e)
                job.phase = Phase.Failed(noRoom = e is NoRoom)
            }
            if (job.long && away()) alerts.show(job)
        }
        if (job.long) ExportService.start(context)
        return job
    }

    /** O vídeo pedido agora levaria só um trecho de [song]. */
    internal fun clips(song: Song, format: ShareFormat) = format == ShareFormat.VIDEO && clip && canClip(song)

    /** O tema do retrato pedido agora. Nulo nos outros formatos: o vídeo segue o palco. */
    internal fun theme(format: ShareFormat) = if (format == ShareFormat.PICTURE) portrait ?: look().theme else null

    /** Faz de [song] o toque do celular, com a folha aberta para mostrar o andamento. Sem a permissão do Android, a folha a pede. */
    fun ringtone(song: Song, kind: RingtoneKind) {
        show(Heard(song, Changes()))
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
        of(song)?.takeIf { !it.active }?.let(::drop)
    }

    private fun drop(job: ShareJob) {
        list.remove(job)
        alerts.clear(job)
    }

    /** Cancelar vale até o arquivo aparecer como pronto: o que já tinha sido entregue ao Android é desfeito. */
    private suspend fun finished(job: ShareJob): Uri = try {
        withContext(Dispatchers.Default) { make(job) }
    } catch (e: Exception) {
        withContext(NonCancellable + Dispatchers.IO) { job.undo.asReversed().forEach { it() } }
        throw e
    }

    private suspend fun make(job: ShareJob): Uri {
        sweep()
        // O palco pode mudar no meio do preparo: a chave e o vídeo precisam falar do mesmo desenho.
        val look = look().let { if (job.theme != null) it.copy(theme = job.theme) else it }
        val key = key(job, look)
        val old = key?.let(kept::find)
        if (old != null) return old.also { use(job, it) }
        val room = File(folder, job.folder).apply { mkdirs() }
        val running = currentCoroutineContext()
        var done = false
        try {
            val ringtone = job.goal as? Goal.Ringtone
            val file = File(room, fileName(job.song.title, if (ringtone != null) ShareFormat.WAV.extension else job.format.extension))
            val needed = job.format.size(if (job.clip) Excerpt.best(job.song).seconds(job.song) else job.song.seconds) ?: 0L
            if (ringtone == null && free(room) < needed * (if (job.goal == Goal.Keep) 2 else 1) + LITTLE_ROOM) throw NoRoom()
            val progress = { at: Float ->
                running.ensureActive()
                job.progress = at
            }
            if (ringtone != null) {
                exporter.writeRingtone(job.song, ringtone.kind, file, progress)
            } else {
                exporter.write(job.song, job.format, look, file, job.clip, progress)
            }
            running.ensureActive()
            if (job.leaves) {
                job.undo += { room.deleteRecursively() }
                return delivery.address(file).also { done = true }
            }
            val check = { running.ensureActive() }
            val stored = when (ringtone) {
                null -> delivery.keep(file, job.song, job.format, check)
                else -> delivery.ringtone(file, job.song, ringtone.kind, check)
            }
            job.undo += stored.undo
            if (key != null) kept.remember(key, stored.uri, file.length())
            use(job, stored.uri)
            return stored.uri
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Medido agora: apagado o temporário, volta a sobrar espaço, e a pessoa não saberia por que falhou.
            throw if (e.isDiskFull() || free(folder) < LITTLE_ROOM) NoRoom(e) else e
        } finally {
            // Só o que vai para outro aplicativo precisa continuar aqui.
            if (!done) room.deleteRecursively()
        }
    }

    private fun use(job: ShareJob, uri: Uri) {
        if (job.goal is Goal.Ringtone && job.goal.use) job.undo += delivery.use(uri, job.goal.kind).undo
    }

    /** O que identifica um arquivo guardado. Nula no que vai para outro aplicativo, que é sempre feito de novo. */
    private suspend fun key(job: ShareJob, look: VideoLook): String? {
        val version = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
        // O trecho escolhido depende de a música ser a do catálogo ou uma cópia dela.
        val place = FAMOUS[job.song.id].orEmpty()
        return try {
            when (job.goal) {
                Goal.Send, Goal.Wallpaper -> null
                Goal.Keep -> {
                    val drawn = when (job.format) {
                        // O roteiro dos efeitos também sai do id da música.
                        ShareFormat.VIDEO -> "$look ${job.song.id}"
                        ShareFormat.PICTURE -> "${look.theme}"
                        else -> ""
                    }
                    Kept.key(pack(job.song), version, job.format, job.clip, drawn, place)
                }
                is Goal.Ringtone -> Kept.key(pack(job.song), version, job.goal.kind, place)
            }
        } catch (_: RessoaFileException) {
            // Grande demais para um `.ressoa`: os outros formatos ainda servem, só não se reaproveitam.
            null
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

    /** Trata um arquivo aberto de fora do app, com o resultado em [arrival], ou o toque no aviso de um pedido. */
    fun receive(intent: Intent?) {
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.action == Alerts.ACTION_OPEN) {
            val job = list.find { it.folder == intent.getStringExtra(Alerts.EXTRA_JOB) } ?: return
            alerts.clear(job)
            format = job.format
            if (job.format == ShareFormat.VIDEO) clip = job.clip
            if (job.theme != null) portrait = job.theme
            return show(Heard(job.song, job.changes))
        }
        val uri = intent.data ?: return
        // Só endereço de conteúdo: um "file:" poderia apontar para dentro do próprio Ressoa.
        if (intent.action != Intent.ACTION_VIEW || uri.scheme != "content") return
        scope.launch {
            arrivals += try {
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

    private class NoRoom(cause: Throwable? = null) : IOException("sem espaço para o arquivo", cause)

    private fun Throwable.isDiskFull() = this is NoRoom ||
        generateSequence(this) { it.cause }.any { it is ErrnoException && it.errno == OsConstants.ENOSPC }

    private companion object {
        const val KEPT_MILLIS = 60 * 60 * 1000L

        /** Folga que o Android precisa para continuar funcionando. */
        const val LITTLE_ROOM = 20L * 1024 * 1024
    }
}
