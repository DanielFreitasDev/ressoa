package app.ressoa.data

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.withWriteTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** O que a pessoa fez com uma música que vem no app. Sem registro, ela nunca foi tocada nem favoritada. */
@Entity(tableName = "catalog_marks")
data class CatalogMark(
    @PrimaryKey val songId: String,
    val favorite: Boolean = false,
    val timesPlayed: Int = 0,
    val lastPlayedAt: Long? = null,
)

class CatalogMarks internal constructor(private val db: Db, private val clock: () -> Long) {
    fun observe(): Flow<Map<String, CatalogMark>> = db.observe { marks().observe().map { list -> list.associateBy { it.songId } } }

    suspend fun setFavorite(songId: String, favorite: Boolean) = change(songId) { it.copy(favorite = favorite) }

    suspend fun recordPlay(songId: String) = change(songId) { it.copy(timesPlayed = it.timesPlayed + 1, lastPlayedAt = clock()) }

    private suspend fun change(songId: String, transform: (CatalogMark) -> CatalogMark) = db.io {
        withWriteTransaction { marks().put(transform(marks().find(songId) ?: CatalogMark(songId))) }
    }
}
