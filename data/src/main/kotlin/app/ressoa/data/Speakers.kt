package app.ressoa.data

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** Um ponto da curva medida pelo acelerômetro: quanto a caixa tremeu em cada frequência. */
@Serializable
data class CurvePoint(val hz: Float, val level: Float)

/** Uma caixinha, reconhecida pela chave do aparelho de áudio. Nulo é "ainda não se sabe". */
@Entity(tableName = "speakers")
data class Speaker(
    @PrimaryKey val deviceKey: String,
    val name: String,
    val bassLimitHz: Float? = null,
    val shakeHz: Float? = null,
    val curve: List<CurvePoint> = emptyList(),
    val syncOffsetMs: Int = 0,
)

class Speakers internal constructor(private val db: Db) {
    fun observe(): Flow<List<Speaker>> = db.observe { speakers().observe() }

    fun observe(deviceKey: String): Flow<Speaker?> = db.observe { speakers().observe(deviceKey) }

    suspend fun get(deviceKey: String): Speaker? = db.io { speakers().find(deviceKey) }

    suspend fun save(speaker: Speaker) = db.io { speakers().put(speaker) }

    suspend fun delete(deviceKey: String) = db.io { speakers().delete(deviceKey) }
}
