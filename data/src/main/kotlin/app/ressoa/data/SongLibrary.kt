package app.ressoa.data

import android.database.SQLException
import android.util.Log
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

enum class SongOrigin { COMPOSED, RECORDED, EDITED, VARIATION, IMPORTED }

/** O que a lista mostra. A música em notas só é lida em [SongLibrary.load]. */
data class SongInfo(
    val id: String,
    val title: String,
    val origin: SongOrigin,
    val style: String?,
    val durationSeconds: Int,
    val favorite: Boolean,
    val liked: Boolean,
    val sourceId: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

class SongLibrary internal constructor(
    private val db: Db,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val autosaveDelayMs: Long,
) {
    private class Pending(val song: Song, val origin: SongOrigin?, val sourceId: String?, val recipe: Recipe?, val keep: Boolean)

    private val pending = ConcurrentHashMap<String, Pending>()
    private val writes = Mutex()
    private var scheduled = false

    fun observeSongs(): Flow<List<SongInfo>> = db.observe { songs().observe(draft = false) }

    /** O que foi autossalvo e ainda não entrou em Minhas músicas, do mais recente ao mais antigo. */
    fun observeDrafts(): Flow<List<SongInfo>> = db.observe { songs().observe(draft = true) }

    /** Nulo se a música não existe, foi apagada ou não dá mais para ler. */
    suspend fun load(id: String): Song? = change { songs().find(id)?.takeIf { it.deletedAt == null }?.let(::decode) }

    /** O pedido que gerou a música, ou nulo se ela não veio do compositor. */
    suspend fun recipe(id: String): Recipe? = change { songs().find(id)?.recipe }

    /** Guarda em Minhas músicas. Sem [origin] ou [recipe], mantém o que a música já tinha. */
    suspend fun save(song: Song, origin: SongOrigin? = null, sourceId: String? = null, recipe: Recipe? = null) {
        // Música que não dá para gravar (um número infinito, por exemplo) falha aqui, para quem pediu.
        song.encode()
        enqueue(Pending(song, origin, sourceId, recipe, keep = true))
        flush()
    }

    /**
     * Pode ser chamado a cada edição, de qualquer thread. A gravação espera um pouco para juntar a rajada, sem
     * recomeçar a espera a cada chamada, e sempre leva a última versão. Chame [flush] quando o app sair da tela.
     *
     * [mine] diz que a pessoa mexeu na música: ela entra em Minhas músicas e deixa de ser um rascunho que se descarta.
     */
    fun autosave(song: Song, origin: SongOrigin? = null, recipe: Recipe? = null, mine: Boolean = false) =
        enqueue(Pending(song, origin, sourceId = null, recipe, keep = mine))

    /** Falha se o disco não aceitar. O que não coube continua na fila. */
    suspend fun flush() {
        val problem = writes.withLock { db.io { drain() } }
        if (problem != null) throw problem
    }

    /** Uma fila só para os dois jeitos de gravar: vale a ordem das chamadas, mesmo com uma gravação em andamento. */
    private fun enqueue(next: Pending) {
        pending.merge(next.song.id, next) { old, new ->
            Pending(new.song, new.origin ?: old.origin, new.sourceId ?: old.sourceId, new.recipe ?: old.recipe, old.keep || new.keep)
        }
        synchronized(this) {
            if (scheduled) return
            scheduled = true
        }
        scope.launch {
            delay(autosaveDelayMs)
            synchronized(this@SongLibrary) { scheduled = false }
            try {
                flush()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A versão continua na fila e é tentada de novo na próxima gravação.
                Log.w(TAG, "autossalvamento falhou", e)
            }
        }
    }

    suspend fun rename(id: String, title: String) {
        val clean = title.trim().take(MAX_TITLE)
        if (clean.isEmpty()) return
        change {
            val row = songs().find(id) ?: return@change
            val song = decode(row) ?: return@change
            songs().put(row.copy(title = clean, json = song.copy(title = clean).encode(), updatedAt = clock()))
        }
    }

    /** Devolve o id da cópia, ou nulo se não houver o que copiar. O nome vem da tela, no idioma dela. */
    suspend fun duplicate(id: String, title: String): String? = change {
        val row = songs().find(id)?.takeIf { it.deletedAt == null } ?: return@change null
        val song = decode(row) ?: return@change null
        val copy = song.copy(id = UUID.randomUUID().toString(), title = title.trim().take(MAX_TITLE).ifEmpty { song.title })
        write(Pending(copy, row.origin, sourceId = id, row.recipe, keep = true))
        copy.id
    }

    /** Some da lista e pode voltar com [restore] até o [purge]. */
    suspend fun delete(id: String) = change { songs().setDeletedAt(id, clock()) }

    suspend fun restore(id: String) = change { songs().setDeletedAt(id, null) }

    /** Remove de vez uma música já apagada: é o que a tela faz quando o "desfazer" some. */
    suspend fun purge(id: String) = change { songs().purge(id) }

    /** Joga fora o que só foi autossalvo. O que está em Minhas músicas fica. */
    suspend fun discardDraft(id: String) = change { songs().discardDraft(id) }

    internal suspend fun purgeExpired() = change { songs().purgeDeletedUntil(clock() - RETENTION_MS) }

    suspend fun setFavorite(id: String, favorite: Boolean) = change { songs().setFavorite(id, favorite) }

    suspend fun setLiked(id: String, liked: Boolean) = change { songs().setLiked(id, liked) }

    /** Quantas das Minhas músicas tocam com o timbre [id]. */
    suspend fun using(id: String): Int = change { songs().countContaining("\"$id\"") }

    internal suspend fun exists(id: String): Boolean = change { songs().find(id) != null }

    /** Toda operação grava antes o que estava na fila: assim uma versão antiga nunca passa por cima de uma nova. */
    private suspend fun <T> change(block: suspend RessoaDatabase.() -> T): T = writes.withLock {
        db.io {
            // Sem espaço para gravar uma música, ainda dá para abrir as outras.
            drain()?.let { Log.w(TAG, "a fila não pôde ser gravada", it) }
            block()
        }
    }

    /** Grava o que está na fila. Devolve o que impediu, como o celular sem espaço. */
    private suspend fun RessoaDatabase.drain(): SQLException? {
        var problem: SQLException? = null
        for ((id, waiting) in pending) {
            try {
                write(waiting)
                pending.remove(id, waiting)
            } catch (e: SQLException) {
                problem = e
            } catch (e: IllegalArgumentException) {
                // Versão que não dá para codificar não pode travar as outras músicas. A próxima a substitui.
                Log.w(TAG, "música $id não pôde ser gravada", e)
            }
        }
        return problem
    }

    /** [Pending.keep] diz que a pessoa guardou a música ou mexeu nela; sem isso, gravar não tira nem põe a música na lista. */
    private suspend fun RessoaDatabase.write(next: Pending) {
        val song = next.song
        val old = songs().find(song.id)
        val now = clock()
        songs().put(
            SongRow(
                id = song.id,
                title = song.title,
                origin = next.origin ?: old?.origin ?: SongOrigin.COMPOSED,
                style = song.style,
                durationSeconds = TempoMap(song).seconds(song.lengthTicks).roundToInt(),
                favorite = old?.favorite ?: false,
                liked = old?.liked ?: false,
                sourceId = next.sourceId ?: old?.sourceId,
                createdAt = old?.createdAt ?: now,
                updatedAt = now,
                deletedAt = if (next.keep) null else old?.deletedAt,
                draft = !next.keep && (old?.draft ?: true),
                recipe = next.recipe ?: old?.recipe,
                json = song.encode(),
            ),
        )
    }

    private fun decode(row: SongRow): Song? = try {
        // Uma música sem faixa ou sem compasso derrubaria a tela que a abrisse.
        Song.decode(row.json).takeIf { it.playable() }.also { if (it == null) Log.w(TAG, "música ${row.id} sem o que tocar") }
    } catch (e: IllegalArgumentException) {
        // SerializationException é uma IllegalArgumentException.
        Log.w(TAG, "música ${row.id} ilegível", e)
        null
    }

    companion object {
        const val MAX_TITLE = 200

        /** Música apagada cujo "desfazer" não chegou a ser fechado (app encerrado) é removida depois deste prazo. */
        const val RETENTION_MS = 24 * 60 * 60 * 1000L

        private const val TAG = "SongLibrary"
    }
}
