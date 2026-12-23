package app.ressoa.data

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import java.util.UUID

/** Timbre criado pela pessoa. [json] é de quem o criou; [kind] diz como lê-lo. */
@Entity(tableName = "timbres")
data class UserTimbre(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val json: String,
    val createdAt: Long,
) {
    companion object {
        /** Separa os timbres da pessoa dos que vêm com o app, que usam ids como `piano`. */
        const val ID_PREFIX = "user:"
    }
}

class UserTimbres internal constructor(private val db: Db, private val clock: () -> Long) {
    fun observe(): Flow<List<UserTimbre>> = db.observe { timbres().observe() }

    suspend fun get(id: String): UserTimbre? = db.io { timbres().find(id) }

    /** Sem [id], cria um timbre; com o id de um que já existe, substitui. */
    suspend fun save(name: String, kind: String, json: String, id: String? = null): String {
        val key = id ?: (UserTimbre.ID_PREFIX + UUID.randomUUID())
        require(key.startsWith(UserTimbre.ID_PREFIX)) { "id de timbre sem o prefixo ${UserTimbre.ID_PREFIX}" }
        // Um JSON inválido só daria erro na hora de compartilhar, longe de quem o gerou.
        Json.parseToJsonElement(json)
        db.io { timbres().put(UserTimbre(key, name, kind, json, timbres().find(key)?.createdAt ?: clock())) }
        return key
    }

    suspend fun delete(id: String) = db.io { timbres().delete(id) }
}
