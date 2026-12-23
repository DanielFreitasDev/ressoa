package app.ressoa.data

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlinx.coroutines.flow.Flow

/** Arquivo de áudio do celular que a pessoa escolheu. A permissão de leitura do [uri] é guardada por quem abre o seletor. */
@Entity(tableName = "phone_files")
data class PhoneFile(
    @PrimaryKey val uri: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val addedAt: Long,
)

class PhoneFiles internal constructor(private val db: Db, private val clock: () -> Long) {
    fun observe(): Flow<List<PhoneFile>> = db.observe { phoneFiles().observe() }

    suspend fun add(uri: String, title: String, artist: String, durationMs: Long) =
        db.io { phoneFiles().add(PhoneFile(uri, title, artist, durationMs, clock())) }

    suspend fun remove(uri: String) = db.io { phoneFiles().delete(uri) }
}
