package app.ressoa.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/**
 * Tudo o que o app guarda no celular. Crie uma vez por processo, no `Application`: o DataStore não aceita dois donos
 * do mesmo arquivo. Criar não lê o disco.
 */
class RessoaData(
    context: Context,
    scope: CoroutineScope,
    clock: () -> Long = System::currentTimeMillis,
    autosaveDelayMs: Long = 500,
) {
    private val app = context.applicationContext
    private val job = SupervisorJob(scope.coroutineContext[Job])
    private val own = CoroutineScope(scope.coroutineContext + job + Dispatchers.IO)
    private val db = Db(app)

    val songs = SongLibrary(db, own, clock, autosaveDelayMs)
    val drawings = Drawings(db, clock)
    val timbres = UserTimbres(db, clock)
    val catalog = CatalogMarks(db, clock)
    val phoneFiles = PhoneFiles(db, clock)
    val speakers = Speakers(db)
    val tape = TapeFile(app.filesDir)
    val exchange = SongExchange(db, songs, clock)
    val preferences = Preferences(
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            scope = own,
            produceFile = { app.preferencesDataStoreFile("settings") },
        ),
    )

    init {
        own.launch {
            try {
                songs.purgeExpired()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Limpeza adiada não impede o app de abrir.
                Log.w("RessoaData", "limpeza das músicas apagadas falhou", e)
            }
        }
    }

    /** Grava o que estiver pendente e solta os arquivos. Depois disso este objeto não serve mais. */
    suspend fun close() {
        songs.flush()
        job.cancelAndJoin()
        withContext(Dispatchers.IO) { db.close() }
    }
}
