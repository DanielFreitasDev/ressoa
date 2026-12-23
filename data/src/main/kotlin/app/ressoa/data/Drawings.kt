package app.ressoa.data

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/** Um ciclo de onda desenhado à mão, com valores de -1 a 1. */
@Entity(tableName = "drawings")
data class Drawing(
    @PrimaryKey val id: String,
    val name: String,
    val points: List<Float>,
    val createdAt: Long,
) {
    companion object {
        const val ID_PREFIX = "wave:"
        const val MIN_POINTS = 2
        const val MAX_POINTS = 4096

        fun validPoints(points: List<Float>): Boolean = points.size in MIN_POINTS..MAX_POINTS && points.all { it in -1f..1f }
    }
}

class Drawings internal constructor(private val db: Db, private val clock: () -> Long) {
    /** Sem os desenhos que o banco não consegue mais ler. */
    fun observe(): Flow<List<Drawing>> = db.observe { drawings().observe() }.map { all -> all.filter { Drawing.validPoints(it.points) } }

    suspend fun get(id: String): Drawing? = db.io { drawings().find(id) }

    /** Sem [id], cria um desenho; com o id de um que já existe, troca o nome e os pontos. */
    suspend fun save(name: String, points: List<Float>, id: String? = null): String {
        require(Drawing.validPoints(points)) { "desenho fora dos limites" }
        val key = id ?: (Drawing.ID_PREFIX + UUID.randomUUID())
        db.io { drawings().put(Drawing(key, name, points, drawings().find(key)?.createdAt ?: clock())) }
        return key
    }

    suspend fun delete(id: String) = db.io { drawings().delete(id) }
}
